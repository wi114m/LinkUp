// stickers — набори стікерів (як у Telegram). Користувач — із сесії.
//
//   my              {}                              → { packs[], recent[] }   (мої набори з усіма стікерами)
//   pack            { shortName }                   → { pack }                (будь-який набір, для перегляду й додавання)
//   browse          { query? }                      → { packs[] }             (пошук або популярні; до 6 стікерів у прев'ю)
//   install         { packId }                      (додати собі — першою вкладкою)
//   uninstall       { packId }
//   reorder         { packIds[] }
//   create          { title, shortName? }           → { pack }                (свій набір; одразу додається собі)
//   rename          { packId, title }
//   delete-pack     { packId }                      (лише власник)
//   add-sticker     { packId, url, emoji? }         → { sticker }             (лише власник; url — тільки наш Cloudinary)
//   remove-sticker  { stickerId }                   (лише власник)
//   used            { stickerId }                   (у «Нещодавні»)
//
// Pack: { id, shortName, title, thumbUrl, official, mine, installed, installs, count, stickers[{ id, url, emoji }] }

import { db, HttpError, required, requireUuid, serveActions } from '../_shared/common.ts'

const MAX_OWNED = 30
const MAX_INSTALLED = 200
const MAX_STICKERS = 120
const MAX_RECENT = 30
const SHORT_RE = /^[a-z0-9_]{3,40}$/

function cleanTitle(raw: unknown): string {
  const t = String(raw ?? '').replace(/\s+/g, ' ').trim().slice(0, 64)
  if (!t) throw new HttpError(400, 'title required')
  return t
}

/** Стікери — лише з нашого Cloudinary (жодних довільних адрес). */
function stickerUrl(raw: unknown): string {
  let u: URL
  try { u = new URL(String(raw ?? '')) } catch { throw new HttpError(400, 'Bad sticker url') }
  const cloud = Deno.env.get('CLOUDINARY_CLOUD_NAME')
  if (u.protocol !== 'https:' || u.hostname !== 'res.cloudinary.com' || (cloud && !u.pathname.startsWith(`/${cloud}/`))) {
    throw new HttpError(400, 'Bad sticker url')
  }
  u.hash = ''
  return u.toString()
}

function cleanEmoji(raw: unknown): string | null {
  const e = String(raw ?? '').trim()
  return e ? e.slice(0, 16) : null
}

function slug(title: string): string {
  // Латиниця з назви (кирилицю транслітеруємо), решта — підкреслення
  const map: Record<string, string> = {
    а: 'a', б: 'b', в: 'v', г: 'h', ґ: 'g', д: 'd', е: 'e', є: 'ie', ж: 'zh', з: 'z', и: 'y', і: 'i', ї: 'i', й: 'i',
    к: 'k', л: 'l', м: 'm', н: 'n', о: 'o', п: 'p', р: 'r', с: 's', т: 't', у: 'u', ф: 'f', х: 'kh', ц: 'ts',
    ч: 'ch', ш: 'sh', щ: 'shch', ь: '', ю: 'iu', я: 'ia', ы: 'y', э: 'e', ё: 'e', ъ: '',
  }
  const s = title.toLowerCase().split('').map((c) => map[c] ?? c).join('')
    .replace(/[^a-z0-9]+/g, '_').replace(/^_+|_+$/g, '').slice(0, 28)
  return s.length >= 3 ? s : 'pack'
}

function rand(n: number): string {
  const a = 'abcdefghijklmnopqrstuvwxyz0123456789'
  const b = crypto.getRandomValues(new Uint8Array(n))
  return Array.from(b, (x) => a[x % a.length]).join('')
}

const PACK_COLS = 'id, short_name, title, owner_id, is_official, thumb_url, sticker_count, installs'

function packJson(p: any, userId: string, installed: boolean, stickers: any[] | null) {
  return {
    id: p.id,
    shortName: p.short_name,
    title: p.title,
    thumbUrl: p.thumb_url,
    official: !!p.is_official,
    mine: p.owner_id === userId,
    installed,
    installs: p.installs ?? 0,
    count: p.sticker_count ?? 0,
    stickers: (stickers ?? []).map((s: any) => ({ id: s.id, url: s.url, emoji: s.emoji })),
  }
}

async function stickersOf(packIds: string[], perPack = 0): Promise<Map<string, any[]>> {
  const out = new Map<string, any[]>()
  if (!packIds.length) return out
  const { data } = await db().from('stickers').select('id, pack_id, url, emoji, position, created_at')
    .in('pack_id', packIds).order('position').order('created_at')
  for (const s of data ?? []) {
    const list = out.get(s.pack_id) ?? []
    if (!perPack || list.length < perPack) list.push(s)
    out.set(s.pack_id, list)
  }
  return out
}

async function ownedPack(packId: string, userId: string) {
  const { data: p } = await db().from('sticker_packs').select(PACK_COLS).eq('id', packId).maybeSingle()
  if (!p) throw new HttpError(404, 'Pack not found')
  if (p.owner_id !== userId) throw new HttpError(403, 'Not your pack')
  return p
}

async function installedIds(userId: string): Promise<Set<string>> {
  const { data } = await db().from('user_sticker_packs').select('pack_id').eq('user_id', userId)
  return new Set((data ?? []).map((r: any) => r.pack_id))
}

async function install(userId: string, packId: string) {
  const { count } = await db().from('user_sticker_packs').select('pack_id', { count: 'exact', head: true }).eq('user_id', userId)
  if ((count ?? 0) >= MAX_INSTALLED) throw new HttpError(429, 'TOO_MANY_PACKS')
  // Нова вкладка — першою: зсуваємо решту
  const { data: rows } = await db().from('user_sticker_packs').select('pack_id, position').eq('user_id', userId)
  const min = Math.min(0, ...(rows ?? []).map((r: any) => r.position))
  await db().from('user_sticker_packs')
    .upsert({ user_id: userId, pack_id: packId, position: min - 1 }, { onConflict: 'user_id,pack_id', ignoreDuplicates: true })
}

serveActions('stickers', {
  async my(_body, ctx) {
    const { data: rows } = await db().from('user_sticker_packs').select('pack_id, position')
      .eq('user_id', ctx.userId).order('position').order('added_at', { ascending: false })
    const ids = (rows ?? []).map((r: any) => r.pack_id)
    const { data: packs } = ids.length
      ? await db().from('sticker_packs').select(PACK_COLS).in('id', ids)
      : { data: [] as any[] }
    const byId = new Map((packs ?? []).map((p: any) => [p.id, p]))
    const st = await stickersOf(ids)

    const { data: rec } = await db().from('recent_stickers').select('sticker_id, used_at')
      .eq('user_id', ctx.userId).order('used_at', { ascending: false }).limit(MAX_RECENT)
    const recIds = (rec ?? []).map((r: any) => r.sticker_id)
    const { data: recSt } = recIds.length
      ? await db().from('stickers').select('id, url, emoji, pack_id').in('id', recIds)
      : { data: [] as any[] }
    const recMap = new Map((recSt ?? []).map((s: any) => [s.id, s]))
    const recPackIds = [...new Set((recSt ?? []).map((s: any) => s.pack_id))].filter((id) => !byId.has(id))
    const { data: recPacks } = recPackIds.length
      ? await db().from('sticker_packs').select('id, short_name').in('id', recPackIds)
      : { data: [] as any[] }
    const shortOf = new Map<string, string>([
      ...(packs ?? []).map((p: any) => [p.id, p.short_name] as [string, string]),
      ...(recPacks ?? []).map((p: any) => [p.id, p.short_name] as [string, string]),
    ])

    return {
      packs: ids.filter((id) => byId.has(id)).map((id) => packJson(byId.get(id), ctx.userId, true, st.get(id) ?? [])),
      recent: recIds.filter((id) => recMap.has(id)).map((id) => {
        const s = recMap.get(id)
        return { id: s.id, url: s.url, emoji: s.emoji, packShortName: shortOf.get(s.pack_id) ?? null }
      }),
    }
  },

  async pack(body, ctx) {
    required(body, 'shortName')
    const name = String(body.shortName).toLowerCase()
    if (!SHORT_RE.test(name)) throw new HttpError(404, 'Pack not found')
    const { data: p } = await db().from('sticker_packs').select(PACK_COLS).eq('short_name', name).maybeSingle()
    if (!p) throw new HttpError(404, 'Pack not found')
    const st = await stickersOf([p.id])
    const mine = await installedIds(ctx.userId)
    return { pack: packJson(p, ctx.userId, mine.has(p.id), st.get(p.id) ?? []) }
  },

  async browse(body, ctx) {
    const q = String(body.query ?? '').trim().slice(0, 40)
    let req = db().from('sticker_packs').select(PACK_COLS).gt('sticker_count', 0)
    if (q) {
      const safe = q.replace(/[%_,()\\]/g, ' ').trim()
      if (safe) req = req.or(`title.ilike.%${safe}%,short_name.ilike.%${safe.toLowerCase().replace(/\s+/g, '_')}%`)
    }
    const { data: packs } = await req.order('is_official', { ascending: false }).order('installs', { ascending: false }).limit(30)
    const ids = (packs ?? []).map((p: any) => p.id)
    const st = await stickersOf(ids, 6)
    const mine = await installedIds(ctx.userId)
    return { packs: (packs ?? []).map((p: any) => packJson(p, ctx.userId, mine.has(p.id), st.get(p.id) ?? [])) }
  },

  async install(body, ctx) {
    requireUuid(body, 'packId')
    const { data: p } = await db().from('sticker_packs').select('id').eq('id', body.packId).maybeSingle()
    if (!p) throw new HttpError(404, 'Pack not found')
    await install(ctx.userId, p.id)
    return { success: true }
  },

  async uninstall(body, ctx) {
    requireUuid(body, 'packId')
    await db().from('user_sticker_packs').delete().eq('user_id', ctx.userId).eq('pack_id', body.packId)
    return { success: true }
  },

  async reorder(body, ctx) {
    const ids = Array.isArray(body.packIds) ? body.packIds.map(String).slice(0, MAX_INSTALLED) : []
    const mine = await installedIds(ctx.userId)
    const rows = ids.filter((id: string) => mine.has(id)).map((id: string, i: number) => ({ user_id: ctx.userId, pack_id: id, position: i }))
    if (rows.length) await db().from('user_sticker_packs').upsert(rows, { onConflict: 'user_id,pack_id' })
    return { success: true }
  },

  async create(body, ctx) {
    const title = cleanTitle(body.title)
    const { count } = await db().from('sticker_packs').select('id', { count: 'exact', head: true }).eq('owner_id', ctx.userId)
    if ((count ?? 0) >= MAX_OWNED) throw new HttpError(429, 'TOO_MANY_OWNED_PACKS')

    let name = body.shortName ? String(body.shortName).toLowerCase().trim() : ''
    if (name && !SHORT_RE.test(name)) throw new HttpError(400, 'SHORT_NAME_INVALID')
    const explicit = !!name
    let pack: any = null
    for (let attempt = 0; attempt < 5 && !pack; attempt++) {
      if (!explicit) name = `${slug(title)}_${rand(4)}`
      const { data, error } = await db().from('sticker_packs')
        .insert({ short_name: name, title, owner_id: ctx.userId }).select(PACK_COLS).maybeSingle()
      if (data) pack = data
      else if (error && (error as any).code === '23505') { if (explicit) throw new HttpError(409, 'SHORT_NAME_TAKEN') }
      else if (error) throw error
    }
    if (!pack) throw new HttpError(409, 'SHORT_NAME_TAKEN')
    await install(ctx.userId, pack.id)
    return { pack: packJson(pack, ctx.userId, true, []) }
  },

  async rename(body, ctx) {
    requireUuid(body, 'packId')
    await ownedPack(body.packId, ctx.userId)
    await db().from('sticker_packs').update({ title: cleanTitle(body.title), updated_at: new Date().toISOString() }).eq('id', body.packId)
    return { success: true }
  },

  async 'delete-pack'(body, ctx) {
    requireUuid(body, 'packId')
    await ownedPack(body.packId, ctx.userId)
    await db().from('sticker_packs').delete().eq('id', body.packId)
    return { success: true }
  },

  async 'add-sticker'(body, ctx) {
    requireUuid(body, 'packId')
    const p = await ownedPack(body.packId, ctx.userId)
    if ((p.sticker_count ?? 0) >= MAX_STICKERS) throw new HttpError(429, 'PACK_FULL')
    const { data: last } = await db().from('stickers').select('position').eq('pack_id', p.id)
      .order('position', { ascending: false }).limit(1).maybeSingle()
    const { data: s, error } = await db().from('stickers')
      .insert({ pack_id: p.id, url: stickerUrl(body.url), emoji: cleanEmoji(body.emoji), position: (last?.position ?? -1) + 1 })
      .select('id, url, emoji').maybeSingle()
    if (error || !s) throw error ?? new HttpError(500, 'Insert failed')
    return { sticker: s }
  },

  async 'remove-sticker'(body, ctx) {
    requireUuid(body, 'stickerId')
    const { data: s } = await db().from('stickers').select('id, pack_id').eq('id', body.stickerId).maybeSingle()
    if (!s) return { success: true }
    await ownedPack(s.pack_id, ctx.userId)
    await db().from('stickers').delete().eq('id', s.id)
    return { success: true }
  },

  async used(body, ctx) {
    requireUuid(body, 'stickerId')
    const { data: s } = await db().from('stickers').select('id').eq('id', body.stickerId).maybeSingle()
    if (!s) return { success: true }
    await db().from('recent_stickers').upsert({ user_id: ctx.userId, sticker_id: s.id, used_at: new Date().toISOString() },
      { onConflict: 'user_id,sticker_id' })
    // Лишаємо тільки останні MAX_RECENT
    const { data: old } = await db().from('recent_stickers').select('sticker_id')
      .eq('user_id', ctx.userId).order('used_at', { ascending: false }).range(MAX_RECENT, MAX_RECENT + 50)
    if (old?.length) {
      await db().from('recent_stickers').delete().eq('user_id', ctx.userId).in('sticker_id', old.map((o: any) => o.sticker_id))
    }
    return { success: true }
  },
})

// chat-actions — чати, групи, канали, блокування, скарги. Користувач — із сесії.
//
//   sidebar          {}                                          → { privateChats[], groupChats[], channelChats[] }
//   open-private     { partnerId }                               → { chatId }   (існуючий або новий)
//   create-group     { name, participantIds[], avatarUrl?, description? }               → { chatId }
//   create-channel   { name, description?, avatarUrl?, handle?, isPublic?, subscriberIds? } → { chatId }
//   chat-info        { chatId }                                  → { chat, myRole, membersCount }
//   update-chat      { chatId, name?, description?, avatarUrl?, handle?, isPublic? }     (owner/admin)
//   add-members      { chatId, userIds[] }                       → { added }  (група: будь-який учасник; канал: owner/admin)
//   remove-member    { chatId, userId }                          (owner/admin; owner не видаляється)
//   set-role         { chatId, userId, role: 'admin'|'member' }  (лише owner)
//   check-handle     { handle, chatId? }                         → { available, valid }
//   search-channels  { query }                                   → { channels[] }  (публічні)
//   invite-link      { chatId }   → { code }    (owner/admin; група або канал — код для посилання-запрошення)
//   invite-info      { code }     → { chatId, type, name, description, avatarUrl, membersCount, joined }
//   join-link        { code }     → { chatId, joined }
//   join-channel     { chatId }                                  (лише публічні канали)
//   delete-chat      { chatId }    (приватний — видаляє; група/канал — owner видаляє, інші виходять)
//   leave-chat       { chatId }    (owner, що виходить, передає права найстаршому учаснику)
//   toggle-pin       { chatId }                                  → { isPinned, pinOrder }   (особисте)
//   reorder-pins     { chatIds[] }                               → порядок закріплених (зверху вниз)
//   participants     { chatId }                                  → { participants[] (+role) }
//   my-chat-ids      {}                                          → { chatIds[] }
//   block-user / unblock-user / is-blocked / report
//   (приватність: open-private → 403 PRIVACY_MESSAGES; create-*/add-members пропускають тих, хто заборонив
//    себе додавати — add-members повертає skipped; participants ховає пошту за налаштуванням)
//   blocked-list     {}                                          → { users[] }  (кого заблокував я)
//   set-mute         { chatId, until: ISO | 'forever' | null }   → { mutedUntil }   (особисте; null — увімкнути сповіщення)
//   set-archive      { chatId, archived }                        → { isArchived }   (особисте; архівований чат відкріплюється)
//   (sidebar віддає is_archived для кожного чату)
//   clear-history    { chatId, forEveryone? }                    (для мене — cleared_at; для обох — лише приватний чат)
//   notes            {}                                          → { chatId }   («Мої нотатки»: створюється за потреби)
//
//   Секретні чати (наскрізне шифрування; сервер бачить лише шифротекст і публічні ключі):
//   secret-start     { partnerId, pubKey, deviceId }             → { chatId }        (новий секретний чат, стан pending)
//   secret-accept    { chatId, pubKey, deviceId }                → { state }         (співрозмовник відкрив чат на своєму пристрої)
//   secret-info      { chatId }                                  → { state, ttl, initiatorId, partnerId, myPub, myDevice, partnerPub }
//   secret-ttl       { chatId, ttl }                             (таймер самознищення: 0 | 5 | 30 | 60 | 3600 | 86400 с)
//   (sidebar повертає secretChats — секретні чати з даними співрозмовника)
//
//   Вогник і тотем (особисті чати; день зараховується, коли написали обидва):
//   totem            { chatId }                                  → { streak, streak_best, streak_xp, streak_today_me, streak_today_other, totem_species, totem_name }
//   totem-rename     { chatId, name }                            (ім'я спільного тотема, 1–20 символів)
//   (sidebar додає ці ж поля до privateChats)
//   (sidebar також повертає notesChat — чат нотаток із прев'ю, створюючи його при першому зверненні)

import {
  Ctx, db, decryptMessage, decryptUser, encryptMessage, encryptUser, HttpError,
  privateContactIds, required, requireParticipant, requireUuid, serveActions,
} from '../_shared/common.ts'
import { unreadMentionCounts } from '../_shared/mentions.ts'

// ───────────────────────── фільтр нецензурної лексики (uk / ru / en) ─────────────────────────
// Публічне (імена, теги, назви груп і каналів, хендли) — не приймаємо (PROFANITY); описи, «про себе»
// й дописи в каналах — маскуємо зірочками. Особисті чати й групи не фільтруються.
// Ловить обходи: латинські двійники літер (xyй, cyka), цифри (3 → з, 0 → о), розділювачі (х.у.й, х у й),
// повтори (хууууй) і транслітерацію (blyat, pizda, suka).
const PROF_LAT_TO_CYR: Record<string, string> = {
  a: 'а', b: 'в', c: 'с', e: 'е', k: 'к', m: 'м', o: 'о', p: 'р', t: 'т', x: 'х', y: 'у', i: 'і',
  '0': 'о', '1': 'і', '3': 'з', '4': 'ч', '6': 'б', '@': 'а', '$': 'с',
}
// у змішаних словах (кирилиця + латиниця: «herня») латиниця — це ще й транслітерація
const PROF_TRANSLIT: Record<string, string> = {
  r: 'р', n: 'н', s: 'с', u: 'у', d: 'д', z: 'з', l: 'л', g: 'г', v: 'в', f: 'ф', j: 'й',
}
// корені, які лайливі будь-де в слові
const PROF_CYR_ANY = [/х[уy][йиеёяюї]/, /п[иі]зд/, /залуп/, /шлюх/, /гандон/, /дроч/, /п[иі]д[оа]р(?!ож|ван|ві)/, /ебл[аои]/,
  /уеб[аи]/, /мудоз/]
// лайливі на початку слова (після префікса) — щоб не чіпати «требую», «небо», «Херсон», «мудрий», «бляшанка», «ібупрофен»
const PROF_PREFIX = '(?:за|з|ви|вы|до|на|по|про|съ|роз|раз|від|под|під|при|пере|недо)?'
const PROF_CYR_START = [
  new RegExp('^' + PROF_PREFIX + '(?:е|йо)б(?:[аеиоуюяёлнтш]|$)'),
  new RegExp('^' + PROF_PREFIX + 'іб(?:а(?:т|н|л|в|ш)|ну|л[оаи])'),
  /^бля(?:д|т|ха|$)/, /^муд(?:ак|ач|ил|о$)/, /^сук(?:а|и|і|о|у|ою|ам|ами)?$/, /^суч(?:ка|ара|ий|ок)/, /^хер(?:ня|ов|ь|а|у)?$/,
  /^манд(?:а|у|ою|и)$/, /^пидр/, /^підр/, /^говн/, /^срак/, /^жоп/, /^дерьм/, /^лох$/,
]
const PROF_LAT_ANY = [/fuck/, /motherf/, /shit/, /bitch/, /whore/, /asshole/, /nigg(?:er|a|az)/, /pizd/, /blyat/, /xu[iy]/]
const PROF_LAT_START = [/^cunt/, /^slut/, /^fag(?:g?ot)?s?$/, /^dick(?:s|head)?$/, /^puss(?:y|ies)$/, /^cock(?:s|sucker)?$/,
  /^hu[iy](?:ny|lo|lan)?$/, /^suka$/, /^(?:za|vy|na|po|pro|ras|ot)?ebat/, /^eban/, /^bly(?:a|ad)/, /^mudak/]
// слова, схожі на лайку, але звичайні
const PROF_ALLOW = /^(?:shiitake|scunthorpe|cocktails?|hancock|peacock|dickens|niger|херсон\p{L}*|херувим\p{L}*|підорожник\p{L}*)$/u

/** Варіанти слова для перевірки: як є і без повторів; латиниця → кирилиця (h — і як «н», і як «х»). */
function profWord(raw: string): { lats: string[]; cyrs: string[] } {
  const base = raw.normalize('NFKC').toLowerCase().replace(/[.\-_*~'’ʼ`"|\\/]+/g, '')
  const lats = [base, base.replace(/(.)\1+/g, '$1')]
  const mixed = /\p{Script=Cyrillic}/u.test(base) && /[a-z]/.test(base)
  const cyrs: string[] = []
  for (const w of lats) {
    for (const h of ['н', 'х']) {
      cyrs.push(Array.from(w).map((ch) => (ch === 'h' ? h : PROF_LAT_TO_CYR[ch] ?? (mixed ? PROF_TRANSLIT[ch] : undefined) ?? ch))
        .join('').replace(/ё/g, 'е').replace(/ї/g, 'і'))
    }
  }
  return { lats, cyrs }
}

function profaneWord(raw: string): boolean {
  const { lats, cyrs } = profWord(raw)
  const w = lats[0]
  if (w === 'ёб' || w === 'йоб' || w === 'їб') return true
  if (w.length < 3 || PROF_ALLOW.test(w)) return false
  for (const cyr of cyrs) {
    if (PROF_CYR_ANY.some((r) => r.test(cyr)) || PROF_CYR_START.some((r) => r.test(cyr))) return true
  }
  for (const lat of lats) {
    if (/[a-z]/.test(lat) && (PROF_LAT_ANY.some((r) => r.test(lat)) || PROF_LAT_START.some((r) => r.test(lat)))) return true
  }
  return false
}

type ProfToken = { start: number; end: number; word: string }

/** Слова тексту (з позиціями), плюс «склеєні» з окремих літер: «х у й» → «хуй». */
function profTokens(text: string): ProfToken[] {
  const out: ProfToken[] = []
  const single: { start: number; end: number; ch: string }[] = []
  const flush = () => {
    // найкоротший лайливий шматок серед окремих літер: «і х у й а» → лише «х у й»
    const used = new Array(single.length).fill(false)
    for (let len = 3; len <= Math.min(single.length, 12); len++) {
      for (let i = 0; i + len <= single.length; i++) {
        if (used.slice(i, i + len).some(Boolean)) continue
        const word = single.slice(i, i + len).map((s) => s.ch).join('')
        if (!profaneWord(word)) continue
        out.push({ start: single[i].start, end: single[i + len - 1].end, word })
        for (let k = i; k < i + len; k++) used[k] = true
      }
    }
    single.length = 0
  }
  const re = /[\p{L}\p{N}@$*_.\-'’ʼ]+/gu
  let m: RegExpExecArray | null
  while ((m = re.exec(text)) !== null) {
    const w = m[0]
    out.push({ start: m.index, end: m.index + w.length, word: w })
    if (Array.from(w).length === 1) single.push({ start: m.index, end: m.index + w.length, ch: w })
    else flush()
  }
  flush()
  return out
}

/** Чи є в тексті нецензурна лексика. */
function hasProfanity(text: unknown): boolean {
  const s = String(text ?? '')
  return !!s && profTokens(s).some((t) => profaneWord(t.word))
}

/** Маскує лайливі слова: перша літера лишається, решта — зірочки («х**»). */
function censorText(text: string): string {
  if (!text) return text
  const hits = profTokens(text).filter((t) => profaneWord(t.word)).sort((a, b) => b.start - a.start)
  let s = text
  let lastStart = Infinity
  for (const h of hits) {
    if (h.end > lastStart) continue
    let first = true
    const masked = Array.from(s.slice(h.start, h.end)).map((ch) => {
      if (!/[\p{L}\p{N}]/u.test(ch)) return ch
      if (first) { first = false; return ch }
      return '*'
    }).join('')
    s = s.slice(0, h.start) + masked + s.slice(h.end)
    lastStart = h.start
  }
  return s
}

/** Для дописів у каналах: маскуємо текст, а в фото/відео — лише підпис (третє поле, url-кодоване). */
function censorContent(content: string): string {
  if (!content) return content
  if (/^(?:IMAGE|VIDEO):/.test(content)) {
    const parts = content.split('|')
    if (parts.length >= 3 && parts[2]) {
      try {
        const cap = decodeURIComponent(parts[2].replace(/\+/g, ' '))
        const c = censorText(cap)
        if (c !== cap) parts[2] = encodeURIComponent(c)
      } catch { /* не url-кодоване — лишаємо як є */ }
    }
    return parts.join('|')
  }
  // інші службові формати (стікери, голосові, файли, дзвінки, E2E, капсули…) не чіпаємо
  if (/^[A-Z_]{3,}:/.test(content)) return content
  return censorText(content)
}

const UUID_RE = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i
const HANDLE_RE = /^[a-z][a-z0-9_]{3,31}$/
const MAX_GROUP_MEMBERS = 500

// ───────── підпис запрошень (HMAC-SHA256; ключ — INVITE_SECRET або service role key) ─────────
let inviteKeyP: Promise<CryptoKey> | null = null
function inviteKey(): Promise<CryptoKey> {
  const secret = Deno.env.get('INVITE_SECRET') || Deno.env.get('SUPABASE_SERVICE_ROLE_KEY') || ''
  if (!secret) throw new Error('invite key missing')
  return inviteKeyP ??= crypto.subtle.importKey('raw', new TextEncoder().encode('linkup-invite:' + secret),
    { name: 'HMAC', hash: 'SHA-256' }, false, ['sign'])
}
function b64url(b: Uint8Array): string {
  let s = ''
  for (const x of b) s += String.fromCharCode(x)
  return btoa(s).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '')
}
function unb64url(s: string): Uint8Array {
  let t = s.replace(/-/g, '+').replace(/_/g, '/')
  while (t.length % 4) t += '='
  return Uint8Array.from(atob(t), (c) => c.charCodeAt(0))
}
async function inviteSig(chatId: string): Promise<string> {
  const sig = new Uint8Array(await crypto.subtle.sign('HMAC', await inviteKey(), new TextEncoder().encode(chatId.toLowerCase())))
  return b64url(sig.slice(0, 12))
}
async function inviteCode(chatId: string): Promise<string> {
  const hex = chatId.replace(/-/g, '').toLowerCase()
  const bytes = new Uint8Array(16)
  for (let i = 0; i < 16; i++) bytes[i] = parseInt(hex.substr(i * 2, 2), 16)
  return b64url(bytes) + await inviteSig(chatId)
}
async function inviteChat(raw: unknown): Promise<string> {
  const code = typeof raw === 'string' ? raw.trim() : ''
  if (!/^[A-Za-z0-9_-]{38}$/.test(code)) throw new HttpError(400, 'Invalid invite')
  const b = unb64url(code.slice(0, 22))
  if (b.length !== 16) throw new HttpError(400, 'Invalid invite')
  const hex = [...b].map((x) => x.toString(16).padStart(2, '0')).join('')
  const id = `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20)}`
  const want = await inviteSig(id), got = code.slice(22)
  let diff = want.length ^ got.length
  for (let i = 0; i < Math.min(want.length, got.length); i++) diff |= want.charCodeAt(i) ^ got.charCodeAt(i)
  if (diff !== 0) throw new HttpError(404, 'Invite not found')
  return id
}
const PREVIEW_LEN = 120

/** Фонова робота після відповіді (EdgeRuntime.waitUntil): відповідь не чекає на прибирання. */
function bg(p: PromiseLike<unknown>) {
  const pr = Promise.resolve(p).catch((e) => console.error('[bg]', (e as Error)?.message))
  const rt = (globalThis as any).EdgeRuntime
  if (rt?.waitUntil) rt.waitUntil(pr)
}

type Role = 'owner' | 'admin' | 'member'

// ───────────────────────── допоміжне ─────────────────────────

function uuidList(raw: unknown, max = MAX_GROUP_MEMBERS): string[] {
  const ids: unknown[] = Array.isArray(raw) ? raw : []
  return [...new Set(ids.filter((id): id is string => typeof id === 'string' && UUID_RE.test(id)))].slice(0, max)
}

function cleanName(raw: unknown): string {
  const name = String(raw ?? '').trim().replace(/\s+/g, ' ').slice(0, 100)
  if (!name) throw new HttpError(400, 'name required')
  if (hasProfanity(name)) throw new HttpError(400, 'PROFANITY') // назви груп і каналів — без лайки
  return name
}

function cleanDescription(raw: unknown): string | null {
  if (raw === undefined || raw === null) return null
  const d = censorText(String(raw).trim().slice(0, 1000)) // лайка в описі — зірочками
  return d || null
}

function normalizeHandle(raw: unknown): string | null {
  if (raw === undefined || raw === null) return null
  const h = String(raw).trim().replace(/^@/, '').toLowerCase()
  if (!h) return null
  if (!HANDLE_RE.test(h)) throw new HttpError(400, 'Invalid handle: 4-32 chars, latin letters, digits, _')
  if (hasProfanity(h)) throw new HttpError(400, 'PROFANITY')
  return h
}

function safeUrl(u: unknown): string | null {
  return typeof u === 'string' && u.startsWith('https://') && u.length < 1000 ? u : null
}

async function existingUserIds(ids: string[]): Promise<string[]> {
  if (!ids.length) return []
  const { data } = await db().from('users').select('id').in('id', ids)
  return (data ?? []).map((u) => u.id)
}


// ───────────────────────── приватність (users.privacy jsonb) ─────────────────────────
// calls: everybody|nobody · email: everybody|contacts|nobody · invites: everybody|contacts|nobody
// messages: everybody|contacts (нові особисті чати). "contacts" — ті, з ким уже є особистий чат.
type PrivacyLevel = 'everybody' | 'contacts' | 'nobody'
const PRIVACY_DEFAULTS: Record<string, PrivacyLevel> = { calls: 'everybody', email: 'contacts', invites: 'everybody', messages: 'everybody' }

function privacyLevel(raw: any, key: string): PrivacyLevel {
  const v = raw && typeof raw === 'object' ? raw[key] : undefined
  return v === 'everybody' || v === 'contacts' || v === 'nobody' ? v : PRIVACY_DEFAULTS[key]
}

function privacyAllows(level: PrivacyLevel, viewerId: string, targetId: string, viewerContacts: Set<string>): boolean {
  if (viewerId === targetId || level === 'everybody') return true
  if (level === 'nobody') return false
  return viewerContacts.has(targetId)
}

async function privacyOf(ids: string[]): Promise<Map<string, any>> {
  const out = new Map<string, any>()
  if (!ids.length) return out
  const { data } = await db().from('users').select('id, privacy').in('id', ids)
  for (const r of data ?? []) out.set(r.id, (r as any).privacy ?? {})
  return out
}

/** Кого можна додати до групи/каналу (налаштування "Хто може додавати мене"). */
async function invitable(inviterId: string, ids: string[]): Promise<string[]> {
  const others = ids.filter((id) => id !== inviterId)
  if (!others.length) return ids
  const pv = await privacyOf(others)
  const contacts = await privateContactIds(inviterId)
  return ids.filter((id) => id === inviterId || privacyAllows(privacyLevel(pv.get(id), 'invites'), inviterId, id, contacts))
}

async function handleTaken(handle: string, exceptChatId?: string): Promise<boolean> {
  let q = db().from('chats').select('id').ilike('handle', handle).limit(1)
  if (exceptChatId) q = q.neq('id', exceptChatId)
  const { data } = await q
  return !!data?.length
}

/** Адміністратор LinkUp: йому не пишуть і не дзвонять (крім інших адмінів), сам він пише кожному. */
async function isLinkUpAdmin(userId: string): Promise<boolean> {
  const { data } = await db().from('users').select('system_role').eq('id', userId).maybeSingle()
  return data?.system_role === 'admin'
}

async function myRole(chatId: string, userId: string): Promise<Role> {
  const { data } = await db().from('chat_participants').select('role')
    .eq('chat_id', chatId).eq('user_id', userId).maybeSingle()
  if (!data) throw new HttpError(403, 'Not a participant of this chat')
  return (data.role ?? 'member') as Role
}

function requireManager(role: Role) {
  if (role !== 'owner' && role !== 'admin') throw new HttpError(403, 'Only owner or admins can do this')
}

async function getChat(chatId: string) {
  const { data } = await db().from('chats')
    .select('id, type, name, description, avatar_url, handle, is_public, owner_id, created_at, is_system')
    .eq('id', chatId).maybeSingle()
  if (!data) throw new HttpError(404, 'Chat not found')
  return data
}

async function insertChat(chat: Record<string, unknown>, ownerId: string, memberIds: string[]) {
  const { data: created, error } = await db().from('chats').insert(chat).select('id').single()
  if (error || !created) throw new Error(error?.message ?? 'chat insert failed')
  const rows = [
    { chat_id: created.id, user_id: ownerId, role: chat.type === 'private' ? 'member' : 'owner' },
    ...[...new Set(memberIds)].filter((id) => id !== ownerId).map((user_id) => ({ chat_id: created.id, user_id, role: 'member' })),
  ]
  const { error: partError } = await db().from('chat_participants').insert(rows)
  if (partError) {
    await db().from('chats').delete().eq('id', created.id)
    throw new Error(partError.message)
  }
  return created.id as string
}

/** Офіційний канал LinkUp (chats.is_system): у ньому всі користувачі, покинути чи видалити його не можна,
 *  писати — лише адміни; сюди ж потрапляють розсилки з адмінки. Нових людей додаємо при першому завантаженні списку чатів. */
let systemChatCache: { id: string | null, at: number } | null = null
const systemMembers = new Set<string>()
async function systemChatId(): Promise<string | null> {
  if (systemChatCache && Date.now() - systemChatCache.at < 10 * 60_000) return systemChatCache.id
  const { data } = await db().from('chats').select('id').eq('is_system', true).limit(1)
  systemChatCache = { id: data?.[0]?.id ?? null, at: Date.now() }
  return systemChatCache.id
}
async function ensureSystemChannel(userId: string) {
  if (systemMembers.has(userId)) return
  try {
    const id = await systemChatId()
    if (!id) return
    await db().from('chat_participants')
      .upsert({ chat_id: id, user_id: userId, role: 'member' }, { onConflict: 'chat_id,user_id', ignoreDuplicates: true })
    if (systemMembers.size > 20_000) systemMembers.clear()
    systemMembers.add(userId)
  } catch (e) {
    console.error('[chat-actions:system]', (e as Error).message)
  }
}
async function rejectSystemChat(chatId: string) {
  const { data } = await db().from('chats').select('is_system').eq('id', chatId).maybeSingle()
  if ((data as any)?.is_system) throw new HttpError(403, 'SYSTEM_CHAT')
}

/** Чат «Мої нотатки» користувача (створює, якщо ще немає). */
async function ensureNotesChat(userId: string): Promise<string> {
  const { data: existing } = await db().from('chats').select('id').eq('type', 'notes').eq('owner_id', userId).limit(1)
  if (existing?.length) return existing[0].id
  try {
    return await insertChat({ type: 'notes', is_group: false, name: 'notes', owner_id: userId }, userId, [])
  } catch (e) {
    // Паралельний запит міг створити його першим (унікальний індекс)
    const { data: again } = await db().from('chats').select('id').eq('type', 'notes').eq('owner_id', userId).limit(1)
    if (again?.length) return again[0].id
    throw e
  }
}

function cleanPubKey(raw: unknown): string {
  const s = typeof raw === 'string' ? raw.trim() : ''
  // X25519 у форматі X.509 (SubjectPublicKeyInfo), base64 — ~60 символів
  if (!/^[A-Za-z0-9+/=]{40,120}$/.test(s)) throw new HttpError(400, 'pubKey invalid')
  return s
}

function cleanDevice(raw: unknown): string {
  const s = typeof raw === 'string' ? raw.trim() : ''
  if (!/^[A-Za-z0-9-]{8,64}$/.test(s)) throw new HttpError(400, 'deviceId invalid')
  return s
}

async function getSecretChat(chatId: string, userId: string) {
  await myRole(chatId, userId)
  const { data } = await db().from('chats').select('id, type, owner_id, secret_state, secret_ttl').eq('id', chatId).maybeSingle()
  if (!data || data.type !== 'secret') throw new HttpError(404, 'Secret chat not found')
  return data as any
}

// ───────────── вогник і тотем ─────────────

const TOTEM_SPECIES = 5

/** Стріки для набору особистих чатів; тотем «вилуплюється» при першому стріку 3+. */
async function streakMap(chatIds: string[], userId: string) {
  const out = new Map<string, any>()
  if (!chatIds.length) return out
  const { data, error } = await db().rpc('streak_info', { p_chats: chatIds, p_user: userId })
  if (error) { console.error('[streak]', error.message); return out }
  const hatch: string[] = []
  for (const r of (data ?? []) as any[]) {
    out.set(r.chat_id, r)
    if (!r.hatched && r.best >= 3) hatch.push(r.chat_id)
  }
  if (hatch.length) {
    await db().from('chat_totems').upsert(
      hatch.map((id) => ({ chat_id: id, species: Math.floor(Math.random() * TOTEM_SPECIES) })),
      { onConflict: 'chat_id', ignoreDuplicates: true })
    const { data: t } = await db().from('chat_totems').select('chat_id, species, name').in('chat_id', hatch)
    for (const x of (t ?? []) as any[]) {
      const r = out.get(x.chat_id)
      if (r) { r.hatched = true; r.species = x.species; r.totem_name = x.name }
    }
  }
  return out
}

function streakFields(r: any) {
  if (!r) return { streak: 0, streak_best: 0, streak_xp: 0, streak_today_me: false, streak_today_other: false, totem_species: null, totem_name: null }
  return {
    streak: r.streak ?? 0,
    streak_best: r.best ?? 0,
    streak_xp: r.xp ?? 0,
    streak_today_me: !!r.today_me,
    streak_today_other: !!r.today_other,
    totem_species: r.hatched ? r.species : null,
    totem_name: r.totem_name ?? null,
  }
}

async function requirePrivateChat(chatId: string, userId: string) {
  await requireParticipant(chatId, userId)
  const { data } = await db().from('chats').select('type').eq('id', chatId).maybeSingle()
  if (data?.type !== 'private' && data?.type !== 'group') throw new HttpError(400, 'Streaks exist only in private and group chats')
}

async function decryptParticipant(u: any, role?: string) {
  return {
    id: u.id,
    first_name: await decryptUser(u.first_name),
    last_name: await decryptUser(u.last_name),
    email: await decryptUser(u.email),
    avatar_url: u.avatar_url,
    link_tag: u.link_tag,
    aura_color: u.aura_color,
    role: role ?? 'member',
  }
}

async function memberCounts(chatIds: string[]): Promise<Map<string, number>> {
  const counts = new Map<string, number>()
  if (!chatIds.length) return counts
  const { data } = await db().from('chat_participants').select('chat_id').in('chat_id', chatIds)
  for (const r of data ?? []) counts.set(r.chat_id, (counts.get(r.chat_id) ?? 0) + 1)
  return counts
}

/** Останнє повідомлення і кількість непрочитаних (для мене) у кожному чаті. */
async function previews(ctx: Ctx, mine: { chat_id: string; last_read_at: string | null; cleared_at?: string | null }[]) {
  const out = new Map<string, { text: string | null; at: string | null; senderId: string | null; senderName: string | null; unread: number }>()
  const ids = mine.map((m) => m.chat_id)
  if (!ids.length) return out
  const readAt = new Map(mine.map((m) => [m.chat_id, m.last_read_at ? Date.parse(m.last_read_at) : 0]))
  const clearedAt = new Map(mine.map((m) => [m.chat_id, m.cleared_at ? Date.parse(m.cleared_at) : 0]))

  const { data } = await db().from('messages')
    .select('chat_id, sender_id, content, created_at, users!sender_id(first_name)')
    .in('chat_id', ids).eq('is_deleted', false)
    .order('created_at', { ascending: false }).limit(1500)

  for (const m of (data ?? []) as any[]) {
    if (Date.parse(m.created_at) <= (clearedAt.get(m.chat_id) ?? 0)) continue   // історію очищено для мене
    let p = out.get(m.chat_id)
    if (!p) {
      let text: string | null = null
      try { text = await decryptMessage(m.content) } catch { text = null }
      p = {
        text: text ? text.slice(0, PREVIEW_LEN) : null,
        at: m.created_at,
        senderId: m.sender_id,
        senderName: m.users?.first_name ? await decryptUser(m.users.first_name) : null,
        unread: 0,
      }
      out.set(m.chat_id, p)
    }
    if (m.sender_id !== ctx.userId && Date.parse(m.created_at) > (readAt.get(m.chat_id) ?? 0)) p.unread++
  }
  return out
}

async function transferOwnershipIfNeeded(chatId: string, leavingUserId: string) {
  const chat = await getChat(chatId)
  if (chat.owner_id !== leavingUserId) return
  const { data: next } = await db().from('chat_participants').select('user_id, role')
    .eq('chat_id', chatId).neq('user_id', leavingUserId)
    .order('role', { ascending: true })          // 'admin' < 'member' за алфавітом → спершу адміни
    .order('joined_at', { ascending: true }).limit(1)
  const heir = next?.[0]?.user_id ?? null
  await db().from('chats').update({ owner_id: heir }).eq('id', chatId)
  if (heir) await db().from('chat_participants').update({ role: 'owner' }).eq('chat_id', chatId).eq('user_id', heir)
}

// ───────────────────────── дії ─────────────────────────

serveActions('chat-actions', {
  async sidebar(_body, ctx) {
    await ensureSystemChannel(ctx.userId) // офіційний канал LinkUp — у кожного
    bg(db().rpc('purge_expired')) // прибирання — у фоні, список не чекає
    // Особисті чати й мої участі — паралельно
    const [{ data: privateRaw, error }, { data: mineRaw }] = await Promise.all([
      db().rpc('get_private_chats', { my_user_id: ctx.userId }),
      db().from('chat_participants')
        .select('chat_id, role, is_pinned, pin_order, is_archived, last_read_at, muted_until, cleared_at, secret_pub, secret_device, chats!inner(id, type, name, description, avatar_url, handle, is_public, owner_id, created_at, secret_state, secret_ttl, is_system)')
        .eq('user_id', ctx.userId),
    ]) as [any, any]
    if (error) throw new Error(error.message)
    const mine = (mineRaw ?? []) as any[]
    // Порядок закріплених (менше — вище), спільний для всіх пристроїв
    const pinOrder = new Map<string, number | null>(mine.map((m: any) => [m.chat_id, m.pin_order ?? null]))
    const multi = mine.filter((m) => m.chats.type === 'group' || m.chats.type === 'channel')

    // Прев'ю, згадки (значок «~»), кількість учасників і ланцюжки — паралельно
    const [prev, mentionCounts, counts, streaks] = await Promise.all([
      previews(ctx, mine.map((m) => ({ chat_id: m.chat_id, last_read_at: m.last_read_at, cleared_at: m.cleared_at }))),
      unreadMentionCounts(ctx.userId, new Map(mine.map((m) => [m.chat_id, Math.max(
        m.last_read_at ? Date.parse(m.last_read_at) : 0, m.cleared_at ? Date.parse(m.cleared_at) : 0)]))),
      memberCounts(multi.map((m) => m.chat_id)),
      // стріки й тотеми — для особистих чатів і груп (у групі день іде в залік, коли написали щонайменше двоє)
      streakMap([...(privateRaw ?? []).map((r: any) => r.chat_id), ...multi.filter((m: any) => m.chats?.type === 'group').map((m: any) => m.chat_id)], ctx.userId),
    ])
    const now = Date.now()
    const mutedUntil = new Map(mine.map((m) => [m.chat_id, m.muted_until && Date.parse(m.muted_until) > now ? m.muted_until : null]))
    const archived = new Map(mine.map((m) => [m.chat_id, !!m.is_archived]))
    const withPreview = (chatId: string) => {
      const p = prev.get(chatId)
      return {
        last_message: p?.text ?? null,
        last_message_at: p?.at ?? null,
        last_sender_id: p?.senderId ?? null,
        last_sender_name: p?.senderName ?? null,
        unread_count: p?.unread ?? 0,
        unread_mentions: mentionCounts.get(chatId) ?? 0,
        muted_until: mutedUntil.get(chatId) ?? null,
        is_archived: archived.get(chatId) ?? false,
      }
    }

    const privateChats = await Promise.all((privateRaw ?? []).map(async (r: any) => ({
      chat_id: r.chat_id,
      type: r.type,
      is_pinned: r.is_pinned,
      pin_order: r.is_pinned ? (pinOrder.get(r.chat_id) ?? null) : null,
      partner_id: r.partner_id,
      partner_first_name: await decryptUser(r.partner_first_name),
      partner_last_name: await decryptUser(r.partner_last_name),
      partner_email: await decryptUser(r.partner_email),
      partner_avatar_url: r.partner_avatar_url,
      ...withPreview(r.chat_id),
      ...streakFields(streaks.get(r.chat_id)),
    })))

    const mapMulti = (type: string) => multi.filter((m) => m.chats.type === type).map((m) => ({
      // Формат { chats: {...} } збережено для сумісності зі старим клієнтом
      chats: {
        id: m.chats.id,
        type: m.chats.type,
        name: m.chats.name,
        description: m.chats.description,
        avatar_url: m.chats.avatar_url,
        handle: m.chats.handle,
        is_public: m.chats.is_public,
        owner_id: m.chats.owner_id,
        is_system: !!m.chats.is_system,
        is_pinned: !!m.is_pinned,
        pin_order: m.is_pinned ? (m.pin_order ?? null) : null,
        my_role: m.role ?? 'member',
        members_count: counts.get(m.chat_id) ?? 1,
        created_at: m.chats.created_at,
        ...withPreview(m.chat_id),
        ...(m.chats.type === 'group' ? streakFields(streaks.get(m.chat_id)) : {}),
      },
    }))

    // «Мої нотатки»: якщо ще немає — створюємо (прев'ю для нового чату порожнє)
    const notesRow = mine.find((m) => m.chats.type === 'notes')
    let notesChat: Record<string, unknown> | null = null
    try {
      const notesId: string = notesRow ? notesRow.chat_id : await ensureNotesChat(ctx.userId)
      notesChat = {
        id: notesId,
        type: 'notes',
        is_pinned: notesRow ? !!notesRow.is_pinned : false,
        pin_order: notesRow?.is_pinned ? (notesRow.pin_order ?? null) : null,
        created_at: notesRow?.chats.created_at ?? new Date().toISOString(),
        ...withPreview(notesId),
      }
    } catch (e) {
      console.error('[chat-actions:notes]', (e as Error).message)
    }

    // Секретні чати: дані співрозмовника + стан. Прев'ю — шифротекст, клієнт показує замість нього «🔒»
    const secretRows = mine.filter((m) => m.chats.type === 'secret')
    let secretChats: Record<string, unknown>[] = []
    if (secretRows.length) {
      const { data: others } = await db().from('chat_participants')
        .select('chat_id, user_id, secret_pub, users!inner(first_name, last_name, email, avatar_url)')
        .in('chat_id', secretRows.map((m) => m.chat_id)).neq('user_id', ctx.userId)
      const byChat = new Map((others ?? []).map((o: any) => [o.chat_id, o]))
      secretChats = await Promise.all(secretRows.map(async (m) => {
        const o: any = byChat.get(m.chat_id)
        return {
          chat_id: m.chat_id,
          type: 'secret',
          is_pinned: !!m.is_pinned,
        pin_order: m.is_pinned ? (m.pin_order ?? null) : null,
          secret_state: m.chats.secret_state ?? 'pending',
          secret_ttl: m.chats.secret_ttl ?? 0,
          initiator_id: m.chats.owner_id,
          my_device: m.secret_device ?? null,
          partner_ready: !!o?.secret_pub,
          partner_id: o?.user_id ?? null,
          partner_first_name: o ? await decryptUser(o.users.first_name) : null,
          partner_last_name: o ? await decryptUser(o.users.last_name) : null,
          partner_email: o ? await decryptUser(o.users.email) : null,
          partner_avatar_url: o?.users.avatar_url ?? null,
          created_at: m.chats.created_at,
          ...withPreview(m.chat_id),
        }
      }))
    }

    return { privateChats, groupChats: mapMulti('group'), channelChats: mapMulti('channel'), notesChat, secretChats }
  },

  async 'open-private'(body, ctx) {
    requireUuid(body, 'partnerId')
    if (body.partnerId === ctx.userId) throw new HttpError(400, 'Cannot create chat with yourself')
    if (!(await existingUserIds([body.partnerId])).length) throw new HttpError(404, 'User not found')

    const { data: existing, error } = await db().rpc('get_private_chat_id', { user_a: ctx.userId, user_b: body.partnerId })
    if (error) throw new Error(error.message)
    if (existing?.length) return { chatId: existing[0].chat_id }
    if (ctx.role !== 'admin') { // адміну приватність не заважає; адміну ж нові чати не відкривають
      if (await isLinkUpAdmin(body.partnerId)) throw new HttpError(403, 'ADMIN_INBOX_CLOSED')
      const pvm = await privacyOf([body.partnerId])
      if (privacyLevel(pvm.get(body.partnerId), 'messages') !== 'everybody') throw new HttpError(403, 'PRIVACY_MESSAGES')
    }

    const chatId = await insertChat({ type: 'private', is_group: false }, ctx.userId, [body.partnerId])
    return { chatId }
  },

  async 'create-group'(body, ctx) {
    const name = cleanName(body.name)
    const wanted = await existingUserIds(uuidList(body.participantIds))
    const members = await invitable(ctx.userId, wanted)
    if (!members.filter((id) => id !== ctx.userId).length) {
      throw new HttpError(wanted.filter((id) => id !== ctx.userId).length ? 403 : 400,
        wanted.filter((id) => id !== ctx.userId).length ? 'PRIVACY_INVITES' : 'Add at least one member')
    }
    const chatId = await insertChat({
      type: 'group', is_group: true, name,
      description: cleanDescription(body.description),
      avatar_url: safeUrl(body.avatarUrl),
      owner_id: ctx.userId,
    }, ctx.userId, members)
    return { chatId }
  },

  async 'create-channel'(body, ctx) {
    const name = cleanName(body.name)
    const isPublic = body.isPublic === true || body.isPublic === 'true'
    const handle = normalizeHandle(body.handle)
    if (isPublic && !handle) throw new HttpError(400, 'Public channel needs a handle')
    if (handle && await handleTaken(handle)) throw new HttpError(409, 'Handle is already taken')
    const subscribers = await invitable(ctx.userId, await existingUserIds(uuidList(body.subscriberIds)))
    const chatId = await insertChat({
      type: 'channel', is_group: true, name,
      description: cleanDescription(body.description),
      avatar_url: safeUrl(body.avatarUrl),
      handle, is_public: isPublic,
      owner_id: ctx.userId,
    }, ctx.userId, subscribers)
    return { chatId }
  },

  async 'chat-info'(body, ctx) {
    requireUuid(body, 'chatId')
    const role = await myRole(body.chatId, ctx.userId)
    const chat = await getChat(body.chatId)
    const counts = await memberCounts([body.chatId])
    return { chat, myRole: role, membersCount: counts.get(body.chatId) ?? 0 }
  },

  async 'update-chat'(body, ctx) {
    requireUuid(body, 'chatId')
    requireManager(await myRole(body.chatId, ctx.userId))
    const chat = await getChat(body.chatId)
    if (chat.type === 'private') throw new HttpError(400, 'Private chats cannot be edited')

    const patch: Record<string, unknown> = {}
    if (body.name !== undefined) patch.name = cleanName(body.name)
    if (body.description !== undefined) patch.description = cleanDescription(body.description)
    if (body.avatarUrl !== undefined) patch.avatar_url = safeUrl(body.avatarUrl)
    if (chat.type === 'channel') {
      if (body.handle !== undefined) {
        const h = normalizeHandle(body.handle)
        if (h && await handleTaken(h, body.chatId)) throw new HttpError(409, 'Handle is already taken')
        patch.handle = h
      }
      if (body.isPublic !== undefined) patch.is_public = body.isPublic === true || body.isPublic === 'true'
      const finalPublic = patch.is_public ?? chat.is_public
      const finalHandle = patch.handle !== undefined ? patch.handle : chat.handle
      if (finalPublic && !finalHandle) throw new HttpError(400, 'Public channel needs a handle')
    }
    if (!Object.keys(patch).length) return { success: true }
    const { error } = await db().from('chats').update(patch).eq('id', body.chatId)
    if (error) throw new Error(error.message)
    return { success: true }
  },

  async 'add-members'(body, ctx) {
    requireUuid(body, 'chatId')
    const role = await myRole(body.chatId, ctx.userId)
    const chat = await getChat(body.chatId)
    if (chat.type === 'private') throw new HttpError(400, 'Cannot add members to a private chat')
    if (chat.type === 'channel') requireManager(role)

    const wantedIds = await existingUserIds(uuidList(body.userIds))
    const ids = await invitable(ctx.userId, wantedIds)
    if (!ids.length) return { added: 0, skipped: wantedIds.length }
    const { data: already } = await db().from('chat_participants').select('user_id').eq('chat_id', body.chatId).in('user_id', ids)
    const present = new Set((already ?? []).map((r) => r.user_id))
    const rows = ids.filter((id) => !present.has(id)).map((user_id) => ({ chat_id: body.chatId, user_id, role: 'member' }))

    const counts = await memberCounts([body.chatId])
    if ((counts.get(body.chatId) ?? 0) + rows.length > MAX_GROUP_MEMBERS * 20) throw new HttpError(400, 'Too many members')
    if (rows.length) {
      const { error } = await db().from('chat_participants').insert(rows)
      if (error) throw new Error(error.message)
    }
    return { added: rows.length, skipped: wantedIds.length - ids.length }
  },

  async 'remove-member'(body, ctx) {
    requireUuid(body, 'chatId')
    requireUuid(body, 'userId')
    const role = await myRole(body.chatId, ctx.userId)
    requireManager(role)
    const chat = await getChat(body.chatId)
    if (body.userId === chat.owner_id) throw new HttpError(403, 'Owner cannot be removed')
    const target = await myRole(body.chatId, body.userId)
    if (target === 'admin' && role !== 'owner') throw new HttpError(403, 'Only owner can remove admins')
    await db().from('chat_participants').delete().eq('chat_id', body.chatId).eq('user_id', body.userId)
    return { success: true }
  },

  async 'set-role'(body, ctx) {
    requireUuid(body, 'chatId')
    requireUuid(body, 'userId')
    if ((await myRole(body.chatId, ctx.userId)) !== 'owner') throw new HttpError(403, 'Only owner can change roles')
    const role = body.role === 'admin' ? 'admin' : 'member'
    if (body.userId === ctx.userId) throw new HttpError(400, 'Cannot change own role')
    await myRole(body.chatId, body.userId)
    const { error } = await db().from('chat_participants').update({ role }).eq('chat_id', body.chatId).eq('user_id', body.userId)
    if (error) throw new Error(error.message)
    return { success: true }
  },

  async 'check-handle'(body) {
    let handle: string | null
    try { handle = normalizeHandle(body.handle) } catch { return { valid: false, available: false } }
    if (!handle) return { valid: false, available: false }
    const exceptId = typeof body.chatId === 'string' && UUID_RE.test(body.chatId) ? body.chatId : undefined
    return { valid: true, available: !(await handleTaken(handle, exceptId)) }
  },

  async 'search-channels'(body, ctx) {
    const query = String(body.query ?? '').trim().replace(/^@/, '').slice(0, 50)
    if (query.length < 2) return { channels: [] }
    const safe = query.replace(/[%_,()]/g, '')
    if (!safe) return { channels: [] }
    const { data, error } = await db().from('chats')
      .select('id, name, description, avatar_url, handle')
      .eq('type', 'channel').eq('is_public', true)
      .or(`name.ilike.%${safe}%,handle.ilike.%${safe}%`)
      .limit(20)
    if (error) throw new Error(error.message)
    const ids = (data ?? []).map((c) => c.id)
    const counts = await memberCounts(ids)
    const { data: joined } = ids.length
      ? await db().from('chat_participants').select('chat_id').eq('user_id', ctx.userId).in('chat_id', ids)
      : { data: [] as { chat_id: string }[] }
    const joinedSet = new Set((joined ?? []).map((r) => r.chat_id))
    return {
      channels: (data ?? []).map((c) => ({ ...c, members_count: counts.get(c.id) ?? 0, joined: joinedSet.has(c.id) })),
    }
  },

  // ───────── запрошення за посиланням (група / канал) ─────────
  // Код = chatId (16 байт, base64url → 22 символи) + підпис HMAC (12 байт → 16 символів). Без змін у БД.

  async 'invite-link'(body, ctx) {
    requireUuid(body, 'chatId')
    requireManager(await myRole(body.chatId, ctx.userId))
    const chat = await getChat(body.chatId)
    if (chat.type !== 'group' && chat.type !== 'channel') throw new HttpError(400, 'Invites are only for groups and channels')
    return { code: await inviteCode(body.chatId) }
  },

  async 'invite-info'(body, ctx) {
    const chatId = await inviteChat(body.code)
    const chat = await getChat(chatId)
    const counts = await memberCounts([chatId])
    const { data: me } = await db().from('chat_participants').select('role')
      .eq('chat_id', chatId).eq('user_id', ctx.userId).maybeSingle()
    return {
      chatId, type: chat.type, name: chat.name, description: chat.description ?? null,
      avatarUrl: chat.avatar_url ?? null, membersCount: counts.get(chatId) ?? 0, joined: !!me,
    }
  },

  async 'join-link'(body, ctx) {
    const chatId = await inviteChat(body.code)
    const chat = await getChat(chatId)
    if (chat.type !== 'group' && chat.type !== 'channel') throw new HttpError(400, 'Invites are only for groups and channels')
    const { data: me } = await db().from('chat_participants').select('role')
      .eq('chat_id', chatId).eq('user_id', ctx.userId).maybeSingle()
    if (me) return { chatId, joined: true }
    const counts = await memberCounts([chatId])
    if ((counts.get(chatId) ?? 0) + 1 > MAX_GROUP_MEMBERS * 20) throw new HttpError(400, 'Too many members')
    const { error } = await db().from('chat_participants')
      .upsert({ chat_id: chatId, user_id: ctx.userId, role: 'member' }, { onConflict: 'chat_id,user_id', ignoreDuplicates: true })
    if (error) throw new Error(error.message)
    return { chatId, joined: true }
  },

  async 'join-channel'(body, ctx) {
    requireUuid(body, 'chatId')
    const chat = await getChat(body.chatId)
    if (chat.type !== 'channel' || !chat.is_public) throw new HttpError(403, 'Channel is not public')
    const { error } = await db().from('chat_participants')
      .upsert({ chat_id: body.chatId, user_id: ctx.userId, role: 'member' }, { onConflict: 'chat_id,user_id', ignoreDuplicates: true })
    if (error) throw new Error(error.message)
    return { success: true }
  },

  async 'delete-chat'(body, ctx) {
    requireUuid(body, 'chatId')
    await rejectSystemChat(body.chatId) // офіційний канал не видаляється й не покидається
    const role = await myRole(body.chatId, ctx.userId)
    const chat = await getChat(body.chatId)
    // Особистий і секретний чат видаляються для обох; група/канал — лише власником
    if (chat.type !== 'private' && chat.type !== 'secret' && ctx.role !== 'admin' && role !== 'owner') {
      // Не власник — просто виходить із групи/каналу
      await db().from('chat_participants').delete().eq('chat_id', body.chatId).eq('user_id', ctx.userId)
      return { success: true, left: true }
    }
    const { error } = await db().from('chats').delete().eq('id', body.chatId)
    if (error) throw new Error(error.message)
    return { success: true }
  },

  async 'leave-chat'(body, ctx) {
    requireUuid(body, 'chatId')
    await rejectSystemChat(body.chatId)
    await myRole(body.chatId, ctx.userId)
    await transferOwnershipIfNeeded(body.chatId, ctx.userId)
    await db().from('chat_participants').delete().eq('chat_id', body.chatId).eq('user_id', ctx.userId)
    const counts = await memberCounts([body.chatId])
    if ((counts.get(body.chatId) ?? 0) === 0) await db().from('chats').delete().eq('id', body.chatId)
    return { success: true }
  },

  async 'toggle-pin'(body, ctx) {
    requireUuid(body, 'chatId')
    const { data: row } = await db().from('chat_participants').select('is_pinned')
      .eq('chat_id', body.chatId).eq('user_id', ctx.userId).maybeSingle()
    if (!row) throw new HttpError(403, 'Not a participant of this chat')
    const isPinned = !row.is_pinned
    // щойно закріплений — найвищий (як у Telegram); відкріплений — без позиції
    let order: number | null = null
    if (isPinned) {
      const { data: top } = await db().from('chat_participants').select('pin_order')
        .eq('user_id', ctx.userId).eq('is_pinned', true).not('pin_order', 'is', null)
        .order('pin_order', { ascending: true }).limit(1)
      order = top?.length ? Number((top[0] as any).pin_order) - 1 : 0
    }
    const { error } = await db().from('chat_participants').update({ is_pinned: isPinned, pin_order: order })
      .eq('chat_id', body.chatId).eq('user_id', ctx.userId)
    if (error) throw new Error(error.message)
    return { isPinned, pinOrder: order }
  },

  // Новий порядок закріплених: { chatIds: [зверху вниз] } — лише мої закріплені чати
  async 'reorder-pins'(body, ctx) {
    const ids = (Array.isArray(body.chatIds) ? body.chatIds : []).map(String)
      .filter((s: string) => /^[0-9a-f-]{36}$/i.test(s)).slice(0, 100)
    if (!ids.length) return { success: true }
    const { data: rows } = await db().from('chat_participants').select('chat_id')
      .eq('user_id', ctx.userId).eq('is_pinned', true).in('chat_id', ids)
    const mineIds = new Set((rows ?? []).map((r: any) => r.chat_id))
    let i = 0
    for (const id of ids) {
      if (!mineIds.has(id)) continue
      const { error } = await db().from('chat_participants').update({ pin_order: i++ })
        .eq('chat_id', id).eq('user_id', ctx.userId)
      if (error) throw new Error(error.message)
    }
    return { success: true }
  },

  async participants(body, ctx) {
    requireUuid(body, 'chatId')
    await requireParticipant(body.chatId, ctx.userId)
    const { data, error } = await db().from('chat_participants')
      .select('role, joined_at, users!inner(id, first_name, last_name, email, avatar_url, link_tag, aura_color)')
      .eq('chat_id', body.chatId)
      .order('joined_at', { ascending: true })
    if (error) throw new Error(error.message)
    const pv = await privacyOf((data ?? []).map((p: any) => p.users.id))
    const contacts = await privateContactIds(ctx.userId)
    return {
      participants: await Promise.all((data ?? []).map(async (p: any) => {
        const out: any = await decryptParticipant(p.users, p.role)
        if (!privacyAllows(privacyLevel(pv.get(p.users.id), 'email'), ctx.userId, p.users.id, contacts)) out.email = null
        return out
      })),
    }
  },

  // ───────────── секретні чати ─────────────

  async totem(body, ctx) {
    requireUuid(body, 'chatId')
    await requirePrivateChat(body.chatId, ctx.userId)
    const m = await streakMap([body.chatId], ctx.userId)
    return streakFields(m.get(body.chatId))
  },

  async 'totem-rename'(body, ctx) {
    requireUuid(body, 'chatId')
    await requirePrivateChat(body.chatId, ctx.userId)
    const name = String(body.name ?? '').replace(/[\u0000-\u001f\u007f]/g, '').trim()
    if (!name || [...name].length > 20) throw new HttpError(400, 'Name must be 1–20 characters')
    const { data } = await db().from('chat_totems').update({ name }).eq('chat_id', body.chatId).select('chat_id')
    if (!data?.length) throw new HttpError(404, 'Totem has not hatched yet')
    return { name }
  },

  async 'secret-start'(body, ctx) {
    requireUuid(body, 'partnerId')
    const pubKey = cleanPubKey(body.pubKey)
    const deviceId = cleanDevice(body.deviceId)
    if (body.partnerId === ctx.userId) throw new HttpError(400, 'Cannot start a secret chat with yourself')
    if (!(await existingUserIds([body.partnerId])).length) throw new HttpError(404, 'User not found')
    const { data: blocks } = await db().from('user_blocks').select('id')
      .or(`and(blocker_id.eq.${body.partnerId},blocked_id.eq.${ctx.userId}),and(blocker_id.eq.${ctx.userId},blocked_id.eq.${body.partnerId})`)
      .limit(1)
    if (blocks?.length) throw new HttpError(403, 'BLOCKED')

    const chatId = await insertChat({ type: 'secret', is_group: false, name: 'secret', owner_id: ctx.userId, secret_state: 'pending' },
      ctx.userId, [body.partnerId])
    // У секретному чаті ролей немає — обидва звичайні учасники
    await db().from('chat_participants').update({ role: 'member' }).eq('chat_id', chatId)
    await db().from('chat_participants').update({ secret_pub: pubKey, secret_device: deviceId })
      .eq('chat_id', chatId).eq('user_id', ctx.userId)
    return { chatId }
  },

  async 'secret-accept'(body, ctx) {
    requireUuid(body, 'chatId')
    const pubKey = cleanPubKey(body.pubKey)
    const deviceId = cleanDevice(body.deviceId)
    const chat = await getSecretChat(body.chatId, ctx.userId)
    const { data: me } = await db().from('chat_participants').select('secret_pub, secret_device')
      .eq('chat_id', body.chatId).eq('user_id', ctx.userId).single()
    if (me?.secret_pub && me.secret_device !== deviceId) throw new HttpError(409, 'OTHER_DEVICE')
    if (!me?.secret_pub) {
      // Лише якщо ключ ще не задано — гонка двох пристроїв не перезапише перший
      const { data } = await db().from('chat_participants').update({ secret_pub: pubKey, secret_device: deviceId })
        .eq('chat_id', body.chatId).eq('user_id', ctx.userId).is('secret_pub', null).select('chat_id')
      if (!data?.length) throw new HttpError(409, 'OTHER_DEVICE')
    }
    if (chat.secret_state !== 'active') await db().from('chats').update({ secret_state: 'active' }).eq('id', body.chatId)
    return { state: 'active' }
  },

  async 'secret-info'(body, ctx) {
    requireUuid(body, 'chatId')
    const chat = await getSecretChat(body.chatId, ctx.userId)
    const { data: parts } = await db().from('chat_participants').select('user_id, secret_pub, secret_device').eq('chat_id', body.chatId)
    const me = (parts ?? []).find((p: any) => p.user_id === ctx.userId)
    const other = (parts ?? []).find((p: any) => p.user_id !== ctx.userId)
    return {
      state: chat.secret_state ?? 'pending',
      ttl: chat.secret_ttl ?? 0,
      initiatorId: chat.owner_id,
      partnerId: other?.user_id ?? null,
      myPub: me?.secret_pub ?? null,
      myDevice: me?.secret_device ?? null,
      partnerPub: other?.secret_pub ?? null,
    }
  },

  async 'secret-ttl'(body, ctx) {
    requireUuid(body, 'chatId')
    const ttl = Number(body.ttl)
    if (![0, 5, 30, 60, 3600, 86400].includes(ttl)) throw new HttpError(400, 'Invalid ttl')
    await getSecretChat(body.chatId, ctx.userId)
    await db().from('chats').update({ secret_ttl: ttl }).eq('id', body.chatId)
    // Службове повідомлення в чаті — обидва бачать, що таймер змінився (вміст — не секрет)
    await db().from('messages').insert({
      chat_id: body.chatId,
      sender_id: ctx.userId,
      content: await encryptMessage(`SECRET_TTL:${ttl}`),
    })
    return { ttl }
  },

  async notes(_body, ctx) {
    return { chatId: await ensureNotesChat(ctx.userId) }
  },

  async 'my-chat-ids'(_body, ctx) {
    const { data, error } = await db().from('chat_participants').select('chat_id').eq('user_id', ctx.userId)
    if (error) throw new Error(error.message)
    return { chatIds: (data ?? []).map((r) => r.chat_id) }
  },

  async 'block-user'(body, ctx) {
    requireUuid(body, 'blockedId')
    if (body.blockedId === ctx.userId) throw new HttpError(400, 'Cannot block yourself')
    const { error } = await db().from('user_blocks').upsert({
      blocker_id: ctx.userId,
      blocked_id: body.blockedId,
      reason_enc: await encryptUser(body.reason ? String(body.reason).slice(0, 500) : 'blocked'),
    }, { onConflict: 'blocker_id,blocked_id' })
    if (error) throw new Error(error.message)
    return { success: true }
  },

  async 'blocked-list'(_body, ctx) {
    const { data, error } = await db().from('user_blocks')
      .select('created_at, users!user_blocks_blocked_id_fkey(id, first_name, last_name, email, avatar_url, link_tag, aura_color)')
      .eq('blocker_id', ctx.userId)
    if (error) {
      // запасний шлях, якщо назва зовнішнього ключа інша
      const { data: rows } = await db().from('user_blocks').select('blocked_id, created_at').eq('blocker_id', ctx.userId)
      const ids = (rows ?? []).map((r) => r.blocked_id)
      if (!ids.length) return { users: [] }
      const { data: us } = await db().from('users').select('id, first_name, last_name, email, avatar_url, link_tag, aura_color').in('id', ids)
      return { users: await Promise.all((us ?? []).map((u) => decryptParticipant(u))) }
    }
    return { users: await Promise.all((data ?? []).filter((r: any) => r.users).map((r: any) => decryptParticipant(r.users))) }
  },

  async 'set-mute'(body, ctx) {
    requireUuid(body, 'chatId')
    await myRole(body.chatId, ctx.userId)
    let until: string | null = null
    if (body.until === 'forever') until = '9999-12-31T00:00:00Z'
    else if (body.until) {
      const t = Date.parse(String(body.until))
      if (Number.isNaN(t)) throw new HttpError(400, 'Invalid until')
      until = new Date(t).toISOString()
    }
    const { error } = await db().from('chat_participants').update({ muted_until: until })
      .eq('chat_id', body.chatId).eq('user_id', ctx.userId)
    if (error) throw new Error(error.message)
    return { mutedUntil: until }
  },

  // Архів — особисте: чат зникає з основного списку (і відкріплюється), лишаючись у розділі «Архів»
  async 'set-archive'(body, ctx) {
    requireUuid(body, 'chatId')
    await myRole(body.chatId, ctx.userId)
    const archived = body.archived === true || body.archived === 'true'
    const patch: Record<string, unknown> = { is_archived: archived }
    if (archived) { patch.is_pinned = false; patch.pin_order = null }
    const { error } = await db().from('chat_participants').update(patch)
      .eq('chat_id', body.chatId).eq('user_id', ctx.userId)
    if (error) throw new Error(error.message)
    return { isArchived: archived }
  },

  async 'clear-history'(body, ctx) {
    requireUuid(body, 'chatId')
    await myRole(body.chatId, ctx.userId)
    const chat = await getChat(body.chatId)
    if (body.forEveryone === true || body.forEveryone === 'true') {
      // Для обох — лише в особистому чаті (у групах/каналах чужі повідомлення не наші)
      if (chat.type !== 'private') throw new HttpError(403, 'Only private chats can be cleared for everyone')
      const { error } = await db().from('messages').delete().eq('chat_id', body.chatId)
      if (error) throw new Error(error.message)
      return { success: true, forEveryone: true }
    }
    const { error } = await db().from('chat_participants').update({ cleared_at: new Date().toISOString() })
      .eq('chat_id', body.chatId).eq('user_id', ctx.userId)
    if (error) throw new Error(error.message)
    return { success: true, forEveryone: false }
  },

  async 'unblock-user'(body, ctx) {
    requireUuid(body, 'blockedId')
    const { error } = await db().from('user_blocks').delete().eq('blocker_id', ctx.userId).eq('blocked_id', body.blockedId)
    if (error) throw new Error(error.message)
    return { success: true }
  },

  async 'is-blocked'(body, ctx) {
    requireUuid(body, 'partnerId')
    const { data, error } = await db().from('user_blocks').select('blocker_id')
      .or(`and(blocker_id.eq.${body.partnerId},blocked_id.eq.${ctx.userId}),and(blocker_id.eq.${ctx.userId},blocked_id.eq.${body.partnerId})`)
    if (error) throw new Error(error.message)
    const rows = data ?? []
    return {
      blockedByPartner: rows.some((r) => r.blocker_id === body.partnerId),
      blockedByMe: rows.some((r) => r.blocker_id === ctx.userId),
      inboxClosed: ctx.role !== 'admin' && await isLinkUpAdmin(body.partnerId), // адміністратору писати не можна
    }
  },

  async report(body, ctx) {
    requireUuid(body, 'chatId')
    required(body, 'reason')
    if (body.messageId) requireUuid(body, 'messageId')
    await requireParticipant(body.chatId, ctx.userId)
    if (body.messageId) {
      const { data: m } = await db().from('messages').select('id').eq('id', body.messageId).eq('chat_id', body.chatId).maybeSingle()
      if (!m) throw new HttpError(404, 'Message not found in this chat')
    }
    const { error } = await db().from('moderation_flags').insert({
      chat_id: body.chatId,
      message_id: body.messageId || null,
      flagged_by: ctx.userId,
      reason: String(body.reason).slice(0, 1000),
      status: 'pending',
    })
    if (error) throw new Error(error.message)
    return { success: true }
  },
})

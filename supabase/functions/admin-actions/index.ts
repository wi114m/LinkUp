// admin-actions — адмін-панель. Кожен виклик вимагає сесію користувача з system_role = 'admin'.
//
// Actions:
//   analytics          → { users_online, messages_today, pending_reports, total_users, total_chats, banned_users }
//   chat-types         → { stats: { private: n, group: n, channel: n } }
//   users              → { users[] }
//   ban                { userId, reason?, days? }
//   unban              { userId }
//   reports            → { reports[] }
//   update-report      { reportId, status }        status: pending | resolved | dismissed
//   delete-message     { messageId }
//   delete-chat        { chatId }
//   broadcast-create   { title, content, type? }
//   broadcast-delete   { broadcastId }
//   release-list       → { releases[] }  (усі версії, разом з неопублікованими)
//   release-upload-url { fileName }  → { signedUrl, path, publicUrl }  (PUT файлу напряму в Storage app-updates)
//   release-publish    { version, notes?, path | url, critical?, minSupported?, channel?, rollout?, published?, announce? }
//                      → { release }  сервер сам завантажує файл, перевіряє що це JAR/EXE, рахує sha256 і розмір
//   release-set        { id, published?, rollout?, critical?, minSupported?, notes? }

import {
  Ctx, db, decryptUser, HttpError, required, requireAdmin, requireUuid, serveActions,
} from '../_shared/common.ts'

const REPORT_STATUSES = new Set(['pending', 'resolved', 'dismissed', 'reviewed'])
const BROADCAST_TYPES = new Set(['INFO', 'WARNING', 'UPDATE', 'CRITICAL', 'SUCCESS'])
const SEMVER = /^\d+\.\d+\.\d+(-[0-9A-Za-z.]+)?$/
const RELEASE_BUCKET = 'app-updates'
const RELEASE_COLUMNS = 'id, version, release_notes, download_url, is_critical, created_at, sha256, size_bytes, min_supported, channel, published, rollout'

function publicReleaseUrl(path: string): string {
  return `${Deno.env.get('SUPABASE_URL')}/storage/v1/object/public/${RELEASE_BUCKET}/${path.split('/').map(encodeURIComponent).join('/')}`
}

/** Шлях у бакеті з публічної адреси (лише наш Storage). */
function releasePathFromUrl(url: string): string | null {
  const prefix = `${Deno.env.get('SUPABASE_URL')}/storage/v1/object/public/${RELEASE_BUCKET}/`
  return url.startsWith(prefix) ? decodeURIComponent(url.slice(prefix.length)) : null
}

async function sha256HexBytes(bytes: Uint8Array<ArrayBuffer>): Promise<string> {
  const d = await crypto.subtle.digest('SHA-256', bytes)
  return Array.from(new Uint8Array(d)).map((b) => b.toString(16).padStart(2, '0')).join('')
}

async function count(table: string, apply?: (q: any) => any): Promise<number> {
  let q = db().from(table).select('*', { count: 'exact', head: true })
  if (apply) q = apply(q)
  const { count: c, error } = await q
  if (error) throw new Error(error.message)
  return c ?? 0
}

function withAdmin(fn: (body: Record<string, any>, ctx: Ctx) => Promise<unknown>) {
  return async (body: Record<string, any>, ctx: Ctx) => {
    requireAdmin(ctx)
    return fn(body, ctx)
  }
}

serveActions('admin-actions', {
  analytics: withAdmin(async () => {
    const now = new Date()
    const fiveMinAgo = new Date(now.getTime() - 5 * 60_000).toISOString()
    const startOfDay = new Date(Date.UTC(now.getUTCFullYear(), now.getUTCMonth(), now.getUTCDate())).toISOString()
    const [users_online, messages_today, pending_reports, total_users, total_chats, banned_users] = await Promise.all([
      count('user_status', (q) => q.gt('last_seen', fiveMinAgo)),
      count('messages', (q) => q.gte('created_at', startOfDay)),
      count('moderation_flags', (q) => q.eq('status', 'pending')),
      count('users'),
      count('chats'),
      count('users', (q) => q.gt('banned_until', now.toISOString())),
    ])
    return { users_online, messages_today, pending_reports, total_users, total_chats, banned_users }
  }),

  'chat-types': withAdmin(async () => {
    const { data, error } = await db().from('chats').select('type')
    if (error) throw new Error(error.message)
    const stats: Record<string, number> = {}
    for (const r of data ?? []) stats[r.type ?? 'private'] = (stats[r.type ?? 'private'] ?? 0) + 1
    return { stats }
  }),

  users: withAdmin(async (_body, ctx) => {
    const { data, error } = await db().from('users')
      .select('id, email, first_name, last_name, avatar_url, created_at, banned_until, ban_reason, system_role')
      .neq('id', ctx.userId)
      .order('created_at', { ascending: false })
      .limit(1000)
    if (error) throw new Error(error.message)
    const users = await Promise.all((data ?? []).map(async (u) => ({
      id: u.id,
      email: await decryptUser(u.email),
      first_name: await decryptUser(u.first_name),
      last_name: await decryptUser(u.last_name),
      avatar_url: u.avatar_url,
      created_at: u.created_at,
      banned_until: u.banned_until,
      ban_reason: u.ban_reason,
      system_role: u.system_role,
    })))
    return { users }
  }),

  ban: withAdmin(async (body, ctx) => {
    requireUuid(body, 'userId')
    if (body.userId === ctx.userId) throw new HttpError(400, 'Cannot ban yourself')
    const days = Number(body.days) > 0 ? Number(body.days) : 3650
    const until = new Date(Date.now() + days * 86_400_000).toISOString()
    const { data, error } = await db().from('users')
      .update({ banned_until: until, ban_reason: body.reason ? String(body.reason) : 'Заблоковано адміністратором' })
      .eq('id', body.userId).select('id')
    if (error) throw new Error(error.message)
    if (!data?.length) throw new HttpError(404, 'User not found')
    // Забанений одразу втрачає всі сесії
    await db().from('sessions').update({ revoked_at: new Date().toISOString() }).eq('user_id', body.userId).is('revoked_at', null)
    return { success: true, bannedUntil: until }
  }),

  unban: withAdmin(async (body) => {
    requireUuid(body, 'userId')
    const { error } = await db().from('users').update({ banned_until: null, ban_reason: null }).eq('id', body.userId)
    if (error) throw new Error(error.message)
    return { success: true }
  }),

  reports: withAdmin(async () => {
    const { data, error } = await db().from('moderation_flags')
      .select('id, chat_id, message_id, reason, created_at, users!flagged_by(email)')
      .eq('status', 'pending')
      .order('created_at', { ascending: true })
    if (error) throw new Error(error.message)
    const reports = await Promise.all((data ?? []).map(async (f: any) => ({
      id: f.id,
      chat_id: f.chat_id,
      message_id: f.message_id,
      reason: f.reason,
      created_at: f.created_at,
      reporter_email: f.users?.email ? await decryptUser(f.users.email) : 'Системний фільтр',
    })))
    return { reports }
  }),

  'update-report': withAdmin(async (body) => {
    requireUuid(body, 'reportId')
    required(body, 'status')
    const status = String(body.status).toLowerCase()
    if (!REPORT_STATUSES.has(status)) throw new HttpError(400, 'Invalid status')
    const { error } = await db().from('moderation_flags').update({ status }).eq('id', body.reportId)
    if (error) throw new Error(error.message)
    return { success: true }
  }),

  'delete-message': withAdmin(async (body) => {
    requireUuid(body, 'messageId')
    const { error } = await db().from('messages').delete().eq('id', body.messageId)
    if (error) throw new Error(error.message)
    return { success: true }
  }),

  'delete-chat': withAdmin(async (body) => {
    requireUuid(body, 'chatId')
    const { error } = await db().from('chats').delete().eq('id', body.chatId)
    if (error) throw new Error(error.message)
    return { success: true }
  }),

  'broadcast-create': withAdmin(async (body, ctx) => {
    required(body, 'title', 'content')
    const type = body.type ? String(body.type).toUpperCase() : 'INFO'
    const { data, error } = await db().from('system_broadcasts').insert({
      title: String(body.title).slice(0, 200),
      content: String(body.content).slice(0, 5000),
      type: BROADCAST_TYPES.has(type) ? type : 'INFO',
      created_by: ctx.userId,
    }).select('id').single()
    if (error) throw new Error(error.message)
    return { id: data.id }
  }),

  'release-list': withAdmin(async () => {
    const { data, error } = await db().from('app_versions').select(RELEASE_COLUMNS).order('id', { ascending: false }).limit(50)
    if (error) throw new Error(error.message)
    return { releases: data ?? [] }
  }),

  'release-upload-url': withAdmin(async (body) => {
    required(body, 'fileName')
    const name = String(body.fileName).replace(/[^A-Za-z0-9._-]/g, '_').slice(-80)
    if (!/\.(jar|exe)$/i.test(name)) throw new HttpError(400, 'ONLY_JAR_OR_EXE')
    const path = `releases/${new Date().toISOString().slice(0, 10)}-${crypto.randomUUID().slice(0, 8)}/${name}`
    const { data, error } = await db().storage.from(RELEASE_BUCKET).createSignedUploadUrl(path)
    if (error) throw new Error(error.message)
    return { signedUrl: data.signedUrl, path: data.path ?? path, publicUrl: publicReleaseUrl(data.path ?? path) }
  }),

  'release-publish': withAdmin(async (body, ctx) => {
    required(body, 'version')
    const version = String(body.version).trim()
    if (!SEMVER.test(version)) throw new HttpError(400, 'BAD_VERSION')
    const minSupported = body.minSupported ? String(body.minSupported).trim() : null
    if (minSupported && !SEMVER.test(minSupported)) throw new HttpError(400, 'BAD_MIN_VERSION')
    const channel = body.channel === 'beta' ? 'beta' : 'stable'
    const rollout = Math.min(100, Math.max(1, Math.round(Number(body.rollout ?? 100)) || 100))

    const path = body.path ? String(body.path) : body.url ? releasePathFromUrl(String(body.url)) : null
    if (!path) throw new HttpError(400, 'FILE_REQUIRED')   // лише файли з нашого бакета
    const { data: blob, error: dlErr } = await db().storage.from(RELEASE_BUCKET).download(path)
    if (dlErr || !blob) throw new HttpError(404, 'FILE_NOT_FOUND')
    const bytes = new Uint8Array(await blob.arrayBuffer())
    const isZip = bytes[0] === 0x50 && bytes[1] === 0x4b          // JAR = ZIP («PK»)
    const isExe = bytes[0] === 0x4d && bytes[1] === 0x5a          // EXE («MZ»)
    if (!(isZip || isExe) || bytes.length < 1024) throw new HttpError(400, 'NOT_AN_APP_FILE')

    const row = {
      version, channel, rollout,
      release_notes: body.notes ? String(body.notes).slice(0, 4000) : null,
      download_url: publicReleaseUrl(path),
      is_critical: !!body.critical,
      min_supported: minSupported,
      published: body.published !== false,
      sha256: await sha256HexBytes(bytes),
      size_bytes: bytes.length,
      published_by: ctx.userId,
    }
    const { data, error } = await db().from('app_versions').insert(row).select(RELEASE_COLUMNS).single()
    if (error) throw new HttpError(error.code === '23505' ? 409 : 500, error.code === '23505' ? 'VERSION_EXISTS' : error.message)

    if (body.announce && row.published) {
      await db().from('system_broadcasts').insert({
        title: `LinkUp ${version}`,
        content: (row.release_notes ?? '').slice(0, 5000) || `Доступна нова версія ${version}`,
        type: row.is_critical ? 'CRITICAL' : 'UPDATE',
        created_by: ctx.userId,
      })
    }
    return { release: data }
  }),

  'release-set': withAdmin(async (body) => {
    required(body, 'id')
    const patch: Record<string, unknown> = {}
    if (typeof body.published === 'boolean') patch.published = body.published
    if (body.rollout != null) patch.rollout = Math.min(100, Math.max(1, Math.round(Number(body.rollout)) || 100))
    if (typeof body.critical === 'boolean') patch.is_critical = body.critical
    if ('minSupported' in body) {
      const m = body.minSupported ? String(body.minSupported).trim() : null
      if (m && !SEMVER.test(m)) throw new HttpError(400, 'BAD_MIN_VERSION')
      patch.min_supported = m
    }
    if ('notes' in body) patch.release_notes = body.notes ? String(body.notes).slice(0, 4000) : null
    if (!Object.keys(patch).length) throw new HttpError(400, 'Nothing to update')
    const { data, error } = await db().from('app_versions').update(patch).eq('id', Number(body.id)).select(RELEASE_COLUMNS).maybeSingle()
    if (error) throw new Error(error.message)
    if (!data) throw new HttpError(404, 'Release not found')
    return { release: data }
  }),

  'broadcast-delete': withAdmin(async (body) => {
    requireUuid(body, 'broadcastId')
    const { error } = await db().from('system_broadcasts').delete().eq('id', body.broadcastId)
    if (error) throw new Error(error.message)
    return { success: true }
  }),
})

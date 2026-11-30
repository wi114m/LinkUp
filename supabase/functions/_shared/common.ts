// Спільні утиліти для всіх Edge Functions LinkUp.
// Криптографія сумісна з login / register / get-messages / send-message:
//  - поля користувача: AES-256-GCM, ключ PBKDF2(ENCRYPTION_MASTER_PASSWORD, ENCRYPTION_SALT, 310000)
//  - контент повідомлень: AES-256-GCM, сирий ключ MESSAGE_ENCRYPTION_KEY (base64)
//  - email_hash: HMAC-SHA256(lowercase(trim(email)), HMAC_EMAIL_SECRET) у base64

import { createClient, SupabaseClient } from 'jsr:@supabase/supabase-js@2'

export const corsHeaders = {
  'Access-Control-Allow-Origin': '*',
  'Access-Control-Allow-Headers': 'authorization, x-client-info, apikey, content-type, x-session-token',
}

export function json(data: unknown, status = 200): Response {
  return new Response(JSON.stringify(data), {
    status,
    headers: { ...corsHeaders, 'Content-Type': 'application/json' },
  })
}

export function fail(message: string, status = 400): Response {
  return json({ error: message }, status)
}

/** Помилка, яку handler перетворює у відповідь з потрібним статусом. */
export class HttpError extends Error {
  constructor(public status: number, message: string) {
    super(message)
  }
}

let _db: SupabaseClient | null = null
export function db(): SupabaseClient {
  if (!_db) {
    _db = createClient(Deno.env.get('SUPABASE_URL')!, Deno.env.get('SERVICE_ROLE_KEY')!)
  }
  return _db
}

// ─────────────────────────────────────────────────────────────
// Сесії
// ─────────────────────────────────────────────────────────────
export const SESSION_TTL_DAYS = 30
export const SESSION_TTL_SHORT_HOURS = 24 // без "запам'ятати мене"

export interface Ctx {
  userId: string
  sessionId: string
  role: string
  emailHash: string
  /** Коли створено сесію — для дій, які дозволені лише одразу після входу через пошту. */
  sessionCreatedAt: string
}

export async function sha256Hex(text: string): Promise<string> {
  const d = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(text))
  return Array.from(new Uint8Array(d)).map((b) => b.toString(16).padStart(2, '0')).join('')
}

/** Криптостійкий випадковий токен (base64url). */
export function randomToken(bytes = 32): string {
  const buf = crypto.getRandomValues(new Uint8Array(bytes))
  return b64encode(buf).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '')
}

/** Створює сесію і повертає відкритий токен (у БД лише хеш). */
/**
 * Створює сесію і повертає відкритий токен (у БД лише хеш). Записує подію безпеки «новий вхід»,
 * яку інші пристрої користувача показують як сповіщення (security_events).
 */
export async function createSession(userId: string, deviceInfo?: unknown, remember = true,
                                    kind: 'login' | 'register' | 'qr' = 'login'): Promise<string> {
  const token = randomToken()
  const ttlMs = remember ? SESSION_TTL_DAYS * 86_400_000 : SESSION_TTL_SHORT_HOURS * 3_600_000
  const device = deviceInfo ? String(deviceInfo).slice(0, 200) : null
  const { data, error } = await db().from('sessions').insert({
    user_id: userId,
    token_hash: await sha256Hex(token),
    device_info: device,
    expires_at: new Date(Date.now() + ttlMs).toISOString(),
  }).select('id').maybeSingle()
  if (error) throw new Error(error.message)
  // Сповіщення не має ламати вхід: помилку лише логуємо
  const { error: evErr } = await db().from('security_events')
    .insert({ user_id: userId, kind, session_id: data?.id ?? null, device_info: device })
  if (evErr) console.error('[security_events] insert:', evErr.message)
  return token
}

/** Перевіряє токен сесії із заголовка x-session-token. Кидає 401/403. */
export async function requireSession(req: Request): Promise<Ctx> {
  const token = req.headers.get('x-session-token')
  if (!token || token.length < 20) throw new HttpError(401, 'SESSION_INVALID')

  const { data: s } = await db().from('sessions')
    .select('id, user_id, created_at, expires_at, revoked_at, last_used_at, users!inner(system_role, banned_until, email_hash)')
    .eq('token_hash', await sha256Hex(token))
    .maybeSingle()
  if (!s || s.revoked_at || new Date(s.expires_at) < new Date()) throw new HttpError(401, 'SESSION_INVALID')

  const u = (s as any).users
  if (u.banned_until && new Date(u.banned_until) > new Date()) throw new HttpError(403, 'ACCOUNT_BANNED')

  // Продовжуємо "ковзну" сесію не частіше ніж раз на годину
  if (Date.now() - new Date(s.last_used_at).getTime() > 3_600_000) {
    const totalTtl = new Date(s.expires_at).getTime() - new Date(s.last_used_at).getTime()
    await db().from('sessions').update({
      last_used_at: new Date().toISOString(),
      expires_at: new Date(Date.now() + Math.min(totalTtl, SESSION_TTL_DAYS * 86_400_000)).toISOString(),
    }).eq('id', s.id)
  }
  return { userId: s.user_id, sessionId: s.id, role: u.system_role ?? 'user', emailHash: u.email_hash, sessionCreatedAt: s.created_at }
}

// ─────────────────────────────────────────────────────────────
// Квитки підтвердження email (видаються після правильного коду)
// ─────────────────────────────────────────────────────────────
export async function issueTicket(emailHash: string): Promise<string> {
  const ticket = randomToken()
  const { error } = await db().from('auth_tickets').insert({ email_hash: emailHash, ticket_hash: await sha256Hex(ticket) })
  if (error) throw new Error(error.message)
  return ticket
}

/** Одноразово використовує квиток для email. Кидає 401, якщо він недійсний. */
export async function consumeTicket(email: unknown, ticket: unknown): Promise<string> {
  if (!email || !ticket) throw new HttpError(401, 'TICKET_INVALID')
  const emailHash = await hashEmail(String(email))
  const { data } = await db().from('auth_tickets')
    .update({ used_at: new Date().toISOString() })
    .eq('ticket_hash', await sha256Hex(String(ticket)))
    .eq('email_hash', emailHash)
    .is('used_at', null)
    .gt('expires_at', new Date().toISOString())
    .select('id')
  if (!data?.length) throw new HttpError(401, 'TICKET_INVALID')
  return emailHash
}

type Handler = (body: Record<string, any>, ctx: Ctx, req: Request) => Promise<unknown>
type PublicHandler = (body: Record<string, any>, ctx: null, req: Request) => Promise<unknown>

/**
 * Обгортка з action-маршрутизацією. Тіло: { action: string, ...params }.
 * Усі дії вимагають сесію, крім перелічених у publicActions.
 */
export function serveActions(
  name: string,
  actions: Record<string, Handler>,
  publicActions: Record<string, PublicHandler> = {},
) {
  Deno.serve(async (req) => {
    if (req.method === 'OPTIONS') return new Response('ok', { headers: corsHeaders })
    let action = '?'
    try {
      const body = await req.json().catch(() => ({}))
      action = String(body?.action ?? '')
      if (publicActions[action]) return json((await publicActions[action](body, null, req)) ?? { success: true })
      const handler = actions[action]
      if (!handler) return fail(`Unknown action: ${action}`, 400)
      const ctx = await requireSession(req)
      return json((await handler(body, ctx, req)) ?? { success: true })
    } catch (e) {
      if (e instanceof HttpError) return fail(e.message, e.status)
      console.error(`[${name}:${action}] Error:`, (e as Error).message)
      return fail('Internal server error', 500)
    }
  })
}

/** Заглушка для старих функцій, які замінено новими. */
export function serveGone(replacement: string) {
  Deno.serve((req) => {
    if (req.method === 'OPTIONS') return new Response('ok', { headers: corsHeaders })
    return fail(`Gone. Use ${replacement}`, 410)
  })
}

export function required(body: Record<string, any>, ...keys: string[]) {
  for (const k of keys) {
    const v = body[k]
    if (v === undefined || v === null || (typeof v === 'string' && v.trim() === '')) {
      throw new HttpError(400, `${k} required`)
    }
  }
}

const UUID_RE = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i
export function requireUuid(body: Record<string, any>, ...keys: string[]) {
  required(body, ...keys)
  for (const k of keys) {
    if (!UUID_RE.test(String(body[k]))) throw new HttpError(400, `${k} must be uuid`)
  }
}

// ─────────────────────────────────────────────────────────────
// base64 / hex
// ─────────────────────────────────────────────────────────────
export function b64encode(bytes: Uint8Array): string {
  let s = ''
  for (let i = 0; i < bytes.length; i += 0x8000) {
    s += String.fromCharCode(...bytes.subarray(i, i + 0x8000))
  }
  return btoa(s)
}
export function b64decode(b64: string): Uint8Array<ArrayBuffer> {
  const bin = atob(b64)
  const bytes = new Uint8Array(new ArrayBuffer(bin.length))
  for (let i = 0; i < bin.length; i++) bytes[i] = bin.charCodeAt(i)
  return bytes
}
function hexToBytes(hex: string): Uint8Array<ArrayBuffer> {
  const bytes = new Uint8Array(new ArrayBuffer(hex.length / 2))
  for (let i = 0; i < hex.length; i += 2) bytes[i / 2] = parseInt(hex.substring(i, i + 2), 16)
  return bytes
}

// ─────────────────────────────────────────────────────────────
// HMAC email hash
// ─────────────────────────────────────────────────────────────
export async function hashEmail(email: string): Promise<string> {
  const enc = new TextEncoder()
  const key = await crypto.subtle.importKey(
    'raw', enc.encode(Deno.env.get('HMAC_EMAIL_SECRET')!),
    { name: 'HMAC', hash: 'SHA-256' }, false, ['sign'],
  )
  const sig = await crypto.subtle.sign('HMAC', key, enc.encode(email.toLowerCase().trim()))
  return b64encode(new Uint8Array(sig))
}

// ─────────────────────────────────────────────────────────────
// Поля користувача (PBKDF2-ключ, повільний — кешується на інстанс)
// ─────────────────────────────────────────────────────────────
let userKey: CryptoKey | null = null
async function getUserKey(): Promise<CryptoKey> {
  if (userKey) return userKey
  const enc = new TextEncoder()
  const material = await crypto.subtle.importKey(
    'raw', enc.encode(Deno.env.get('ENCRYPTION_MASTER_PASSWORD')!), 'PBKDF2', false, ['deriveKey'],
  )
  userKey = await crypto.subtle.deriveKey(
    { name: 'PBKDF2', salt: hexToBytes(Deno.env.get('ENCRYPTION_SALT')!), iterations: 310000, hash: 'SHA-256' },
    material, { name: 'AES-GCM', length: 256 }, false, ['encrypt', 'decrypt'],
  )
  return userKey
}

async function aesEncrypt(key: CryptoKey, plain: string): Promise<string> {
  const iv = crypto.getRandomValues(new Uint8Array(12))
  const ct = await crypto.subtle.encrypt({ name: 'AES-GCM', iv, tagLength: 128 }, key, new TextEncoder().encode(plain))
  const out = new Uint8Array(12 + ct.byteLength)
  out.set(iv, 0)
  out.set(new Uint8Array(ct), 12)
  return b64encode(out)
}

async function aesDecrypt(key: CryptoKey, b64: string): Promise<string> {
  const raw = b64decode(b64)
  const pt = await crypto.subtle.decrypt({ name: 'AES-GCM', iv: raw.slice(0, 12), tagLength: 128 }, key, raw.slice(12))
  return new TextDecoder().decode(pt)
}

export async function encryptUser(plain: string | null | undefined): Promise<string | null> {
  if (plain === null || plain === undefined || plain === '') return null
  return aesEncrypt(await getUserKey(), plain)
}

export async function decryptUser(b64: string | null | undefined): Promise<string | null> {
  if (!b64) return null
  try {
    return await aesDecrypt(await getUserKey(), b64)
  } catch {
    return null
  }
}

// ─────────────────────────────────────────────────────────────
// Контент повідомлень (швидкий сирий ключ)
// ─────────────────────────────────────────────────────────────
let msgKey: CryptoKey | null = null
async function getMessageKey(): Promise<CryptoKey> {
  if (msgKey) return msgKey
  msgKey = await crypto.subtle.importKey(
    'raw', b64decode(Deno.env.get('MESSAGE_ENCRYPTION_KEY')!), { name: 'AES-GCM' }, false, ['encrypt', 'decrypt'],
  )
  return msgKey
}

export async function encryptMessage(plain: string): Promise<string> {
  return aesEncrypt(await getMessageKey(), plain)
}

export async function decryptMessage(b64: string | null | undefined): Promise<string> {
  if (!b64) return ''
  try {
    return await aesDecrypt(await getMessageKey(), b64)
  } catch {
    return b64
  }
}

// ─────────────────────────────────────────────────────────────
// Хеш секретів (PIN, хмарний пароль)
//
// v2 (поточний):  "v2$" + salt:PBKDF2-SHA256(HMAC(AUTH_PEPPER, секрет), salt, 310 000)
//   «Перець» AUTH_PEPPER живе лише в секретах Edge Functions, не в базі. Тому злита база сама по собі
//   не дає перебрати 4–6-значний PIN офлайн (аналог апаратного ключа Secure Enclave в Apple).
// v1 (старий):   salt:PBKDF2-SHA256(секрет) — лише перевіряється; після вдалої перевірки викликач
//   перезаписує хеш у v2 (needsRehash), тож користувачі переходять непомітно.
// ─────────────────────────────────────────────────────────────
const SECRET_V2 = 'v2$'

async function pepper(secret: string): Promise<Uint8Array> {
  const key = Deno.env.get('AUTH_PEPPER')
  if (!key) throw new Error('AUTH_PEPPER is not configured')
  const k = await crypto.subtle.importKey('raw', new TextEncoder().encode(key), { name: 'HMAC', hash: 'SHA-256' }, false, ['sign'])
  return new Uint8Array(await crypto.subtle.sign('HMAC', k, new TextEncoder().encode(secret)))
}

async function pbkdf2(material: Uint8Array, salt: Uint8Array): Promise<Uint8Array> {
  const key = await crypto.subtle.importKey('raw', material, 'PBKDF2', false, ['deriveBits'])
  return new Uint8Array(await crypto.subtle.deriveBits({ name: 'PBKDF2', salt, iterations: 310000, hash: 'SHA-256' }, key, 256))
}

function constantTimeEqual(a: Uint8Array, b: Uint8Array): boolean {
  if (a.length !== b.length) return false
  let diff = 0
  for (let i = 0; i < a.length; i++) diff |= a[i] ^ b[i]
  return diff === 0
}

export async function hashSecret(secret: string): Promise<string> {
  const salt = crypto.getRandomValues(new Uint8Array(16))
  const bits = await pbkdf2(await pepper(secret), salt)
  return `${SECRET_V2}${b64encode(salt)}:${b64encode(bits)}`
}

/** Перевіряє секрет проти збереженого хешу (v2 або старого v1), порівняння за сталий час. */
export async function verifySecret(secret: string, stored: string | null | undefined): Promise<boolean> {
  if (!stored || !stored.includes(':')) return false
  const v2 = stored.startsWith(SECRET_V2)
  const [saltB64, hashB64] = (v2 ? stored.slice(SECRET_V2.length) : stored).split(':')
  try {
    const material = v2 ? await pepper(secret) : new TextEncoder().encode(secret)
    return constantTimeEqual(await pbkdf2(material, b64decode(saltB64)), b64decode(hashB64))
  } catch {
    return false
  }
}

/** Хеш у старому форматі — після вдалої перевірки його варто перезаписати через hashSecret. */
export function needsRehash(stored: string | null | undefined): boolean {
  return !!stored && !stored.startsWith(SECRET_V2)
}

// ─────────────────────────────────────────────────────────────
// Захист від перебору: атомарні лічильники в ковзному вікні (таблиця auth_rate_limits)
// ─────────────────────────────────────────────────────────────

/** Зарахувати спробу. false — ліміт для цього ключа вичерпано. */
export async function rateHit(bucket: string, keyHash: string, limit: number, windowSeconds: number): Promise<boolean> {
  const { data, error } = await db().rpc('auth_rate_hit',
    { p_bucket: bucket, p_key: keyHash, p_limit: limit, p_window_seconds: windowSeconds })
  if (error) throw new Error(error.message)
  return data === true
}

/** Кількість спроб у поточному вікні (без інкременту). */
export async function rateHits(bucket: string, keyHash: string, windowSeconds: number): Promise<number> {
  const { data, error } = await db().rpc('auth_rate_hits', { p_bucket: bucket, p_key: keyHash, p_window_seconds: windowSeconds })
  if (error) throw new Error(error.message)
  return typeof data === 'number' ? data : 0
}

/** Хеш IP клієнта (перша адреса з x-forwarded-for) — для лімітів, без зберігання самої адреси. */
export async function clientIpHash(req: Request): Promise<string> {
  const ip = (req.headers.get('x-forwarded-for') ?? req.headers.get('cf-connecting-ip') ?? 'unknown').split(',')[0].trim()
  return await sha256Hex('ip|' + ip)
}

/**
 * Хеш одноразового коду з пошти: HMAC із серверним секретом. Простий SHA-256 від 6 цифр
 * зі злитої бази відновлюється миттєво (усього 900 000 варіантів).
 */
export async function hashLoginCode(code: string): Promise<string> {
  return b64encode(await pepper('login-code|' + code.trim()))
}

/** Сесія створена щойно (вхід через код з пошти) — дозволяє скинути PIN без старого. */
export function isFreshSession(ctx: Ctx, minutes = 15): boolean {
  return !!ctx.sessionCreatedAt && Date.now() - new Date(ctx.sessionCreatedAt).getTime() < minutes * 60_000
}

// ─────────────────────────────────────────────────────────────
// Користувачі
// ─────────────────────────────────────────────────────────────
export const USER_PUBLIC_COLUMNS =
  'id, first_name, last_name, email, avatar_url, banner_url, link_tag, aura_color, about_me, birth_date_enc, ' +
  'system_role, banned_until, ban_reason, created_at, is_two_factor_enabled, is_app_lock_enabled, premium_until, profile_style'

// ─────────────────────────────────────────────────────────────
// Premium-оформлення профілю
// ─────────────────────────────────────────────────────────────
/** Premium діє (users.premium_until оновлюється тригером із subscriptions; 'infinity' — назавжди). */
export function premiumActive(u: { premium_until?: string | null } | null | undefined): boolean {
  const p = u?.premium_until
  return p === 'infinity' || (!!p && new Date(p).getTime() > Date.now())
}

export async function isPremium(userId: string): Promise<boolean> {
  const { data } = await db().from('users').select('premium_until').eq('id', userId).maybeSingle()
  return premiumActive(data)
}

/** Рухома картинка (GIF/WebP) — лише для Premium. */
export function isAnimatedMedia(url: unknown): boolean {
  return typeof url === 'string' && /\.(gif|webp)(\?.*)?$/i.test(url)
}

/** Перший кадр рухомої картинки з Cloudinary (pg_1 → PNG). Інші адреси не змінюються. */
export function staticMedia(url: string | null | undefined): string | null {
  if (!url) return url ?? null
  const m = url.match(/^(https:\/\/res\.cloudinary\.com\/[^/]+\/image\/upload\/)(.+)\.(gif|webp)(\?.*)?$/i)
  return m ? `${m[1]}pg_1/${m[2]}.png` : url
}

const HEX = /^#[0-9a-f]{6}$/i
export const STYLE_OPTIONS = {
  nameFont: ['default', 'rounded', 'serif', 'mono', 'display'],
  frame: ['none', 'glow', 'neon', 'rainbow', 'aurora', 'orbit', 'pulse'],
  bannerEffect: ['none', 'stars', 'snow', 'bubbles', 'sparkles', 'aurora'],
}

/** Перевіряє й нормалізує оформлення профілю. Невідомі поля відкидаються. */
export function sanitizeStyle(raw: unknown): Record<string, unknown> | null {
  if (!raw || typeof raw !== 'object') return null
  const r = raw as Record<string, any>
  const out: Record<string, unknown> = {}
  if (Array.isArray(r.nameGradient) && r.nameGradient.length === 2 && r.nameGradient.every((c: unknown) => typeof c === 'string' && HEX.test(c))) {
    out.nameGradient = r.nameGradient.map((c: string) => c.toLowerCase())
  }
  for (const k of ['nameFont', 'frame', 'bannerEffect'] as const) {
    if (typeof r[k] === 'string' && STYLE_OPTIONS[k].includes(r[k]) && r[k] !== 'none' && r[k] !== 'default') out[k] = r[k]
  }
  if (typeof r.emojiStatus === 'string' && r.emojiStatus.length > 0 && [...r.emojiStatus].length <= 4) out.emojiStatus = r.emojiStatus
  if (typeof r.accent === 'string' && HEX.test(r.accent)) out.accent = r.accent.toLowerCase()
  if (Array.isArray(r.links)) {
    const links = r.links.slice(0, 4).flatMap((l: any) => {
      const title = String(l?.title ?? '').trim().slice(0, 24)
      const url = String(l?.url ?? '').trim()
      if (!title || url.length > 200) return []
      try {
        const u = new URL(url)
        if (u.protocol !== 'https:' && u.protocol !== 'http:') return []
        return [{ title, url: u.toString() }]
      } catch { return [] }
    })
    if (links.length) out.links = links
  }
  return Object.keys(out).length ? out : null
}

/** Знаходить користувача за userId або email. Кидає 404, якщо не знайдено. */
export async function findUserRow(body: Record<string, any>, columns = USER_PUBLIC_COLUMNS) {
  let q = db().from('users').select(columns)
  if (body.userId) {
    requireUuid(body, 'userId')
    q = q.eq('id', body.userId)
  } else if (body.email) {
    q = q.eq('email_hash', await hashEmail(String(body.email)))
  } else {
    throw new HttpError(400, 'userId or email required')
  }
  const { data, error } = await q.maybeSingle()
  if (error) throw new Error(error.message)
  if (!data) throw new HttpError(404, 'User not found')
  return data as Record<string, any>
}

/**
 * Перетворює рядок users у відповідь для клієнта.
 * Формат збігається з відповіддю login (firstName/lastName/aboutMe),
 * плюс snake_case-дублі для mapRawUser.
 */
export async function toClientUser(u: Record<string, any>, includePrivate = false) {
  const [firstName, lastName, email, aboutMe] = await Promise.all([
    decryptUser(u.first_name), decryptUser(u.last_name), decryptUser(u.email), decryptUser(u.about_me),
  ])
  const premium = premiumActive(u)
  const out: Record<string, any> = {
    id: u.id,
    firstName, lastName, email, aboutMe,
    first_name: firstName, last_name: lastName,
    avatar_url: premium ? u.avatar_url ?? null : staticMedia(u.avatar_url),
    banner_url: premium ? u.banner_url ?? null : staticMedia(u.banner_url),
    premium,
    profile_style: premium ? sanitizeStyle(u.profile_style) : null,
    link_tag: u.link_tag ?? null,
    aura_color: u.aura_color ?? null,
    system_role: u.system_role ?? 'user',
    banned_until: u.banned_until ?? null,
    ban_reason: u.ban_reason ?? null,
    created_at: u.created_at ?? null,
  }
  if (includePrivate) {
    out.birthDate = await decryptUser(u.birth_date_enc)
    out.is_two_factor_enabled = !!u.is_two_factor_enabled
    out.is_app_lock_enabled = !!u.is_app_lock_enabled
  }
  return out
}

/** Перевіряє, що користувач сесії — адміністратор. */
export function requireAdmin(ctx: Ctx) {
  if (ctx.role !== 'admin') throw new HttpError(403, 'Forbidden')
}

/** Перевіряє, що користувач є учасником чату. */
export async function requireParticipant(chatId: string, userId: string) {
  const { data } = await db().from('chat_participants').select('id')
    .eq('chat_id', chatId).eq('user_id', userId).limit(1)
  if (!data || data.length === 0) throw new HttpError(403, 'Not a participant of this chat')
}

// ─────────────────────────────────────────────────────────────
// Приватність онлайн-статусу ("останній візит")
// ─────────────────────────────────────────────────────────────

/** ID людей, з якими в користувача є особистий чат ("мої контакти"). */
export async function privateContactIds(userId: string): Promise<Set<string>> {
  const { data: mine } = await db().from('chat_participants')
    .select('chat_id, chats!inner(type)').eq('user_id', userId).eq('chats.type', 'private')
  const ids = (mine ?? []).map((r: any) => r.chat_id)
  if (!ids.length) return new Set()
  const { data: others } = await db().from('chat_participants').select('user_id').in('chat_id', ids).neq('user_id', userId)
  return new Set((others ?? []).map((r: any) => r.user_id))
}

/** Чи може viewer бачити онлайн-статус target з урахуванням налаштування приватності. */
export function presenceVisible(
  target: { id: string; last_seen_privacy?: string | null },
  viewerId: string,
  viewerContacts: Set<string>,
): boolean {
  if (target.id === viewerId) return true
  const p = target.last_seen_privacy ?? 'everybody'
  if (p === 'nobody') return false
  if (p === 'contacts') return viewerContacts.has(target.id)
  return true
}

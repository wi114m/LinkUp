// auth — вхід, реєстрація, сесії та QR-вхід.
//
// Публічні дії (без сесії):
//   verify-code  { email, code }                                     → { verified, ticket, registered }
//   login        { email, ticket, password?, deviceInfo?, remember? } → { user, sessionToken }
//                                                                      | { twoFactorRequired, hint, resetAt }  (хмарний пароль)
//   2fa-reset-request { email, ticket }                              → { resetAt }  (скидання хмарного пароля через 7 днів)
//   resume       { sessionToken }                                    → { user }
//   register     { email, ticket, firstName, lastName?, avatarUrl?, deviceInfo?, remember? } → { user, sessionToken }
//   qr-create    { deviceInfo? }                                     → { token, pollSecret, expiresAt }
//   qr-poll      { token, pollSecret, remember? }                    → { status } | { status:'approved', user, sessionToken }
//   qr-approve   { token, email, ticket }                            (підтвердження з телефону після коду з пошти)
//   google-config {}                                                 → { enabled, clientId }  (для комп'ютера)
//   google       { idToken }                                         — телефон (Google Sign-In SDK)
//                | { code, codeVerifier, redirectUri }               — комп'ютер (OAuth 2.0 + PKCE, loopback)
//                → { verified, ticket, registered, email, firstName, lastName, picture }
//                Видає той самий квиток, що й код з пошти: далі login (з хмарним паролем) або register.
//
// Дії з сесією (заголовок x-session-token):
//   logout       {}            — завершити поточну сесію
//   logout-all   {}            — завершити всі сесії користувача
//   logout-others {}           — завершити всі сесії, крім поточної
//   revoke-session { sessionId } — завершити конкретну сесію
//   sessions     {}            → { sessions[] } — список активних пристроїв
//   qr-approve-session { token } — підтвердити QR з уже залогіненого пристрою
//   qr-info      { token }     → { deviceInfo } — який комп'ютер просить вхід (показ перед підтвердженням)

import {
  clientIpHash, consumeTicket, createSession, db, encryptUser, findUserRow, hashEmail, hashLoginCode, hashSecret, HttpError, issueTicket,
  needsRehash, rateHit, rateHits,
  randomToken, required, requireSession, serveActions, sha256Hex, toClientUser, USER_PUBLIC_COLUMNS, verifySecret,
} from '../_shared/common.ts'

// ───────────────────────── правила імені й тегу (як в Android: utils/NameRules.java) ─────────────────────────
// Ім'я: латиниця й кирилиця, цифри, пробіл і _ . ' ’ ʼ ! ? ( ) & -; хоча б одна літера чи цифра; без емодзі й ієрогліфів.
// Тег: латиниця (нижній регістр), цифри, _ . -, 2–32 символи. Хто вже має недозволене — 12 годин (users.name_fix_deadline),
// потім ім'я й тег підставляються з пошти.
const NAME_RE = /^[\p{Script=Latin}\p{Script=Cyrillic}0-9 _.'’ʼ!?()&\-]+$/u
const NAME_HAS_ALNUM_RE = /[\p{Script=Latin}\p{Script=Cyrillic}0-9]/u
const NAME_CHAR_RE = /[\p{Script=Latin}\p{Script=Cyrillic}0-9 _.'’ʼ!?()&\-]/u
const LINK_TAG_RE = /^[a-z0-9_.\-]{2,32}$/
const NAME_MAX = 64
const NAME_FIX_HOURS = 12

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

/** NFKC (декоративні шрифти → звичайні літери), один пробіл, обрізати краї й довжину. */
function cleanName(raw: unknown): string {
  return String(raw ?? '').normalize('NFKC').replace(/\s+/g, ' ').trim().slice(0, NAME_MAX).trim()
}

function validName(raw: unknown, allowEmpty = false): boolean {
  const s = cleanName(raw)
  if (!s) return allowEmpty
  return NAME_RE.test(s) && NAME_HAS_ALNUM_RE.test(s) && !hasProfanity(s)
}

function validTag(tag: unknown): boolean {
  if (tag === null || tag === undefined || tag === '') return true
  const t = String(tag)
  return LINK_TAG_RE.test(t) && /[a-z0-9]/.test(t) && !hasProfanity(t)
}

/** Прибрати недозволене (напр., ім'я з Google з ієрогліфами чи емодзі). */
function stripName(raw: unknown): string {
  const s = Array.from(String(raw ?? '').normalize('NFKC')).filter((ch) => NAME_CHAR_RE.test(ch)).join('')
  const c = cleanName(s)
  return NAME_HAS_ALNUM_RE.test(c) ? c : ''
}

/** Для register / update: кидає 400 INVALID_NAME. */
function requireNames(first: unknown, last: unknown): { first: string; last: string } {
  const f = cleanName(first), l = cleanName(last)
  if (hasProfanity(f) || hasProfanity(l)) throw new HttpError(400, 'PROFANITY')
  if (!validName(f) || !validName(l, true)) throw new HttpError(400, 'INVALID_NAME')
  return { first: f, last: l }
}

function emailLocal(email: string): string {
  return String(email ?? '').split('@')[0].split('+')[0].normalize('NFKC')
}

function capitalWord(w: string): string {
  return w.charAt(0).toUpperCase() + w.slice(1).toLowerCase()
}

/** Ім'я з пошти: ivan.petrenko99@… → Ivan / Petrenko99. */
function namesFromEmail(email: string): { first: string; last: string } {
  const words = emailLocal(email).split(/[._\-]+/)
    .map((w) => w.replace(/[^\p{Script=Latin}\p{Script=Cyrillic}0-9]/gu, '')).filter(Boolean)
  return {
    first: words[0] ? capitalWord(words[0]).slice(0, 32) : 'User',
    last: words[1] && /\p{L}/u.test(words[1]) ? capitalWord(words[1]).slice(0, 32) : '',
  }
}

/** Вільний тег з пошти: ivan.petrenko99 (зайнятий — з цифрами). */
async function tagFromEmail(email: string, userId: string): Promise<string> {
  let base = emailLocal(email).toLowerCase().replace(/[^a-z0-9_.\-]/g, '').replace(/^[._\-]+|[._\-]+$/g, '').slice(0, 26)
  if (base.length < 2 || !/[a-z0-9]/.test(base)) base = 'user'
  for (let i = 0; i < 25; i++) {
    const tag = i === 0 ? base : `${base}${1000 + Math.floor(Math.random() * 9000)}`
    const { data } = await db().from('users').select('id').eq('link_tag', tag).neq('id', userId).limit(1)
    if (!data?.length) return tag
  }
  return 'user' + crypto.randomUUID().replace(/-/g, '').slice(0, 10)
}

const MAX_PASSWORD_ATTEMPTS = 5
const TWO_FACTOR_RESET_DAYS = 7

/** Перевіряє квиток, НЕ використовуючи його (для кроку з хмарним паролем). */
async function peekTicket(email: unknown, ticket: unknown) {
  if (!email || !ticket) throw new HttpError(401, 'TICKET_INVALID')
  const emailHash = await hashEmail(String(email))
  const { data } = await db().from('auth_tickets').select('id, attempts')
    .eq('ticket_hash', await sha256Hex(String(ticket))).eq('email_hash', emailHash)
    .is('used_at', null).gt('expires_at', new Date().toISOString()).maybeSingle()
  if (!data) throw new HttpError(401, 'TICKET_INVALID')
  return { emailHash, ticketId: data.id as string, attempts: (data.attempts ?? 0) as number }
}

/**
 * Другий крок входу: якщо увімкнено хмарний пароль — перевіряємо його.
 * Повертає об'єкт-відповідь, якщо потрібен пароль, або null, якщо можна входити.
 */
async function checkTwoFactor(userId: string, ticketId: string, attempts: number, password: unknown) {
  const { data: u } = await db().from('users')
    .select('is_two_factor_enabled, two_factor_hash, two_factor_hint, two_factor_reset_at').eq('id', userId).maybeSingle()
  if (!u?.is_two_factor_enabled) return null

  const resetDue = u.two_factor_reset_at && new Date(u.two_factor_reset_at) <= new Date()
  if (resetDue) {
    // Минуло 7 днів після запиту на скидання — вимикаємо пароль і впускаємо за кодом з пошти
    await db().from('users').update({
      is_two_factor_enabled: false, two_factor_hash: null, two_factor_hint: null, two_factor_reset_at: null,
    }).eq('id', userId)
    return null
  }
  if (password === undefined || password === null || password === '') {
    return { twoFactorRequired: true, hint: u.two_factor_hint ?? null, resetAt: u.two_factor_reset_at ?? null }
  }
  if (!(await verifySecret(String(password), u.two_factor_hash))) {
    const next = attempts + 1
    await db().from('auth_tickets').update(next >= MAX_PASSWORD_ATTEMPTS
      ? { attempts: next, used_at: new Date().toISOString() }
      : { attempts: next }).eq('id', ticketId)
    throw new HttpError(403, next >= MAX_PASSWORD_ATTEMPTS ? 'TICKET_INVALID' : `WRONG_PASSWORD:${MAX_PASSWORD_ATTEMPTS - next}`)
  }
  // Правильний пароль скасовує заплановане скидання; старий хеш (без «перцю») — переводимо у v2
  const upd: Record<string, unknown> = {}
  if (u.two_factor_reset_at) upd.two_factor_reset_at = null
  if (needsRehash(u.two_factor_hash)) upd.two_factor_hash = await hashSecret(String(password))
  if (Object.keys(upd).length) await db().from('users').update(upd).eq('id', userId)
  return null
}

const MAX_CODE_ATTEMPTS = 5
const QR_TTL_MS = 3 * 60_000
const EMAIL_RE = /^[^\s@]+@[^\s@]+\.[^\s@]+$/

/** Неправильних кодів на email за добу, після яких вхід через пошту блокується до кінця доби. */
const VERIFY_FAIL_LIMIT = 10   // те саме значення, що й у send-verification-email
const VERIFY_IP_LIMIT = 60     // спроб на годину з однієї IP-адреси
const HOUR = 3600, DAY = 86400

function assertNotBanned(row: Record<string, any>) {
  if (row.banned_until && new Date(row.banned_until) > new Date()) {
    throw new HttpError(403, 'ACCOUNT_BANNED')
  }
}

async function loadUser(userId: string) {
  const row = await findUserRow({ userId }, USER_PUBLIC_COLUMNS)
  return { row, user: await toClientUser(row, true) }
}

// ─────────────────────────────────────────────────────────────
// Вхід через Google — два шляхи, один результат (перевірені claims з id_token):
//   • телефон: Google Sign-In SDK віддає id_token → перевіряємо через tokeninfo;
//     aud має бути серед GOOGLE_CLIENT_IDS (Web Client ID, кілька — через кому);
//   • комп'ютер: системний браузер + PKCE, redirect на 127.0.0.1 → code обмінюємо тут, бо секрет
//     клієнта «Desktop app» є лише на сервері (GOOGLE_DESKTOP_CLIENT_ID / GOOGLE_DESKTOP_CLIENT_SECRET).
//     id_token отримано напряму з token endpoint Google по TLS (OIDC Core §3.1.3.7).
// В обох випадках перевіряємо aud / iss / exp / email_verified.
// ─────────────────────────────────────────────────────────────
const GOOGLE_ISSUERS = new Set(['https://accounts.google.com', 'accounts.google.com'])
const LOOPBACK_REDIRECT = /^http:\/\/(127\.0\.0\.1|\[::1\]):\d{2,5}\/?[\w\-/]*$/

function googleMobileClientIds(): string[] {
  return (Deno.env.get('GOOGLE_CLIENT_IDS') ?? '').split(',').map((x) => x.trim()).filter(Boolean)
}
function googleDesktopClient() {
  const id = Deno.env.get('GOOGLE_DESKTOP_CLIENT_ID'), secret = Deno.env.get('GOOGLE_DESKTOP_CLIENT_SECRET')
  return id && secret ? { id, secret } : null
}

function checkGoogleClaims(c: Record<string, any>, audiences: string[]) {
  const exp = Number(c.exp)
  if (!audiences.includes(String(c.aud)) || !GOOGLE_ISSUERS.has(String(c.iss)) || !(exp * 1000 > Date.now())) {
    throw new HttpError(401, 'GOOGLE_TOKEN_INVALID')
  }
  if (!(c.email_verified === true || c.email_verified === 'true')) throw new HttpError(401, 'GOOGLE_EMAIL_NOT_VERIFIED')
  if (typeof c.email !== 'string' || !EMAIL_RE.test(c.email)) throw new HttpError(401, 'GOOGLE_TOKEN_INVALID')
  return c
}

/** Телефон: id_token від Google Sign-In SDK. */
async function claimsFromIdToken(idToken: string) {
  const ids = googleMobileClientIds()
  if (!ids.length) throw new HttpError(503, 'GOOGLE_NOT_CONFIGURED')
  const res = await fetch('https://oauth2.googleapis.com/tokeninfo?id_token=' + encodeURIComponent(idToken))
  if (!res.ok) throw new HttpError(401, 'GOOGLE_TOKEN_INVALID')
  return checkGoogleClaims(await res.json(), ids)
}

function decodeJwtPayload(jwt: string): Record<string, any> {
  const part = jwt.split('.')[1]
  if (!part) throw new HttpError(401, 'GOOGLE_TOKEN_INVALID')
  const b64 = part.replace(/-/g, '+').replace(/_/g, '/').padEnd(Math.ceil(part.length / 4) * 4, '=')
  return JSON.parse(new TextDecoder().decode(Uint8Array.from(atob(b64), (ch) => ch.charCodeAt(0))))
}

/** Комп'ютер: обмін одноразового code (PKCE) на id_token. */
async function claimsFromDesktopCode(code: string, verifier: string, redirectUri: string) {
  const client = googleDesktopClient()
  if (!client) throw new HttpError(503, 'GOOGLE_NOT_CONFIGURED')
  if (!LOOPBACK_REDIRECT.test(redirectUri)) throw new HttpError(400, 'Invalid redirect')
  if (!/^[A-Za-z0-9\-._~]{43,128}$/.test(verifier)) throw new HttpError(400, 'Invalid verifier')
  const res = await fetch('https://oauth2.googleapis.com/token', {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: new URLSearchParams({
      code: code.slice(0, 512), code_verifier: verifier, redirect_uri: redirectUri,
      client_id: client.id, client_secret: client.secret, grant_type: 'authorization_code',
    }),
  })
  const tok = await res.json().catch(() => ({}))
  if (!res.ok || typeof tok.id_token !== 'string') throw new HttpError(401, 'GOOGLE_TOKEN_INVALID')
  return checkGoogleClaims(decodeJwtPayload(tok.id_token), [client.id])
}

const QR_UUID = /[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}/i
function qrToken(raw: unknown): string {
  const m = String(raw ?? '').match(QR_UUID)
  if (!m) throw new HttpError(400, 'Invalid QR token')
  return m[0].toLowerCase()
}

async function approveQr(token: string, userId: string) {
  const { data } = await db().from('qr_sessions')
    .update({ status: 'approved', user_id: userId, approved_at: new Date().toISOString() })
    .eq('token', token).eq('status', 'pending').gt('expires_at', new Date().toISOString())
    .select('token')
  if (!data?.length) throw new HttpError(410, 'QR code expired or already used')
}

serveActions('auth', {
  async logout(_body, ctx) {
    await db().from('sessions').update({ revoked_at: new Date().toISOString() }).eq('id', ctx.sessionId)
    return { success: true }
  },

  async 'logout-others'(_body, ctx) {
    await db().from('sessions').update({ revoked_at: new Date().toISOString() })
      .eq('user_id', ctx.userId).is('revoked_at', null).neq('id', ctx.sessionId)
    return { success: true }
  },

  async 'revoke-session'(body, ctx) {
    required(body, 'sessionId')
    const { data } = await db().from('sessions').update({ revoked_at: new Date().toISOString() })
      .eq('id', String(body.sessionId)).eq('user_id', ctx.userId).is('revoked_at', null).select('id')
    if (!data?.length) throw new HttpError(404, 'Session not found')
    return { success: true, current: String(body.sessionId) === ctx.sessionId }
  },

  async 'logout-all'(_body, ctx) {
    await db().from('sessions').update({ revoked_at: new Date().toISOString() })
      .eq('user_id', ctx.userId).is('revoked_at', null)
    return { success: true }
  },

  async sessions(_body, ctx) {
    const { data } = await db().from('sessions')
      .select('id, device_info, created_at, last_used_at, expires_at')
      .eq('user_id', ctx.userId).is('revoked_at', null).gt('expires_at', new Date().toISOString())
      .order('last_used_at', { ascending: false })
    return { sessions: (data ?? []).map((s) => ({ ...s, current: s.id === ctx.sessionId })) }
  },

  /**
   * Нові входи в акаунт з ІНШИХ пристроїв після `since` (ISO) — для сповіщення «Новий вхід».
   * active = та сесія ще діє (можна завершити кнопкою «Це не я» → revoke-session).
   */
  async 'security-events'(body, ctx) {
    const since = typeof body.since === 'string' && !isNaN(Date.parse(body.since))
      ? new Date(body.since).toISOString() : new Date(Date.now() - 7 * 86_400_000).toISOString()
    const { data, error } = await db().from('security_events')
      .select('id, kind, session_id, device_info, created_at')
      .eq('user_id', ctx.userId).gt('created_at', since)
      .order('created_at', { ascending: true }).limit(20)
    if (error) throw new Error(error.message)
    const others = (data ?? []).filter((e) => e.session_id !== ctx.sessionId)
    const ids = others.map((e) => e.session_id).filter(Boolean)
    const { data: live } = ids.length
      ? await db().from('sessions').select('id').in('id', ids).is('revoked_at', null).gt('expires_at', new Date().toISOString())
      : { data: [] as any[] }
    const liveIds = new Set((live ?? []).map((s: any) => s.id))
    return {
      events: others.map((e) => ({
        id: e.id, kind: e.kind, sessionId: e.session_id, deviceInfo: e.device_info,
        createdAt: e.created_at, active: liveIds.has(e.session_id),
      })),
      now: new Date().toISOString(),
    }
  },

  async 'qr-info'(body) {
    const { data } = await db().from('qr_sessions').select('device_info, status, expires_at')
      .eq('token', qrToken(body.token)).maybeSingle()
    if (!data || data.status !== 'pending' || new Date(data.expires_at) < new Date()) {
      throw new HttpError(410, 'QR code expired or already used')
    }
    return { deviceInfo: data.device_info ?? null }
  },

  async 'qr-approve-session'(body, ctx) {
    await approveQr(qrToken(body.token), ctx.userId)
    return { success: true }
  },
}, {
  async 'google-config'() {
    const client = googleDesktopClient()
    return { enabled: !!client, clientId: client?.id ?? null }
  },

  async google(body, _ctx, req) {
    if (!(await rateHit('google-ip', await clientIpHash(req), 60, HOUR))) {
      throw new HttpError(429, 'Too many attempts from this network. Try again later')
    }
    let claims: Record<string, any>
    if (body.idToken) {
      claims = await claimsFromIdToken(String(body.idToken))
    } else {
      required(body, 'code', 'codeVerifier', 'redirectUri')
      claims = await claimsFromDesktopCode(String(body.code), String(body.codeVerifier), String(body.redirectUri))
    }
    const email = String(claims.email).trim().toLowerCase()
    const emailHash = await hashEmail(email)
    const ticket = await issueTicket(emailHash)
    const { data: user } = await db().from('users').select('id').eq('email_hash', emailHash).maybeSingle()
    return {
      verified: true, ticket, registered: !!user, email,
      firstName: stripName(claims.given_name ?? claims.name ?? '').slice(0, 64),
      lastName: stripName(claims.family_name ?? '').slice(0, 64),
      picture: typeof claims.picture === 'string' && claims.picture.startsWith('https://') ? claims.picture : null,
    }
  },

  async 'verify-code'(body, _ctx, req) {
    required(body, 'email', 'code')
    const emailHash = await hashEmail(String(body.email))
    // Захист від перебору: серія неправильних кодів блокує email на добу, з однієї IP — не більше 60 спроб на годину
    if ((await rateHits('verify-fail-email', emailHash, DAY)) >= VERIFY_FAIL_LIMIT) {
      throw new HttpError(429, 'Too many wrong codes. Try again in 24 hours')
    }
    if (!(await rateHit('verify-ip', await clientIpHash(req), VERIFY_IP_LIMIT, HOUR))) {
      throw new HttpError(429, 'Too many attempts from this network. Try again later')
    }
    const { data: rec } = await db().from('verification_codes').select('*').eq('email_hash', emailHash).maybeSingle()
    if (!rec) throw new HttpError(404, 'No pending verification for this email')

    if (new Date(rec.expires_at) < new Date()) {
      await db().from('verification_codes').delete().eq('id', rec.id)
      throw new HttpError(410, 'Code expired')
    }
    const attempts = rec.attempts ?? 0
    if (attempts >= MAX_CODE_ATTEMPTS) {
      await db().from('verification_codes').delete().eq('id', rec.id)
      throw new HttpError(429, 'Too many attempts, request a new code')
    }
    if ((await hashLoginCode(String(body.code))) !== rec.code_hash) {
      await db().from('verification_codes').update({ attempts: attempts + 1 }).eq('id', rec.id)
      await rateHit('verify-fail-email', emailHash, VERIFY_FAIL_LIMIT, DAY)
      throw new HttpError(401, 'Invalid code')
    }
    await db().from('verification_codes').delete().eq('id', rec.id)

    const ticket = await issueTicket(emailHash)
    const { data: user } = await db().from('users').select('id').eq('email_hash', emailHash).maybeSingle()
    // token — для сумісності з веб-сторінкою QR-входу
    return { verified: true, ticket, token: ticket, registered: !!user }
  },

  async login(body) {
    required(body, 'email', 'ticket')
    const { emailHash, ticketId, attempts } = await peekTicket(body.email, body.ticket)
    const { data: u } = await db().from('users').select('id, banned_until, ban_reason').eq('email_hash', emailHash).maybeSingle()
    if (!u) throw new HttpError(404, 'User not found')
    if (u.banned_until && new Date(u.banned_until) > new Date()) {
      return { error: 'ACCOUNT_BANNED', banReason: u.ban_reason ?? 'Порушення правил', bannedUntil: u.banned_until }
    }
    const need = await checkTwoFactor(u.id, ticketId, attempts, body.password)
    if (need) return need
    await consumeTicket(body.email, body.ticket)
    const sessionToken = await createSession(u.id, body.deviceInfo, body.remember !== false)
    const { user } = await loadUser(u.id)
    return { user, sessionToken }
  },

  async resume(body, _ctx, req) {
    required(body, 'sessionToken')
    const headers = new Headers(req.headers)
    headers.set('x-session-token', String(body.sessionToken))
    const ctx = await requireSession(new Request(req.url, { headers }))
    const { user } = await loadUser(ctx.userId)
    return { user }
  },

  async register(body) {
    required(body, 'email', 'ticket', 'firstName')
    const names = requireNames(body.firstName, body.lastName) // без емодзі та ієрогліфів
    const email = String(body.email).trim()
    if (!EMAIL_RE.test(email) || email.length > 254) throw new HttpError(400, 'Invalid email')
    const emailHash = await consumeTicket(email, body.ticket)

    const { data: existing } = await db().from('users').select('id').eq('email_hash', emailHash).maybeSingle()
    if (existing) throw new HttpError(409, 'Email already registered')

    const avatarUrl = typeof body.avatarUrl === 'string' && body.avatarUrl.startsWith('https://') ? body.avatarUrl : null
    const { data: created, error } = await db().from('users').insert({
      email: await encryptUser(email),
      email_hash: emailHash,
      first_name: await encryptUser(names.first),
      last_name: await encryptUser(names.last),
      avatar_url: avatarUrl,
      // Паролів немає — вхід лише через код з пошти. Колонка NOT NULL, тому непридатне значення.
      password: `disabled:${randomToken(16)}`,
    }).select('id').single()
    if (error || !created) throw new Error(error?.message ?? 'insert failed')

    const sessionToken = await createSession(created.id, body.deviceInfo, body.remember !== false, 'register')
    const { user } = await loadUser(created.id)
    return { user, sessionToken }
  },

  async 'qr-create'(body) {
    const token = crypto.randomUUID()
    const pollSecret = randomToken()
    const { error } = await db().from('qr_sessions').insert({
      token,
      status: 'pending',
      device_info: body.deviceInfo ? String(body.deviceInfo).slice(0, 200) : null,
      poll_secret_hash: await sha256Hex(pollSecret),
      expires_at: new Date(Date.now() + QR_TTL_MS).toISOString(),
    })
    if (error) throw new Error(error.message)
    return { token, pollSecret, expiresAt: new Date(Date.now() + QR_TTL_MS).toISOString() }
  },

  async 'qr-poll'(body) {
    required(body, 'token', 'pollSecret')
    const token = qrToken(body.token)
    const { data: qr } = await db().from('qr_sessions')
      .select('status, user_id, expires_at, poll_secret_hash, device_info')
      .eq('token', token).maybeSingle()
    if (!qr || qr.poll_secret_hash !== await sha256Hex(String(body.pollSecret))) throw new HttpError(404, 'QR session not found')
    if (qr.status === 'pending') {
      return { status: new Date(qr.expires_at) < new Date() ? 'expired' : 'pending' }
    }
    if (qr.status !== 'approved' || !qr.user_id) return { status: qr.status }

    // Одноразово: позначаємо використаною, щоб токен не можна було отримати вдруге
    const { data: claimed } = await db().from('qr_sessions')
      .update({ status: 'consumed' }).eq('token', token).eq('status', 'approved').select('token')
    if (!claimed?.length) return { status: 'consumed' }

    const { row, user } = await loadUser(qr.user_id)
    assertNotBanned(row)
    const sessionToken = await createSession(qr.user_id, qr.device_info ?? 'QR login', body.remember !== false, 'qr')
    return { status: 'approved', user, sessionToken }
  },

  async '2fa-reset-request'(body) {
    required(body, 'email', 'ticket')
    const emailHash = await consumeTicket(body.email, body.ticket)
    const { data: u } = await db().from('users').select('id, is_two_factor_enabled, two_factor_reset_at')
      .eq('email_hash', emailHash).maybeSingle()
    if (!u) throw new HttpError(404, 'User not found')
    if (!u.is_two_factor_enabled) return { resetAt: null }
    const resetAt = u.two_factor_reset_at
      ?? new Date(Date.now() + TWO_FACTOR_RESET_DAYS * 86_400_000).toISOString()
    if (!u.two_factor_reset_at) await db().from('users').update({ two_factor_reset_at: resetAt }).eq('id', u.id)
    return { resetAt }
  },

  async 'qr-approve'(body) {
    required(body, 'token', 'email', 'ticket')
    const { emailHash, ticketId, attempts } = await peekTicket(body.email, body.ticket)
    const { data: u } = await db().from('users').select('id, banned_until').eq('email_hash', emailHash).maybeSingle()
    if (!u) throw new HttpError(404, 'User not found')
    assertNotBanned(u)
    const need = await checkTwoFactor(u.id, ticketId, attempts, body.password)
    if (need) return need
    await consumeTicket(body.email, body.ticket)
    await approveQr(qrToken(body.token), u.id)
    return { success: true }
  },
})

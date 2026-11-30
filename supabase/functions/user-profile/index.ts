// user-profile — профілі користувачів. Усі дії вимагають сесію; "я" — користувач сесії.
//
//   get              { userId | email }                      → { user } (+ is_online; приватні поля лише для себе)
//   me               {}                                      → { user }
//   list             {}                                      → { users[] }   (усі, крім мене)
//   search           { query }                               → { users[] }   (до 20)
//   update           { firstName, lastName?, avatarUrl?, bannerUrl?, birthDate?, aboutMe? }
//   update-identity  { linkTag?, auraColor? }
//   update-style     { style }                               → { profile_style }  (лише Premium; style=null — скинути)
//   check-tag        { tag }                                 → { available }
//   update-email     { newEmail, ticket }                    (ticket — з verify-code для НОВОГО email)
//   security-status  {}                                      → { twoFactor, appLock, lastSeenPrivacy, freshSession }
//   2fa-enable       { password, hint? }                     (хмарний пароль — другий крок входу)
//   2fa-change       { currentPassword, newPassword, hint? }
//   2fa-disable      { currentPassword }
//   2fa-cancel-reset {}                                      (скасувати заплановане скидання пароля)
//   enable-app-lock  { pin, currentPin? }                    (зміна PIN: старий PIN або щойно створена сесія)
//   disable-app-lock { currentPin? }
//   verify-pin       { pin }                                 → { valid }  (5 помилок — пауза, 10 — вихід з усіх сеансів)
//   set-privacy      { lastSeen?, calls?, email?, invites?, messages? }   (будь-яке з полів; див. privacy нижче)
//   security-status  також повертає privacy { lastSeen, calls, email, invites, messages }
//   get              ховає email, якщо людина не дозволяє; додає can_call / can_message
//   update-security  — вимкнено (обходила перевірку пароля/PIN)

import {
  consumeTicket, Ctx, db, decryptUser, encryptUser, findUserRow, hashSecret, HttpError, isAnimatedMedia, isFreshSession,
  isPremium, needsRehash, premiumActive, presenceVisible, privateContactIds, required, sanitizeStyle, serveActions, staticMedia,
  toClientUser, USER_PUBLIC_COLUMNS, verifySecret,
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

/**
 * Для me. Ім'я чи тег не за правилами → 12 годин (name_fix_deadline), потім заміна з пошти.
 * row — рядок users (з name_fix_deadline, is_bot), user — toClientUser(row, true); user оновлюється на місці.
 * Повертає null | { deadline, name, tag } | { autoFixed: true, name, tag }.
 */
async function enforceNames(row: Record<string, any>, user: Record<string, any>) {
  if (row.is_bot) return null
  if (row.first_name && user.firstName == null) return null // не розшифрувалось — нічого не чіпаємо
  const first = user.firstName ?? '', last = user.lastName ?? ''
  const badFirst = !validName(first), badLast = !validName(last, true), badTag = !validTag(row.link_tag)
  const patch: Record<string, unknown> = {}

  // лише «декоративний» шрифт / зайві пробіли — виправляємо тихо, без 12 годин
  if (!badFirst && cleanName(first) !== first) patch.first_name = await encryptUser(cleanName(first))
  if (!badLast && cleanName(last) !== last) patch.last_name = await encryptUser(cleanName(last))

  if (!badFirst && !badLast && !badTag) {
    if (row.name_fix_deadline) patch.name_fix_deadline = null
    if (Object.keys(patch).length) {
      await db().from('users').update(patch).eq('id', row.id)
      user.firstName = user.first_name = cleanName(first)
      user.lastName = user.last_name = cleanName(last)
    }
    return null
  }

  const now = Date.now()
  let deadline = row.name_fix_deadline ? Date.parse(row.name_fix_deadline) : NaN
  if (!Number.isFinite(deadline)) {
    deadline = now + NAME_FIX_HOURS * 3_600_000
    patch.name_fix_deadline = new Date(deadline).toISOString()
  }
  const name = badFirst || badLast
  if (now < deadline) {
    if (Object.keys(patch).length) await db().from('users').update(patch).eq('id', row.id)
    return { deadline: new Date(deadline).toISOString(), name, tag: badTag }
  }

  // 12 годин минуло — підставляємо з пошти
  const email = String(user.email ?? '')
  patch.name_fix_deadline = null
  let newFirst = cleanName(first), newLast = cleanName(last)
  if (badFirst) {
    const n = namesFromEmail(email)
    newFirst = n.first
    newLast = badLast || !newLast ? n.last : newLast
  } else if (badLast) {
    newLast = ''
  }
  if (name) {
    patch.first_name = await encryptUser(newFirst)
    patch.last_name = await encryptUser(newLast)
  }
  if (badTag) patch.link_tag = await tagFromEmail(email, row.id)
  const { error } = await db().from('users').update(patch).eq('id', row.id)
  if (error) throw new Error(error.message)
  user.firstName = user.first_name = newFirst
  user.lastName = user.last_name = newLast
  if (badTag) user.link_tag = patch.link_tag
  return { autoFixed: true, name, tag: badTag }
}

const PIN_RE = /^\d{4,8}$/
const PIN_SOFT_LIMIT = 5      // після 5 помилок — пауза
const PIN_HARD_LIMIT = 10     // після 10 — вихід з усіх сеансів
const PIN_PAUSE_MS = 5 * 60_000
const MIN_PASSWORD = 6

function cleanHint(raw: unknown): string | null {
  if (raw === undefined || raw === null) return null
  const h = String(raw).trim().slice(0, 64)
  return h || null
}

function checkNewPassword(raw: unknown): string {
  const p = String(raw ?? '')
  if (p.length < MIN_PASSWORD) throw new HttpError(400, 'PASSWORD_TOO_SHORT')
  if (p.length > 128) throw new HttpError(400, 'PASSWORD_TOO_LONG')
  return p
}

async function securityRow(userId: string) {
  const { data, error } = await db().from('users')
    .select('id, is_two_factor_enabled, two_factor_hash, two_factor_hint, two_factor_reset_at, is_app_lock_enabled, app_pin, pin_failed_attempts, pin_locked_until, last_seen_privacy, privacy')
    .eq('id', userId).maybeSingle()
  if (error) throw new Error(error.message)
  if (!data) throw new HttpError(404, 'User not found')
  return data as Record<string, any>
}

/** Після вдалої перевірки: хеш старого формату (без «перцю») перезаписати у v2 — користувач нічого не помічає. */
async function upgradeHash(userId: string, column: 'app_pin' | 'two_factor_hash', stored: string | null, secret: string) {
  if (!needsRehash(stored)) return
  await db().from('users').update({ [column]: await hashSecret(secret) }).eq('id', userId)
}

async function requirePassword(row: Record<string, any>, password: unknown) {
  if (!row.is_two_factor_enabled) throw new HttpError(400, 'TWO_FACTOR_DISABLED')
  if (!password || !(await verifySecret(String(password), row.two_factor_hash))) throw new HttpError(403, 'WRONG_PASSWORD')
  await upgradeHash(row.id, 'two_factor_hash', row.two_factor_hash, String(password))
}

/** Старий PIN або щойно створена сесія (людина щойно підтвердила пошту). */
async function requirePinOrFresh(row: Record<string, any>, ctx: Ctx, currentPin: unknown) {
  if (!row.is_app_lock_enabled) return
  if (currentPin && await verifySecret(String(currentPin), row.app_pin)) {
    await upgradeHash(row.id, 'app_pin', row.app_pin, String(currentPin))
    return
  }
  if (!currentPin && isFreshSession(ctx)) return
  throw new HttpError(403, currentPin ? 'WRONG_PIN' : 'PIN_REQUIRED')
}

const ONLINE_WINDOW_MS = 45_000
const COLOR_RE = /^#[0-9a-f]{6}$/i

async function isOnlineByEmailHash(emailHash: string): Promise<boolean> {
  const { data } = await db().from('user_status').select('last_seen').eq('email', emailHash).maybeSingle()
  return !!data?.last_seen && Date.now() - new Date(data.last_seen).getTime() < ONLINE_WINDOW_MS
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

async function listUsers(excludeId: string, limit: number) {
  const { data, error } = await db().from('users')
    .select('id, first_name, last_name, email, avatar_url, banner_url, link_tag, aura_color, premium_until, privacy')
    .neq('id', excludeId).limit(limit)
  if (error) throw new Error(error.message)
  const contacts = await privateContactIds(excludeId)
  return await Promise.all((data ?? []).map(async (u: any) => {
    const premium = premiumActive(u)
    const email = await decryptUser(u.email)
    const showEmail = privacyAllows(privacyLevel(u.privacy, 'email'), excludeId, u.id, contacts)
    return {
      id: u.id,
      first_name: await decryptUser(u.first_name),
      last_name: await decryptUser(u.last_name),
      email: showEmail ? email : null,
      _email: email,
      avatar_url: premium ? u.avatar_url : staticMedia(u.avatar_url),
      banner_url: premium ? u.banner_url : staticMedia(u.banner_url),
      link_tag: u.link_tag,
      aura_color: u.aura_color,
      premium,
    }
  }))
}

serveActions('user-profile', {
  async get(body, ctx) {
    const row = await findUserRow(body, `email_hash, last_seen_privacy, privacy, ${USER_PUBLIC_COLUMNS}`)
    const user = await toClientUser(row, row.id === ctx.userId)
    const contacts = row.id !== ctx.userId ? await privateContactIds(ctx.userId) : new Set<string>()
    const visible = row.last_seen_privacy && row.last_seen_privacy !== 'everybody' && row.id !== ctx.userId
      ? presenceVisible(row as any, ctx.userId, contacts)
      : true
    if (!privacyAllows(privacyLevel(row.privacy, 'email'), ctx.userId, row.id, contacts)) user.email = null
    user.can_call = row.id === ctx.userId || privacyLevel(row.privacy, 'calls') !== 'nobody'
    user.can_message = row.id === ctx.userId || contacts.has(row.id) || privacyLevel(row.privacy, 'messages') === 'everybody'
    user.is_online = visible && row.email_hash ? await isOnlineByEmailHash(row.email_hash) : false
    return { user }
  },

  async me(_body, ctx) {
    const row = await findUserRow({ userId: ctx.userId }, `${USER_PUBLIC_COLUMNS}, name_fix_deadline, is_bot`)
    const user = await toClientUser(row, true)
    const nameFix = await enforceNames(row, user) // 12 годин на виправлення імені / тегу, далі — з пошти
    return nameFix ? { user, nameFix } : { user }
  },

  async list(_body, ctx) {
    return { users: (await listUsers(ctx.userId, 500)).map(({ _email, ...u }: any) => u) }
  },

  async search(body, ctx) {
    const q = String(body.query ?? '').toLowerCase().trim()
    if (q.length < 2) return { users: [] }
    const users = await listUsers(ctx.userId, 1000)
    const hit = (v: string | null) => !!v && v.toLowerCase().includes(q)
    // прихована пошта знаходиться лише за точним збігом (людину можна знайти, але не підглянути адресу)
    return {
      users: users.filter((u: any) => hit(u.first_name) || hit(u.last_name) || hit(u.email) || hit(u.link_tag)
        || (!!u._email && u._email.toLowerCase() === q)).slice(0, 20).map(({ _email, ...u }: any) => u),
    }
  },

  async update(body, ctx) {
    required(body, 'firstName')
    // Ім'я перевіряємо, лише коли його справді змінюють: фото чи «про себе» можна зберегти й зі старим іменем
    const { data: cur } = await db().from('users').select('avatar_url, banner_url, first_name, last_name').eq('id', ctx.userId).maybeSingle()
    const [curFirst, curLast] = await Promise.all([decryptUser((cur as any)?.first_name), decryptUser((cur as any)?.last_name)])
    const first = cleanName(body.firstName), last = cleanName(body.lastName ?? '')
    if (first !== cleanName(curFirst ?? '') || last !== cleanName(curLast ?? '')) requireNames(first, last)
    const patch: Record<string, unknown> = {
      first_name: await encryptUser(first),
      last_name: await encryptUser(last),
      about_me: await encryptUser(body.aboutMe ? censorText(String(body.aboutMe)) : ''), // лайка — зірочками
      birth_date_enc: await encryptUser(body.birthDate ? String(body.birthDate) : ''),
    }
    // Рухомі аватар/банер (GIF) — лише Premium. Без змін (той самий URL) — дозволено завжди.
    let premium: boolean | null = null
    for (const [key, col] of [['avatarUrl', 'avatar_url'], ['bannerUrl', 'banner_url']] as const) {
      if (!(key in body)) continue
      const v = body[key] ? String(body[key]).trim() : null
      if (v && (v.length > 500 || !/^https?:\/\//i.test(v))) throw new HttpError(400, `Bad ${key}`)
      if (v && isAnimatedMedia(v) && v !== (cur as any)?.[col]) {
        premium ??= await isPremium(ctx.userId)
        if (!premium) throw new HttpError(403, 'PREMIUM_REQUIRED')
      }
      // клієнт без Premium бачить перший кадр (pg_1) — не перезаписуємо ним оригінал
      if (v && cur && v === staticMedia((cur as any)[col]) && v !== (cur as any)[col]) continue
      patch[col] = v
    }

    const { data, error } = await db().from('users').update(patch).eq('id', ctx.userId).select('id')
    if (error) throw new Error(error.message)
    if (!data?.length) throw new HttpError(404, 'User not found')
    return { success: true }
  },

  async 'update-style'(body, ctx) {
    if (!(await isPremium(ctx.userId))) throw new HttpError(403, 'PREMIUM_REQUIRED')
    const style = body.style == null ? null : sanitizeStyle(body.style)
    const { error } = await db().from('users').update({ profile_style: style }).eq('id', ctx.userId)
    if (error) throw new Error(error.message)
    return { profile_style: style }
  },

  async 'update-identity'(body, ctx) {
    const tag = body.linkTag ? String(body.linkTag).trim().toLowerCase() : null
    if (tag !== null && !validTag(tag)) {
      // старий тег без змін (ще в межах 12 годин) не блокує збереження кольору аури
      const { data: meRow } = await db().from('users').select('link_tag').eq('id', ctx.userId).maybeSingle()
      if (tag !== (meRow as any)?.link_tag) {
        throw new HttpError(400, hasProfanity(tag) ? 'PROFANITY' : 'Invalid tag (latin letters, digits, _ . -, 2-32 chars)')
      }
    }
    const color = body.auraColor ? String(body.auraColor).trim().toUpperCase() : '#6C5CE7'
    if (!COLOR_RE.test(color)) throw new HttpError(400, 'Invalid aura color')

    if (tag) {
      const { data: taken } = await db().from('users').select('id').ilike('link_tag', tag).neq('id', ctx.userId).limit(1)
      if (taken?.length) throw new HttpError(409, 'Tag is already taken')
    }
    const { error } = await db().from('users').update({ link_tag: tag, aura_color: color }).eq('id', ctx.userId)
    if (error) {
      if (error.code === '23505') throw new HttpError(409, 'Tag is already taken')
      throw new Error(error.message)
    }
    return { success: true }
  },

  async 'check-tag'(body, ctx) {
    required(body, 'tag')
    const tag = String(body.tag).trim().toLowerCase()
    if (!validTag(tag)) return { available: false, reason: hasProfanity(tag) ? 'profanity' : 'invalid' }
    const { data, error } = await db().from('users').select('id').ilike('link_tag', tag).neq('id', ctx.userId).limit(1)
    if (error) throw new Error(error.message)
    return { available: !data?.length }
  },

  async 'update-email'(body, ctx) {
    required(body, 'newEmail', 'ticket')
    const newEmail = String(body.newEmail).trim().toLowerCase()
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(newEmail)) throw new HttpError(400, 'Invalid email')
    // Квиток доводить, що користувач має доступ до НОВОЇ пошти
    const newHash = await consumeTicket(newEmail, body.ticket)

    const { data: exists } = await db().from('users').select('id').eq('email_hash', newHash).neq('id', ctx.userId).limit(1)
    if (exists?.length) throw new HttpError(409, 'Email already registered')

    const { data: old } = await db().from('users').select('email_hash').eq('id', ctx.userId).maybeSingle()
    if (!old) throw new HttpError(404, 'User not found')

    const { error } = await db().from('users')
      .update({ email: await encryptUser(newEmail), email_hash: newHash })
      .eq('id', ctx.userId)
    if (error) throw new Error(error.message)

    // Переносимо онлайн-статус на новий ключ
    if (old.email_hash) await db().from('user_status').delete().eq('email', old.email_hash)
    return { success: true }
  },

  async 'update-security'() {
    throw new HttpError(410, 'Use 2fa-* / enable-app-lock / disable-app-lock')
  },

  async 'security-status'(_body, ctx) {
    const row = await securityRow(ctx.userId)
    return {
      twoFactor: {
        enabled: !!row.is_two_factor_enabled,
        hint: row.two_factor_hint ?? null,
        resetAt: row.two_factor_reset_at ?? null,
      },
      appLock: { enabled: !!row.is_app_lock_enabled },
      lastSeenPrivacy: row.last_seen_privacy ?? 'everybody',
      privacy: {
        lastSeen: row.last_seen_privacy ?? 'everybody',
        calls: privacyLevel(row.privacy, 'calls'),
        email: privacyLevel(row.privacy, 'email'),
        invites: privacyLevel(row.privacy, 'invites'),
        messages: privacyLevel(row.privacy, 'messages'),
      },
      freshSession: isFreshSession(ctx),
    }
  },

  async '2fa-enable'(body, ctx) {
    const row = await securityRow(ctx.userId)
    if (row.is_two_factor_enabled) throw new HttpError(409, 'TWO_FACTOR_ALREADY_ENABLED')
    const password = checkNewPassword(body.password)
    const { error } = await db().from('users').update({
      is_two_factor_enabled: true,
      two_factor_hash: await hashSecret(password),
      two_factor_hint: cleanHint(body.hint),
      two_factor_reset_at: null,
    }).eq('id', ctx.userId)
    if (error) throw new Error(error.message)
    return { success: true }
  },

  async '2fa-change'(body, ctx) {
    const row = await securityRow(ctx.userId)
    await requirePassword(row, body.currentPassword)
    const password = checkNewPassword(body.newPassword)
    const { error } = await db().from('users').update({
      two_factor_hash: await hashSecret(password),
      two_factor_hint: body.hint !== undefined ? cleanHint(body.hint) : row.two_factor_hint,
      two_factor_reset_at: null,
    }).eq('id', ctx.userId)
    if (error) throw new Error(error.message)
    return { success: true }
  },

  async '2fa-disable'(body, ctx) {
    const row = await securityRow(ctx.userId)
    await requirePassword(row, body.currentPassword)
    const { error } = await db().from('users').update({
      is_two_factor_enabled: false, two_factor_hash: null, two_factor_hint: null, two_factor_reset_at: null,
    }).eq('id', ctx.userId)
    if (error) throw new Error(error.message)
    return { success: true }
  },

  async '2fa-cancel-reset'(_body, ctx) {
    const { error } = await db().from('users').update({ two_factor_reset_at: null }).eq('id', ctx.userId)
    if (error) throw new Error(error.message)
    return { success: true }
  },

  async 'enable-app-lock'(body, ctx) {
    required(body, 'pin')
    const pin = String(body.pin)
    if (!PIN_RE.test(pin)) throw new HttpError(400, 'PIN must be 4-8 digits')
    const row = await securityRow(ctx.userId)
    await requirePinOrFresh(row, ctx, body.currentPin)
    const { error } = await db().from('users')
      .update({ is_app_lock_enabled: true, app_pin: await hashSecret(pin), pin_failed_attempts: 0, pin_locked_until: null })
      .eq('id', ctx.userId)
    if (error) throw new Error(error.message)
    return { success: true }
  },

  async 'disable-app-lock'(body, ctx) {
    const row = await securityRow(ctx.userId)
    await requirePinOrFresh(row, ctx, body.currentPin)
    const { error } = await db().from('users')
      .update({ is_app_lock_enabled: false, app_pin: null, pin_failed_attempts: 0, pin_locked_until: null })
      .eq('id', ctx.userId)
    if (error) throw new Error(error.message)
    return { success: true }
  },

  async 'verify-pin'(body, ctx) {
    required(body, 'pin')
    const row = await securityRow(ctx.userId)
    if (!row.is_app_lock_enabled) return { valid: true }
    if (row.pin_locked_until && new Date(row.pin_locked_until) > new Date()) {
      throw new HttpError(429, `PIN_LOCKED:${row.pin_locked_until}`)
    }
    if (await verifySecret(String(body.pin), row.app_pin)) {
      if (row.pin_failed_attempts) {
        await db().from('users').update({ pin_failed_attempts: 0, pin_locked_until: null }).eq('id', ctx.userId)
      }
      await upgradeHash(ctx.userId, 'app_pin', row.app_pin, String(body.pin))
      return { valid: true }
    }
    const attempts = (row.pin_failed_attempts ?? 0) + 1
    if (attempts >= PIN_HARD_LIMIT) {
      // Забагато спроб: виходимо з усіх сеансів — далі лише вхід через пошту
      await db().from('users').update({ pin_failed_attempts: 0, pin_locked_until: null }).eq('id', ctx.userId)
      await db().from('sessions').update({ revoked_at: new Date().toISOString() })
        .eq('user_id', ctx.userId).is('revoked_at', null)
      throw new HttpError(401, 'SESSION_INVALID')
    }
    const lockedUntil = attempts % PIN_SOFT_LIMIT === 0 ? new Date(Date.now() + PIN_PAUSE_MS).toISOString() : null
    await db().from('users').update({ pin_failed_attempts: attempts, pin_locked_until: lockedUntil }).eq('id', ctx.userId)
    return { valid: false, attemptsLeft: PIN_HARD_LIMIT - attempts, lockedUntil }
  },

  async 'set-privacy'(body, ctx) {
    const allowed: Record<string, string[]> = {
      lastSeen: ['everybody', 'contacts', 'nobody'],
      calls: ['everybody', 'nobody'],
      email: ['everybody', 'contacts', 'nobody'],
      invites: ['everybody', 'contacts', 'nobody'],
      messages: ['everybody', 'contacts'],
    }
    const given = Object.keys(allowed).filter((k) => body[k] !== undefined && body[k] !== null)
    if (!given.length) throw new HttpError(400, 'Nothing to change')
    for (const k of given) if (!allowed[k].includes(String(body[k]))) throw new HttpError(400, 'Invalid value: ' + k)
    const patch: Record<string, unknown> = {}
    if (body.lastSeen !== undefined && body.lastSeen !== null) patch.last_seen_privacy = String(body.lastSeen)
    const rest = given.filter((k) => k !== 'lastSeen')
    if (rest.length) {
      const { data: cur } = await db().from('users').select('privacy').eq('id', ctx.userId).maybeSingle()
      const next: Record<string, string> = { ...((cur as any)?.privacy ?? {}) }
      for (const k of rest) next[k] = String(body[k])
      patch.privacy = next
    }
    const { error } = await db().from('users').update(patch).eq('id', ctx.userId)
    if (error) throw new Error(error.message)
    return { success: true }
  },
})

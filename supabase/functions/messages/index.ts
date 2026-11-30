// messages — повідомлення. Усі дії вимагають сесію; користувач береться з сесії.
//
//   list       { chatId, tail?, light? }                   → { messages[], participants[] }
//              tail  — лише N останніх (для опитування; 1..200), light — без списку учасників
//   send       { chatId, content, replyToMessageId?, forwardedFrom?: { id?, name? } } → { id }
//   edit       { messageId, newContent }
//   delete     { messageId }                               (лише власні)
//   mark-read  { chatId }                                  → { updated }
//   unread     {}                                          → { messages[], incomingCall? }  (чужі непрочитані для МЕНЕ в усіх моїх чатах
//              + дзвінок, що зараз дзвонить мені)
//   sync       {}                                          → { messages[], incomingCall?, sig, presence{userId: bool}, reminders[] }
//              те саме + «зліпок» списку чатів (sig змінився → перезавантажити список) і онлайн співрозмовників
//   react      { messageId, emoji }                        → { reactions[], active }  (та сама емодзі ще раз — знімає реакцію)
//   delete-many { messageIds[] }                           → { deleted[] }  (лише власні, до 100 за раз)
//   pin        { chatId, messageId|null }                  → { pinnedMessageId }  (одне закріплене на чат; група/канал — owner/admin)
//   readers    { messageId }                               → { readers[] }  (хто прочитав моє повідомлення в групі — за last_read_at)
//   list повертає ще pinned — закріплене повідомлення чату (або null)
//
// Згадки: send/edit розбирають ~теги учасників і відповіді (message_mentions). У list і sync/unread
// кожне повідомлення має mentions_me: true, якщо воно згадує мене (або відповідає на моє).
//
// Реакції: одна від користувача на повідомлення (як у Telegram). У list кожне повідомлення має
// reactions: [{ emoji, count, mine, who[] }] — who: імена тих, хто поставив (до 10, для підказки).
//
// У каналах писати можуть лише owner/admin. Стан "прочитано" для кожного учасника — chat_participants.last_read_at;
// messages.is_read лишається як "хтось прочитав" (для галочок у відправника).

import {
  db, decryptMessage, decryptUser, encryptMessage, HttpError,
  requireParticipant, requireUuid, serveActions,
} from '../_shared/common.ts'
import { incomingCallFor } from '../_shared/calls.ts'
import { flushScheduled, takeDueReminders } from '../_shared/planner.ts'
import { mentionedMessageIds, recordMentions } from '../_shared/mentions.ts'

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

const MAX_CONTENT = 20_000

/** Фонова робота після відповіді (EdgeRuntime.waitUntil): відповідь не чекає на прибирання. */
function bg(p: PromiseLike<unknown>) {
  const pr = Promise.resolve(p).catch((e) => console.error('[bg]', (e as Error)?.message))
  const rt = (globalThis as any).EdgeRuntime
  if (rt?.waitUntil) rt.waitUntil(pr)
}


// ── Realtime: «поштова скринька» користувача ──
// Публічний канал Supabase Realtime з назвою, яку неможливо вгадати (HMAC від id на серверному ключі).
// Сервер шле туди лише підказки «щось змінилось» (без тексту повідомлень) — клієнт сам дотягує дані.
// Однаковий код у messages / presence / calls: назва скриньки мусить збігатися.
const RT_KEY = Deno.env.get('SUPABASE_SERVICE_ROLE_KEY') ?? Deno.env.get('SERVICE_ROLE_KEY') ?? ''
const RT_BASE = Deno.env.get('SUPABASE_URL') ?? ''
let rtHmac: Promise<CryptoKey> | null = null

async function inboxTopic(userId: string): Promise<string> {
  rtHmac ??= crypto.subtle.importKey('raw', new TextEncoder().encode('lu-inbox:' + RT_KEY),
    { name: 'HMAC', hash: 'SHA-256' }, false, ['sign'])
  const s = new Uint8Array(await crypto.subtle.sign('HMAC', await rtHmac, new TextEncoder().encode(userId)))
  return 'lu-' + Array.from(s.slice(0, 16)).map((b) => b.toString(16).padStart(2, '0')).join('')
}

/** Підказка в скриньки користувачів (одним запитом). Помилки лише в лог — основна дія не страждає. */
async function notify(userIds: string[], event: string, payload: Record<string, unknown>) {
  const ids = [...new Set(userIds.filter(Boolean))]
  if (!ids.length || !RT_KEY || !RT_BASE) return
  const messages = await Promise.all(ids.map(async (id) => ({ topic: await inboxTopic(id), event, payload })))
  const r = await fetch(`${RT_BASE}/realtime/v1/api/broadcast`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', apikey: RT_KEY, Authorization: `Bearer ${RT_KEY}` },
    body: JSON.stringify({ messages }),
  }).catch((e) => { console.error('[rt]', (e as Error)?.message); return null })
  if (r && !r.ok) console.error('[rt]', r.status, await r.text().catch(() => ''))
  else await r?.body?.cancel()
}

/** Усім учасникам чату (разом із моїми іншими пристроями): «у чаті щось змінилось». */
async function notifyChat(chatId: string, kind: string) {
  const { data } = await db().from('chat_participants').select('user_id').eq('chat_id', chatId)
  await notify((data ?? []).map((r: any) => r.user_id), 'chat', { chatId, kind })
}

/** Дозволені реакції (набір має збігатися з клієнтом). */
const ALLOWED_REACTIONS = ['👍', '👎', '❤️', '🔥', '🥰', '👏', '😁', '🤔', '🤯', '😱', '😢', '🎉', '🤩', '🙏', '💯', '😂']

type ReactionAgg = { emoji: string; count: number; mine: boolean; who: string[] }

/** Згортає рядки message_reactions у { messageId → [{ emoji, count, mine, who }] }. */
function aggregateReactions(rows: any[], me: string, names: Map<string, string>): Map<string, ReactionAgg[]> {
  const byMsg = new Map<string, Map<string, ReactionAgg>>()
  for (const r of rows) {
    let m = byMsg.get(r.message_id)
    if (!m) { m = new Map(); byMsg.set(r.message_id, m) }
    let a = m.get(r.emoji)
    if (!a) { a = { emoji: r.emoji, count: 0, mine: false, who: [] }; m.set(r.emoji, a) }
    a.count++
    if (r.user_id === me) a.mine = true
    const n = names.get(r.user_id)
    if (n && a.who.length < 10) a.who.push(n)
  }
  const out = new Map<string, ReactionAgg[]>()
  // Порядок: більше реакцій — лівіше; за рівності — та, що з'явилась раніше
  for (const [id, m] of byMsg) out.set(id, [...m.values()].sort((x, y) => y.count - x.count))
  return out
}

async function reactorNames(userIds: string[]): Promise<Map<string, string>> {
  const names = new Map<string, string>()
  const ids = [...new Set(userIds)]
  if (!ids.length) return names
  const { data } = await db().from('users').select('id, first_name').in('id', ids)
  for (const u of data ?? []) names.set(u.id, (await decryptUser(u.first_name)) ?? '')
  return names
}

async function reactionsForMessage(messageId: string, me: string): Promise<ReactionAgg[]> {
  const { data } = await db().from('message_reactions').select('message_id, user_id, emoji, created_at')
    .eq('message_id', messageId).order('created_at', { ascending: true })
  const rows = data ?? []
  const names = await reactorNames(rows.map((r) => r.user_id))
  return aggregateReactions(rows, me, names).get(messageId) ?? []
}

function cleanContent(raw: unknown): string {
  const s = String(raw ?? '')
  if (!s.trim()) throw new HttpError(400, 'content required')
  if (s.length > MAX_CONTENT) throw new HttpError(413, 'Message too long')
  return s
}

// ── Приватність пошти (users.privacy.email: everybody | contacts | nobody; за замовчуванням contacts) ──
// Пошту відправника й учасників віддаємо лише тим, кому людина дозволила (як user-profile get).
// Замість прихованої sender_email — "<id>@hidden.linkup": старі клієнти не ламаються, а профіль відкривається за id.
const contactsCache = new Map<string, { at: number; ids: Set<string> }>()
const privacyCache = new Map<string, { at: number; level: string }>()
const CACHE_MS = 60_000

async function contactsOf(userId: string): Promise<Set<string>> {
  const hit = contactsCache.get(userId)
  if (hit && Date.now() - hit.at < CACHE_MS) return hit.ids
  const { data: mine } = await db().from('chat_participants').select('chat_id, chats!inner(type)')
    .eq('user_id', userId).eq('chats.type', 'private')
  const chatIds = (mine ?? []).map((r: any) => r.chat_id)
  const ids = new Set<string>()
  if (chatIds.length) {
    const { data: others } = await db().from('chat_participants').select('user_id').in('chat_id', chatIds).neq('user_id', userId)
    for (const r of others ?? []) ids.add((r as any).user_id)
  }
  if (contactsCache.size > 5000) contactsCache.clear()
  contactsCache.set(userId, { at: Date.now(), ids })
  return ids
}

async function hiddenEmails(viewerId: string, userIds: string[]): Promise<Set<string>> {
  const ids = [...new Set(userIds.filter((id) => id && id !== viewerId))]
  const hidden = new Set<string>()
  if (!ids.length) return hidden
  const now = Date.now()
  const missing = ids.filter((id) => { const c = privacyCache.get(id); return !c || now - c.at >= CACHE_MS })
  if (missing.length) {
    const { data } = await db().from('users').select('id, privacy').in('id', missing)
    if (privacyCache.size > 20000) privacyCache.clear()
    for (const u of data ?? []) {
      const v = (u as any).privacy?.email
      privacyCache.set((u as any).id, { at: now, level: v === 'everybody' || v === 'nobody' ? v : 'contacts' })
    }
  }
  let contacts: Set<string> | null = null
  for (const id of ids) {
    const level = privacyCache.get(id)?.level ?? 'contacts'
    if (level === 'everybody') continue
    if (level === 'nobody') { hidden.add(id); continue }
    contacts ??= await contactsOf(viewerId)
    if (!contacts.has(id)) hidden.add(id)
  }
  return hidden
}

async function mapMessages(rows: any[], viewerId?: string) {
  const hidden = viewerId ? await hiddenEmails(viewerId, rows.map((m) => m.sender_id)) : new Set<string>()
  const cache = new Map<string, Promise<string | null>>()
  const dec = (v: string | undefined | null) => {
    if (!v) return Promise.resolve(null)
    if (!cache.has(v)) cache.set(v, decryptUser(v))
    return cache.get(v)!
  }
  return await Promise.all(rows.map(async (m) => {
    const [email, first, last] = await Promise.all([dec(m.users?.email), dec(m.users?.first_name), dec(m.users?.last_name)])
    return {
      id: m.id,
      chat_id: m.chat_id,
      sender_id: m.sender_id,
      sender_email: hidden.has(m.sender_id) ? `${m.sender_id}@hidden.linkup` : email,
      sender_name: [first, last].filter(Boolean).join(' ') || null,
      sender_aura: m.users?.aura_color ?? null,
      avatar_url: m.users?.avatar_url ?? null,
      // Капсула часу: до unlock_at текст не віддається нікому (навіть автору) — лише дата
      content: m.unlock_at && m.capsule_content
        ? (Date.parse(m.unlock_at) <= Date.now()
            ? 'CAPSULE_OPEN:' + new Date(m.unlock_at).toISOString() + '|' + ((await decryptMessage(m.capsule_content)) ?? '')
            : 'CAPSULE:' + new Date(m.unlock_at).toISOString())
        : await decryptMessage(m.content),
      created_at: m.created_at,
      is_read: m.is_read,
      is_edited: m.is_edited,
      reply_to_message_id: m.reply_to_message_id ?? null,
      forwarded_from: m.forwarded_from ?? null,
      ttl_seconds: m.ttl_seconds ?? null,
      expires_at: m.expires_at ?? null,
    }
  }))
}

const MSG_COLUMNS = 'id, chat_id, sender_id, content, created_at, is_read, is_edited, reply_to_message_id, forwarded_from, ttl_seconds, expires_at, unlock_at, capsule_content, users!sender_id(email, first_name, last_name, avatar_url, aura_color)'

/** Секретні чати: прибрати повідомлення, чий таймер самознищення вийшов. */
async function purgeExpired() {
  const { error } = await db().rpc('purge_expired')
  if (error) console.error('[messages:purge]', error.message)
}

/** Капсули, чий час настав: атомарно позначаємо (щоб не розіслати двічі) і просимо push сповістити учасників.
 *  Кличе sync у фоні (його щокілька секунд викликають усі відкриті застосунки), не частіше ніж раз на 5 с на екземпляр. */
let capsulesCheckedAt = 0
async function announceCapsules() {
  if (Date.now() - capsulesCheckedAt < 5_000) return
  capsulesCheckedAt = Date.now()
  const now = new Date().toISOString()
  const { data, error } = await db().from('messages').update({ capsule_announced_at: now })
    .not('capsule_content', 'is', null).is('capsule_announced_at', null).eq('is_deleted', false)
    .lte('unlock_at', now).gt('unlock_at', new Date(Date.now() - 86_400_000).toISOString())
    .select('id')
  if (error || !data?.length) return
  const key = Deno.env.get('SUPABASE_SERVICE_ROLE_KEY') ?? Deno.env.get('SERVICE_ROLE_KEY')
  const base = Deno.env.get('SUPABASE_URL')
  if (!key || !base) return
  await Promise.all(data.map((m: any) => fetch(`${base}/functions/v1/push`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', 'Authorization': `Bearer ${key}`, 'x-push-secret': key },
    body: JSON.stringify({ capsule: { id: m.id } }),
  }).catch(() => null)))
}

/** Скільки після останнього «я тут» людина ще вважається онлайн (heartbeat — кожні 20 с). */
const ONLINE_WINDOW_MS = 45_000

/** Чи друкує partnerId мені просто зараз (typing_status: ключі — HMAC-хеш email, як у presence). */
const TYPING_WINDOW_MS = 4_000
async function typingTo(partnerId: string, myHash: string): Promise<boolean> {
  const { data: u } = await db().from('users').select('email_hash').eq('id', partnerId).maybeSingle()
  const h = (u as any)?.email_hash
  if (!h) return false
  const { data } = await db().from('typing_status').select('receiver_email, last_typed_at').eq('sender_email', h).maybeSingle()
  return !!data && data.receiver_email === myHash && Date.now() - Date.parse(data.last_typed_at) < TYPING_WINDOW_MS
}

/** Фонове прибирання з pulse — не частіше ніж раз на 5 с на екземпляр функції. */
let houseAt = 0

/** Чужі непрочитані повідомлення для користувача в усіх його чатах. */
async function unreadFor(userId: string) {
  const { data: parts } = await db().from('chat_participants').select('chat_id, last_read_at, cleared_at').eq('user_id', userId)
  const rows: { chat_id: string; last_read_at: string | null; cleared_at: string | null }[] = parts ?? []
  if (!rows.length) return []
  // «прочитано до» = пізніше з last_read_at і cleared_at (очищене — не непрочитане)
  const readAt = new Map<string, number>(rows.map((r) => [r.chat_id, Math.max(
    r.last_read_at ? Date.parse(r.last_read_at) : 0, r.cleared_at ? Date.parse(r.cleared_at) : 0)]))
  const oldest = new Date(Math.min(...rows.map((r) => readAt.get(r.chat_id) ?? 0))).toISOString()
  const { data, error } = await db().from('messages').select(MSG_COLUMNS)
    .in('chat_id', rows.map((r) => r.chat_id)).neq('sender_id', userId)
    .eq('is_deleted', false).gt('created_at', oldest)
    .order('created_at', { ascending: false }).limit(300)
  if (error) throw new Error(error.message)
  const fresh = (data ?? []).filter((m: any) => Date.parse(m.created_at) > (readAt.get(m.chat_id) ?? 0)).reverse()
  // is_read=false — щоб старий клієнт трактував їх як непрочитані
  const mentioned = await mentionedMessageIds(userId, fresh.map((m: any) => m.id))
  return (await mapMessages(fresh, userId)).map((m) => ({ ...m, is_read: false, mentions_me: mentioned.has(m.id) }))
}


// ───────── «Поруч» (чат без інтернету): перевірка й доставка особистих конвертів ─────────
const MESH_MAX_AGE = 7 * 86_400_000
function meshCanonical(e: any): string {
  const s = (x: unknown) => (x === undefined || x === null ? '' : String(x))
  return ['1', s(e.id), s(e.k), s(e.f), s(e.n), String(Number(e.t) || 0), s(e.to), s(e.sp), s(e.sd), s(e.rd), s(e.c)].join('\n')
}
/** Підпис Java (DER) → формат WebCrypto (r‖s по 32 байти). */
function meshDerToRaw(der: Uint8Array): Uint8Array {
  let i = 2
  if (der[1] & 0x80) i = 2 + (der[1] & 0x7f)
  const read = () => {
    if (der[i++] !== 0x02) throw new Error('bad sig')
    const len = der[i++]
    let x = der.slice(i, i + len)
    i += len
    while (x.length > 32 && x[0] === 0) x = x.slice(1)
    const out = new Uint8Array(32)
    out.set(x, 32 - x.length)
    return out
  }
  const r = read(), s = read()
  const raw = new Uint8Array(64)
  raw.set(r, 0)
  raw.set(s, 32)
  return raw
}
async function meshDeliverOne(e: any): Promise<string> {
  if (Number(e?.v) !== 1 || e.k !== 'dm') return 'kind'
  const f = String(e.f ?? ''), to = String(e.to ?? '')
  if (!/^[0-9a-f-]{36}$/i.test(f) || !/^[0-9a-f-]{36}$/i.test(to) || f === to) return 'ids'
  const t = Number(e.t)
  if (!Number.isFinite(t) || t < Date.now() - MESH_MAX_AGE || t > Date.now() + 10 * 60_000) return 'time'
  if (typeof e.c !== 'string' || e.c.length > 6000 || typeof e.s !== 'string' || typeof e.sp !== 'string') return 'shape'
  const { data: exists } = await db().from('messages').select('id').eq('id', e.id).maybeSingle()
  if (exists) return 'dup'
  const { data: su } = await db().from('users').select('mesh_pub, system_role').eq('id', f).maybeSingle()
  let pk: any = null
  try { pk = JSON.parse((su as any)?.mesh_pub ?? 'null') } catch { pk = null }
  if (!pk?.s || pk.s !== e.sp || pk.d !== e.sd) return 'key'
  const bytes = (x: string) => Uint8Array.from(atob(x), (ch) => ch.charCodeAt(0))
  const key = await crypto.subtle.importKey('spki', bytes(pk.s), { name: 'ECDSA', namedCurve: 'P-256' }, false, ['verify'])
  let raw: Uint8Array
  try { raw = meshDerToRaw(bytes(e.s)) } catch { return 'sig' }
  const ok = await crypto.subtle.verify({ name: 'ECDSA', hash: 'SHA-256' }, key, raw, new TextEncoder().encode(meshCanonical(e)))
  if (!ok) return 'sig'
  // той самий особистий чат; блокування й закрита скринька адміністратора — як у send
  const { data: pc } = await db().rpc('get_private_chat_id', { user_a: f, user_b: to })
  const chatId = (pc as any)?.[0]?.chat_id
  if (!chatId) return 'nochat'
  const { data: blocks } = await db().from('user_blocks').select('id').eq('blocker_id', to).eq('blocked_id', f).limit(1)
  if (blocks?.length) return 'blocked'
  if ((su as any)?.system_role !== 'admin') {
    const { data: adm } = await db().from('users').select('id').eq('id', to).eq('system_role', 'admin').maybeSingle()
    if (adm) return 'admin'
  }
  const stored = JSON.stringify({ v: 1, id: e.id, k: e.k, f, n: e.n ?? '', t, to, sp: e.sp, sd: e.sd, rd: e.rd, c: e.c, s: e.s })
  const { error } = await db().from('messages').insert({ id: e.id, chat_id: chatId, sender_id: f, content: await encryptMessage('MESH:' + stored) })
  if (error) {
    if (/duplicate|unique/i.test(error.message)) return 'dup'
    throw new Error(error.message)
  }
  bg(notifyChat(chatId, 'new'))
  return 'ok'
}

serveActions('messages', {
  async list(body, ctx) {
    requireUuid(body, 'chatId')
    // Участь у чаті й «очищено для мене» — одним запитом; прибирання секретних — у фоні
    // (повідомлення з вичерпаним таймером і так відсіює фільтр expires_at нижче)
    const { data: meRows } = await db().from('chat_participants').select('cleared_at, chats!inner(pinned_message_id)')
      .eq('chat_id', body.chatId).eq('user_id', ctx.userId).limit(1)
    if (!meRows?.length) throw new HttpError(403, 'Not a participant of this chat')
    const me = meRows[0]
    bg(purgeExpired())
    const tail = Math.max(0, Math.min(200, Number(body.tail) || 0))
    const light = body.light === true || body.light === 'true'
    let mq = db().from('messages').select(MSG_COLUMNS)
      .eq('chat_id', body.chatId).eq('is_deleted', false)
    if (me?.cleared_at) mq = mq.gt('created_at', me.cleared_at)
    mq = mq.or(`expires_at.is.null,expires_at.gt.${new Date().toISOString()}`)
    // tail: беремо останні N (спадання) і розвертаємо у звичайний порядок
    // Повідомлення й учасники — паралельно
    const [{ data: rawOrdered, error }, { data: parts }] = await Promise.all([
      tail ? mq.order('created_at', { ascending: false }).limit(tail) : mq.order('created_at', { ascending: true }).limit(1000),
      light ? Promise.resolve({ data: [] as any[] }) : db().from('chat_participants')
        .select('role, users!inner(id, first_name, last_name, email, avatar_url, link_tag, aura_color)')
        .eq('chat_id', body.chatId),
    ]) as [any, any]
    if (error) throw new Error(error.message)
    const raw = tail ? [...(rawOrdered ?? [])].reverse() : rawOrdered
    const mappedP = mapMessages(raw ?? [], ctx.userId) // розшифровка — паралельно з наступними запитами
    const hiddenP = (parts ?? []).length ? await hiddenEmails(ctx.userId, (parts ?? []).map((p: any) => p.users.id)) : new Set<string>()
    const participants = await Promise.all((parts ?? []).map(async (p: any) => ({
      id: p.users.id,
      first_name: await decryptUser(p.users.first_name),
      last_name: await decryptUser(p.users.last_name),
      email: hiddenP.has(p.users.id) ? null : await decryptUser(p.users.email),
      avatar_url: p.users.avatar_url,
      link_tag: p.users.link_tag,
      aura_color: p.users.aura_color,
      role: p.role ?? 'member',
    })))
    // Реакції всього чату одним запитом
    const ids = (raw ?? []).map((m: any) => m.id)
    const mentionedP = mentionedMessageIds(ctx.userId, ids) // паралельно з реакціями
    const { data: reacts } = tail
      ? (ids.length
          ? await db().from('message_reactions').select('message_id, user_id, emoji, created_at')
              .in('message_id', ids).order('created_at', { ascending: true })
          : { data: [] as any[] })
      : await db().from('message_reactions')
          .select('message_id, user_id, emoji, created_at, messages!inner(chat_id)')
          .eq('messages.chat_id', body.chatId).order('created_at', { ascending: true })
    const names = new Map(participants.map((p) => [p.id, p.first_name ?? '']))
    const missing = (reacts ?? []).map((r: any) => r.user_id).filter((id: string) => !names.has(id))
    if (missing.length) for (const [id, n] of await reactorNames(missing)) names.set(id, n)
    const agg = aggregateReactions(reacts ?? [], ctx.userId, names)

    const mentioned = await mentionedP
    const messages = (await mappedP).map((m) => ({ ...m, reactions: agg.get(m.id) ?? [], mentions_me: mentioned.has(m.id) }))
    // Закріплене повідомлення чату: з уже завантажених або окремим запитом
    const pinnedId: string | null = (me as any)?.chats?.pinned_message_id ?? null
    let pinned: any = pinnedId ? (messages as any[]).find((m: any) => m.id === pinnedId) ?? null : null
    if (pinnedId && !pinned) {
      const { data: pr } = await db().from('messages').select(MSG_COLUMNS).eq('id', pinnedId).eq('is_deleted', false).maybeSingle()
      if (pr && (!me?.cleared_at || Date.parse((pr as any).created_at) > Date.parse(me.cleared_at))) {
        pinned = (await mapMessages([pr], ctx.userId))[0] ?? null
      }
    }
    return { messages, participants, pinned }
  },

  async react(body, ctx) {
    requireUuid(body, 'messageId')
    const emoji = String(body.emoji ?? '')
    if (!ALLOWED_REACTIONS.includes(emoji)) throw new HttpError(400, 'Unsupported reaction')

    const { data: msg } = await db().from('messages').select('id, chat_id').eq('id', body.messageId).maybeSingle()
    if (!msg) throw new HttpError(404, 'Message not found')
    await requireParticipant(msg.chat_id, ctx.userId)

    const { data: existing } = await db().from('message_reactions').select('emoji')
      .eq('message_id', msg.id).eq('user_id', ctx.userId).maybeSingle()

    let active: string | null = emoji
    if (existing?.emoji === emoji) {
      await db().from('message_reactions').delete().eq('message_id', msg.id).eq('user_id', ctx.userId)
      active = null
    } else {
      const { error } = await db().from('message_reactions').upsert(
        { message_id: msg.id, user_id: ctx.userId, emoji, created_at: new Date().toISOString() },
        { onConflict: 'message_id,user_id' })
      if (error) throw new Error(error.message)
    }
    bg(notifyChat(msg.chat_id, 'react'))
    return { reactions: await reactionsForMessage(msg.id, ctx.userId), active }
  },

  async send(body, ctx) {
    requireUuid(body, 'chatId')
    let content = cleanContent(body.content)
    await requireParticipant(body.chatId, ctx.userId)

    // Приватний чат: не можна писати, якщо співрозмовник заблокував
    const { data: chat } = await db().from('chats').select('type, secret_ttl').eq('id', body.chatId).maybeSingle()
    // Секретний чат: сервер приймає лише шифротекст, зашифрований на пристрої
    if (chat?.type === 'secret' && !content.startsWith('E2E:')) throw new HttpError(400, 'SECRET_REQUIRES_E2E')
    if (chat?.type === 'channel') {
      const { data: me } = await db().from('chat_participants').select('role')
        .eq('chat_id', body.chatId).eq('user_id', ctx.userId).maybeSingle()
      if (me?.role !== 'owner' && me?.role !== 'admin') throw new HttpError(403, 'Only channel admins can post')
      content = censorContent(content) // дописи в каналах — без лайки (зірочками)
    }
    if (chat?.type === 'private' || chat?.type === 'secret') {
      const { data: others } = await db().from('chat_participants').select('user_id')
        .eq('chat_id', body.chatId).neq('user_id', ctx.userId)
      const otherIds = (others ?? []).map((o) => o.user_id)
      if (otherIds.length) {
        const { data: blocks } = await db().from('user_blocks').select('id')
          .in('blocker_id', otherIds).eq('blocked_id', ctx.userId).limit(1)
        if (blocks?.length) throw new HttpError(403, 'You are blocked by this user')
        if (ctx.role !== 'admin') { // адміністратору LinkUp писати не можна (сам він пише кожному)
          const { data: adm } = await db().from('users').select('id').in('id', otherIds).eq('system_role', 'admin').limit(1)
          if (adm?.length) throw new HttpError(403, 'ADMIN_INBOX_CLOSED')
        }
      }
    }

    // Капсула часу: unlockAt — коли відкрити (від 30 с до 5 років; не в секретних чатах і каналах)
    let unlockAt: string | null = null
    if (body.unlockAt != null && body.unlockAt !== '') {
      const t = Date.parse(String(body.unlockAt))
      if (!Number.isFinite(t)) throw new HttpError(400, 'Invalid unlockAt')
      if (t < Date.now() + 30_000) throw new HttpError(400, 'unlockAt must be in the future')
      if (t > Date.now() + 5 * 366 * 86_400_000) throw new HttpError(400, 'unlockAt is too far')
      if (chat?.type === 'secret' || chat?.type === 'channel') throw new HttpError(400, 'Capsules are not available in this chat')
      unlockAt = new Date(t).toISOString()
    }

    let replyTo: string | null = null
    if (body.replyToMessageId) {
      requireUuid(body, 'replyToMessageId')
      const { data: r } = await db().from('messages').select('id').eq('id', body.replyToMessageId).eq('chat_id', body.chatId).maybeSingle()
      replyTo = r ? r.id : null
    }

    // Переслане: автор оригіналу (ім'я — з профілю, якщо відомий id; інакше те, що прийшло, до 64 символів)
    let forwardedFrom: { id: string | null, name: string | null } | null = null
    const fw = body.forwardedFrom
    if (fw && typeof fw === 'object') {
      const fid = typeof fw.id === 'string' && /^[0-9a-f-]{36}$/i.test(fw.id) ? fw.id : null
      let fname = typeof fw.name === 'string' ? fw.name.trim().slice(0, 64) : ''
      if (fid) {
        const { data: fu } = await db().from('users').select('first_name, last_name').eq('id', fid).maybeSingle()
        // імена в БД зашифровані — розшифровуємо, інакше в «Переслано від» потрапляв шифротекст
        const full = fu ? [await decryptUser(fu.first_name), await decryptUser(fu.last_name)].filter(Boolean).join(' ').trim() : ''
        if (full) fname = full.slice(0, 64)
      }
      if (fid || fname) forwardedFrom = { id: fid, name: fname || null }
    }

    const { data, error } = await db().from('messages').insert({
      chat_id: body.chatId,
      sender_id: ctx.userId,
      content: await encryptMessage(unlockAt ? 'CAPSULE:' + unlockAt : content),
      ...(unlockAt ? { unlock_at: unlockAt, capsule_content: await encryptMessage(content) } : {}),
      reply_to_message_id: replyTo,
      forwarded_from: forwardedFrom,
      ttl_seconds: chat?.type === 'secret' && chat.secret_ttl > 0 ? chat.secret_ttl : null,
    }).select('id').single()
    if (error) throw new Error(error.message)
    // Згадки (у секретних чатах сервер тексту не бачить)
    const mentioned = chat?.type === 'secret' || unlockAt ? [] : await recordMentions({
      messageId: data.id, chatId: body.chatId, senderId: ctx.userId, text: content, replyToMessageId: replyTo,
    })
    bg(notifyChat(body.chatId, 'new'))
    return { id: data.id, mentioned: mentioned.length }
  },

  // «Поруч»: { envelopes: [<конверт>] } → { accepted, rejected }. Донести може будь-хто з ланцюжка, у кого з'явився інтернет;
  // вміст лишається зашифрованим для отримувача (у чаті — «MESH:{конверт}», телефон розшифровує сам).
  async 'mesh-deliver'(body, _ctx) {
    const list = Array.isArray(body.envelopes) ? body.envelopes.slice(0, 50) : []
    const accepted: string[] = [], rejected: string[] = []
    for (const item of list) {
      let e: any
      try { e = typeof item === 'string' ? JSON.parse(item) : item } catch { continue }
      const id = String(e?.id ?? '')
      if (!/^[0-9a-f-]{36}$/i.test(id)) continue
      try {
        const res = await meshDeliverOne(e)
        if (res === 'ok' || res === 'dup') accepted.push(id)
        else rejected.push(id)
      } catch (err) {
        console.warn('[mesh-deliver]', (err as Error).message) // тимчасова помилка — спробують ще раз
      }
    }
    return { accepted, rejected }
  },

  async edit(body, ctx) {
    requireUuid(body, 'messageId')
    let content = cleanContent(body.newContent)
    const { data: orig } = await db().from('messages').select('chat_id, reply_to_message_id, chats!inner(type)').eq('id', body.messageId).maybeSingle()
    if ((orig as any)?.chats?.type === 'secret') throw new HttpError(403, 'Editing is disabled in secret chats')
    if ((orig as any)?.chats?.type === 'channel') content = censorContent(content)
    const { data, error } = await db().from('messages')
      .update({ content: await encryptMessage(content), is_edited: true })
      .eq('id', body.messageId).eq('sender_id', ctx.userId).is('capsule_content', null).select('id')
    if (error) throw new Error(error.message)
    if (!data?.length) throw new HttpError(403, 'Not your message')
    await recordMentions({
      messageId: body.messageId, chatId: (orig as any).chat_id, senderId: ctx.userId, text: content,
      replyToMessageId: (orig as any).reply_to_message_id, replace: true,
    })
    bg(notifyChat((orig as any).chat_id, 'edit'))
    return { success: true }
  },

  async delete(body, ctx) {
    requireUuid(body, 'messageId')
    const { data, error } = await db().from('messages').delete()
      .eq('id', body.messageId).eq('sender_id', ctx.userId).select('id, chat_id')
    if (error) throw new Error(error.message)
    if (!data?.length) throw new HttpError(403, 'Not your message')
    bg(notifyChat((data[0] as any).chat_id, 'delete'))
    return { success: true }
  },

  // Кілька власних повідомлень одним запитом (вибір повідомлень у мобільному клієнті)
  async 'delete-many'(body, ctx) {
    const ids = Array.isArray(body.messageIds) ? [...new Set((body.messageIds as unknown[]).map(String))] : []
    if (!ids.length || ids.length > 100 || ids.some((id) => !/^[0-9a-f-]{36}$/i.test(id))) throw new HttpError(400, 'messageIds invalid')
    const { data, error } = await db().from('messages').delete()
      .in('id', ids).eq('sender_id', ctx.userId).select('id, chat_id')
    if (error) throw new Error(error.message)
    for (const chatId of new Set((data ?? []).map((r: any) => r.chat_id as string))) bg(notifyChat(chatId, 'delete'))
    return { deleted: (data ?? []).map((r: any) => r.id) }
  },

  // Закріплене повідомлення: одне на чат (messageId: null — відкріпити).
  // Особисті чати й нотатки — будь-хто з учасників; групи й канали — owner/admin.
  async pin(body, ctx) {
    requireUuid(body, 'chatId')
    const { data: me } = await db().from('chat_participants').select('role, chats!inner(type)')
      .eq('chat_id', body.chatId).eq('user_id', ctx.userId).maybeSingle()
    if (!me) throw new HttpError(403, 'Not a participant of this chat')
    const type = (me as any).chats?.type
    const role = (me as any).role
    if ((type === 'group' || type === 'channel') && role !== 'owner' && role !== 'admin') throw new HttpError(403, 'Only admins can pin messages')
    let messageId: string | null = null
    if (body.messageId) {
      requireUuid(body, 'messageId')
      const { data: m } = await db().from('messages').select('id')
        .eq('id', body.messageId).eq('chat_id', body.chatId).eq('is_deleted', false).maybeSingle()
      if (!m) throw new HttpError(404, 'Message not found')
      messageId = (m as any).id
    }
    const { error } = await db().from('chats').update({ pinned_message_id: messageId }).eq('id', body.chatId)
    if (error) throw new Error(error.message)
    bg(notifyChat(body.chatId, 'pin'))
    return { pinnedMessageId: messageId }
  },

  // Хто з учасників групи вже прочитав МОЄ повідомлення (chat_participants.last_read_at ≥ часу повідомлення)
  async readers(body, ctx) {
    requireUuid(body, 'messageId')
    const { data: m } = await db().from('messages').select('chat_id, sender_id, created_at, chats!inner(type)')
      .eq('id', body.messageId).maybeSingle()
    if (!m) throw new HttpError(404, 'Message not found')
    const msg = m as any
    if (msg.sender_id !== ctx.userId) throw new HttpError(403, 'Only for your own messages')
    if (msg.chats?.type === 'channel') throw new HttpError(403, 'Not available in channels')
    await requireParticipant(msg.chat_id, ctx.userId)
    const { data: rows, error } = await db().from('chat_participants')
      .select('last_read_at, users!inner(id, first_name, last_name, avatar_url)')
      .eq('chat_id', msg.chat_id).neq('user_id', ctx.userId)
      .gte('last_read_at', msg.created_at).order('last_read_at', { ascending: false }).limit(200)
    if (error) throw new Error(error.message)
    const readers = await Promise.all((rows ?? []).map(async (r: any) => ({
      id: r.users.id,
      first_name: await decryptUser(r.users.first_name),
      last_name: await decryptUser(r.users.last_name),
      avatar_url: r.users.avatar_url,
      read_at: r.last_read_at,
    })))
    return { readers }
  },

  async 'mark-read'(body, ctx) {
    requireUuid(body, 'chatId')
    await requireParticipant(body.chatId, ctx.userId)
    await db().from('chat_participants').update({ last_read_at: new Date().toISOString() })
      .eq('chat_id', body.chatId).eq('user_id', ctx.userId)
    // Секретний чат: прочитане починає «згорати»
    await db().rpc('start_expiry', { p_chat: body.chatId, p_reader: ctx.userId })
    const { error, count } = await db().from('messages')
      .update({ is_read: true }, { count: 'exact' })
      .eq('chat_id', body.chatId).neq('sender_id', ctx.userId).eq('is_read', false)
    if (error) throw new Error(error.message)
    // Прочитано тут — прибрати сповіщення цього чату на інших моїх пристроях (у фоні, відповідь не чекає)
    const key = Deno.env.get('SUPABASE_SERVICE_ROLE_KEY') ?? Deno.env.get('SERVICE_ROLE_KEY')
    const base = Deno.env.get('SUPABASE_URL')
    if (key && base && (count ?? 0) > 0) bg(fetch(`${base}/functions/v1/push`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', 'Authorization': `Bearer ${key}`, 'x-push-secret': key },
      body: JSON.stringify({ read: { user_id: ctx.userId, chat_id: body.chatId } }),
    }))
    if ((count ?? 0) > 0) bg(notifyChat(body.chatId, 'read')) // галочки «прочитано» у відправника
    return { updated: count ?? 0 }
  },

  async unread(_body, ctx) {
    const [messages, incomingCall] = await Promise.all([
      unreadFor(ctx.userId),
      incomingCallFor(ctx.userId).catch(() => null),
    ])
    return { messages, incomingCall }
  },

  // Легкий «пульс» (новий мобільний клієнт) замість sync + list + is-typing + heartbeat окремими запитами.
  //   pulse { chatId?, partnerId?, beat? } → { sig, presence, incomingCall, reminders, inbox, chat?: { stamp }, typing? }
  //   sig — той самий, що в sync; chat.stamp — «зліпок» відкритого чату (змінився → клієнт тягне list);
  //   typing — чи друкує partnerId мені; beat — «я тут» (замість presence/heartbeat);
  //   inbox — назва Realtime-скриньки, куди сервер шле підказки (chat / typing / call).
  async pulse(body, ctx) {
    if (Date.now() - houseAt > 5_000) {
      houseAt = Date.now()
      bg(Promise.all([flushScheduled(), purgeExpired(), announceCapsules()]))
    }
    const uuid = (v: unknown) => typeof v === 'string' && /^[0-9a-f-]{36}$/i.test(v) ? v : null
    const chatId = uuid(body.chatId), partnerId = uuid(body.partnerId)
    const beat = body.beat === true || body.beat === 'true'
    const [incomingCall, state, reminders, typing, inbox] = await Promise.all([
      incomingCallFor(ctx.userId).catch(() => null),
      db().rpc('sync_state', { p_user: ctx.userId }),
      takeDueReminders(ctx.userId).catch(() => []),
      partnerId ? typingTo(partnerId, ctx.emailHash).catch(() => false) : Promise.resolve(false),
      inboxTopic(ctx.userId),
      beat
        ? Promise.resolve(db().from('user_status').upsert({ email: ctx.emailHash, last_seen: new Date().toISOString() }, { onConflict: 'email' })).then(() => null)
        : Promise.resolve(null),
    ])
    if (state.error) throw new Error(state.error.message)
    const rows = ((state.data ?? []) as any[]).sort((a, b) => String(a.chat_id).localeCompare(String(b.chat_id)))
    const stampOf = (r: any) => [r.chat_id, r.last_message_id ?? '', r.last_edited ? 1 : 0, r.sig ?? ''].join('~')
    const digest = new Uint8Array(await crypto.subtle.digest('SHA-256', new TextEncoder().encode(rows.map(stampOf).join(';'))))
    const sig = Array.from(digest.slice(0, 12)).map((b) => b.toString(16).padStart(2, '0')).join('')
    const presence: Record<string, boolean> = {}
    for (const r of rows) {
      if (!r.partner_id) continue
      presence[r.partner_id] = r.partner_privacy !== 'nobody'
        && !!r.partner_seen && Date.now() - Date.parse(r.partner_seen) < ONLINE_WINDOW_MS
    }
    const out: Record<string, unknown> = { sig, presence, incomingCall, reminders, inbox }
    if (chatId) {
      const row = rows.find((r) => r.chat_id === chatId)
      out.chat = { stamp: row ? stampOf(row) : null }
    }
    if (partnerId) out.typing = typing
    return out
  },

  // Усе, що клієнту треба знати кожні кілька секунд, — одним запитом:
  // нові чужі повідомлення, вхідний дзвінок, «зліпок» списку чатів і хто з співрозмовників онлайн.
  async sync(_body, ctx) {
    // Спершу надсилаємо відкладені повідомлення, чий час настав, — щоб вони одразу потрапили в зліпок
    bg(Promise.all([flushScheduled(), purgeExpired(), announceCapsules()])) // у фоні: синхронізація кожні кілька секунд не чекає
    const [messages, incomingCall, state, reminders] = await Promise.all([
      unreadFor(ctx.userId),
      incomingCallFor(ctx.userId).catch(() => null),
      db().rpc('sync_state', { p_user: ctx.userId }),
      takeDueReminders(ctx.userId).catch(() => []),
    ])
    if (state.error) throw new Error(state.error.message)
    const rows = ((state.data ?? []) as any[]).sort((a, b) => String(a.chat_id).localeCompare(String(b.chat_id)))

    // Зліпок: змінюється, коли з'явився/зник чат, нове/відредаговане/видалене останнє повідомлення,
    // або змінились мої налаштування чату (закріп, тиша, прочитано на іншому пристрої, назва, аватар)
    const raw = rows.map((r) => [r.chat_id, r.last_message_id ?? '', r.last_edited ? 1 : 0, r.sig ?? ''].join('~')).join(';')
    const digest = new Uint8Array(await crypto.subtle.digest('SHA-256', new TextEncoder().encode(raw)))
    const sig = Array.from(digest.slice(0, 12)).map((b) => b.toString(16).padStart(2, '0')).join('')

    // Онлайн співрозмовників в особистих чатах (з урахуванням приватності «нікому»)
    const presence: Record<string, boolean> = {}
    for (const r of rows) {
      if (!r.partner_id) continue
      presence[r.partner_id] = r.partner_privacy !== 'nobody'
        && !!r.partner_seen && Date.now() - Date.parse(r.partner_seen) < ONLINE_WINDOW_MS
    }
    return { messages, incomingCall, sig, presence, reminders }
  },
})

// Боти: спільні перевірки для функцій bots (керування з застосунку) і bot-api (HTTP API для коду бота).

import { db, decryptMessage, decryptUser, encryptMessage, HttpError, sha256Hex } from './common.ts'
import { recordMentions } from './mentions.ts'

export const TAG_RE = /^[\p{L}\p{N}_.\-]{2,32}$/u
export const MAX_BOTS_PER_OWNER = 20
export const MAX_TEXT = 4096
export const COMMAND_RE = /^[a-z0-9_]{1,32}$/

export const BOT_COLUMNS =
  'id, owner_id, token_hash, token_hint, description, about, commands, rules, use_builder, privacy, enabled, ' +
  'webhook_url, webhook_secret, webhook_error, webhook_error_at, last_api_at, created_at, updated_at'

export type Command = { command: string; description: string }
export type Button = { text: string; data?: string; url?: string }
export type Keyboard = Button[][]
export type Rule = { reply: string; buttons?: string }
export type Rules = {
  start?: string
  start_buttons?: string
  fallback?: string
  fallback_buttons?: string
  commands?: { command: string; reply: string; buttons?: string }[]
  keywords?: { match: string; reply: string; mode?: 'contains' | 'exact' | 'starts'; buttons?: string }[]
}

// ─────────────────────────────────────────────────────────────
// Токени: "<botId>:<секрет>"; у базі лише sha256
// ─────────────────────────────────────────────────────────────
export function newToken(botId: string): string {
  const b = crypto.getRandomValues(new Uint8Array(30))
  const secret = btoa(String.fromCharCode(...b)).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '')
  return `${botId}:${secret}`
}

export function timingSafeEqual(a: string, b: string): boolean {
  if (a.length !== b.length) return false
  let r = 0
  for (let i = 0; i < a.length; i++) r |= a.charCodeAt(i) ^ b.charCodeAt(i)
  return r === 0
}

export const tokenHash = (token: string) => sha256Hex('linkup-bot:' + token)

// ─────────────────────────────────────────────────────────────
// Очищення даних від власника
// ─────────────────────────────────────────────────────────────
export function cleanText(raw: unknown, max: number): string | null {
  if (raw === undefined || raw === null) return null
  const s = String(raw).replace(/\r\n/g, '\n').replace(/[\u0000-\u0008\u000B\u000C\u000E-\u001F]/g, '').trim()
  if (s.length > max) throw new HttpError(400, `Text too long (max ${max})`)
  return s || null
}

export function cleanCommand(raw: unknown): string {
  const c = String(raw ?? '').trim().replace(/^\//, '').toLowerCase()
  if (!COMMAND_RE.test(c)) throw new HttpError(400, `Bad command "${c}": a-z, 0-9, _ (1–32)`)
  return c
}

export function sanitizeCommands(raw: unknown): Command[] {
  if (!Array.isArray(raw)) throw new HttpError(400, 'commands must be an array')
  if (raw.length > 100) throw new HttpError(400, 'Too many commands (max 100)')
  const seen = new Set<string>()
  const out: Command[] = []
  for (const c of raw) {
    const command = cleanCommand(c?.command)
    if (seen.has(command)) continue
    seen.add(command)
    out.push({ command, description: cleanText(c?.description, 256) ?? '' })
  }
  return out
}

/**
 * Кнопки в тексті (конструктор): рядок = ряд кнопок, кнопки в ряду через « | ».
 *   «🌤 Погода -> /weather | Допомога -> /help»     — натискання = команда/слово для конструктора
 *   «Сайт -> https://example.com»                    — посилання
 *   «Так»                                            — дані = текст кнопки
 */
export function parseButtons(raw: unknown): Keyboard {
  const src = String(raw ?? '').trim()
  if (!src) return []
  const rows: Keyboard = []
  for (const line of src.split(/\r?\n/)) {
    if (!line.trim()) continue
    const row: Button[] = []
    for (const part of line.split('|')) {
      const p = part.trim()
      if (!p) continue
      const m = p.match(/^(.+?)\s*(?:->|→)\s*(.+)$/)
      const text = (m ? m[1] : p).trim(), target = (m ? m[2] : p).trim()
      row.push(/^https?:\/\//i.test(target) ? { text, url: target } : { text, data: target })
    }
    if (row.length) rows.push(row)
  }
  return sanitizeKeyboard(rows)
}

/** Перевірка клавіатури від бота: до 8 рядів × 8 кнопок (усього ≤ 64), текст ≤ 64, дані ≤ 64 байти, посилання https. */
export function sanitizeKeyboard(raw: unknown): Keyboard {
  if (raw === null || raw === undefined) return []
  const rowsIn = Array.isArray(raw) ? raw : Array.isArray((raw as any)?.inline_keyboard) ? (raw as any).inline_keyboard : null
  if (!rowsIn) throw new HttpError(400, 'reply_markup must be { inline_keyboard: [[button, …], …] }')
  if (rowsIn.length > 8) throw new HttpError(400, 'Too many button rows (max 8)')
  const out: Keyboard = []
  let total = 0
  for (const r of rowsIn) {
    if (!Array.isArray(r)) throw new HttpError(400, 'Each keyboard row must be an array')
    if (r.length > 8) throw new HttpError(400, 'Too many buttons in a row (max 8)')
    const row: Button[] = []
    for (const b of r) {
      const text = String(b?.text ?? '').replace(/[\u0000-\u001F]/g, ' ').trim()
      if (!text || text.length > 64) throw new HttpError(400, 'Button text: 1–64 characters')
      const url = b?.url ? String(b.url).trim() : null
      const data = b?.callback_data ?? b?.data
      if (url) {
        if (!/^https:\/\//i.test(url) || url.length > 512) throw new HttpError(400, 'Button url must be https:// (≤512)')
        try { new URL(url) } catch { throw new HttpError(400, 'Bad button url') }
        row.push({ text, url })
      } else {
        const d = String(data ?? text)
        if (!d || new TextEncoder().encode(d).length > 64) throw new HttpError(400, 'callback_data: 1–64 bytes')
        row.push({ text, data: d })
      }
      total++
    }
    if (row.length) out.push(row)
  }
  if (total > 64) throw new HttpError(400, 'Too many buttons (max 64)')
  return out
}

function cleanButtons(raw: unknown): string | undefined {
  const s = cleanText(raw, 2000)
  if (!s) return undefined
  parseButtons(s) // перевірити формат одразу при збереженні
  return s
}

export function sanitizeRules(raw: unknown): Rules {
  if (!raw || typeof raw !== 'object') return {}
  const r = raw as Record<string, any>
  const out: Rules = {}
  const start = cleanText(r.start, MAX_TEXT), fallback = cleanText(r.fallback, MAX_TEXT)
  if (start) { out.start = start; out.start_buttons = cleanButtons(r.start_buttons) }
  if (fallback) { out.fallback = fallback; out.fallback_buttons = cleanButtons(r.fallback_buttons) }
  if (Array.isArray(r.commands)) {
    if (r.commands.length > 50) throw new HttpError(400, 'Too many command replies (max 50)')
    out.commands = []
    for (const c of r.commands) {
      const reply = cleanText(c?.reply, MAX_TEXT)
      if (reply) out.commands.push({ command: cleanCommand(c?.command), reply, buttons: cleanButtons(c?.buttons) })
    }
  }
  if (Array.isArray(r.keywords)) {
    if (r.keywords.length > 50) throw new HttpError(400, 'Too many keyword replies (max 50)')
    out.keywords = []
    for (const k of r.keywords) {
      const match = cleanText(k?.match, 100), reply = cleanText(k?.reply, MAX_TEXT)
      const mode = k?.mode === 'exact' || k?.mode === 'starts' ? k.mode : k?.exact ? 'exact' : 'contains'
      if (match && reply) out.keywords.push({ match: match.toLowerCase(), reply, mode, buttons: cleanButtons(k?.buttons) })
    }
  }
  return out
}

// ─────────────────────────────────────────────────────────────
// Webhook: лише https на публічну адресу (захист від SSRF)
// ─────────────────────────────────────────────────────────────
function privateV4(ip: string): boolean {
  const p = ip.split('.').map(Number)
  if (p.length !== 4 || p.some((n) => !Number.isInteger(n) || n < 0 || n > 255)) return true
  const [a, b] = p
  return a === 0 || a === 10 || a === 127 || (a === 100 && b >= 64 && b <= 127) || (a === 169 && b === 254) ||
    (a === 172 && b >= 16 && b <= 31) || (a === 192 && b === 168) || (a === 192 && b === 0) ||
    (a === 198 && (b === 18 || b === 19)) || a >= 224
}
function privateV6(ip: string): boolean {
  const s = ip.toLowerCase().replace(/^\[|\]$/g, '')
  if (s === '::' || s === '::1') return true
  if (s.startsWith('::ffff:')) return privateV4(s.slice(7))
  return /^(fc|fd|fe8|fe9|fea|feb|ff)/.test(s) || s.startsWith('64:ff9b') || s.startsWith('2001:db8')
}

export async function checkWebhookUrl(raw: unknown): Promise<string> {
  const s = String(raw ?? '').trim()
  if (s.length > 512) throw new HttpError(400, 'Webhook URL too long')
  let u: URL
  try { u = new URL(s) } catch { throw new HttpError(400, 'Bad webhook URL') }
  if (u.protocol !== 'https:') throw new HttpError(400, 'Webhook must use https')
  if (u.username || u.password) throw new HttpError(400, 'Webhook URL must not contain credentials')
  if (u.port && u.port !== '443' && u.port !== '8443') throw new HttpError(400, 'Webhook port must be 443 or 8443')
  const host = u.hostname.toLowerCase().replace(/\.$/, '')
  if (!host.includes('.') || host === 'localhost' || /\.(localhost|local|internal|lan|home|intranet|corp)$/.test(host)) {
    throw new HttpError(400, 'Webhook host must be public')
  }
  if (/^[\d.]+$/.test(host)) { if (privateV4(host)) throw new HttpError(400, 'Webhook host must be public') }
  else if (host.includes(':') || host.startsWith('[')) { if (privateV6(host)) throw new HttpError(400, 'Webhook host must be public') }
  else {
    // DNS: усі адреси мають бути публічними (якщо резолвер недоступний — покладаємось на перевірки вище)
    // deno-lint-ignore no-explicit-any
    const resolve = (Deno as any).resolveDns as ((h: string, t: string) => Promise<string[]>) | undefined
    if (resolve) {
      const look = (t: string) => resolve(host, t).then((r) => r, (e: Error) => (e?.name === 'NotFound' ? [] : null))
      const [a, aaaa] = await Promise.all([look('A'), look('AAAA')])
      if (a === null && aaaa === null) { /* резолвер недоступний у цьому середовищі */ }
      else {
        if (!(a ?? []).length && !(aaaa ?? []).length) throw new HttpError(400, 'Webhook host does not resolve')
        if ((a ?? []).some(privateV4) || (aaaa ?? []).some(privateV6)) throw new HttpError(400, 'Webhook host must be public')
      }
    }
  }
  return u.toString()
}

// ─────────────────────────────────────────────────────────────
// Бот як відправник
// ─────────────────────────────────────────────────────────────
export async function rateHit(botId: string, kind: string, limit: number): Promise<boolean> {
  const { data, error } = await db().rpc('bot_rate_hit', { p_bot: botId, p_kind: kind, p_limit: limit })
  if (error) { console.error('[bot_rate_hit]', error.message); return true }
  return data === true
}

/** Чат, куди бот може писати (учасник, не секретний). Один запит замість двох. */
export async function botChat(botId: string, chatId: string) {
  const { data: me } = await db().from('chat_participants').select('role, chats!inner(id, type, name, description)')
    .eq('chat_id', chatId).eq('user_id', botId).maybeSingle()
  if (!me) throw new HttpError(403, 'Bot is not a member of this chat')
  const chat = (me as any).chats
  if (chat.type === 'secret') throw new HttpError(403, 'Bots cannot use secret chats')
  return { chat, role: ((me as any).role ?? 'member') as string }
}

/** Записати/прибрати кнопки під повідомленням бота. */
export async function saveMarkup(botId: string, chatId: string, messageId: string, kb: Keyboard | null) {
  if (!kb || !kb.length) {
    await db().from('bot_markup').delete().eq('message_id', messageId)
    return
  }
  const { error } = await db().from('bot_markup').upsert({
    message_id: messageId, chat_id: chatId, bot_id: botId, markup: kb, updated_at: new Date().toISOString(),
  })
  if (error) throw new Error(error.message)
}

export async function sendAsBot(botId: string, chatId: string, text: string, replyTo?: string | null, kb?: Keyboard | null): Promise<string> {
  const content = String(text ?? '')
  if (!content.trim()) throw new HttpError(400, 'text required')
  if (content.length > MAX_TEXT) throw new HttpError(400, `text too long (max ${MAX_TEXT})`)

  // Незалежні перевірки — паралельно
  const [{ chat, role }, limited, reply] = await Promise.all([
    botChat(botId, chatId),
    db().rpc('bot_rate_hit2', { p_bot: botId, p_kind1: 'send', p_limit1: 60, p_kind2: 'send:' + chatId, p_limit2: 20 })
      .then(({ data, error }) => (error ? true : data === true)),
    replyTo
      ? db().from('messages').select('id').eq('id', replyTo).eq('chat_id', chatId).maybeSingle().then(({ data }) => data?.id ?? null)
      : Promise.resolve(null),
  ])
  if (chat.type === 'channel' && role !== 'owner' && role !== 'admin') throw new HttpError(403, 'Bot must be a channel admin to post')
  if (chat.type === 'private') {
    const { data: others } = await db().from('chat_participants').select('user_id').eq('chat_id', chatId).neq('user_id', botId)
    const ids = (others ?? []).map((o: any) => o.user_id)
    if (ids.length) {
      const { data: blocks } = await db().from('user_blocks').select('id').in('blocker_id', ids).eq('blocked_id', botId).limit(1)
      if (blocks?.length) throw new HttpError(403, 'Bot was blocked by the user')
    }
  }
  if (!limited) throw new HttpError(429, 'Too many messages, retry later')

  const { data, error } = await db().from('messages').insert({
    chat_id: chatId, sender_id: botId, content: await encryptMessage(content), reply_to_message_id: reply,
  }).select('id').single()
  if (error || !data) throw new Error(error?.message ?? 'insert failed')
  await Promise.all([
    kb && kb.length ? saveMarkup(botId, chatId, data.id, kb) : Promise.resolve(),
    recordMentions({ messageId: data.id, chatId, senderId: botId, text: content, replyToMessageId: reply }),
  ])
  return data.id
}

// ─────────────────────────────────────────────────────────────
// Події для бота (формат, схожий на Telegram Bot API; без пошти). Збираються пачкою — 4 запити на будь-яку кількість.
// ─────────────────────────────────────────────────────────────
export type BotRow = Record<string, any>
export type UpdateRow = { id: number; bot_id: string; chat_id: string; message_id: string; kind?: string; callback_id?: string | null }

const chatTypeOut = (t: string) => (t === 'private' ? 'private' : t === 'channel' ? 'channel' : 'group')

/** Події для одного бота; null — бот не має її бачити (приватність у групах, видалене повідомлення). */
export async function buildUpdates(bot: BotRow, botTag: string | null, rows: UpdateRow[]): Promise<Map<number, any | null>> {
  const out = new Map<number, any | null>()
  if (!rows.length) return out
  const msgIds = [...new Set(rows.map((r) => r.message_id))]
  const chatIds = [...new Set(rows.map((r) => r.chat_id))]
  const cbIds = rows.map((r) => r.callback_id).filter((x): x is string => !!x)

  const [msgsRes, chatsRes, cbsRes] = await Promise.all([
    db().from('messages').select('id, chat_id, sender_id, content, image_url, reply_to_message_id, created_at, is_deleted, unlock_at').in('id', msgIds),
    db().from('chats').select('id, type, name').in('id', chatIds),
    cbIds.length ? db().from('bot_callbacks').select('id, user_id, data').in('id', cbIds) : Promise.resolve({ data: [] as any[] }),
  ])
  const msgs = new Map((msgsRes.data ?? []).map((m: any) => [m.id, m]))
  const chats = new Map((chatsRes.data ?? []).map((c: any) => [c.id, c]))
  const cbs = new Map((cbsRes.data ?? []).map((c: any) => [c.id, c]))

  // На які повідомлення відповідали (щоб знати «відповідь боту») і хто автори — теж пачкою
  const replyIds = [...new Set([...msgs.values()].map((m: any) => m.reply_to_message_id).filter(Boolean))] as string[]
  const userIds = new Set<string>()
  for (const m of msgs.values()) if ((m as any).sender_id) userIds.add((m as any).sender_id)
  for (const c of cbs.values()) userIds.add((c as any).user_id)
  const [repliesRes, usersRes] = await Promise.all([
    replyIds.length ? db().from('messages').select('id, sender_id').in('id', replyIds) : Promise.resolve({ data: [] as any[] }),
    userIds.size ? db().from('users').select('id, first_name, last_name, link_tag, is_bot').in('id', [...userIds]) : Promise.resolve({ data: [] as any[] }),
  ])
  const replySender = new Map((repliesRes.data ?? []).map((r: any) => [r.id, r.sender_id]))
  const users = new Map<string, any>()
  await Promise.all((usersRes.data ?? []).map(async (u: any) => {
    users.set(u.id, {
      id: u.id, is_bot: !!u.is_bot,
      first_name: (await decryptUser(u.first_name)) ?? '',
      last_name: (await decryptUser(u.last_name)) || null,
      tag: u.link_tag ?? null,
    })
  }))

  const tagLow = botTag ? '~' + botTag.toLowerCase() : null
  for (const u of rows) {
    const m: any = msgs.get(u.message_id), chat: any = chats.get(u.chat_id)
    if (!m || !chat || chat.type === 'secret' || m.is_deleted) { out.set(u.id, null); continue }
    const chatOut = { id: chat.id, type: chatTypeOut(chat.type), title: chat.type === 'private' ? null : chat.name ?? null }

    if (u.kind === 'callback') {
      const cb: any = u.callback_id ? cbs.get(u.callback_id) : null
      if (!cb) { out.set(u.id, null); continue }
      out.set(u.id, {
        update_id: u.id,
        callback_query: { id: cb.id, from: users.get(cb.user_id) ?? null, data: cb.data, message: { message_id: m.id, chat: chatOut } },
      })
      continue
    }

    if (m.unlock_at && new Date(m.unlock_at).getTime() > Date.now()) { out.set(u.id, null); continue }
    const text = await decryptMessage(m.content)
    if (text.startsWith('E2E:')) { out.set(u.id, null); continue }
    const replyToBot = !!m.reply_to_message_id && replySender.get(m.reply_to_message_id) === bot.id
    if (chat.type !== 'private' && bot.privacy) {
      const isCommand = text.trimStart().startsWith('/')
      const mentionsBot = !!tagLow && text.toLowerCase().includes(tagLow)
      if (!isCommand && !mentionsBot && !replyToBot) { out.set(u.id, null); continue }
    }
    out.set(u.id, {
      update_id: u.id,
      message: {
        message_id: m.id,
        date: Math.floor(new Date(m.created_at).getTime() / 1000),
        chat: chatOut,
        from: users.get(m.sender_id) ?? null,
        text,
        photo_url: m.image_url ?? null,
        reply_to_message_id: m.reply_to_message_id ?? null,
        reply_to_bot: replyToBot,
      },
    })
  }
  return out
}

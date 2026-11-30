// bot-api — HTTP API для коду бота (схоже на Telegram Bot API).
//
// Адреса:  POST https://<project>.supabase.co/functions/v1/bot-api/<method>
//          (або метод у тілі: { "method": "sendMessage", ... }); GET з параметрами в query теж працює.
// Токен:   заголовок  Authorization: Bot <token>   (або X-Bot-Token: <token>, або поле token у тілі).
// Відповідь: { ok: true, result } або { ok: false, error_code, description }.
//
// Методи:
//   getMe
//   getUpdates             { offset?, limit? ≤100, timeout? ≤25 }   — довге опитування; offset підтверджує попередні
//   sendMessage            { chat_id, text ≤4096, reply_to_message_id?, reply_markup? }
//   editMessageText        { message_id, text, reply_markup? }        — лише свої повідомлення
//   editMessageReplyMarkup { message_id, reply_markup }               — змінити/прибрати кнопки
//   deleteMessage          { message_id }                             — лише свої повідомлення
//   answerCallbackQuery    { callback_query_id, text?, show_alert? }  — підказка після натискання кнопки
//   getChat                { chat_id }                                — лише чати, де бот учасник
//   setMyCommands          { commands:[{command,description}] } / getMyCommands
//   setWebhook             { url, secret_token? }  / deleteWebhook / getWebhookInfo
//
// reply_markup = { inline_keyboard: [[ { text, callback_data } | { text, url } , …], …] }
// Події: { update_id, message } або { update_id, callback_query: { id, from, data, message: { message_id, chat } } }
//
// Конструктор відповідає лише тоді, коли код бота не на зв'язку (немає webhook і getUpdates не викликали 90 с).
// Службовий метод internal.process (його «штовхає» тригер у базі): виконує правила конструктора і
// доставляє події на webhook. Він нічого не повертає назовні і лише обробляє чергу — безпечний для повторів.
//
// Деплой з --no-verify-jwt: бот звертається без JWT Supabase, автентифікація — токен бота.

import { corsHeaders, db, decryptUser, encryptMessage, HttpError } from '../_shared/common.ts'
import {
  BOT_COLUMNS, botChat, buildUpdates, checkWebhookUrl, type Keyboard, MAX_TEXT, parseButtons, rateHit,
  sanitizeCommands, sanitizeKeyboard, saveMarkup, sendAsBot, timingSafeEqual, tokenHash, type BotRow, type UpdateRow,
} from '../_shared/bots.ts'

const ok = (result: unknown) => respond({ ok: true, result })
function respond(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), { status, headers: { ...corsHeaders, 'Content-Type': 'application/json' } })
}
const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i
function uuidParam(p: Record<string, any>, key: string): string {
  const v = String(p[key] ?? '')
  if (!UUID.test(v)) throw new HttpError(400, `${key} required (uuid)`)
  return v
}
const sleep = (ms: number) => new Promise((r) => setTimeout(r, ms))
const UPDATE_COLS = 'id, bot_id, chat_id, message_id, kind, callback_id'

// ─────────────────────────────────────────────────────────────
// Автентифікація бота (з коротким кешем у пам'яті «теплого» інстансу функції)
// ─────────────────────────────────────────────────────────────
const authCache = new Map<string, { bot: BotRow; hash: string; until: number }>()
const AUTH_TTL_MS = 5_000

async function authBot(req: Request, params: Record<string, any>): Promise<BotRow> {
  const auth = req.headers.get('authorization') ?? ''
  const token = (auth.match(/^Bot\s+(.+)$/i)?.[1] ?? req.headers.get('x-bot-token') ?? params.token ?? '').trim()
  const id = token.split(':')[0]
  if (!UUID.test(id) || token.length < 60) throw new HttpError(401, 'Unauthorized')
  const hash = await tokenHash(token)

  let bot: BotRow | null = null
  const hit = authCache.get(id)
  if (hit && hit.until > Date.now() && timingSafeEqual(hit.hash, hash)) bot = hit.bot
  else {
    const { data } = await db().from('bots').select(BOT_COLUMNS).eq('id', id).maybeSingle()
    if (!data || !timingSafeEqual((data as any).token_hash, hash)) {
      authCache.delete(id)
      throw new HttpError(401, 'Unauthorized')
    }
    bot = data as BotRow
    authCache.set(id, { bot, hash, until: Date.now() + AUTH_TTL_MS })
  }
  if (!bot.enabled) throw new HttpError(403, 'Bot is disabled by its owner')
  if (!(await rateHit(id, 'api', 600))) throw new HttpError(429, 'Too many requests, retry later')
  // «Код на зв'язку» — оновлюємо не частіше ніж раз на 20 с (менше записів у базу)
  if (!bot.last_api_at || Date.now() - new Date(bot.last_api_at).getTime() > 20_000) {
    bot.last_api_at = new Date().toISOString()
    db().from('bots').update({ last_api_at: bot.last_api_at }).eq('id', id).then(() => {}, () => {})
  }
  return bot
}

async function botTag(botId: string): Promise<string | null> {
  const { data } = await db().from('users').select('link_tag').eq('id', botId).maybeSingle()
  return data?.link_tag ?? null
}

async function claim(ids: number[], seconds: number): Promise<number[]> {
  if (!ids.length) return []
  const now = new Date().toISOString()
  const { data } = await db().from('bot_updates')
    .update({ lock_until: new Date(Date.now() + seconds * 1000).toISOString() })
    .in('id', ids).or(`lock_until.is.null,lock_until.lt.${now}`).select('id')
  return (data ?? []).map((r: any) => r.id)
}

/** reply_markup: undefined — не змінювати, null/порожньо — прибрати кнопки. */
function markupParam(p: Record<string, any>): Keyboard | null | undefined {
  if (!('reply_markup' in p)) return undefined
  let raw = p.reply_markup
  if (typeof raw === 'string') { try { raw = JSON.parse(raw) } catch { throw new HttpError(400, 'reply_markup: bad JSON') } }
  if (raw === null || raw === '' || (typeof raw === 'object' && !Object.keys(raw).length)) return null
  return sanitizeKeyboard(raw)
}

async function ownMessage(botId: string, messageId: string) {
  const { data } = await db().from('messages').select('id, chat_id').eq('id', messageId).eq('sender_id', botId).maybeSingle()
  if (!data) throw new HttpError(403, 'Not your message')
  return data as { id: string; chat_id: string }
}

// ─────────────────────────────────────────────────────────────
// Методи API
// ─────────────────────────────────────────────────────────────
type Method = (bot: BotRow, p: Record<string, any>) => Promise<unknown>

const methods: Record<string, Method> = {
  async getMe(bot) {
    const { data: u } = await db().from('users').select('first_name, link_tag, avatar_url').eq('id', bot.id).maybeSingle()
    return {
      id: bot.id, is_bot: true, first_name: (await decryptUser(u?.first_name)) ?? '', tag: u?.link_tag ?? null,
      avatar_url: u?.avatar_url ?? null, privacy: !!bot.privacy, use_builder: !!bot.use_builder,
    }
  },

  async getUpdates(bot, p) {
    if (bot.webhook_url) throw new HttpError(409, 'Conflict: webhook is active, use deleteWebhook first')
    const limit = Math.min(Math.max(Number(p.limit) || 100, 1), 100)
    const timeout = Math.min(Math.max(Number(p.timeout) || 0, 0), 25)
    const offset = Number(p.offset) || 0
    if (offset > 0) {
      await db().from('bot_updates').update({ delivered: true }).eq('bot_id', bot.id).lt('id', offset).eq('delivered', false)
    }
    const tagP = botTag(bot.id)
    const deadline = Date.now() + timeout * 1000
    let wait = 250
    while (true) {
      let q = db().from('bot_updates').select(UPDATE_COLS).eq('bot_id', bot.id).eq('delivered', false).order('id').limit(limit)
      if (offset > 0) q = q.gte('id', offset)
      const { data } = await q
      const rows = (data ?? []) as UpdateRow[]
      if (rows.length) {
        const built = await buildUpdates(bot, await tagP, rows)
        const out: unknown[] = [], hidden: number[] = []
        for (const r of rows) {
          const u = built.get(r.id)
          if (u) out.push(u)
          else hidden.push(r.id)
        }
        if (hidden.length) await db().from('bot_updates').update({ delivered: true }).in('id', hidden) // боту не належить бачити
        if (out.length) return out
      }
      if (Date.now() >= deadline) return []
      // Спершу часто (нова подія з'являється за ~0.3 с), далі рідше — менше навантаження на базу
      await sleep(wait)
      wait = Math.min(wait + 150, 1000)
    }
  },

  async sendMessage(bot, p) {
    const chatId = uuidParam(p, 'chat_id')
    const replyTo = p.reply_to_message_id && UUID.test(String(p.reply_to_message_id)) ? String(p.reply_to_message_id) : null
    const kb = markupParam(p)
    const id = await sendAsBot(bot.id, chatId, String(p.text ?? ''), replyTo, kb ?? null)
    return { message_id: id, chat_id: chatId }
  },

  async editMessageText(bot, p) {
    const messageId = uuidParam(p, 'message_id')
    const text = String(p.text ?? '')
    if (!text.trim()) throw new HttpError(400, 'text required')
    if (text.length > MAX_TEXT) throw new HttpError(400, `text too long (max ${MAX_TEXT})`)
    const kb = markupParam(p)
    if (!(await rateHit(bot.id, 'send', 60))) throw new HttpError(429, 'Too many requests, retry later')
    const { data, error } = await db().from('messages')
      .update({ content: await encryptMessage(text), is_edited: true })
      .eq('id', messageId).eq('sender_id', bot.id).select('id, chat_id')
    if (error) throw new Error(error.message)
    if (!data?.length) throw new HttpError(403, 'Not your message')
    if (kb !== undefined) await saveMarkup(bot.id, data[0].chat_id, messageId, kb)
    return true
  },

  async editMessageReplyMarkup(bot, p) {
    const m = await ownMessage(bot.id, uuidParam(p, 'message_id'))
    const kb = markupParam(p)
    if (!(await rateHit(bot.id, 'send', 60))) throw new HttpError(429, 'Too many requests, retry later')
    await saveMarkup(bot.id, m.chat_id, m.id, kb ?? null)
    return true
  },

  async deleteMessage(bot, p) {
    const messageId = uuidParam(p, 'message_id')
    const { data, error } = await db().from('messages').delete().eq('id', messageId).eq('sender_id', bot.id).select('id')
    if (error) throw new Error(error.message)
    if (!data?.length) throw new HttpError(403, 'Not your message')
    return true
  },

  async answerCallbackQuery(bot, p) {
    const id = uuidParam(p, 'callback_query_id')
    const text = p.text ? String(p.text).slice(0, 200) : ''
    const { data } = await db().from('bot_callbacks')
      .update({ answer: text, show_alert: !!p.show_alert, answered_at: new Date().toISOString() })
      .eq('id', id).eq('bot_id', bot.id).is('answered_at', null).select('id')
    if (!data?.length) throw new HttpError(400, 'Callback query is too old or already answered')
    return true
  },

  async getChat(bot, p) {
    const { chat } = await botChat(bot.id, uuidParam(p, 'chat_id'))
    const { count } = await db().from('chat_participants').select('id', { count: 'exact', head: true }).eq('chat_id', chat.id)
    return {
      id: chat.id, type: chat.type === 'private' ? 'private' : chat.type === 'channel' ? 'channel' : 'group',
      title: chat.type === 'private' ? null : chat.name ?? null,
      description: chat.type === 'private' ? null : chat.description ?? null,
      members_count: count ?? 0,
    }
  },

  async setMyCommands(bot, p) {
    const commands = sanitizeCommands(p.commands)
    await db().from('bots').update({ commands, updated_at: new Date().toISOString() }).eq('id', bot.id)
    authCache.delete(bot.id)
    return true
  },

  async getMyCommands(bot) {
    return bot.commands ?? []
  },

  async setWebhook(bot, p) {
    const url = p.url ? await checkWebhookUrl(p.url) : null
    const secret = p.secret_token ? String(p.secret_token) : null
    if (secret && !/^[A-Za-z0-9_\-]{8,128}$/.test(secret)) throw new HttpError(400, 'secret_token: 8–128 chars A-Z a-z 0-9 _ -')
    await db().from('bots').update({
      webhook_url: url, webhook_secret: secret, webhook_error: null, webhook_error_at: null, updated_at: new Date().toISOString(),
    }).eq('id', bot.id)
    authCache.delete(bot.id)
    return true
  },

  async deleteWebhook(bot, p) {
    await db().from('bots').update({ webhook_url: null, webhook_error: null, webhook_error_at: null }).eq('id', bot.id)
    if (p.drop_pending_updates) await db().from('bot_updates').update({ delivered: true }).eq('bot_id', bot.id)
    authCache.delete(bot.id)
    return true
  },

  async getWebhookInfo(bot) {
    const { count } = await db().from('bot_updates').select('id', { count: 'exact', head: true })
      .eq('bot_id', bot.id).eq('delivered', false)
    return {
      url: bot.webhook_url ?? '', has_secret: !!bot.webhook_secret, pending_update_count: count ?? 0,
      last_error_message: bot.webhook_error ?? null,
      last_error_date: bot.webhook_error_at ? Math.floor(new Date(bot.webhook_error_at).getTime() / 1000) : null,
    }
  },
}

// ─────────────────────────────────────────────────────────────
// Конструктор
// ─────────────────────────────────────────────────────────────

/** Кілька варіантів відповіді, розділених рядком «---», — бот вибирає випадковий. */
function pickVariant(reply: string): string {
  const parts = reply.split(/\r?\n\s*---\s*\r?\n/).map((s) => s.trim()).filter(Boolean)
  return parts.length ? parts[Math.floor(Math.random() * parts.length)] : reply
}

function fill(template: string, ctx: { from: any; botName: string; args: string; text: string }): string {
  const now = new Date()
  const date = now.toLocaleDateString('uk-UA', { timeZone: 'Europe/Kyiv' })
  const time = now.toLocaleTimeString('uk-UA', { timeZone: 'Europe/Kyiv', hour: '2-digit', minute: '2-digit' })
  return pickVariant(template)
    .replaceAll('{name}', ctx.from?.first_name || 'друже')
    .replaceAll('{tag}', ctx.from?.tag ? '~' + ctx.from.tag : '')
    .replaceAll('{bot}', ctx.botName)
    .replaceAll('{args}', ctx.args)
    .replaceAll('{text}', ctx.text)
    .replaceAll('{date}', date)
    .replaceAll('{time}', time)
    .slice(0, MAX_TEXT)
}

type BuilderHit = { reply: string; buttons?: string; args: string }

/** Правило для тексту (повідомлення або дані кнопки). */
function builderMatch(bot: BotRow, tag: string | null, text: string, isPrivate: boolean, fromButton: boolean): BuilderHit | null {
  const rules = bot.rules ?? {}
  const t = text.trim()
  if (t.startsWith('/')) {
    // "/cmd", "/cmd~mybot аргументи" або "/cmd@mybot"
    const m = t.match(/^\/([A-Za-z0-9_]{1,32})(?:[~@]([\p{L}\p{N}_.\-]+))?\s*([\s\S]*)$/u)
    if (!m) return null
    if (m[2] && tag && m[2].toLowerCase() !== tag.toLowerCase()) return null // команда іншому боту
    const cmd = m[1].toLowerCase(), args = (m[3] ?? '').trim()
    if (cmd === 'start' && rules.start) return { reply: rules.start, buttons: rules.start_buttons, args }
    const c = (rules.commands ?? []).find((x: any) => x.command === cmd)
    if (c) return { reply: c.reply, buttons: c.buttons, args }
  } else {
    const low = t.toLowerCase()
    for (const k of rules.keywords ?? []) {
      const mode = k.mode ?? (k.exact ? 'exact' : 'contains')
      const hit = mode === 'exact' ? low === k.match : mode === 'starts' ? low.startsWith(k.match) : low.includes(k.match)
      if (hit) return { reply: k.reply, buttons: k.buttons, args: t.slice(k.match.length).trim() }
    }
  }
  // «Не зрозумів» — лише в особистому чаті і не на кнопки, щоб бот не засмічував групи
  return isPrivate && !fromButton && rules.fallback ? { reply: rules.fallback, buttons: rules.fallback_buttons, args: '' } : null
}

async function runBuilder(bot: BotRow, tag: string | null, botName: string, upd: any, chatId: string) {
  if (upd.callback_query) {
    const cq = upd.callback_query
    // Одразу «відповісти» на натискання, щоб у застосунку не крутилось очікування
    await db().from('bot_callbacks').update({ answer: '', answered_at: new Date().toISOString() })
      .eq('id', cq.id).is('answered_at', null)
    const hit = builderMatch(bot, tag, String(cq.data ?? ''), cq.message.chat.type === 'private', true)
    if (!hit) return
    await sendAsBot(bot.id, chatId, fill(hit.reply, { from: cq.from, botName, args: hit.args, text: cq.data }), null,
      parseButtons(hit.buttons))
    return
  }
  const msg = upd.message
  const hit = builderMatch(bot, tag, msg.text ?? '', msg.chat.type === 'private', false)
  if (!hit) return
  await sendAsBot(bot.id, chatId, fill(hit.reply, { from: msg.from, botName, args: hit.args, text: msg.text ?? '' }),
    msg.message_id, parseButtons(hit.buttons))
}

/** Код бота зараз на зв'язку: є webhook або було звернення до API за останні 90 с (getUpdates опитує кожні ≤25 с). */
function codeOnline(bot: BotRow): boolean {
  if (bot.webhook_url) return true
  return !!bot.last_api_at && Date.now() - new Date(bot.last_api_at).getTime() < 90_000
}

async function deliverWebhook(bot: BotRow, upd: unknown): Promise<string | null> {
  try {
    await checkWebhookUrl(bot.webhook_url) // DNS міг змінитися після setWebhook
    const headers: Record<string, string> = { 'Content-Type': 'application/json', 'User-Agent': 'LinkUp-Bot-API/1' }
    if (bot.webhook_secret) headers['X-LinkUp-Bot-Secret'] = bot.webhook_secret
    const r = await fetch(bot.webhook_url, {
      method: 'POST', headers, body: JSON.stringify(upd), redirect: 'manual', signal: AbortSignal.timeout(5000),
    })
    await r.body?.cancel()
    return r.status >= 200 && r.status < 300 ? null : `HTTP ${r.status}`
  } catch (e) {
    return (e as Error).message.slice(0, 200)
  }
}

// ─────────────────────────────────────────────────────────────
// Обробка черги: конструктор + webhook. Боти обробляються паралельно, події одного бота — по черзі.
// ─────────────────────────────────────────────────────────────
async function processBot(bot: BotRow | undefined, rows: any[]): Promise<number> {
  const done = (ids: number[], extra: Record<string, unknown> = {}) =>
    ids.length ? db().from('bot_updates').update({ builder_done: true, lock_until: null, ...extra }).in('id', ids) : null
  if (!bot || !bot.enabled) { await done(rows.map((r) => r.id), { delivered: true }); return 0 }

  const { data: u } = await db().from('users').select('first_name, link_tag').eq('id', bot.id).maybeSingle()
  const tag = u?.link_tag ?? null, name = (await decryptUser(u?.first_name)) ?? ''
  const built = await buildUpdates(bot, tag, rows)
  const builderOn = bot.use_builder && !codeOnline(bot)
  let handled = 0

  for (const r of rows) {
    const upd = built.get(r.id)
    if (!upd) { await done([r.id], { delivered: true }); continue }
    const patch: Record<string, unknown> = { builder_done: true, lock_until: null }

    if (!r.builder_done && builderOn) {
      try { await runBuilder(bot, tag, name, upd, r.chat_id) } catch (e) { console.error('[bot-builder]', bot.id, (e as Error).message) }
    }
    if (!r.delivered && bot.webhook_url) {
      const err = await deliverWebhook(bot, upd)
      if (!err) patch.delivered = true
      else {
        patch.attempts = r.attempts + 1
        if (r.attempts + 1 >= 10) patch.delivered = true // здаємося після 10 спроб
        await db().from('bots').update({ webhook_error: err, webhook_error_at: new Date().toISOString() }).eq('id', bot.id)
      }
    } else if (!r.delivered && !bot.webhook_url) {
      if (!bot.last_api_at) patch.delivered = true // у бота немає коду (лише конструктор) — не тримаємо подію
      else patch.attempts = 10                     // чекає на getUpdates; обробнику черги більше не цікава
    }
    await db().from('bot_updates').update(patch).eq('id', r.id)
    handled++
  }
  return handled
}

async function processQueue(): Promise<number> {
  const started = Date.now()
  let handled = 0
  while (Date.now() - started < 20_000) {
    const { data } = await db().from('bot_updates').select(UPDATE_COLS + ', builder_done, delivered, attempts')
      .or('builder_done.eq.false,and(delivered.eq.false,attempts.lt.10)')
      .order('id').limit(100)
    const rows = (data ?? []) as any[]
    if (!rows.length) break
    const mine = new Set(await claim(rows.map((r) => r.id), 30))
    if (!mine.size) break

    const byBot = new Map<string, any[]>()
    for (const r of rows) if (mine.has(r.id)) byBot.set(r.bot_id, [...(byBot.get(r.bot_id) ?? []), r])
    const { data: bots } = await db().from('bots').select(BOT_COLUMNS).in('id', [...byBot.keys()])
    const botById = new Map((bots ?? []).map((b: any) => [b.id, b as BotRow]))
    const counts = await Promise.all([...byBot].map(([id, list]) => processBot(botById.get(id), list)))
    handled += counts.reduce((a, b) => a + b, 0)
  }
  return handled
}

// ─────────────────────────────────────────────────────────────
Deno.serve(async (req) => {
  if (req.method === 'OPTIONS') return new Response('ok', { headers: corsHeaders })
  try {
    const url = new URL(req.url)
    const params: Record<string, any> = Object.fromEntries(url.searchParams)
    if (req.method === 'POST') Object.assign(params, await req.json().catch(() => ({})))
    const fromPath = url.pathname.split('/').filter(Boolean).pop()
    const method = String(fromPath && fromPath !== 'bot-api' ? fromPath : params.method ?? '')

    if (method === 'internal.process') {
      const handled = await processQueue()
      return respond({ ok: true, handled })
    }
    const fn = methods[method]
    if (!fn) return respond({ ok: false, error_code: 404, description: `Unknown method: ${method}` }, 404)
    const bot = await authBot(req, params)
    return ok(await fn(bot, params))
  } catch (e) {
    if (e instanceof HttpError) return respond({ ok: false, error_code: e.status, description: e.message }, e.status)
    console.error('[bot-api]', (e as Error).message)
    return respond({ ok: false, error_code: 500, description: 'Internal server error' }, 500)
  }
})

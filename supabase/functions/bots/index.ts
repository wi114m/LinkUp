// bots — керування ботами з застосунку (сесія x-session-token).
//
//   list                                   → { bots: [...] } мої боти
//   get      { botId }                     → { bot } повна інформація (без токена)
//   create   { name, tag, about? }         → { bot, token } — токен показується ЛИШЕ ТУТ
//   update   { botId, name?, about?, description?, commands?, rules?, useBuilder?, privacy?, enabled?,
//              avatarUrl?, webhookUrl?, webhookSecret? }     → { bot }
//   token    { botId }                     → { token } новий токен; старий одразу перестає працювати
//   delete   { botId }                     → бот зникає з усіх чатів, тег звільняється
//   info     { ids }                       → { bots: [{ id, about, description, commands, mine }] } — для будь-кого:
//                                            клієнт дізнається, хто з співрозмовників бот
//   start    { botId }                     → { chatId } особистий чат із ботом (створює, якщо нема)
//   markup   { chatId, ids? | since? }     → { markups: { messageId: [[button]] }, removed: [ids], now } — кнопки під повідомленнями
//   press    { messageId, data }           → { answered, text, alert } — натискання кнопки (чекає відповідь бота до 8 с)
//
// Безпека: керувати ботом може лише власник; токен у базі — лише хеш; бот не може увійти в застосунок.

import {
  db, decryptUser, encryptUser, HttpError, required, requireParticipant, requireUuid, serveActions, type Ctx,
} from '../_shared/common.ts'
import {
  BOT_COLUMNS, checkWebhookUrl, cleanText, MAX_BOTS_PER_OWNER, newToken, rateHit, sanitizeCommands, sanitizeRules, TAG_RE,
  tokenHash,
} from '../_shared/bots.ts'

const sleep = (ms: number) => new Promise((r) => setTimeout(r, ms))

/** Розбудити обробник черги ботів (не чекаючи його завершення). */
function kickBotQueue() {
  const p = fetch(`${Deno.env.get('SUPABASE_URL')}/functions/v1/bot-api`, {
    method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ method: 'internal.process' }),
    signal: AbortSignal.timeout(25_000),
  }).then((r) => r.body?.cancel(), () => {})
  // deno-lint-ignore no-explicit-any
  const rt = (globalThis as any).EdgeRuntime
  if (rt?.waitUntil) rt.waitUntil(p)
}

async function ownBot(botId: string, ctx: Ctx) {
  const { data } = await db().from('bots').select(BOT_COLUMNS).eq('id', botId).maybeSingle()
  if (!data || (data as any).owner_id !== ctx.userId) throw new HttpError(404, 'Bot not found')
  return data as Record<string, any>
}

async function toClient(b: Record<string, any>) {
  const { data: u } = await db().from('users').select('first_name, avatar_url, link_tag').eq('id', b.id).maybeSingle()
  const { count } = await db().from('bot_updates').select('id', { count: 'exact', head: true })
    .eq('bot_id', b.id).eq('delivered', false)
  return {
    id: b.id,
    name: (await decryptUser(u?.first_name)) ?? '',
    tag: u?.link_tag ?? null,
    avatarUrl: u?.avatar_url ?? null,
    about: b.about ?? null,
    description: b.description ?? null,
    commands: b.commands ?? [],
    rules: b.rules ?? {},
    useBuilder: !!b.use_builder,
    privacy: !!b.privacy,
    enabled: !!b.enabled,
    tokenHint: b.token_hint,
    webhookUrl: b.webhook_url ?? null,
    webhookSecretSet: !!b.webhook_secret,
    webhookError: b.webhook_error ?? null,
    webhookErrorAt: b.webhook_error_at ?? null,
    lastApiAt: b.last_api_at ?? null,
    pendingUpdates: count ?? 0,
    createdAt: b.created_at,
  }
}

function cleanName(raw: unknown): string {
  const s = String(raw ?? '').trim().replace(/\s+/g, ' ')
  if (s.length < 1 || s.length > 64) throw new HttpError(400, 'Name must be 1–64 characters')
  return s
}

async function cleanTag(raw: unknown): Promise<string> {
  const tag = String(raw ?? '').trim().replace(/^~/, '')
  if (!TAG_RE.test(tag)) throw new HttpError(400, 'BAD_TAG')
  if (!tag.toLowerCase().endsWith('bot')) throw new HttpError(400, 'TAG_MUST_END_WITH_BOT')
  const { data } = await db().from('users').select('id').ilike('link_tag', tag.replace(/[%_\\]/g, '\\$&')).limit(1)
  if (data?.length) throw new HttpError(409, 'TAG_TAKEN')
  return tag
}

serveActions('bots', {
  async list(_body, ctx) {
    const { data } = await db().from('bots').select(BOT_COLUMNS).eq('owner_id', ctx.userId).order('created_at')
    return { bots: await Promise.all((data ?? []).map(toClient)) }
  },

  async get(body, ctx) {
    requireUuid(body, 'botId')
    return { bot: await toClient(await ownBot(body.botId, ctx)) }
  },

  async create(body, ctx) {
    required(body, 'name', 'tag')
    const { data: me } = await db().from('users').select('is_bot').eq('id', ctx.userId).maybeSingle()
    if (me?.is_bot) throw new HttpError(403, 'Forbidden')
    const { count } = await db().from('bots').select('id', { count: 'exact', head: true }).eq('owner_id', ctx.userId)
    if ((count ?? 0) >= MAX_BOTS_PER_OWNER) throw new HttpError(400, 'TOO_MANY_BOTS')

    const name = cleanName(body.name)
    const tag = await cleanTag(body.tag)
    const about = cleanText(body.about, 300)
    const id = crypto.randomUUID()
    const token = newToken(id)

    const { error } = await db().from('users').insert({
      id,
      email: await encryptUser(`bot-${id}@bots.linkup`),
      email_hash: `bot:${id}`,                         // справжній хеш пошти ніколи не збігається → вхід неможливий
      password: `!bot-no-login:${crypto.randomUUID()}`,
      first_name: await encryptUser(name),
      last_name: await encryptUser(''),
      about_me: about ? await encryptUser(about) : null,
      link_tag: tag,
      is_bot: true,
      last_seen_privacy: 'nobody',
    })
    if (error) {
      if (/link_tag/.test(error.message)) throw new HttpError(409, 'TAG_TAKEN')
      throw new Error(error.message)
    }
    const { error: bErr } = await db().from('bots').insert({
      id, owner_id: ctx.userId, token_hash: await tokenHash(token), token_hint: token.slice(-4), about,
      commands: [{ command: 'start', description: 'Почати' }],
      rules: { start: `Привіт, {name}! Я ${name}.` },
    })
    if (bErr) {
      await db().from('users').delete().eq('id', id)
      throw new Error(bErr.message)
    }
    return { bot: await toClient(await ownBot(id, ctx)), token }
  },

  async update(body, ctx) {
    requireUuid(body, 'botId')
    const bot = await ownBot(body.botId, ctx)
    const patch: Record<string, unknown> = {}
    const userPatch: Record<string, unknown> = {}

    if (body.name !== undefined) userPatch.first_name = await encryptUser(cleanName(body.name))
    if (body.about !== undefined) {
      const about = cleanText(body.about, 300)
      patch.about = about
      userPatch.about_me = about ? await encryptUser(about) : null
    }
    if (body.avatarUrl !== undefined) {
      const url = body.avatarUrl ? String(body.avatarUrl) : null
      if (url && (!/^https:\/\//.test(url) || url.length > 1024)) throw new HttpError(400, 'Bad avatar URL')
      userPatch.avatar_url = url
    }
    if (body.description !== undefined) patch.description = cleanText(body.description, 512)
    if (body.commands !== undefined) patch.commands = sanitizeCommands(body.commands)
    if (body.rules !== undefined) patch.rules = sanitizeRules(body.rules)
    if (body.useBuilder !== undefined) patch.use_builder = !!body.useBuilder
    if (body.privacy !== undefined) patch.privacy = !!body.privacy
    if (body.enabled !== undefined) patch.enabled = !!body.enabled
    if (body.webhookUrl !== undefined) {
      patch.webhook_url = body.webhookUrl ? await checkWebhookUrl(body.webhookUrl) : null
      patch.webhook_error = null
      patch.webhook_error_at = null
    }
    if (body.webhookSecret !== undefined) {
      const s = body.webhookSecret ? String(body.webhookSecret) : null
      if (s && !/^[A-Za-z0-9_\-]{8,128}$/.test(s)) throw new HttpError(400, 'Webhook secret: 8–128 chars A-Z a-z 0-9 _ -')
      patch.webhook_secret = s
    }

    if (Object.keys(userPatch).length) {
      const { error } = await db().from('users').update(userPatch).eq('id', bot.id)
      if (error) throw new Error(error.message)
    }
    if (Object.keys(patch).length) {
      patch.updated_at = new Date().toISOString()
      const { error } = await db().from('bots').update(patch).eq('id', bot.id)
      if (error) throw new Error(error.message)
    }
    return { bot: await toClient(await ownBot(bot.id, ctx)) }
  },

  async token(body, ctx) {
    requireUuid(body, 'botId')
    const bot = await ownBot(body.botId, ctx)
    const token = newToken(bot.id)
    const { error } = await db().from('bots')
      .update({ token_hash: await tokenHash(token), token_hint: token.slice(-4), updated_at: new Date().toISOString() })
      .eq('id', bot.id)
    if (error) throw new Error(error.message)
    return { token }
  },

  async delete(body, ctx) {
    requireUuid(body, 'botId')
    const bot = await ownBot(body.botId, ctx)
    // Повідомлення бота лишаються в історії; сам бот — «видалений акаунт» без тегу й без доступу
    await db().from('bots').delete().eq('id', bot.id)
    await db().from('chat_participants').delete().eq('user_id', bot.id)
    await db().from('users').update({
      link_tag: null, avatar_url: null, banner_url: null, about_me: null,
      first_name: await encryptUser('Видалений бот'),
    }).eq('id', bot.id)
    return { success: true }
  },

  async info(body, ctx) {
    const ids = (Array.isArray(body.ids) ? body.ids : []).map(String)
      .filter((s: string) => /^[0-9a-f-]{36}$/i.test(s)).slice(0, 200)
    if (!ids.length) return { bots: [] }
    const { data } = await db().from('bots').select('id, owner_id, about, description, commands, enabled').in('id', ids)
    return {
      bots: (data ?? []).map((b: any) => ({
        id: b.id, about: b.about ?? null, description: b.description ?? null,
        commands: b.commands ?? [], enabled: !!b.enabled, mine: b.owner_id === ctx.userId,
      })),
      // Видалені боти (рядка в bots уже нема) — теж боти
      deleted: await (async () => {
        const known = new Set((data ?? []).map((b: any) => b.id))
        const rest = ids.filter((id: string) => !known.has(id))
        if (!rest.length) return []
        const { data: u } = await db().from('users').select('id').in('id', rest).eq('is_bot', true)
        return (u ?? []).map((r: any) => r.id)
      })(),
    }
  },

  async markup(body, ctx) {
    requireUuid(body, 'chatId')
    await requireParticipant(body.chatId, ctx.userId)
    const now = new Date().toISOString()
    let q = db().from('bot_markup').select('message_id, markup, updated_at').eq('chat_id', body.chatId)
    const ids = (Array.isArray(body.ids) ? body.ids : []).map(String).filter((s: string) => /^[0-9a-f-]{36}$/i.test(s)).slice(0, 200)
    if (ids.length) q = q.in('message_id', ids)
    else if (body.since) q = q.gt('updated_at', String(body.since))
    else q = q.order('updated_at', { ascending: false }).limit(100)
    const { data, error } = await q
    if (error) throw new Error(error.message)
    const markups: Record<string, unknown> = {}
    for (const r of (data ?? []) as any[]) markups[r.message_id] = r.markup
    // Для явно запитаних id: яких немає — кнопок нема (або прибрали)
    const removed = ids.filter((id: string) => !(id in markups))
    return { markups, removed, now }
  },

  async press(body, ctx) {
    requireUuid(body, 'messageId')
    const data = String(body.data ?? '')
    if (!data || data.length > 64) throw new HttpError(400, 'Bad data')
    const { data: mk } = await db().from('bot_markup').select('chat_id, bot_id, markup').eq('message_id', body.messageId).maybeSingle()
    if (!mk) throw new HttpError(404, 'BUTTON_GONE')
    // Натиснути можна лише кнопку, яка справді є під цим повідомленням
    const exists = ((mk as any).markup as any[][]).some((row) => row.some((b) => b.data === data))
    if (!exists) throw new HttpError(404, 'BUTTON_GONE')
    await requireParticipant((mk as any).chat_id, ctx.userId)
    const { data: bot } = await db().from('bots').select('id, enabled').eq('id', (mk as any).bot_id).maybeSingle()
    if (!bot?.enabled) throw new HttpError(403, 'BOT_DISABLED')
    if (!(await rateHit(bot.id, 'press:' + ctx.userId, 30))) throw new HttpError(429, 'TOO_FAST')

    const { data: cb, error } = await db().from('bot_callbacks').insert({
      bot_id: bot.id, chat_id: (mk as any).chat_id, message_id: body.messageId, user_id: ctx.userId, data,
    }).select('id').single()
    if (error || !cb) throw new Error(error?.message ?? 'callback insert failed')
    const { error: uErr } = await db().from('bot_updates').insert({
      bot_id: bot.id, chat_id: (mk as any).chat_id, message_id: body.messageId, kind: 'callback', callback_id: cb.id,
    })
    if (uErr) throw new Error(uErr.message)
    kickBotQueue()

    // Чекаємо коротку відповідь бота (answerCallbackQuery) — щоб показати підказку.
    // 8 с: якщо функції бота «холодні» (давно не викликались), перший запуск триває кілька секунд.
    const deadline = Date.now() + 8000
    while (Date.now() < deadline) {
      await sleep(150)
      const { data: a } = await db().from('bot_callbacks').select('answer, show_alert, answered_at').eq('id', cb.id).maybeSingle()
      if (a?.answered_at) return { answered: true, text: a.answer || null, alert: !!a.show_alert }
    }
    return { answered: false, text: null, alert: false }
  },

  async start(body, ctx) {
    requireUuid(body, 'botId')
    const { data: bot } = await db().from('bots').select('id, enabled').eq('id', body.botId).maybeSingle()
    if (!bot || !bot.enabled) throw new HttpError(404, 'Bot not found')
    const { data: existing, error } = await db().rpc('get_private_chat_id', { user_a: ctx.userId, user_b: bot.id })
    if (error) throw new Error(error.message)
    if (existing?.length) return { chatId: existing[0].chat_id, created: false }

    const { data: chat, error: cErr } = await db().from('chats').insert({ type: 'private', is_group: false }).select('id').single()
    if (cErr || !chat) throw new Error(cErr?.message ?? 'chat insert failed')
    const { error: pErr } = await db().from('chat_participants').insert([
      { chat_id: chat.id, user_id: ctx.userId, role: 'member' },
      { chat_id: chat.id, user_id: bot.id, role: 'member' },
    ])
    if (pErr) {
      await db().from('chats').delete().eq('id', chat.id)
      throw new Error(pErr.message)
    }
    return { chatId: chat.id, created: true }
  },
})

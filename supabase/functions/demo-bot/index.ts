// demo-bot — демо-бот LinkUp, що працює завжди: Edge Function + webhook (без окремого сервера й без циклу).
//
// LinkUp надсилає сюди POST з кожною подією (повідомлення або натискання кнопки).
// Функція одразу відповідає 200 (у LinkUp на webhook лише 5 с), а саму роботу доробляє у фоні.
//
// Секрети (supabase secrets set …):
//   DEMO_BOT_TOKEN   — токен бота з «Мої боти → Bot API»
//   DEMO_BOT_SECRET  — довільний рядок 8–128 символів; той самий передається в setWebhook як secret_token
//
// Стан між викликами функція не тримає в пам'яті:
//   • лічильник — прямо в кнопках (callback_data «cnt:+:5»);
//   • голоси й нагадування — у таблицях demo_bot_votes / demo_bot_reminders (міграція 20261111190000_demo_bot.sql);
//   • нагадування надсилає /tick, який раз на хвилину викликає pg_cron;
//   • меню команд «/» функція виставляє сама (setMyCommands при першій події).

import { createClient } from 'jsr:@supabase/supabase-js@2'

const TOKEN = Deno.env.get('DEMO_BOT_TOKEN') ?? ''
const SECRET = Deno.env.get('DEMO_BOT_SECRET') ?? ''
const API = `${Deno.env.get('SUPABASE_URL')}/functions/v1/bot-api/`
const db = createClient(Deno.env.get('SUPABASE_URL')!, Deno.env.get('SERVICE_ROLE_KEY') ?? Deno.env.get('SUPABASE_SERVICE_ROLE_KEY')!)

const COMMANDS = [
  { command: 'start', description: 'Почати' },
  { command: 'help', description: 'Що я вмію' },
  { command: 'menu', description: 'Меню з кнопками' },
  { command: 'counter', description: 'Лічильник на кнопках' },
  { command: 'vote', description: 'Опитування кнопками' },
  { command: 'echo', description: 'Повторю текст: /echo привіт' },
  { command: 'time', description: 'Котра година' },
  { command: 'dice', description: 'Кинути кубик' },
  { command: 'calc', description: 'Калькулятор: /calc (2+3)*4' },
  { command: 'remind', description: 'Нагадати: /remind 5 випити чаю (хвилини)' },
  { command: 'countdown', description: 'Зворотний відлік (редагування повідомлення)' },
  { command: 'selfdestruct', description: 'Повідомлення, яке зникне' },
  { command: 'chat', description: 'Інформація про цей чат' },
  { command: 'whoami', description: 'Що бот знає про вас' },
]

// ───────────────────────── виклик Bot API ─────────────────────────
type Kb = { text: string; callback_data?: string; url?: string }[][]

async function api(method: string, params: Record<string, unknown> = {}) {
  const res = await fetch(API + method, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', Authorization: 'Bot ' + TOKEN },
    body: JSON.stringify(params),
    signal: AbortSignal.timeout(15000),
  })
  const data = await res.json().catch(() => ({ ok: false, description: 'HTTP ' + res.status }))
  if (!data.ok) throw new Error(`${method}: ${data.description}`)
  return data.result
}

const sleep = (ms: number) => new Promise((r) => setTimeout(r, ms))
const send = (chatId: string, text: string, replyTo?: string | null, kb?: Kb) =>
  api('sendMessage', { chat_id: chatId, text, reply_to_message_id: replyTo ?? undefined, reply_markup: kb ? { inline_keyboard: kb } : undefined })

// ───────────────────────── кнопки ─────────────────────────
const MENU: Kb = [
  [{ text: '🎲 Кубик', callback_data: 'dice' }, { text: '🕒 Час', callback_data: 'time' }],
  [{ text: '🔢 Лічильник', callback_data: 'counter' }, { text: '🗳 Опитування', callback_data: 'vote' }],
  [{ text: '❓ Допомога', callback_data: 'help' }],
]

/** Лічильник зберігає значення прямо в даних кнопок — функції не треба нічого пам'ятати. */
const counterKb = (n: number): Kb => [[
  { text: '➖', callback_data: `cnt:-:${n}` }, { text: `${n}`, callback_data: `cnt:show:${n}` }, { text: '➕', callback_data: `cnt:+:${n}` },
], [{ text: '🔄 Скинути', callback_data: `cnt:0:${n}` }, { text: '✖ Закрити', callback_data: `cnt:x:${n}` }]]

const VOTE_OPTIONS = ['🍕 Піца', '🍣 Суші', '🥗 Салат']
async function voteKb(messageId: string | null): Promise<Kb> {
  const counts = [0, 0, 0]
  if (messageId) {
    const { data } = await db.from('demo_bot_votes').select('option').eq('message_id', messageId)
    for (const r of data ?? []) counts[r.option] = (counts[r.option] ?? 0) + 1
  }
  return VOTE_OPTIONS.map((o, i) => [{ text: `${o} — ${counts[i]}`, callback_data: `vote:${i}` }])
}

// ───────────────────────── калькулятор (без eval) ─────────────────────────
function calc(expr: string): number {
  const s = expr.replace(/\s+/g, '').replace(/,/g, '.').replace(/×/g, '*').replace(/÷/g, '/')
  let i = 0
  const peek = () => s[i]
  function num(): number {
    if (peek() === '(') { i++; const v = add(); if (s[i++] !== ')') throw new Error('немає «)»'); return v }
    if (peek() === '-') { i++; return -num() }
    const m = s.slice(i).match(/^\d+(\.\d+)?/)
    if (!m) throw new Error('очікувалось число')
    i += m[0].length
    return parseFloat(m[0])
  }
  function pow(): number { let v = num(); while (peek() === '^') { i++; v = v ** num() } return v }
  function mul(): number {
    let v = pow()
    while (peek() === '*' || peek() === '/' || peek() === '%') {
      const op = s[i++], r = pow()
      if (op !== '*' && r === 0) throw new Error('ділення на нуль')
      v = op === '*' ? v * r : op === '/' ? v / r : v % r
    }
    return v
  }
  function add(): number { let v = mul(); while (peek() === '+' || peek() === '-') { const op = s[i++]; v = op === '+' ? v + mul() : v - mul() } return v }
  if (!s || s.length > 200) throw new Error('порожній або задовгий вираз')
  const v = add()
  if (i !== s.length) throw new Error(`зайвий символ «${s[i]}»`)
  return Math.round(v * 1e10) / 1e10
}

const kyivTime = () => new Date().toLocaleString('uk-UA', { timeZone: 'Europe/Kyiv', dateStyle: 'full', timeStyle: 'medium' })

// ───────────────────────── повідомлення ─────────────────────────
async function handleMessage(m: any) {
  if (!m?.text) return
  const chatId = m.chat.id, name = m.from?.first_name || 'друже'
  const text = String(m.text).trim()
  const cmd = text.match(/^\/([a-z0-9_]+)(?:[~@][^\s]+)?\s*([\s\S]*)$/i)

  if (!cmd) {
    if (m.reply_to_bot) return send(chatId, `Ви відповіли на моє повідомлення: «${text}». Дякую! 🙂`, m.message_id)
    const words = text.split(/\s+/).filter(Boolean).length
    return send(chatId, `Ви написали ${words} сл., ${text.length} симв.\nСпробуйте /menu — там усе, що я вмію.`, m.message_id)
  }

  const [, command, arg] = cmd
  switch (command.toLowerCase()) {
    case 'start':
      return send(chatId, `Привіт, ${name}! Я демо-бот LinkUp і працюю цілодобово.\nТисніть кнопки нижче або «Меню» біля поля введення.`, null, MENU)
    case 'menu':
      return send(chatId, 'Що зробимо?', null, MENU)
    case 'help':
      return send(chatId, 'Що я вмію:\n' + COMMANDS.map((c) => `/${c.command} — ${c.description}`).join('\n'))
    case 'counter':
      return send(chatId, '🔢 Лічильник — тисніть кнопки. Змінюються лише кнопки, нових повідомлень немає.', null, counterKb(0))
    case 'vote':
      return send(chatId, '🗳 Що замовимо на обід? (голос можна змінити)', null, await voteKb(null))
    case 'echo':
      return send(chatId, arg || 'Напишіть текст після команди: /echo привіт', m.message_id)
    case 'time':
      return send(chatId, '🕒 ' + kyivTime())
    case 'dice': {
      const n = 1 + Math.floor(Math.random() * 6)
      return send(chatId, `🎲 Випало: ${'⚀⚁⚂⚃⚄⚅'[n - 1]} ${n}`, m.message_id)
    }
    case 'calc':
      try { return await send(chatId, `${arg} = ${calc(arg)}`, m.message_id) }
      catch (e) { return send(chatId, `Не зрозумів вираз: ${(e as Error).message}. Приклад: /calc (2+3)*4`, m.message_id) }
    case 'remind': {
      const r = arg.match(/^(\d{1,4})\s+([\s\S]+)$/)
      if (!r) return send(chatId, 'Формат: /remind <хвилини> <текст>, наприклад /remind 5 випити чаю', m.message_id)
      const min = Math.min(Math.max(parseInt(r[1]), 1), 7 * 24 * 60)
      const { error } = await db.from('demo_bot_reminders').insert({
        chat_id: chatId, reply_to: m.message_id, text: `⏰ Нагадування для ${name}: ${r[2].slice(0, 1000)}`,
        due_at: new Date(Date.now() + min * 60_000).toISOString(),
      })
      if (error) return send(chatId, 'Не вдалося зберегти нагадування 😕', m.message_id)
      return send(chatId, `Добре, нагадаю через ${min} хв. (з точністю до хвилини)`, m.message_id)
    }
    case 'countdown': {
      const sent = await send(chatId, '🚀 Старт через 5…')
      for (let k = 4; k >= 1; k--) {
        await sleep(1000)
        await api('editMessageText', { message_id: sent.message_id, text: `🚀 Старт через ${k}…` })
      }
      await sleep(1000)
      return api('editMessageText', { message_id: sent.message_id, text: '🚀 Поїхали! (це повідомлення бот редагував 5 разів)' })
    }
    case 'selfdestruct': {
      const sent = await send(chatId, '💣 Це повідомлення зникне через 5 секунд…')
      await sleep(5000)
      await api('deleteMessage', { message_id: sent.message_id })
      return send(chatId, '💥 Бум! Бот видалив своє повідомлення.')
    }
    case 'chat': {
      const c = await api('getChat', { chat_id: chatId })
      return send(chatId, [`Тип: ${c.type}`, c.title ? `Назва: ${c.title}` : null, `Учасників: ${c.members_count}`, `ID чату: ${c.id}`]
        .filter(Boolean).join('\n'))
    }
    case 'whoami':
      return send(chatId, [
        `Ім'я: ${m.from.first_name}${m.from.last_name ? ' ' + m.from.last_name : ''}`,
        `Тег: ${m.from.tag ? '~' + m.from.tag : 'немає'}`,
        `ID: ${m.from.id}`,
        'Пошти, номера й інших приватних даних бот не отримує.',
      ].join('\n'), m.message_id)
    default:
      return send(chatId, `Не знаю команди /${command}. Дивіться /help`, m.message_id)
  }
}

// ───────────────────────── натискання кнопок ─────────────────────────
async function handleCallback(q: any) {
  const chatId = q.message.chat.id, msgId = q.message.message_id
  const answer = (text = '', show_alert = false) => api('answerCallbackQuery', { callback_query_id: q.id, text, show_alert })
  const data = String(q.data ?? '')

  if (data === 'dice') return answer(`🎲 Випало ${1 + Math.floor(Math.random() * 6)}`)
  if (data === 'time') return answer('🕒 ' + new Date().toLocaleTimeString('uk-UA', { timeZone: 'Europe/Kyiv' }))
  if (data === 'help') { await answer(); return handleMessage({ ...q.message, from: q.from, text: '/help' }) }
  if (data === 'counter') { await answer(); return send(chatId, '🔢 Лічильник — тисніть кнопки.', null, counterKb(0)) }
  if (data === 'vote') { await answer(); return send(chatId, '🗳 Що замовимо на обід? (голос можна змінити)', null, await voteKb(null)) }

  if (data.startsWith('cnt:')) {
    const [, op, raw] = data.split(':')
    let n = parseInt(raw) || 0
    if (op === 'show') return answer(`Зараз: ${n}`, true)
    if (op === 'x') {
      await answer('Закрито')
      return api('editMessageText', { message_id: msgId, text: `🔢 Лічильник закрито на ${n}.`, reply_markup: null })
    }
    n = op === '+' ? n + 1 : op === '-' ? n - 1 : 0
    await answer()
    return api('editMessageReplyMarkup', { message_id: msgId, reply_markup: { inline_keyboard: counterKb(n) } })
  }

  if (data.startsWith('vote:')) {
    const i = Number(data.slice(5))
    if (!(i >= 0 && i < VOTE_OPTIONS.length)) return answer('Невідомий варіант')
    await db.from('demo_bot_votes').upsert({ message_id: msgId, user_id: q.from.id, option: i })
    await answer(`Ваш голос: ${VOTE_OPTIONS[i]}`)
    return api('editMessageReplyMarkup', { message_id: msgId, reply_markup: { inline_keyboard: await voteKb(msgId) } })
  }
  return answer('Невідома кнопка')
}

// ───────────────────────── нагадування (pg_cron → /tick) ─────────────────────────
async function tick() {
  const { data } = await db.from('demo_bot_reminders').update({ sent: true })
    .eq('sent', false).lte('due_at', new Date().toISOString()).select('chat_id, reply_to, text').limit(50)
  for (const r of data ?? []) {
    await send(r.chat_id, r.text, r.reply_to).catch((e) => console.error('[remind]', e.message))
  }
  return data?.length ?? 0
}

/** Меню команд «/» — один раз на кожен запуск інстансу функції. */
let commandsSet = false
async function ensureCommands() {
  if (commandsSet) return
  commandsSet = true
  await api('setMyCommands', { commands: COMMANDS }).catch((e) => { commandsSet = false; throw e })
}

// ───────────────────────── вхід ─────────────────────────
function background(p: Promise<unknown>) {
  const done = p.catch((e) => console.error('[demo-bot]', (e as Error).message))
  // deno-lint-ignore no-explicit-any
  const rt = (globalThis as any).EdgeRuntime
  if (rt?.waitUntil) rt.waitUntil(done)
}

Deno.serve(async (req) => {
  const path = new URL(req.url).pathname.split('/').filter(Boolean).pop()
  if (req.method !== 'POST') return new Response('LinkUp demo bot is running', { status: 200 })
  if (!TOKEN) return new Response('DEMO_BOT_TOKEN is not set', { status: 500 })

  if (path === 'tick') {
    return Response.json({ sent: await tick() })
  }

  // Подія від LinkUp — перевіряємо секрет, щоб ніхто інший не міг «підсунути» події
  const got = req.headers.get('x-linkup-bot-secret') ?? ''
  if (!SECRET || got.length !== SECRET.length || ![...got].every((c, i) => c === SECRET[i])) {
    return new Response('forbidden', { status: 403 })
  }
  const update = await req.json().catch(() => null)
  if (update?.callback_query) background(handleCallback(update.callback_query))
  else if (update?.message) background(Promise.all([ensureCommands(), handleMessage(update.message)]))
  return new Response('ok')   // одразу — LinkUp чекає відповіді лише 5 с
})

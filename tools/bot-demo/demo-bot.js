// Демо-бот LinkUp: показує, що вміє Bot API.
// Запуск (Node.js 18+, без бібліотек):   node demo-bot.js
// Токен можна передати змінною середовища:  $env:LINKUP_BOT_TOKEN="..." ; node demo-bot.js

const TOKEN = process.env.LINKUP_BOT_TOKEN || 'd1fff400-f015-41b3-b43c-bcf623571001:o4Lbd1qGug5dRlJbCNNqtQpThK07wm6pS7JHLZ_e'
const API = 'https://xaamrjtilqulkgnyearz.supabase.co/functions/v1/bot-api/'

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
  { command: 'remind', description: 'Нагадати: /remind 30 випити чаю' },
  { command: 'countdown', description: 'Зворотний відлік (редагування повідомлення)' },
  { command: 'selfdestruct', description: 'Повідомлення, яке зникне' },
  { command: 'chat', description: 'Інформація про цей чат' },
  { command: 'whoami', description: 'Що бот знає про вас' },
]

// ───────────────────────── виклик API ─────────────────────────
async function api(method, params = {}, timeoutMs = 15000) {
  const res = await fetch(API + method, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', Authorization: 'Bot ' + TOKEN },
    body: JSON.stringify(params),
    signal: AbortSignal.timeout(timeoutMs),
  })
  const data = await res.json().catch(() => ({ ok: false, description: 'HTTP ' + res.status }))
  if (!data.ok) {
    const err = new Error(`${method}: ${data.description} (${data.error_code ?? res.status})`)
    err.code = data.error_code ?? res.status
    throw err
  }
  return data.result
}

const sleep = (ms) => new Promise((r) => setTimeout(r, ms))
const send = (chatId, text, replyTo, keyboard) =>
  api('sendMessage', { chat_id: chatId, text, reply_to_message_id: replyTo ?? undefined,
    reply_markup: keyboard ? { inline_keyboard: keyboard } : undefined })

// ───────────────────────── кнопки ─────────────────────────
const MENU = [
  [{ text: '🎲 Кубик', callback_data: 'dice' }, { text: '🕒 Час', callback_data: 'time' }],
  [{ text: '🔢 Лічильник', callback_data: 'counter' }, { text: '🗳 Опитування', callback_data: 'vote' }],
  [{ text: '📖 Документація', url: 'https://github.com' }],
]
const counterKb = (n) => [[
  { text: '➖', callback_data: 'cnt:-' }, { text: `${n}`, callback_data: 'cnt:show' }, { text: '➕', callback_data: 'cnt:+' },
], [{ text: '🔄 Скинути', callback_data: 'cnt:0' }, { text: '✖ Закрити', callback_data: 'close' }]]
const counters = new Map() // message_id → значення
const votes = new Map()    // message_id → Map(userId → варіант)
const VOTE_OPTIONS = ['🍕 Піца', '🍣 Суші', '🥗 Салат']
function voteKb(id) {
  const v = votes.get(id) ?? new Map()
  const count = (i) => [...v.values()].filter((x) => x === i).length
  return VOTE_OPTIONS.map((o, i) => [{ text: `${o} — ${count(i)}`, callback_data: `vote:${i}` }])
}

async function handleCallback(q) {
  const chatId = q.message.chat.id, msgId = q.message.message_id, name = q.from?.first_name || 'друже'
  console.log(`[кнопка] ${name}: ${q.data}`)
  const answer = (text, show_alert = false) => api('answerCallbackQuery', { callback_query_id: q.id, text, show_alert })

  if (q.data === 'dice') { await answer(`🎲 Випало ${1 + Math.floor(Math.random() * 6)}`); return }
  if (q.data === 'time') { await answer('🕒 ' + new Date().toLocaleTimeString('uk-UA', { timeZone: 'Europe/Kyiv' })); return }
  if (q.data === 'counter') { await answer(''); return startCounter(chatId) }
  if (q.data === 'vote') { await answer(''); return startVote(chatId) }
  if (q.data === 'close') {
    await answer('Закрито')
    return api('editMessageText', { message_id: msgId, text: `🔢 Лічильник закрито на ${counters.get(msgId) ?? 0}.`, reply_markup: null })
  }
  if (q.data.startsWith('cnt:')) {
    let n = counters.get(msgId) ?? 0
    const op = q.data.slice(4)
    if (op === 'show') return answer(`Зараз: ${n}`, true)
    n = op === '+' ? n + 1 : op === '-' ? n - 1 : 0
    counters.set(msgId, n)
    await answer('')
    return api('editMessageReplyMarkup', { message_id: msgId, reply_markup: { inline_keyboard: counterKb(n) } })
  }
  if (q.data.startsWith('vote:')) {
    const i = Number(q.data.slice(5))
    if (!votes.has(msgId)) votes.set(msgId, new Map())
    votes.get(msgId).set(q.from.id, i)
    await answer(`Ваш голос: ${VOTE_OPTIONS[i]}`)
    return api('editMessageReplyMarkup', { message_id: msgId, reply_markup: { inline_keyboard: voteKb(msgId) } })
  }
  await answer('Невідома кнопка')
}

async function startCounter(chatId) {
  const sent = await send(chatId, '🔢 Лічильник — тисніть кнопки. Повідомлення не дублюється, змінюються лише кнопки.', null, counterKb(0))
  counters.set(sent.message_id, 0)
}

async function startVote(chatId) {
  const sent = await send(chatId, '🗳 Що замовимо на обід? (можна змінити голос)', null, voteKb(null))
  votes.set(sent.message_id, new Map())
}

// ───────────────────────── маленький калькулятор (без eval) ─────────────────────────
function calc(expr) {
  const s = expr.replace(/\s+/g, '').replace(/,/g, '.').replace(/×/g, '*').replace(/÷/g, '/')
  let i = 0
  const peek = () => s[i]
  function num() {
    if (peek() === '(') { i++; const v = add(); if (s[i++] !== ')') throw new Error('немає «)»'); return v }
    if (peek() === '-') { i++; return -num() }
    const m = s.slice(i).match(/^\d+(\.\d+)?/)
    if (!m) throw new Error('очікувалось число')
    i += m[0].length
    return parseFloat(m[0])
  }
  function pow() { let v = num(); while (peek() === '^') { i++; v = v ** num() } return v }
  function mul() {
    let v = pow()
    while (peek() === '*' || peek() === '/' || peek() === '%') {
      const op = s[i++], r = pow()
      if (op !== '*' && r === 0) throw new Error('ділення на нуль')
      v = op === '*' ? v * r : op === '/' ? v / r : v % r
    }
    return v
  }
  function add() { let v = mul(); while (peek() === '+' || peek() === '-') { const op = s[i++]; v = op === '+' ? v + mul() : v - mul() } return v }
  if (!s || s.length > 200) throw new Error('порожній або задовгий вираз')
  const v = add()
  if (i !== s.length) throw new Error(`зайвий символ «${s[i]}»`)
  return Math.round(v * 1e10) / 1e10
}

// ───────────────────────── обробка повідомлень ─────────────────────────
let me = null
const stats = new Map() // chatId → кількість повідомлень, які бот отримав

async function handle(update) {
  if (update.callback_query) return handleCallback(update.callback_query)
  const m = update.message
  if (!m || !m.text) return
  const chatId = m.chat.id
  const name = m.from?.first_name || 'друже'
  stats.set(chatId, (stats.get(chatId) ?? 0) + 1)
  console.log(`[${m.chat.type}] ${name}: ${m.text}`)

  const text = m.text.trim()
  const cmd = text.match(/^\/([a-z0-9_]+)(?:[~@][^\s]+)?\s*([\s\S]*)$/i)

  if (!cmd) {
    if (m.reply_to_bot) return send(chatId, `Ви відповіли на моє повідомлення: «${text}». Дякую! 🙂`, m.message_id)
    const words = text.split(/\s+/).filter(Boolean).length
    return send(chatId, `Ви написали ${words} сл., ${text.length} симв.\nСпробуйте /help — там усе, що я вмію.`, m.message_id)
  }

  const [, command, arg] = cmd
  switch (command.toLowerCase()) {
    case 'start':
      return send(chatId, `Привіт, ${name}! Я ${me.first_name} — демо-бот LinkUp.\nСпробуйте кнопки нижче або «Меню» біля поля введення.`, null, MENU)

    case 'menu':
      return send(chatId, 'Що зробимо?', null, MENU)

    case 'counter':
      return startCounter(chatId)

    case 'vote':
      return startVote(chatId)

    case 'help':
      return send(chatId, 'Що я вмію:\n' + COMMANDS.map((c) => `/${c.command} — ${c.description}`).join('\n'))

    case 'echo':
      return send(chatId, arg || 'Напишіть текст після команди: /echo привіт', m.message_id)

    case 'time':
      return send(chatId, '🕒 ' + new Date().toLocaleString('uk-UA', { timeZone: 'Europe/Kyiv', dateStyle: 'full', timeStyle: 'medium' }))

    case 'dice': {
      const n = 1 + Math.floor(Math.random() * 6)
      return send(chatId, `🎲 Випало: ${'⚀⚁⚂⚃⚄⚅'[n - 1]} ${n}`, m.message_id)
    }

    case 'calc':
      try { return send(chatId, `${arg} = ${calc(arg)}`, m.message_id) }
      catch (e) { return send(chatId, `Не зрозумів вираз: ${e.message}. Приклад: /calc (2+3)*4`, m.message_id) }

    case 'remind': {
      const r = arg.match(/^(\d{1,4})\s+(.+)$/s)
      if (!r) return send(chatId, 'Формат: /remind <секунди> <текст>, наприклад /remind 30 випити чаю', m.message_id)
      const sec = Math.min(parseInt(r[1]), 3600)
      setTimeout(() => send(chatId, `⏰ Нагадування для ${name}: ${r[2]}`, m.message_id).catch(logErr), sec * 1000)
      return send(chatId, `Добре, нагадаю через ${sec} с. (поки цей скрипт працює)`, m.message_id)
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
      return send(chatId, [
        `Тип: ${c.type}`,
        c.title ? `Назва: ${c.title}` : null,
        `Учасників: ${c.members_count}`,
        `Повідомлень, які я тут отримав: ${stats.get(chatId)}`,
        `ID чату: ${c.id}`,
      ].filter(Boolean).join('\n'))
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

function logErr(e) { console.error('  ⚠', e.message) }

// ───────────────────────── головний цикл ─────────────────────────
async function main() {
  me = await api('getMe')
  console.log(`Бот: ${me.first_name} (~${me.tag}), id ${me.id}`)
  if (me.use_builder) console.log('Конструктор увімкнено: поки скрипт працює, він мовчить і відповість знову, коли скрипт зупините (≈90 с).')

  await api('setMyCommands', { commands: COMMANDS })
  const hook = await api('getWebhookInfo')
  if (hook.url) { await api('deleteWebhook'); console.log('Webhook вимкнено — працюю через getUpdates') }
  console.log('Меню команд оновлено. Напишіть боту в LinkUp. Ctrl+C — зупинити.\n')

  let offset = 0
  while (true) {
    try {
      const updates = await api('getUpdates', { offset, timeout: 25 }, 40000)
      for (const u of updates) {
        offset = u.update_id + 1
        handle(u).catch(logErr) // кожне повідомлення окремо, щоб /countdown не гальмував інші
      }
    } catch (e) {
      logErr(e)
      if (e.code === 401) { console.error('Невірний токен — перевірте TOKEN.'); process.exit(1) }
      await sleep(e.code === 429 ? 10000 : 3000)
    }
  }
}

process.on('SIGINT', () => { console.log('\nЗупинено.'); process.exit(0) })
main().catch((e) => { console.error(e.message); process.exit(1) })

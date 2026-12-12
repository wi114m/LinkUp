// voice — розпізнавання голосових повідомлень у текст. Користувач — із сесії.
//
//   transcribe  { messageId }  → { text, cached }
//   search      { chatId, query, limit? } → { results[], scanned }
//               голосові чату, у розшифровці яких є query (від найновіших; до limit, макс. 50).
//               result: { id, sender_id, sender_name, created_at, snippet, hits: [[start, end]], count, text }
//
// Голосове — повідомлення "VOICE:<url>|<тривалість мс>|<хвиля>", аудіо лежить на Cloudinary.
// Розпізнавання — Whisper через Groq (GROQ_API_KEY) або OpenAI (OPENAI_API_KEY), що задано в секретах.
// Без ключа функція відповідає 503 STT_NOT_CONFIGURED — клієнт показує «ще не налаштовано».
// Результат кешується (зашифровано) у voice_transcripts: кожне голосове розпізнається один раз.
//
// Пошук: шифротекст має випадковий IV, тож SQL по ньому не шукає — розшифровуємо транскрипти
// лише цього чату (не більше SEARCH_SCAN найсвіжіших) і шукаємо в пам'яті. Видимість — як у
// messages → list: учасник, без видалених, без «очищено для мене», без простроченого таймера й
// закритих капсул. Секретні чати сервер не читає (там E2E), тож і не шукає в них.

import {
  db, decryptMessage, decryptUser, encryptMessage, HttpError, requireParticipant, requireUuid, serveActions,
} from '../_shared/common.ts'
import { findHits, foldQuery, snippet } from '../_shared/search.ts'

const MAX_AUDIO_BYTES = 24 * 1024 * 1024
const SEARCH_SCAN = 2000        // скільки найсвіжіших розшифровок чату переглядаємо за один пошук
const SEARCH_MIN = 2, SEARCH_MAX = 100

function provider(): { url: string; key: string; model: string } | null {
  const groq = Deno.env.get('GROQ_API_KEY')
  if (groq) return { url: 'https://api.groq.com/openai/v1/audio/transcriptions', key: groq, model: 'whisper-large-v3' }
  const openai = Deno.env.get('OPENAI_API_KEY')
  if (openai) return { url: 'https://api.openai.com/v1/audio/transcriptions', key: openai, model: 'whisper-1' }
  return null
}

/** Аудіо беремо лише з нашого Cloudinary — жодних довільних адрес (SSRF). */
function audioUrl(content: string): string {
  const url = content.slice('VOICE:'.length).split('|')[0]
  let u: URL
  try { u = new URL(url) } catch { throw new HttpError(400, 'Bad voice url') }
  const cloud = Deno.env.get('CLOUDINARY_CLOUD_NAME')
  if (u.protocol !== 'https:' || u.hostname !== 'res.cloudinary.com' || (cloud && !u.pathname.startsWith(`/${cloud}/`))) {
    throw new HttpError(400, 'Bad voice url')
  }
  return u.toString()
}

serveActions('voice', {
  async transcribe(body, ctx) {
    requireUuid(body, 'messageId')
    const { data: msg } = await db().from('messages').select('id, chat_id, content').eq('id', body.messageId).maybeSingle()
    if (!msg) throw new HttpError(404, 'Message not found')
    await requireParticipant(msg.chat_id, ctx.userId)

    const { data: cached } = await db().from('voice_transcripts').select('text').eq('message_id', msg.id).maybeSingle()
    if (cached?.text) return { text: await decryptMessage(cached.text), cached: true }

    const content = await decryptMessage(msg.content)
    if (!content.startsWith('VOICE:')) throw new HttpError(400, 'Not a voice message')

    const p = provider()
    if (!p) throw new HttpError(503, 'STT_NOT_CONFIGURED')

    const audio = await fetch(audioUrl(content))
    if (!audio.ok) throw new HttpError(502, 'AUDIO_UNAVAILABLE')
    const bytes = new Uint8Array(await audio.arrayBuffer())
    if (bytes.length > MAX_AUDIO_BYTES) throw new HttpError(413, 'Voice too long')

    const fd = new FormData()
    fd.append('file', new Blob([bytes], { type: 'audio/wav' }), 'voice.wav')
    fd.append('model', p.model)
    fd.append('response_format', 'json')
    fd.append('temperature', '0')
    const r = await fetch(p.url, { method: 'POST', headers: { Authorization: `Bearer ${p.key}` }, body: fd })
    if (!r.ok) {
      console.error('[voice:stt]', r.status, (await r.text()).slice(0, 300))
      throw new HttpError(r.status === 429 ? 429 : 502, r.status === 429 ? 'STT_RATE_LIMIT' : 'STT_FAILED')
    }
    const text = String((await r.json())?.text ?? '').trim()

    await db().from('voice_transcripts').upsert({ message_id: msg.id, text: await encryptMessage(text) })
    return { text, cached: false }
  },

  async search(body, ctx) {
    requireUuid(body, 'chatId')
    const needle = foldQuery(String(body.query ?? ''))
    if (needle.length > SEARCH_MAX) throw new HttpError(400, 'Query too long')
    if (needle.length < SEARCH_MIN) return { results: [], scanned: 0 }
    const limit = Math.max(1, Math.min(50, Number(body.limit) || 30))

    const { data: meRows } = await db().from('chat_participants').select('cleared_at, chats!inner(type)')
      .eq('chat_id', body.chatId).eq('user_id', ctx.userId).limit(1)
    if (!meRows?.length) throw new HttpError(403, 'Not a participant of this chat')
    const me: any = meRows[0]
    if (me.chats?.type === 'secret') return { results: [], scanned: 0 }

    let q = db().from('voice_transcripts')
      .select('message_id, text, messages!inner(chat_id, sender_id, created_at, is_deleted, expires_at, unlock_at, users!sender_id(first_name, last_name))')
      .eq('messages.chat_id', body.chatId).eq('messages.is_deleted', false)
    if (me.cleared_at) q = q.gt('messages.created_at', me.cleared_at)
    const { data: rows, error } = await q.order('created_at', { ascending: false }).limit(SEARCH_SCAN)
    if (error) throw new Error(error.message)

    const now = Date.now()
    const visible = (rows ?? []).filter((r: any) => {
      const m = r.messages
      if (!m) return false
      if (m.expires_at && Date.parse(m.expires_at) <= now) return false
      if (m.unlock_at && Date.parse(m.unlock_at) > now) return false   // капсула ще закрита
      return true
    })
    // Розшифровуємо паралельно; збіги — від найновішого повідомлення
    const decoded = await Promise.all(visible.map(async (r: any) => ({ r, text: await decryptMessage(r.text) })))
    const matched = decoded
      .map(({ r, text }) => ({ r, text, hits: findHits(text, needle) }))
      .filter((x) => x.hits.length > 0)
      .sort((a, b) => Date.parse(b.r.messages.created_at) - Date.parse(a.r.messages.created_at))
      .slice(0, limit)

    const names = new Map<string, Promise<string | null>>()
    const nameOf = (u: any, id: string) => {
      if (!names.has(id)) {
        names.set(id, Promise.all([decryptUser(u?.first_name), decryptUser(u?.last_name)])
          .then(([f, l]) => [f, l].filter(Boolean).join(' ') || null))
      }
      return names.get(id)!
    }
    const results = await Promise.all(matched.map(async ({ r, text, hits }) => {
      const m = r.messages
      const sn = snippet(text, hits)
      return {
        id: r.message_id,
        sender_id: m.sender_id,
        sender_name: await nameOf(m.users, m.sender_id),
        created_at: m.created_at,
        snippet: sn.snippet,
        hits: sn.hits,
        count: hits.length,
        text,   // учасник і так може отримати її через transcribe — клієнт одразу розгортає розшифровку
      }
    }))
    return { results, scanned: visible.length }
  },
})

// voice — розпізнавання голосових повідомлень у текст. Користувач — із сесії.
//
//   transcribe  { messageId }  → { text, cached }
//
// Голосове — повідомлення "VOICE:<url>|<тривалість мс>|<хвиля>", аудіо лежить на Cloudinary.
// Розпізнавання — Whisper через Groq (GROQ_API_KEY) або OpenAI (OPENAI_API_KEY), що задано в секретах.
// Без ключа функція відповідає 503 STT_NOT_CONFIGURED — клієнт показує «ще не налаштовано».
// Результат кешується (зашифровано) у voice_transcripts: кожне голосове розпізнається один раз.

import {
  db, decryptMessage, encryptMessage, HttpError, requireParticipant, requireUuid, serveActions,
} from '../_shared/common.ts'

const MAX_AUDIO_BYTES = 24 * 1024 * 1024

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
})

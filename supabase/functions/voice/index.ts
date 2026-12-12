// voice — розпізнавання голосових повідомлень у текст. Користувач — із сесії.
//
//   transcribe  { messageId }  → { text, cached }
//   search      { chatId, query, limit? } → { results[], scanned }
//               голосові чату, у розшифровці яких є query (від найновіших; до limit, макс. 50).
//               result: { id, sender_id, sender_name, created_at, snippet, hits: [[start, end]], count, text }
//
// Голосове — повідомлення "VOICE:<url>|<тривалість мс>|<хвиля>", аудіо лежить у Supabase Storage
// (бакет media; старі — на Cloudinary). Адресу й ім'я файлу для Whisper — _shared/voice_audio.ts.
// Розпізнавання — Whisper через Groq (GROQ_API_KEY) або OpenAI (OPENAI_API_KEY), що задано в секретах.
// Без ключа функція відповідає 503 STT_NOT_CONFIGURED — клієнт показує «ще не налаштовано».
// Результат кешується (зашифровано) у voice_transcripts: кожне голосове розпізнається один раз.
//
// Пошук: шифротекст має випадковий IV, тож SQL по ньому не шукає — розшифровуємо транскрипти
// лише цього чату (не більше SEARCH_SCAN найсвіжіших, _shared/voice_search.ts) і шукаємо в пам'яті. Видимість — як у
// messages → list: учасник, без видалених, без «очищено для мене», без простроченого таймера й
// закритих капсул. Секретні чати сервер не читає (там E2E), тож і не шукає в них.

import {
  db, decryptMessage, decryptUser, encryptMessage, HttpError, requireParticipant, requireUuid, serveActions,
} from '../_shared/common.ts'
import { searchVoice } from '../_shared/voice_search.ts'
import { audioFile, audioSource } from '../_shared/voice_audio.ts'

const MAX_AUDIO_BYTES = 24 * 1024 * 1024

function provider(): { url: string; key: string; model: string } | null {
  const groq = Deno.env.get('GROQ_API_KEY')
  if (groq) return { url: 'https://api.groq.com/openai/v1/audio/transcriptions', key: groq, model: 'whisper-large-v3' }
  const openai = Deno.env.get('OPENAI_API_KEY')
  if (openai) return { url: 'https://api.openai.com/v1/audio/transcriptions', key: openai, model: 'whisper-1' }
  return null
}

/** Аудіо — лише з нашого сховища (або старого Cloudinary), жодних довільних адрес (SSRF). */
function audioUrl(content: string): string {
  const url = content.slice('VOICE:'.length).split('|')[0]
  return audioSource(url, Deno.env.get('SUPABASE_URL'), Deno.env.get('CLOUDINARY_CLOUD_NAME'))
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

    const src = audioUrl(content)
    const audio = await fetch(src)
    // 404/400 — файл, найімовірніше, переїхав в архів: клієнт просить upload → restore і пробує знову
    if (!audio.ok) throw new HttpError(502, 'AUDIO_UNAVAILABLE')
    const bytes = new Uint8Array(await audio.arrayBuffer())
    if (bytes.length > MAX_AUDIO_BYTES) throw new HttpError(413, 'Voice too long')

    const fd = new FormData()
    const file = audioFile(src)
    fd.append('file', new Blob([bytes], { type: file.type }), file.name)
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
    return await searchVoice(body.chatId, ctx.userId, body.query, body.limit, {
      async participant(chatId, userId) {
        const { data } = await db().from('chat_participants').select('cleared_at, chats!inner(type)')
          .eq('chat_id', chatId).eq('user_id', userId).limit(1)
        const me: any = data?.[0]
        return me ? { cleared_at: me.cleared_at ?? null, type: me.chats?.type ?? null } : null
      },
      async transcripts(chatId, clearedAt, limit) {
        let q = db().from('voice_transcripts')
          .select('message_id, text, messages!inner(chat_id, sender_id, created_at, is_deleted, expires_at, unlock_at, users!sender_id(first_name, last_name))')
          .eq('messages.chat_id', chatId).eq('messages.is_deleted', false)
        if (clearedAt) q = q.gt('messages.created_at', clearedAt)
        const { data, error } = await q.order('created_at', { ascending: false }).limit(limit)
        if (error) throw new Error(error.message)
        return (data ?? []) as any
      },
      decryptMessage,
      decryptUser,
    })
  },
})

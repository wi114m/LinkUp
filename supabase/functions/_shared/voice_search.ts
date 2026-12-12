// Пошук у розшифровках голосових (voice → search) без прив'язки до БД і ключів:
// запити й розшифрування передаються як залежності, тож логіку видимості, збігів і
// порядку можна перевірити тестами (voice_search_test.ts) без живого Supabase.

import { HttpError } from './common.ts'
import { findHits, foldQuery, snippet } from './search.ts'

export const SEARCH_SCAN = 2000        // скільки найсвіжіших розшифровок чату переглядаємо за один пошук
export const SEARCH_MIN = 2
export const SEARCH_MAX = 100

/** Рядок voice_transcripts разом із повідомленням (як його повертає select з messages!inner). */
export interface TranscriptRow {
  message_id: string
  text: string                         // шифротекст
  messages: {
    chat_id: string
    sender_id: string
    created_at: string
    expires_at?: string | null
    unlock_at?: string | null
    users?: { first_name?: string | null; last_name?: string | null } | null
  } | null
}

export interface VoiceSearchDeps {
  /** Участь у чаті: null — не учасник; type — тип чату; cleared_at — «очищено для мене». */
  participant(chatId: string, userId: string): Promise<{ cleared_at: string | null; type: string | null } | null>
  /** Розшифровки чату без видалених повідомлень і новіші за clearedAt, від найсвіжіших, не більше limit. */
  transcripts(chatId: string, clearedAt: string | null, limit: number): Promise<TranscriptRow[]>
  decryptMessage(b64: string): Promise<string>
  decryptUser(b64: string | null | undefined): Promise<string | null>
  now?: () => number
}

export interface VoiceSearchResult {
  id: string
  sender_id: string
  sender_name: string | null
  created_at: string
  snippet: string
  hits: Array<[number, number]>
  count: number
  text: string
}

/** Повідомлення видно зараз: таймер самознищення не вийшов і капсула (якщо є) уже відкрилась. */
export function visibleNow(m: TranscriptRow['messages'], now: number): boolean {
  if (!m) return false
  if (m.expires_at && Date.parse(m.expires_at) <= now) return false
  if (m.unlock_at && Date.parse(m.unlock_at) > now) return false
  return true
}

/**
 * Голосові чату, у розшифровці яких є query, від найновішого повідомлення.
 * Кидає HttpError 400 (задовгий запит) і 403 (не учасник). Секретні чати — порожньо: там E2E.
 */
export async function searchVoice(
  chatId: string, userId: string, query: unknown, limitIn: unknown, deps: VoiceSearchDeps,
): Promise<{ results: VoiceSearchResult[]; scanned: number }> {
  const needle = foldQuery(String(query ?? ''))
  if (needle.length > SEARCH_MAX) throw new HttpError(400, 'Query too long')
  if (needle.length < SEARCH_MIN) return { results: [], scanned: 0 }
  const limit = Math.max(1, Math.min(50, Number(limitIn) || 30))

  const me = await deps.participant(chatId, userId)
  if (!me) throw new HttpError(403, 'Not a participant of this chat')
  if (me.type === 'secret') return { results: [], scanned: 0 }

  const rows = await deps.transcripts(chatId, me.cleared_at, SEARCH_SCAN)
  const now = (deps.now ?? Date.now)()
  const visible = rows.filter((r) => r.messages?.chat_id === chatId && visibleNow(r.messages, now))

  // Розшифровуємо паралельно; збіги — від найновішого повідомлення
  const decoded = await Promise.all(visible.map(async (r) => ({ r, text: await deps.decryptMessage(r.text) })))
  const matched = decoded
    .map(({ r, text }) => ({ r, text, hits: findHits(text, needle) }))
    .filter((x) => x.hits.length > 0)
    .sort((a, b) => Date.parse(b.r.messages!.created_at) - Date.parse(a.r.messages!.created_at))
    .slice(0, limit)

  const names = new Map<string, Promise<string | null>>()
  const nameOf = (m: NonNullable<TranscriptRow['messages']>) => {
    if (!names.has(m.sender_id)) {
      names.set(m.sender_id, Promise.all([deps.decryptUser(m.users?.first_name), deps.decryptUser(m.users?.last_name)])
        .then(([f, l]) => [f, l].filter(Boolean).join(' ') || null))
    }
    return names.get(m.sender_id)!
  }
  const results = await Promise.all(matched.map(async ({ r, text, hits }) => {
    const m = r.messages!
    const sn = snippet(text, hits)
    return {
      id: r.message_id,
      sender_id: m.sender_id,
      sender_name: await nameOf(m),
      created_at: m.created_at,
      snippet: sn.snippet,
      hits: sn.hits,
      count: hits.length,
      text,   // учасник і так може отримати її через transcribe — клієнт одразу розгортає розшифровку
    }
  }))
  return { results, scanned: visible.length }
}

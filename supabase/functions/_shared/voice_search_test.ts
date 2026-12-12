// Тести дії voice → search на фейковій «базі»: видимість, збіги, порядок, імена, помилки.
// Запуск: deno test supabase/functions/_shared/
import { assertEquals, assertRejects } from 'jsr:@std/assert@1'
import { HttpError } from './common.ts'
import { searchVoice, type TranscriptRow, type VoiceSearchDeps } from './voice_search.ts'

const CHAT = '11111111-1111-1111-1111-111111111111'
const ME = 'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa'
const OLA = 'bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb'
const NOW = Date.parse('2026-12-12T12:00:00Z')

// «Шифрування» в тестах — префікс, щоб перевірити, що в результат іде саме розшифрований текст
const enc = (s: string) => 'ENC:' + s
const row = (id: string, text: string, created: string, extra: Partial<NonNullable<TranscriptRow['messages']>> = {}): TranscriptRow => ({
  message_id: id, text: enc(text),
  messages: { chat_id: CHAT, sender_id: OLA, created_at: created, users: { first_name: enc('Оля'), last_name: enc('Коваль') }, ...extra },
})

function deps(rows: TranscriptRow[], me: { cleared_at: string | null; type: string | null } | null = { cleared_at: null, type: 'private' }) {
  const calls = { transcripts: [] as Array<[string, string | null, number]>, decrypted: 0 }
  const d: VoiceSearchDeps = {
    participant: async (chatId, userId) => (chatId === CHAT && userId === ME ? me : null),
    transcripts: async (chatId, clearedAt, limit) => { calls.transcripts.push([chatId, clearedAt, limit]); return rows },
    decryptMessage: async (b) => { calls.decrypted++; return b.replace(/^ENC:/, '') },
    decryptUser: async (b) => (b ? b.replace(/^ENC:/, '') : null),
    now: () => NOW,
  }
  return { d, calls }
}

Deno.test('знаходить слово в розшифровці і повертає фрагмент із підсвіткою', async () => {
  const { d } = deps([
    row('v1', 'Привіт! Давай завтра на море поїдемо', '2026-12-12T10:00:00Z'),
    row('v2', 'Купи хліба, будь ласка', '2026-12-12T11:00:00Z'),
  ])
  const r = await searchVoice(CHAT, ME, 'МОРЕ', undefined, d)
  assertEquals(r.results.length, 1)
  const hit = r.results[0]
  assertEquals(hit.id, 'v1')
  assertEquals(hit.snippet.slice(hit.hits[0][0], hit.hits[0][1]), 'море')
  assertEquals(hit.text, 'Привіт! Давай завтра на море поїдемо')
  assertEquals(hit.sender_name, 'Оля Коваль')
  assertEquals(hit.count, 1)
  assertEquals(r.scanned, 2)
})

Deno.test('результати — від найновішого повідомлення, limit обрізає', async () => {
  const { d } = deps([
    row('old', 'море один', '2026-12-01T10:00:00Z'),
    row('new', 'море два', '2026-12-12T10:00:00Z'),
    row('mid', 'море три', '2026-12-05T10:00:00Z'),
  ])
  assertEquals((await searchVoice(CHAT, ME, 'море', undefined, d)).results.map((x) => x.id), ['new', 'mid', 'old'])
  assertEquals((await searchVoice(CHAT, ME, 'море', 2, d)).results.map((x) => x.id), ['new', 'mid'])
})

Deno.test('не показує прострочені (таймер), закриті капсули й чужі чати', async () => {
  const { d } = deps([
    row('ok', 'море', '2026-12-12T10:00:00Z', { expires_at: '2026-12-13T00:00:00Z' }),
    row('expired', 'море', '2026-12-12T09:00:00Z', { expires_at: '2026-12-12T11:00:00Z' }),
    row('capsule', 'море', '2026-12-12T08:00:00Z', { unlock_at: '2027-01-01T00:00:00Z' }),
    row('opened', 'море', '2026-12-12T07:00:00Z', { unlock_at: '2026-12-01T00:00:00Z' }),
    row('other', 'море', '2026-12-12T06:00:00Z', { chat_id: '22222222-2222-2222-2222-222222222222' }),
    { message_id: 'orphan', text: enc('море'), messages: null },
  ])
  assertEquals((await searchVoice(CHAT, ME, 'море', undefined, d)).results.map((x) => x.id), ['ok', 'opened'])
})

Deno.test('передає «очищено для мене» в запит до бази', async () => {
  const { d, calls } = deps([], { cleared_at: '2026-12-10T00:00:00Z', type: 'group' })
  await searchVoice(CHAT, ME, 'море', undefined, d)
  assertEquals(calls.transcripts, [[CHAT, '2026-12-10T00:00:00Z', 2000]])
})

Deno.test('не учасник — 403; задовгий запит — 400', async () => {
  const { d } = deps([])
  const e = await assertRejects(() => searchVoice(CHAT, OLA, 'море', undefined, d), HttpError)
  assertEquals(e.status, 403)
  const e2 = await assertRejects(() => searchVoice(CHAT, ME, 'х'.repeat(101), undefined, d), HttpError)
  assertEquals(e2.status, 400)
})

Deno.test('секретний чат і запит коротший за 2 символи — порожньо, нічого не розшифровуємо', async () => {
  const { d, calls } = deps([row('v1', 'море', '2026-12-12T10:00:00Z')], { cleared_at: null, type: 'secret' })
  assertEquals(await searchVoice(CHAT, ME, 'море', undefined, d), { results: [], scanned: 0 })
  const short = deps([row('v1', 'море', '2026-12-12T10:00:00Z')])
  assertEquals(await searchVoice(CHAT, ME, ' м ', undefined, short.d), { results: [], scanned: 0 })
  assertEquals(calls.decrypted + short.calls.decrypted, 0)
  assertEquals(calls.transcripts.length + short.calls.transcripts.length, 0)
})

Deno.test('ім\'я автора без прізвища і автор без імені', async () => {
  const { d } = deps([
    row('a', 'море', '2026-12-12T10:00:00Z', { sender_id: ME, users: { first_name: enc('Вільям'), last_name: null } }),
    row('b', 'море', '2026-12-12T09:00:00Z', { sender_id: 'cccccccc-cccc-cccc-cccc-cccccccccccc', users: null }),
  ])
  const r = await searchVoice(CHAT, ME, 'море', undefined, d)
  assertEquals(r.results.map((x) => x.sender_name), ['Вільям', null])
})

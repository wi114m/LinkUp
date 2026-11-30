// presence — онлайн-статус і "друкує...". Усі дії вимагають сесію; "я" — користувач сесії.
// Ключі в user_status / typing_status — HMAC-хеш email.
//
//   heartbeat   {}
//   offline     {}
//   is-online   { email }                 → { online, lastSeen }
//   status      { emails[] }              → { statuses: { [email]: boolean } }
//   typing      { partnerEmail }          (я друкую партнеру)
//   is-typing   { senderEmail }           → { typing }  (чи друкує senderEmail мені)

import { db, hashEmail, presenceVisible, privateContactIds, required, serveActions } from '../_shared/common.ts'

/** Хто з власників цих хешів email ховає свій онлайн від мене. */
async function hiddenHashes(hashes: string[], viewerId: string): Promise<Set<string>> {
  const { data } = await db().from('users').select('id, email_hash, last_seen_privacy')
    .in('email_hash', hashes).neq('last_seen_privacy', 'everybody')
  const rows = data ?? []
  if (!rows.length) return new Set()
  const contacts = rows.some((r) => r.last_seen_privacy === 'contacts') ? await privateContactIds(viewerId) : new Set<string>()
  return new Set(rows.filter((r) => !presenceVisible(r, viewerId, contacts)).map((r) => r.email_hash))
}

const ONLINE_WINDOW_MS = 45_000
const TYPING_WINDOW_MS = 4_000

const isFresh = (ts: string | null | undefined, windowMs: number) =>
  !!ts && Date.now() - new Date(ts).getTime() < windowMs

serveActions('presence', {
  async heartbeat(_body, ctx) {
    const { error } = await db().from('user_status')
      .upsert({ email: ctx.emailHash, last_seen: new Date().toISOString() }, { onConflict: 'email' })
    if (error) throw new Error(error.message)
    return { success: true }
  },

  async offline(_body, ctx) {
    const { error } = await db().from('user_status')
      .update({ last_seen: new Date(Date.now() - 3_600_000).toISOString() })
      .eq('email', ctx.emailHash)
    if (error) throw new Error(error.message)
    return { success: true }
  },

  async 'is-online'(body, ctx) {
    required(body, 'email')
    const hash = await hashEmail(String(body.email))
    if ((await hiddenHashes([hash], ctx.userId)).has(hash)) return { online: false, lastSeen: null, hidden: true }
    const { data } = await db().from('user_status').select('last_seen')
      .eq('email', hash).maybeSingle()
    return { online: isFresh(data?.last_seen, ONLINE_WINDOW_MS), lastSeen: data?.last_seen ?? null }
  },

  async status(body, ctx) {
    const emails: string[] = Array.isArray(body.emails)
      ? body.emails.filter((e: unknown): e is string => typeof e === 'string').slice(0, 200)
      : []
    if (!emails.length) return { statuses: {} }
    const hashes = await Promise.all(emails.map(hashEmail))
    const { data, error } = await db().from('user_status').select('email, last_seen').in('email', hashes)
    if (error) throw new Error(error.message)
    const hidden = await hiddenHashes(hashes, ctx.userId)
    const byHash = new Map((data ?? []).filter((r) => !hidden.has(r.email)).map((r) => [r.email, r.last_seen]))
    const statuses: Record<string, boolean> = {}
    emails.forEach((e, i) => { statuses[e] = isFresh(byHash.get(hashes[i]), ONLINE_WINDOW_MS) })
    return { statuses }
  },

  async typing(body, ctx) {
    required(body, 'partnerEmail')
    const { error } = await db().from('typing_status').upsert({
      sender_email: ctx.emailHash,
      receiver_email: await hashEmail(String(body.partnerEmail)),
      last_typed_at: new Date().toISOString(),
    }, { onConflict: 'sender_email' })
    if (error) throw new Error(error.message)
    return { success: true }
  },

  async 'is-typing'(body, ctx) {
    required(body, 'senderEmail')
    const { data } = await db().from('typing_status').select('receiver_email, last_typed_at')
      .eq('sender_email', await hashEmail(String(body.senderEmail))).maybeSingle()
    return { typing: !!data && data.receiver_email === ctx.emailHash && isFresh(data.last_typed_at, TYPING_WINDOW_MS) }
  },
})

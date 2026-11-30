// Спільна логіка дзвінків: використовується функціями `calls` і `messages` (вхідний дзвінок у unread).

import { db, decryptUser, encryptMessage } from './common.ts'

/** Скільки дзвонить вхідний виклик, перш ніж стати пропущеним. */
export const RING_TIMEOUT_MS = 45_000
/** Якщо учасник активного дзвінка мовчить довше — вважаємо, що він відпав (закрив програму, зник інтернет). */
export const STALE_MS = 30_000

export const LIVE = ['ringing', 'active']

export type CallRow = {
  id: string
  chat_id: string
  caller_id: string
  callee_id: string
  kind: 'audio' | 'video'
  status: string
  offer_sdp: string | null
  answer_sdp: string | null
  created_at: string
  answered_at: string | null
  ended_at: string | null
  ended_by: string | null
  caller_seen_at: string | null
  callee_seen_at: string | null
  message_id: string | null
}

/**
 * Завершує дзвінок, якщо він ще в одному зі станів `from`, і пише в чат повідомлення-історію
 * «CALL:вид|статус|секунди» від імені того, хто дзвонив. Повертає оновлений рядок або null,
 * якщо дзвінок уже завершив хтось інший (гонка — повідомлення не дублюється).
 */
export async function finalizeCall(id: string, status: string, byUserId: string | null, from: string[] = LIVE): Promise<CallRow | null> {
  const endedAt = new Date().toISOString()
  const { data } = await db().from('call_sessions')
    .update({ status, ended_at: endedAt, ended_by: byUserId })
    .eq('id', id).in('status', from).select('*')
  const c = (data?.[0] ?? null) as CallRow | null
  if (!c) return null

  const answered = !!c.answered_at
  const seconds = answered ? Math.max(0, Math.round((Date.parse(endedAt) - Date.parse(c.answered_at!)) / 1000)) : 0
  // У чаті «failed» після розмови — це звичайний завершений дзвінок
  const shown = status === 'failed' && answered ? 'ended' : status
  // Відповіли/відхилили — співрозмовник і так бачив дзвінок, тож не «непрочитане»
  const seen = answered || status === 'declined'

  const { data: msg } = await db().from('messages').insert({
    chat_id: c.chat_id,
    sender_id: c.caller_id,
    content: await encryptMessage(`CALL:${c.kind}|${shown}|${seconds}`),
    is_read: seen,
  }).select('id').single()
  if (msg?.id) await db().from('call_sessions').update({ message_id: msg.id }).eq('id', c.id)
  if (seen) {
    await db().from('chat_participants').update({ last_read_at: new Date().toISOString() })
      .eq('chat_id', c.chat_id).eq('user_id', c.callee_id)
  }
  return { ...c, message_id: msg?.id ?? null }
}

/** Закриває «завислі» дзвінки: недзвонені вчасно — пропущені, мовчазні активні — завершені. */
export async function expireStale(c: CallRow): Promise<CallRow> {
  const now = Date.now()
  if (c.status === 'ringing') {
    const callerQuiet = c.caller_seen_at && now - Date.parse(c.caller_seen_at) > STALE_MS
    if (now - Date.parse(c.created_at) > RING_TIMEOUT_MS + 5_000 || callerQuiet) {
      return (await finalizeCall(c.id, callerQuiet ? 'canceled' : 'missed', null, ['ringing'])) ?? await reload(c.id)
    }
  } else if (c.status === 'active') {
    const a = c.caller_seen_at ? Date.parse(c.caller_seen_at) : 0
    const b = c.callee_seen_at ? Date.parse(c.callee_seen_at) : 0
    if (now - Math.min(a, b) > STALE_MS) {
      return (await finalizeCall(c.id, 'failed', null, ['active'])) ?? await reload(c.id)
    }
  }
  return c
}

export async function reload(id: string): Promise<CallRow> {
  const { data } = await db().from('call_sessions').select('*').eq('id', id).single()
  return data as CallRow
}

/** Живі дзвінки користувача (уже після очищення завислих). */
export async function liveCallsOf(userId: string): Promise<CallRow[]> {
  const { data } = await db().from('call_sessions').select('*')
    .or(`caller_id.eq.${userId},callee_id.eq.${userId}`).in('status', LIVE)
  const out: CallRow[] = []
  for (const row of (data ?? []) as CallRow[]) {
    const c = await expireStale(row)
    if (LIVE.includes(c.status)) out.push(c)
  }
  return out
}

/** Вхідний дзвінок, що зараз дзвонить користувачу (для опитування unread). */
export async function incomingCallFor(userId: string) {
  const since = new Date(Date.now() - RING_TIMEOUT_MS).toISOString()
  const { data } = await db().from('call_sessions')
    .select('id, chat_id, caller_id, kind, created_at, caller_seen_at, users!caller_id(email, first_name, last_name, avatar_url, aura_color)')
    .eq('callee_id', userId).eq('status', 'ringing').gt('created_at', since)
    .order('created_at', { ascending: false }).limit(1)
  const c: any = data?.[0]
  if (!c) return null
  if (c.caller_seen_at && Date.now() - Date.parse(c.caller_seen_at) > STALE_MS) return null
  const [first, last, email] = await Promise.all([
    decryptUser(c.users?.first_name), decryptUser(c.users?.last_name), decryptUser(c.users?.email),
  ])
  return {
    callId: c.id,
    chatId: c.chat_id,
    callerId: c.caller_id,
    callerName: [first, last].filter(Boolean).join(' ') || null,
    callerEmail: email,
    callerAvatar: c.users?.avatar_url ?? null,
    callerAura: c.users?.aura_color ?? null,
    kind: c.kind,
    createdAt: c.created_at,
  }
}

// ───────────────────────── ICE (STUN/TURN) ─────────────────────────

const STUN_ONLY = [{ urls: ['stun:stun.cloudflare.com:3478', 'stun:stun.l.google.com:19302'] }]
let iceCache: { servers: unknown[]; until: number } | null = null

/**
 * STUN/TURN-сервери для клієнта. Якщо задано CF_TURN_KEY_ID і CF_TURN_API_TOKEN —
 * короткоживучі облікові дані Cloudflare TURN (кешуються на інстанс), інакше лише STUN.
 */
export async function iceServers(): Promise<unknown[]> {
  if (iceCache && iceCache.until > Date.now()) return iceCache.servers
  const keyId = Deno.env.get('CF_TURN_KEY_ID')
  const token = Deno.env.get('CF_TURN_API_TOKEN')
  if (!keyId || !token) return STUN_ONLY
  try {
    const r = await fetch(`https://rtc.live.cloudflare.com/v1/turn/keys/${keyId}/credentials/generate-ice-servers`, {
      method: 'POST',
      headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'application/json' },
      body: JSON.stringify({ ttl: 6 * 3600 }),
    })
    if (!r.ok) {
      console.error('[calls:ice] Cloudflare TURN', r.status, (await r.text()).slice(0, 200))
      return STUN_ONLY
    }
    const j = await r.json()
    const list: any[] = Array.isArray(j.iceServers) ? j.iceServers : j.iceServers ? [j.iceServers] : []
    const servers = list.map((s) => ({
      urls: (Array.isArray(s.urls) ? s.urls : [s.urls]).filter((u: string) => typeof u === 'string' && !/:53(\?|$)/.test(u)),
      ...(s.username ? { username: s.username, credential: s.credential } : {}),
    })).filter((s) => s.urls.length)
    if (!servers.length) return STUN_ONLY
    iceCache = { servers, until: Date.now() + 3 * 3600_000 }
    return servers
  } catch (e) {
    console.error('[calls:ice]', (e as Error).message)
    return STUN_ONLY
  }
}

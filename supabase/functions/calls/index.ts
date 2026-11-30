// calls — сигналізація дзвінків 1:1 (голос/відео). Медіа йде через WebRTC напряму або через TURN.
// SDP передається цілим (без trickle ICE): клієнт чекає завершення збору кандидатів і шле опис одним шматком.
//
//   ice     {}                              → { iceServers[] }            (STUN + Cloudflare TURN, якщо налаштовано)
//   start   { chatId, kind, offer }         → { callId, status: 'ringing' | 'busy' }
//   get     { callId }                      → { callId, chatId, kind, status, offer?, callerId, calleeId }
//   answer  { callId, answer }              → { status }                  (лише той, кому дзвонять)
//   poll    { callId }                      → { status, answer?, answeredAt? }   (заодно — «я ще тут»)
//   end     { callId, reason? }             → { status }                  reason: hangup | decline | timeout | failed
//
// Вхідні дзвінки клієнт дізнається з messages/unread (поле incomingCall) — без окремого опитування.
// Після завершення в чат пишеться повідомлення «CALL:вид|статус|секунди» від імені того, хто дзвонив.

import { db, HttpError, requireParticipant, requireUuid, serveActions } from '../_shared/common.ts'
import { CallRow, expireStale, finalizeCall, iceServers, LIVE, liveCallsOf, reload } from '../_shared/calls.ts'

const MAX_SDP = 40_000

function cleanSdp(raw: unknown, name: string): string {
  const s = typeof raw === 'string' ? raw : ''
  if (!s.startsWith('v=0') || s.length > MAX_SDP) throw new HttpError(400, `${name} invalid`)
  return s
}

async function loadCall(body: Record<string, any>, userId: string): Promise<CallRow> {
  requireUuid(body, 'callId')
  const { data } = await db().from('call_sessions').select('*').eq('id', body.callId).maybeSingle()
  const c = data as CallRow | null
  if (!c || (c.caller_id !== userId && c.callee_id !== userId)) throw new HttpError(404, 'CALL_NOT_FOUND')
  return c
}

serveActions('calls', {
  async ice() {
    return { iceServers: await iceServers() }
  },

  async start(body, ctx) {
    requireUuid(body, 'chatId')
    const kind = body.kind === 'video' ? 'video' : 'audio'
    const offer = cleanSdp(body.offer, 'offer')
    await requireParticipant(body.chatId, ctx.userId)

    const { data: chat } = await db().from('chats').select('type').eq('id', body.chatId).maybeSingle()
    if (chat?.type !== 'private') throw new HttpError(400, 'CALLS_PRIVATE_ONLY')
    const { data: other } = await db().from('chat_participants').select('user_id')
      .eq('chat_id', body.chatId).neq('user_id', ctx.userId).limit(1)
    const calleeId = other?.[0]?.user_id
    if (!calleeId) throw new HttpError(400, 'NO_PARTNER')

    const { data: blocks } = await db().from('user_blocks').select('id')
      .or(`and(blocker_id.eq.${calleeId},blocked_id.eq.${ctx.userId}),and(blocker_id.eq.${ctx.userId},blocked_id.eq.${calleeId})`)
      .limit(1)
    if (blocks?.length) throw new HttpError(403, 'BLOCKED')
    // "Хто може мені дзвонити": nobody — дзвінок не починається
    const { data: pv } = await db().from('users').select('privacy').eq('id', calleeId).maybeSingle()
    if ((pv as any)?.privacy?.calls === 'nobody') throw new HttpError(403, 'PRIVACY_CALLS')

    // Мої старі «живі» дзвінки — залишки після збою; новий дзвінок їх закриває
    for (const c of await liveCallsOf(ctx.userId)) {
      const st = c.status !== 'ringing' ? 'failed' : c.caller_id === ctx.userId ? 'canceled' : 'declined'
      await finalizeCall(c.id, st, ctx.userId)
    }

    const busy = (await liveCallsOf(calleeId)).length > 0
    const now = new Date().toISOString()
    const { data: row, error } = await db().from('call_sessions').insert({
      chat_id: body.chatId,
      caller_id: ctx.userId,
      callee_id: calleeId,
      kind,
      status: 'ringing',
      offer_sdp: busy ? null : offer,
      caller_seen_at: now,
    }).select('id').single()
    if (error) throw new Error(error.message)

    if (busy) {
      await finalizeCall(row.id, 'busy', null, ['ringing'])
      return { callId: row.id, status: 'busy' }
    }
    return { callId: row.id, status: 'ringing' }
  },

  async get(body, ctx) {
    const c = await expireStale(await loadCall(body, ctx.userId))
    return {
      callId: c.id,
      chatId: c.chat_id,
      kind: c.kind,
      status: c.status,
      callerId: c.caller_id,
      calleeId: c.callee_id,
      offer: c.callee_id === ctx.userId && c.status === 'ringing' ? c.offer_sdp : null,
    }
  },

  async answer(body, ctx) {
    const c = await loadCall(body, ctx.userId)
    if (c.callee_id !== ctx.userId) throw new HttpError(403, 'Only the callee can answer')
    const answer = cleanSdp(body.answer, 'answer')
    const now = new Date().toISOString()
    const { data } = await db().from('call_sessions')
      .update({ status: 'active', answer_sdp: answer, answered_at: now, callee_seen_at: now })
      .eq('id', c.id).eq('status', 'ringing').select('status')
    if (!data?.length) return { status: (await reload(c.id)).status }
    return { status: 'active' }
  },

  async poll(body, ctx) {
    let c = await loadCall(body, ctx.userId)
    const iAmCaller = c.caller_id === ctx.userId
    if (LIVE.includes(c.status)) {
      const seen = new Date().toISOString()
      await db().from('call_sessions').update(iAmCaller ? { caller_seen_at: seen } : { callee_seen_at: seen }).eq('id', c.id)
      if (iAmCaller) c.caller_seen_at = seen
      else c.callee_seen_at = seen
      c = await expireStale(c)
    }
    return {
      status: c.status,
      answer: iAmCaller && c.status === 'active' ? c.answer_sdp : null,
      answeredAt: c.answered_at,
    }
  },

  async end(body, ctx) {
    const c = await loadCall(body, ctx.userId)
    const reason = String(body.reason ?? 'hangup')
    let status: string
    if (c.status === 'ringing') {
      if (c.caller_id === ctx.userId) status = reason === 'timeout' ? 'missed' : 'canceled'
      else status = 'declined'
    } else if (c.status === 'active') {
      status = reason === 'failed' ? 'failed' : 'ended'
    } else {
      return { status: c.status }
    }
    const done = await finalizeCall(c.id, status, ctx.userId, [c.status])
    return { status: done ? done.status : (await reload(c.id)).status }
  },
})

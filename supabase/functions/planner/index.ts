// planner — нагадування з повідомлень і відкладене надсилання. Користувач — із сесії.
//
//   remind            { chatId?, messageId?, text?, remindAt }   → { id, remindAt }
//                     messageId — нагадати про повідомлення (текст береться з нього, якщо text не задано)
//   reminders         {}                                         → { reminders[] }   (майбутні, найближчі першими)
//   reminder-cancel   { id }
//
//   schedule          { chatId, content, sendAt, replyToMessageId? } → { id, sendAt }
//   scheduled         { chatId }                                 → { scheduled[] }  (мої ще не надіслані в цьому чаті)
//   scheduled-cancel  { id }
//   scheduled-now     { id }                                     (надіслати негайно)
//
// Самі нагадування «спрацьовують» у messages/sync (поле reminders), а відкладені повідомлення
// надсилає SQL-функція flush_scheduled (pg_cron щохвилини + кожна синхронізація).

import {
  db, decryptMessage, encryptMessage, HttpError, requireParticipant, requireUuid, serveActions,
} from '../_shared/common.ts'
import { flushScheduled } from '../_shared/planner.ts'

const MAX_AHEAD_MS = 366 * 86_400_000
const MAX_CONTENT = 20_000
const MAX_PENDING = 200

function parseWhen(raw: unknown, name: string): Date {
  const d = new Date(String(raw ?? ''))
  if (isNaN(d.getTime())) throw new HttpError(400, `${name} invalid`)
  if (d.getTime() > Date.now() + MAX_AHEAD_MS) throw new HttpError(400, `${name} too far`)
  return d
}

/** Ті самі права, що й на звичайне надсилання (канал — лише адміни, приватний — не заблокований). */
async function assertCanPost(chatId: string, userId: string) {
  await requireParticipant(chatId, userId)
  const { data: chat } = await db().from('chats').select('type').eq('id', chatId).maybeSingle()
  if (chat?.type === 'channel') {
    const { data: me } = await db().from('chat_participants').select('role')
      .eq('chat_id', chatId).eq('user_id', userId).maybeSingle()
    if (me?.role !== 'owner' && me?.role !== 'admin') throw new HttpError(403, 'Only channel admins can post')
  }
  if (chat?.type === 'private') {
    const { data: others } = await db().from('chat_participants').select('user_id')
      .eq('chat_id', chatId).neq('user_id', userId)
    const ids = (others ?? []).map((o: any) => o.user_id)
    if (ids.length) {
      const { data: blocks } = await db().from('user_blocks').select('id')
        .in('blocker_id', ids).eq('blocked_id', userId).limit(1)
      if (blocks?.length) throw new HttpError(403, 'You are blocked by this user')
    }
  }
}

serveActions('planner', {
  // ───────────── нагадування ─────────────

  async remind(body, ctx) {
    const when = parseWhen(body.remindAt, 'remindAt')
    let chatId: string | null = null
    let messageId: string | null = null
    let text = typeof body.text === 'string' ? body.text.trim().slice(0, 500) : ''

    if (body.messageId) {
      requireUuid(body, 'messageId')
      const { data: m } = await db().from('messages').select('id, chat_id, content').eq('id', body.messageId).maybeSingle()
      if (!m) throw new HttpError(404, 'Message not found')
      await requireParticipant(m.chat_id, ctx.userId)
      chatId = m.chat_id
      messageId = m.id
      if (!text) text = (await decryptMessage(m.content)).slice(0, 500)
    } else if (body.chatId) {
      requireUuid(body, 'chatId')
      await requireParticipant(body.chatId, ctx.userId)
      chatId = body.chatId
    }
    if (!text && !messageId) throw new HttpError(400, 'text or messageId required')

    const { count } = await db().from('reminders').select('id', { count: 'exact', head: true })
      .eq('user_id', ctx.userId).is('fired_at', null)
    if ((count ?? 0) >= MAX_PENDING) throw new HttpError(429, 'TOO_MANY_REMINDERS')

    const { data, error } = await db().from('reminders').insert({
      user_id: ctx.userId,
      chat_id: chatId,
      message_id: messageId,
      text_enc: text ? await encryptMessage(text) : null,
      remind_at: when.toISOString(),
    }).select('id, remind_at').single()
    if (error) throw new Error(error.message)
    return { id: data.id, remindAt: data.remind_at }
  },

  async reminders(_body, ctx) {
    const { data, error } = await db().from('reminders')
      .select('id, chat_id, message_id, text_enc, remind_at')
      .eq('user_id', ctx.userId).is('fired_at', null)
      .order('remind_at', { ascending: true }).limit(MAX_PENDING)
    if (error) throw new Error(error.message)
    const reminders = await Promise.all((data ?? []).map(async (r: any) => ({
      id: r.id,
      chatId: r.chat_id,
      messageId: r.message_id,
      text: r.text_enc ? await decryptMessage(r.text_enc) : '',
      remindAt: r.remind_at,
    })))
    return { reminders }
  },

  async 'reminder-cancel'(body, ctx) {
    requireUuid(body, 'id')
    await db().from('reminders').delete().eq('id', body.id).eq('user_id', ctx.userId)
    return { success: true }
  },

  // ───────────── відкладені повідомлення ─────────────

  async schedule(body, ctx) {
    requireUuid(body, 'chatId')
    const content = String(body.content ?? '')
    if (!content.trim()) throw new HttpError(400, 'content required')
    if (content.length > MAX_CONTENT) throw new HttpError(413, 'Message too long')
    const when = parseWhen(body.sendAt, 'sendAt')
    await assertCanPost(body.chatId, ctx.userId)

    const { count } = await db().from('scheduled_messages').select('id', { count: 'exact', head: true })
      .eq('sender_id', ctx.userId).is('sent_at', null)
    if ((count ?? 0) >= MAX_PENDING) throw new HttpError(429, 'TOO_MANY_SCHEDULED')

    let replyTo: string | null = null
    if (body.replyToMessageId) {
      requireUuid(body, 'replyToMessageId')
      const { data: r } = await db().from('messages').select('id').eq('id', body.replyToMessageId).eq('chat_id', body.chatId).maybeSingle()
      replyTo = r ? r.id : null
    }

    const { data, error } = await db().from('scheduled_messages').insert({
      chat_id: body.chatId,
      sender_id: ctx.userId,
      content: await encryptMessage(content),
      reply_to_message_id: replyTo,
      send_at: when.toISOString(),
    }).select('id, send_at').single()
    if (error) throw new Error(error.message)
    if (when.getTime() <= Date.now()) await flushScheduled()
    return { id: data.id, sendAt: data.send_at }
  },

  async scheduled(body, ctx) {
    requireUuid(body, 'chatId')
    await requireParticipant(body.chatId, ctx.userId)
    await flushScheduled()
    const { data, error } = await db().from('scheduled_messages')
      .select('id, content, send_at, reply_to_message_id')
      .eq('chat_id', body.chatId).eq('sender_id', ctx.userId).is('sent_at', null)
      .order('send_at', { ascending: true })
    if (error) throw new Error(error.message)
    const scheduled = await Promise.all((data ?? []).map(async (s: any) => ({
      id: s.id,
      content: await decryptMessage(s.content),
      sendAt: s.send_at,
      replyToMessageId: s.reply_to_message_id,
    })))
    return { scheduled }
  },

  async 'scheduled-cancel'(body, ctx) {
    requireUuid(body, 'id')
    await db().from('scheduled_messages').delete().eq('id', body.id).eq('sender_id', ctx.userId).is('sent_at', null)
    return { success: true }
  },

  async 'scheduled-now'(body, ctx) {
    requireUuid(body, 'id')
    const { data } = await db().from('scheduled_messages').update({ send_at: new Date().toISOString() })
      .eq('id', body.id).eq('sender_id', ctx.userId).is('sent_at', null).select('id')
    if (!data?.length) throw new HttpError(404, 'Not found')
    await flushScheduled()
    return { success: true }
  },
})

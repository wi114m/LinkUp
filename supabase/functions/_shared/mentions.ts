// Згадки ~тег (як @username у Telegram): розбір тексту і запис у message_mentions.

import { db } from './common.ts'

const MENTION_RE = /(^|[^\p{L}\p{N}_~])~([\p{L}\p{N}_.\-]{2,32})/gu

/** Теги з тексту (нижній регістр, без дублікатів). «~void.» → «void.» і «void». */
export function extractTags(text: string): string[] {
  const out = new Set<string>()
  if (!text || text.startsWith('E2E:')) return []
  for (const m of text.matchAll(MENTION_RE)) {
    const t = m[2].toLowerCase()
    out.add(t)
    const trimmed = t.replace(/[.\-]+$/, '')
    if (trimmed.length >= 2) out.add(trimmed)
  }
  return [...out].slice(0, 50)
}

/**
 * Записати, кого згадали в повідомленні: учасників чату за ~тегом і автора повідомлення, на яке відповіли.
 * replace — для редагування (старі згадки цього повідомлення видаляються).
 */
export async function recordMentions(opts: {
  messageId: string; chatId: string; senderId: string; text: string; replyToMessageId?: string | null; replace?: boolean
}): Promise<string[]> {
  const { messageId, chatId, senderId, text, replyToMessageId, replace } = opts
  try {
    if (replace) await db().from('message_mentions').delete().eq('message_id', messageId)
    const rows = new Map<string, 'tag' | 'reply'>()

    const tags = extractTags(text)
    if (tags.length) {
      const { data } = await db().from('chat_participants')
        .select('user_id, users!inner(link_tag)')
        .eq('chat_id', chatId).in('users.link_tag', tags)
      for (const p of (data ?? []) as any[]) if (p.user_id !== senderId) rows.set(p.user_id, 'tag')
    }
    if (replyToMessageId) {
      const { data: r } = await db().from('messages').select('sender_id').eq('id', replyToMessageId).maybeSingle()
      if (r?.sender_id && r.sender_id !== senderId && !rows.has(r.sender_id)) rows.set(r.sender_id, 'reply')
    }
    if (!rows.size) return []
    const { error } = await db().from('message_mentions').upsert(
      [...rows].map(([user_id, kind]) => ({ message_id: messageId, chat_id: chatId, user_id, kind })),
      { onConflict: 'message_id,user_id', ignoreDuplicates: true })
    if (error) console.error('[mentions]', error.message)
    return [...rows.keys()]
  } catch (e) {
    console.error('[mentions]', (e as Error).message)
    return []
  }
}

/** Які з повідомлень згадують користувача: Set(message_id). */
export async function mentionedMessageIds(userId: string, messageIds: string[]): Promise<Set<string>> {
  if (!messageIds.length) return new Set()
  const { data } = await db().from('message_mentions').select('message_id')
    .eq('user_id', userId).in('message_id', messageIds.slice(0, 1000))
  return new Set((data ?? []).map((r: any) => r.message_id))
}

/** Непрочитані згадки в кожному чаті (новіші за «прочитано до»). */
export async function unreadMentionCounts(userId: string, readAt: Map<string, number>): Promise<Map<string, number>> {
  const out = new Map<string, number>()
  const chatIds = [...readAt.keys()]
  if (!chatIds.length) return out
  const oldest = new Date(Math.min(...chatIds.map((c) => readAt.get(c) ?? 0))).toISOString()
  const { data } = await db().from('message_mentions').select('chat_id, created_at')
    .eq('user_id', userId).in('chat_id', chatIds).gt('created_at', oldest).limit(2000)
  for (const r of (data ?? []) as any[]) {
    if (Date.parse(r.created_at) > (readAt.get(r.chat_id) ?? 0)) out.set(r.chat_id, (out.get(r.chat_id) ?? 0) + 1)
  }
  return out
}

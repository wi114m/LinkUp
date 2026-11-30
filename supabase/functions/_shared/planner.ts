// Нагадування та відкладені повідомлення: спільне для функцій `planner` і `messages` (синхронізація).

import { db, decryptMessage } from './common.ts'

/** Надіслати відкладені повідомлення, чий час настав (безпечно викликати часто й паралельно). */
export async function flushScheduled(): Promise<void> {
  const { error } = await db().rpc('flush_scheduled')
  if (error) console.error('[planner:flush]', error.message)
}

/**
 * Нагадування, що «спрацювали» для користувача: позначає їх як показані й повертає один раз
 * (тож на іншому пристрої те саме нагадування вдруге не вискочить).
 */
export async function takeDueReminders(userId: string) {
  const { data, error } = await db().from('reminders')
    .update({ fired_at: new Date().toISOString() })
    .eq('user_id', userId).is('fired_at', null).lte('remind_at', new Date().toISOString())
    .select('id, chat_id, message_id, text_enc, remind_at')
  if (error) {
    console.error('[planner:due]', error.message)
    return []
  }
  return await Promise.all((data ?? []).map(async (r: any) => ({
    id: r.id,
    chatId: r.chat_id,
    messageId: r.message_id,
    text: r.text_enc ? await decryptMessage(r.text_enc) : '',
    remindAt: r.remind_at,
  })))
}

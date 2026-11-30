// broadcasts — системні сповіщення (читання). Створення/видалення — в admin-actions.
//
//   list         {}   → { broadcasts[] }
//   has-unread   {}   → { hasUnread }
//   mark-read    {}

import { db, serveActions } from '../_shared/common.ts'

serveActions('broadcasts', {
  async list() {
    const { data, error } = await db().from('system_broadcasts')
      .select('id, title, content, type, created_at')
      .order('created_at', { ascending: false }).limit(100)
    if (error) throw new Error(error.message)
    return { broadcasts: data ?? [] }
  },

  async 'has-unread'(_body, ctx) {
    const { data: user } = await db().from('users').select('last_read_broadcasts_at').eq('id', ctx.userId).maybeSingle()
    const since = user?.last_read_broadcasts_at ?? '2000-01-01T00:00:00Z'
    const { count, error } = await db().from('system_broadcasts')
      .select('id', { count: 'exact', head: true }).gt('created_at', since)
    if (error) throw new Error(error.message)
    return { hasUnread: (count ?? 0) > 0 }
  },

  async 'mark-read'(_body, ctx) {
    const { error } = await db().from('users')
      .update({ last_read_broadcasts_at: new Date().toISOString() }).eq('id', ctx.userId)
    if (error) throw new Error(error.message)
    return { success: true }
  },
})

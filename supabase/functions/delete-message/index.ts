// Заглушка для функцій, які замінено новими (етап 2 безпеки).
// Деплоїться під старими іменами: login, register, verify-code, claim-qr, update-session-token,
// check-email, get-sidebar, get-messages, send-message, edit-message, delete-message,
// get-users, create-private-chat, mark-read, get-upload-signature.
// Код старих версій збережено в backup/supabase-2026-10-22/functions/.

import { serveGone } from '../_shared/common.ts'

serveGone('auth / messages / chat-actions / user-profile / upload')

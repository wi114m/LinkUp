# Боти LinkUp

Бот — звичайний акаунт (`users.is_bot = true`) без можливості входу. Створюється в застосунку:
**Налаштування → Мої боти**. Програмувати можна двома способами, разом або окремо:

1. **Конструктор** (без коду) — привітання на `/start`, відповіді на команди й ключові слова,
   відповідь «інакше». Підстановки: `{name}`, `{tag}`, `{bot}`. Виконує сервер.
   Поки код бота на зв'язку (є webhook або `getUpdates` викликали за останні 90 с), конструктор мовчить —
   працює як автовідповідач, коли код вимкнено.
2. **Bot API** (свій код) — HTTP з токеном, події через `getUpdates` (довге опитування) або webhook.

## Bot API

`POST https://xaamrjtilqulkgnyearz.supabase.co/functions/v1/bot-api/<method>`
Заголовок `Authorization: Bot <token>` (або `X-Bot-Token`). JSON-тіло, відповідь `{ "ok": true, "result": … }`
або `{ "ok": false, "error_code": 4xx, "description": "…" }`.

| Метод | Параметри | Результат |
|---|---|---|
| getMe | — | `{ id, first_name, tag, is_bot, privacy }` |
| getUpdates | `offset`, `limit ≤ 100`, `timeout ≤ 25` | масив подій; `offset = останній update_id + 1` підтверджує попередні |
| sendMessage | `chat_id`, `text ≤ 4096`, `reply_to_message_id?`, `reply_markup?` | `{ message_id, chat_id }` |
| editMessageText | `message_id`, `text` | `true` (лише свої) |
| editMessageReplyMarkup | `message_id`, `reply_markup` | `true` — змінити/прибрати кнопки |
| deleteMessage | `message_id` | `true` (лише свої) |
| answerCallbackQuery | `callback_query_id`, `text?`, `show_alert?` | `true` — підказка після натискання |
| getChat | `chat_id` | `{ id, type, title, description, members_count }` |
| setMyCommands / getMyCommands | `commands: [{command, description}]` | меню «/» у застосунку |
| setWebhook | `url` (https), `secret_token?` | `true`; секрет приходить у `X-LinkUp-Bot-Secret` |
| deleteWebhook | `drop_pending_updates?` | `true` |
| getWebhookInfo | — | `{ url, pending_update_count, last_error_message, … }` |

Подія:

```json
{ "update_id": 42, "message": {
  "message_id": "uuid", "date": 1762850000,
  "chat": { "id": "uuid", "type": "private|group|channel", "title": null },
  "from": { "id": "uuid", "is_bot": false, "first_name": "Оля", "last_name": null, "tag": "olya" },
  "text": "/start", "photo_url": null, "reply_to_message_id": null, "reply_to_bot": false } }
```

## Кнопки

`reply_markup = { "inline_keyboard": [[{ "text": "Так", "callback_data": "yes" }, { "text": "Сайт", "url": "https://…" }]] }`
(до 8 рядів × 8 кнопок, ≤ 64 усього; текст ≤ 64, `callback_data` ≤ 64 байти, посилання лише https).
Натискання приходить подією
`{ "update_id": 43, "callback_query": { "id": "uuid", "from": {…}, "data": "yes", "message": { "message_id": "uuid", "chat": {…} } } }`.
Відповідь `answerCallbackQuery` протягом 3 с показується користувачу підказкою (або вікном, `show_alert: true`).

У конструкторі кнопки пишуться текстом: рядок — ряд кнопок, кнопки через `|`, `Текст -> /команда`,
`Текст -> слово` або `Текст -> https://…`. Кілька варіантів відповіді — через рядок `---`.
Змінні: `{name}`, `{tag}`, `{bot}`, `{args}`, `{text}`, `{date}`, `{time}`. Ключові слова: «містить», «дорівнює», «починається з».

## Безпека

- Токен `<botId>:<секрет>` показується один раз; у базі лише sha256. Новий токен одразу скасовує старий.
- Вхід під ботом неможливий (заглушки пошти/пароля, `email_hash = 'bot:<id>'`).
- Бот отримує лише нові повідомлення з чатів, де він учасник; у групах у режимі приватності — тільки
  `/команди`, `~згадки` бота й відповіді на його повідомлення. Секретні чати, повідомлення інших ботів і пошта
  користувачів недоступні. Писати першим (у чат, де його немає) бот не може; заблокований користувачем — теж.
- Ліміти: 600 викликів API/хв, 60 повідомлень/хв, 20 на один чат/хв; до 20 ботів на власника.
- Webhook: лише `https`, порт 443/8443, без логіна в URL, тільки публічні адреси (перевірка DNS перед
  кожною доставкою), таймаут 5 с, без переходів за редиректами, до 10 спроб.
- Таблиці `bots`, `bot_updates`, `bot_rate` закриті RLS; доступ лише через функції з service role.
- Події зберігаються 24 години.

## Деплой

```
# у SQL Editor: migrations/20261111120000_bots.sql, потім migrations/20261111150000_bots_buttons.sql
supabase functions deploy bots
supabase functions deploy bot-api --no-verify-jwt
```

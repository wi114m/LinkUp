# LinkUp — архітектура клієнта

Десктопний клієнт на JavaFX 17 (Java 23, модуль `edu.linkup`). Сервер — Supabase:
Postgres + Edge Functions (`supabase/functions`). Клієнт **не** ходить у таблиці напряму:
усе йде через Edge Functions (`utils/EdgeFunctionClient`, `utils/SupabaseService`) із сесійним
токеном у заголовку `x-session-token`. RLS увімкнено на всіх таблицях, права `anon` знято.

## Шари

| Шар | Пакет | Що там |
|---|---|---|
| Вхід | `edu.linkup` | `App`, `Launcher` — запуск, вибір першого екрана |
| Екрани (Controller) | `edu.linkup.controller` | FXML-контролери вікон. `MainController` — корінь головного екрана |
| Модулі екрана чату | `edu.linkup.controller.chat` | Самодостатні частини головного екрана (див. нижче) |
| Модель | `edu.linkup.model` | `ChatHead`, `Message`, `User`, `StickerPack` … — дані без логіки UI |
| Сервіси й утиліти | `edu.linkup.utils` | Мережа (`SupabaseService`, `StickerService`, `MediaUploader`, `MediaRestore`), тема (`ThemeManager`), анімації (`Motion`), кеші |
| Дзвінки | `edu.linkup.call` | WebRTC |
| Вигляд | `resources/edu/linkup` | FXML, CSS (`styles/ios.css` — стиль iOS 18 поверх старих стилів), мовні файли `bundles/` |

### Правила

- **Мережа — не в потоці JavaFX.** Сервісні методи блокуючі; викликати у фоновому потоці,
  результат повертати через `Platform.runLater`.
- **Модуль екрана не бачить `MainController`.** Кожен модуль у `controller/chat` оголошує
  вузький інтерфейс `Host` — рівно те, що йому потрібно від екрана (відкритий чат, стрічка,
  модальне вікно…). `MainController` реалізує його анонімним класом. Так модуль можна читати
  й змінювати, не тримаючи в голові 16 тисяч рядків.
- **Модуль вигляду не знає стану.** `EmptyChatView` будує вузол за готовою `Model`; що показати,
  вирішує контролер.
- **Анімації — через `Motion`.** Тривалості `T_PRESS…T_SLOW`, криві `EASE_*`/`SPRING`.
  Нову анімацію того самого вузла спершу зупиняти (`Motion.playExclusive` або власне поле),
  інакше дві анімації «змагаються» і елемент смикається.
- **Кольори — токени.** `ThemeManager` задає `-fx-accent`, `-fx-text-*`, `-fx-ios-fill` тощо;
  у CSS і коді — лише токени, без захардкоджених кольорів.
- **Коментарі** — українською, пояснюють *чому*, а не *що*. Javadoc на публічних методах і класах.

## Модулі `controller/chat`

| Клас | Відповідає за |
|---|---|
| `EmptyChatView` | Стан «повідомлень ще немає» (аватар, ім'я, підказки, привітання) |
| `StickerDrawer` | Висувна панель стікерів над полем вводу (обгортка над `utils.StickerPanel`) |
| `MediaSender` | Вікно надсилання фото/відео (підпис, стиснення) і саме надсилання з прев'ю й «Повторити» |
| `MessageRenderer` | Рядок повідомлення: бульбашка за типом вмісту (текст, фото, відео, WEBP, стікер, файл…), автор, цитата, час і галочки, поява; склеювання альбомів |
| `MediaViewer` | Повноекранний перегляд фото й відео: «hero»-анімація з місця в чаті, Esc / клік по фону / свайп вниз |
| `SignInAlerts` | Сповіщення «Новий вхід в акаунт» (як Apple ID) з кнопкою «Це не я — завершити сеанс» |
| `SearchJump` | Перехід до результату пошуку: знайти рядок повідомлення в стрічці й розгорнути розшифровку голосового (прокрутку й спалах робить `MainController`) |
| `ChatSearchResults` | Пошук у відкритому чаті: випадний список під шапкою (автор, дата, фрагмент із підсвіченим словом), ↑/↓/Enter/Esc. Текст — локально серед завантажених (так працюють і секретні чати), голосові — на сервері за розшифровками. Клік — перейти й розгорнути розшифровку |

## Рефакторинг `MainController` — план етапів

Мета — розібрати `MainController` (≈16,3 тис. рядків) на модулі за тим самим шаблоном
(`Host` + модуль), щоб у ньому лишились FXML-поля, збирання модулів і маршрутизація подій.
Кожен етап: винести → зібрати → перевірити в застосунку → резервна копія в `backup/`.

| Етап | Модуль | Що переїжджає | Стан |
|---|---|---|---|
| 1 | `EmptyChatView`, `StickerDrawer`, `MediaSender` | порожній чат, стікери, надсилання медіа | ✅ готово |
| 2 | `MessageRenderer` | побудова бульбашки за типом вмісту, медіа й підписи, файл, час і статус, поява, альбоми. Через `Host` поки лишились: картки контакту й дзвінка, плеєри, реакції, клавіатури ботів, меню | ✅ готово |
| 3 | `ChatTimeline` | відкриття чату, історія, кеш, поллер, вставка за часом, прокрутка й «followBottom» | заплановано |
| 4 | `SecretChatFeature`, `FocusMode`, `VoiceMessages`, `StreakTotem` | окремі фічі, кожна ≈400 рядків у кінці файла | заплановано |
| 5 | `Sidebar`, `ChatSearch` | список чатів, відсікання невидимих рядків, пошук і рекомендації | заплановано |
| 6 | `SettingsPanel`, `NewsPanel`, `ProfilePeek`, `CreateMenu` | поп-апи шапки з морфінг-анімаціями | заплановано |
| 7 | — | прибрати мертвий код і дублікати, звести поля в групи, `MainController` ≤ 3 тис. рядків | заплановано |

Резервні копії: перед рефакторингом — `backup/pre-refactor-2026-11-23/` (+ `.zip`),
після етапу 1 — `backup/stage1-done-2026-11-23/`.

## Сервер

- Міграції — `supabase/migrations`. Прямий доступ до БД обмежено списком IP (Network Restrictions),
  тому `supabase db push` з неавторизованої мережі не працює; міграцію застосовують у SQL Editor
  дашборду (в одній транзакції `begin; … commit;`).
- Edge Functions деплояться CLI: `supabase functions deploy <name> --project-ref xaamrjtilqulkgnyearz`.
- Стікери: таблиці `sticker_packs`, `stickers`, `user_sticker_packs`, `recent_stickers`
  (міграція `20261123100000_sticker_packs.sql`), функція `stickers`.
- Пошук у голосових: `voice → search { chatId, query }`. Розшифровки (`voice_transcripts`) зашифровані
  AES-GCM із випадковим IV, тож SQL по них не шукає: функція розшифровує транскрипти лише цього чату
  (до 2000 найсвіжіших) і шукає в пам'яті, з тими самими правилами видимості, що `messages → list`
  (учасник, `cleared_at`, видалені, таймер, закриті капсули; секретні чати — ні). Знаходяться лише голосові,
  які вже хтось розшифрував. Нормалізація запиту (`_shared/search.ts`) повторена в `utils.SearchText` —
  змінювати обидві разом.

## Безпека

- **Ключі на пристрої — DPAPI** (`utils.OsKeystore`, через FFM API). Сесія: `~/.linkup/session.dpapi`
  (старі `session.enc`/`session.salt` мігруються й видаляються). Ключ сховища секретних чатів
  (`SecretVault`) — у Preferences як `vaultKeyDp`, теж під DPAPI. Інший користувач Windows чи копія
  файлів на інший ПК їх не розшифрує.
- **Ліміти на коди з пошти** (`auth_rate_limits`, RPC `auth_rate_hit`/`auth_rate_hits`, міграція
  `20261123140000_auth_security.sql`): відправка — 60 с між кодами, 5/год і 10/добу на адресу, 30/год на IP;
  перевірка — 60/год на IP, після 10 невірних кодів за добу адресу блоковано до кінця доби.
- **Перець для PIN/пароля/кодів**: хеш v2 = PBKDF2(HMAC(`AUTH_PEPPER`, секрет)); старі хеші
  перехешовуються при успішному вході. **`AUTH_PEPPER` (секрет Edge Functions) не можна змінювати
  чи втрачати** — інакше всі v2-хеші стануть недійсними.
- **Сповіщення про входи**: `createSession` пише рядок у `security_events` (`login`/`register`/`qr`);
  клієнт читає `auth → security-events` раз на 90 с.
- **E2E-медіа в секретних чатах** (`utils.SecureMedia`): файл шифрується на пристрої AES-256-GCM
  власним ключем, у сховище — лише `.bin`; формат `"LUE1" ‖ IV12 ‖ шифротекст+тег`, AAD = `"LUE1"`.
  Ключ — у фрагменті URL у вже зашифрованому повідомленні: `<url>#lk=<base64url>`. Завантаження —
  лише з нашого сховища (`…/storage/v1/object/public/media/linkup/`), до 20 МБ (ліміт сервера для
  `application/octet-stream`). У запит `restore` фрагмент із ключем не потрапляє.
- **Сховище медіа** (десктоп, як і Android): Supabase Storage, публічний бакет `media`,
  `{SUPABASE_URL}/storage/v1/object/public/media/linkup/<папка>/<userId>/<ім'я>`.
  `utils.MediaUploader`: `upload → presign` (`folder, mime, size[, posterFor]`) → PUT на одноразове
  посилання з `Content-Type` із відповіді (+ `apikey`, якщо посилання на сам Supabase), у повідомлення —
  `publicUrl`. Ліміти перевіряються до запиту (фото 10 МБ, GIF 5, відео 50, аудіо 10, pdf/zip 20, txt 5,
  інше 20, обкладинка 3). Обкладинка відео (`utils.VideoPoster`) — JPEG до 720 px з `posterFor`;
  прев'ю = та сама адреса з `.jpg`. Трансформацій Storage не вміє — масштабує клієнт.
  `utils.MediaRestore`: файл не відкрився (404/400) → `upload → restore`; `queued` — перевірка кожні
  15 с до 10 разів, `offline` — підказка, `missing` — більше не питаємо; не частіше ніж раз на 20 с.
  Старі адреси `res.cloudinary.com` (файли видалено) — одразу заглушка `utils.MediaPlaceholder`.
- **Вхід через Google** (`utils.GoogleSignIn`, `auth → google-config` / `google`): OAuth 2.0 + PKCE у
  системному браузері, відповідь приймає тимчасовий сервер на `127.0.0.1:<випадковий порт>` (RFC 8252).
  Code обмінює сервер (секрет клієнта «Desktop app» лише там), перевіряє `aud`/`iss`/`exp`/`email_verified`
  і видає той самий квиток, що й код з пошти — далі звичайний `login` (з хмарним паролем) або `register`.
  Та сама дія `google` приймає й `{ idToken }` від телефону (aud ∈ `GOOGLE_CLIENT_IDS`). Ліміт 60 спроб/год з IP.
  Поки секрети `GOOGLE_DESKTOP_CLIENT_ID`/`GOOGLE_DESKTOP_CLIENT_SECRET` не задані, `google-config`
  повертає `enabled:false` і кнопка на комп'ютері прихована.
- ⚠️ **Ті самі Edge Functions деплоїть і мобільний застосунок** (`LinkUpMobile/server`). Перед деплоєм
  завантажте задеплоєну версію (`supabase functions download … --use-api`) і злийте відмінності.
- **Лист із кодом** (`send-verification-email`): iOS-верстка таблицями (світла/темна тема), код у темі листа
  й у текстовій версії.

## Тести

- **Десктоп:** `cd apps/desktop && xvfb-run -a mvn test` (на Windows/macOS — просто `mvn test`). Тести з вузлами
  JavaFX (`controller/chat/*Test`) без дисплея пропускаються, решта (`utils/SearchTextTest`) працює завжди.
- **Сервер:** `deno test --no-check supabase/functions/_shared/` — нормалізація пошуку (`search_test.ts`) і дія
  `voice → search` на фейковій базі (`voice_search_test.ts`). `--no-check`, бо `_shared/common.ts` має давні
  помилки типів у новіших версіях TypeScript (Uint8Array ↔ BufferSource), до тестів вони не стосуються.

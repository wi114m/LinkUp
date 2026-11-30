-- Боти LinkUp (як у Telegram).
--
-- Бот — це звичайний рядок у users (is_bot = true), тож чати, учасники, повідомлення й пошук за ~тегом
-- працюють без змін. Увійти під ботом не можна: пошта/пароль — заглушки, email_hash = 'bot:<id>'
-- (справжній хеш пошти — hex, тож збігу не буде).
--
-- Два способи «програмувати»:
--   • конструктор (rules) — відповіді на команди й ключові слова, виконує сервер (лише підстановка тексту, без коду);
--   • Bot API (функція bot-api) — свій код через HTTP з токеном: getUpdates або webhook.
--
-- Безпека:
--   • токен показується лише раз; у базі — тільки sha256 (token_hash);
--   • бот не бачить історії: лише повідомлення, що надійшли після додавання, і лише в чатах, де він учасник;
--   • у групах (privacy = true) — лише /команди, згадки ~тегу бота й відповіді на його повідомлення;
--   • секретні чати (E2E) і повідомлення інших ботів боту не надходять;
--   • ліміт відправлення (bot_rate_hit), webhook лише https на публічну адресу (перевіряє bot-api).

ALTER TABLE public.users ADD COLUMN IF NOT EXISTS is_bot boolean NOT NULL DEFAULT false;

CREATE TABLE IF NOT EXISTS public.bots (
  id                 uuid PRIMARY KEY REFERENCES public.users(id) ON DELETE CASCADE,
  owner_id           uuid NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
  token_hash         text NOT NULL,
  token_hint         text NOT NULL,                       -- останні 4 символи токена (для розпізнавання)
  description        text,                                -- «Що вміє бот» — видно в порожньому чаті
  about              text,                                -- короткий опис у профілі
  commands           jsonb NOT NULL DEFAULT '[]'::jsonb,  -- [{ command, description }]
  rules              jsonb NOT NULL DEFAULT '{}'::jsonb,  -- конструктор: { start, fallback, commands:[{command,reply}], keywords:[{match,reply}] }
  use_builder        boolean NOT NULL DEFAULT true,
  privacy            boolean NOT NULL DEFAULT true,       -- у групах лише команди/згадки/відповіді
  enabled            boolean NOT NULL DEFAULT true,
  webhook_url        text,
  webhook_secret     text,                                -- надсилається в X-LinkUp-Bot-Secret (задає власник)
  webhook_error      text,
  webhook_error_at   timestamptz,
  last_api_at        timestamptz,
  created_at         timestamptz NOT NULL DEFAULT now(),
  updated_at         timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS bots_owner_idx ON public.bots (owner_id);

-- Черга подій для ботів (getUpdates / webhook / конструктор)
CREATE TABLE IF NOT EXISTS public.bot_updates (
  id           bigserial PRIMARY KEY,
  bot_id       uuid NOT NULL REFERENCES public.bots(id) ON DELETE CASCADE,
  chat_id      uuid NOT NULL REFERENCES public.chats(id) ON DELETE CASCADE,
  message_id   uuid NOT NULL REFERENCES public.messages(id) ON DELETE CASCADE,
  builder_done boolean NOT NULL DEFAULT false,
  delivered    boolean NOT NULL DEFAULT false,
  attempts     integer NOT NULL DEFAULT 0,
  lock_until   timestamptz,                               -- захоплено обробником (щоб webhook не пішов двічі)
  created_at   timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS bot_updates_pending_idx ON public.bot_updates (bot_id, id) WHERE NOT delivered;

-- Ліміти: скільки дій бот зробив за поточну хвилину
CREATE TABLE IF NOT EXISTS public.bot_rate (
  bot_id  uuid NOT NULL REFERENCES public.bots(id) ON DELETE CASCADE,
  minute  timestamptz NOT NULL,
  kind    text NOT NULL,
  count   integer NOT NULL DEFAULT 0,
  PRIMARY KEY (bot_id, minute, kind)
);

ALTER TABLE public.bots        ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.bot_updates ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.bot_rate    ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON public.bots, public.bot_updates, public.bot_rate FROM anon, authenticated;

-- Атомарно «витратити» одну дію з хвилинного ліміту. false — ліміт вичерпано.
CREATE OR REPLACE FUNCTION public.bot_rate_hit(p_bot uuid, p_kind text, p_limit integer)
RETURNS boolean
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE m timestamptz := date_trunc('minute', now()); n integer;
BEGIN
  INSERT INTO public.bot_rate (bot_id, minute, kind, count) VALUES (p_bot, m, p_kind, 0)
  ON CONFLICT (bot_id, minute, kind) DO NOTHING;
  UPDATE public.bot_rate SET count = count + 1
   WHERE bot_id = p_bot AND minute = m AND kind = p_kind AND count < p_limit
  RETURNING count INTO n;
  RETURN n IS NOT NULL;
END $$;

-- Нове повідомлення людини в чаті, де є бот → подія в чергу + «штовхнути» обробку (pg_net, без очікування)
CREATE OR REPLACE FUNCTION public.trg_messages_to_bots()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE n integer;
BEGIN
  IF NEW.sender_id IS NULL OR NEW.capsule_content IS NOT NULL THEN RETURN NULL; END IF;
  IF EXISTS (SELECT 1 FROM public.users WHERE id = NEW.sender_id AND is_bot) THEN RETURN NULL; END IF;  -- боти не бачать ботів
  IF EXISTS (SELECT 1 FROM public.chats WHERE id = NEW.chat_id AND type = 'secret') THEN RETURN NULL; END IF;

  INSERT INTO public.bot_updates (bot_id, chat_id, message_id)
  SELECT b.id, NEW.chat_id, NEW.id
    FROM public.chat_participants cp
    JOIN public.bots b ON b.id = cp.user_id AND b.enabled
   WHERE cp.chat_id = NEW.chat_id AND cp.user_id <> NEW.sender_id;
  GET DIAGNOSTICS n = ROW_COUNT;

  IF n > 0 THEN
    BEGIN
      PERFORM net.http_post(
        url := 'https://xaamrjtilqulkgnyearz.supabase.co/functions/v1/bot-api',
        body := jsonb_build_object('method', 'internal.process'),
        headers := '{"Content-Type":"application/json"}'::jsonb,
        timeout_milliseconds := 5000);
    EXCEPTION WHEN OTHERS THEN NULL;  -- не блокуємо відправлення повідомлення; підбере cron
    END;
  END IF;
  RETURN NULL;
END $$;

DROP TRIGGER IF EXISTS messages_to_bots ON public.messages;
CREATE TRIGGER messages_to_bots AFTER INSERT ON public.messages
FOR EACH ROW EXECUTE FUNCTION public.trg_messages_to_bots();

-- Запасний варіант: раз на хвилину обробити те, що не встигли, і прибрати старе
CREATE OR REPLACE FUNCTION public.bots_housekeeping()
RETURNS void
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
  DELETE FROM public.bot_updates WHERE created_at < now() - interval '24 hours';
  DELETE FROM public.bot_rate WHERE minute < now() - interval '10 minutes';
  IF EXISTS (SELECT 1 FROM public.bot_updates WHERE NOT builder_done OR (NOT delivered AND attempts < 10)) THEN
    PERFORM net.http_post(
      url := 'https://xaamrjtilqulkgnyearz.supabase.co/functions/v1/bot-api',
      body := jsonb_build_object('method', 'internal.process'),
      headers := '{"Content-Type":"application/json"}'::jsonb,
      timeout_milliseconds := 5000);
  END IF;
END $$;

DO $$
BEGIN
  PERFORM cron.unschedule(jobid) FROM cron.job WHERE jobname = 'linkup-bots';
  PERFORM cron.schedule('linkup-bots', '* * * * *', 'select public.bots_housekeeping()');
EXCEPTION WHEN OTHERS THEN
  RAISE NOTICE 'pg_cron недоступний';
END $$;

REVOKE ALL ON FUNCTION public.bot_rate_hit(uuid, text, integer), public.trg_messages_to_bots(), public.bots_housekeeping()
  FROM public, anon, authenticated;

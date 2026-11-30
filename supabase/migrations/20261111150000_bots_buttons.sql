-- Боти v2: кнопки під повідомленнями (inline-клавіатура), натискання (callback), швидша черга.
-- Застосовується ПІСЛЯ 20261111120000_bots.sql. Повторний запуск безпечний.

-- Кнопки під повідомленням бота. Окрема таблиця: функції повідомлень (messages) не змінюються,
-- застосунок підтягує кнопки окремим запитом bots.markup.
CREATE TABLE IF NOT EXISTS public.bot_markup (
  message_id  uuid PRIMARY KEY REFERENCES public.messages(id) ON DELETE CASCADE,
  chat_id     uuid NOT NULL REFERENCES public.chats(id) ON DELETE CASCADE,
  bot_id      uuid NOT NULL REFERENCES public.bots(id) ON DELETE CASCADE,
  markup      jsonb NOT NULL,                       -- [[{ text, data } | { text, url }], …]
  updated_at  timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS bot_markup_chat_idx ON public.bot_markup (chat_id, updated_at);

-- Натискання кнопок: бот отримує подію callback_query, відповідає answerCallbackQuery (підказка в застосунку)
CREATE TABLE IF NOT EXISTS public.bot_callbacks (
  id           uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  bot_id       uuid NOT NULL REFERENCES public.bots(id) ON DELETE CASCADE,
  chat_id      uuid NOT NULL REFERENCES public.chats(id) ON DELETE CASCADE,
  message_id   uuid NOT NULL REFERENCES public.messages(id) ON DELETE CASCADE,
  user_id      uuid NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
  data         text NOT NULL,
  answer       text,
  show_alert   boolean NOT NULL DEFAULT false,
  answered_at  timestamptz,
  created_at   timestamptz NOT NULL DEFAULT now()
);

ALTER TABLE public.bot_updates ADD COLUMN IF NOT EXISTS kind text NOT NULL DEFAULT 'message';
ALTER TABLE public.bot_updates ADD COLUMN IF NOT EXISTS callback_id uuid REFERENCES public.bot_callbacks(id) ON DELETE CASCADE;

-- Частковий індекс для черги обробки: швидкий пошук необроблених подій
CREATE INDEX IF NOT EXISTS bot_updates_work_idx ON public.bot_updates (id) WHERE NOT builder_done OR (NOT delivered AND attempts < 10);

ALTER TABLE public.bot_markup    ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.bot_callbacks ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON public.bot_markup, public.bot_callbacks FROM anon, authenticated;

-- Дві перевірки ліміту за один виклик (загальний і на конкретний чат)
CREATE OR REPLACE FUNCTION public.bot_rate_hit2(p_bot uuid, p_kind1 text, p_limit1 integer, p_kind2 text, p_limit2 integer)
RETURNS boolean
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
  RETURN public.bot_rate_hit(p_bot, p_kind1, p_limit1) AND public.bot_rate_hit(p_bot, p_kind2, p_limit2);
END $$;

CREATE OR REPLACE FUNCTION public.bots_housekeeping()
RETURNS void
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
  DELETE FROM public.bot_updates WHERE created_at < now() - interval '24 hours';
  DELETE FROM public.bot_callbacks WHERE created_at < now() - interval '24 hours';
  DELETE FROM public.bot_rate WHERE minute < now() - interval '10 minutes';
  IF EXISTS (SELECT 1 FROM public.bot_updates WHERE NOT builder_done OR (NOT delivered AND attempts < 10)) THEN
    PERFORM net.http_post(
      url := 'https://xaamrjtilqulkgnyearz.supabase.co/functions/v1/bot-api',
      body := jsonb_build_object('method', 'internal.process'),
      headers := '{"Content-Type":"application/json"}'::jsonb,
      timeout_milliseconds := 5000);
  END IF;
END $$;

REVOKE ALL ON FUNCTION public.bot_rate_hit2(uuid, text, integer, text, integer), public.bots_housekeeping()
  FROM public, anon, authenticated;

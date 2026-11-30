-- Демо-бот як Edge Function (supabase/functions/demo-bot): пам'ять для голосувань і нагадувань.
-- Таблиці закриті для клієнтів (RLS без політик) — пише лише сама функція (service role).

CREATE TABLE IF NOT EXISTS public.demo_bot_votes (
  message_id  uuid NOT NULL,
  user_id     uuid NOT NULL,
  option      smallint NOT NULL,
  created_at  timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (message_id, user_id)
);

CREATE TABLE IF NOT EXISTS public.demo_bot_reminders (
  id          bigserial PRIMARY KEY,
  chat_id     uuid NOT NULL,
  reply_to    uuid,
  text        text NOT NULL,
  due_at      timestamptz NOT NULL,
  sent        boolean NOT NULL DEFAULT false,
  created_at  timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS demo_bot_reminders_due_idx ON public.demo_bot_reminders (due_at) WHERE NOT sent;

ALTER TABLE public.demo_bot_votes     ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.demo_bot_reminders ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON public.demo_bot_votes, public.demo_bot_reminders FROM anon, authenticated;

-- Раз на хвилину: надіслати нагадування, час яких настав (функція сама нічого не робить, якщо їх немає)
DO $$
BEGIN
  PERFORM cron.unschedule(jobid) FROM cron.job WHERE jobname = 'demo-bot-reminders';
  PERFORM cron.schedule('demo-bot-reminders', '* * * * *', $job$
    SELECT net.http_post(
      url := 'https://xaamrjtilqulkgnyearz.supabase.co/functions/v1/demo-bot/tick',
      body := '{}'::jsonb,
      headers := '{"Content-Type":"application/json"}'::jsonb,
      timeout_milliseconds := 5000)
    WHERE EXISTS (SELECT 1 FROM public.demo_bot_reminders WHERE NOT sent AND due_at <= now())
  $job$);
EXCEPTION WHEN OTHERS THEN
  RAISE NOTICE 'pg_cron недоступний';
END $$;

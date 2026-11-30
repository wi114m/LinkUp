-- LinkUp: секретні чати з наскрізним шифруванням (E2EE) і самознищенням повідомлень.
-- Сервер зберігає лише шифротекст («E2E:…») і публічні ключі учасників; ключі розшифрування — тільки на пристроях.

-- 1. Тип чату 'secret'
ALTER TABLE public.chats DROP CONSTRAINT IF EXISTS chats_type_check;
ALTER TABLE public.chats
  ADD CONSTRAINT chats_type_check CHECK (type IN ('private', 'group', 'channel', 'notes', 'secret'));

ALTER TABLE public.chats
  ADD COLUMN IF NOT EXISTS secret_ttl   integer NOT NULL DEFAULT 0,      -- таймер самознищення, с (0 — вимкнено)
  ADD COLUMN IF NOT EXISTS secret_state text;                            -- pending | active

-- 2. Публічний ключ і пристрій кожного учасника секретного чату
ALTER TABLE public.chat_participants
  ADD COLUMN IF NOT EXISTS secret_pub    text,
  ADD COLUMN IF NOT EXISTS secret_device text;

-- 3. Самознищення: таймер фіксується при надсиланні, відлік — з моменту прочитання
ALTER TABLE public.messages
  ADD COLUMN IF NOT EXISTS ttl_seconds integer,
  ADD COLUMN IF NOT EXISTS expires_at  timestamptz;
CREATE INDEX IF NOT EXISTS messages_expires_idx ON public.messages (expires_at) WHERE expires_at IS NOT NULL;

-- 4. Видалити повідомлення, чий час вийшов
CREATE OR REPLACE FUNCTION public.purge_expired()
RETURNS integer
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE n integer;
BEGIN
  DELETE FROM public.messages WHERE expires_at IS NOT NULL AND expires_at <= now();
  GET DIAGNOSTICS n = ROW_COUNT;
  RETURN n;
END $$;
REVOKE ALL ON FUNCTION public.purge_expired() FROM public, anon, authenticated;

-- 5. Щохвилини (якщо є pg_cron); між запусками сервер чистить і під час синхронізації
DO $$
BEGIN
  PERFORM cron.unschedule(jobid) FROM cron.job WHERE jobname = 'linkup-purge-expired';
  PERFORM cron.schedule('linkup-purge-expired', '* * * * *', 'select public.purge_expired()');
EXCEPTION WHEN OTHERS THEN
  RAISE NOTICE 'pg_cron недоступний — прострочені повідомлення видаляються під час синхронізації';
END $$;

-- 6. Відлік самознищення: стартує, коли отримувач прочитав повідомлення
CREATE OR REPLACE FUNCTION public.start_expiry(p_chat uuid, p_reader uuid)
RETURNS integer
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE n integer;
BEGIN
  UPDATE public.messages
  SET expires_at = now() + make_interval(secs => ttl_seconds)
  WHERE chat_id = p_chat AND sender_id <> p_reader
    AND ttl_seconds IS NOT NULL AND ttl_seconds > 0 AND expires_at IS NULL;
  GET DIAGNOSTICS n = ROW_COUNT;
  RETURN n;
END $$;
REVOKE ALL ON FUNCTION public.start_expiry(uuid, uuid) FROM public, anon, authenticated;

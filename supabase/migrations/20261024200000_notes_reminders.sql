-- LinkUp: «Мої нотатки», нагадування з повідомлень і відкладене надсилання.

-- 1. Новий тип чату 'notes' — особистий чат лише з одним учасником (власником)
DO $$
DECLARE c record;
BEGIN
  FOR c IN
    SELECT conname FROM pg_constraint
    WHERE conrelid = 'public.chats'::regclass AND contype = 'c'
      AND pg_get_constraintdef(oid) ILIKE '%type%'
  LOOP
    EXECUTE format('ALTER TABLE public.chats DROP CONSTRAINT %I', c.conname);
  END LOOP;
END $$;

ALTER TABLE public.chats
  ADD CONSTRAINT chats_type_check CHECK (type IN ('private', 'group', 'channel', 'notes'));

-- Один чат нотаток на людину
CREATE UNIQUE INDEX IF NOT EXISTS chats_notes_owner_key ON public.chats (owner_id) WHERE type = 'notes';

-- 2. Нагадування (текст зашифрований тим самим ключем, що й повідомлення)
CREATE TABLE IF NOT EXISTS public.reminders (
  id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id     uuid NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
  chat_id     uuid REFERENCES public.chats(id) ON DELETE CASCADE,
  message_id  uuid REFERENCES public.messages(id) ON DELETE SET NULL,
  text_enc    text,
  remind_at   timestamptz NOT NULL,
  created_at  timestamptz NOT NULL DEFAULT now(),
  fired_at    timestamptz
);
CREATE INDEX IF NOT EXISTS reminders_due_idx ON public.reminders (user_id, remind_at) WHERE fired_at IS NULL;
ALTER TABLE public.reminders ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON public.reminders FROM anon, authenticated;

-- 3. Відкладені повідомлення (вміст уже зашифрований — функція лише переносить його в messages)
CREATE TABLE IF NOT EXISTS public.scheduled_messages (
  id                   uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  chat_id              uuid NOT NULL REFERENCES public.chats(id) ON DELETE CASCADE,
  sender_id            uuid NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
  content              text NOT NULL,
  reply_to_message_id  uuid REFERENCES public.messages(id) ON DELETE SET NULL,
  send_at              timestamptz NOT NULL,
  created_at           timestamptz NOT NULL DEFAULT now(),
  sent_at              timestamptz,
  message_id           uuid
);
CREATE INDEX IF NOT EXISTS scheduled_due_idx ON public.scheduled_messages (send_at) WHERE sent_at IS NULL;
CREATE INDEX IF NOT EXISTS scheduled_chat_idx ON public.scheduled_messages (chat_id, sender_id) WHERE sent_at IS NULL;
ALTER TABLE public.scheduled_messages ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON public.scheduled_messages FROM anon, authenticated;

-- 4. Надіслати все, чий час настав. Викликається з кожної синхронізації (messages/sync)
--    і, якщо доступний pg_cron, — раз на хвилину, навіть коли ніхто не онлайн.
CREATE OR REPLACE FUNCTION public.flush_scheduled()
RETURNS integer
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  r   record;
  mid uuid;
  n   integer := 0;
BEGIN
  FOR r IN
    SELECT * FROM public.scheduled_messages
    WHERE sent_at IS NULL AND send_at <= now()
    ORDER BY send_at
    LIMIT 200
    FOR UPDATE SKIP LOCKED
  LOOP
    mid := NULL;
    -- Відправник досі в чаті?
    IF EXISTS (SELECT 1 FROM public.chat_participants WHERE chat_id = r.chat_id AND user_id = r.sender_id) THEN
      INSERT INTO public.messages (chat_id, sender_id, content, reply_to_message_id)
      VALUES (r.chat_id, r.sender_id, r.content, r.reply_to_message_id)
      RETURNING id INTO mid;
    END IF;
    UPDATE public.scheduled_messages SET sent_at = now(), message_id = mid WHERE id = r.id;
    n := n + 1;
  END LOOP;
  RETURN n;
END $$;

REVOKE ALL ON FUNCTION public.flush_scheduled() FROM public, anon, authenticated;

-- 5. pg_cron (якщо можна): щохвилини надсилати відкладені, навіть без онлайн-користувачів
DO $$
BEGIN
  CREATE EXTENSION IF NOT EXISTS pg_cron;
  PERFORM cron.unschedule(jobid) FROM cron.job WHERE jobname = 'linkup-flush-scheduled';
  PERFORM cron.schedule('linkup-flush-scheduled', '* * * * *', 'select public.flush_scheduled()');
EXCEPTION WHEN OTHERS THEN
  RAISE NOTICE 'pg_cron недоступний — відкладені повідомлення надсилаються під час синхронізації';
END $$;

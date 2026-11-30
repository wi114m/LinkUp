-- Згадки через ~тег (як @username у Telegram).
-- Контент повідомлень зашифрований, тож згадки розбирає функція messages (send/edit) і записує сюди:
-- кого згадали (лише учасників чату) або кому відповіли. Звідси: значок «~» у списку чатів,
-- сповіщення навіть у вимкнених чатах, кнопка «до згадки» в чаті.

CREATE TABLE IF NOT EXISTS public.message_mentions (
  message_id uuid NOT NULL REFERENCES public.messages(id) ON DELETE CASCADE,
  chat_id    uuid NOT NULL REFERENCES public.chats(id) ON DELETE CASCADE,
  user_id    uuid NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
  kind       text NOT NULL DEFAULT 'tag' CHECK (kind IN ('tag', 'reply')),
  created_at timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (message_id, user_id)
);
CREATE INDEX IF NOT EXISTS message_mentions_user_chat_idx ON public.message_mentions (user_id, chat_id, created_at DESC);

ALTER TABLE public.message_mentions ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON public.message_mentions FROM anon, authenticated;

-- Пошук за тегом без урахування регістру (теги зберігаються в нижньому регістрі, але про всяк випадок)
CREATE INDEX IF NOT EXISTS users_link_tag_lower_idx ON public.users (lower(link_tag)) WHERE link_tag IS NOT NULL;

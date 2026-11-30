-- Групи та канали: ролі учасників, власник чату, особисті закріплення та стан прочитання,
-- публічні канали з @handle.

-- 1. Прибираємо дублікати участі (старий баг create-private-chat), щоб можна було поставити унікальний індекс
DELETE FROM public.chat_participants a
USING public.chat_participants b
WHERE a.chat_id = b.chat_id AND a.user_id = b.user_id AND a.ctid > b.ctid;

DELETE FROM public.chat_participants WHERE chat_id IS NULL OR user_id IS NULL;

CREATE UNIQUE INDEX IF NOT EXISTS chat_participants_chat_user_key
  ON public.chat_participants (chat_id, user_id);

-- 2. Нові поля учасника
ALTER TABLE public.chat_participants
  ADD COLUMN IF NOT EXISTS role text NOT NULL DEFAULT 'member',
  ADD COLUMN IF NOT EXISTS is_pinned boolean NOT NULL DEFAULT false,
  ADD COLUMN IF NOT EXISTS last_read_at timestamptz;

DO $$ BEGIN
  ALTER TABLE public.chat_participants
    ADD CONSTRAINT chat_participants_role_check CHECK (role IN ('owner', 'admin', 'member'));
EXCEPTION WHEN duplicate_object THEN NULL; END $$;

-- 3. Нові поля чату
ALTER TABLE public.chats
  ADD COLUMN IF NOT EXISTS owner_id uuid REFERENCES public.users(id) ON DELETE SET NULL,
  ADD COLUMN IF NOT EXISTS handle text,
  ADD COLUMN IF NOT EXISTS is_public boolean NOT NULL DEFAULT false;

CREATE UNIQUE INDEX IF NOT EXISTS chats_handle_key ON public.chats (lower(handle)) WHERE handle IS NOT NULL;
CREATE INDEX IF NOT EXISTS chats_public_channels_idx ON public.chats (type, is_public) WHERE type = 'channel';
CREATE INDEX IF NOT EXISTS messages_chat_created_idx ON public.messages (chat_id, created_at);

-- 4. Власник існуючих груп/каналів = перший учасник
UPDATE public.chats c
SET owner_id = first.user_id
FROM (
  SELECT DISTINCT ON (chat_id) chat_id, user_id
  FROM public.chat_participants
  ORDER BY chat_id, joined_at ASC NULLS LAST
) first
WHERE c.id = first.chat_id AND c.type IN ('group', 'channel') AND c.owner_id IS NULL;

UPDATE public.chat_participants p
SET role = 'owner'
FROM public.chats c
WHERE c.id = p.chat_id AND c.owner_id = p.user_id AND c.type IN ('group', 'channel');

-- 5. Закріплення стає особистим (раніше було одне на всіх учасників)
UPDATE public.chat_participants p
SET is_pinned = true
FROM public.chats c
WHERE c.id = p.chat_id AND COALESCE(c.is_pinned, false);

-- 6. Стан прочитання для кожного учасника: до останнього прочитаного чужого або свого повідомлення
UPDATE public.chat_participants p
SET last_read_at = GREATEST(
  (SELECT max(m.created_at) FROM public.messages m
    WHERE m.chat_id = p.chat_id AND m.sender_id <> p.user_id AND m.is_read),
  (SELECT max(m.created_at) FROM public.messages m
    WHERE m.chat_id = p.chat_id AND m.sender_id = p.user_id),
  p.joined_at
)
WHERE p.last_read_at IS NULL;

ALTER TABLE public.chat_participants ALTER COLUMN last_read_at SET DEFAULT now();
UPDATE public.chat_participants SET last_read_at = now() WHERE last_read_at IS NULL;

-- 7. Приватні чати: закріплення з таблиці учасника
CREATE OR REPLACE FUNCTION public.get_private_chats(my_user_id uuid)
 RETURNS TABLE(chat_id uuid, type text, is_pinned boolean, partner_id uuid, partner_first_name text, partner_last_name text, partner_email text, partner_avatar_url text)
 LANGUAGE sql
 SECURITY DEFINER
 SET search_path TO 'public'
AS $function$
  SELECT
    c.id AS chat_id,
    c.type,
    COALESCE(cp.is_pinned, false) AS is_pinned,
    u.id AS partner_id,
    u.first_name AS partner_first_name,
    u.last_name AS partner_last_name,
    u.email AS partner_email,
    u.avatar_url AS partner_avatar_url
  FROM chats c
  JOIN chat_participants cp ON c.id = cp.chat_id AND cp.user_id = my_user_id
  JOIN chat_participants cp2 ON c.id = cp2.chat_id AND cp2.user_id != my_user_id
  JOIN users u ON cp2.user_id = u.id
  WHERE c.type = 'private'
  AND EXISTS (SELECT 1 FROM messages m WHERE m.chat_id = c.id)
  AND NOT EXISTS (
    SELECT 1 FROM user_blocks ub
    WHERE (ub.blocker_id = my_user_id AND ub.blocked_id = u.id)
       OR (ub.blocker_id = u.id AND ub.blocked_id = my_user_id)
  )
  ORDER BY COALESCE(cp.is_pinned, false) DESC, c.created_at DESC;
$function$;

REVOKE ALL ON FUNCTION public.get_private_chats(uuid) FROM PUBLIC, anon, authenticated;

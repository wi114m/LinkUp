-- LinkUp: вогник (стрік) в особистих чатах і спільний тотем пари.
-- День зараховується, коли ОБИДВА співрозмовники надіслали хоча б одне повідомлення (день — за Києвом).
-- Вогник видно від 3 днів поспіль. Тотем вилуплюється при першому стріку 3+ і росте від спільних днів (xp).

CREATE TABLE IF NOT EXISTS public.chat_streak_days (
  chat_id uuid NOT NULL REFERENCES public.chats(id) ON DELETE CASCADE,
  day     date NOT NULL,
  user_id uuid NOT NULL,
  PRIMARY KEY (chat_id, day, user_id)
);
ALTER TABLE public.chat_streak_days ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON public.chat_streak_days FROM anon, authenticated;

CREATE TABLE IF NOT EXISTS public.chat_totems (
  chat_id    uuid PRIMARY KEY REFERENCES public.chats(id) ON DELETE CASCADE,
  species    smallint NOT NULL DEFAULT 0,
  name       text,
  hatched_at timestamptz NOT NULL DEFAULT now()
);
ALTER TABLE public.chat_totems ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON public.chat_totems FROM anon, authenticated;

CREATE OR REPLACE FUNCTION public.streak_today()
RETURNS date LANGUAGE sql STABLE AS $$ SELECT (now() AT TIME ZONE 'Europe/Kyiv')::date $$;

-- Кожне повідомлення в особистому чаті відмічає «я писав сьогодні»
CREATE OR REPLACE FUNCTION public.track_streak_day()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
  IF NEW.sender_id IS NOT NULL AND EXISTS (SELECT 1 FROM public.chats c WHERE c.id = NEW.chat_id AND c.type = 'private') THEN
    INSERT INTO public.chat_streak_days (chat_id, day, user_id)
    VALUES (NEW.chat_id, (COALESCE(NEW.created_at, now()) AT TIME ZONE 'Europe/Kyiv')::date, NEW.sender_id)
    ON CONFLICT DO NOTHING;
  END IF;
  RETURN NEW;
END $$;

DROP TRIGGER IF EXISTS messages_track_streak ON public.messages;
CREATE TRIGGER messages_track_streak AFTER INSERT ON public.messages
  FOR EACH ROW EXECUTE FUNCTION public.track_streak_day();

-- Історія: щоб у друзів, які вже листуються щодня, вогник з'явився одразу
INSERT INTO public.chat_streak_days (chat_id, day, user_id)
SELECT DISTINCT m.chat_id, (m.created_at AT TIME ZONE 'Europe/Kyiv')::date, m.sender_id
FROM public.messages m
JOIN public.chats c ON c.id = m.chat_id AND c.type = 'private'
WHERE m.sender_id IS NOT NULL AND m.created_at > now() - interval '400 days'
ON CONFLICT DO NOTHING;

-- Стрік, рекорд і спільні дні для набору чатів (з погляду p_user)
CREATE OR REPLACE FUNCTION public.streak_info(p_chats uuid[], p_user uuid)
RETURNS TABLE (chat_id uuid, streak int, best int, xp int, today_me boolean, today_other boolean, species smallint, totem_name text, hatched boolean)
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
  WITH md AS (
    SELECT d.chat_id, d.day FROM public.chat_streak_days d
    WHERE d.chat_id = ANY(p_chats)
    GROUP BY d.chat_id, d.day HAVING count(DISTINCT d.user_id) >= 2
  ), isl AS (
    SELECT md.chat_id, md.day, md.day - (row_number() OVER (PARTITION BY md.chat_id ORDER BY md.day))::int AS g FROM md
  ), grp AS (
    SELECT isl.chat_id, isl.g, max(isl.day) AS last_day, count(*)::int AS len FROM isl GROUP BY isl.chat_id, isl.g
  ), cur AS (
    SELECT grp.chat_id, max(grp.len) AS len FROM grp WHERE grp.last_day >= public.streak_today() - 1 GROUP BY grp.chat_id
  ), bst AS (
    SELECT grp.chat_id, max(grp.len) AS best FROM grp GROUP BY grp.chat_id
  ), x AS (
    SELECT md.chat_id, count(*)::int AS xp FROM md GROUP BY md.chat_id
  ), td AS (
    SELECT d.chat_id, bool_or(d.user_id = p_user) AS me, bool_or(d.user_id <> p_user) AS other
    FROM public.chat_streak_days d
    WHERE d.chat_id = ANY(p_chats) AND d.day = public.streak_today()
    GROUP BY d.chat_id
  )
  SELECT c.id, COALESCE(cur.len, 0), COALESCE(bst.best, 0), COALESCE(x.xp, 0),
         COALESCE(td.me, false), COALESCE(td.other, false), t.species, t.name, t.chat_id IS NOT NULL
  FROM unnest(p_chats) AS c(id)
  LEFT JOIN cur ON cur.chat_id = c.id
  LEFT JOIN bst ON bst.chat_id = c.id
  LEFT JOIN x ON x.chat_id = c.id
  LEFT JOIN td ON td.chat_id = c.id
  LEFT JOIN public.chat_totems t ON t.chat_id = c.id
$$;
REVOKE ALL ON FUNCTION public.streak_info(uuid[], uuid) FROM public, anon, authenticated;
REVOKE ALL ON FUNCTION public.track_streak_day() FROM public, anon, authenticated;

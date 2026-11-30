-- LinkUp: Premium поки не продається — усі його можливості доступні всім безкоштовно.
-- Сервер визначає Premium через premium_until() → is_premium() / limit_for() (ліміти "premium" з plan_limits)
-- і через users.premium_until (оформлення профілю, GIF-аватари тощо). Тож достатньо, щоб premium_until
-- для будь-кого був 'infinity'. Підписки й оплати в таблицях не чіпаємо.

CREATE OR REPLACE FUNCTION public.premium_until(p_user uuid)
RETURNS timestamptz
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
  SELECT 'infinity'::timestamptz
$$;

-- Наявні користувачі — Premium назавжди; нові — одразу при реєстрації
UPDATE public.users SET premium_until = 'infinity' WHERE premium_until IS DISTINCT FROM 'infinity';
ALTER TABLE public.users ALTER COLUMN premium_until SET DEFAULT 'infinity';

REVOKE ALL ON FUNCTION public.premium_until(uuid) FROM public, anon, authenticated;

-- Повернути платний Premium пізніше:
--   1) знову виконати CREATE OR REPLACE FUNCTION public.premium_until(...) з міграції 20261026100000_premium_foundation.sql;
--   2) ALTER TABLE public.users ALTER COLUMN premium_until DROP DEFAULT;
--   3) UPDATE public.users u SET premium_until = public.premium_until(u.id);

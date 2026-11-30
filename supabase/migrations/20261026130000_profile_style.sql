-- Кастомізація профілю (Premium).
--  users.profile_style — оформлення профілю (JSON, валідує функція user-profile:update-style):
--    { nameGradient: ["#hex","#hex"], nameFont, frame, bannerEffect, emojiStatus, accent, links: [{title,url}] }
--  users.premium_until — денормалізована дата кінця Premium (для швидких перевірок у списках/профілях).
--    Оновлюється тригером із subscriptions; 'infinity' — назавжди; NULL — немає.
--    Premium діє, якщо premium_until > now().

ALTER TABLE public.users ADD COLUMN IF NOT EXISTS profile_style jsonb;
ALTER TABLE public.users ADD COLUMN IF NOT EXISTS premium_until timestamptz;

CREATE OR REPLACE FUNCTION public.refresh_premium_until(p_user uuid)
RETURNS void
LANGUAGE sql
SECURITY DEFINER
SET search_path = public
AS $$
  UPDATE public.users SET premium_until = public.premium_until(p_user) WHERE id = p_user;
  -- учасники сімейного плану цього користувача
  UPDATE public.users u SET premium_until = public.premium_until(u.id)
   WHERE u.id IN (SELECT s.user_id FROM public.subscriptions s WHERE s.family_owner = p_user);
$$;

CREATE OR REPLACE FUNCTION public.trg_subscriptions_premium()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
  IF TG_OP IN ('UPDATE', 'DELETE') THEN PERFORM public.refresh_premium_until(OLD.user_id); END IF;
  IF TG_OP IN ('INSERT', 'UPDATE') AND (TG_OP = 'INSERT' OR NEW.user_id IS DISTINCT FROM OLD.user_id) THEN
    PERFORM public.refresh_premium_until(NEW.user_id);
  END IF;
  RETURN NULL;
END $$;

DROP TRIGGER IF EXISTS subscriptions_premium ON public.subscriptions;
CREATE TRIGGER subscriptions_premium
AFTER INSERT OR UPDATE OR DELETE ON public.subscriptions
FOR EACH ROW EXECUTE FUNCTION public.trg_subscriptions_premium();

-- Заповнити для вже наявних підписок
UPDATE public.users u SET premium_until = public.premium_until(u.id)
 WHERE EXISTS (SELECT 1 FROM public.subscriptions s WHERE s.user_id = u.id);

REVOKE ALL ON FUNCTION public.refresh_premium_until(uuid), public.trg_subscriptions_premium() FROM public, anon, authenticated;

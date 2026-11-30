-- LinkUp Premium v2: нові ліміти, пробний період — раз на акаунт (і на пошту), подарунки, сім'я, «Засновник».
-- Безпечно запускати повторно.

-- 1. Ліміти за новими тарифами ──────────────────────────────────────────────
--    Файли: 7 ГБ у Free, 15 ГБ у Premium. Розпізнавання голосових і ліміт довжини голосового прибрано.
UPDATE public.plan_limits SET free = 7168, premium = 15360, description = 'Максимальний розмір файлу, МБ' WHERE key = 'file_mb';
DELETE FROM public.plan_limits WHERE key IN ('stt_month', 'voice_minutes');
DELETE FROM public.usage_monthly WHERE key IN ('stt_month', 'voice_minutes');

-- 2. Пробний період — один раз ───────────────────────────────────────────────
--    Прив'язка до хешу пошти: видалити акаунт і зареєструватись знову з тією ж поштою не допоможе.
CREATE TABLE IF NOT EXISTS public.trial_claims (
  email_hash text PRIMARY KEY,
  user_id    uuid REFERENCES public.users(id) ON DELETE SET NULL,
  claimed_at timestamptz NOT NULL DEFAULT now()
);
ALTER TABLE public.trial_claims ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON public.trial_claims FROM anon, authenticated;

-- ті, хто вже брав пробний, — теж «використали»
INSERT INTO public.trial_claims (email_hash, user_id, claimed_at)
SELECT DISTINCT ON (u.email_hash) u.email_hash, s.user_id, s.created_at
FROM public.subscriptions s JOIN public.users u ON u.id = s.user_id
WHERE s.plan = 'trial' AND u.email_hash IS NOT NULL
ORDER BY u.email_hash, s.created_at
ON CONFLICT (email_hash) DO NOTHING;

-- Атомарно: «заявка» на пробний + сама підписка. false — вже використано.
CREATE OR REPLACE FUNCTION public.claim_trial(p_user uuid, p_email_hash text, p_days integer)
RETURNS boolean
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
  IF EXISTS (SELECT 1 FROM public.subscriptions WHERE user_id = p_user AND plan = 'trial') THEN
    RETURN false;
  END IF;
  INSERT INTO public.trial_claims (email_hash, user_id) VALUES (p_email_hash, p_user)
  ON CONFLICT (email_hash) DO NOTHING;
  IF NOT FOUND THEN RETURN false; END IF;
  INSERT INTO public.subscriptions (user_id, plan, status, provider, current_period_end)
  VALUES (p_user, 'trial', 'trial', 'manual', now() + make_interval(days => p_days));
  RETURN true;
END $$;
REVOKE ALL ON FUNCTION public.claim_trial(uuid, text, integer) FROM public, anon, authenticated;

-- 3. Подарунки: окремі тарифи gift (1 / 3 / 12 міс.) уже вміщаються в plan = 'gift'.
--    Для журналу — кому подаровано.
ALTER TABLE public.payments ADD COLUMN IF NOT EXISTS recipient_id uuid REFERENCES public.users(id) ON DELETE SET NULL;
ALTER TABLE public.payments ADD COLUMN IF NOT EXISTS plan text;

-- 4. Сімейний план: місця учасників — рядки subscriptions з family_owner = власник.
--    Кінець їхнього Premium = кінець плану власника (оновлюється при кожній оплаті власника).
CREATE UNIQUE INDEX IF NOT EXISTS subscriptions_family_member_idx
  ON public.subscriptions (family_owner, user_id) WHERE family_owner IS NOT NULL AND status = 'active';

-- 5. «Засновник» — лише 1000 місць
CREATE OR REPLACE FUNCTION public.founders_sold()
RETURNS integer
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
  SELECT count(*)::integer FROM public.subscriptions WHERE plan = 'founder' AND status IN ('active', 'canceled', 'past_due')
$$;
REVOKE ALL ON FUNCTION public.founders_sold() FROM public, anon, authenticated;

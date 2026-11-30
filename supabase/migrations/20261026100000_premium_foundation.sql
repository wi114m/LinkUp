-- LinkUp Premium — фундамент підписки.
-- Таблиці: subscriptions (історія підписок), payments (журнал оплат), usage_monthly (лічильники лімітів Free),
-- plan_limits (ліміти Free/Premium, змінюються без деплою).
-- Функції: is_premium, premium_until, limit_for, usage_inc, expire_subscriptions (+ pg_cron щогодини).
-- Доступ лише через Edge Functions (service role): RLS увімкнено, anon/authenticated — без прав.

-- 1. Підписки ─────────────────────────────────────────────────────────────
CREATE TABLE IF NOT EXISTS public.subscriptions (
  id                   uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id              uuid NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
  plan                 text NOT NULL CHECK (plan IN ('monthly', 'yearly', 'student', 'family', 'founder', 'gift', 'trial', 'admin')),
  status               text NOT NULL CHECK (status IN ('trial', 'active', 'past_due', 'canceled', 'expired')),
  started_at           timestamptz NOT NULL DEFAULT now(),
  current_period_end   timestamptz,                       -- NULL = назавжди («Засновник»)
  cancel_at_period_end boolean NOT NULL DEFAULT false,    -- скасовано, але діє до кінця оплаченого періоду
  provider             text CHECK (provider IN ('liqpay', 'wayforpay', 'mono', 'manual', 'gift')),
  provider_ref         text,                              -- order_id / id підписки у провайдера
  family_owner         uuid REFERENCES public.users(id) ON DELETE CASCADE,  -- місце в сімейному плані: чий план
  gifted_by            uuid REFERENCES public.users(id) ON DELETE SET NULL,
  note                 text,
  created_at           timestamptz NOT NULL DEFAULT now(),
  updated_at           timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS subscriptions_user_idx ON public.subscriptions (user_id, status);
CREATE INDEX IF NOT EXISTS subscriptions_end_idx ON public.subscriptions (current_period_end) WHERE status IN ('trial', 'active', 'past_due', 'canceled');
CREATE INDEX IF NOT EXISTS subscriptions_family_idx ON public.subscriptions (family_owner) WHERE family_owner IS NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS subscriptions_provider_ref_idx ON public.subscriptions (provider, provider_ref) WHERE provider_ref IS NOT NULL;

-- 2. Оплати (кожне списання, повернення, відмова — з вебхуків провайдера) ───
CREATE TABLE IF NOT EXISTS public.payments (
  id                  uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id             uuid REFERENCES public.users(id) ON DELETE SET NULL,
  subscription_id     uuid REFERENCES public.subscriptions(id) ON DELETE SET NULL,
  amount              numeric(10, 2) NOT NULL,
  currency            text NOT NULL DEFAULT 'UAH',
  status              text NOT NULL CHECK (status IN ('pending', 'success', 'failure', 'refund', 'reversed')),
  provider            text NOT NULL,
  provider_payment_id text NOT NULL,
  raw                 jsonb,                               -- відповідь провайдера (без даних картки)
  created_at          timestamptz NOT NULL DEFAULT now(),
  UNIQUE (provider, provider_payment_id)                   -- повторний вебхук не дублює оплату
);
CREATE INDEX IF NOT EXISTS payments_user_idx ON public.payments (user_id, created_at DESC);

-- 3. Ліміти планів (−1 = без обмежень) ─────────────────────────────────────
CREATE TABLE IF NOT EXISTS public.plan_limits (
  key         text PRIMARY KEY,
  free        integer NOT NULL,
  premium     integer NOT NULL,
  description text
);
INSERT INTO public.plan_limits (key, free, premium, description) VALUES
  ('file_mb',               100, 2048, 'Максимальний розмір файлу, МБ'),
  ('stt_month',              20,   -1, 'Розпізнавань голосових на місяць'),
  ('voice_minutes',           5,   30, 'Максимальна довжина голосового, хв'),
  ('reminders_active',       10,   -1, 'Активних нагадувань'),
  ('scheduled_pending',       5,   -1, 'Відкладених повідомлень у черзі'),
  ('pinned_chats',            5,   15, 'Закріплених чатів'),
  ('streak_freezes_month',    1,    4, 'Заморозок ланцюжка на місяць'),
  ('streak_restores_week',    0,    1, 'Відновлень розірваного ланцюжка на тиждень')
ON CONFLICT (key) DO NOTHING;

-- 4. Лічильники використання за місяць ────────────────────────────────────
CREATE TABLE IF NOT EXISTS public.usage_monthly (
  user_id uuid NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
  month   date NOT NULL,          -- перше число місяця (за Києвом)
  key     text NOT NULL,
  count   integer NOT NULL DEFAULT 0,
  PRIMARY KEY (user_id, month, key)
);

-- 5. Хто зараз Premium ────────────────────────────────────────────────────
-- Діє: trial/active до кінця періоду; past_due — ще 3 дні «пільги» на повторне списання;
-- canceled — до кінця вже оплаченого періоду. Місце в сімейному плані діє, поки діє план власника.
CREATE OR REPLACE FUNCTION public.premium_until(p_user uuid)
RETURNS timestamptz
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
  WITH own AS (
    SELECT s.current_period_end AS until, s.status, s.family_owner
    FROM public.subscriptions s
    WHERE s.user_id = p_user AND s.status IN ('trial', 'active', 'past_due', 'canceled')
  ), valid AS (
    SELECT CASE
             WHEN o.until IS NULL THEN 'infinity'::timestamptz
             WHEN o.status = 'past_due' THEN o.until + interval '3 days'
             ELSE o.until
           END AS until,
           o.family_owner
    FROM own o
  )
  SELECT max(CASE
               WHEN v.family_owner IS NULL THEN v.until
               ELSE least(v.until, (SELECT max(CASE WHEN so.current_period_end IS NULL THEN 'infinity'::timestamptz
                                                    WHEN so.status = 'past_due' THEN so.current_period_end + interval '3 days'
                                                    ELSE so.current_period_end END)
                                    FROM public.subscriptions so
                                    WHERE so.user_id = v.family_owner AND so.plan = 'family' AND so.family_owner IS NULL
                                      AND so.status IN ('trial', 'active', 'past_due', 'canceled')))
             END)
  FROM valid v
$$;

CREATE OR REPLACE FUNCTION public.is_premium(p_user uuid)
RETURNS boolean
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
  SELECT coalesce(public.premium_until(p_user) > now(), false)
$$;

-- 6. Ліміт для користувача з урахуванням плану ─────────────────────────────
CREATE OR REPLACE FUNCTION public.limit_for(p_user uuid, p_key text)
RETURNS integer
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
  SELECT CASE WHEN public.is_premium(p_user) THEN l.premium ELSE l.free END
  FROM public.plan_limits l WHERE l.key = p_key
$$;

-- 7. Атомарно «витратити» одиницю ліміту за місяць.
-- Повертає скільки використано після інкременту, або -1, якщо ліміт уже вичерпано (лічильник не змінюється).
CREATE OR REPLACE FUNCTION public.usage_inc(p_user uuid, p_key text)
RETURNS integer
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  lim integer := public.limit_for(p_user, p_key);
  m   date := date_trunc('month', now() AT TIME ZONE 'Europe/Kyiv')::date;
  n   integer;
BEGIN
  IF lim IS NULL THEN RAISE EXCEPTION 'Unknown limit %', p_key; END IF;
  INSERT INTO public.usage_monthly (user_id, month, key, count) VALUES (p_user, m, p_key, 0)
  ON CONFLICT (user_id, month, key) DO NOTHING;
  UPDATE public.usage_monthly
     SET count = count + 1
   WHERE user_id = p_user AND month = m AND key = p_key AND (lim < 0 OR count < lim)
  RETURNING count INTO n;
  RETURN coalesce(n, -1);
END $$;

-- Скільки використано цього місяця (для екрана підписки)
CREATE OR REPLACE FUNCTION public.usage_get(p_user uuid, p_key text)
RETURNS integer
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
  SELECT coalesce((SELECT count FROM public.usage_monthly
                   WHERE user_id = p_user AND key = p_key
                     AND month = date_trunc('month', now() AT TIME ZONE 'Europe/Kyiv')::date), 0)
$$;

-- 8. Прострочені підписки → expired (pg_cron щогодини) ─────────────────────
CREATE OR REPLACE FUNCTION public.expire_subscriptions()
RETURNS integer
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE n integer;
BEGIN
  UPDATE public.subscriptions
     SET status = 'expired', updated_at = now()
   WHERE current_period_end IS NOT NULL
     AND status IN ('trial', 'active', 'canceled', 'past_due')
     AND current_period_end + CASE WHEN status = 'past_due' THEN interval '3 days' ELSE interval '0' END < now();
  GET DIAGNOSTICS n = ROW_COUNT;
  RETURN n;
END $$;

DO $$
BEGIN
  PERFORM cron.unschedule(jobid) FROM cron.job WHERE jobname = 'linkup-expire-subscriptions';
  PERFORM cron.schedule('linkup-expire-subscriptions', '7 * * * *', 'select public.expire_subscriptions()');
EXCEPTION WHEN OTHERS THEN
  RAISE NOTICE 'pg_cron недоступний — статуси оновлюватимуться функцією billing';
END $$;

-- 9. Безпека: лише сервер ──────────────────────────────────────────────────
ALTER TABLE public.subscriptions ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.payments      ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.plan_limits   ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.usage_monthly ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON public.subscriptions, public.payments, public.plan_limits, public.usage_monthly FROM anon, authenticated;
REVOKE ALL ON FUNCTION public.premium_until(uuid), public.is_premium(uuid), public.limit_for(uuid, text),
                     public.usage_inc(uuid, text), public.usage_get(uuid, text), public.expire_subscriptions()
  FROM public, anon, authenticated;

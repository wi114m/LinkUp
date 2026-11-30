-- LinkUp без підписки: усі колишні можливості Premium доступні кожному.
-- Сервер (функції) і далі питає «чи Premium?» — тепер відповідь завжди «так»:
--   • premium_until() → 'infinity' для будь-кого (тригер із subscriptions теж запише 'infinity');
--   • is_premium() → true, тож limit_for() видає ліміти колишнього Premium;
--   • users.premium_until = 'infinity' для всіх (і за замовчуванням для нових) — функції перевіряють саме це поле.
-- Таблиці subscriptions/payments не видаляємо (історія), але вони більше ні на що не впливають.

CREATE OR REPLACE FUNCTION public.premium_until(p_user uuid)
RETURNS timestamptz
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$ SELECT 'infinity'::timestamptz $$;

CREATE OR REPLACE FUNCTION public.is_premium(p_user uuid)
RETURNS boolean
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$ SELECT true $$;

ALTER TABLE public.users ALTER COLUMN premium_until SET DEFAULT 'infinity';
UPDATE public.users SET premium_until = 'infinity' WHERE premium_until IS DISTINCT FROM 'infinity';

-- Щогодинне «прострочення» підписок більше не потрібне
DO $$
BEGIN
  PERFORM cron.unschedule(jobid) FROM cron.job WHERE jobname = 'linkup-expire-subscriptions';
EXCEPTION WHEN OTHERS THEN NULL;
END $$;

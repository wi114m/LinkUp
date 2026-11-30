-- Безпека: хмарний пароль (2FA), ліміт спроб PIN, приватність "останнього візиту",
-- ліміт спроб пароля на квиток входу.

BEGIN;

ALTER TABLE public.users
  ADD COLUMN IF NOT EXISTS two_factor_hash text,
  ADD COLUMN IF NOT EXISTS two_factor_hint text,
  ADD COLUMN IF NOT EXISTS two_factor_reset_at timestamptz,
  ADD COLUMN IF NOT EXISTS pin_failed_attempts integer NOT NULL DEFAULT 0,
  ADD COLUMN IF NOT EXISTS pin_locked_until timestamptz,
  ADD COLUMN IF NOT EXISTS last_seen_privacy text NOT NULL DEFAULT 'everybody';

DO $$ BEGIN
  ALTER TABLE public.users
    ADD CONSTRAINT users_last_seen_privacy_check CHECK (last_seen_privacy IN ('everybody', 'contacts', 'nobody'));
EXCEPTION WHEN duplicate_object THEN NULL; END $$;

ALTER TABLE public.auth_tickets
  ADD COLUMN IF NOT EXISTS attempts integer NOT NULL DEFAULT 0;

-- Прапорець 2FA без встановленого пароля зробив би вхід неможливим — вимикаємо такі
UPDATE public.users SET is_two_factor_enabled = false
WHERE is_two_factor_enabled AND two_factor_hash IS NULL;

-- Код-пароль без хешу PIN теж не має сенсу
UPDATE public.users SET is_app_lock_enabled = false
WHERE is_app_lock_enabled AND (app_pin IS NULL OR app_pin NOT LIKE '%:%');

CREATE INDEX IF NOT EXISTS users_email_hash_idx ON public.users (email_hash);
CREATE INDEX IF NOT EXISTS sessions_user_active_idx ON public.sessions (user_id) WHERE revoked_at IS NULL;

COMMIT;

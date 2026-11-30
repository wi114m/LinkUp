-- Система оновлень v2.
--  app_versions: контрольна сума й розмір файлу (клієнт перевіряє завантажене), мінімальна підтримувана версія
--  (старші клієнти оновлюються примусово), канал (stable/beta), публікація й поступове розгортання (rollout %).
--  Публікує адмін через admin-actions (release-*): сервер сам рахує sha256/розмір завантаженого файлу.

ALTER TABLE public.app_versions ADD COLUMN IF NOT EXISTS sha256 text;
ALTER TABLE public.app_versions ADD COLUMN IF NOT EXISTS size_bytes bigint;
ALTER TABLE public.app_versions ADD COLUMN IF NOT EXISTS min_supported text;
ALTER TABLE public.app_versions ADD COLUMN IF NOT EXISTS channel text NOT NULL DEFAULT 'stable';
ALTER TABLE public.app_versions ADD COLUMN IF NOT EXISTS published boolean NOT NULL DEFAULT true;
ALTER TABLE public.app_versions ADD COLUMN IF NOT EXISTS rollout integer NOT NULL DEFAULT 100;
ALTER TABLE public.app_versions ADD COLUMN IF NOT EXISTS published_by uuid REFERENCES public.users(id) ON DELETE SET NULL;

DO $$ BEGIN
  ALTER TABLE public.app_versions ADD CONSTRAINT app_versions_channel_chk CHECK (channel IN ('stable', 'beta'));
EXCEPTION WHEN duplicate_object THEN NULL; END $$;
DO $$ BEGIN
  ALTER TABLE public.app_versions ADD CONSTRAINT app_versions_rollout_chk CHECK (rollout BETWEEN 1 AND 100);
EXCEPTION WHEN duplicate_object THEN NULL; END $$;
DO $$ BEGIN
  ALTER TABLE public.app_versions ADD CONSTRAINT app_versions_version_chk CHECK (version ~ '^\d+\.\d+\.\d+(-[0-9A-Za-z.]+)?$');
EXCEPTION WHEN duplicate_object OR check_violation THEN NULL; END $$;

CREATE UNIQUE INDEX IF NOT EXISTS app_versions_version_channel_idx ON public.app_versions (version, channel);

-- Клієнти бачать лише опубліковані версії
DROP POLICY IF EXISTS app_versions_read ON public.app_versions;
CREATE POLICY app_versions_read ON public.app_versions FOR SELECT TO anon, authenticated USING (published);

-- Виправлення: у першому записі адресу файлу було вставлено двічі поспіль
UPDATE public.app_versions
   SET download_url = substr(download_url, 1, length(download_url) / 2)
 WHERE length(download_url) % 2 = 0
   AND substr(download_url, 1, length(download_url) / 2) = substr(download_url, length(download_url) / 2 + 1);

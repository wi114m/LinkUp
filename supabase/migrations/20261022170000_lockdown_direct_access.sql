-- LinkUp: закриття прямого доступу до БД через anon key.
-- Безпечно для поточного клієнта: він ходить у таблиці напряму лише до app_versions (читання)
-- і qr_sessions (створення + опитування). Усе інше — через Edge Functions із service role.
-- Відкат: backup/supabase-2026-10-22/db/schema.sql (політики, RLS, grants до змін).

begin;

-- 1) Прибираємо всі політики в public (більшість були "allow all" з using(true))
do $$ declare p record; begin
  for p in select schemaname, tablename, policyname from pg_policies where schemaname = 'public' loop
    execute format('drop policy %I on %I.%I', p.policyname, p.schemaname, p.tablename);
  end loop;
end $$;

-- 2) RLS на всіх таблицях public
do $$ declare t record; begin
  for t in select tablename from pg_tables where schemaname = 'public' loop
    execute format('alter table public.%I enable row level security', t.tablename);
  end loop;
end $$;

-- 3) Забираємо прямий доступ anon/authenticated — доступ лише через Edge Functions
revoke all on public.users, public.chats, public.chat_participants, public.messages,
  public.moderation_flags, public.system_broadcasts, public.typing_status, public.user_status,
  public.calls, public.user_blocks, public.verification_codes
  from anon, authenticated;

-- app_versions: лише читання
revoke all on public.app_versions from anon, authenticated;
grant select on public.app_versions to anon, authenticated;
create policy "app_versions_read" on public.app_versions
  for select to anon, authenticated using (true);

-- qr_sessions: тимчасово insert + select (до переробки QR-входу), без update/delete;
-- створювати можна лише "порожню" pending-сесію
revoke all on public.qr_sessions from anon, authenticated;
grant select, insert on public.qr_sessions to anon, authenticated;
create policy "qr_insert_pending" on public.qr_sessions
  for insert to anon, authenticated with check (status = 'pending' and email is null);
create policy "qr_read" on public.qr_sessions
  for select to anon, authenticated using (true);

-- 4) SECURITY DEFINER-функції (get_private_chats тощо) не повинні викликатись через REST з anon
revoke execute on all functions in schema public from anon, authenticated, public;

-- 5) Realtime не транслює таблицю users (там хеші та зашифровані поля)
alter publication supabase_realtime drop table public.users;

-- 6) Storage: прибираємо оновлення/видалення/лістинг чужих файлів, лишаємо тільки завантаження
drop policy if exists "Allow Public Uploads 1oj01fe_2" on storage.objects;  -- avatars UPDATE
drop policy if exists "Allow Public Uploads 1oj01fe_0" on storage.objects;  -- avatars SELECT (лістинг)
drop policy if exists "Allow Public Uploads pdeh8i_0"  on storage.objects;  -- chat-files SELECT (лістинг)
drop policy if exists "Allow Public Access to Banners" on storage.objects;  -- banners ALL (включно з DELETE)
create policy "banners_insert" on storage.objects
  for insert to anon, authenticated with check (bucket_id = 'banners');

-- 7) Ліміти розміру та типів файлів
update storage.buckets
  set file_size_limit = 10485760,
      allowed_mime_types = array['image/png', 'image/jpeg', 'image/gif', 'image/webp']
  where id in ('avatars', 'banners', 'chat_images');
update storage.buckets set file_size_limit = 52428800 where id = 'chat-files';

commit;

-- LinkUp: захист входу від перебору (етап безпеки «як у Apple»).
--
-- Лічильники спроб для ключів «що + кого» (email-хеш, хеш IP) у ковзному вікні. Інкремент атомарний
-- (insert … on conflict … returning), тож паралельні запити не обійдуть ліміт. Доступ лише з Edge Functions
-- (service role): таблиця й функція закриті для anon/authenticated.
--
-- Відкат: drop function public.auth_rate_hit(text, text, int, int); drop function public.auth_rate_hits(text, text, int);
--         drop table public.auth_rate_limits;

create table if not exists public.auth_rate_limits (
  bucket       text        not null,              -- send-email / send-ip / verify-fail-email / verify-ip …
  key_hash     text        not null,              -- HMAC email або SHA-256 IP — жодних відкритих даних
  window_start timestamptz not null default now(),
  hits         int         not null default 0,
  primary key (bucket, key_hash)
);

create index if not exists auth_rate_limits_window_idx on public.auth_rate_limits (window_start);

alter table public.auth_rate_limits enable row level security;
revoke all on public.auth_rate_limits from anon, authenticated;

-- Зарахувати спробу. true — у межах ліміту, false — ліміт вичерпано (спробу все одно зараховано).
create or replace function public.auth_rate_hit(p_bucket text, p_key text, p_limit int, p_window_seconds int)
returns boolean
language plpgsql security definer set search_path = public as $$
declare
  v_hits int;
  v_expired timestamptz := now() - make_interval(secs => p_window_seconds);
begin
  insert into auth_rate_limits as r (bucket, key_hash, window_start, hits)
  values (p_bucket, p_key, now(), 1)
  on conflict (bucket, key_hash) do update set
    hits         = case when r.window_start < v_expired then 1 else r.hits + 1 end,
    window_start = case when r.window_start < v_expired then now() else r.window_start end
  returning hits into v_hits;

  -- Зрідка прибираємо давно неактивні лічильники (таблиця не росте безмежно)
  if random() < 0.01 then
    delete from auth_rate_limits where window_start < now() - interval '2 days';
  end if;
  return v_hits <= p_limit;
end $$;

-- Скільки спроб уже є в поточному вікні (без інкременту) — щоб перевірити блокування до перевірки коду.
create or replace function public.auth_rate_hits(p_bucket text, p_key text, p_window_seconds int)
returns int
language sql stable security definer set search_path = public as $$
  select coalesce((
    select hits from auth_rate_limits
    where bucket = p_bucket and key_hash = p_key
      and window_start >= now() - make_interval(secs => p_window_seconds)
  ), 0)
$$;

revoke all on function public.auth_rate_hit(text, text, int, int) from public, anon, authenticated;
revoke all on function public.auth_rate_hits(text, text, int) from public, anon, authenticated;
grant execute on function public.auth_rate_hit(text, text, int, int) to service_role;
grant execute on function public.auth_rate_hits(text, text, int) to service_role;

-- ─────────────────────────────────────────────────────────────
-- Сповіщення про новий вхід (як «Новий вхід в Apple ID» на інших пристроях).
-- Кожна нова сесія пише подію; інші пристрої користувача показують її й можуть одразу
-- завершити ту сесію («Це не я»). Відкат: drop table public.security_events;
-- ─────────────────────────────────────────────────────────────
create table if not exists public.security_events (
  id          uuid        primary key default gen_random_uuid(),
  user_id     uuid        not null references public.users(id) on delete cascade,
  kind        text        not null check (kind in ('login', 'register', 'qr')),
  session_id  uuid        references public.sessions(id) on delete set null,
  device_info text,
  created_at  timestamptz not null default now()
);

create index if not exists security_events_user_idx on public.security_events (user_id, created_at desc);

alter table public.security_events enable row level security;
revoke all on public.security_events from anon, authenticated;

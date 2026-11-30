-- LinkUp, етап 2: власні сесії.
--  * sessions      — токени сесій (у БД лише SHA-256 хеш токена)
--  * auth_tickets  — одноразовий "квиток" після введення коду з пошти (15 хв);
--                    потрібен для входу, реєстрації, підтвердження QR і зміни email
--  * qr_sessions   — тепер лише через функцію auth (секрет опитування + user_id)

begin;

create table if not exists public.sessions (
  id           uuid primary key default gen_random_uuid(),
  user_id      uuid not null references public.users(id) on delete cascade,
  token_hash   text not null unique,
  device_info  text,
  created_at   timestamptz not null default now(),
  last_used_at timestamptz not null default now(),
  expires_at   timestamptz not null,
  revoked_at   timestamptz
);
create index if not exists sessions_user_id_idx on public.sessions(user_id);
alter table public.sessions enable row level security;
revoke all on public.sessions from anon, authenticated;

create table if not exists public.auth_tickets (
  id          uuid primary key default gen_random_uuid(),
  email_hash  text not null,
  ticket_hash text not null unique,
  created_at  timestamptz not null default now(),
  expires_at  timestamptz not null default now() + interval '15 minutes',
  used_at     timestamptz
);
create index if not exists auth_tickets_email_hash_idx on public.auth_tickets(email_hash);
alter table public.auth_tickets enable row level security;
revoke all on public.auth_tickets from anon, authenticated;

alter table public.qr_sessions
  add column if not exists poll_secret_hash text,
  add column if not exists user_id uuid references public.users(id) on delete cascade,
  add column if not exists approved_at timestamptz;

-- QR тільки через Edge Function
drop policy if exists "qr_insert_pending" on public.qr_sessions;
drop policy if exists "qr_read" on public.qr_sessions;
revoke all on public.qr_sessions from anon, authenticated;

-- Прострочені QR-сесії (живуть 3 хв) більше не потрібні
delete from public.qr_sessions where expires_at < now();

commit;

-- LinkUp: нова система дзвінків (1:1, голос + відео, WebRTC).
-- Сигналізація — через Edge Function `calls`; медіа йде напряму між клієнтами (або через TURN).
-- Стара таблиця `calls` (з IP-адресами учасників) більше не використовується — видаляємо.

drop table if exists public.calls;

create table if not exists public.call_sessions (
  id              uuid primary key default gen_random_uuid(),
  chat_id         uuid not null references public.chats(id) on delete cascade,
  caller_id       uuid not null references public.users(id) on delete cascade,
  callee_id       uuid not null references public.users(id) on delete cascade,
  kind            text not null default 'audio' check (kind in ('audio', 'video')),
  status          text not null default 'ringing'
                  check (status in ('ringing', 'active', 'ended', 'declined', 'missed', 'canceled', 'busy', 'failed')),
  offer_sdp       text,
  answer_sdp      text,
  created_at      timestamptz not null default now(),
  answered_at     timestamptz,
  ended_at        timestamptz,
  ended_by        uuid,
  caller_seen_at  timestamptz not null default now(),
  callee_seen_at  timestamptz,
  message_id      uuid
);

create index if not exists call_sessions_callee_live on public.call_sessions (callee_id) where status in ('ringing', 'active');
create index if not exists call_sessions_caller_live on public.call_sessions (caller_id) where status in ('ringing', 'active');
create index if not exists call_sessions_chat on public.call_sessions (chat_id, created_at desc);

-- Доступ лише через Edge Functions (service role), як і до решти таблиць
alter table public.call_sessions enable row level security;
revoke all on public.call_sessions from anon, authenticated;

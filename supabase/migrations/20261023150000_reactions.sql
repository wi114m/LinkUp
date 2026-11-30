-- LinkUp: реакції на повідомлення (як у Telegram — одна реакція від користувача на повідомлення).
-- Доступ лише через Edge Function "messages" (service role), напряму з клієнта — ні.

create table if not exists public.message_reactions (
  message_id uuid not null references public.messages(id) on delete cascade,
  user_id    uuid not null references public.users(id)    on delete cascade,
  emoji      text not null check (char_length(emoji) between 1 and 16),
  created_at timestamptz not null default now(),
  primary key (message_id, user_id)
);

create index if not exists message_reactions_message_idx on public.message_reactions (message_id);

alter table public.message_reactions enable row level security;
revoke all on public.message_reactions from anon, authenticated;

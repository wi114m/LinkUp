-- LinkUp: особисті налаштування чату — вимкнені сповіщення і очищена «для мене» історія.
alter table public.chat_participants
  add column if not exists muted_until timestamptz,
  add column if not exists cleared_at  timestamptz;

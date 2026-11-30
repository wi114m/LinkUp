-- LinkUp: налаштування приватності профілю (2026-11-08)
-- users.privacy — { calls, email, invites, messages }; відсутній ключ = значення за замовчуванням у функціях
-- (calls: everybody, email: contacts, invites: everybody, messages: everybody).
alter table public.users add column if not exists privacy jsonb not null default '{}'::jsonb;

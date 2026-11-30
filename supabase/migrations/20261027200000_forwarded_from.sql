-- LinkUp: пересилання повідомлень — хто автор оригіналу ({ id, name }), null — не переслане
alter table public.messages add column if not exists forwarded_from jsonb;

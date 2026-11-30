-- LinkUp: швидка синхронізація.
-- Одна функція повертає «зліпок» усіх моїх чатів (останнє повідомлення, мої налаштування чату)
-- і онлайн-статус співрозмовників в особистих чатах. Клієнт опитує її кожні кілька секунд
-- (функція messages/sync) і перезавантажує список чатів лише тоді, коли зліпок змінився.

-- Майже всі запити шукають учасників за user_id — окремий індекс
create index if not exists chat_participants_user_idx on public.chat_participants (user_id);

create or replace function public.sync_state(p_user uuid)
returns table (
  chat_id          uuid,
  chat_type        text,
  last_message_id  uuid,
  last_message_at  timestamptz,
  last_edited      boolean,
  partner_id       uuid,
  partner_seen     timestamptz,
  partner_privacy  text,
  sig              text
)
language sql
stable
security definer
set search_path = public
as $$
  select
    cp.chat_id,
    c.type,
    lm.id,
    lm.created_at,
    lm.is_edited,
    pp.user_id,
    us.last_seen,
    pu.last_seen_privacy,
    concat_ws('|', cp.is_pinned, cp.muted_until, cp.cleared_at, cp.last_read_at, cp.role, c.name, c.avatar_url, c.description)
  from public.chat_participants cp
  join public.chats c on c.id = cp.chat_id
  left join lateral (
    select m.id, m.created_at, m.is_edited
    from public.messages m
    where m.chat_id = cp.chat_id and m.is_deleted = false
    order by m.created_at desc
    limit 1
  ) lm on true
  left join lateral (
    select p2.user_id
    from public.chat_participants p2
    where c.type = 'private' and p2.chat_id = cp.chat_id and p2.user_id <> p_user
    limit 1
  ) pp on true
  left join public.users pu on pu.id = pp.user_id
  left join public.user_status us on us.email = pu.email_hash
  where cp.user_id = p_user
$$;

revoke all on function public.sync_state(uuid) from public, anon, authenticated;

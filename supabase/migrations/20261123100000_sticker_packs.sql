-- LinkUp: набори стікерів (як у Telegram).
-- Набір має коротке ім'я (short_name) — за ним його знаходять і додають собі.
-- Повідомлення-стікер лишається у форматі STICKER:URL:<url>, до адреси додається #pack=<short_name>,
-- щоб одержувач міг відкрити набір. Доступ лише через Edge Function "stickers" (service role).

create table if not exists public.sticker_packs (
  id            uuid primary key default gen_random_uuid(),
  short_name    text not null unique check (short_name ~ '^[a-z0-9_]{3,40}$'),
  title         text not null check (char_length(title) between 1 and 64),
  owner_id      uuid references public.users(id) on delete set null,
  is_official   boolean not null default false,
  thumb_url     text,
  sticker_count int  not null default 0,
  installs      int  not null default 0,
  created_at    timestamptz not null default now(),
  updated_at    timestamptz not null default now()
);

create index if not exists sticker_packs_owner_idx    on public.sticker_packs (owner_id);
create index if not exists sticker_packs_installs_idx on public.sticker_packs (installs desc);

create table if not exists public.stickers (
  id         uuid primary key default gen_random_uuid(),
  pack_id    uuid not null references public.sticker_packs(id) on delete cascade,
  url        text not null check (char_length(url) <= 600),
  emoji      text check (emoji is null or char_length(emoji) <= 16),
  position   int  not null default 0,
  created_at timestamptz not null default now()
);

create index if not exists stickers_pack_idx on public.stickers (pack_id, position);

-- Набори, які користувач додав собі (порядок вкладок у панелі)
create table if not exists public.user_sticker_packs (
  user_id  uuid not null references public.users(id) on delete cascade,
  pack_id  uuid not null references public.sticker_packs(id) on delete cascade,
  position int  not null default 0,
  added_at timestamptz not null default now(),
  primary key (user_id, pack_id)
);

-- Нещодавно надіслані стікери (зберігаємо останні 30)
create table if not exists public.recent_stickers (
  user_id    uuid not null references public.users(id) on delete cascade,
  sticker_id uuid not null references public.stickers(id) on delete cascade,
  used_at    timestamptz not null default now(),
  primary key (user_id, sticker_id)
);

create index if not exists recent_stickers_user_idx on public.recent_stickers (user_id, used_at desc);

alter table public.sticker_packs      enable row level security;
alter table public.stickers           enable row level security;
alter table public.user_sticker_packs enable row level security;
alter table public.recent_stickers    enable row level security;
revoke all on public.sticker_packs, public.stickers, public.user_sticker_packs, public.recent_stickers
  from anon, authenticated;

-- Лічильники набору тримає база, щоб вони не розходилися з реальністю
create or replace function public.sticker_pack_counts() returns trigger
language plpgsql security definer set search_path = public as $$
declare pid uuid := coalesce(new.pack_id, old.pack_id);
begin
  update sticker_packs p set
    sticker_count = (select count(*) from stickers s where s.pack_id = pid),
    thumb_url = (select s.url from stickers s where s.pack_id = pid order by s.position, s.created_at limit 1),
    updated_at = now()
  where p.id = pid;
  return null;
end $$;

drop trigger if exists stickers_counts on public.stickers;
create trigger stickers_counts after insert or delete on public.stickers
  for each row execute function public.sticker_pack_counts();

create or replace function public.sticker_pack_installs() returns trigger
language plpgsql security definer set search_path = public as $$
declare pid uuid := coalesce(new.pack_id, old.pack_id);
begin
  update sticker_packs set installs = (select count(*) from user_sticker_packs u where u.pack_id = pid)
  where id = pid;
  return null;
end $$;

drop trigger if exists user_sticker_packs_installs on public.user_sticker_packs;
create trigger user_sticker_packs_installs after insert or delete on public.user_sticker_packs
  for each row execute function public.sticker_pack_installs();

revoke all on function public.sticker_pack_counts()   from public, anon, authenticated;
revoke all on function public.sticker_pack_installs() from public, anon, authenticated;

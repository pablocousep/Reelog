-- LogEmAll · «Me gusta» y comentarios en la actividad de los amigos
-- Se ejecuta después de social.sql. Estas tablas ya existen en Supabase; este archivo deja constancia
-- de cómo están (reconstruido a partir de la base de datos el 15-nov-2026). La app aún no las usa.

create table if not exists public.activity_likes (
  id             uuid primary key default gen_random_uuid(),
  activity_owner uuid not null references auth.users (id) on delete cascade,   -- de quién es la actividad
  item_key       text not null check (char_length(item_key) between 1 and 80),  -- título (m123 / t456)
  user_id        uuid not null default auth.uid() references auth.users (id) on delete cascade,
  created_at     timestamptz not null default now(),
  unique (activity_owner, item_key, user_id)
);
create index if not exists activity_likes_thread_idx on public.activity_likes (activity_owner, item_key);
create index if not exists activity_likes_user_idx   on public.activity_likes (user_id);

create table if not exists public.activity_comments (
  id             uuid primary key default gen_random_uuid(),
  activity_owner uuid not null references auth.users (id) on delete cascade,
  item_key       text not null check (char_length(item_key) between 1 and 80),
  user_id        uuid not null default auth.uid() references auth.users (id) on delete cascade,
  parent_id      uuid references public.activity_comments (id) on delete cascade,   -- respuesta a otro comentario
  body           text not null check (char_length(body) between 1 and 1000),
  created_at     timestamptz not null default now()
);
create index if not exists activity_comments_thread_idx on public.activity_comments (activity_owner, item_key, created_at);
create index if not exists activity_comments_parent_idx on public.activity_comments (parent_id);
create index if not exists activity_comments_user_idx   on public.activity_comments (user_id);

alter table public.activity_likes    enable row level security;
alter table public.activity_comments enable row level security;

-- Ver: lo tuyo, lo de tu actividad y lo de la actividad de tus amigos aceptados
drop policy if exists activity_likes_read_friend_scope    on public.activity_likes;
drop policy if exists activity_likes_insert_friend_scope  on public.activity_likes;
drop policy if exists activity_likes_delete_own           on public.activity_likes;
create policy activity_likes_read_friend_scope on public.activity_likes for select using (
  user_id = (select auth.uid()) or activity_owner = (select auth.uid())
  or exists (select 1 from public.friendships f where f.status = 'accepted'
    and ((f.requester = activity_likes.activity_owner and f.addressee = (select auth.uid()))
      or (f.addressee = activity_likes.activity_owner and f.requester = (select auth.uid())))));
create policy activity_likes_insert_friend_scope on public.activity_likes for insert with check (
  user_id = (select auth.uid())
  and exists (select 1 from public.friendships f where f.status = 'accepted'
    and ((f.requester = activity_likes.activity_owner and f.addressee = (select auth.uid()))
      or (f.addressee = activity_likes.activity_owner and f.requester = (select auth.uid())))));
create policy activity_likes_delete_own on public.activity_likes for delete using (user_id = (select auth.uid()));

drop policy if exists activity_comments_read_friend_scope   on public.activity_comments;
drop policy if exists activity_comments_insert_friend_scope on public.activity_comments;
drop policy if exists activity_comments_delete_own          on public.activity_comments;
create policy activity_comments_read_friend_scope on public.activity_comments for select using (
  user_id = (select auth.uid()) or activity_owner = (select auth.uid())
  or exists (select 1 from public.friendships f where f.status = 'accepted'
    and ((f.requester = activity_comments.activity_owner and f.addressee = (select auth.uid()))
      or (f.addressee = activity_comments.activity_owner and f.requester = (select auth.uid())))));
-- Comentar: en tu propia actividad o en la de un amigo; una respuesta tiene que ser del mismo hilo
create policy activity_comments_insert_friend_scope on public.activity_comments for insert with check (
  user_id = (select auth.uid())
  and (activity_owner = (select auth.uid()) or exists (select 1 from public.friendships f where f.status = 'accepted'
    and ((f.requester = activity_comments.activity_owner and f.addressee = (select auth.uid()))
      or (f.addressee = activity_comments.activity_owner and f.requester = (select auth.uid())))))
  and (parent_id is null or exists (select 1 from public.activity_comments p
    where p.id = activity_comments.parent_id and p.activity_owner = activity_comments.activity_owner
      and p.item_key = activity_comments.item_key)));
create policy activity_comments_delete_own on public.activity_comments for delete using (user_id = (select auth.uid()));

-- Sin acceso anónimo y sin editar (solo crear y borrar lo propio)
revoke all on public.activity_likes, public.activity_comments from anon;
revoke all on public.activity_likes, public.activity_comments from authenticated;
grant select, insert, delete on public.activity_likes, public.activity_comments to authenticated;

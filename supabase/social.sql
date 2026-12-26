-- LogEmAll · parte social (amigos, feed, recomendaciones)
-- Se ejecuta después de schema.sql. Solo añade tablas y funciones: no toca la tabla libraries ni sus políticas.
-- Modelo: amistad por solicitud. Solo los amigos aceptados ven un extracto de tu biblioteca
-- (vistos, notas, diario, favoritos, listas y actividad); nunca ajustes, plataformas ni la fila completa.

-- ---------- Perfiles ----------
create table if not exists public.profiles (
  user_id    uuid primary key references auth.users (id) on delete cascade,
  username   text not null unique check (username ~ '^[a-z0-9_.]{3,20}$'),
  name       text not null default '' check (char_length(name) <= 60),
  photo      text check (photo is null or char_length(photo) < 150000),   -- miniatura en data URL o avatar de Google
  created_at timestamptz not null default now()
);

-- ---------- Amistades ----------
-- Una fila por pareja. status: pending (solicitud de requester a addressee), accepted, blocked (requester bloquea a addressee).
create table if not exists public.friendships (
  requester  uuid not null references auth.users (id) on delete cascade,
  addressee  uuid not null references auth.users (id) on delete cascade,
  status     text not null default 'pending' check (status in ('pending', 'accepted', 'blocked')),
  created_at timestamptz not null default now(),
  primary key (requester, addressee),
  check (requester <> addressee)
);
create unique index if not exists friendships_pair on public.friendships (least(requester, addressee), greatest(requester, addressee));
create index if not exists friendships_addressee on public.friendships (addressee);

-- ---------- Recomendaciones ----------
create table if not exists public.recommendations (
  id         bigint generated always as identity primary key,
  sender     uuid not null default auth.uid() references auth.users (id) on delete cascade,
  recipient  uuid not null references auth.users (id) on delete cascade,
  k          text not null check (k ~ '^[mt][0-9]+$'),
  item       jsonb not null default '{}'::jsonb check (pg_column_size(item) < 8000),
  note       text not null default '' check (char_length(note) <= 280),
  seen       boolean not null default false,
  created_at timestamptz not null default now()
);
create index if not exists recommendations_recipient on public.recommendations (recipient, created_at desc);
create index if not exists recommendations_sender on public.recommendations (sender);

-- ---------- Denuncias (solo se escriben; las revisa el desarrollador desde el panel) ----------
create table if not exists public.reports (
  id         bigint generated always as identity primary key,
  reporter   uuid not null default auth.uid() references auth.users (id) on delete cascade,
  reported   uuid not null references auth.users (id) on delete cascade,
  reason     text not null default '' check (char_length(reason) <= 500),
  created_at timestamptz not null default now()
);
create index if not exists reports_reporter on public.reports (reporter);
create index if not exists reports_reported on public.reports (reported);

-- ---------- ¿Son amigos? (security definer para usarla dentro de las políticas sin recursión) ----------
-- Solo responde si quien pregunta es uno de los dos: no sirve para averiguar amistades ajenas.
create or replace function public.is_friend(a uuid, b uuid) returns boolean
language sql stable security definer set search_path = public as $$
  select auth.uid() in (a, b) and exists (select 1 from public.friendships f
                 where f.status = 'accepted'
                   and ((f.requester = a and f.addressee = b) or (f.requester = b and f.addressee = a)));
$$;

alter table public.profiles        enable row level security;
alter table public.friendships     enable row level security;
alter table public.recommendations enable row level security;
alter table public.reports         enable row level security;

-- Perfiles: ves el tuyo, el de tus amigos y el de quien tiene una solicitud contigo. Buscar se hace con find_profiles().
drop policy if exists "perfil: leer"   on public.profiles;
drop policy if exists "perfil: crear"  on public.profiles;
drop policy if exists "perfil: editar" on public.profiles;
drop policy if exists "perfil: borrar" on public.profiles;
create policy "perfil: leer" on public.profiles for select using (
  user_id = (select auth.uid())
  or exists (select 1 from public.friendships f
             where f.status <> 'blocked'
               and ((f.requester = (select auth.uid()) and f.addressee = profiles.user_id)
                 or (f.addressee = (select auth.uid()) and f.requester = profiles.user_id))));
create policy "perfil: crear"  on public.profiles for insert with check (user_id = (select auth.uid()));
create policy "perfil: editar" on public.profiles for update using (user_id = (select auth.uid())) with check (user_id = (select auth.uid()));
create policy "perfil: borrar" on public.profiles for delete using (user_id = (select auth.uid()));

-- Amistades: cada uno ve sus filas (quien está bloqueado no ve el bloqueo).
drop policy if exists "amistad: leer"     on public.friendships;
drop policy if exists "amistad: pedir"    on public.friendships;
drop policy if exists "amistad: aceptar"  on public.friendships;
drop policy if exists "amistad: quitar"   on public.friendships;
create policy "amistad: leer" on public.friendships for select using (
  requester = (select auth.uid()) or (addressee = (select auth.uid()) and status <> 'blocked'));
create policy "amistad: pedir" on public.friendships for insert with check (
  requester = (select auth.uid()) and status = 'pending');
create policy "amistad: aceptar" on public.friendships for update
  using (addressee = (select auth.uid()) and status = 'pending')
  with check (addressee = (select auth.uid()) and status = 'accepted');
create policy "amistad: quitar" on public.friendships for delete using (
  requester = (select auth.uid()) or (addressee = (select auth.uid()) and status <> 'blocked'));

-- Recomendaciones: solo entre amigos.
drop policy if exists "reco: leer"   on public.recommendations;
drop policy if exists "reco: enviar" on public.recommendations;
drop policy if exists "reco: vista"  on public.recommendations;
drop policy if exists "reco: borrar" on public.recommendations;
create policy "reco: leer"   on public.recommendations for select using (sender = (select auth.uid()) or recipient = (select auth.uid()));
create policy "reco: enviar" on public.recommendations for insert with check (
  sender = (select auth.uid()) and public.is_friend((select auth.uid()), recipient));
create policy "reco: vista"  on public.recommendations for update using (recipient = (select auth.uid())) with check (recipient = (select auth.uid()));
create policy "reco: borrar" on public.recommendations for delete using (sender = (select auth.uid()) or recipient = (select auth.uid()));

-- Denuncias: solo se pueden crear las propias.
drop policy if exists "denuncia: crear" on public.reports;
create policy "denuncia: crear" on public.reports for insert with check (reporter = (select auth.uid()));

-- Foto: solo miniatura subida desde la app o avatar de Google (una URL ajena vería la IP de quien la carga)
alter table public.profiles drop constraint if exists profiles_photo_source;
alter table public.profiles add constraint profiles_photo_source check (
  photo is null or photo ~ '^data:image/(jpeg|png|webp);base64,' or photo ~ '^https://[a-z0-9-]+\.googleusercontent\.com/');

-- Permisos por columna: las políticas dicen QUÉ filas; esto, QUÉ columnas se pueden cambiar.
-- Sin ello, quien acepta una solicitud podría cambiar también «requester» y hacerse amigo de cualquiera,
-- y quien recibe una recomendación podría cambiar «sender».
revoke all on public.profiles, public.friendships, public.recommendations, public.reports from anon;
revoke all on public.profiles, public.friendships, public.recommendations, public.reports from authenticated;
grant select, insert, delete on public.profiles, public.friendships, public.recommendations to authenticated;
grant update (user_id, username, name, photo) on public.profiles to authenticated;   -- user_id: lo reescribe el upsert; la política obliga a que sea el propio
grant update (status) on public.friendships     to authenticated;
grant update (seen)   on public.recommendations to authenticated;
grant insert on public.reports to authenticated;

-- ---------- Buscar por @usuario (prefijo, máx. 10). No muestra a quien te ha bloqueado ni a ti. ----------
create or replace function public.find_profiles(q text)
returns table (user_id uuid, username text, name text, photo text)
language sql stable security definer set search_path = public as $$
  select p.user_id, p.username, p.name, p.photo
  from public.profiles p
  where auth.uid() is not null
    and char_length(lower(trim(q))) >= 2
    and p.username like replace(replace(lower(trim(leading '@' from trim(q))), '_', '\_'), '%', '\%') || '%'
    and p.user_id <> auth.uid()
    and not exists (select 1 from public.friendships f
                    where f.status = 'blocked' and f.requester = p.user_id and f.addressee = auth.uid())
  order by p.username
  limit 10;
$$;

-- ---------- Extracto de la biblioteca de mis amigos ----------
create or replace function public.friend_libraries()
returns table (user_id uuid, username text, name text, photo text, data jsonb)
language sql stable security definer set search_path = public as $$
  select p.user_id, p.username, p.name, p.photo,
         jsonb_build_object(
           'watched',   coalesce(l.data -> 'watched',   '[]'::jsonb),
           'watchedAt', coalesce(l.data -> 'watchedAt', '{}'::jsonb),
           'watchlist', coalesce(l.data -> 'watchlist', '[]'::jsonb),
           'favorites', coalesce(l.data -> 'favorites', '[]'::jsonb),
           'ratings',   coalesce(l.data -> 'ratings',   '{}'::jsonb),
           'activity',  coalesce(l.data -> 'activity',  '[]'::jsonb),
           'diary',     coalesce(l.data -> 'diary',     '[]'::jsonb),
           'lists',     coalesce(l.data -> 'lists',     '[]'::jsonb),
           'items',     coalesce(l.data -> 'items',     '{}'::jsonb),
           'eps',       coalesce((select jsonb_object_agg(e.key, (select count(*) from jsonb_object_keys(e.value)))
                                  from jsonb_each(case when jsonb_typeof(l.data -> 'eps') = 'object' then l.data -> 'eps' else '{}'::jsonb end) e), '{}'::jsonb)
         )
  from public.friendships f
  join public.profiles p
    on p.user_id = case when f.requester = auth.uid() then f.addressee else f.requester end
  left join public.libraries l on l.user_id = p.user_id
  where f.status = 'accepted' and auth.uid() in (f.requester, f.addressee);
$$;

-- ---------- Bloquear / desbloquear ----------
create or replace function public.block_user(target uuid) returns void
language plpgsql security definer set search_path = public as $$
begin
  if auth.uid() is null or target is null or target = auth.uid() then raise exception 'No permitido'; end if;
  delete from public.friendships
   where least(requester, addressee) = least(auth.uid(), target) and greatest(requester, addressee) = greatest(auth.uid(), target);
  delete from public.recommendations
   where (sender = auth.uid() and recipient = target) or (sender = target and recipient = auth.uid());
  insert into public.friendships (requester, addressee, status) values (auth.uid(), target, 'blocked');
end;
$$;

create or replace function public.unblock_user(target uuid) returns void
language sql security definer set search_path = public as $$
  delete from public.friendships where requester = auth.uid() and addressee = target and status = 'blocked';
$$;

revoke all on function public.is_friend(uuid, uuid), public.find_profiles(text), public.friend_libraries(),
                       public.block_user(uuid), public.unblock_user(uuid) from public, anon;
grant execute on function public.is_friend(uuid, uuid), public.find_profiles(text), public.friend_libraries(),
                          public.block_user(uuid), public.unblock_user(uuid) to authenticated;

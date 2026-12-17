-- Perfil como en Instagram: biografía, número de amigos y los juegos de tus amigos.
-- Se ejecuta una vez, después de social.sql y actividad-amigos.sql.

-- Biografía (opcional, hasta 150 caracteres)
alter table public.profiles add column if not exists bio text not null default '';
alter table public.profiles drop constraint if exists profiles_bio_len;
alter table public.profiles add constraint profiles_bio_len check (char_length(bio) <= 150);
-- Se puede cambiar como el nombre y la foto (solo la tuya: lo limita la política «perfil: editar»)
grant update (bio) on public.profiles to authenticated;

-- Buscar personas: también devuelve la biografía (lo único que ve quien aún no es tu amigo, junto al nombre y la foto)
drop function if exists public.find_profiles(text);
create function public.find_profiles(q text)
 returns table(user_id uuid, username text, name text, photo text, bio text)
 language sql stable security definer set search_path to 'public'
as $$
  select p.user_id, p.username, p.name, p.photo, p.bio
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
revoke all on function public.find_profiles(text) from public, anon;
grant execute on function public.find_profiles(text) to authenticated, service_role;

-- Bibliotecas de tus amigos: ahora con biografía, cuántos amigos tienen y sus juegos (jugando, abandonados)
drop function if exists public.friend_libraries();
create function public.friend_libraries()
 returns table(user_id uuid, username text, name text, photo text, bio text, friends bigint, data jsonb)
 language sql stable security definer set search_path to 'public'
as $$
  select p.user_id, p.username, p.name, p.photo, p.bio,
         (select count(*) from public.friendships f2
           where f2.status = 'accepted' and p.user_id in (f2.requester, f2.addressee)),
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
           'games',     coalesce(l.data -> 'games',     '{}'::jsonb),
           'eps',       coalesce((select jsonb_object_agg(e.key, (select count(*) from jsonb_object_keys(e.value)))
                                  from jsonb_each(case when jsonb_typeof(l.data -> 'eps') = 'object' then l.data -> 'eps' else '{}'::jsonb end) e), '{}'::jsonb)
         )
  from public.friendships f
  join public.profiles p
    on p.user_id = case when f.requester = auth.uid() then f.addressee else f.requester end
  left join public.libraries l on l.user_id = p.user_id
  where f.status = 'accepted' and auth.uid() in (f.requester, f.addressee);
$$;
revoke all on function public.friend_libraries() from public, anon;
grant execute on function public.friend_libraries() to authenticated, service_role;

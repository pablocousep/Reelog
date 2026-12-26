-- Reelog · catálogo propio
-- Cada título que pasa por nuestras funciones (búsquedas, inicios y fichas de cine, series, anime, juegos y libros) se queda
-- aquí, uno por fila. Al buscar, la función `data` mira a la vez en esta tabla y en el proveedor, y junta los resultados.
-- Se alimenta sola: un disparador recoge los títulos de todo lo que se guarda en public.media.
-- Solo la usan las funciones del servidor: ni la web ni la app pueden leerla ni escribirla directamente.

create extension if not exists pg_trgm  with schema extensions;
create extension if not exists unaccent with schema extensions;

create table if not exists public.catalog (
  key        text primary key check (key ~ '^[mtgbc][0-9]{1,12}$'),   -- m película · t serie · g juego · b libro · c manga y demás
  title      text not null,
  names      text not null,                    -- título y título original, sin acentos: «| dune | dune part two |# autor |»
  pop        real not null default 0,          -- cuánta gente lo ha votado o leído, para ordenar
  data       jsonb not null,                   -- la ficha corta, tal como la reciben la web y la app
  fetched_at timestamptz not null default now()
);
create index if not exists catalog_names on public.catalog using gin (names extensions.gin_trgm_ops);

alter table public.catalog enable row level security;   -- sin políticas: nadie entra salvo el servidor
revoke all on public.catalog from anon, authenticated;
grant select, insert, update, delete on public.catalog to service_role;

-- Almacén de las imágenes: cualquiera puede ver una con su dirección; solo el servidor puede subir, listar o borrar
insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('covers', 'covers', true, 1048576, array['image/jpeg', 'image/png', 'image/webp'])
on conflict (id) do update set public = excluded.public, file_size_limit = excluded.file_size_limit, allowed_mime_types = excluded.allowed_mime_types;
create table if not exists public.pics (
  src  text primary key,                       -- la dirección del proveedor sin https://, que es también su nombre en el almacén
  path text not null,                          -- cómo viene en los datos: «/abc.jpg» en TMDB, src en los demás
  size int not null,
  at   timestamptz not null default now()
);
create index if not exists pics_path on public.pics (path);
alter table public.pics enable row level security;
revoke all on public.pics from anon, authenticated;
grant select, insert, update, delete on public.pics to service_role;

-- Texto sin acentos, mayúsculas ni signos (igual que norm() en la web, la app y las funciones)
create or replace function public.catalog_norm(t text) returns text
language sql stable set search_path = '' as $$
  select trim(regexp_replace(extensions.unaccent(lower(coalesce(t, ''))), '[^a-z0-9]+', ' ', 'g'));
$$;

-- Guarda una lista de títulos. Entiende los de TMDB tal cual llegan (media_type, id, title o name…) y los nuestros (key, title, votes…)
create or replace function public.catalog_put(items jsonb) returns void
language sql security invoker set search_path = '' as $$
  insert into public.catalog as c (key, title, names, pop, data, fetched_at)
  select distinct on (n.key) n.key, n.title,
    '| ' || nullif(public.catalog_norm(n.title), '') || ' |'
      || coalesce(' ' || nullif(nullif(public.catalog_norm(n.other), ''), public.catalog_norm(n.title)) || ' |', '')
      || coalesce('# ' || nullif(public.catalog_norm(n.author), '') || ' |', ''),
    n.pop, n.data, now()
  from jsonb_array_elements(items) x
  cross join lateral (
    select case x->>'media_type' when 'movie' then 'm' when 'tv' then 't' end || (x->>'id') as key,
      coalesce(x->>'title', x->>'name') as title, coalesce(x->>'original_title', x->>'original_name') as other, null as author,
      coalesce((x->>'vote_count')::real, 0) + 20 * coalesce((x->>'popularity')::real, 0) as pop,
      x->>'poster_path' as poster, x as data
    where x ? 'media_type'
    union all
    select x->>'key', x->>'title', null, x->>'author', coalesce((x->>'votes')::real, 0), x->>'poster',
      -- La ficha completa trae sinopsis, enlaces, similares…: aquí solo va lo de las listas
      (select jsonb_object_agg(k, v) from jsonb_each(x) as e(k, v) where k in ('key', 'id', 'type', 'title', 'year', 'date', 'poster', 'backdrop', 'author',
        'pages', 'chapters', 'volumes', 'status', 'genres', 'rating', 'votes', 'platforms', 'stores', 'endless'))
    where not x ? 'media_type'
  ) n
  where n.key ~ '^[mtgbc][0-9]{1,12}$' and n.poster is not null and public.catalog_norm(n.title) <> ''
  on conflict (key) do update set title = excluded.title, names = excluded.names, pop = excluded.pop, data = excluded.data, fetched_at = excluded.fetched_at;
$$;

-- Lo que se guarda en public.media alimenta el catálogo. Si algo falla, la caché se guarda igual
create or replace function public.catalog_feed() returns trigger
language plpgsql security invoker set search_path = '' as $$
declare l jsonb;
begin
  if new.kind = 'token' then return null; end if;
  l := case
    when jsonb_typeof(new.data) = 'array' then new.data
    when jsonb_typeof(new.data) <> 'object' then null
    when new.data ? 'results' then new.data->'results'
    when new.data ? 'rails' then (select jsonb_agg(i) from jsonb_array_elements(new.data->'rails') r, jsonb_array_elements(r->'l') i)
    when new.data ? 'key' then jsonb_build_array(new.data) || case when jsonb_typeof(new.data->'similar') = 'array' then new.data->'similar' else '[]'::jsonb end
  end;
  if jsonb_typeof(l) = 'array' then perform public.catalog_put(l); end if;
  return null;
exception when others then
  raise warning 'catalogo: % (%)', sqlerrm, new.key;
  return null;
end;
$$;
drop trigger if exists catalog_feed on public.media;
create trigger catalog_feed after insert or update of data on public.media for each row execute function public.catalog_feed();

-- Buscar en lo nuestro. kinds: letras de las claves que valen («mt», «g», «bc»…).
-- tier: 0 título exacto · 1 empieza así · 2 tiene todas las palabras (también las del autor) · 3 se parece (erratas)
create or replace function public.catalog_search(q text, kinds text, lim int default 30)
returns table (key text, tier int, sim real, pop real, data jsonb)
language sql stable security invoker set search_path = '' set pg_trgm.word_similarity_threshold = 0.4 as $$
  with p as (select public.catalog_norm(left(q, 80)) as n),
  hit as (
    select c.*, case when c.names like '%| ' || p.n || ' |%' then 0 when c.names like '%| ' || p.n || '%' then 1 else 2 end as t, 1::real as s
    from p, public.catalog c
    where p.n <> '' and c.names like all (select '% ' || w || '%' from regexp_split_to_table(p.n, ' ') w) and strpos(kinds, left(c.key, 1)) > 0
    union all
    select c.*, 3, extensions.word_similarity(p.n, c.names)
    from p, public.catalog c
    where length(p.n) >= 5 and p.n operator(extensions.<%) c.names and strpos(kinds, left(c.key, 1)) > 0
      and not c.names like all (select '% ' || w || '%' from regexp_split_to_table(p.n, ' ') w)
  )
  select h.key, h.t, h.s, h.pop, h.data from hit h
  order by h.t, case when h.t = 3 then h.s else 0 end desc, h.pop desc limit least(lim, 60);
$$;

-- De las imágenes que llevan unos datos, las que tenemos (de TMDB, en los tamaños que haya)
create or replace function public.pics_of(paths text[]) returns setof text
language sql stable security invoker set search_path = '' as $$
  select p.src from public.pics p where p.path = any(paths) and p.at > now() - interval '165 days' limit 3000;
$$;

-- Limpieza. TMDB no deja guardar sus datos más de seis meses: fuera lo que lleva casi ese tiempo sin comprobarse. Las listas de
-- descubrir llevan la fecha del día dentro, así que a las dos semanas ya no las pide nadie. Y las respuestas guardadas no pasan de
-- 200 MB: si no caben, se van las más antiguas. Devuelve las imágenes que hay que borrar y si caben más (800 MB)
create or replace function public.media_clean() returns table (room boolean, old text[])
language plpgsql security invoker set search_path = '' as $$
begin
  delete from public.media m where m.key like 'q:%' and (m.fetched_at < now() - interval '170 days'
    or (m.key like 'q:api:%/discover/%' and m.fetched_at < now() - interval '14 days'));
  delete from public.media m using (select x.key, sum(pg_column_size(x.data)) over (order by x.fetched_at desc, x.key) as total
    from public.media x where x.key like 'q:%') s where s.key = m.key and s.total > 200 * 1024 * 1024::bigint;
  delete from public.catalog c where c.key ~ '^[mt]' and c.fetched_at < now() - interval '170 days';
  return query select coalesce((select sum(p.size) from public.pics p), 0) < 800 * 1024 * 1024::bigint,
    coalesce((select array_agg(x.src) from (select p.src from public.pics p where p.at < now() - interval '168 days' limit 500) x), '{}'::text[]);
end;
$$;

revoke all on function public.pics_of(text[]), public.media_clean() from public, anon, authenticated;
grant execute on function public.pics_of(text[]), public.media_clean() to service_role;
revoke all on function public.catalog_norm(text), public.catalog_put(jsonb), public.catalog_feed(), public.catalog_search(text, text, int) from public, anon, authenticated;
grant execute on function public.catalog_norm(text), public.catalog_put(jsonb), public.catalog_feed(), public.catalog_search(text, text, int) to service_role;

-- Lo que ya había guardado entra en el catálogo desde el primer momento
select public.catalog_put(l) from (
  select case
    when jsonb_typeof(m.data) = 'array' then m.data
    when m.data ? 'rails' then (select jsonb_agg(i) from jsonb_array_elements(m.data->'rails') r, jsonb_array_elements(r->'l') i)
    when m.data ? 'key' then jsonb_build_array(m.data) || case when jsonb_typeof(m.data->'similar') = 'array' then m.data->'similar' else '[]'::jsonb end
  end as l
  from public.media m where m.kind <> 'token' order by m.fetched_at
) x where jsonb_typeof(l) = 'array';

-- LogEmAll · sincronización entre dispositivos
-- Ejecuta este archivo una vez en tu proyecto de Supabase: SQL Editor → New query → pegar → Run.
-- Cada persona tiene una sola fila con toda su biblioteca (listas, vistos, episodios, valoraciones…).
-- La seguridad la pone Row Level Security: cada usuario solo puede leer y escribir su propia fila.
-- (select auth.uid()) en vez de auth.uid(): Postgres lo calcula una vez por consulta y no por fila.

create table if not exists public.libraries (
  user_id    uuid primary key references auth.users (id) on delete cascade,
  data       jsonb       not null default '{}'::jsonb,
  rev        bigint      not null default 1,          -- versión: evita que dos dispositivos se pisen
  updated_at timestamptz not null default now(),
  constraint libraries_size check (pg_column_size(data) < 8 * 1024 * 1024)
);

alter table public.libraries enable row level security;

drop policy if exists "leer la propia"   on public.libraries;
drop policy if exists "crear la propia"  on public.libraries;
drop policy if exists "editar la propia" on public.libraries;
drop policy if exists "borrar la propia" on public.libraries;

create policy "leer la propia"   on public.libraries for select using ((select auth.uid()) = user_id);
create policy "crear la propia"  on public.libraries for insert with check ((select auth.uid()) = user_id);
create policy "editar la propia" on public.libraries for update using ((select auth.uid()) = user_id) with check ((select auth.uid()) = user_id);
create policy "borrar la propia" on public.libraries for delete using ((select auth.uid()) = user_id);

-- Solo los usuarios con sesión iniciada pueden tocar la tabla (nunca el rol anónimo).
revoke all on public.libraries from anon;
grant select, insert, update, delete on public.libraries to authenticated;

-- Eliminar mi cuenta (Ajustes → Sincronizar → Eliminar mi cuenta): borra la biblioteca y el usuario.
-- Solo puede borrarse a sí mismo quien tiene la sesión iniciada.
create or replace function public.delete_my_account() returns void
language plpgsql security definer set search_path = public as $$
begin
  if auth.uid() is null then
    raise exception 'Sin sesión';
  end if;
  delete from public.libraries where user_id = auth.uid();
  delete from auth.users where id = auth.uid();
end;
$$;
revoke all on function public.delete_my_account() from public, anon;
grant execute on function public.delete_my_account() to authenticated;

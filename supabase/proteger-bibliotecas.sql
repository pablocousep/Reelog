-- Una biblioteca con cosas guardadas no se puede quedar vacía de golpe.
-- Pasaba al cerrar sesión en la web: el navegador ya se había vaciado y subía esa copia vacía a la cuenta.
-- Si llega una así, se conserva la que había y se sube la versión (rev) en dos: el dispositivo que la mandó
-- cree que va por la siguiente, ve que no coincide y se trae la buena en la próxima sincronización.
-- Se ejecuta después de schema.sql. Eliminar la cuenta sigue borrándolo todo: eso es un delete, no un update.
create or replace function public.library_guard() returns trigger
language plpgsql set search_path = '' as $$
declare n int[];
begin
  select array_agg(t.n order by t.i) into n from (
    select d.i, (select coalesce(sum(case jsonb_typeof(d.j -> f)
        when 'array'  then jsonb_array_length(d.j -> f)
        when 'object' then (select count(*) from jsonb_object_keys(d.j -> f))
        else 0 end), 0)::int
      from unnest(array['watched','watchlist','favorites','lists','ratings','eps','games','diary','activity']) f) as n
    from (values (1, new.data), (2, old.data)) d(i, j)) t;
  if n[1] = 0 and n[2] >= 5 then
    new.data := old.data;
    new.rev  := old.rev + 2;
  end if;
  return new;
end $$;
revoke all on function public.library_guard() from public, anon, authenticated;

drop trigger if exists library_guard on public.libraries;
create trigger library_guard before update of data on public.libraries
  for each row execute function public.library_guard();

-- Borra los 5 usuarios de prueba de la parte social (Lucía, Marcos, Irene, Dani y Sara «(prueba)»).
-- Sus correos son @reelog-prueba.invalid. Al borrarlos de auth.users se borran solos sus perfiles,
-- bibliotecas, amistades y recomendaciones (on delete cascade). No toca a ningún usuario real.
delete from auth.users where email like '%@reelog-prueba.invalid';

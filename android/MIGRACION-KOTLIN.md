# Reelog Android · migración nativa a Kotlin

La aplicación Android se está reescribiendo en Kotlin + Jetpack Compose. La versión web sigue siendo independiente y comparte el backend Supabase.

## Decisiones de producto
- No mostrar el onboarding que pregunta si el usuario viene de otra aplicación.
- No solicitar datos de origen/importación durante el primer inicio.
- La importación de bibliotecas será voluntaria y accesible desde Ajustes.
- Mantener cuentas y biblioteca en Supabase; no crear un backend paralelo.
- No sustituir el launcher de producción hasta alcanzar paridad y validar la compilación.

## Implementado en esta rama
- [x] Kotlin y Jetpack Compose configurados.
- [x] Activity nativa Compose.
- [x] Inicio de sesión y registro por correo con Supabase Auth.
- [x] Inicio de sesión Google mediante Credential Manager e intercambio de ID token con Supabase.
- [x] Persistencia local de sesión y renovación de tokens.
- [x] Repositorio inicial de biblioteca compatible con la tabla `libraries`.
- [x] Primera navegación nativa y resumen de biblioteca.
- [x] Catálogo TMDB inicial: tendencias, búsqueda y catálogo de series.
- [x] Fichas iniciales con sinopsis, reparto, proveedores en España y temporadas.
- [x] Biblioteca: pendientes, vistas, favoritos y valoraciones de 1 a 5 estrellas.
- [x] Seguimiento inicial de episodios y fechas de visionado.
- [x] Creación y visualización de listas personalizadas.
- [x] Primer módulo social nativo: búsqueda de perfiles, solicitudes de amistad, lista de amigos y recomendaciones recibidas.
- [x] Repositorio social con operaciones de aceptar/eliminar amistades, bloquear, denunciar y enviar recomendaciones.
- [x] Workflow de CI aislado para compilar la rama sin publicar ni sobrescribir releases.
- [x] El flujo inicial no pregunta por la aplicación anterior ni fuerza importación.

## Pendiente para paridad funcional
- [ ] Catálogo TMDB: recomendaciones, filtros, paginación y detalle completo.
- [ ] Biblioteca completa: edición avanzada de listas, diario completo, ordenación y filtros.
- [ ] Series: completar seguimiento, progreso global, siguiente episodio y calendario de emisión.
- [ ] Inicio configurable, estadísticas y calendario.
- [ ] Completar perfiles (alta/edición/foto), feed de actividad, enviar recomendaciones desde fichas y controles sociales completos.
- [ ] Importación voluntaria desde Letterboxd, IMDb, TV Time, Trakt, Simkl, SeriesGuide, Moviebase y CSV.
- [ ] Exportación de datos e imágenes.
- [ ] Notificaciones, widgets y actualización del APK.
- [ ] Migrar y probar el resto de ajustes, enlaces, permisos y flujos de sistema.
- [ ] Pruebas de sincronización concurrente y resolución de conflictos.
- [ ] Paridad funcional, pruebas en dispositivo y publicación.

## Seguridad y datos
La app usa la clave publishable de Supabase (no la clave `service_role`). El acceso a filas debe seguir protegido por RLS. La migración no ejecuta borrados ni cambios de esquema.

## Estado de lanzamiento
La Activity antigua continúa como launcher hasta completar la paridad. La pantalla Compose actual y el repositorio inicial son una fase de trabajo, no una versión final ni un APK listo para distribuir.

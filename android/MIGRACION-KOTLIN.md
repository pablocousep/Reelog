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
- [x] Workflow de CI aislado para compilar la rama sin publicar ni sobrescribir releases.
- [x] El flujo inicial no pregunta por la aplicación anterior ni fuerza importación.

## Pendiente para paridad funcional
- [ ] Catálogo TMDB: tendencias, búsqueda, fichas, reparto, proveedores y recomendaciones.
- [ ] Biblioteca completa: añadir/quitar, fechas, valoraciones, favoritos, listas personalizadas y diario.
- [ ] Series: seguimiento, temporadas, episodios y progreso.
- [ ] Inicio configurable, estadísticas y calendario.
- [ ] Amigos, perfiles, feed, recomendaciones, solicitudes y denuncias.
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

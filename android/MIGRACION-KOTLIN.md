# Reelog Android · migración nativa a Kotlin

La aplicación Android se está reescribiendo en Kotlin + Jetpack Compose. La versión web sigue siendo independiente y comparte el backend Supabase.

## Decisiones de producto
- No mostrar el onboarding que pregunta si el usuario viene de otra aplicación.
- No solicitar datos de origen/importación durante el primer inicio.
- La importación de bibliotecas será voluntaria y accesible desde Ajustes.
- Mantener cuentas y biblioteca en Supabase; no crear un backend paralelo.
- La rama de migración ya usa la Activity Compose como launcher; `main` y las releases publicadas permanecen intactas hasta cerrar la paridad.

## Implementado en esta rama
- [x] Kotlin y Jetpack Compose configurados.
- [x] Activity nativa Compose como launcher de esta rama; se ha retirado la Activity WebView Java.
- [x] Todo el código Android de la rama está en Kotlin (Activity, servicio, widget, notificaciones y actualizador).
- [x] Inicio de sesión y registro por correo con Supabase Auth.
- [x] Inicio de sesión Google mediante Credential Manager e intercambio de ID token con Supabase.
- [x] Persistencia local de sesión y renovación de tokens.
- [x] Repositorio inicial de biblioteca compatible con la tabla `libraries`.
- [x] Primera navegación nativa y resumen de biblioteca.
- [x] Catálogo TMDB inicial: tendencias, búsqueda y catálogo de series.
- [x] Fichas con sinopsis, reparto, proveedores en España, temporadas, tráileres y títulos similares/recomendados.
- [x] Biblioteca: pendientes, vistas, favoritos y valoraciones de 1 a 5 estrellas.
- [x] Seguimiento inicial de episodios y fechas de visionado.
- [x] Creación, visualización, adición y eliminación de listas personalizadas.
- [x] Edición de notas y fechas del diario, filtros de biblioteca y vista de visionados recientes.
- [x] Copia de seguridad JSON: importación combinada y exportación desde Ajustes.
- [x] Notificaciones nativas de episodios, temporadas y estrenos, con activación opcional.
- [x] Widget de episodios alimentado por la biblioteca.
- [x] Actualizador de APK de GitHub integrado en Ajustes de la variante GitHub.
- [x] Enlaces desde notificaciones y widget a fichas Compose.
- [x] Módulo social nativo: creación y edición de perfil, búsqueda, solicitudes enviadas/recibidas, amistades, bloqueo/desbloqueo, denuncias, actividad y recomendaciones recibidas.
- [x] Repositorio social con operaciones de aceptar/eliminar amistades, bloquear, denunciar y enviar recomendaciones.
- [x] Workflow de CI aislado para compilar la rama sin publicar ni sobrescribir releases.
- [x] El flujo inicial no pregunta por la aplicación anterior ni fuerza importación.

## Pendiente para paridad funcional
- [ ] Catálogo TMDB: filtros avanzados, paginación y créditos completos.
- [ ] Biblioteca completa: varias entradas de diario por título, ordenación avanzada y filtros adicionales.
- [ ] Series: cálculo de progreso total/temporada, siguiente episodio real y calendario de emisión.
- [ ] Inicio configurable, estadísticas anuales/mensuales completas y calendario visual por días.
- [ ] Completar perfil con foto, mejorar presentación de solicitudes y perfiles públicos de amigos.
- [x] Importación voluntaria desde CSV/JSON genérico y ZIP con revisión previa; reconoce estructuras comunes de Letterboxd, IMDb, Trakt y exportaciones de seguimiento de series.\n- [ ] Ampliar y validar los formatos específicos de Simkl, SeriesGuide y Moviebase con archivos reales de cada servicio.
- [ ] Exportación avanzada de datos e imágenes (la copia JSON ya está disponible).
- [ ] Validar notificaciones, widget y actualizador en dispositivos reales y revisar todos los estados de permisos/instalación.
- [ ] Migrar y probar el resto de ajustes, enlaces, permisos y flujos de sistema.
- [ ] Pruebas de sincronización concurrente y resolución de conflictos.
- [ ] Paridad funcional, pruebas en dispositivo y publicación.

## Seguridad y datos
La app usa la clave publishable de Supabase (no la clave `service_role`). El acceso a filas debe seguir protegido por RLS. La migración no ejecuta borrados ni cambios de esquema.

## Estado de lanzamiento
La rama `migration/kotlin-compose` ya arranca directamente en Compose y no contiene código Java ni WebView. Aún no se considera lista para distribución: faltan importadores externos, paridad de varias pantallas y validación en dispositivo. La compilación de `assembleGithubDebug`, `assemblePlayDebug` y las tareas unitarias terminó correctamente en CI para el commit `4da130a`. Se generó el artefacto `reelog-native-debug-apks` para pruebas manuales. La rama sigue en validación funcional; no se ha modificado `main` ni publicado una release.

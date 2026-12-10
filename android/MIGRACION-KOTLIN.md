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
- [x] Edición de fecha y nota del último registro del diario sin reescribir visionados históricos; admite varios visionados por título.
- [x] Copia de seguridad JSON: importación combinada y exportación desde Ajustes.
- [x] Notificaciones nativas de episodios, temporadas y estrenos, con activación opcional.
- [x] Widget de episodios alimentado por la biblioteca.
- [x] Actualizador de APK de GitHub integrado en Ajustes de la variante GitHub.
- [x] Enlaces desde notificaciones y widget a fichas Compose.
- [x] Módulo social nativo: creación y edición de perfil, búsqueda, solicitudes enviadas/recibidas, amistades, bloqueo/desbloqueo, denuncias, actividad y recomendaciones recibidas.
- [x] Interacciones en actividad de amigos: me gusta y comentarios.
- [x] Repositorio social con operaciones de aceptar/eliminar amistades, bloquear, denunciar y enviar recomendaciones.
- [x] Workflow de CI aislado para compilar la rama sin publicar ni sobrescribir releases.
- [x] El flujo inicial no pregunta por la aplicación anterior ni fuerza importación.

## Pendiente para paridad funcional
- [x] Catálogo TMDB: paginación, búsqueda y filtros de tipo, año, nota mínima, orden, duración máxima y plataformas en España.
- [x] Listas normales y tier lists S/A/B/C/D con orden manual mediante controles nativos.
- [ ] Biblioteca completa: historial con varias entradas por título, arrastre libre y exportación PNG.
- [x] Series: progreso total y por temporada, protección de títulos de episodios con escudo anti-spoilers y siguiente episodio anunciado cuando TMDB lo proporciona.
- [x] Calendario de series: próximos episodios de títulos seguidos, estrenados futuros y escudo de spoilers.
- [x] Calendario de cine: estrenos próximos y películas pendientes con fecha futura.
- [x] Estadísticas nativas de biblioteca con películas, series, episodios, valoraciones, días activos y actividad mensual.
- [x] Calendario visual por días con navegación mensual y detalle de visionados.
- [ ] Completar perfiles públicos de amigos y carga gestionada de fotos (actualmente se admite URL).
- [x] Importación voluntaria desde CSV/JSON genérico y ZIP con revisión previa; reconoce estructuras comunes de Letterboxd, IMDb, Trakt y exportaciones de seguimiento de series.\n- [x] Importador: ampliar alias CSV y reconocer filas sintéticas de episodios/estados de SeriesGuide, Moviebase y estados Simkl comunes.
- [ ] Validar los formatos con exportaciones reales de Simkl, SeriesGuide y Moviebase.
- [ ] Exportación avanzada de datos e imágenes (la copia JSON ya está disponible).
- [x] Tier Lists S/A/B/C/D con clasificación por título y reordenación manual accesible.
- [x] Exportación de tier lists a PNG en la galería (límite actual de 120 títulos por imagen).
- [x] Reordenación táctil de listas con controles de accesibilidad por flechas.
- [ ] Validar notificaciones, widget y actualizador en dispositivos reales y revisar todos los estados de permisos/instalación.
- [ ] Migrar y probar el resto de ajustes, enlaces, permisos y flujos de sistema.
- [ ] Pruebas de sincronización concurrente y resolución de conflictos.
- [ ] Paridad funcional, pruebas en dispositivo y publicación.

## Seguridad y datos
La app usa la clave publishable de Supabase (no la clave `service_role`). El acceso a filas debe seguir protegido por RLS. La migración no ejecuta borrados ni cambios de esquema.

## Estado de lanzamiento
La rama `migration/kotlin-compose` ya arranca directamente en Compose y no contiene código Java ni WebView. Aún no se considera lista para distribución: faltan importadores externos, paridad de varias pantallas y validación en dispositivo. El CI del commit más reciente debe quedar en verde antes de considerar validada esta revisión. Se han añadido pruebas unitarias para cálculos de estadísticas y formatos de importación; los flujos que dependen de TMDB/Supabase todavía requieren pruebas funcionales en un dispositivo real. No se ha modificado `main` ni publicado una release.

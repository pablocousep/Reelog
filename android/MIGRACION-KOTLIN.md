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
- [x] Historial de visionados: varios registros por título; editar fecha y nota del último registro sin reescribir visionados anteriores.
- [x] Copia de seguridad JSON: importación combinada y exportación desde Ajustes.
- [x] Notificaciones nativas de episodios, temporadas y estrenos, con activación opcional.
- [x] Widget de episodios alimentado por la biblioteca.
- [x] Actualizador de APK de GitHub integrado en Ajustes de la variante GitHub.
- [x] Enlaces desde notificaciones y widget a fichas Compose.
- [x] Módulo social nativo: perfiles, avatar comprimido desde la galería, búsqueda, solicitudes, amistades, bloqueo/desbloqueo, denuncias, actividad y recomendaciones recibidas.
- [x] Interacciones en actividad de amigos: me gusta, comentarios y respuestas.
- [x] Repositorio social con operaciones de aceptar/eliminar amistades, bloquear, denunciar y enviar recomendaciones.
- [x] Workflow de CI aislado para compilar la rama sin publicar ni sobrescribir releases.
- [x] CI compila también el APK GitHub Release y el AAB Play Release (sin publicar), además de las variantes debug y pruebas unitarias.
- [x] El flujo inicial no pregunta por la aplicación anterior ni fuerza importación.
- [x] Al cerrar sesión o eliminar la cuenta se cancelan las notificaciones programadas y visibles, se limpian sus seguimientos, instantáneas y datos del widget, y se invalidan comprobaciones en segundo plano en curso para evitar mostrar información de otra cuenta.
- [x] Cierre de sesión: revocación remota de la sesión Supabase cuando hay conectividad y limpieza local garantizada aunque el dispositivo esté sin conexión.
- [x] Recuperación de contraseña nativa: solicitud de enlace, recepción del deep link `reelog://auth`, restauración temporal de sesión y actualización de contraseña.
- [x] Al entrar desde un enlace de recuperación se limpian antes los datos de notificaciones de la cuenta que estuviera activa.
- [x] Al iniciar sesión se combina la biblioteca local de invitado con la cuenta; los datos de cuenta prevalecen en conflictos y la copia de invitado se conserva hasta completar la sincronización.
- [x] Si Android detiene el JobService de notificaciones, se invalida la comprobación en curso para impedir que publique resultados tardíos.

## Pendiente para paridad funcional
- [x] Catálogo TMDB: paginación, búsqueda y filtros de tipo, año, nota mínima, orden, duración máxima y plataformas en España.
- [x] Listas normales y tier lists S/A/B/C/D con orden manual mediante controles nativos.
- [x] Diario: edición y eliminación individual de registros antiguos.
- [x] Biblioteca: filtros por estado, tipo de contenido, valoración mínima, texto y orden por título, valoración o fecha de visionado.
- [x] Biblioteca: exportación parcial de títulos en JSON con sus datos asociados.
- [x] Revisión de alcance: la versión web no ofrece etiquetas personalizadas de biblioteca; las etiquetas de ficha son metadatos/géneros TMDB. No se añade un sistema distinto solo en Android.
- [x] Series: progreso total y por temporada, protección de títulos de episodios con escudo anti-spoilers y siguiente episodio anunciado cuando TMDB lo proporciona.
- [x] Calendario de series: próximos episodios de títulos seguidos, estrenados futuros y escudo de spoilers.
- [x] Calendario de cine: estrenos próximos y películas pendientes con fecha futura.
- [x] Estadísticas nativas de biblioteca con películas, series, episodios, valoraciones, días activos y actividad mensual.
- [x] Resumen anual nativo: selector de año, visionados, episodios, series destacadas, películas mejor valoradas, géneros, actividad mensual e imagen compartible.
- [x] Compatibilidad del resumen anual con bibliotecas antiguas que solo conservan `watchedAt` y no tienen aún diario completo.
- [x] Fichas nativas de actores, directores y creadores desde el reparto: biografía, filmografía por actuación/dirección y navegación a películas o series.
- [x] Pruebas unitarias de filtrado de filmografía, deduplicación, orden de popularidad y créditos de dirección.
- [x] Calendario visual por días con navegación mensual y detalle de visionados.
- [x] Ficha pública nativa de amigos: avatar, nombre, usuario, contadores de biblioteca/episodios y diario reciente.
- [x] Privacidad social alineada con la web: perfiles y biblioteca de amigos sujetos a amistad aceptada y políticas RLS; la versión web no ofrece un selector de perfil público/privado.
- [x] Importación voluntaria desde CSV/JSON genérico y ZIP con revisión previa; reconoce estructuras comunes de Letterboxd, IMDb, Trakt y exportaciones de seguimiento de series.
- [x] Importar varias filas de visionado mantiene cada entrada del diario y la reimportación del mismo evento no duplica el registro.
- [x] Importador JSON: reconocer exports separados de SeriesGuide (películas/series, temporadas, episodios, fechas epoch y favoritos) y Simkl (arrays movies/shows/anime, anime movies y estados básicos) con fixtures representativos.
- [x] Importador CSV: alias de columnas, favoritos, estados Simkl, `LastEpWatched` y `WatchedDate` mes-día-año.
- [ ] Validar los formatos con exportaciones reales de Simkl, SeriesGuide y Moviebase; los fixtures no sustituyen archivos originales de usuario.
- [x] Exportación de una selección de títulos como copia JSON parcial, conservando el diario, episodios, valoraciones, favoritos y estados asociados. Las listas personalizadas solo se incluyen cuando todos sus títulos están en la selección.
- [x] Exportación de estadísticas como PNG con contadores, distribución de valoraciones y actividad mensual.
- [x] Exportación del diario mensual como PNG con títulos, fechas, notas y valoraciones.
- [x] Tier Lists S/A/B/C/D con clasificación por título y reordenación manual accesible.
- [x] Exportación de tier lists a PNG en la galería (límite actual de 120 títulos por imagen).
- [x] Reordenación táctil de listas con controles de accesibilidad por flechas.
- [x] Check-in nativo persistente para películas y episodios con pausa, reanudación y finalización.
- [x] Encuestas de episodio con reacción y MVP del reparto.
- [ ] Validar notificaciones, widget, check-in y actualizador en dispositivos reales y revisar permisos/instalación.
- [x] Ajustes nativos: enlaces a política de privacidad y condiciones, y eliminación de cuenta con confirmación escrita mediante `delete_my_account`.
- [ ] Validar en dispositivos reales permisos, instalación/actualización y flujos de sistema.
- [x] Pruebas unitarias del merge de tres vías: colecciones, valoraciones/episodios, preferencias, orden del Inicio, diario, listas y eventos; los cambios remotos independientes se conservan y gana el cambio local en conflictos de la misma clave.
- [x] Reintentos automáticos acotados para conflictos de revisión, recargando el estado remoto y volviendo a ejecutar el merge; no se reintentan errores de red/autenticación.
- [ ] Validar carreras reales con dos dispositivos y cambios simultáneos en Supabase.
- [ ] Paridad funcional completa, pruebas en dispositivo y publicación.

## Identidad visual nativa

La interfaz Compose adopta los tokens de diseño de la web Reelog, en lugar de la paleta por defecto de Material:

- [x] Fondo negro `#000000`, superficies `#141414` / `#1F1F1F`, bordes `#2A2A2A`, texto secundario `#A1A1A6` y coral `#FF453A`; azul `#0A84FF` queda como color secundario.
- [x] Lienzo principal centrado con el mismo ancho máximo de 480 px que la web.
- [x] Barra superior fija: avatar, búsqueda y acciones con las dimensiones de la web; fondo degradado y controles translúcidos según el tratamiento visual actual.
- [x] Inicio con los módulos configurables de la web, destacado panorámico, carruseles horizontales, pósteres 2:3 e insignias de valoración; sin bloques adicionales que alteren la composición original.
- [x] Transición de aparición de 450 ms en imágenes de póster y destacado para aproximar el fundido de la web.
- [x] Recomendaciones de amigos presentadas en tarjetas verticales con póster 2:3 y texto secundario, en lugar de tarjetas anchas solo de texto.
- [x] Navegación inferior flotante con fondo carbón, contorno discreto, indicador activo e iconos vectoriales propios.
- [x] Cuadrículas de pósteres en Películas y Biblioteca con proporciones, separación, títulos truncados e insignias de valoración; la selección para exportar solo aparece al entrar en modo Seleccionar.
- [x] Fichas de películas/series con cabecera panorámica, degradado y contenido desplazable.
- [x] Fichas de actores/directores con cabecera de perfil y filmografía en tarjetas oscuras.
- [x] Campos de texto, chips, interruptores, casillas, barras de progreso y controles deslizantes con la paleta Reelog.
- [x] Tarjetas, controles y grupos de Ajustes con radios, bordes y contraste coherentes.
- [ ] Revisión visual final en un dispositivo Android real (capturas comparadas con la web, tamaños compactos y tablet).

## Seguridad y datos
La app usa la clave publishable de Supabase (no la clave `service_role`). El acceso a filas debe seguir protegido por RLS. La migración no ejecuta borrados ni cambios de esquema.

## Estado de lanzamiento
La rama `migration/kotlin-compose` arranca directamente en Compose y no contiene código Java ni WebView. La rama auxiliar de esta PR incorpora las fichas de personas, el resumen anual y la ampliación de pruebas de series, sincronización e importadores. Los workflows de CI de cada nuevo commit se comprueban antes de considerar validada la integración; el último conjunto de cambios todavía está pendiente de sus ejecuciones finales. Siguen pendientes las pruebas en dispositivos reales, validar exportaciones originales de Simkl, SeriesGuide y Moviebase y comprobar carreras reales con dos dispositivos y Supabase. No se ha modificado `main` ni publicado una release.

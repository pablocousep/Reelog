# Reelog Android · migración nativa

La versión web se mantiene independiente. Esta rama inicia la sustitución progresiva del contenedor WebView por Kotlin y Jetpack Compose.

## Decisiones de producto
- No mostrar el onboarding que pregunta si el usuario viene de otra aplicación.
- No solicitar datos de origen/importación durante el primer inicio.
- La importación de bibliotecas será voluntaria y accesible desde la app.
- Mantener Supabase como backend compartido con la versión web.

## Estado
- [x] Kotlin y Jetpack Compose configurados.
- [x] Nueva Activity nativa Compose como punto de entrada.
- [x] Primera pantalla nativa sin cuestionario de procedencia.
- [ ] Autenticación Google y correo conectada a Supabase.
- [ ] Repositorios y sincronización de bibliotecas.
- [ ] Migración de pantallas y funcionalidades.
- [ ] Migración de widgets, notificaciones e importadores.
- [ ] Pruebas de paridad funcional y publicación.

La pantalla actual es un esqueleto de migración, no una versión funcional completa.

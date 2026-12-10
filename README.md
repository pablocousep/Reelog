# Reelog

**Reelog es un producto de [TosyLabs](https://tosylabs.com/).** Consulta la [ficha oficial de Reelog](https://tosylabs.com/products/reelog/).

App para llevar el seguimiento de películas y series: pendientes, vistas (con fecha), favoritos, listas, valoraciones, progreso por episodios, calendario de estrenos y novedades de lo que sigues. Gratis y sin anuncios. Proyecto personal y no comercial.

- **Web:** https://reelog.netlify.app/
- **Android:** aplicación nativa en Kotlin + Jetpack Compose. La versión Android ya no utiliza WebView; la web se mantiene como aplicación independiente.

## Qué incluye

- Cuenta con Google o correo y sincronización entre dispositivos (Supabase); funciona también sin conexión y sin cuenta.
- Introducción inicial sin preguntas sobre aplicaciones anteriores ni importaciones obligatorias.
- Importar voluntariamente desde Letterboxd, IMDb, TV Time, Trakt, Simkl, SeriesGuide, Moviebase o un CSV propio, con revisión antes de añadir.
- Escudo anti-spoilers, Inicio personalizable con recomendaciones «Para ti» y check-in «Viendo ahora».
- Listas con orden manual, tier lists exportables a imagen y portada propia.
- «Dónde ver» en España y filtros por plataforma y duración.
- Reacción y MVP de cada episodio, actividad y estadísticas.

## Estructura

```
index.html               La app web completa (HTML + CSS + JS, sin dependencias)
privacidad.html          Política de privacidad
condiciones.html         Condiciones de uso
manifest.webmanifest     Manifiesto para instalar la web como PWA
sw.js                    Service worker de la web
icon.svg, logo-r.svg     Logotipo en vectores
icon-*.png               Iconos de la web
netlify.toml             Publicación en Netlify (solo la web)
supabase/schema.sql      Esquema compartido, reglas RLS y borrado de cuenta
android/                 Aplicación Android nativa (Kotlin + Jetpack Compose)
  app/src/main/java/io/github/pablocousep/reelog/
    ReelogActivity.kt    Activity Compose y navegación nativa
    data/                Repositorios TMDB, Supabase, biblioteca, sincronización e importación
    Notifier.kt          Notificaciones de episodios y estrenos
    NextWidget.kt        Widget de la pantalla de inicio
    CheckService.kt      Tarea periódica del sistema (JobScheduler)
    Updater.kt           Actualizador de APK para la variante GitHub
  app/src/main/res/      Recursos, iconos, temas y widget
  gradlew                Wrapper de Gradle
.github/workflows/       CI de Android nativo y publicación de APK
tools/                   Scripts de mantenimiento y publicación
```

## Migración Android

El desarrollo nativo se realiza en la rama `migration/kotlin-compose`. La rama `main` y la web permanecen independientes hasta completar la validación y la paridad funcional.

La app nativa conserva el backend y las cuentas existentes de Supabase. La importación de bibliotecas es opcional y está disponible desde Ajustes; no se fuerza durante el primer inicio.

Consulta el estado detallado, las pruebas pendientes y los criterios de lanzamiento en [android/MIGRACION-KOTLIN.md](android/MIGRACION-KOTLIN.md).

## Atribución

Este producto utiliza la API de TMDB pero no está avalado ni certificado por TMDB. Notas de IMDb obtenidas a través de OMDb; disponibilidad en plataformas de JustWatch.

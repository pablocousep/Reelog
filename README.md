# LogEmAll

**LogEmAll (antes Reelog) es un producto de [TosyLabs](https://tosylabs.com/).** Consulta su [ficha oficial](https://tosylabs.com/products/reelog/).

App para llevar el seguimiento de series, películas, anime, juegos y libros: pendientes, terminados (con fecha), favoritos, listas, valoraciones, progreso por episodios, calendario de estrenos y novedades de lo que sigues. Gratis y sin anuncios. Proyecto personal y no comercial.

- **Web:** https://reelog.netlify.app/
- **Android:** app nativa en Kotlin y Jetpack Compose con la misma interfaz que la web, más notificaciones, widgets, icono a elegir (crema o negro) e icono temático de Material You. Usa los mismos datos y la misma cuenta que la web.

## Qué incluye

- Cuenta con Google o correo y sincronización entre dispositivos (Supabase); funciona también sin conexión y sin cuenta.
- Introducción para quien abre la app por primera vez.
- Importar desde Letterboxd, IMDb, TV Time, Trakt, Simkl, SeriesGuide, Moviebase o un CSV propio, con revisión antes de añadir.
- Escudo anti-spoilers, Inicio personalizable con recomendaciones «Para ti» y check-in «Viendo ahora».
- Listas con orden manual, tier lists exportables a imagen y portada propia.
- «Dónde ver» en España y filtros por plataforma y duración.
- Reacción y MVP de cada episodio, actividad y estadísticas.

## Estructura

```
index.html               La web completa (HTML + CSS + JS, sin dependencias)
privacidad.html          Política de privacidad
condiciones.html         Condiciones de uso
manifest.webmanifest     Manifiesto para instalar la web como app (PWA)
sw.js                    Service worker: abre la app aunque no haya red
icon.svg, logo.svg       Logotipo en vectores (icono crema / la L blanca, sin fondo)
rotulo.svg               El nombre dibujado a trazo
icon-*.png               Iconos de la web
netlify.toml             Publicación en Netlify (solo la web)
supabase/schema.sql      Base de datos: biblioteca por usuario, reglas de acceso y borrado de cuenta
android/                 Proyecto de Android Studio (Kotlin + Jetpack Compose)
  app/src/main/java/io/github/pablocousep/reelog/
    AppActivity.kt       Arranque, archivos, enlaces reelog:// (Google) y migración de los datos del WebView
    data/                Biblioteca (mismo JSON que la web), TMDB, OMDb, plataformas, novedades y Supabase
    ui/                  Pantallas (Inicio, Series, Películas, Actividad, Biblioteca, ficha) y hojas
    Notifier.kt          Comprueba en TMDB lo que sigues y muestra las notificaciones
    NextWidget.kt        Widget de la pantalla de inicio: siguiente episodio y búsqueda
    CheckService.kt      Tarea periódica del sistema (JobScheduler), cada ~4 horas
    AppIcon.kt           Elegir el icono de la app: crema o negro
    Updater.kt           Actualizador del APK de GitHub (solo variante «github»)
  app/src/main/res/      Icono adaptable y monocromo (vectores), widget
  app/reelog.keystore    Clave de firma (misma firma en todas las versiones)
.github/workflows/       Compila el APK en GitHub Actions y lo publica en Releases
tools/logo/              El logo y el script que saca todos los iconos (web, Android y Google Play)
tools/repack*.py         Scripts antiguos para reempaquetar el APK del WebView (ya no se usan)
```

## Atribución

Este producto utiliza la API de TMDB pero no está avalado ni certificado por TMDB. Notas de IMDb obtenidas a través de OMDb; disponibilidad en plataformas de JustWatch.

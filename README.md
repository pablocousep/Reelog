# Reelog

**Reelog es un producto de [TosyLabs](https://tosylabs.com/).** Consulta la [ficha oficial de Reelog](https://tosylabs.com/products/reelog/).

App para llevar el seguimiento de películas y series: pendientes, vistas (con fecha), favoritos, listas, valoraciones, progreso por episodios, calendario de estrenos y novedades de lo que sigues. Gratis y sin anuncios. Proyecto personal y no comercial.

- **Web:** https://reelog.netlify.app/
- **Android:** APK con la misma app dentro de un WebView, más notificaciones, widget e icono temático de Material You.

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
index.html               La app completa (HTML + CSS + JS, sin dependencias): web y contenido del APK
privacidad.html          Política de privacidad
condiciones.html         Condiciones de uso
manifest.webmanifest     Manifiesto para instalar la web como app (PWA)
sw.js                    Service worker: abre la app aunque no haya red
icon.svg, logo-r.svg     Logotipo en vectores (con fondo / solo la R)
icon-*.png               Iconos de la web
netlify.toml             Publicación en Netlify (solo la web)
supabase/schema.sql      Base de datos: biblioteca por usuario, reglas de acceso y borrado de cuenta
android/                 Proyecto de Android Studio (Java, sin librerías externas)
  app/src/main/java/io/github/pablocousep/reelog/
    MainActivity.java    WebView, botón atrás, archivos, inicio de sesión con Google y puente
                         JavaScript ↔ Android (window.ReelogNative)
    Notifier.java        Comprueba en TMDB lo que sigues y muestra las notificaciones
    NextWidget.java      Widget de la pantalla de inicio: siguiente episodio y búsqueda
    CheckService.java    Tarea periódica del sistema (JobScheduler), cada ~4 horas
  app/src/main/res/      Icono adaptable y monocromo (vectores), widget
  app/reelog.keystore    Clave de firma (misma firma en todas las versiones)
.github/workflows/       Compila el APK en GitHub Actions y lo publica en Releases
tools/                   Scripts para reempaquetar y firmar el APK sin Android Studio
```

## Atribución

Este producto utiliza la API de TMDB pero no está avalado ni certificado por TMDB. Notas de IMDb obtenidas a través de OMDb; disponibilidad en plataformas de JustWatch.

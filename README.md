# Reelog

*(antes Cinevault)*

App para llevar el seguimiento de películas y series: pendientes, vistas (con fecha), favoritos, listas, valoraciones, progreso por episodios, calendario de estrenos y novedades de lo que sigues. Datos en tiempo real de TMDB y notas de IMDb (vía OMDb).

- **Web:** https://reelog.netlify.app/ (publicada con Netlify desde `main`; `netlify.toml` sube solo la web, sin la carpeta `android/`)
- **Android:** APK con la misma app dentro de un WebView, más notificaciones del sistema.

Proyecto personal y no comercial.

## Qué incluye (todo gratis y sin anuncios)

- **Importar desde otras apps** (Ajustes → Exportar / importar datos → *Traer desde otra app*): Letterboxd (.zip o .csv), IMDb (valoraciones, watchlist y listas), TV Time (exportación de datos), Trakt (.json), Simkl, SeriesGuide, Moviebase u otra hoja CSV con título/año o ids de TMDB, IMDb o TVDB. Antes de añadir nada se muestra la lista de coincidencias para revisarla; no borra lo que ya tienes.
- **Escudo anti-spoilers**: los títulos de los episodios que no has visto aparecen difuminados (y las novedades no dicen cómo se llaman). Se desactiva en Ajustes o con «Mostrar» en cada serie.
- **Inicio a tu gusto**: reordena (arrastrando) y oculta los bloques de Inicio en Ajustes → Personalizar Inicio. Incluye el bloque «Para ti», con recomendaciones a partir de lo que ves y valoras.
- **Viendo ahora (check-in)**: en la ficha, «Viendo ahora» abre una barra con cuenta atrás, hora a la que acaba, pausa y ✓ para marcarlo como visto (película o siguiente episodio).
- **Listas**: orden manual arrastrando, **tier lists** (S/A/B/C/D, arrastrar o tocar y elegir fila) con exportación a imagen PNG, y portada personalizada (una carátula o una foto propia).
- **Dónde ver**: plataformas en España en cada ficha y filtros de Explorar por plataforma y duración máxima, combinables con género, año y nota.
- **Valorar cada episodio**: al marcar un episodio, reacción rápida y MVP (personaje) del episodio; se ven en la lista de episodios y en Estadísticas.
- **Estadísticas**: horas y días vistos, actividad de los últimos 12 meses, reparto de tus puntuaciones, géneros y tus MVP.
- **APK**: widget «A continuación» con el siguiente episodio de tus series y botón de búsqueda; la copia de datos y las tier lists se guardan en Descargas / Imágenes (carpeta Reelog).

- **Sincronizar entre dispositivos** (Ajustes → Sincronizar entre dispositivos): cuenta con correo y contraseña en Supabase. Los datos siguen en el dispositivo (funciona sin conexión) y se fusionan con la nube a los pocos segundos de cada cambio, al abrir la app y cada 5 minutos; si dos dispositivos cambian cosas a la vez, se juntan los cambios de ambos.

### Activar la sincronización (Supabase)

1. Crea un proyecto gratis en https://supabase.com.
2. En **SQL Editor → New query**, pega el contenido de `supabase/schema.sql` y pulsa **Run**.
3. En **Project Settings → API** copia la *Project URL* y la clave **anon / publishable** y ponlas en `index.html` (`const SB_URL="…",SB_KEY="…";`). Esa clave es pública por diseño (los datos los protegen las reglas RLS del esquema). **Nunca** pongas la clave `service_role`.
4. En **Authentication → URL Configuration**, pon `https://reelog.netlify.app/` como *Site URL* (adonde lleva el enlace de confirmación del correo).

Mientras `SB_URL` esté vacío, la opción no aparece en Ajustes.

### Entrar con Google

El botón «Continuar con Google» aparece solo cuando el proveedor Google está activado en Supabase:

1. En https://console.cloud.google.com crea un proyecto, configura la **pantalla de consentimiento OAuth** (tipo *Externo*, nombre Reelog, tu correo) y publícala.
2. En **APIs y servicios → Credenciales → Crear credenciales → ID de cliente de OAuth**, tipo **Aplicación web**. En *URI de redireccionamiento autorizados* pon `https://dyxuvlfmzaoeezchatlv.supabase.co/auth/v1/callback`. Copia el *ID de cliente* y el *Secreto*.
3. En Supabase, **Authentication → Sign In / Providers → Google**: actívalo y pega el ID y el secreto.
4. En Supabase, **Authentication → URL Configuration → Redirect URLs**, añade `https://reelog.netlify.app/` y `reelog://auth` (la vuelta al APK).

En el APK, Google no permite iniciar sesión dentro de la app, así que se abre el navegador del móvil y, al terminar, vuelve a Reelog con el enlace `reelog://auth`.

Sincronizar con Trakt.tv necesitaría registrar la app en Trakt (OAuth con client id/secret) y un servidor que guarde el secreto; por ahora Trakt se puede traer importando su exportación .json.

## Estructura

```
index.html               La app completa (HTML + CSS + JS, sin dependencias). Es la versión web
                         y también la que va dentro del APK.
manifest.webmanifest     Manifiesto para instalar la web como app (PWA)
sw.js                    Service worker: abre la app aunque no haya red
icon-*.png               Iconos
android/                 Proyecto de Android Studio (Java, sin librerías externas)
  app/src/main/java/io/github/pablocousep/reelog/
    MainActivity.java    WebView a pantalla completa, botón atrás, selector de archivos
                         y puente JavaScript ↔ Android (window.ReelogNative): notificaciones,
                         widget y guardar archivos en Descargas / Imágenes
    Notifier.java        Comprueba en TMDB lo que sigues y muestra las notificaciones
    NextWidget.java      Widget de la pantalla de inicio: siguiente episodio y búsqueda
    CheckService.java    Tarea periódica del sistema (JobScheduler), cada ~4 horas
  app/reelog.keystore Clave de firma compartida (misma firma en todas las versiones)
.github/workflows/       Compila el APK en GitHub Actions y lo publica en Releases
tools/                   Scripts para reempaquetar y firmar el APK sin Android Studio
```

## Abrir y probar en Android Studio

1. Clona el repositorio:
   ```
   git clone https://github.com/pablocousep/Reelog.git
   ```
2. En Android Studio: **File → Open** y elige la carpeta **`android`** (no la raíz del repositorio).
3. Espera a que termine el *Gradle sync* (la primera vez descarga Gradle 8.9 y el plugin de Android). Si Android Studio propone actualizar el plugin de Android (AGP), puedes aceptarlo.
4. Conecta el móvil con la depuración USB activada (o crea un emulador) y pulsa **Run ▶**.

No hace falta copiar nada a mano: al compilar, Gradle mete `index.html`, `manifest.webmanifest` e `icon-192.png` de la raíz dentro del APK (tarea `copyWebApp`). Para cambiar la interfaz, edita `index.html` y vuelve a darle a Run.

Para ver errores de la parte nativa, abre **Logcat** y filtra por `io.github.pablocousep.reelog`. Si la app se cierra por un fallo, el motivo también aparece en **Ajustes** dentro de la app (toca el aviso para copiarlo).

El APK de depuración usa la misma firma que el de GitHub, así que se instala encima sin perder los datos.

## Probar la web en el ordenador

Abre `index.html` con un servidor local, por ejemplo:

```
python3 -m http.server 8000
```

y entra en http://localhost:8000.

## Atribución

Este producto utiliza la API de TMDB pero no está avalado ni certificado por TMDB. Notas de IMDb obtenidas a través de OMDb.

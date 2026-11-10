# Cinevault

App para llevar el seguimiento de películas y series: pendientes, vistas (con fecha), favoritos, listas, valoraciones, progreso por episodios, calendario de estrenos y novedades de lo que sigues. Datos en tiempo real de TMDB y notas de IMDb (vía OMDb).

- **Web:** https://pablocousep.github.io/cinevault/
- **Android:** APK con la misma app dentro de un WebView, más notificaciones del sistema.

Proyecto personal y no comercial.

## Estructura

```
index.html               La app completa (HTML + CSS + JS, sin dependencias). Es la versión web
                         y también la que va dentro del APK.
manifest.webmanifest     Manifiesto para instalar la web como app (PWA)
sw.js                    Service worker: abre la app aunque no haya red
icon-*.png               Iconos
android/                 Proyecto de Android Studio (Java, sin librerías externas)
  app/src/main/java/io/github/pablocousep/cinevault/
    MainActivity.java    WebView a pantalla completa, botón atrás, selector de archivos
                         y puente JavaScript ↔ Android (window.CinevaultNative)
    Notifier.java        Comprueba en TMDB lo que sigues y muestra las notificaciones
    CheckService.java    Tarea periódica del sistema (JobScheduler), cada ~4 horas
  app/cinevault.keystore Clave de firma compartida (misma firma en todas las versiones)
.github/workflows/       Compila el APK en GitHub Actions y lo publica en Releases
tools/                   Scripts para reempaquetar y firmar el APK sin Android Studio
```

## Abrir y probar en Android Studio

1. Clona el repositorio:
   ```
   git clone https://github.com/pablocousep/cinevault.git
   ```
2. En Android Studio: **File → Open** y elige la carpeta **`android`** (no la raíz del repositorio).
3. Espera a que termine el *Gradle sync* (la primera vez descarga Gradle 8.9 y el plugin de Android). Si Android Studio propone actualizar el plugin de Android (AGP), puedes aceptarlo.
4. Conecta el móvil con la depuración USB activada (o crea un emulador) y pulsa **Run ▶**.

No hace falta copiar nada a mano: al compilar, Gradle mete `index.html`, `manifest.webmanifest` e `icon-192.png` de la raíz dentro del APK (tarea `copyWebApp`). Para cambiar la interfaz, edita `index.html` y vuelve a darle a Run.

Para ver errores de la parte nativa, abre **Logcat** y filtra por `io.github.pablocousep.cinevault`. Si la app se cierra por un fallo, el motivo también aparece en **Ajustes** dentro de la app (toca el aviso para copiarlo).

El APK de depuración usa la misma firma que el de GitHub, así que se instala encima sin perder los datos.

## Probar la web en el ordenador

Abre `index.html` con un servidor local, por ejemplo:

```
python3 -m http.server 8000
```

y entra en http://localhost:8000.

## Atribución

Este producto utiliza la API de TMDB pero no está avalado ni certificado por TMDB. Notas de IMDb obtenidas a través de OMDb.

# LogEmAll (antes Reelog): tareas pendientes desde el navegador

Usa este archivo como prompt en un chat local de Claude Code (app de escritorio) que tenga acceso al navegador (Claude in Chrome o el navegador de la app).

## Contexto

LogEmAll (se llamaba Reelog hasta diciembre de 2026) es una app para llevar la cuenta de películas, series, anime, juegos y libros: web + app nativa de Android. Lo de abajo es de noviembre de 2026, con el nombre de entonces.

- **Código:** repositorio privado de GitHub `pablocousep/LogEmAll` (antes `Reelog` y `cinevault`), rama `main`.
- **Web:** https://reelog.netlify.app, publicada en Netlify desde la carpeta `dist` (ver `netlify.toml`).
- **Base de datos y cuentas:** Supabase, proyecto `dyxuvlfmzaoeezchatlv` (https://dyxuvlfmzaoeezchatlv.supabase.co). Inicio de sesión con correo y con Google.
- **Google Cloud:** proyecto nuevo «Reelog» (cliente OAuth para el inicio de sesión con Google). El proyecto antiguo «Cinevault» (`cinevault-514418`) ya no se usa.
- **Correo de contacto público:** logemall@proton.me (los correos automáticos siguen saliendo por Brevo desde el Gmail).
- **Archivos del repo que necesitas:**
  - `supabase/correos.md`: plantillas de correo en español.
  - `supabase/schema.sql`: la base de datos (ya aplicada, no hace falta volver a ejecutarla).
  - `play/ficha-google-play.md`, `play/icono-512.png`, `play/grafico-destacado.png`: ficha de Google Play.
  - `privacidad.html`, `condiciones.html`: en la web se sirven como `/privacidad`, `/condiciones` y `/eliminar-cuenta`.

## Normas

1. **No escribas contraseñas, códigos 2FA ni datos de pago.** Si una página los pide, para y avísame para que lo haga yo.
2. **Pídeme confirmación antes de cualquier cosa que no se pueda deshacer:** borrar proyectos, releases o tokens, enviar a revisión o publicar.
3. **No copies claves secretas** en el chat ni en el repo (service_role de Supabase, client secret de Google, tokens). La clave publicable de Supabase y el client ID sí pueden aparecer.
4. **No cambies ajustes de seguridad** (visibilidad de sitios, SSO, políticas RLS) salvo que esté en esta lista.
5. **Trabaja en una pestaña nueva**, no en las que yo tenga abiertas.
6. Al terminar cada tarea, márcala aquí como hecha (✅) o explica por qué no se pudo.

## Tareas

### 1. Supabase: plantillas de correo — ✅ hecha
> SMTP propio configurado con Brevo (remitente pablocousep@gmail.com, nombre «Reelog»). Pegadas y guardadas las 5 plantillas (asunto y HTML) y comprobado tras recargar. Límite de correos: 30/h (Brevo gratis: 300/día), sin cambios.

Supabase → proyecto `dyxuvlfmzaoeezchatlv` → **Authentication → Emails → Templates**.

En cada plantilla de `supabase/correos.md`:
- pega el **Subject**;
- en **Message body**, vista *Source*, sustituye todo por el HTML;
- pulsa **Save**.

Las plantillas son: Confirm signup, Reset Password, Change Email Address, Magic Link e Invite user. No toques las variables `{{ .ConfirmationURL }}`, `{{ .Email }}` y `{{ .NewEmail }}`.

### 2. Supabase: URLs de redirección — ✅ hecha
> Site URL cambiada a `https://reelog.netlify.app` (sin barra final). Añadida `https://reelog.netlify.app/**`. Se conservan `reelog://auth` y `https://reelog.netlify.app/`.
**Authentication → URL Configuration**:
- **Site URL:** `https://reelog.netlify.app`
- **Redirect URLs:** deben estar `reelog://auth` y `https://reelog.netlify.app/**`. Añade la que falte, sin borrar las demás.

### 3. Supabase: contraseñas filtradas — ⚠️ no activada (es de pago)
> «Prevent use of leaked passwords» solo está en el plan Pro; no se ha activado. Advisors: seguridad → el aviso intencionado de `delete_my_account` y el de contraseñas filtradas; rendimiento → sin avisos.
**Authentication → Sign In / Providers** (o **Attack Protection**): activa «Leaked password protection» si existe en el plan actual. Si es de pago, no lo actives y avísame.

Después, en **Advisors**, revisa los avisos de seguridad y de rendimiento. Es normal que salga uno sobre la función `delete_my_account` (SECURITY DEFINER): es intencionado, no lo cambies.

### 4. Google Search Console — ✅ hecha
> El archivo carga (200) y la propiedad `https://reelog.netlify.app/` quedó verificada con el método «Archivo HTML» (cuenta pablocousep@gmail.com). No borres ese archivo.
https://search.google.com/search-console → propiedad `https://reelog.netlify.app/` → **Verificar**.

El archivo de verificación `google20a04cb3b36e8004.html` ya está publicado en la web. Comprueba antes que https://reelog.netlify.app/google20a04cb3b36e8004.html carga.

### 5. Google Cloud: publicar la app y verificar la marca — ⚠️ a medias
> Branding (proyecto `reelog-app`): todos los datos coinciden (logo ya subido; dominios `reelog.netlify.app` y `dyxuvlfmzaoeezchatlv.supabase.co`). App pasada a **En producción**. La verificación de la marca se envió y **falló** por: (1) la página principal no constaba como tuya (se verificó en Search Console minutos antes; Google pide esperar 24 h) y (2) el nombre «Reelog» no se encontró en la página principal: la web es una SPA y el HTML estático no muestra el nombre ni un enlace a la privacidad. Ya está añadido en `index.html` (bloque estático con «Reelog», descripción y enlaces a privacidad, condiciones y eliminar cuenta, más metadatos; el onboarding muestra también el nombre «Reelog» bajo el logo). Desplegado. Reintento del 13-nov (09:45): el problema del nombre ya no aparece; solo queda «la página principal no está registrada a tu nombre» porque aún no habían pasado 24 h desde Search Console. **Falta:** pulsar otra vez «Verificar la marca» → «Corregí los problemas» a partir del 13-nov por la tarde.
Proyecto **Reelog** → **Google Auth Platform**.

En **Branding**, comprueba estos datos y corrige los que no coincidan:
- **Nombre:** Reelog
- **Correo de asistencia:** pablocousep@gmail.com
- **Logotipo:** `play/icono-512.png` (si ya hay uno, déjalo)
- **Página principal:** https://reelog.netlify.app
- **Política de privacidad:** https://reelog.netlify.app/privacidad
- **Condiciones:** https://reelog.netlify.app/condiciones
- **Dominio autorizado:** `reelog.netlify.app` (y `supabase.co` si lo pide para la URL de vuelta)
- **Correo de contacto del desarrollador:** pablocousep@gmail.com

Luego:
- En **Audience**, pasa la app de «Testing» a **In production** (pídeme confirmación).
- En **Verification Center**, envía la verificación de la marca (pídeme confirmación). Solo se usan los permisos básicos (email, profile, openid), así que no debería pedir revisión de permisos sensibles.

### 6. Google Cloud: borrar el proyecto antiguo — ✅ hecha
> Client ID de Supabase empieza por `1769914864-` = número del proyecto `reelog-app`. `cinevault-514418` (que aparecía con el nombre «Reelog») no tiene clientes OAuth y ya está en «Recursos pendientes de eliminación».
Antes de borrar nada:
- Comprueba en Supabase → Authentication → Providers → Google que el Client ID empieza por `1769914864-`. Si es así, el proyecto nuevo es el que se usa.
- Comprueba que `cinevault-514418` no es el proyecto Reelog.

Después: **IAM y administración → Configuración → Cerrar** el proyecto `cinevault-514418` (pídeme confirmación antes de cerrarlo).

### 7. GitHub: releases antiguas — ✅ nada que borrar
> Solo quedan `v1.0-build23`, `v1.0-build24` y `v1.0-build25` (todas Reelog). Ninguna de Cinevault.
https://github.com/pablocousep/Reelog/releases: borra las releases cuyo nombre o archivos sean de **Cinevault**, por ejemplo `cinevault.apk`. Conserva las de Reelog (`v1.0-build…`) y enséñame la lista antes de borrar.

### 8. Netlify: token temporal — ⏸️ pendiente de tu decisión
> No existe «Claude Reelog»; hay uno llamado «Claude» (creado el 12-nov a las 9:21) y «Antigravity-cli». No se ha borrado ninguno. Último deploy (`main@75d2be3`) publicado en verde y la web carga (200).
https://app.netlify.com/user/applications → **Personal access tokens** → borra «Claude Reelog» (pídeme confirmación).

De paso, en el sitio `reelog`, comprueba que el último deploy está en verde y que https://reelog.netlify.app carga.

### 9. Google Play Console — ⚠️ casi lista (faltan testers)
> - App creada: «Reelog: películas y series», paquete `io.github.pablocousep.reelog`, español (España), gratis.
> - Ficha: descripciones, icono y gráfico destacado subidos (guardada como borrador). Categoría Entretenimiento; contacto pablocousep@gmail.com y https://reelog.netlify.app/.
> - Contenido de la aplicación: las 10 declaraciones completadas (privacidad, anuncios no, sin login restringido, clasificación IARC, público 16-17 y 18+, seguridad de los datos, sin ID de publicidad, no gubernamental, sin finanzas, sin salud).
> - Prueba cerrada «Alpha»: 178 países y versión en borrador con `reelog.aab` **456502 (1.0)** (commit 61ef37c, ya con la parte social).
> - Parte social declarada: clasificación IARC rehecha (interacción de usuarios: sí; bloquear y denunciar: sí; solo amigos: sí → PEGI 3 con «Interacción de usuarios») y seguridad de los datos con «IDs de usuario» (@usuario).
> - Capturas: 7 subidas a la ficha (portada horizontal + 6 verticales de `play/capturas/`, hechas en el emulador con datos de ejemplo). Ficha «Lista para enviar a revisión».
> - **Falta (tú):** la lista de testers (12 durante 14 días). Después: enviar la versión a revisión (confirmación).
La cuenta de desarrollador (25 $ y verificación de identidad) la creo yo. Después:

1. Crea la app «Reelog»: idioma español (España), app, gratuita.
2. Rellena la ficha con `play/ficha-google-play.md` y sube `play/icono-512.png` y `play/grafico-destacado.png`. Las capturas las hago yo desde el móvil.
3. Rellena los formularios de contenido con las respuestas que trae la ficha: privacidad, seguridad de los datos, anuncios (no), clasificación y público objetivo.
4. Crea una **prueba cerrada**, sube `reelog-1.0.aab` (te lo paso yo o sale del último release de GitHub) y añade la lista de testers que te dé. Google pide 12 testers durante 14 días antes de poder publicar.

## Al final
Dame un resumen con lo hecho, lo que falta y lo que necesito hacer yo.

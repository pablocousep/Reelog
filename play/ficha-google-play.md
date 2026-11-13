# Reelog en Google Play: textos y formularios

Todo listo para copiar en Google Play Console. Los límites de caracteres son los de Play.

## Ficha de la tienda

**Nombre de la aplicación** (máx. 30)
```
Reelog: películas y series
```

**Descripción breve** (máx. 80)
```
Sigue tus series y películas, descubre dónde verlas y no te pierdas un episodio.
```

**Descripción completa** (máx. 4000)
```
Reelog es tu diario de cine y series: apunta lo que ves, lleva la cuenta de cada episodio y descubre en qué plataforma puedes ver cada título. Gratis y sin anuncios.

SIGUE TUS SERIES EPISODIO A EPISODIO
• Marca episodios y temporadas como vistos y continúa donde lo dejaste.
• Calendario de próximos episodios y estrenos de lo que sigues.
• Avisos cuando sale un episodio nuevo, se anuncia una temporada o se estrena una película.
• Escudo anti-spoilers: los títulos y sinopsis de lo que no has visto aparecen difuminados.

SABE DÓNDE VERLO
• Disponibilidad en Netflix, Prime Video, Disney+, HBO Max, Movistar Plus+, Filmin y más.
• Elige tus plataformas y verás de un vistazo qué puedes ver ya sin pagar más.
• Te avisamos cuando algo de tu lista llega a una de tus plataformas.

TU DIARIO
• Cada visionado con su fecha, tu nota y una reseña. Apunta también los re-visionados.
• Valora cada episodio y elige al MVP.
• Estadísticas: horas vistas, géneros favoritos, actividad por meses.
• «Tu año en Reelog»: tu resumen del año listo para compartir.

ORGANIZA A TU MANERA
• Listas propias con orden manual, portada y tier lists exportables como imagen.
• Pendientes, favoritos y valoraciones.
• Inicio personalizable con recomendaciones «Para ti».
• Fichas de actores y directores con su filmografía.

TRAE TU HISTORIAL
• Importa desde Letterboxd, IMDb, TV Time, Trakt, Simkl, SeriesGuide, Moviebase o un CSV, con revisión antes de añadir nada.

EN TODOS TUS DISPOSITIVOS
• Entra con Google o con tu correo y tu biblioteca se sincroniza entre el móvil y la web (reelog.netlify.app).
• También puedes usarla sin cuenta: todo se guarda en tu dispositivo.
• Widget con el siguiente episodio de tus series e icono temático de Material You.

Reelog es un proyecto personal, gratuito y sin anuncios. Los datos de películas y series proceden de TMDB; este producto utiliza la API de TMDB pero no está avalado ni certificado por TMDB. Notas de IMDb vía OMDb y disponibilidad en plataformas de JustWatch.
```

**Categoría:** Entretenimiento
**Etiquetas sugeridas:** Películas, Series de TV, Seguimiento
**Correo de contacto:** pablocousep@gmail.com
**Sitio web:** https://reelog.netlify.app/
**Política de privacidad:** https://reelog.netlify.app/privacidad

**Gráficos** (en la carpeta `play/`):
- Icono 512×512: `icono-512.png`
- Gráfico destacado 1024×500: `grafico-destacado.png`
- Capturas del móvil: entre 2 y 8, de 1080×1920 o similares (hazlas en tu móvil: Inicio, ficha de una serie con la burbuja de episodios, Mis plataformas, Diario y Tu año).

## Contenido de la aplicación (Play Console → Política → Contenido de la aplicación)

**Política de privacidad:** `https://reelog.netlify.app/privacidad`

**Anuncios:** No, la aplicación no contiene anuncios.

**Acceso a la aplicación:** Todas las funciones están disponibles sin restricciones (la cuenta es opcional).

**Clasificación de contenido** (cuestionario IARC):
- Categoría: Referencia, noticias o educativo → si no encaja, «Todas las demás tipos de aplicaciones».
- Violencia, sexo, lenguaje, drogas, apuestas: No (solo se muestran carteles y sinopsis de películas y series publicados por TMDB).
- ¿Los usuarios pueden interactuar o intercambiar contenido? No (las reseñas son privadas, no se publican).
- ¿Comparte la ubicación? No. ¿Compras digitales? No.

**Público objetivo:** 16 años o más (la política indica que no está dirigida a menores de 14; marcar 16-17 y 18+). No está dirigida a niños.

**Aplicación de noticias:** No. **Aplicación gubernamental:** No. **Funciones financieras:** No. **Salud:** No.

**Eliminación de la cuenta:**
- ¿Se puede crear una cuenta? Sí.
- Enlace web para pedir la eliminación: `https://reelog.netlify.app/eliminar-cuenta`
- Dentro de la app: Ajustes → Sincronizar entre dispositivos → Eliminar mi cuenta (borra la cuenta y todos sus datos al momento).

## Seguridad de los datos (Play Console → Seguridad de los datos)

**¿Recoge o comparte alguno de los tipos de datos de usuario obligatorios?** Sí.
**¿Todos los datos se cifran en tránsito?** Sí (HTTPS).
**¿Ofrece a los usuarios una forma de solicitar que se eliminen sus datos?** Sí.

**Tipos de datos recogidos** (ninguno se comparte con terceros; Supabase actúa como proveedor de servicio y eso no cuenta como «compartir»):

| Categoría Play | Tipo | ¿Opcional? | Finalidad | ¿Se trata de forma efímera? |
|---|---|---|---|---|
| Información personal | Dirección de correo electrónico | Sí (solo con cuenta) | Funcionalidad de la aplicación, Gestión de la cuenta | No |
| Información personal | Nombre | Sí (solo al entrar con Google) | Funcionalidad de la aplicación, Personalización | No |
| Fotos y vídeos | Fotos | Sí (foto de perfil) | Funcionalidad de la aplicación, Personalización | No |
| Actividad en la aplicación | Otra actividad de usuario (pendientes, vistos, episodios, valoraciones, listas, diario) | Sí (solo se guarda en la nube con cuenta) | Funcionalidad de la aplicación | No |

**No se recogen:** ubicación, información financiera, salud, mensajes, contactos, calendario, audio, archivos, historial de navegación, identificadores de dispositivo o publicidad, datos de rendimiento ni diagnósticos.

**Datos compartidos con terceros:** Ninguno.

## Permisos que declara el APK

| Permiso | Para qué |
|---|---|
| INTERNET | Consultar TMDB y sincronizar con la cuenta |
| POST_NOTIFICATIONS | Avisos de episodios, estrenos y plataformas (el usuario puede negarlo) |
| RECEIVE_BOOT_COMPLETED | Seguir comprobando novedades tras reiniciar el móvil |
| ACCESS_NETWORK_STATE | Programar las comprobaciones cuando hay conexión |

## Antes de subir la primera versión

1. **Identificador de la app:** `io.github.pablocousep.reelog`. Una vez publicada no se puede cambiar.
2. **Firma:** sube `reelog.aab` y acepta la **firma de apps de Google Play**. La clave de `android/app/reelog.keystore` pasa a ser la «clave de subida»; guarda una copia fuera del repositorio.
3. **Cuenta personal nueva:** Google exige una **prueba cerrada con al menos 12 personas durante 14 días** antes de poder pasar a producción.

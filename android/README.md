# Yaban (SpotyDownloaderMP para Android)

Yaban es la versión Android nativa (Kotlin + Jetpack Compose) de SpotyDownloaderMP. Hace lo mismo que la app de escritorio:
busca en Spotify (artistas, canciones o playlists) y descarga el audio desde YouTube con yt-dlp y ffmpeg, con
título, álbum, artistas, artista del álbum, número de pista, año y carátula.

Formatos: **MP3, FLAC, WAV, M4A y OPUS**.

> Descargar audio de YouTube va contra las condiciones de Google Play, así que la app se distribuye como APK
> (GitHub Releases), no en la Play Store.

## Instalar el APK

1. Descarga de [Releases](../../releases) el APK de tu arquitectura (`Yaban-android-<arquitectura>.apk`). Casi todos los móviles actuales son
   `arm64-v8a`; los muy antiguos, `armeabi-v7a`; los emuladores de PC, `x86_64`.
2. Ábrelo en el móvil y permite la instalación de apps de origen desconocido cuando Android lo pida.

Requisitos: Android 8.0 (API 26) o superior. Cada APK pesa unos 50-60 MB porque incluye Python, yt-dlp y ffmpeg.

## Configurar Spotify

La primera vez que abres la app, una pantalla de bienvenida te pide las credenciales:

1. Entra en [Spotify for Developers](https://developer.spotify.com/dashboard) e inicia sesión.
2. Crea una app (el nombre y la descripción dan igual).
3. Copia el **Client ID** y el **Client Secret** en la app y pulsa **Guardar y continuar**.

La app comprueba que Spotify las acepta antes de seguir. Puedes cambiarlas o borrarlas en **Ajustes**. El secreto se
guarda cifrado con una clave del Android Keystore que no sale del móvil (por eso no se incluye en las copias de
seguridad: al restaurar en otro móvil hay que volver a introducirlo).

La app usa el flujo *Client Credentials*: solo accede al catálogo público. No puede leer playlists privadas ni las
que genera Spotify (Daily Mix, Descubrimiento semanal, listas editoriales como *Today's Top Hits*).

## Uso

- **Buscar**: escribe un artista, una canción o el nombre de una playlist y elige el modo (Artista / Canción /
  Playlist). Si pegas el enlace de una playlist la app cambia sola a Playlist. También puedes usar **Compartir** desde
  Spotify y elegir Yaban.
- Todos los resultados llegan seleccionados; toca una fila para quitarla o usa el botón de la barra superior para
  seleccionar todo o nada. Elige el formato junto al botón **Descargar (N)**.
- **Descargas**: la cola con el estado de cada canción (*Buscando*, *Descargando*, *Convirtiendo*, *Completado*,
  *Ya existía*, *Error*, *Cancelado*). La descarga sigue aunque salgas de la app (con una notificación de progreso).
  **Cancelar** conserva lo ya descargado y **Reintentar fallidas** vuelve a intentar las fallidas y canceladas. Toca
  una canción fallida para ver el error completo.
- **Ajustes**: credenciales, carpeta de descargas, descargas simultáneas (1-6, por defecto 3), formato por defecto,
  versión de yt-dlp con el botón **Actualizar** y versión de la app.

En modo Artista se descargan sus álbumes y singles propios, sin repetidos y sin los lanzamientos de otros en los que
solo colabora. Si la misma canción está en varias playlists seleccionadas, se descarga una sola vez.

### Permisos

Solo se piden al iniciar la primera descarga, y la app funciona aunque los deniegues:

| Permiso | Para qué |
|---|---|
| Notificaciones (Android 13+) | Ver el progreso de la cola fuera de la app |
| Música y audio (Android 13+) / Almacenamiento (Android 10-12) | Reconocer como *Ya existía* canciones descargadas por una instalación anterior de la app |
| Almacenamiento (Android 8-9) | Guardar en la carpeta Música (sin él, elige otra carpeta en Ajustes) |

### Dónde se guardan las canciones

Por defecto, en `Música/SpotyDownloaderMP/Artista/Álbum/Canción.ext`, igual que en escritorio y aunque la app se llame Yaban (la carpeta de artista
es la del primer artista; en modo Playlist cada canción va a la carpeta de su álbum). En **Ajustes → Carpeta de
descargas** puedes elegir cualquier otra carpeta, incluida una tarjeta SD.

Los nombres se limpian igual que en escritorio (caracteres no válidos por `_`, sin puntos finales ni nombres
reservados de Windows), así que puedes copiar la carpeta a un PC tal cual. Si el archivo ya existe no se vuelve a
descargar ni se toca: aparece como *Ya existía*.

### download.log

Cada artista tiene un `download.log` con el mismo formato que la versión de escritorio:

```
[2026-07-08 21:33:20] OK    | Bohemian Rhapsody | A Night at the Opera | pista 1
[2026-07-08 21:34:05] ERROR | Some Song | Album | pista 3
              yt-dlp (código 1): ERROR: unable to download video data: HTTP Error 403
```

Con una carpeta elegida en Ajustes, y en Android 8-9, está junto a las canciones (`Artista/download.log`). Con la
carpeta por defecto en Android 10 o superior va a `Documentos/SpotyDownloaderMP/Artista/download.log`, porque Android
solo deja crear archivos que no son audio en Descargas y Documentos.

### Metadatos

MP3, FLAC, M4A y WAV se etiquetan con jaudiotagger después de descargar, carátula incluida. En OPUS las etiquetas las
escribe ffmpeg durante la conversión y no lleva carátula. Si alguna etiqueta no se puede escribir, el archivo se guarda
igual.

### Errores comunes

| Mensaje | Qué hacer |
|---|---|
| Faltan las credenciales de Spotify | Añádelas en **Ajustes** |
| Spotify ha rechazado las credenciales | Revisa el Client ID y el Client Secret o regenera el secreto en el dashboard |
| No se pudo abrir la playlist | Es privada o la genera Spotify: usa una playlist pública |
| Sin conexión con Spotify | Comprueba la conexión a internet |
| Spotify está limitando las peticiones | Espera un poco; Spotify limita las peticiones por cuenta de desarrollador |
| `HTTP Error 403` en una canción | **Ajustes → Actualizar** yt-dlp o baja las descargas simultáneas, y luego **Reintentar fallidas** |
| No se encontró en YouTube | No hay ningún vídeo para esa canción; prueba otra versión |

## Compilar

Requisitos: JDK 17 o superior (vale el que trae Android Studio) y el Android SDK. Android Studio lo configura solo;
desde la línea de comandos, crea `android/local.properties` con `sdk.dir=/ruta/al/Android/Sdk` o define `ANDROID_HOME`.

```bash
cd android
./gradlew assembleDebug        # APKs en app/build/outputs/apk/debug/, uno por arquitectura
./gradlew test                 # tests unitarios
./gradlew assembleRelease      # APKs de release
```

Los APKs de release se firman con la clave de debug salvo que definas `SIGNING_KEYSTORE_PATH`,
`SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS` y `SIGNING_KEY_PASSWORD`. En CI, al subir un tag `vX.Y.Z`, el job
`android-release` añade los APKs al release de GitHub; para que cada versión se instale encima de la anterior, guarda
el keystore en los secretos `ANDROID_KEYSTORE_BASE64`, `ANDROID_STORE_PASSWORD`, `ANDROID_KEY_ALIAS` y
`ANDROID_KEY_PASSWORD`.

Para instalar en un móvil conectado por USB con la depuración activada:

```bash
adb install -r app/build/outputs/apk/debug/app-arm64-v8a-debug.apk
```

`./gradlew connectedDebugAndroidTest` ejecuta en un móvil o emulador una prueba que descarga de verdad una canción
corta en cada formato (necesita red): útil tras tocar los argumentos de yt-dlp o actualizar youtubedl-android.

### Estructura

```
app/src/main/java/com/enrikku/spotydownloadermp/
  domain/   Lógica pura portada de escritorio: Sanitize, SpotifyLinks, puntuación de vídeos, log, argumentos de yt-dlp
  data/     Spotify (Retrofit), ajustes (DataStore), yt-dlp, etiquetas, almacenamiento y cola (Room + WorkManager)
  ui/       Pantallas en Compose (Buscar, Descargas, Ajustes, bienvenida) y sus ViewModels
```

Los tests de `app/src/test` cubren los mismos casos que `SpotyDownloaderMP.Tests` (limpieza de nombres, elección del
vídeo, progreso de yt-dlp, enlaces de playlist, duplicados, "Ya existía") más el cliente de Spotify y la cola.

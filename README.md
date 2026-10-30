# SpotyDownloaderMP

Descargador de música que busca en Spotify (artistas, canciones o playlists) y descarga el audio desde YouTube, con metadatos (título, artista, álbum, carátula, año, número de pista) embebidos automáticamente.

Formatos disponibles: **MP3, FLAC, WAV, M4A y OPUS**.

## Requisitos

### yt-dlp

**Linux**
```bash
# Con pip
pip install yt-dlp

# Con el gestor de paquetes
sudo apt install yt-dlp        # Debian/Ubuntu
sudo pacman -S yt-dlp          # Arch
```

**Windows**
```powershell
winget install yt-dlp
```

### ffmpeg (necesario para convertir el audio)

yt-dlp descarga el audio y ffmpeg lo convierte al formato elegido, así que hace falta para todos los formatos, no solo MP3.

**Linux**
```bash
sudo apt install ffmpeg        # Debian/Ubuntu
sudo pacman -S ffmpeg          # Arch
```

**Windows**
```powershell
winget install ffmpeg
```

Ambos deben estar en el **PATH**. La barra superior de la app muestra sus versiones (`v1.1.0 · yt-dlp 2025.xx.xx · ffmpeg 7.1`) o el aviso `yt-dlp no encontrado` / `ffmpeg no encontrado`.

---

## Configuración de Spotify

La app necesita credenciales de la API de Spotify para buscar.

1. Entra en [Spotify for Developers](https://developer.spotify.com/dashboard) e inicia sesión.
2. Crea una nueva aplicación (el nombre y la descripción son libres).
3. Copia el **Client ID** y el **Client Secret**.
4. Abre la app, pulsa **Ajustes**, pega las dos credenciales y pulsa **Guardar credenciales**.

Se guardan solo en tu equipo, junto al resto de ajustes:

| Sistema | Archivo de ajustes |
|---|---|
| Windows | `%APPDATA%\SpotyDownloaderMP\settings.json` |
| Linux | `~/.config/SpotyDownloaderMP/settings.json` |
| macOS | `~/Library/Application Support/SpotyDownloaderMP/settings.json` |

> Las credenciales se guardan en texto plano en ese archivo, igual que harías con `appsettings.json`. No lo compartas.

### Alternativa: `appsettings.json`

Si prefieres un archivo junto al ejecutable (por ejemplo, para desarrollo), crea `appsettings.json` a partir de la plantilla `appsettings.example.json`:

```json
{
  "Spotify": {
    "ClientId": "TU_CLIENT_ID",
    "ClientSecret": "TU_CLIENT_SECRET"
  }
}
```

| Cómo usas la app | Dónde va `appsettings.json` |
|---|---|
| Release descargado / compilado | En la misma carpeta que el ejecutable (el release ya trae `appsettings.example.json`: rellénalo y renómbralo) |
| Desde el código fuente (`dotnet run`) | En `SpotyDownloaderMP/`, junto a `SpotyDownloaderMP.csproj` |

```bash
cp SpotyDownloaderMP/appsettings.example.json SpotyDownloaderMP/appsettings.json
```

El `appsettings.json` está en `.gitignore`, así que no se subirá por accidente. Si hay credenciales en **Ajustes**, tienen prioridad sobre las de `appsettings.json`; si las borras de Ajustes, se vuelven a usar las del archivo.

La app usa el flujo *Client Credentials*, que solo da acceso al catálogo público: no hace falta iniciar sesión con tu cuenta ni configurar URLs de redirección, pero tampoco puede acceder a tus playlists privadas.

---

## Uso

1. Elige el **modo de búsqueda** en el desplegable de la izquierda: **Artista**, **Canción** o **Playlist**.
2. Escribe el término de búsqueda (o pega el enlace de una playlist) y pulsa **Buscar** o **Enter**.
3. Elige el **formato de audio** en el desplegable de la derecha. Se recuerda para la próxima vez.
4. Todos los resultados llegan seleccionados. Desmarca los que no quieras con su checkbox, o usa **Seleccionar todos** / **Deseleccionar todos**.
5. Pulsa **Descargar**. A la derecha aparece la **cola de descarga**, con el estado y el progreso de cada canción (*Buscando*, *Descargando*, *Convirtiendo*, *Completado*, *Ya existía*, *Error*...). Pasa el ratón por encima de una canción fallida para ver el error.
6. Puedes parar en cualquier momento con **Cancelar**; lo ya descargado se conserva.
7. Al terminar, **Reintentar fallidas** vuelve a intentar solo las canciones con error o canceladas.

### Modos de búsqueda

| Modo | Qué busca | Qué se descarga |
|---|---|---|
| **Artista** | El artista y todos sus álbumes y singles (sin duplicados) | Todas las canciones de los álbumes seleccionados |
| **Canción** | Canciones sueltas (hasta 50 resultados) | Solo las canciones marcadas |
| **Playlist** | Playlists públicas (hasta 50 resultados), o una playlist concreta por su enlace | Todas las canciones de las playlists seleccionadas |

Al cambiar de modo se limpian los resultados anteriores. Si la misma canción está en varias playlists seleccionadas, se descarga una sola vez.

### Playlists por enlace

Pega en el buscador el enlace de una playlist pública y pulsa **Buscar** (funciona desde cualquier modo; la app cambia sola a **Playlist**). Formatos admitidos:

```
https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M
https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M?si=...
https://open.spotify.com/intl-es/playlist/37i9dQZF1DXcBWIGoYBM5M
spotify:playlist:37i9dQZF1DXcBWIGoYBM5M
```

> Spotify no permite leer con *Client Credentials* las playlists privadas ni las generadas para cada usuario (Daily Mix, Descubrimiento semanal...). En ese caso la app muestra un aviso.

### Ajustes

| Ajuste | Qué hace |
|---|---|
| **Carpeta de descargas** | Dónde se guardan las canciones. Por defecto, la carpeta de música del sistema |
| **Descargas simultáneas** | Cuántas canciones se descargan a la vez (de 1 a 6, por defecto 3). Más es más rápido, pero YouTube puede empezar a bloquear si te pasas |
| **Client ID / Client Secret** | Credenciales de Spotify (ver arriba) |

### Cómo se elige el vídeo de YouTube

Por cada canción se buscan 8 resultados en YouTube y se puntúan:

- **Duración**: se prefiere la más parecida a la de Spotify.
- **Versiones alternativas**: se penalizan los directos, covers, remixes, karaokes, versiones *sped up*, etc., salvo que la propia canción de Spotify lo sea (por ejemplo, si el título en Spotify incluye "Live").
- **Audio oficial**: se priorizan los canales "Artista - Topic" (el audio que publica YouTube Music), el canal del propio artista o su VEVO, y los títulos "Official Audio". Los videoclips oficiales se penalizan un poco, porque suelen llevar intros o finales extra.

Si un álbum o una playlist no se puede leer desde Spotify, se salta, se descarga el resto y se avisa al final.

### Actualizar yt-dlp

El botón **Actualizar yt-dlp** de la barra superior ejecuta `yt-dlp --update` y refresca la versión mostrada. Útil cuando YouTube cambia algo y las descargas empiezan a fallar.

> Si instalaste yt-dlp con el gestor de paquetes (`apt`, `pacman`, `winget`), es probable que `--update` falle porque el binario lo gestiona el sistema. En ese caso actualízalo con el mismo gestor con el que lo instalaste.

### Dónde se guardan las canciones

En la carpeta de descargas elegida en **Ajustes** (por defecto, la carpeta de música del sistema), organizadas por artista y álbum:

```
~/Music/                          (Linux, por defecto)
C:\Users\{usuario}\Music\         (Windows, por defecto)
  └── Artista\
        └── Nombre del álbum\
              ├── Cancion 1.mp3
              ├── Cancion 2.mp3
              └── ...
```

- La carpeta de artista usa el **primer artista** de la canción (en las colaboraciones, el principal).
- En modo Playlist, cada canción va a la carpeta de **su álbum**, no a una carpeta con el nombre de la playlist.
- Los caracteres no válidos para nombres de archivo se sustituyen por `_`, y se evitan los nombres que Windows no admite (`CON`, `NUL`, puntos finales...).
- Si el archivo ya existe no se vuelve a descargar: aparece como *Ya existía* y solo se actualizan sus etiquetas.

### Logs de descarga

Dentro de cada carpeta de artista se genera un archivo `download.log` con el resultado de cada canción:

```
[2026-07-08 21:33:20] OK    | Bohemian Rhapsody | A Night at the Opera | pista 1
[2026-07-08 21:34:05] ERROR | Some Song | Album | pista 3
              yt-dlp (código 1): ERROR: unable to download video data: HTTP Error 403
```

Si una canción falla, la descarga continúa con las demás. Al terminar, el estado muestra cuántas se descargaron, cuántas ya existían y cuántas fallaron.

### Metadatos

Tras cada descarga se escriben las etiquetas con TagLib#: título, álbum, artistas, artista del álbum, número de pista, año y carátula. Si el formato elegido no admite alguna etiqueta (WAV y OPUS son más limitados que MP3 o FLAC), el archivo se guarda igual y solo se pierden esos datos.

---

## Compilar desde el código fuente

### Requisitos

- [.NET SDK 8.0](https://dotnet.microsoft.com/download/dotnet/8.0) o posterior

### Paquetes de release

```bash
./build.sh          # Linux / macOS (necesita 'zip' y 'tar')
```

```powershell
.\build.bat         # Windows
```

Ambos scripts generan en la carpeta `dist/`:

```
dist/
  SpotyDownloaderMP-windows-x64.zip
  SpotyDownloaderMP-linux-x64.tar.gz
  SpotyDownloaderMP-linux-arm64.tar.gz
  SpotyDownloaderMP-macos-x64.tar.gz
  SpotyDownloaderMP-macos-arm64.tar.gz
```

Los binarios son autocontenidos y de archivo único (no requieren tener .NET instalado en la máquina de destino). En macOS el ejecutable no está firmado: la primera vez hay que abrirlo con clic derecho → **Abrir**, o quitarle la cuarentena con `xattr -d com.apple.quarantine SpotyDownloaderMP`.

Tu `appsettings.json` local **no** se incluye en los paquetes de `dist/` (`CopyToPublishDirectory=Never` en el csproj): el release lleva solo `appsettings.example.json`. Es decir, puedes publicar un release sin filtrar tus claves.

### Publicar un release en GitHub

El workflow `.github/workflows/ci.yml` ejecuta los tests en cada push y pull request. Al subir un tag `vX.Y.Z` compila todos los paquetes y crea el release en GitHub con ellos adjuntos, usando la versión del tag:

```bash
git tag v1.1.0
git push origin v1.1.0
```

### Tests

```bash
dotnet test
```

Cubren la limpieza de nombres de archivo, la elección del vídeo de YouTube, la lectura del progreso de yt-dlp, los enlaces de playlists y la eliminación de duplicados.

### Debug local

```bash
dotnet run --project SpotyDownloaderMP/SpotyDownloaderMP.csproj
```

---

## Errores comunes

| Error | Causa | Solución |
|---|---|---|
| `No se encontró 'yt-dlp'` | yt-dlp no está instalado o no está en PATH | Instalar yt-dlp y reiniciar la app |
| `No se encontró 'ffmpeg'` | ffmpeg no está instalado o no está en PATH | Instalar ffmpeg y reiniciar la app |
| `HTTP Error 403: Forbidden` | YouTube bloquea ese vídeo concreto, o demasiadas descargas a la vez | Probar **Actualizar yt-dlp** o bajar las descargas simultáneas en **Ajustes**, y luego **Reintentar fallidas** |
| `No se encontró ningún artista` | El artista no existe en Spotify o hay un error tipográfico | Revisar el nombre |
| `Faltan las credenciales de Spotify` | No hay credenciales ni en Ajustes ni en `appsettings.json` | Ver sección de configuración de Spotify |
| `No se pudo abrir la playlist` | La playlist es privada o la genera Spotify para cada usuario | Usar una playlist pública |
| `Error: Invalid client` al buscar | Las credenciales existen pero son incorrectas o están revocadas | Regenerar el Client Secret en el dashboard de Spotify |

package com.enrikku.spotydownloadermp.data.storage

import com.enrikku.spotydownloadermp.domain.model.AudioFormat
import java.io.File

/**
 * Dónde se guardan las canciones: Artista/Álbum/Canción.ext dentro de la carpeta de descargas,
 * y un download.log por artista. Los nombres llegan ya limpios (FileNames.sanitize).
 */
interface MusicStore {
    /** Texto para el usuario, p. ej. "Música/SpotyDownloaderMP". */
    val description: String

    suspend fun exists(artistFolder: String, albumFolder: String, fileName: String): Boolean

    /** Copia [source] (ya etiquetado) a su sitio definitivo. */
    suspend fun save(source: File, artistFolder: String, albumFolder: String, fileName: String, format: AudioFormat)

    suspend fun appendLog(artistFolder: String, text: String)
}

/** Una carpeta normal del sistema de archivos: Android 8 y 9, y los tests. */
class FileMusicStore(private val root: File, override val description: String = root.path) : MusicStore {
    private val logLock = Any()

    override suspend fun exists(artistFolder: String, albumFolder: String, fileName: String) =
        File(root, "$artistFolder/$albumFolder/$fileName").exists()

    override suspend fun save(source: File, artistFolder: String, albumFolder: String, fileName: String, format: AudioFormat) {
        val target = File(root, "$artistFolder/$albumFolder/$fileName")
        target.parentFile?.mkdirs()
        source.copyTo(target, overwrite = false)
        onSaved(target, format)
    }

    override suspend fun appendLog(artistFolder: String, text: String) {
        val dir = File(root, artistFolder).apply { mkdirs() }
        synchronized(logLock) { File(dir, LOG_FILE).appendText(text, Charsets.UTF_8) }
    }

    /** Para avisar al escáner de medios; en los tests no hace nada. */
    var onSaved: (File, AudioFormat) -> Unit = { _, _ -> }

    private companion object {
        const val LOG_FILE = com.enrikku.spotydownloadermp.domain.FileNames.LOG_FILE_NAME
    }
}

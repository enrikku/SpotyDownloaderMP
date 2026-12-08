package com.enrikku.spotydownloadermp.data.storage

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.enrikku.spotydownloadermp.domain.FileNames
import com.enrikku.spotydownloadermp.domain.model.AudioFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException

/** Una carpeta elegida por el usuario con el selector del sistema (Storage Access Framework). */
class SafMusicStore(
    private val context: Context,
    treeUri: Uri,
    override val description: String,
) : MusicStore {
    private val root: DocumentFile = DocumentFile.fromTreeUri(context, treeUri)
        ?: throw IOException("No se puede abrir la carpeta de descargas. Elígela de nuevo en Ajustes.")

    // Varias descargas a la vez pueden crear la misma carpeta: sin el cerrojo saldría "Artista (1)"
    private val dirMutex = Mutex()
    private val dirCache = HashMap<String, DocumentFile>()
    private val logMutex = Mutex()

    private suspend fun directory(vararg names: String, create: Boolean): DocumentFile? = dirMutex.withLock {
        var current = root
        var path = ""
        for (name in names) {
            path += "/$name"
            current = dirCache[path]
                ?: (current.findFile(name)?.takeIf { it.isDirectory }
                    ?: if (create) current.createDirectory(name) else null)
                    ?.also { dirCache[path] = it }
                ?: return@withLock null
        }
        current
    }

    override suspend fun exists(artistFolder: String, albumFolder: String, fileName: String): Boolean =
        withContext(Dispatchers.IO) {
            if (!root.canWrite()) throw IOException("Sin permiso para la carpeta de descargas. Elígela de nuevo en Ajustes.")
            directory(artistFolder, albumFolder, create = false)?.findFile(fileName)?.exists() == true
        }

    override suspend fun save(source: File, artistFolder: String, albumFolder: String, fileName: String, format: AudioFormat) =
        withContext(Dispatchers.IO) {
            val dir = directory(artistFolder, albumFolder, create = true)
                ?: throw IOException("No se pudo crear la carpeta $artistFolder/$albumFolder.")
            // Con "application/octet-stream" el proveedor respeta el nombre tal cual, extensión incluida
            val target = dir.createFile("application/octet-stream", fileName)
                ?: throw IOException("No se pudo crear $fileName.")
            try {
                context.contentResolver.openOutputStream(target.uri, "w")?.use { out ->
                    source.inputStream().use { it.copyTo(out) }
                } ?: throw IOException("No se pudo escribir $fileName.")
            } catch (e: Exception) {
                runCatching { target.delete() }
                throw e
            }
            Unit
        }

    override suspend fun appendLog(artistFolder: String, text: String) = withContext(Dispatchers.IO) {
        logMutex.withLock {
            val dir = directory(artistFolder, create = true) ?: return@withLock
            val log = dir.findFile(FileNames.LOG_FILE_NAME)
                ?: dir.createFile("application/octet-stream", FileNames.LOG_FILE_NAME)
                ?: return@withLock
            val bytes = text.toByteArray(Charsets.UTF_8)
            try {
                context.contentResolver.openOutputStream(log.uri, "wa")?.use { it.write(bytes) }
            } catch (_: FileNotFoundException) {
                // Algunos proveedores no admiten añadir al final: se reescribe con el contenido anterior
                val previous = context.contentResolver.openInputStream(log.uri)?.use { it.readBytes() } ?: ByteArray(0)
                context.contentResolver.openOutputStream(log.uri, "wt")?.use { it.write(previous + bytes) }
            }
            Unit
        }
    }
}

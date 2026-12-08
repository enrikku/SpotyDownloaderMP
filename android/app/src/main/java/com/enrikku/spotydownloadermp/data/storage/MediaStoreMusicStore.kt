package com.enrikku.spotydownloadermp.data.storage

import android.content.ContentResolver
import android.content.ContentValues
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import androidx.annotation.RequiresApi
import com.enrikku.spotydownloadermp.domain.FileNames
import com.enrikku.spotydownloadermp.domain.model.AudioFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/**
 * Carpeta por defecto en Android 10+: Music/SpotyDownloaderMP/Artista/Álbum/ vía MediaStore, sin permisos
 * de almacenamiento. MediaStore solo acepta archivos que no son audio en Download/ y Documents/, así que
 * download.log va a Documents/SpotyDownloaderMP/Artista/.
 */
@RequiresApi(Build.VERSION_CODES.Q)
class MediaStoreMusicStore(private val resolver: ContentResolver) : MusicStore {
    override val description = "${Environment.DIRECTORY_MUSIC}/$APP_FOLDER"

    private val audioCollection: Uri = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    private val filesCollection: Uri = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    private val logMutex = Mutex()

    private fun musicPath(artist: String, album: String) = "${Environment.DIRECTORY_MUSIC}/$APP_FOLDER/$artist/$album/"
    private fun logPath(artist: String) = "${Environment.DIRECTORY_DOCUMENTS}/$APP_FOLDER/$artist/"

    // Con READ_MEDIA_AUDIO también se ven las canciones de una instalación anterior; sin él, solo las propias
    override suspend fun exists(artistFolder: String, albumFolder: String, fileName: String): Boolean =
        withContext(Dispatchers.IO) { find(audioCollection, musicPath(artistFolder, albumFolder), fileName) != null }

    override suspend fun save(source: File, artistFolder: String, albumFolder: String, fileName: String, format: AudioFormat) =
        withContext(Dispatchers.IO) {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeTypeFor(format))
                put(MediaStore.MediaColumns.RELATIVE_PATH, musicPath(artistFolder, albumFolder))
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = resolver.insert(audioCollection, values)
                ?: throw IOException("No se pudo crear $fileName en la carpeta de música.")
            try {
                resolver.openOutputStream(uri, "w")?.use { out -> source.inputStream().use { it.copyTo(out) } }
                    ?: throw IOException("No se pudo escribir $fileName.")
                resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            } catch (e: Exception) {
                // Que no quede un archivo a medias que luego cuente como "Ya existía"
                runCatching { resolver.delete(uri, null, null) }
                throw e
            }
            Unit
        }

    override suspend fun appendLog(artistFolder: String, text: String) = withContext(Dispatchers.IO) {
        logMutex.withLock {
            val path = logPath(artistFolder)
            val uri = find(filesCollection, path, FileNames.LOG_FILE_NAME)
                ?: resolver.insert(
                    filesCollection,
                    ContentValues().apply {
                        put(MediaStore.MediaColumns.DISPLAY_NAME, FileNames.LOG_FILE_NAME)
                        put(MediaStore.MediaColumns.MIME_TYPE, LOG_MIME_TYPE)
                        put(MediaStore.MediaColumns.RELATIVE_PATH, path)
                    },
                )
                ?: throw IOException("No se pudo crear download.log.")
            resolver.openOutputStream(uri, "wa")?.use { it.write(text.toByteArray(Charsets.UTF_8)) }
            Unit
        }
    }

    private fun find(collection: Uri, relativePath: String, displayName: String): Uri? =
        resolver.query(
            collection,
            arrayOf(MediaStore.MediaColumns._ID),
            "${MediaStore.MediaColumns.RELATIVE_PATH} = ? AND ${MediaStore.MediaColumns.DISPLAY_NAME} = ?",
            arrayOf(relativePath, displayName),
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) Uri.withAppendedPath(collection, cursor.getLong(0).toString()) else null
        }

    companion object {
        const val APP_FOLDER = "SpotyDownloaderMP"

        // "application/octet-stream" evita que MediaStore le añada ".txt" al nombre
        private const val LOG_MIME_TYPE = "application/octet-stream"

        /** El tipo que Android asocia a la extensión, para que MediaStore no la cambie. */
        fun mimeTypeFor(format: AudioFormat): String =
            MimeTypeMap.getSingleton().getMimeTypeFromExtension(format.extension) ?: format.mimeType
    }
}

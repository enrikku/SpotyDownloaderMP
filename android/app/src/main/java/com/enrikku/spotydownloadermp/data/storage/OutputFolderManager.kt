package com.enrikku.spotydownloadermp.data.storage

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import com.enrikku.spotydownloadermp.data.settings.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Carpeta de descargas elegida con el selector del sistema (OpenDocumentTree). */
@Singleton
class OutputFolderManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
) {
    private val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION

    /** Conserva el permiso tras reiniciar el móvil y la guarda como carpeta de descargas. */
    suspend fun choose(treeUri: Uri) {
        context.contentResolver.takePersistableUriPermission(treeUri, flags)
        val previous = settings.current().outputTreeUri
        settings.setOutputTree(treeUri.toString(), label(treeUri))
        previous?.takeIf { it != treeUri.toString() }?.let { release(Uri.parse(it)) }
    }

    /** Vuelve a Música/SpotyDownloaderMP. */
    suspend fun reset() {
        settings.current().outputTreeUri?.let { release(Uri.parse(it)) }
        settings.setOutputTree(null, null)
    }

    private fun release(uri: Uri) {
        runCatching { context.contentResolver.releasePersistableUriPermission(uri, flags) }
    }

    companion object {
        /** "primary:Music/Mi música" -> "Music/Mi música"; en una tarjeta SD, "1234-5678:Música" -> "1234-5678/Música". */
        fun label(treeUri: Uri): String {
            val id = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull() ?: return treeUri.toString()
            val volume = id.substringBefore(':')
            val path = id.substringAfter(':', "")
            return when {
                volume == "primary" -> path.ifEmpty { "Almacenamiento interno" }
                path.isEmpty() -> volume
                else -> "$volume/$path"
            }
        }
    }
}

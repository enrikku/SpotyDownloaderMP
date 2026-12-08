package com.enrikku.spotydownloadermp.data.storage

import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import com.enrikku.spotydownloadermp.data.settings.AppSettings
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** Elige dónde guardar según los ajustes: la carpeta elegida (SAF) o Música/SpotyDownloaderMP. */
@Singleton
class MusicStoreFactory @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun create(settings: AppSettings): MusicStore {
        settings.outputTreeUri?.let { uri ->
            return SafMusicStore(context, Uri.parse(uri), settings.outputTreeLabel ?: "Carpeta elegida")
        }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStoreMusicStore(context.contentResolver)
        } else {
            legacyStore()
        }
    }

    /** Texto de la carpeta por defecto, para Ajustes. */
    val defaultDescription: String = "${Environment.DIRECTORY_MUSIC}/${MediaStoreMusicStore.APP_FOLDER}"

    /** Android 8 y 9: escritura directa con WRITE_EXTERNAL_STORAGE y aviso al escáner de medios. */
    @Suppress("DEPRECATION")
    private fun legacyStore(): MusicStore {
        val root = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC),
            MediaStoreMusicStore.APP_FOLDER,
        )
        return FileMusicStore(root, defaultDescription).apply {
            onSaved = { file, _ -> MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), null, null) }
        }
    }
}

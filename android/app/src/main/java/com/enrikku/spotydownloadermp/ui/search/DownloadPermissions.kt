package com.enrikku.spotydownloadermp.ui.search

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

/** Permisos que se piden al iniciar una descarga (y no antes). */
object DownloadPermissions {
    /** Android 8 y 9 sin carpeta propia: sin él no se puede guardar nada. */
    val legacyWrite: String? =
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) Manifest.permission.WRITE_EXTERNAL_STORAGE else null

    fun wanted(usesCustomFolder: Boolean): List<String> = buildList {
        // La notificación de progreso de la cola
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
        if (!usesCustomFolder) {
            when {
                // Para reconocer como "Ya existía" las canciones de una instalación anterior
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> add(Manifest.permission.READ_MEDIA_AUDIO)
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> add(Manifest.permission.READ_EXTERNAL_STORAGE)
                else -> legacyWrite?.let(::add)
            }
        }
    }

    fun missing(context: Context, usesCustomFolder: Boolean): List<String> =
        wanted(usesCustomFolder).filter {
            ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
        }
}

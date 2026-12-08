package com.enrikku.spotydownloadermp

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.enrikku.spotydownloadermp.data.queue.DownloadNotifications
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class SpotyApp : Application(), Configuration.Provider {
    @Inject lateinit var workerFactory: HiltWorkerFactory
    @Inject lateinit var notifications: DownloadNotifications

    // El inicializador automático está desactivado en el manifiesto: WorkManager se crea aquí con la factoría de
    // Hilt para que DownloadWorker reciba sus dependencias
    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    override fun onCreate() {
        super.onCreate()
        notifications.createChannels()
    }
}

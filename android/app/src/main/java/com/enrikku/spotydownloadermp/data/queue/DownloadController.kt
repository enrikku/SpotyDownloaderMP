package com.enrikku.spotydownloadermp.data.queue

import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import com.enrikku.spotydownloadermp.domain.DownloadRequest
import com.enrikku.spotydownloadermp.domain.model.AudioFormat
import javax.inject.Inject
import javax.inject.Singleton

/** Lo que la interfaz puede pedirle a la cola: añadir, reintentar y cancelar. */
@Singleton
class DownloadController @Inject constructor(
    private val queue: DownloadQueue,
    private val workManager: WorkManager,
) {
    suspend fun enqueue(request: DownloadRequest, format: AudioFormat) {
        queue.addRequest(request, format)
        startWorker()
    }

    suspend fun retryFailed() {
        if (queue.retryFailed() > 0) startWorker()
    }

    /** Lo ya descargado se conserva; lo demás queda como Cancelado. */
    fun cancel() {
        queue.markCancelling()
        workManager.cancelUniqueWork(WORK_NAME)
    }

    suspend fun clear() = queue.clear()

    private fun startWorker() {
        val request = OneTimeWorkRequestBuilder<DownloadWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .build()
        // Si ya hay uno en marcha, este corre después y recoge lo que haya quedado pendiente
        workManager.enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
    }

    private companion object {
        const val WORK_NAME = "download_queue"
    }
}

package com.enrikku.spotydownloadermp.data.queue

import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.enrikku.spotydownloadermp.data.download.DownloadEngine
import com.enrikku.spotydownloadermp.data.download.YtDlp
import com.enrikku.spotydownloadermp.data.download.DownloadOutcome
import com.enrikku.spotydownloadermp.data.settings.SettingsRepository
import com.enrikku.spotydownloadermp.data.spotify.SpotifyRepository
import com.enrikku.spotydownloadermp.data.storage.MusicStore
import com.enrikku.spotydownloadermp.data.storage.MusicStoreFactory
import com.enrikku.spotydownloadermp.domain.AppError
import com.enrikku.spotydownloadermp.domain.DownloadRequest
import com.enrikku.spotydownloadermp.domain.deduplicate
import com.enrikku.spotydownloadermp.domain.model.AudioFormat
import com.enrikku.spotydownloadermp.domain.model.SongStatus
import com.enrikku.spotydownloadermp.domain.model.Track
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/**
 * Procesa la cola en segundo plano, como servicio en primer plano con notificación de progreso,
 * para que la descarga siga aunque se salga de la app.
 */
@HiltWorker
class DownloadWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val queue: DownloadQueue,
    private val spotify: SpotifyRepository,
    private val settings: SettingsRepository,
    private val stores: MusicStoreFactory,
    private val engine: DownloadEngine,
    private val notifications: DownloadNotifications,
    private val ytDlp: YtDlp,
) : CoroutineWorker(context, params) {

    private val cancelIntent get() = WorkManager.getInstance(applicationContext).createCancelPendingIntent(id)

    override suspend fun getForegroundInfo(): ForegroundInfo =
        foregroundInfo(QueueSummary.of(queue.items.value), queue.session.value.phase)

    private fun foregroundInfo(summary: QueueSummary, phase: String?): ForegroundInfo {
        val notification = notifications.progress(summary, phase, cancelIntent)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(DownloadNotifications.PROGRESS_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(DownloadNotifications.PROGRESS_ID, notification)
        }
    }

    @OptIn(FlowPreview::class)
    override suspend fun doWork(): Result {
        queue.awaitLoaded()
        if (!queue.hasPendingWork()) {
            queue.markStopped()
            return Result.success()
        }
        queue.markStarted()
        runCatching { setForeground(getForegroundInfo()) }

        var cancelled = false
        try {
            coroutineScope {
                // La notificación se refresca como mucho dos veces por segundo
                val notifier = launch {
                    combine(queue.items, queue.session) { items, session -> QueueSummary.of(items) to session.phase }
                        .sample(500)
                        .collect { (summary, phase) -> runCatching { setForeground(foregroundInfo(summary, phase)) } }
                }
                processQueue()
                notifier.cancel()
            }
        } catch (e: CancellationException) {
            cancelled = true
            throw e
        } catch (e: Throwable) {
            // Un fallo inesperado no debe dejar canciones colgadas en "Buscando": se marcan como fallidas
            withContext(NonCancellable) {
                val reason = "Error inesperado: ${e.message ?: e.javaClass.simpleName}"
                queue.addNotice(reason)
                queue.items.value.filter { !it.status.isFinal }.forEach { queue.finish(it.id, SongStatus.Failed, reason) }
            }
        } finally {
            withContext(NonCancellable) {
                if (cancelled || isStopped) {
                    cancelled = true
                    queue.cancelUnfinished()
                }
                queue.markStopped()
                notifications.notifyFinished(QueueSummary.of(queue.items.value), cancelled)
            }
        }
        return Result.success()
    }

    private suspend fun processQueue() {
        val current = settings.current()
        val store = try {
            stores.create(current)
        } catch (e: Exception) {
            // Sin carpeta de destino no se puede descargar nada: todo pasa a fallido con el motivo
            queue.addNotice(e.message ?: "No se puede abrir la carpeta de descargas.")
            failEverything(e.message ?: "Carpeta de descargas no disponible")
            return
        }
        queue.setPhase("Comprobando actualizaciones de yt-dlp…")
        ytDlp.updateIfStale()
        queue.setPhase(null)
        val semaphore = Semaphore(current.parallelDownloads)

        while (true) {
            resolveRequests()
            val batch = queue.pendingItems()
            if (batch.isEmpty()) break
            queue.setPhase(null)
            coroutineScope {
                batch.map { item ->
                    launch { semaphore.withPermit { process(item.id, item.track, item.format, store) } }
                }.joinAll()
            }
        }
    }

    /** Convierte las selecciones pendientes en canciones; lo que no se pueda leer se avisa y se salta. */
    private suspend fun resolveRequests() {
        while (true) {
            val pending = queue.nextRequest() ?: return
            val tracks: List<Track> = when (val request = pending.request) {
                is DownloadRequest.Tracks -> request.tracks
                is DownloadRequest.Albums -> collect(request.albums, { it.name }) { spotify.albumTracks(it) }
                is DownloadRequest.Playlists -> collect(request.playlists, { it.name }) { spotify.playlistTracks(it) }
            }
            // La misma canción puede estar en varias playlists seleccionadas
            val unique = tracks.deduplicate()
            val skipped = (tracks.size - unique.size) + queue.addTracks(unique, pending.format)
            if (skipped > 0) {
                queue.addNotice(if (skipped == 1) "1 canción repetida se descarga una sola vez" else "$skipped canciones repetidas se descargan una sola vez")
            }
            if (unique.isEmpty() && tracks.isEmpty()) queue.addNotice("No hay canciones que descargar.")
            queue.completeRequest(pending.id)
        }
    }

    private suspend fun <T> collect(sources: List<T>, name: (T) -> String, load: suspend (T) -> List<Track>): List<Track> {
        val tracks = mutableListOf<Track>()
        sources.forEachIndexed { index, source ->
            queue.setPhase("Obteniendo canciones de «${name(source)}» (${index + 1}/${sources.size})…")
            try {
                tracks += load(source)
            } catch (e: AppError) {
                queue.addNotice("«${name(source)}»: ${e.message}")
            }
        }
        return tracks
    }

    private suspend fun process(id: Long, track: Track, format: AudioFormat, store: MusicStore) {
        // Puede haberse cancelado o reintentado mientras esperaba turno
        if (queue.items.value.firstOrNull { it.id == id }?.status != SongStatus.Pending) return
        try {
            val outcome = engine.download(track, format, store) { status, percent -> queue.reportProgress(id, status, percent) }
            queue.finish(id, if (outcome == DownloadOutcome.AlreadyExisted) SongStatus.AlreadyExisted else SongStatus.Completed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            // Cualquier fallo de una canción la marca como fallida; la cola sigue con las demás
            queue.finish(id, SongStatus.Failed, e.message ?: e.javaClass.simpleName)
        }
    }

    private suspend fun failEverything(reason: String) {
        resolveRequests()
        queue.pendingItems().forEach { queue.finish(it.id, SongStatus.Failed, reason) }
    }
}

package com.enrikku.spotydownloadermp.data.queue

import com.enrikku.spotydownloadermp.domain.DownloadRequest
import com.enrikku.spotydownloadermp.domain.model.AudioFormat
import com.enrikku.spotydownloadermp.domain.model.SongStatus
import com.enrikku.spotydownloadermp.domain.model.Track
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json

data class QueueItem(
    val id: Long,
    val track: Track,
    val format: AudioFormat,
    val status: SongStatus,
    /** 0-100 */
    val progress: Float = 0f,
    val error: String? = null,
)

data class QueueSession(
    val isRunning: Boolean = false,
    val isCancelling: Boolean = false,
    /** Qué se está haciendo antes de descargar, p. ej. "Obteniendo canciones de «Jazz» (2/5)…". */
    val phase: String? = null,
    /** Avisos que no detienen la cola: álbumes o playlists que no se pudieron leer, repetidas... */
    val notices: List<String> = emptyList(),
)

/** Resumen de la cola: X completadas · Y ya existían · Z fallidas. */
data class QueueSummary(
    val total: Int,
    val completed: Int,
    val alreadyExisted: Int,
    val failed: Int,
    val cancelled: Int,
    /** Progreso global 0-1: las fallidas cuentan como terminadas para que la barra llegue al final. */
    val progress: Float,
) {
    val finished: Int get() = completed + alreadyExisted + failed + cancelled
    val retryable: Int get() = failed + cancelled

    companion object {
        fun of(items: List<QueueItem>): QueueSummary {
            val progress = if (items.isEmpty()) 0f else items.sumOf { item ->
                (if (item.status.isFinal) 100f else item.progress).toDouble()
            }.toFloat() / (items.size * 100f)
            return QueueSummary(
                total = items.size,
                completed = items.count { it.status == SongStatus.Completed },
                alreadyExisted = items.count { it.status == SongStatus.AlreadyExisted },
                failed = items.count { it.status == SongStatus.Failed },
                cancelled = items.count { it.status == SongStatus.Cancelled },
                progress = progress,
            )
        }
    }
}

/**
 * Estado de la cola compartido por la interfaz y el worker. El progreso de cada canción vive en memoria;
 * los cambios de estado se guardan en Room para que la cola sobreviva si Android cierra la app.
 */
class DownloadQueue(
    private val dao: QueueDao,
    private val json: Json,
    scope: CoroutineScope,
) {
    private val _items = MutableStateFlow<List<QueueItem>>(emptyList())
    val items: StateFlow<List<QueueItem>> = _items.asStateFlow()

    private val _session = MutableStateFlow(QueueSession())
    val session: StateFlow<QueueSession> = _session.asStateFlow()

    private val loaded = CompletableDeferred<Unit>()
    private val mutex = Mutex()

    init {
        scope.launch {
            val stored = dao.items().map { entity ->
                QueueItem(
                    id = entity.id,
                    track = json.decodeFromString(Track.serializer(), entity.trackJson),
                    format = AudioFormat.fromExtension(entity.format),
                    status = runCatching { SongStatus.valueOf(entity.status) }.getOrDefault(SongStatus.Pending),
                    error = entity.error,
                )
            }
            _items.value = stored
            loaded.complete(Unit)
        }
    }

    suspend fun awaitLoaded() = loaded.await()

    /**
     * Añade lo seleccionado. Si no hay ninguna descarga en marcha, empieza una sesión nueva y se limpia
     * la cola anterior, como en la versión de escritorio.
     */
    suspend fun addRequest(request: DownloadRequest, format: AudioFormat) = mutex.withLock {
        awaitLoaded()
        if (!_session.value.isRunning) {
            dao.clearItems()
            _items.value = emptyList()
            _session.value = QueueSession(isRunning = true, phase = "Preparando la descarga…")
        }
        dao.insertRequest(PendingRequestEntity(requestJson = json.encodeToString(DownloadRequest.serializer(), request), format = format.extension))
    }

    /** Vuelve a poner en cola las fallidas y canceladas; devuelve cuántas. */
    suspend fun retryFailed(): Int = mutex.withLock {
        awaitLoaded()
        val ids = _items.value.filter { it.status.isRetryable }.map { it.id }
        if (ids.isEmpty()) return@withLock 0
        dao.updateStatuses(ids, SongStatus.Pending.name)
        _items.update { list -> list.map { if (it.id in ids) it.copy(status = SongStatus.Pending, progress = 0f, error = null) else it } }
        _session.update { QueueSession(isRunning = true, phase = null) }
        ids.size
    }

    suspend fun clear() = mutex.withLock {
        if (_session.value.isRunning) return@withLock
        dao.clearItems()
        dao.clearRequests()
        _items.value = emptyList()
        _session.value = QueueSession()
    }

    // ---------- Para el worker ----------

    data class Pending(val id: Long, val request: DownloadRequest, val format: AudioFormat)

    suspend fun nextRequest(): Pending? = dao.firstRequest()?.let {
        Pending(it.id, json.decodeFromString(DownloadRequest.serializer(), it.requestJson), AudioFormat.fromExtension(it.format))
    }

    suspend fun hasPendingWork(): Boolean =
        dao.requestCount() > 0 || _items.value.any { it.status == SongStatus.Pending }

    suspend fun completeRequest(id: Long) = dao.deleteRequest(id)

    /** Añade canciones sin repetir las que ya están esperando; devuelve cuántas se han omitido. */
    suspend fun addTracks(tracks: List<Track>, format: AudioFormat): Int = mutex.withLock {
        val waiting = _items.value.filter { !it.status.isFinal }.map { key(it.track) }.toSet()
        val fresh = tracks.filter { key(it) !in waiting }
        if (fresh.isNotEmpty()) {
            val ids = dao.insertItems(
                fresh.map {
                    QueueItemEntity(trackJson = json.encodeToString(Track.serializer(), it), format = format.extension, status = SongStatus.Pending.name)
                },
            )
            _items.update { list -> list + fresh.zip(ids) { track, id -> QueueItem(id, track, format, SongStatus.Pending) } }
        }
        tracks.size - fresh.size
    }

    fun pendingItems(): List<QueueItem> = _items.value.filter { it.status == SongStatus.Pending }

    /** Progreso intermedio: solo en memoria. */
    fun reportProgress(id: Long, status: SongStatus, progress: Float) = _items.update { list ->
        list.map { if (it.id == id && !it.status.isFinal) it.copy(status = status, progress = progress) else it }
    }

    suspend fun finish(id: Long, status: SongStatus, error: String? = null) {
        _items.update { list ->
            list.map { if (it.id == id) it.copy(status = status, progress = if (status.isDone) 100f else 0f, error = error) else it }
        }
        dao.updateStatus(id, status.name, error)
    }

    /** Al cancelar o si el proceso murió: lo que no terminó pasa a Cancelado (se puede reintentar). */
    suspend fun cancelUnfinished() {
        val ids = _items.value.filter { !it.status.isFinal }.map { it.id }
        if (ids.isNotEmpty()) {
            dao.updateStatuses(ids, SongStatus.Cancelled.name)
            _items.update { list -> list.map { if (it.id in ids) it.copy(status = SongStatus.Cancelled, progress = 0f) else it } }
        }
        dao.clearRequests()
    }

    fun setPhase(text: String?) = _session.update { it.copy(phase = text) }

    fun addNotice(text: String) = _session.update { it.copy(notices = it.notices + text) }

    fun markCancelling() = _session.update { if (it.isRunning) it.copy(isCancelling = true) else it }

    fun markStarted() = _session.update { it.copy(isRunning = true) }

    fun markStopped() = _session.update { it.copy(isRunning = false, isCancelling = false, phase = null) }

    private fun key(track: Track) =
        track.spotifyId.ifEmpty { "${track.title}|${track.artistText}|${track.albumName}" }.lowercase()
}

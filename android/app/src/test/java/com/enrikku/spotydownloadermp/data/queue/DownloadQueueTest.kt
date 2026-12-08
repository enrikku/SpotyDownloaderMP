package com.enrikku.spotydownloadermp.data.queue

import com.enrikku.spotydownloadermp.domain.DownloadRequest
import com.enrikku.spotydownloadermp.domain.model.AudioFormat
import com.enrikku.spotydownloadermp.domain.model.SongStatus
import com.enrikku.spotydownloadermp.domain.model.Track
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadQueueTest {
    private class FakeDao : QueueDao {
        val items = mutableListOf<QueueItemEntity>()
        val requests = mutableListOf<PendingRequestEntity>()
        private var nextId = 1L

        override suspend fun items() = items.toList()
        override suspend fun insertItems(items: List<QueueItemEntity>) =
            items.map { entity -> (nextId++).also { this.items += entity.copy(id = it) } }
        override suspend fun updateStatus(id: Long, status: String, error: String?) {
            items.replaceAll { if (it.id == id) it.copy(status = status, error = error) else it }
        }
        override suspend fun updateStatuses(ids: List<Long>, status: String) {
            items.replaceAll { if (it.id in ids) it.copy(status = status, error = null) else it }
        }
        override suspend fun clearItems() = items.clear()
        override suspend fun firstRequest() = requests.firstOrNull()
        override suspend fun requestCount() = requests.size
        override suspend fun insertRequest(request: PendingRequestEntity) =
            (nextId++).also { requests += request.copy(id = it) }
        override suspend fun deleteRequest(id: Long) {
            requests.removeAll { it.id == id }
        }
        override suspend fun clearRequests() = requests.clear()
    }

    private val json = Json { ignoreUnknownKeys = true }
    private fun track(id: String) = Track(spotifyId = id, title = "Canción $id", artists = listOf("A"))

    private fun TestScope.queue(dao: QueueDao = FakeDao()) = DownloadQueue(dao, json, this)

    @Test
    fun newSessionClearsThePreviousQueue() = runTest {
        val dao = FakeDao()
        val queue = queue(dao)
        queue.addRequest(DownloadRequest.Tracks(listOf(track("a"))), AudioFormat.MP3)
        queue.completeRequest(queue.nextRequest()!!.id)
        queue.addTracks(listOf(track("a")), AudioFormat.MP3)
        queue.finish(queue.items.value.single().id, SongStatus.Completed)
        queue.markStopped()

        queue.addRequest(DownloadRequest.Tracks(listOf(track("b"))), AudioFormat.FLAC)

        assertTrue(queue.items.value.isEmpty())
        assertTrue(queue.session.value.isRunning)
        val pending = queue.nextRequest()!!
        assertEquals(AudioFormat.FLAC, pending.format)
        assertEquals(listOf(track("b")), (pending.request as DownloadRequest.Tracks).tracks)
    }

    @Test
    fun addingWhileRunningKeepsTheQueueAndSkipsWaitingDuplicates() = runTest {
        val queue = queue()
        queue.addRequest(DownloadRequest.Tracks(emptyList()), AudioFormat.MP3)
        queue.addTracks(listOf(track("a"), track("b")), AudioFormat.MP3)

        queue.addRequest(DownloadRequest.Tracks(emptyList()), AudioFormat.MP3)
        val skipped = queue.addTracks(listOf(track("b"), track("c")), AudioFormat.MP3)

        assertEquals(1, skipped)
        assertEquals(listOf("a", "b", "c"), queue.items.value.map { it.track.spotifyId })
    }

    @Test
    fun retryFailedRequeuesFailedAndCancelledOnly() = runTest {
        val queue = queue()
        queue.addTracks(listOf(track("a"), track("b"), track("c")), AudioFormat.MP3)
        val (a, b, c) = queue.items.value.map { it.id }
        queue.finish(a, SongStatus.Completed)
        queue.finish(b, SongStatus.Failed, "HTTP Error 403")
        queue.finish(c, SongStatus.Cancelled)
        queue.markStopped()

        assertEquals(2, queue.retryFailed())

        assertEquals(listOf(SongStatus.Completed, SongStatus.Pending, SongStatus.Pending), queue.items.value.map { it.status })
        assertEquals(null, queue.items.value[1].error)
        assertTrue(queue.hasPendingWork())
    }

    @Test
    fun cancelKeepsWhatFinishedAndMarksTheRestCancelled() = runTest {
        val dao = FakeDao()
        val queue = queue(dao)
        queue.addRequest(DownloadRequest.Tracks(emptyList()), AudioFormat.MP3)
        queue.addTracks(listOf(track("a"), track("b"), track("c")), AudioFormat.MP3)
        val (a, b) = queue.items.value.map { it.id }
        queue.finish(a, SongStatus.Completed)
        queue.reportProgress(b, SongStatus.Downloading, 40f)

        queue.cancelUnfinished()

        assertEquals(listOf(SongStatus.Completed, SongStatus.Cancelled, SongStatus.Cancelled), queue.items.value.map { it.status })
        assertEquals(listOf("Completed", "Cancelled", "Cancelled"), dao.items.map { it.status })
        assertFalse(queue.hasPendingWork())
    }

    @Test
    fun summaryCountsAndProgress() {
        val items = listOf(
            QueueItem(1, track("a"), AudioFormat.MP3, SongStatus.Completed, 100f),
            QueueItem(2, track("b"), AudioFormat.MP3, SongStatus.AlreadyExisted),
            QueueItem(3, track("c"), AudioFormat.MP3, SongStatus.Failed),
            QueueItem(4, track("d"), AudioFormat.MP3, SongStatus.Downloading, 50f),
        )
        val summary = QueueSummary.of(items)

        assertEquals(1, summary.completed)
        assertEquals(1, summary.alreadyExisted)
        assertEquals(1, summary.failed)
        assertEquals(3, summary.finished)
        // Las fallidas cuentan como terminadas: (100 + 100 + 100 + 50) / 400
        assertEquals(0.875f, summary.progress, 0.001f)
        assertEquals("1 completadas · 1 ya existían · 1 fallidas", DownloadNotifications.summaryText(summary))
    }
}

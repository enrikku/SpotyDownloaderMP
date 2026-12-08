package com.enrikku.spotydownloadermp.ui.downloads

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.enrikku.spotydownloadermp.data.queue.DownloadController
import com.enrikku.spotydownloadermp.data.queue.DownloadQueue
import com.enrikku.spotydownloadermp.data.queue.QueueItem
import com.enrikku.spotydownloadermp.data.queue.QueueSession
import com.enrikku.spotydownloadermp.data.queue.QueueSummary
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DownloadsUiState(
    val items: List<QueueItem> = emptyList(),
    val session: QueueSession = QueueSession(),
) {
    val summary: QueueSummary = QueueSummary.of(items)
    val canCancel: Boolean get() = session.isRunning && !session.isCancelling
    val canRetry: Boolean get() = !session.isRunning && summary.retryable > 0
    val canClear: Boolean get() = !session.isRunning && items.isNotEmpty()
}

@HiltViewModel
class DownloadsViewModel @Inject constructor(
    queue: DownloadQueue,
    private val controller: DownloadController,
) : ViewModel() {

    val state: StateFlow<DownloadsUiState> =
        combine(queue.items, queue.session) { items, session -> DownloadsUiState(items, session) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DownloadsUiState())

    fun cancel() = controller.cancel()

    fun retryFailed() {
        viewModelScope.launch { controller.retryFailed() }
    }

    fun clear() {
        viewModelScope.launch { controller.clear() }
    }
}

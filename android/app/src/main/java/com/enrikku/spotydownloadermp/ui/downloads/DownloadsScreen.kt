package com.enrikku.spotydownloadermp.ui.downloads

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.enrikku.spotydownloadermp.R
import com.enrikku.spotydownloadermp.data.queue.QueueItem
import com.enrikku.spotydownloadermp.data.queue.QueueSession
import com.enrikku.spotydownloadermp.domain.model.AudioFormat
import com.enrikku.spotydownloadermp.domain.model.SongStatus
import com.enrikku.spotydownloadermp.domain.model.Track
import com.enrikku.spotydownloadermp.ui.components.Artwork
import com.enrikku.spotydownloadermp.ui.components.MessageState
import com.enrikku.spotydownloadermp.ui.theme.SpotyTheme

@Composable
fun DownloadsScreen(viewModel: DownloadsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    DownloadsContent(
        state = state,
        onCancel = viewModel::cancel,
        onRetryFailed = viewModel::retryFailed,
        onClear = viewModel::clear,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsContent(
    state: DownloadsUiState,
    onCancel: () -> Unit,
    onRetryFailed: () -> Unit,
    onClear: () -> Unit,
) {
    var errorItemId by rememberSaveable { mutableStateOf<Long?>(null) }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                title = { Text("Descargas") },
                actions = {
                    if (state.canClear) {
                        IconButton(onClick = onClear) {
                            Icon(painterResource(R.drawable.ic_close), contentDescription = "Vaciar la lista")
                        }
                    }
                },
            )
        },
    ) { padding ->
        if (state.items.isEmpty() && !state.session.isRunning) {
            MessageState(
                icon = R.drawable.ic_download,
                title = "No hay descargas",
                body = "Busca un artista, una canción o una playlist y pulsa Descargar.",
                modifier = Modifier.padding(padding),
            )
            return@Scaffold
        }

        LazyColumn(
            contentPadding = PaddingValues(bottom = 24.dp),
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            item(key = "summary") { SummaryHeader(state, onCancel, onRetryFailed) }
            items(state.items, key = { it.id }) { item ->
                QueueRow(
                    item = item,
                    onClick = if (item.status == SongStatus.Failed) ({ errorItemId = item.id }) else null,
                )
            }
        }
    }

    state.items.firstOrNull { it.id == errorItemId }?.let { item ->
        ErrorSheet(item, onDismiss = { errorItemId = null })
    }
}

@Composable
private fun SummaryHeader(state: DownloadsUiState, onCancel: () -> Unit, onRetryFailed: () -> Unit) {
    val summary = state.summary
    val session = state.session
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 8.dp)) {
        Text(
            buildList {
                add("${summary.completed} completadas")
                add("${summary.alreadyExisted} ya existían")
                add("${summary.failed} fallidas")
            }.joinToString(" · "),
            style = MaterialTheme.typography.titleSmall,
        )

        val detail = when {
            session.isCancelling -> "Cancelando…"
            session.phase != null -> session.phase
            session.isRunning -> "${summary.finished} de ${summary.total} terminadas"
            summary.cancelled > 0 -> "Descarga cancelada: ${summary.cancelled} sin terminar"
            else -> null
        }
        if (detail != null) {
            Text(
                detail,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        }

        if (session.isRunning) {
            Spacer(Modifier.height(12.dp))
            if (summary.total == 0) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            } else {
                LinearProgressIndicator(progress = { summary.progress }, modifier = Modifier.fillMaxWidth())
            }
        }

        session.notices.forEach { notice ->
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.Top) {
                Icon(
                    painterResource(R.drawable.ic_info),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp).padding(top = 2.dp),
                )
                Text(
                    notice,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }

        if (state.canCancel || state.canRetry) {
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (state.canCancel) {
                    OutlinedButton(onClick = onCancel) {
                        Icon(painterResource(R.drawable.ic_stop_circle), contentDescription = null, modifier = Modifier.size(18.dp))
                        Text("Cancelar", modifier = Modifier.padding(start = 8.dp))
                    }
                }
                if (state.canRetry) {
                    FilledTonalButton(onClick = onRetryFailed) {
                        Icon(painterResource(R.drawable.ic_replay), contentDescription = null, modifier = Modifier.size(18.dp))
                        Text("Reintentar fallidas (${summary.retryable})", modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
        }
    }
}

@Composable
fun QueueRow(item: QueueItem, onClick: (() -> Unit)?, modifier: Modifier = Modifier) {
    val content: @Composable () -> Unit = {
        Text(item.track.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    val supporting: @Composable () -> Unit = {
        Column {
            Text(statusLine(item), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (item.status.isActive || item.status == SongStatus.Pending) {
                Spacer(Modifier.height(6.dp))
                if (item.status == SongStatus.Pending) {
                    LinearProgressIndicator(progress = { 0f }, modifier = Modifier.fillMaxWidth())
                } else {
                    LinearProgressIndicator(progress = { item.progress / 100f }, modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }
    val leading: @Composable () -> Unit = {
        Artwork(item.track.thumbnailUrl.ifEmpty { item.track.imageUrl }, R.drawable.ic_music_note, size = 48.dp)
    }
    val trailing: @Composable () -> Unit = { StatusIcon(item.status) }

    if (onClick != null) {
        ListItem(
            onClick = onClick,
            modifier = modifier,
            leadingContent = leading,
            trailingContent = trailing,
            supportingContent = supporting,
            content = content,
        )
    } else {
        ListItem(
            modifier = modifier,
            leadingContent = leading,
            trailingContent = trailing,
            supportingContent = supporting,
            content = content,
        )
    }
}

private fun statusLine(item: QueueItem): String = when {
    item.status.isActive -> "${item.status.label} · ${item.progress.toInt()}%"
    item.status == SongStatus.Failed -> "Error · toca para ver el detalle"
    else -> "${item.status.label} · ${item.track.artistText}"
}

@Composable
private fun StatusIcon(status: SongStatus) {
    val (icon, tint) = when (status) {
        SongStatus.Completed -> R.drawable.ic_check_circle_filled to MaterialTheme.colorScheme.primary
        SongStatus.AlreadyExisted -> R.drawable.ic_check_circle_filled to MaterialTheme.colorScheme.outline
        SongStatus.Failed -> R.drawable.ic_error_filled to MaterialTheme.colorScheme.error
        SongStatus.Cancelled -> R.drawable.ic_cancel_filled to MaterialTheme.colorScheme.outline
        SongStatus.Pending -> R.drawable.ic_schedule to MaterialTheme.colorScheme.outline
        else -> return
    }
    Icon(painterResource(icon), contentDescription = status.label, tint = tint)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ErrorSheet(item: QueueItem, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 24.dp).navigationBarsPadding()) {
            Text(item.track.title, style = MaterialTheme.typography.titleLarge)
            Text(
                "${item.track.artistText} · ${item.track.albumName}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))
            SelectionContainer {
                Text(item.error ?: "Error desconocido", style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.height(16.dp))
            Text(
                "Si es un error 403 de YouTube, prueba a actualizar yt-dlp en Ajustes o a bajar las descargas " +
                    "simultáneas, y luego pulsa Reintentar fallidas.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private val previewTrack = Track(title = "Bohemian Rhapsody", artists = listOf("Queen"), albumName = "A Night at the Opera")

@Preview(showBackground = true, heightDp = 640)
@Composable
private fun DownloadsPreview() = SpotyTheme {
    DownloadsContent(
        state = DownloadsUiState(
            items = listOf(
                QueueItem(1, previewTrack, AudioFormat.MP3, SongStatus.Completed, 100f),
                QueueItem(2, previewTrack.copy(title = "Love of My Life"), AudioFormat.MP3, SongStatus.Downloading, 47f),
                QueueItem(3, previewTrack.copy(title = "'39"), AudioFormat.MP3, SongStatus.Failed, error = "HTTP Error 403"),
                QueueItem(4, previewTrack.copy(title = "Seaside Rendezvous"), AudioFormat.MP3, SongStatus.Pending),
            ),
            session = QueueSession(isRunning = true, notices = listOf("1 canción repetida se descarga una sola vez")),
        ),
        onCancel = {}, onRetryFailed = {}, onClear = {},
    )
}

@Preview(showBackground = true)
@Composable
private fun QueueRowPreview() = SpotyTheme {
    QueueRow(QueueItem(1, previewTrack, AudioFormat.FLAC, SongStatus.Converting, 92f), onClick = null)
}


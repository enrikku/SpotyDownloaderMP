package com.enrikku.spotydownloadermp.ui.search

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.enrikku.spotydownloadermp.R
import com.enrikku.spotydownloadermp.domain.model.Album
import com.enrikku.spotydownloadermp.domain.model.AudioFormat
import com.enrikku.spotydownloadermp.domain.model.SearchMode
import com.enrikku.spotydownloadermp.ui.components.Artwork
import com.enrikku.spotydownloadermp.ui.components.FormatSelector
import com.enrikku.spotydownloadermp.ui.components.MessageState
import com.enrikku.spotydownloadermp.ui.theme.SpotyTheme

@Composable
fun SearchScreen(
    onOpenSettings: () -> Unit,
    viewModel: SearchViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // Los permisos se piden al lanzar la primera descarga; si se deniegan se descarga igual
    // (salvo en Android 8 y 9 sin carpeta propia, donde no habría dónde guardar)
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
        if (DownloadPermissions.legacyWrite?.let { results[it] } == false) viewModel.onStoragePermissionDenied() else viewModel.download()
    }
    val onDownload = {
        val missing = DownloadPermissions.missing(context, state.usesCustomFolder)
        if (missing.isEmpty()) viewModel.download() else permissionLauncher.launch(missing.toTypedArray())
    }

    SearchContent(
        state = state,
        onQueryChange = viewModel::onQueryChange,
        onModeChange = viewModel::onModeChange,
        onSearch = viewModel::search,
        onToggleItem = viewModel::toggleSelection,
        onToggleAll = viewModel::toggleSelectAll,
        onFormatChange = viewModel::onFormatChange,
        onDownload = onDownload,
        onOpenSettings = onOpenSettings,
        onMessageShown = viewModel::onMessageShown,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchContent(
    state: SearchUiState,
    onQueryChange: (String) -> Unit,
    onModeChange: (SearchMode) -> Unit,
    onSearch: () -> Unit,
    onToggleItem: (Int) -> Unit,
    onToggleAll: () -> Unit,
    onFormatChange: (AudioFormat) -> Unit,
    onDownload: () -> Unit,
    onOpenSettings: () -> Unit,
    onMessageShown: () -> Unit,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(state.message) {
        state.message?.let {
            snackbarHostState.showSnackbar(it)
            onMessageShown()
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Buscar") },
                actions = {
                    if (state.content is SearchContent.Results) {
                        IconButton(onClick = onToggleAll) {
                            Icon(
                                painterResource(if (state.allSelected) R.drawable.ic_remove_done else R.drawable.ic_done_all),
                                contentDescription = if (state.allSelected) "Seleccionar ninguno" else "Seleccionar todo",
                            )
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            AnimatedVisibility(
                visible = state.selectedCount > 0,
                enter = fadeIn() + scaleIn(),
                exit = fadeOut() + scaleOut(),
                modifier = Modifier.imePadding(),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    FormatSelector(state.format, onFormatChange)
                    ExtendedFloatingActionButton(
                        onClick = onDownload,
                        icon = { Icon(painterResource(R.drawable.ic_download), contentDescription = null) },
                        text = { Text("Descargar (${state.selectedCount})") },
                    )
                }
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            SearchHeader(state, onQueryChange, onModeChange, onSearch)

            // Progreso discreto: ocupa siempre el mismo hueco para que la lista no salte
            Box(Modifier.fillMaxWidth().height(4.dp)) {
                if (state.isLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
            }

            when (val content = state.content) {
                SearchContent.Idle -> MessageState(
                    icon = R.drawable.ic_library_music,
                    title = "Busca música en Spotify",
                    body = when (state.mode) {
                        SearchMode.Artist -> "Escribe un artista para ver sus álbumes y singles."
                        SearchMode.Track -> "Escribe el nombre de una canción."
                        SearchMode.Playlist -> "Busca una playlist pública o pega su enlace de Spotify."
                    },
                )
                SearchContent.Loading -> Unit
                is SearchContent.Empty -> MessageState(icon = R.drawable.ic_search, title = content.message)
                is SearchContent.Error -> MessageState(
                    icon = when {
                        content.fixableInSettings -> R.drawable.ic_key
                        content.isTransient -> R.drawable.ic_wifi_off
                        else -> R.drawable.ic_error_filled
                    },
                    title = "No se pudo buscar",
                    body = content.message,
                    isError = true,
                    primaryAction = when {
                        content.fixableInSettings -> "Ir a Ajustes" to onOpenSettings
                        content.isTransient -> "Reintentar" to onSearch
                        else -> null
                    },
                    secondaryAction = if (content.fixableInSettings) "Reintentar" to onSearch else null,
                )
                is SearchContent.Results -> ResultsList(state, onToggleItem)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchHeader(
    state: SearchUiState,
    onQueryChange: (String) -> Unit,
    onModeChange: (SearchMode) -> Unit,
    onSearch: () -> Unit,
) {
    val focusManager = LocalFocusManager.current
    Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 12.dp)) {
        OutlinedTextField(
            value = state.query,
            onValueChange = onQueryChange,
            placeholder = { Text(SearchUiState.placeholder(state.mode)) },
            leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
            trailingIcon = {
                if (state.query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(painterResource(R.drawable.ic_close), contentDescription = "Borrar")
                    }
                }
            },
            singleLine = true,
            shape = CircleShape,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = {
                focusManager.clearFocus()
                onSearch()
            }),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(12.dp))
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            SearchMode.entries.forEachIndexed { index, mode ->
                SegmentedButton(
                    selected = state.mode == mode,
                    onClick = { onModeChange(mode) },
                    shape = SegmentedButtonDefaults.itemShape(index, SearchMode.entries.size),
                    label = { Text(mode.label) },
                )
            }
        }
    }
}

@Composable
private fun ResultsList(state: SearchUiState, onToggleItem: (Int) -> Unit) {
    val items = state.items
    LazyColumn(
        // Hueco abajo para que el botón de descargar no tape la última fila
        contentPadding = PaddingValues(bottom = 96.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        state.resultsHeader?.let { header ->
            item(key = "header") {
                Text(
                    header,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
        itemsIndexed(items) { index, item -> ResultRow(item, onClick = { onToggleItem(index) }) }
    }
}

@Composable
fun ResultRow(item: ResultItem, onClick: () -> Unit, modifier: Modifier = Modifier) {
    // La fila entera marca o desmarca, y se anuncia como casilla para TalkBack
    ListItem(
        checked = item.selected,
        onCheckedChange = { onClick() },
        modifier = modifier,
        supportingContent = { Text(item.subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingContent = {
            Artwork(
                url = item.imageUrl,
                fallbackIcon = when (item.kind) {
                    ResultKind.Album -> R.drawable.ic_album
                    ResultKind.Track -> R.drawable.ic_music_note
                    ResultKind.Playlist -> R.drawable.ic_queue_music
                },
            )
        },
        trailingContent = { Checkbox(checked = item.selected, onCheckedChange = null) },
    ) {
        Text(item.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Preview(showBackground = true)
@Composable
private fun ResultRowPreview() = SpotyTheme {
    ResultRow(
        ResultItem("A Night at the Opera", "Álbum · 1975 · 12 pistas", "", ResultKind.Album, selected = true),
        onClick = {},
    )
}

@Preview(showBackground = true, heightDp = 640)
@Composable
private fun SearchContentPreview() = SpotyTheme {
    val albums = listOf(
        Album("1", "A Night at the Opera", "1975-11-21", "album", 12, ""),
        Album("2", "News of the World", "1977-10-28", "album", 11, ""),
        Album("3", "Bohemian Rhapsody", "1975-10-31", "single", 2, ""),
    )
    SearchContent(
        state = SearchUiState(
            query = "Queen",
            content = SearchContent.Results(SearchResults.Albums("Queen", albums, collaborations = 4), setOf(0, 1)),
        ),
        onQueryChange = {}, onModeChange = {}, onSearch = {}, onToggleItem = {}, onToggleAll = {},
        onFormatChange = {}, onDownload = {}, onOpenSettings = {}, onMessageShown = {},
    )
}

@Preview(showBackground = true, heightDp = 640)
@Composable
private fun SearchIdlePreview() = SpotyTheme {
    SearchContent(
        state = SearchUiState(mode = SearchMode.Playlist),
        onQueryChange = {}, onModeChange = {}, onSearch = {}, onToggleItem = {}, onToggleAll = {},
        onFormatChange = {}, onDownload = {}, onOpenSettings = {}, onMessageShown = {},
    )
}

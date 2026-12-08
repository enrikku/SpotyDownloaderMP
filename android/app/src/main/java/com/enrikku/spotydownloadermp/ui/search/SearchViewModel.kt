package com.enrikku.spotydownloadermp.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.enrikku.spotydownloadermp.data.queue.DownloadController
import com.enrikku.spotydownloadermp.data.settings.SettingsRepository
import com.enrikku.spotydownloadermp.data.share.IncomingLinks
import com.enrikku.spotydownloadermp.data.spotify.SpotifyRepository
import com.enrikku.spotydownloadermp.domain.AppError
import com.enrikku.spotydownloadermp.domain.DownloadRequest
import com.enrikku.spotydownloadermp.domain.SpotifyLinks
import com.enrikku.spotydownloadermp.domain.model.AudioFormat
import com.enrikku.spotydownloadermp.domain.model.SearchMode
import com.enrikku.spotydownloadermp.ui.navigation.TabRequests
import com.enrikku.spotydownloadermp.ui.navigation.TopLevelDestination
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SearchViewModel @Inject constructor(
    private val spotify: SpotifyRepository,
    private val settings: SettingsRepository,
    private val incomingLinks: IncomingLinks,
    private val downloads: DownloadController,
    private val tabRequests: TabRequests,
) : ViewModel() {

    private val _state = MutableStateFlow(SearchUiState())
    val state: StateFlow<SearchUiState> = _state.asStateFlow()

    private var searchJob: Job? = null

    init {
        viewModelScope.launch {
            settings.settings.collect { s ->
                _state.update { it.copy(format = s.audioFormat, usesCustomFolder = s.outputTreeUri != null) }
            }
        }
        // Enlace compartido desde Spotify u otra app: se busca directamente
        viewModelScope.launch {
            incomingLinks.text.filterNotNull().collect { text ->
                incomingLinks.consume()
                onSharedText(text)
            }
        }
    }

    fun onQueryChange(query: String) {
        _state.update { it.copy(query = query) }
        // Un enlace de playlist funciona desde cualquier modo: se cambia a Playlist automáticamente
        if (SpotifyLinks.playlistId(query) != null && _state.value.mode != SearchMode.Playlist) {
            onModeChange(SearchMode.Playlist)
        }
    }

    /** Al cambiar de modo se limpian los resultados anteriores. */
    fun onModeChange(mode: SearchMode) {
        if (mode == _state.value.mode) return
        searchJob?.cancel()
        _state.update { it.copy(mode = mode, content = SearchContent.Idle) }
    }

    fun onFormatChange(format: AudioFormat) {
        viewModelScope.launch { settings.setAudioFormat(format) }
    }

    fun search() {
        val query = _state.value.query.trim()
        if (query.isEmpty()) return

        val playlistId = SpotifyLinks.playlistId(query)
        if (playlistId != null) onModeChange(SearchMode.Playlist)
        val mode = _state.value.mode

        searchJob?.cancel()
        _state.update { it.copy(content = SearchContent.Loading) }
        searchJob = viewModelScope.launch {
            val content = try {
                when {
                    playlistId != null -> SearchContent.Results(
                        SearchResults.Playlists(listOf(spotify.playlist(playlistId))),
                        selected = setOf(0),
                    )
                    mode == SearchMode.Artist -> artistContent(query)
                    mode == SearchMode.Track -> resultsOrEmpty(
                        SearchResults.Tracks(spotify.searchTracks(query)),
                        "No se encontraron canciones con ese nombre.",
                    )
                    else -> resultsOrEmpty(
                        SearchResults.Playlists(spotify.searchPlaylists(query)),
                        "No se encontraron playlists con ese nombre.",
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: AppError) {
                SearchContent.Error(e.message.orEmpty(), e.fixableInSettings, isTransient = e is AppError.Network || e is AppError.RateLimited)
            } catch (e: Exception) {
                SearchContent.Error("Error inesperado: ${e.message}", fixableInSettings = false, isTransient = true)
            }
            _state.update { it.copy(content = content) }
        }
    }

    private suspend fun artistContent(query: String): SearchContent {
        val discography = spotify.searchArtist(query)
            ?: return SearchContent.Empty("No se encontró ningún artista con ese nombre. Revisa cómo está escrito.")
        return resultsOrEmpty(
            SearchResults.Albums(discography.artistName, discography.albums, discography.collaborations),
            "${discography.artistName} no tiene álbumes ni singles propios.",
        )
    }

    /** Todos los resultados llegan seleccionados. */
    private fun resultsOrEmpty(results: SearchResults, emptyMessage: String): SearchContent =
        if (results.size == 0) SearchContent.Empty(emptyMessage)
        else SearchContent.Results(results, selected = (0 until results.size).toSet())

    fun toggleSelection(index: Int) = updateResults { results ->
        results.copy(selected = if (index in results.selected) results.selected - index else results.selected + index)
    }

    /** Seleccionar todo o, si ya está todo, nada. */
    fun toggleSelectAll() = updateResults { results ->
        val all = (0 until results.results.size).toSet()
        results.copy(selected = if (results.selected == all) emptySet() else all)
    }

    /** Lo seleccionado, en el orden de la lista; null si no hay nada. */
    fun selectionRequest(): DownloadRequest? {
        val current = _state.value.content as? SearchContent.Results ?: return null
        val indices = current.selected.sorted()
        if (indices.isEmpty()) return null
        return when (val results = current.results) {
            is SearchResults.Albums -> DownloadRequest.Albums(indices.map { results.items[it] })
            is SearchResults.Tracks -> DownloadRequest.Tracks(indices.map { results.items[it] })
            is SearchResults.Playlists -> DownloadRequest.Playlists(indices.map { results.items[it] })
        }
    }

    /** Pone lo seleccionado en la cola y lleva a Descargas. */
    fun download() {
        val request = selectionRequest() ?: return
        val format = _state.value.format
        viewModelScope.launch {
            downloads.enqueue(request, format)
            tabRequests.request(TopLevelDestination.Downloads)
        }
    }

    fun onStoragePermissionDenied() = _state.update {
        it.copy(message = "Sin permiso de almacenamiento no se pueden guardar canciones. Elige otra carpeta en Ajustes o concede el permiso.")
    }

    fun onMessageShown() = _state.update { it.copy(message = null) }

    private fun onSharedText(text: String) {
        val id = SpotifyLinks.playlistId(text)
        if (id == null) {
            // Cualquier otro texto se deja en el buscador para que el usuario decida
            _state.update { it.copy(query = text.trim()) }
            return
        }
        onModeChange(SearchMode.Playlist)
        _state.update { it.copy(query = "https://open.spotify.com/playlist/$id") }
        search()
    }

    private fun updateResults(transform: (SearchContent.Results) -> SearchContent.Results) =
        _state.update { state ->
            val results = state.content as? SearchContent.Results ?: return@update state
            state.copy(content = transform(results))
        }
}

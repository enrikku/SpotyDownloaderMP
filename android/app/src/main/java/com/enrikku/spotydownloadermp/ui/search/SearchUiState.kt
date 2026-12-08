package com.enrikku.spotydownloadermp.ui.search

import com.enrikku.spotydownloadermp.domain.model.Album
import com.enrikku.spotydownloadermp.domain.model.AudioFormat
import com.enrikku.spotydownloadermp.domain.model.Playlist
import com.enrikku.spotydownloadermp.domain.model.SearchMode
import com.enrikku.spotydownloadermp.domain.model.Track

/** Resultado de la última búsqueda, según el modo. */
sealed interface SearchResults {
    val size: Int

    data class Albums(val artistName: String, val items: List<Album>, val collaborations: Int) : SearchResults {
        override val size get() = items.size
    }

    data class Tracks(val items: List<Track>) : SearchResults {
        override val size get() = items.size
    }

    data class Playlists(val items: List<Playlist>) : SearchResults {
        override val size get() = items.size
    }
}

enum class ResultKind { Album, Track, Playlist }

/** Una fila de la lista de resultados, ya lista para pintar. */
data class ResultItem(
    val title: String,
    val subtitle: String,
    val imageUrl: String,
    val kind: ResultKind,
    val selected: Boolean,
)

sealed interface SearchContent {
    /** Aún no se ha buscado nada. */
    data object Idle : SearchContent

    data object Loading : SearchContent

    data class Results(val results: SearchResults, val selected: Set<Int>) : SearchContent

    /** La búsqueda fue bien pero no hay nada que mostrar. */
    data class Empty(val message: String) : SearchContent

    data class Error(
        val message: String,
        val fixableInSettings: Boolean,
        /** Sin conexión o Spotify limitando: reintentar tiene sentido. */
        val isTransient: Boolean = false,
    ) : SearchContent
}

data class SearchUiState(
    val mode: SearchMode = SearchMode.Artist,
    val query: String = "",
    val content: SearchContent = SearchContent.Idle,
    val format: AudioFormat = AudioFormat.Default,
    /** Se guarda en una carpeta elegida con SAF: no hacen falta permisos de almacenamiento. */
    val usesCustomFolder: Boolean = false,
    /** Aviso breve (descarga añadida, etc.); la pantalla lo muestra una vez y llama a onMessageShown. */
    val message: String? = null,
) {
    val isLoading: Boolean get() = content is SearchContent.Loading

    val selectedCount: Int get() = (content as? SearchContent.Results)?.selected?.size ?: 0

    val allSelected: Boolean
        get() = (content as? SearchContent.Results)?.let { it.selected.size == it.results.size } ?: false

    /** Encabezado sobre la lista: qué se ha encontrado y si se ha omitido algo. */
    val resultsHeader: String?
        get() = when (val results = (content as? SearchContent.Results)?.results) {
            is SearchResults.Albums -> buildString {
                append(plural(results.size, "lanzamiento", "lanzamientos")).append(" de ").append(results.artistName)
                if (results.collaborations > 0) {
                    append(" · se omiten ").append(results.collaborations)
                    append(if (results.collaborations == 1) " colaboración" else " colaboraciones")
                }
            }
            is SearchResults.Tracks -> plural(results.size, "canción", "canciones")
            is SearchResults.Playlists -> plural(results.size, "playlist", "playlists")
            null -> null
        }

    val items: List<ResultItem>
        get() {
            val current = content as? SearchContent.Results ?: return emptyList()
            val selected = current.selected
            return when (val results = current.results) {
                is SearchResults.Albums -> results.items.mapIndexed { i, album ->
                    ResultItem(
                        title = album.name,
                        subtitle = listOfNotNull(
                            albumTypeLabel(album.albumType),
                            album.releaseDate.take(4).ifEmpty { null },
                            plural(album.totalTracks, "pista", "pistas"),
                        ).joinToString(" · "),
                        imageUrl = album.thumbnailUrl.ifEmpty { album.imageUrl },
                        kind = ResultKind.Album,
                        selected = i in selected,
                    )
                }
                is SearchResults.Tracks -> results.items.mapIndexed { i, track ->
                    ResultItem(
                        title = track.title,
                        subtitle = listOf(track.artistText, track.albumName, track.durationText)
                            .filter { it.isNotBlank() }
                            .joinToString(" · "),
                        imageUrl = track.thumbnailUrl.ifEmpty { track.imageUrl },
                        kind = ResultKind.Track,
                        selected = i in selected,
                    )
                }
                is SearchResults.Playlists -> results.items.mapIndexed { i, playlist ->
                    ResultItem(
                        title = playlist.name,
                        subtitle = "${playlist.owner} · ${plural(playlist.totalTracks, "canción", "canciones")}",
                        imageUrl = playlist.thumbnailUrl.ifEmpty { playlist.imageUrl },
                        kind = ResultKind.Playlist,
                        selected = i in selected,
                    )
                }
            }
        }

    companion object {
        fun placeholder(mode: SearchMode): String = when (mode) {
            SearchMode.Artist -> "Nombre del artista"
            SearchMode.Track -> "Nombre de la canción"
            SearchMode.Playlist -> "Nombre o enlace de la playlist"
        }

        private fun albumTypeLabel(type: String): String? = when (type) {
            "album" -> "Álbum"
            "single" -> "Single"
            "compilation" -> "Recopilatorio"
            else -> null
        }

        fun plural(count: Int, singular: String, plural: String) = "$count ${if (count == 1) singular else plural}"
    }
}

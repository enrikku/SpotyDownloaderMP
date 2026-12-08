package com.enrikku.spotydownloadermp.domain

import com.enrikku.spotydownloadermp.domain.model.Album
import com.enrikku.spotydownloadermp.domain.model.Playlist
import com.enrikku.spotydownloadermp.domain.model.Track
import kotlinx.serialization.Serializable

/**
 * Lo que el usuario ha marcado para descargar. Las canciones de álbumes y playlists se piden a Spotify
 * ya dentro de la descarga en segundo plano, como hace la versión de escritorio.
 */
@Serializable
sealed interface DownloadRequest {
    @Serializable
    data class Tracks(val tracks: List<Track>) : DownloadRequest

    @Serializable
    data class Albums(val albums: List<Album>) : DownloadRequest

    @Serializable
    data class Playlists(val playlists: List<Playlist>) : DownloadRequest
}

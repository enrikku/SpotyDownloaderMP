package com.enrikku.spotydownloadermp.data.spotify

import com.enrikku.spotydownloadermp.domain.model.Album
import com.enrikku.spotydownloadermp.domain.model.Playlist
import com.enrikku.spotydownloadermp.domain.model.Track

/** Álbumes y singles propios de un artista, sin repetidos. */
data class ArtistDiscography(
    val artistName: String,
    val albums: List<Album>,
    /** Lanzamientos de otros artistas en los que solo colabora: se omiten. */
    val collaborations: Int,
)

internal object SpotifyMappers {
    private const val THUMBNAIL_MIN_WIDTH = 160

    /** Spotify ordena las imágenes de mayor a menor. */
    fun largest(images: List<ImageDto>?): String = images?.firstOrNull()?.url.orEmpty()

    /** La más pequeña que siga viéndose bien en una lista. */
    fun thumbnail(images: List<ImageDto>?): String {
        if (images.isNullOrEmpty()) return ""
        return images.filter { (it.width ?: 0) >= THUMBNAIL_MIN_WIDTH }.minByOrNull { it.width ?: 0 }?.url
            ?: images.first().url
    }

    fun album(dto: AlbumDto) = Album(
        id = dto.id,
        name = dto.name,
        releaseDate = dto.releaseDate,
        albumType = dto.albumType,
        totalTracks = dto.totalTracks,
        imageUrl = largest(dto.images),
        thumbnailUrl = thumbnail(dto.images),
    )

    fun playlist(dto: PlaylistDto, fallbackId: String = "") = Playlist(
        id = dto.id ?: fallbackId,
        name = dto.name ?: "Sin nombre",
        owner = dto.owner?.displayName ?: "Desconocido",
        totalTracks = dto.total,
        imageUrl = largest(dto.images),
        thumbnailUrl = thumbnail(dto.images),
    )

    /** Una pista completa (búsqueda o playlist): el álbum viene dentro de la pista. */
    fun track(dto: TrackDto, fallbackAlbum: Album? = null) = Track(
        spotifyId = dto.id.orEmpty(),
        title = dto.name,
        artists = dto.artists.map { it.name }.filter { it.isNotBlank() },
        albumName = dto.album?.name ?: fallbackAlbum?.name.orEmpty(),
        imageUrl = dto.album?.let { largest(it.images) }?.ifEmpty { null } ?: fallbackAlbum?.imageUrl.orEmpty(),
        thumbnailUrl = dto.album?.let { thumbnail(it.images) }?.ifEmpty { null } ?: fallbackAlbum?.thumbnailUrl.orEmpty(),
        releaseDate = dto.album?.releaseDate?.ifEmpty { null } ?: fallbackAlbum?.releaseDate.orEmpty(),
        trackNumber = dto.trackNumber,
        durationMs = dto.durationMs,
    )

    /**
     * Spotify incluye en los álbumes y singles de un artista los lanzamientos de otros en los que solo
     * colabora, y repite álbumes por cada mercado o edición. Se quedan los que tienen al artista como
     * principal y el primero de cada nombre.
     */
    fun discography(artist: ArtistDto, albums: List<AlbumDto>): ArtistDiscography {
        val seenNames = HashSet<String>()
        var collaborations = 0
        val result = albums.mapNotNull { album ->
            when {
                album.artists.firstOrNull()?.id != artist.id -> {
                    collaborations++
                    null
                }
                !seenNames.add(album.name) -> null
                else -> album(album)
            }
        }
        return ArtistDiscography(artist.name, result, collaborations)
    }
}

package com.enrikku.spotydownloadermp.data.spotify

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// Solo los campos que usa la app; el Json ignora el resto. Desde febrero de 2026 las playlists
// usan "items"/"item" en lugar de "tracks"/"track": se leen los dos por si alguna respuesta aún trae el antiguo.

@Serializable
data class TokenResponse(
    @SerialName("access_token") val accessToken: String,
    @SerialName("expires_in") val expiresIn: Long = 3600,
)

@Serializable
data class ImageDto(val url: String, val width: Int? = null, val height: Int? = null)

@Serializable
data class ArtistDto(val id: String? = null, val name: String = "")

@Serializable
data class AlbumDto(
    val id: String = "",
    val name: String = "",
    @SerialName("album_type") val albumType: String = "",
    @SerialName("release_date") val releaseDate: String = "",
    @SerialName("total_tracks") val totalTracks: Int = 0,
    val images: List<ImageDto>? = null,
    val artists: List<ArtistDto> = emptyList(),
)

@Serializable
data class TrackDto(
    val id: String? = null,
    val name: String = "",
    val type: String = "track",
    val artists: List<ArtistDto> = emptyList(),
    val album: AlbumDto? = null,
    @SerialName("track_number") val trackNumber: Int = 0,
    @SerialName("duration_ms") val durationMs: Int = 0,
)

@Serializable
data class TotalDto(val total: Int = 0)

@Serializable
data class OwnerDto(val id: String? = null, @SerialName("display_name") val displayName: String? = null)

@Serializable
data class PlaylistDto(
    val id: String? = null,
    val name: String? = null,
    val owner: OwnerDto? = null,
    val images: List<ImageDto>? = null,
    val items: TotalDto? = null,
    val tracks: TotalDto? = null,
) {
    val total: Int get() = items?.total ?: tracks?.total ?: 0
}

@Serializable
data class PlaylistItemDto(
    val item: TrackDto? = null,
    val track: TrackDto? = null,
) {
    val content: TrackDto? get() = item ?: track
}

@Serializable
data class PagingDto<T>(
    val items: List<T?> = emptyList(),
    val next: String? = null,
    val total: Int = 0,
)

@Serializable
data class SearchResponse(
    val artists: PagingDto<ArtistDto>? = null,
    val tracks: PagingDto<TrackDto>? = null,
    val playlists: PagingDto<PlaylistDto>? = null,
)

/** {"error": {"status": 404, "message": "..."}} en la API y {"error": "invalid_client"} en el token. */
@Serializable
data class ApiErrorBody(val error: ApiErrorDetail? = null)

@Serializable
data class ApiErrorDetail(val status: Int = 0, val message: String? = null, val reason: String? = null)

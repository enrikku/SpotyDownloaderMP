package com.enrikku.spotydownloadermp.domain.model

import kotlinx.serialization.Serializable

/** Una canción de Spotify con los metadatos que se escriben en el archivo. */
@Serializable
data class Track(
    val spotifyId: String = "",
    val title: String,
    /** En orden: el primero es el artista principal (carpeta y artista del álbum). */
    val artists: List<String>,
    val albumName: String = "",
    /** Carátula grande, la que se incrusta en el archivo. */
    val imageUrl: String = "",
    /** Carátula pequeña para las listas; vacía = usar imageUrl. */
    val thumbnailUrl: String = "",
    /** "2021", "2021-05" o "2021-05-14", según la precisión que dé Spotify. */
    val releaseDate: String = "",
    val trackNumber: Int = 0,
    /** Duración real en Spotify, para elegir el vídeo de YouTube que mejor encaja. */
    val durationMs: Int = 0,
) {
    val primaryArtist: String get() = artists.firstOrNull()?.trim().orEmpty()
    val artistText: String get() = artists.joinToString(", ")
    val year: Int? get() = releaseDate.substringBefore('-').toIntOrNull()
    val durationText: String get() = formatDuration(durationMs)
}

@Serializable
data class Album(
    val id: String,
    val name: String,
    val releaseDate: String,
    /** album, single o compilation */
    val albumType: String,
    val totalTracks: Int,
    val imageUrl: String,
    val thumbnailUrl: String = "",
)

@Serializable
data class Playlist(
    val id: String,
    val name: String,
    val owner: String,
    val totalTracks: Int,
    val imageUrl: String,
    val thumbnailUrl: String = "",
)

enum class AudioFormat(val extension: String, val label: String, val mimeType: String) {
    MP3("mp3", "MP3", "audio/mpeg"),
    FLAC("flac", "FLAC", "audio/flac"),
    WAV("wav", "WAV", "audio/x-wav"),
    M4A("m4a", "M4A", "audio/mp4"),
    OPUS("opus", "OPUS", "audio/ogg");

    companion object {
        val Default = MP3
        fun fromExtension(value: String?): AudioFormat = entries.firstOrNull { it.extension == value } ?: Default
    }
}

enum class SearchMode(val label: String) {
    Artist("Artista"),
    Track("Canción"),
    Playlist("Playlist"),
}

/** "03:25", como en la versión de escritorio. */
fun formatDuration(durationMs: Int): String {
    val totalSeconds = (durationMs.coerceAtLeast(0) / 1000)
    return "%02d:%02d".format(totalSeconds / 60, totalSeconds % 60)
}

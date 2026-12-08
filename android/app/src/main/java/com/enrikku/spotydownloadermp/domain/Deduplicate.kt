package com.enrikku.spotydownloadermp.domain

import com.enrikku.spotydownloadermp.domain.model.Track

/**
 * Quita las canciones repetidas (la misma puede estar en varias playlists) y se queda con la primera.
 * Sin id de Spotify se compara por título, artistas y álbum sin distinguir mayúsculas.
 */
fun List<Track>.deduplicate(): List<Track> {
    val seen = HashSet<String>()
    return filter { track ->
        val key = track.spotifyId.ifEmpty { "${track.title}|${track.artistText}|${track.albumName}" }
        seen.add(key.lowercase())
    }
}

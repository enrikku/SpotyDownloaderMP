package com.enrikku.spotydownloadermp.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SpotifyLinksTest {
    private val id = "37i9dQZF1DXcBWIGoYBM5M"

    @Test
    fun recognisesPlaylistLinks() {
        listOf(
            "https://open.spotify.com/playlist/$id",
            "https://open.spotify.com/playlist/$id?si=abc123def",
            "open.spotify.com/playlist/$id",
            "https://open.spotify.com/intl-es/playlist/$id",
            "https://open.spotify.com/intl-pt-br/playlist/$id?si=x",
            "https://open.spotify.com/embed/playlist/$id",
            "spotify:playlist:$id",
            "  https://open.spotify.com/playlist/$id  ",
            // Lo que llega al compartir desde la app de Spotify
            "Escucha esta playlist https://open.spotify.com/playlist/$id?si=abc",
        ).forEach { assertEquals(it, id, SpotifyLinks.playlistId(it)) }
    }

    @Test
    fun ignoresEverythingElse() {
        listOf(
            "rock clásico",
            "https://open.spotify.com/album/$id",
            "https://open.spotify.com/track/$id",
            "https://open.spotify.com/playlist/short",
            "",
            null,
        ).forEach { assertNull(it, SpotifyLinks.playlistId(it)) }
    }
}

package com.enrikku.spotydownloadermp.domain

import com.enrikku.spotydownloadermp.domain.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class DeduplicateTest {
    @Test
    fun removesRepeatedSpotifyIdsKeepingFirst() {
        val first = Track(spotifyId = "a", title = "Uno", artists = emptyList())
        val songs = listOf(
            first,
            Track(spotifyId = "b", title = "Dos", artists = emptyList()),
            Track(spotifyId = "a", title = "Uno (otra playlist)", artists = emptyList()),
        )

        val result = songs.deduplicate()

        assertEquals(2, result.size)
        assertSame(first, result[0])
    }

    @Test
    fun fallsBackToTitleArtistAndAlbumWithoutId() {
        val songs = listOf(
            Track(title = "Song", artists = listOf("Artist"), albumName = "Album"),
            Track(title = "song", artists = listOf("artist"), albumName = "album"),
            Track(title = "Song", artists = listOf("Artist"), albumName = "Other album"),
        )

        assertEquals(2, songs.deduplicate().size)
    }
}

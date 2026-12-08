package com.enrikku.spotydownloadermp.ui.search

import com.enrikku.spotydownloadermp.domain.model.Album
import com.enrikku.spotydownloadermp.domain.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchUiStateTest {
    private val albums = listOf(
        Album("1", "A Night at the Opera", "1975-11-21", "album", 12, "big", "thumb"),
        Album("2", "Bohemian Rhapsody", "1975-10-31", "single", 1, "big2"),
    )

    @Test
    fun albumRowsShowTypeYearAndTracks() {
        val state = SearchUiState(content = SearchContent.Results(SearchResults.Albums("Queen", albums, 0), setOf(0)))

        val items = state.items

        assertEquals("Álbum · 1975 · 12 pistas", items[0].subtitle)
        assertEquals("Single · 1975 · 1 pista", items[1].subtitle)
        assertEquals("thumb", items[0].imageUrl)
        assertEquals("big2", items[1].imageUrl)
        assertTrue(items[0].selected)
        assertFalse(items[1].selected)
        assertEquals(1, state.selectedCount)
        assertFalse(state.allSelected)
        assertEquals("2 lanzamientos de Queen", state.resultsHeader)
    }

    @Test
    fun headerMentionsOmittedCollaborations() {
        val state = SearchUiState(content = SearchContent.Results(SearchResults.Albums("Queen", albums, 3), setOf(0, 1)))
        assertEquals("2 lanzamientos de Queen · se omiten 3 colaboraciones", state.resultsHeader)
        assertTrue(state.allSelected)
    }

    @Test
    fun trackRowsShowArtistsAlbumAndDuration() {
        val track = Track(title = "Get Lucky", artists = listOf("Daft Punk", "Pharrell Williams"), albumName = "RAM", durationMs = 249_000)
        val state = SearchUiState(content = SearchContent.Results(SearchResults.Tracks(listOf(track)), setOf(0)))

        assertEquals("Daft Punk, Pharrell Williams · RAM · 04:09", state.items.single().subtitle)
        assertEquals("1 canción", state.resultsHeader)
    }
}

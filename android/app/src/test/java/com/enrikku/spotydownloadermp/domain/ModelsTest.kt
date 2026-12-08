package com.enrikku.spotydownloadermp.domain

import com.enrikku.spotydownloadermp.domain.model.AudioFormat
import com.enrikku.spotydownloadermp.domain.model.SongStatus
import com.enrikku.spotydownloadermp.domain.model.Track
import com.enrikku.spotydownloadermp.domain.model.formatDuration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelsTest {
    @Test
    fun statusGroups() {
        assertTrue(SongStatus.Completed.isDone && SongStatus.AlreadyExisted.isDone)
        assertFalse(SongStatus.Failed.isDone)
        assertTrue(SongStatus.Failed.isRetryable && SongStatus.Cancelled.isRetryable)
        assertFalse(SongStatus.Completed.isRetryable || SongStatus.Pending.isRetryable)
    }

    @Test
    fun songFolderUsesPrimaryArtistAndSanitizedNames() {
        val track = Track(title = "What?", artists = listOf("AC/DC", "Otro"), albumName = "Album... ")
        assertEquals("AC_DC", FileNames.artistFolder(track))
        assertEquals("Album", FileNames.albumFolder(track))
        assertEquals("What_.flac", FileNames.fileName(track, AudioFormat.FLAC))
    }

    @Test
    fun yearComesFromReleaseDate() {
        assertEquals(1975, Track(title = "t", artists = emptyList(), releaseDate = "1975-10-31").year)
        assertEquals(2001, Track(title = "t", artists = emptyList(), releaseDate = "2001").year)
        assertNull(Track(title = "t", artists = emptyList()).year)
    }

    @Test
    fun formatsDurationAndRemembersFormat() {
        assertEquals("05:55", formatDuration(355_000))
        assertEquals(AudioFormat.OPUS, AudioFormat.fromExtension("opus"))
        assertEquals(AudioFormat.MP3, AudioFormat.fromExtension("ogg"))
    }
}

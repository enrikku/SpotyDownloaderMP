package com.enrikku.spotydownloadermp.domain

import com.enrikku.spotydownloadermp.domain.VideoSelection.chooseBestCandidate
import com.enrikku.spotydownloadermp.domain.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VideoSelectionTest {
    private fun song(title: String, artist: String, seconds: Int) =
        Track(title = title, artists = listOf(artist), durationMs = seconds * 1000)

    private fun candidate(id: String, duration: Double?, channel: String, title: String) =
        VideoCandidate(id, duration, channel, title)

    @Test
    fun parseCandidatesReadsTabSeparatedLines() {
        val stdout = "abc123\t355\tQueen Official\tBohemian Rhapsody\n" +
            "def456\tNA\tNA\tTitle\twith tab\n" +
            "\n" +
            "malformed line\n"

        val candidates = VideoSelection.parseCandidates(stdout)

        assertEquals(2, candidates.size)
        assertEquals(candidate("abc123", 355.0, "Queen Official", "Bohemian Rhapsody"), candidates[0])
        assertNull(candidates[1].duration)
        assertEquals("", candidates[1].channel)
        assertEquals("Title\twith tab", candidates[1].title)
    }

    @Test
    fun parseCandidatesAcceptsDecimalDurations() =
        assertEquals(212.5, VideoSelection.parseCandidates("id\t212.5\tch\tt")[0].duration!!, 0.0)

    @Test
    fun prefersClosestDuration() {
        val song = song("Bohemian Rhapsody", "Queen", 355)
        val candidates = listOf(
            candidate("long", 420.0, "Someone", "Queen - Bohemian Rhapsody"),
            candidate("exact", 356.0, "Someone", "Queen - Bohemian Rhapsody"),
        )

        assertEquals("exact", chooseBestCandidate(candidates, song).id)
    }

    @Test
    fun avoidsLiveVersionsEvenWithSimilarDuration() {
        val song = song("Bohemian Rhapsody", "Queen", 355)
        val candidates = listOf(
            candidate("live", 355.0, "Queen Official", "Queen - Bohemian Rhapsody (Live Aid 1985)"),
            candidate("studio", 360.0, "Someone", "Queen - Bohemian Rhapsody"),
        )

        assertEquals("studio", chooseBestCandidate(candidates, song).id)
    }

    @Test
    fun acceptsLiveVersionWhenSpotifyTrackIsLive() {
        val song = song("Bohemian Rhapsody - Live Aid", "Queen", 300)
        val candidates = listOf(
            candidate("studio", 355.0, "Queen Official", "Queen - Bohemian Rhapsody"),
            candidate("live", 301.0, "Queen Official", "Queen - Bohemian Rhapsody (Live Aid 1985)"),
        )

        assertEquals("live", chooseBestCandidate(candidates, song).id)
    }

    @Test
    fun prefersTopicAndOfficialChannelsOverUploadsWithSameDuration() {
        val song = song("Despechá", "ROSALÍA", 159)
        val candidates = listOf(
            candidate("lyrics", 159.0, "Vibe Music", "ROSALÍA - DESPECHA (Letra/Lyrics)"),
            candidate("official", 159.0, "ROSALIA", "ROSALÍA - DESPECHÁ"),
            candidate("topic", 159.0, "ROSALÍA - Topic", "DESPECHÁ"),
        )

        assertEquals("topic", chooseBestCandidate(candidates, song).id)
        assertEquals("official", chooseBestCandidate(candidates.take(2), song).id)
    }

    @Test
    fun prefersOfficialAudioOverMusicVideo() {
        val song = song("Get Lucky", "Daft Punk", 249)
        val candidates = listOf(
            candidate("video", 249.0, "Someone", "Daft Punk - Get Lucky (Official Video)"),
            candidate("audio", 249.0, "Someone", "Daft Punk - Get Lucky (Official Audio)"),
        )

        assertEquals("audio", chooseBestCandidate(candidates, song).id)
    }

    @Test
    fun withoutDurationsKeepsYouTubeOrder() {
        val song = song("Song", "Artist", 0)
        val candidates = listOf(
            candidate("first", null, "A", "Artist - Song"),
            candidate("second", null, "B", "Artist - Song"),
        )

        assertEquals("first", chooseBestCandidate(candidates, song).id)
    }

    @Test(expected = IllegalArgumentException::class)
    fun chooseBestCandidateRejectsEmptyList() {
        chooseBestCandidate(emptyList(), song("a", "b", 1))
    }

    @Test
    fun normalizeRemovesCaseAndAccents() {
        listOf("ROSALÍA" to "rosalia", "  Acústico " to "acustico", "Beyoncé" to "beyonce")
            .forEach { (input, expected) -> assertEquals(expected, VideoSelection.normalize(input)) }
    }

    @Test
    fun parseDownloadPercentReadsProgressLines() {
        listOf(
            "[download]  45.3% of    5.70MiB at  2.26MiB/s ETA 00:02" to 45.3,
            "[download] 100% of    5.70MiB in 00:00:01 at 4.56MiB/s" to 100.0,
            "[download]   0.0% of    5.70MiB" to 0.0,
        ).forEach { (line, expected) -> assertEquals(line, expected, VideoSelection.parseDownloadPercent(line)!!, 0.0) }
    }

    @Test
    fun parseDownloadPercentIgnoresOtherLines() {
        listOf(
            "[ExtractAudio] Destination: song.mp3",
            "[download] Destination: song.webm",
            "[youtube] abc: Downloading webpage",
        ).forEach { assertNull(it, VideoSelection.parseDownloadPercent(it)) }
    }

    @Test
    fun searchQueryUsesPrimaryArtist() =
        assertEquals(
            "Daft Punk - Get Lucky audio",
            VideoSelection.searchQuery(Track(title = "Get Lucky", artists = listOf("Daft Punk", "Pharrell Williams"))),
        )
}

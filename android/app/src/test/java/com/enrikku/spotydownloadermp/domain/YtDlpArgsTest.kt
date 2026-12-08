package com.enrikku.spotydownloadermp.domain

import com.enrikku.spotydownloadermp.domain.model.AudioFormat
import com.enrikku.spotydownloadermp.domain.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class YtDlpArgsTest {
    private val track = Track(
        title = "It's 100% Live",
        artists = listOf("Queen", "David Bowie"),
        albumName = "Hot Space",
        releaseDate = "1982-05-21",
        trackNumber = 11,
    )

    @Test
    fun searchUsesEightResultsAndThePrintTemplate() = assertEquals(
        listOf(
            "ytsearch8:Queen - It's 100% Live audio",
            "--flat-playlist",
            "--encoding", "utf-8",
            "--print", "%(id)s\t%(duration)s\t%(channel)s\t%(title)s",
        ),
        YtDlpArgs.search(track),
    )

    @Test
    fun downloadUsesTheDesktopArgumentsAndEscapesPercent() = assertEquals(
        listOf(
            "https://www.youtube.com/watch?v=abc",
            "-x", "--audio-format", "mp3", "--audio-quality", "0",
            "--no-playlist", "--no-overwrites", "--newline",
            "-o", "/cache/w/It's 100%% Live.%(ext)s",
        ),
        YtDlpArgs.download("abc", AudioFormat.MP3, "/cache/w/It's 100% Live", track),
    )

    @Test
    fun onlyOpusAsksFfmpegForTags() {
        assertFalse(YtDlpArgs.download("abc", AudioFormat.FLAC, "/x", track).contains("--postprocessor-args"))
        val opus = YtDlpArgs.download("abc", AudioFormat.OPUS, "/x", track)
        assertEquals("ExtractAudio+ffmpeg_o:" + YtDlpArgs.ffmpegMetadata(track), opus.last())
    }

    @Test
    fun ffmpegMetadataQuotesValuesForShlex() = assertEquals(
        "-metadata 'title=It'\"'\"'s 100% Live' -metadata 'album=Hot Space' " +
            "-metadata 'artist=Queen; David Bowie' -metadata 'album_artist=Queen' " +
            "-metadata 'track=11' -metadata 'date=1982'",
        YtDlpArgs.ffmpegMetadata(track),
    )
}

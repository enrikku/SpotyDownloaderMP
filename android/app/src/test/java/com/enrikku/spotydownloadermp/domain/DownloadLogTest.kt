package com.enrikku.spotydownloadermp.domain

import com.enrikku.spotydownloadermp.domain.model.Track
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime

class DownloadLogTest {
    private val now = LocalDateTime.of(2026, 7, 8, 21, 33, 20)
    private val track = Track(
        title = "Bohemian Rhapsody",
        artists = listOf("Queen"),
        albumName = "A Night at the Opera",
        trackNumber = 1,
    )

    @Test
    fun okEntry() = assertEquals(
        "[2026-07-08 21:33:20] OK    | Bohemian Rhapsody | A Night at the Opera | pista 1\n",
        DownloadLog.entry(track, DownloadLog.Result.Ok, now),
    )

    @Test
    fun skippedEntry() = assertEquals(
        "[2026-07-08 21:33:20] SKIP  | Bohemian Rhapsody | A Night at the Opera | pista 1 (ya existía)\n",
        DownloadLog.entry(track, DownloadLog.Result.Skipped, now),
    )

    @Test
    fun errorEntryIndentsEachDetailLine() = assertEquals(
        "[2026-07-08 21:33:20] ERROR | Bohemian Rhapsody | A Night at the Opera | pista 1\n" +
            "              yt-dlp (código 1): ERROR: unable to download video data: HTTP Error 403\n" +
            "              segunda línea\n",
        DownloadLog.entry(
            track,
            DownloadLog.Result.Error("yt-dlp (código 1): ERROR: unable to download video data: HTTP Error 403\n\n  segunda línea  "),
            now,
        ),
    )
}

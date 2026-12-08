package com.enrikku.spotydownloadermp.data.download

import com.enrikku.spotydownloadermp.data.storage.FileMusicStore
import com.enrikku.spotydownloadermp.domain.model.AudioFormat
import com.enrikku.spotydownloadermp.domain.model.SongStatus
import com.enrikku.spotydownloadermp.domain.model.Track
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

class DownloadEngineTest {
    private lateinit var baseDir: File
    private lateinit var workDir: File
    private val track = Track(title = "Canción", artists = listOf("Artista", "Otro"), albumName = "Álbum", trackNumber = 2, durationMs = 200_000)
    private val reported = mutableListOf<Pair<SongStatus, Float>>()

    @Before
    fun setUp() {
        baseDir = Files.createTempDirectory("SpotyTests_").toFile()
        workDir = Files.createTempDirectory("SpotyWork_").toFile()
    }

    @After
    fun tearDown() {
        baseDir.deleteRecursively()
        workDir.deleteRecursively()
    }

    private class FakeYtDlp(
        val searchOutput: String = "abc\t199\tArtista - Topic\tCanción\nxyz\t320\tAlguien\tCanción (Live)",
        val downloadError: String? = null,
        /** Búsquedas que YouTube devuelve vacías (se compara con el argumento ytsearch). */
        val emptySearchesContaining: String? = null,
    ) : YtDlp {
        val calls = mutableListOf<List<String>>()

        override suspend fun run(args: List<String>, onLine: ((String) -> Unit)?): YtDlpResult {
            calls += args
            if (args.first().startsWith("ytsearch")) {
                val empty = emptySearchesContaining != null && args.first().contains(emptySearchesContaining)
                return YtDlpResult(0, if (empty) "" else searchOutput, "")
            }
            if (downloadError != null) return YtDlpResult(1, "", downloadError)
            onLine?.invoke("[download]  50.0% of 5.00MiB at 1.00MiB/s ETA 00:02")
            onLine?.invoke("[ExtractAudio] Destination: x")
            val template = args[args.indexOf("-o") + 1]
            val format = args[args.indexOf("--audio-format") + 1]
            File(template.replace(".%(ext)s", ".$format")).writeText("audio")
            return YtDlpResult(0, "", "")
        }

        override suspend fun version() = "2026.12.01"
        override suspend fun update() = "ok"
    }

    private class FakeTagger : AudioTagger {
        val tagged = mutableListOf<File>()
        override fun handles(format: AudioFormat) = format != AudioFormat.OPUS
        override fun tag(file: File, track: Track, cover: ByteArray?) {
            tagged += file
        }
    }

    private val noCovers = CoverLoader { null }

    private fun engine(ytDlp: YtDlp, tagger: AudioTagger = FakeTagger()) = DownloadEngine(ytDlp, tagger, noCovers, workDir)

    private fun logText() = File(baseDir, "Artista/download.log").readText()

    @Test
    fun existingFileIsSkippedWithoutTouchingIt() = runTest {
        val songDir = File(baseDir, "Artista/Álbum").apply { mkdirs() }
        val file = File(songDir, "Canción.mp3").apply { writeText("contenido original") }
        val lastWrite = file.lastModified()
        val ytDlp = FakeYtDlp()

        val outcome = engine(ytDlp).download(track, AudioFormat.MP3, FileMusicStore(baseDir)) { s, p -> reported += s to p }

        assertEquals(DownloadOutcome.AlreadyExisted, outcome)
        assertTrue(reported.isEmpty())
        assertTrue(ytDlp.calls.isEmpty())
        assertEquals("contenido original", file.readText())
        assertEquals(lastWrite, file.lastModified())
        assertTrue(logText().contains("SKIP  | Canción | Álbum | pista 2 (ya existía)"))
    }

    @Test
    fun downloadsTagsAndSavesInArtistAlbumFolder() = runTest {
        val tagger = FakeTagger()
        val ytDlp = FakeYtDlp()

        val outcome = engine(ytDlp, tagger).download(track, AudioFormat.FLAC, FileMusicStore(baseDir)) { s, p -> reported += s to p }

        assertEquals(DownloadOutcome.Downloaded, outcome)
        assertEquals("audio", File(baseDir, "Artista/Álbum/Canción.flac").readText())
        assertEquals(1, tagger.tagged.size)
        // Se descarga el vídeo del canal Topic, no el directo
        assertEquals("https://www.youtube.com/watch?v=abc", ytDlp.calls[1][0])
        assertEquals(
            listOf(SongStatus.Searching, SongStatus.Downloading, SongStatus.Downloading, SongStatus.Converting, SongStatus.Tagging),
            reported.map { it.first },
        )
        assertEquals(47.5f, reported[2].second, 0.01f)
        assertTrue(logText().contains("OK    | Canción | Álbum | pista 2"))
        // La carpeta temporal se borra
        assertTrue(workDir.listFiles()!!.isEmpty())
    }

    @Test
    fun emptySearchIsRetriedWithSimplerQueries() = runTest {
        val ytDlp = FakeYtDlp(emptySearchesContaining = " audio")

        val outcome = engine(ytDlp).download(track, AudioFormat.MP3, FileMusicStore(baseDir)) { _, _ -> }

        assertEquals(DownloadOutcome.Downloaded, outcome)
        assertEquals(listOf("ytsearch8:Artista - Canción audio", "ytsearch8:Artista Canción"), ytDlp.calls.take(2).map { it.first() })
        assertEquals("https://www.youtube.com/watch?v=abc", ytDlp.calls[2][0])
    }

    @Test
    fun notFoundAfterEverySearch() = runTest {
        val ytDlp = FakeYtDlp(emptySearchesContaining = "ytsearch")
        try {
            engine(ytDlp).download(track, AudioFormat.MP3, FileMusicStore(baseDir)) { _, _ -> }
            fail("Se esperaba DownloadFailure")
        } catch (e: DownloadFailure) {
            assertEquals("No se encontró en YouTube: Artista - Canción audio", e.message)
            assertEquals(
                listOf("ytsearch8:Artista - Canción audio", "ytsearch8:Artista Canción", "ytsearch8:Canción Artista", "ytsearch8:Canción"),
                ytDlp.calls.map { it.first() },
            )
        }
    }

    @Test
    fun opusIsTaggedByFfmpegDuringConversion() = runTest {
        val tagger = FakeTagger()
        val ytDlp = FakeYtDlp()

        engine(ytDlp, tagger).download(track, AudioFormat.OPUS, FileMusicStore(baseDir)) { s, p -> reported += s to p }

        assertTrue(tagger.tagged.isEmpty())
        assertTrue(ytDlp.calls[1].contains("--postprocessor-args"))
        assertFalse(reported.any { it.first == SongStatus.Tagging })
    }

    @Test
    fun ytDlpErrorIsLoggedAndReported() = runTest {
        val ytDlp = FakeYtDlp(downloadError = "ERROR: unable to download video data: HTTP Error 403")
        try {
            engine(ytDlp).download(track, AudioFormat.MP3, FileMusicStore(baseDir)) { _, _ -> }
            fail("Se esperaba DownloadFailure")
        } catch (e: DownloadFailure) {
            assertEquals("yt-dlp (código 1): ERROR: unable to download video data: HTTP Error 403", e.message)
        }
        assertTrue(logText().contains("ERROR | Canción | Álbum | pista 2\n              yt-dlp (código 1): ERROR"))
        assertFalse(File(baseDir, "Artista/Álbum/Canción.mp3").exists())
    }
}

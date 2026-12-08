package com.enrikku.spotydownloadermp

import android.graphics.Bitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.enrikku.spotydownloadermp.data.download.DownloadEngine
import com.enrikku.spotydownloadermp.data.download.DownloadOutcome
import com.enrikku.spotydownloadermp.data.download.JAudioTagger
import com.enrikku.spotydownloadermp.data.download.YoutubeDlAndroid
import com.enrikku.spotydownloadermp.data.storage.FileMusicStore
import com.enrikku.spotydownloadermp.domain.model.AudioFormat
import com.enrikku.spotydownloadermp.domain.model.Track
import kotlinx.coroutines.runBlocking
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Descarga de verdad con yt-dlp y ffmpeg (necesita red). Úsala para comprobar un cambio en los
 * argumentos o tras actualizar youtubedl-android:
 * ./gradlew connectedDebugAndroidTest
 */
@RunWith(AndroidJUnit4::class)
class RealDownloadTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val root = File(context.cacheDir, "real-test-music")
    private val work = File(context.cacheDir, "real-test-work")

    // Una canción muy corta (23 s) para que la prueba sea rápida
    private val track = Track(
        spotifyId = "test",
        title = "Her Majesty - Remastered 2009",
        artists = listOf("The Beatles"),
        albumName = "Abbey Road (Remastered)",
        releaseDate = "1969-09-26",
        trackNumber = 17,
        durationMs = 25_000,
    )

    private val cover: ByteArray = ByteArrayOutputStream().use { out ->
        Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 80, out)
        out.toByteArray()
    }

    private val engine = DownloadEngine(YoutubeDlAndroid(context), JAudioTagger(), { cover }, work)

    @After
    fun cleanUp() {
        root.deleteRecursively()
        work.deleteRecursively()
    }

    private fun download(format: AudioFormat): File = runBlocking {
        val store = FileMusicStore(root)
        val outcome = engine.download(track, format, store) { _, _ -> }
        assertEquals(DownloadOutcome.Downloaded, outcome)
        File(root, "The Beatles/Abbey Road (Remastered)/Her Majesty - Remastered 2009.${format.extension}").also {
            assertTrue("No existe ${it.path}", it.exists() && it.length() > 50_000)
        }
    }

    @Test
    fun mp3WithTagsAndCover() {
        val tag = AudioFileIO.read(download(AudioFormat.MP3)).tag
        assertEquals("Her Majesty - Remastered 2009", tag.getFirst(FieldKey.TITLE))
        assertEquals("Abbey Road (Remastered)", tag.getFirst(FieldKey.ALBUM))
        assertEquals("The Beatles", tag.getFirst(FieldKey.ALBUM_ARTIST))
        assertEquals("17", tag.getFirst(FieldKey.TRACK))
        assertEquals("1969", tag.getFirst(FieldKey.YEAR))
        assertNotNull(tag.firstArtwork)

        // La segunda vez ya existe: no se vuelve a descargar
        val second = runBlocking { engine.download(track, AudioFormat.MP3, FileMusicStore(root)) { _, _ -> } }
        assertEquals(DownloadOutcome.AlreadyExisted, second)
        assertTrue(File(root, "The Beatles/download.log").readText().contains("SKIP  | Her Majesty"))
    }

    @Test
    fun flacWithTags() {
        val tag = AudioFileIO.read(download(AudioFormat.FLAC)).tag
        assertEquals("Her Majesty - Remastered 2009", tag.getFirst(FieldKey.TITLE))
        assertNotNull(tag.firstArtwork)
    }

    @Test
    fun m4aWithTags() {
        val tag = AudioFileIO.read(download(AudioFormat.M4A)).tag
        assertEquals("Abbey Road (Remastered)", tag.getFirst(FieldKey.ALBUM))
    }

    @Test
    fun opusTaggedByFfmpeg() {
        val file = download(AudioFormat.OPUS)
        // jaudiotagger no lee Opus: se comprueba que el título está en los comentarios Vorbis del archivo
        assertTrue(String(file.readBytes(), Charsets.ISO_8859_1).contains("TITLE=Her Majesty", ignoreCase = true))
    }

    @Test
    fun wavIsSaved() {
        download(AudioFormat.WAV)
    }
}

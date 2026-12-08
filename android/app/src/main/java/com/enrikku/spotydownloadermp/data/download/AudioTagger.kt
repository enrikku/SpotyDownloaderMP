package com.enrikku.spotydownloadermp.data.download

import android.graphics.BitmapFactory
import com.enrikku.spotydownloadermp.domain.model.AudioFormat
import com.enrikku.spotydownloadermp.domain.model.Track
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import org.jaudiotagger.tag.TagOptionSingleton
import org.jaudiotagger.tag.flac.FlacTag
import org.jaudiotagger.tag.images.ArtworkFactory
import java.io.File
import java.io.IOException
import java.util.logging.Level
import java.util.logging.Logger
import javax.inject.Inject
import javax.inject.Singleton

/** Escribe título, álbum, artistas, artista del álbum, pista, año y carátula. */
interface AudioTagger {
    /** true si el formato se etiqueta después de descargar (OPUS se etiqueta en la conversión). */
    fun handles(format: AudioFormat): Boolean

    fun tag(file: File, track: Track, cover: ByteArray?)
}

@Singleton
class JAudioTagger @Inject constructor() : AudioTagger {
    init {
        // Sin AWT: jaudiotagger usa su implementación de carátulas para Android
        TagOptionSingleton.getInstance().isAndroid = true
        // jaudiotagger escribe mucho en el log de java.util.logging
        Logger.getLogger("org.jaudiotagger").level = Level.OFF
    }

    override fun handles(format: AudioFormat) = format != AudioFormat.OPUS

    private companion object {
        /** Tipo de imagen ID3/FLAC: portada frontal. */
        const val FRONT_COVER = 3
    }

    override fun tag(file: File, track: Track, cover: ByteArray?) {
        val audio = AudioFileIO.read(file)
        val tag = audio.tagOrCreateAndSetDefault

        fun set(key: FieldKey, value: String) {
            if (value.isNotBlank()) runCatching { tag.setField(key, value) }
        }

        set(FieldKey.TITLE, track.title)
        set(FieldKey.ALBUM, track.albumName)
        set(FieldKey.ALBUM_ARTIST, track.primaryArtist)
        if (track.trackNumber > 0) set(FieldKey.TRACK, track.trackNumber.toString())
        track.year?.let { set(FieldKey.YEAR, it.toString()) }

        // Un valor por artista donde el formato lo permite (FLAC, M4A); si no, el primero y el resto unidos
        runCatching {
            tag.deleteField(FieldKey.ARTIST)
            track.artists.forEach { tag.addField(FieldKey.ARTIST, it) }
        }.onFailure { set(FieldKey.ARTIST, track.artists.joinToString(", ")) }

        if (cover != null) {
            runCatching {
                tag.deleteArtworkField()
                if (tag is FlacTag) {
                    // En FLAC jaudiotagger necesita las dimensiones y en Android no sabe sacarlas (setImageFromData falla)
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(cover, 0, cover.size, bounds)
                    tag.setField(
                        tag.createArtworkField(cover, FRONT_COVER, bounds.outMimeType ?: "image/jpeg", "", bounds.outWidth, bounds.outHeight, 24, 0),
                    )
                } else {
                    tag.setField(
                        ArtworkFactory.getNew().apply {
                            binaryData = cover
                            mimeType = "image/jpeg"
                            pictureType = FRONT_COVER
                        },
                    )
                }
            }
        }

        audio.commit()
    }
}

/** Descarga las carátulas, con caché porque todas las canciones de un álbum comparten la misma. */
fun interface CoverLoader {
    fun load(url: String): ByteArray?
}

class HttpCoverLoader(private val client: OkHttpClient) : CoverLoader {
    private val cache = object : LinkedHashMap<String, ByteArray>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ByteArray>) = size > MAX_ENTRIES
    }

    override fun load(url: String): ByteArray? {
        if (url.isBlank()) return null
        synchronized(cache) { cache[url] }?.let { return it }
        val bytes = try {
            client.newCall(Request.Builder().url(url).build()).execute().use { response ->
                if (response.isSuccessful) response.body.bytes() else null
            }
        } catch (_: IOException) {
            null
        } ?: return null
        synchronized(cache) { cache[url] = bytes }
        return bytes
    }

    private companion object {
        const val MAX_ENTRIES = 24
    }
}

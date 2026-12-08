package com.enrikku.spotydownloadermp.domain

import com.enrikku.spotydownloadermp.domain.model.AudioFormat
import com.enrikku.spotydownloadermp.domain.model.Track

/** Argumentos de yt-dlp: los mismos que usa DownloadService.cs en escritorio. */
object YtDlpArgs {

    fun search(track: Track, query: String = VideoSelection.searchQuery(track)): List<String> = listOf(
        "ytsearch${VideoSelection.SEARCH_RESULTS}:$query",
        "--flat-playlist",
        "--encoding", "utf-8",
        "--print", VideoSelection.PRINT_TEMPLATE,
    )

    /**
     * [outputBase] es la ruta sin extensión; yt-dlp añade la del formato. En OPUS jaudiotagger no
     * puede escribir etiquetas, así que se las pide a ffmpeg durante la propia conversión.
     */
    fun download(videoId: String, format: AudioFormat, outputBase: String, track: Track): List<String> = buildList {
        add("https://www.youtube.com/watch?v=$videoId")
        add("-x")
        add("--audio-format"); add(format.extension)
        add("--audio-quality"); add("0")
        add("--no-playlist")
        add("--no-overwrites")
        add("--newline")
        // '%' es especial en las plantillas de yt-dlp: se duplica para que sea literal
        add("-o"); add(outputBase.replace("%", "%%") + ".%(ext)s")
        if (format == AudioFormat.OPUS) {
            add("--postprocessor-args"); add("ExtractAudio+ffmpeg_o:" + ffmpegMetadata(track))
        }
    }

    /** "-metadata title='…' -metadata artist='…' …" con comillas al estilo shell, que es como lo lee yt-dlp. */
    fun ffmpegMetadata(track: Track): String {
        val fields = buildList {
            add("title" to track.title)
            add("album" to track.albumName)
            add("artist" to track.artists.joinToString("; "))
            add("album_artist" to track.primaryArtist)
            if (track.trackNumber > 0) add("track" to track.trackNumber.toString())
            track.year?.let { add("date" to it.toString()) }
        }
        return fields
            .filter { (_, value) -> value.isNotBlank() }
            .joinToString(" ") { (key, value) -> "-metadata ${shellQuote("$key=$value")}" }
    }

    /** Comillas simples de shell: 'It'"'"'s' para It's. */
    fun shellQuote(value: String): String = "'" + value.replace("'", "'\"'\"'") + "'"
}

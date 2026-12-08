package com.enrikku.spotydownloadermp.domain

import com.enrikku.spotydownloadermp.domain.model.AudioFormat
import com.enrikku.spotydownloadermp.domain.model.Track

object FileNames {
    private val InvalidChars = setOf('/', '\\', ':', '*', '?', '"', '<', '>', '|', '\u0000')

    // Nombres que Windows no permite ni siquiera con extensión (CON.mp3). En Android no molestan,
    // pero se evitan igual para que la carpeta se pueda copiar a un PC sin problemas.
    private val ReservedNames: Set<String> =
        (listOf("CON", "PRN", "AUX", "NUL") + (1..9).flatMap { listOf("COM$it", "LPT$it") }).toSet()

    const val LOG_FILE_NAME = "download.log"

    /**
     * Android (ext4, FAT, exFAT) admite nombres de hasta 255 bytes en UTF-8; se deja margen para la extensión.
     * Solo afecta a títulos larguísimos, como los popurrís con todas las canciones en el nombre.
     */
    const val MAX_NAME_BYTES = 200

    /** Sustituye los caracteres no válidos por '_' y evita nombres vacíos o reservados. */
    fun sanitize(name: String): String {
        val sanitized = truncateUtf8(
            name
                .map { c -> if (c.code < 32 || c in InvalidChars) '_' else c }
                .joinToString("")
                .trim(),
            MAX_NAME_BYTES,
        )
            // Windows elimina los puntos y espacios finales, y la ruta dejaría de coincidir con la esperada
            .trimEnd('.', ' ')

        if (sanitized.isBlank()) return "_"

        val baseName = sanitized.substringBefore('.').uppercase()
        return if (baseName in ReservedNames) "_$sanitized" else sanitized
    }

    /** Artista/Álbum: la carpeta de la canción relativa a la carpeta de descargas. */
    fun artistFolder(track: Track): String = sanitize(track.primaryArtist)

    fun albumFolder(track: Track): String = sanitize(track.albumName)

    fun fileName(track: Track, format: AudioFormat): String = "${sanitize(track.title)}.${format.extension}"

    /** Corta [text] para que ocupe como mucho [maxBytes] en UTF-8, sin partir ningún carácter. */
    private fun truncateUtf8(text: String, maxBytes: Int): String {
        if (text.toByteArray(Charsets.UTF_8).size <= maxBytes) return text
        val out = StringBuilder()
        var bytes = 0
        var i = 0
        while (i < text.length) {
            val codePoint = text.codePointAt(i)
            val size = String(Character.toChars(codePoint)).toByteArray(Charsets.UTF_8).size
            if (bytes + size > maxBytes) break
            out.appendCodePoint(codePoint)
            bytes += size
            i += Character.charCount(codePoint)
        }
        return out.toString().trimEnd()
    }
}

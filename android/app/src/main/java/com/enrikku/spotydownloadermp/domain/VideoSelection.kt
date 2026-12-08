package com.enrikku.spotydownloadermp.domain

import com.enrikku.spotydownloadermp.domain.model.Track
import java.text.Normalizer
import kotlin.math.abs

/** Un resultado de la búsqueda en YouTube. */
data class VideoCandidate(
    val id: String,
    /** Segundos; null si YouTube no la da. */
    val duration: Double?,
    val channel: String,
    val title: String,
)

/**
 * Elige el vídeo de YouTube que mejor encaja con una canción de Spotify. Es una traducción directa
 * de DownloadService.Score de la versión de escritorio: la puntuación va en "segundos de diferencia
 * de duración", así que menos es mejor.
 */
object VideoSelection {
    /** Cuántos resultados se piden a YouTube por canción. */
    const val SEARCH_RESULTS = 8

    /** Plantilla de --print: una línea por vídeo con id, duración, canal y título separados por tabuladores. */
    const val PRINT_TEMPLATE = "%(id)s\t%(duration)s\t%(channel)s\t%(title)s"

    // Versiones alternativas que no queremos si la canción de Spotify no lo es
    private val UnwantedVersionWords = listOf(
        "live", "en vivo", "en directo", "directo", "cover", "karaoke", "remix", "instrumental",
        "acoustic", "acustico", "sped up", "slowed", "reverb", "nightcore", "8d", "lyrics video",
    )
    private val OfficialAudioWords = listOf("official audio", "audio oficial")
    private val MusicVideoWords = listOf("official video", "music video", "video oficial", "videoclip")

    private const val UNWANTED_VERSION_PENALTY = 60.0
    private const val TOPIC_CHANNEL_BONUS = 10.0     // "Artista - Topic": el audio que publica YouTube Music
    private const val OFFICIAL_CHANNEL_BONUS = 5.0   // canal del propio artista o VEVO
    private const val OFFICIAL_AUDIO_BONUS = 3.0
    private const val MUSIC_VIDEO_PENALTY = 3.0      // los videoclips suelen llevar intros o finales extra
    private const val MISSING_DURATION_PENALTY = 600.0
    private const val RANK_PENALTY = 0.5             // a igualdad, se respeta el orden de relevancia de YouTube

    private val CombiningMarks = Regex("\\p{Mn}+")
    private val DownloadPercentRegex = Regex("""^\[download\]\s+(\d+(?:\.\d+)?)%""")
    private val wordRegexCache = HashMap<String, Regex>()

    /** Lo que se busca en YouTube: "Artista - Título audio". */
    fun searchQuery(track: Track): String = "${track.primaryArtist} - ${track.title} audio"

    /**
     * Búsquedas en orden: la de escritorio y, si YouTube no devuelve nada (le pasa con algunas sin motivo aparente),
     * variantes más simples. La puntuación sigue prefiriendo el canal del artista y la duración correcta.
     */
    fun searchQueries(track: Track): List<String> = listOf(
        searchQuery(track),
        "${track.primaryArtist} ${track.title}",
        "${track.title} ${track.primaryArtist}",
        track.title,
    ).distinct()

    /** Lee la salida de `--print PRINT_TEMPLATE`; ignora las líneas mal formadas. */
    fun parseCandidates(stdout: String): List<VideoCandidate> =
        stdout.split('\n')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { it.split('\t', limit = 4) }
            .filter { parts -> parts.size == 4 && parts[0].isNotBlank() }
            .map { parts ->
                VideoCandidate(
                    id = parts[0],
                    duration = parts[1].toDoubleOrNull()?.takeIf { it.isFinite() },
                    channel = if (parts[2] == "NA") "" else parts[2],
                    title = parts[3],
                )
            }

    /**
     * El vídeo que mejor encaja: duración parecida a la de Spotify, preferencia por el audio oficial
     * y penalización de directos, covers, remixes, etc., salvo que la propia canción lo sea.
     */
    fun chooseBestCandidate(candidates: List<VideoCandidate>, track: Track): VideoCandidate {
        require(candidates.isNotEmpty()) { "No hay candidatos." }
        return candidates.withIndex().minBy { (index, candidate) -> score(candidate, index, track) }.value
    }

    fun score(candidate: VideoCandidate, index: Int, track: Track): Double {
        val title = normalize(candidate.title)
        val channel = normalize(candidate.channel)
        val spotifyTitle = normalize(track.title)
        val artist = normalize(track.primaryArtist)

        // Sin duración de Spotify no hay con qué comparar: solo cuentan el resto de criterios
        var score = when {
            track.durationMs <= 0 -> 0.0
            candidate.duration != null -> abs(candidate.duration - track.durationMs / 1000.0)
            else -> MISSING_DURATION_PENALTY
        }

        score += UNWANTED_VERSION_PENALTY *
            UnwantedVersionWords.count { containsWord(title, it) && !containsWord(spotifyTitle, it) }

        if (channel.endsWith(" - topic")) {
            score -= TOPIC_CHANNEL_BONUS
        } else if (channel == artist || channel.replace(" ", "") == artist.replace(" ", "") + "vevo") {
            score -= OFFICIAL_CHANNEL_BONUS
        }

        if (OfficialAudioWords.any { title.contains(it) }) {
            score -= OFFICIAL_AUDIO_BONUS
        } else if (MusicVideoWords.any { title.contains(it) }) {
            score += MUSIC_VIDEO_PENALTY
        }

        return score + index * RANK_PENALTY
    }

    /** Minúsculas y sin tildes, para comparar "ROSALÍA" con "rosalia". */
    fun normalize(text: String): String {
        val decomposed = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
        return Normalizer.normalize(CombiningMarks.replace(decomposed, ""), Normalizer.Form.NFC).trim()
    }

    /** "[download]  45.3% of 5.70MiB at 2.26MiB/s ETA 00:02" -> 45.3; null si la línea no es de progreso. */
    fun parseDownloadPercent(line: String): Double? =
        DownloadPercentRegex.find(line)?.groupValues?.get(1)?.toDoubleOrNull()?.coerceIn(0.0, 100.0)

    // Palabra completa: "live" no debe coincidir con "oliver". La clase equivale a \w de .NET (letras no ASCII
    // incluidas); no se usa (?U) porque el motor de Android (ICU) no lo admite.
    private const val WORD_CHAR = """[\p{L}\p{Mn}\p{Nd}\p{Pc}]"""

    private fun containsWord(text: String, word: String): Boolean {
        val regex = synchronized(wordRegexCache) {
            wordRegexCache.getOrPut(word) { Regex("(?<!$WORD_CHAR)${Regex.escape(word)}(?!$WORD_CHAR)") }
        }
        return regex.containsMatchIn(text)
    }
}

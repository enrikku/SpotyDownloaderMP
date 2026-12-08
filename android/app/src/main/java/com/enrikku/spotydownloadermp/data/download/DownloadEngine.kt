package com.enrikku.spotydownloadermp.data.download

import com.enrikku.spotydownloadermp.data.storage.MusicStore
import com.enrikku.spotydownloadermp.domain.DownloadLog
import com.enrikku.spotydownloadermp.domain.FileNames
import com.enrikku.spotydownloadermp.domain.VideoSelection
import com.enrikku.spotydownloadermp.domain.YtDlpArgs
import com.enrikku.spotydownloadermp.domain.model.AudioFormat
import com.enrikku.spotydownloadermp.domain.model.SongStatus
import com.enrikku.spotydownloadermp.domain.model.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

enum class DownloadOutcome { Downloaded, AlreadyExisted }

/** Fallo de una canción con un mensaje para el usuario; la cola sigue con las demás. */
class DownloadFailure(message: String, cause: Throwable? = null) : Exception(message, cause)

/** Quita los avisos de yt-dlp (versión antigua, formatos omitidos...) y deja los errores; si solo hay avisos, los deja. */
internal fun withoutWarnings(stderr: String): String {
    val lines = stderr.lines().map { it.trim() }.filter { it.isNotBlank() }
    val errors = lines.filterNot { it.startsWith("WARNING:") || it.startsWith("It is strongly recommended") ||
        it.startsWith("Run \"yt-dlp") || it.startsWith("To suppress this warning") }
    return (errors.ifEmpty { lines }).joinToString("\n")
}

/**
 * Descarga una canción: busca el vídeo en YouTube, lo convierte con yt-dlp + ffmpeg en una carpeta
 * temporal, lo etiqueta y lo copia a su sitio. Es la traducción de DownloadService.DownloadAsync.
 * Se puede llamar en paralelo.
 */
class DownloadEngine(
    private val ytDlp: YtDlp,
    private val tagger: AudioTagger,
    private val covers: CoverLoader,
    /** Carpeta de trabajo (caché de la app): yt-dlp y jaudiotagger necesitan rutas de archivo reales. */
    private val workRoot: File,
) {
    fun interface ProgressListener {
        fun onProgress(status: SongStatus, percent: Float)
    }

    suspend fun download(
        track: Track,
        format: AudioFormat,
        store: MusicStore,
        progress: ProgressListener,
    ): DownloadOutcome {
        val artistFolder = FileNames.artistFolder(track)
        val albumFolder = FileNames.albumFolder(track)
        val fileName = FileNames.fileName(track, format)

        // Si ya está descargada se salta por completo: ni búsqueda en YouTube, ni descarga, ni etiquetas
        if (store.exists(artistFolder, albumFolder, fileName)) {
            log(store, artistFolder, track, DownloadLog.Result.Skipped)
            return DownloadOutcome.AlreadyExisted
        }

        val workDir = File(workRoot, UUID.randomUUID().toString())
        try {
            progress.onProgress(SongStatus.Searching, 2f)
            val videoId = findBestVideo(track)

            progress.onProgress(SongStatus.Downloading, 5f)
            workDir.mkdirs()
            // Nombre fijo y corto: el definitivo lo pone el almacén al guardar
            val outputBase = File(workDir, "audio").path
            val result = ytDlp.run(YtDlpArgs.download(videoId, format, outputBase, track)) { line ->
                val percent = VideoSelection.parseDownloadPercent(line)
                when {
                    percent != null -> progress.onProgress(SongStatus.Downloading, 5f + percent.toFloat() * 0.85f)
                    line.startsWith("[ExtractAudio]") -> progress.onProgress(SongStatus.Converting, 92f)
                }
            }
            if (result.exitCode != 0) {
                val errors = withoutWarnings(result.stderr)
                throw DownloadFailure(
                    if (errors.isEmpty()) "yt-dlp terminó con código ${result.exitCode}."
                    else "yt-dlp (código ${result.exitCode}): $errors",
                )
            }

            val file = File("$outputBase.${format.extension}").takeIf { it.exists() }
                ?: workDir.listFiles { f -> f.extension == format.extension }?.firstOrNull()
                ?: throw DownloadFailure("yt-dlp no generó el archivo ${format.extension.uppercase()}.")

            if (tagger.handles(format)) {
                progress.onProgress(SongStatus.Tagging, 97f)
                // El archivo vale igual aunque no se puedan escribir las etiquetas
                withContext(Dispatchers.IO) {
                    runCatching { tagger.tag(file, track, covers.load(track.imageUrl)) }
                }
            }

            store.save(file, artistFolder, albumFolder, fileName, format)
            log(store, artistFolder, track, DownloadLog.Result.Ok)
            return DownloadOutcome.Downloaded
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val message = (e as? DownloadFailure)?.message ?: e.message ?: e.javaClass.simpleName
            log(store, artistFolder, track, DownloadLog.Result.Error(message))
            throw e as? DownloadFailure ?: DownloadFailure(message, e)
        } finally {
            withContext(Dispatchers.IO + kotlinx.coroutines.NonCancellable) { workDir.deleteRecursively() }
        }
    }

    private suspend fun findBestVideo(track: Track): String {
        val queries = VideoSelection.searchQueries(track)
        for (query in queries) {
            val result = ytDlp.run(YtDlpArgs.search(track, query))
            if (result.exitCode != 0) {
                val errors = withoutWarnings(result.stderr)
                throw DownloadFailure(
                    if (errors.isEmpty()) "La búsqueda en YouTube terminó con código ${result.exitCode}."
                    else "Búsqueda en YouTube (código ${result.exitCode}): $errors",
                )
            }
            val candidates = VideoSelection.parseCandidates(result.stdout)
            if (candidates.isNotEmpty()) return VideoSelection.chooseBestCandidate(candidates, track).id
        }
        throw DownloadFailure("No se encontró en YouTube: ${queries.first()}")
    }

    /** Un fallo al escribir el log no debe tumbar la descarga. */
    private suspend fun log(store: MusicStore, artistFolder: String, track: Track, result: DownloadLog.Result) {
        runCatching { store.appendLog(artistFolder, DownloadLog.entry(track, result)) }
    }
}

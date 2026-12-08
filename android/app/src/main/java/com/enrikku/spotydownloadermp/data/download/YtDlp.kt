package com.enrikku.spotydownloadermp.data.download

import android.content.Context
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLException
import com.yausername.youtubedl_android.YoutubeDLRequest
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class YtDlpResult(val exitCode: Int, val stdout: String, val stderr: String)

/** yt-dlp como proceso: se abstrae para poder probar el motor de descarga sin binarios. */
interface YtDlp {
    /** Ejecuta yt-dlp; [onLine] recibe cada línea de stdout (progreso incluido). Cancelable. */
    suspend fun run(args: List<String>, onLine: ((String) -> Unit)? = null): YtDlpResult

    suspend fun version(): String?

    /** Actualiza yt-dlp y devuelve un texto para el usuario. */
    suspend fun update(): String

    /**
     * Actualiza yt-dlp si hace tiempo que no se comprueba. La versión que trae la librería envejece rápido y YouTube
     * responde 403 a las antiguas, así que la cola lo llama antes de empezar. Sin red no hace nada.
     */
    suspend fun updateIfStale() {}
}

/** yt-dlp, Python y ffmpeg empaquetados por youtubedl-android. */
@Singleton
class YoutubeDlAndroid @Inject constructor(
    @ApplicationContext private val context: Context,
) : YtDlp {
    private val initMutex = Mutex()
    private val updateMutex = Mutex()
    private val prefs by lazy { context.getSharedPreferences("ytdlp", Context.MODE_PRIVATE) }
    @Volatile private var initialized = false

    /** La primera vez descomprime Python y ffmpeg: tarda unos segundos. */
    private suspend fun ensureInitialized() {
        if (initialized) return
        initMutex.withLock {
            if (initialized) return
            withContext(Dispatchers.IO) {
                try {
                    YoutubeDL.getInstance().init(context)
                    FFmpeg.getInstance().init(context)
                } catch (e: Throwable) {
                    // También errores (no solo excepciones): si falla al descomprimir no debe tumbar la cola
                    throw IllegalStateException("No se pudo preparar yt-dlp: ${e.message ?: e.javaClass.simpleName}", e)
                }
            }
            initialized = true
        }
    }

    override suspend fun run(args: List<String>, onLine: ((String) -> Unit)?): YtDlpResult {
        ensureInitialized()
        val processId = UUID.randomUUID().toString()
        val request = YoutubeDLRequest(emptyList<String>()).addCommands(args)

        return coroutineScope {
            val call = async(Dispatchers.IO) {
                try {
                    val response = YoutubeDL.getInstance().execute(request, processId) { _, _, line ->
                        onLine?.invoke(line)
                    }
                    YtDlpResult(response.exitCode, response.out.trim(), response.err.trim())
                } catch (e: YoutubeDL.CanceledException) {
                    throw CancellationException("yt-dlp cancelado")
                } catch (e: YoutubeDLException) {
                    // La librería lanza esta excepción con el stderr cuando yt-dlp acaba con error
                    YtDlpResult(exitCode = 1, stdout = "", stderr = e.message.orEmpty().trim())
                }
            }
            try {
                call.await()
            } catch (e: CancellationException) {
                // Al cancelar se mata yt-dlp junto con el ffmpeg que haya lanzado
                YoutubeDL.getInstance().destroyProcessById(processId)
                throw e
            }
        }
    }

    override suspend fun version(): String? = runCatching {
        run(listOf("--version")).takeIf { it.exitCode == 0 }?.stdout?.lineSequence()?.firstOrNull()?.trim()
    }.getOrNull()

    override suspend fun update(): String = updateMutex.withLock { doUpdate() }

    override suspend fun updateIfStale() {
        updateMutex.withLock {
            val last = prefs.getLong(KEY_LAST_UPDATE, 0L)
            if (System.currentTimeMillis() - last < UPDATE_INTERVAL_MS) return
            runCatching { doUpdate() }
        }
    }

    private suspend fun doUpdate(): String {
        ensureInitialized()
        val status = withContext(Dispatchers.IO) {
            try {
                YoutubeDL.getInstance().updateYoutubeDL(context, YoutubeDL.UpdateChannel._STABLE)
            } catch (e: YoutubeDLException) {
                throw IllegalStateException("No se pudo actualizar yt-dlp: ${e.message}", e)
            }
        }
        prefs.edit().putLong(KEY_LAST_UPDATE, System.currentTimeMillis()).apply()
        return when (status) {
            YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE -> "yt-dlp ya estaba actualizado."
            else -> "yt-dlp actualizado."
        }
    }

    private companion object {
        const val KEY_LAST_UPDATE = "last_update_check"
        const val UPDATE_INTERVAL_MS = 24L * 60 * 60 * 1000
    }
}

package com.enrikku.spotydownloadermp.domain

import com.enrikku.spotydownloadermp.domain.model.Track
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** Líneas de download.log con el mismo formato que la versión de escritorio. */
object DownloadLog {
    private val TimestampFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
    private const val DETAIL_INDENT = "              "

    sealed interface Result {
        data object Ok : Result
        data object Skipped : Result
        data class Error(val message: String) : Result
    }

    fun entry(track: Track, result: Result, now: LocalDateTime = LocalDateTime.now()): String {
        val head = "[${TimestampFormat.format(now)}]"
        val info = "${track.title} | ${track.albumName} | pista ${track.trackNumber}"
        return buildString {
            when (result) {
                Result.Ok -> append("$head OK    | $info\n")
                Result.Skipped -> append("$head SKIP  | $info (ya existía)\n")
                is Result.Error -> {
                    append("$head ERROR | $info\n")
                    // El detalle del error va sangrado para que sea fácil de leer
                    result.message.split('\n')
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                        .forEach { append(DETAIL_INDENT).append(it).append('\n') }
                }
            }
        }
    }
}

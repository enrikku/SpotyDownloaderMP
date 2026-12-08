package com.enrikku.spotydownloadermp.domain

/** Errores con un mensaje pensado para mostrarse tal cual al usuario. */
sealed class AppError(message: String, cause: Throwable? = null) : Exception(message, cause) {
    /** Si el error se arregla desde Ajustes (la pantalla ofrece ir allí). */
    open val fixableInSettings: Boolean = false

    class MissingCredentials : AppError("Faltan las credenciales de Spotify. Añádelas en Ajustes.") {
        override val fixableInSettings = true
    }

    class InvalidCredentials : AppError(
        "Spotify ha rechazado las credenciales. Revisa el Client ID y el Client Secret en Ajustes " +
            "o regenera el secreto en el dashboard de Spotify.",
    ) {
        override val fixableInSettings = true
    }

    class PlaylistUnavailable(detail: String? = null) : AppError(
        "No se pudo abrir la playlist${detail?.let { " ($it)" }.orEmpty()}. Comprueba que sea pública; " +
            "las playlists generadas por Spotify (Daily Mix, Descubrimiento semanal, listas editoriales...) no están disponibles.",
    )

    class Network(cause: Throwable? = null) :
        AppError("Sin conexión con Spotify. Comprueba tu conexión a internet y vuelve a intentarlo.", cause)

    class RateLimited : AppError("Spotify está limitando las peticiones. Espera un momento y vuelve a intentarlo.")

    class Spotify(val code: Int, detail: String?) :
        AppError("Error de Spotify ($code)${detail?.takeIf { it.isNotBlank() }?.let { ": $it" }.orEmpty()}")
}

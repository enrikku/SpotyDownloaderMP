package com.enrikku.spotydownloadermp.domain.model

/** Estado de una canción en la cola de descarga, con el texto que se muestra. */
enum class SongStatus(val label: String) {
    Pending("Pendiente"),
    Searching("Buscando"),
    Downloading("Descargando"),
    Converting("Convirtiendo"),
    Tagging("Etiquetando"),
    Completed("Completado"),
    AlreadyExisted("Ya existía"),
    Failed("Error"),
    Cancelled("Cancelado");

    /** Ha terminado y no hay que volver a intentarla. */
    val isDone: Boolean get() = this == Completed || this == AlreadyExisted

    /** Se puede reintentar con "Reintentar fallidas". */
    val isRetryable: Boolean get() = this == Failed || this == Cancelled

    /** Ya no va a cambiar en esta sesión: cuenta como terminada para el progreso global. */
    val isFinal: Boolean get() = isDone || isRetryable

    val isActive: Boolean get() = this == Searching || this == Downloading || this == Converting || this == Tagging
}

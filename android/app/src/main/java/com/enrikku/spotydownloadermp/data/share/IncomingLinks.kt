package com.enrikku.spotydownloadermp.data.share

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Texto compartido desde otra app (p. ej. "Compartir" en Spotify) pendiente de buscar. */
@Singleton
class IncomingLinks @Inject constructor() {
    private val pending = MutableStateFlow<String?>(null)
    val text: StateFlow<String?> = pending.asStateFlow()

    fun share(text: String) {
        pending.value = text
    }

    fun consume() {
        pending.value = null
    }
}

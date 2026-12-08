package com.enrikku.spotydownloadermp.ui.navigation

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Peticiones para cambiar de pestaña desde fuera de la navegación (notificación, compartir, descargar). */
@Singleton
class TabRequests @Inject constructor() {
    private val pending = MutableStateFlow<TopLevelDestination?>(null)
    val requested: StateFlow<TopLevelDestination?> = pending.asStateFlow()

    fun request(destination: TopLevelDestination) {
        pending.value = destination
    }

    fun consume() {
        pending.value = null
    }
}

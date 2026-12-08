package com.enrikku.spotydownloadermp.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.enrikku.spotydownloadermp.data.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface AppStart {
    data object Loading : AppStart
    data object Onboarding : AppStart
    data object Main : AppStart
}

/** Decide al arrancar si hace falta la bienvenida (no hay credenciales de Spotify). */
@HiltViewModel
class AppViewModel @Inject constructor(settings: SettingsRepository) : ViewModel() {
    private val _start = MutableStateFlow<AppStart>(AppStart.Loading)
    val start: StateFlow<AppStart> = _start.asStateFlow()

    init {
        viewModelScope.launch {
            _start.value = if (settings.settings.first().hasCredentials) AppStart.Main else AppStart.Onboarding
        }
    }
}

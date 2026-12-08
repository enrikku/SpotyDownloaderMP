package com.enrikku.spotydownloadermp.ui.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.enrikku.spotydownloadermp.data.spotify.CredentialsCheck
import com.enrikku.spotydownloadermp.data.spotify.CredentialsManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class OnboardingUiState(
    /** 0: bienvenida, 1: credenciales. */
    val step: Int = 0,
    val clientId: String = "",
    val clientSecret: String = "",
    val isSaving: Boolean = false,
    val error: String? = null,
    /** Credenciales guardadas: la pantalla pasa a la app. */
    val finished: Boolean = false,
) {
    val canSave: Boolean get() = clientId.isNotBlank() && clientSecret.isNotBlank() && !isSaving
}

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val credentials: CredentialsManager,
) : ViewModel() {
    private val _state = MutableStateFlow(OnboardingUiState())
    val state: StateFlow<OnboardingUiState> = _state.asStateFlow()

    fun next() = _state.update { it.copy(step = 1) }

    fun back() = _state.update { it.copy(step = 0, error = null) }

    fun onClientIdChange(value: String) = _state.update { it.copy(clientId = value.trim(), error = null) }

    fun onClientSecretChange(value: String) = _state.update { it.copy(clientSecret = value.trim(), error = null) }

    fun save() {
        val current = _state.value
        if (!current.canSave) return
        _state.update { it.copy(isSaving = true, error = null) }
        viewModelScope.launch {
            when (val result = credentials.saveAndVerify(current.clientId, current.clientSecret)) {
                // Sin red no se pueden comprobar, pero se dejan guardadas y se sigue
                CredentialsCheck.Valid, is CredentialsCheck.Unverified -> _state.update { it.copy(isSaving = false, finished = true) }
                else -> _state.update { it.copy(isSaving = false, error = result.message) }
            }
        }
    }
}

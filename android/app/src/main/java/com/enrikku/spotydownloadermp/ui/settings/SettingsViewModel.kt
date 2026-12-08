package com.enrikku.spotydownloadermp.ui.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.enrikku.spotydownloadermp.BuildConfig
import com.enrikku.spotydownloadermp.data.download.YtDlp
import com.enrikku.spotydownloadermp.data.settings.AppSettings
import com.enrikku.spotydownloadermp.data.settings.SettingsRepository
import com.enrikku.spotydownloadermp.data.spotify.CredentialsCheck
import com.enrikku.spotydownloadermp.data.spotify.CredentialsManager
import com.enrikku.spotydownloadermp.data.storage.MusicStoreFactory
import com.enrikku.spotydownloadermp.data.storage.OutputFolderManager
import com.enrikku.spotydownloadermp.domain.model.AudioFormat
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(
    val clientId: String = "",
    val clientSecret: String = "",
    val hasSavedCredentials: Boolean = false,
    val isSavingCredentials: Boolean = false,
    val folderLabel: String = "",
    val usesCustomFolder: Boolean = false,
    val parallelDownloads: Int = AppSettings.DEFAULT_PARALLEL_DOWNLOADS,
    val format: AudioFormat = AudioFormat.Default,
    /** null mientras se comprueba. */
    val ytDlpVersion: String? = null,
    val isUpdatingYtDlp: Boolean = false,
    val appVersion: String = BuildConfig.VERSION_NAME,
    val message: String? = null,
) {
    /** Hay cambios sin guardar en las credenciales. */
    val credentialsEdited: Boolean get() = clientId.isNotBlank() || clientSecret.isNotBlank()
}

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val credentials: CredentialsManager,
    private val folders: OutputFolderManager,
    private val stores: MusicStoreFactory,
    private val ytDlp: YtDlp,
) : ViewModel() {

    private val _state = MutableStateFlow(SettingsUiState())
    val state: StateFlow<SettingsUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            // El Client ID se muestra para poder corregirlo; el secreto nunca se vuelve a enseñar
            val initial = settings.settings.first()
            _state.update { it.copy(clientId = initial.credentials?.clientId.orEmpty()) }
            settings.settings.collect { s ->
                _state.update {
                    it.copy(
                        hasSavedCredentials = s.hasCredentials,
                        folderLabel = s.outputTreeLabel ?: if (s.outputTreeUri != null) "Carpeta elegida" else stores.defaultDescription,
                        usesCustomFolder = s.outputTreeUri != null,
                        parallelDownloads = s.parallelDownloads,
                        format = s.audioFormat,
                    )
                }
            }
        }
        refreshYtDlpVersion()
    }

    fun onClientIdChange(value: String) = _state.update { it.copy(clientId = value.trim()) }

    fun onClientSecretChange(value: String) = _state.update { it.copy(clientSecret = value.trim()) }

    fun saveCredentials() {
        val current = _state.value
        if (current.clientId.isBlank() || current.clientSecret.isBlank()) {
            _state.update { it.copy(message = "Escribe el Client ID y el Client Secret.") }
            return
        }
        _state.update { it.copy(isSavingCredentials = true) }
        viewModelScope.launch {
            val result = credentials.saveAndVerify(current.clientId, current.clientSecret)
            _state.update {
                it.copy(
                    isSavingCredentials = false,
                    // Si Spotify las acepta se limpia el secreto del formulario
                    clientSecret = if (result is CredentialsCheck.Invalid) it.clientSecret else "",
                    message = result.message,
                )
            }
        }
    }

    fun clearCredentials() {
        viewModelScope.launch {
            val result = credentials.saveAndVerify("", "")
            _state.update { it.copy(clientId = "", clientSecret = "", message = result.message) }
        }
    }

    fun onFolderChosen(uri: Uri?) {
        if (uri == null) return
        viewModelScope.launch {
            runCatching { folders.choose(uri) }
                .onSuccess { _state.update { it.copy(message = "Las canciones se guardarán en ${it.folderLabel}.") } }
                .onFailure { e -> _state.update { it.copy(message = "No se pudo usar esa carpeta: ${e.message}") } }
        }
    }

    fun resetFolder() {
        viewModelScope.launch {
            folders.reset()
            _state.update { it.copy(message = "Se usará la carpeta por defecto: ${stores.defaultDescription}.") }
        }
    }

    /** Mientras se arrastra solo cambia la pantalla; se guarda al soltar. */
    fun onParallelDownloadsChange(value: Int) = _state.update { it.copy(parallelDownloads = value) }

    fun onParallelDownloadsChangeFinished() {
        viewModelScope.launch { settings.setParallelDownloads(_state.value.parallelDownloads) }
    }

    fun onFormatChange(format: AudioFormat) {
        viewModelScope.launch { settings.setAudioFormat(format) }
    }

    fun updateYtDlp() {
        if (_state.value.isUpdatingYtDlp) return
        _state.update { it.copy(isUpdatingYtDlp = true) }
        viewModelScope.launch {
            val message = try {
                ytDlp.update()
            } catch (e: Exception) {
                "Error al actualizar yt-dlp: ${e.message}"
            }
            _state.update { it.copy(isUpdatingYtDlp = false, message = message) }
            refreshYtDlpVersion()
        }
    }

    fun onMessageShown() = _state.update { it.copy(message = null) }

    private fun refreshYtDlpVersion() {
        _state.update { it.copy(ytDlpVersion = null) }
        viewModelScope.launch {
            val version = ytDlp.version() ?: "no disponible"
            _state.update { it.copy(ytDlpVersion = version) }
        }
    }
}

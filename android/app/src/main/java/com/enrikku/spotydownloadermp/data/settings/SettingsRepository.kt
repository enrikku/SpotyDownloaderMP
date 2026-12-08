package com.enrikku.spotydownloadermp.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.enrikku.spotydownloadermp.domain.model.AudioFormat
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

data class SpotifyCredentials(val clientId: String, val clientSecret: String)

data class AppSettings(
    val credentials: SpotifyCredentials? = null,
    val audioFormat: AudioFormat = AudioFormat.Default,
    val parallelDownloads: Int = DEFAULT_PARALLEL_DOWNLOADS,
    /** Carpeta elegida con el selector del sistema (SAF); null = Música/SpotyDownloaderMP. */
    val outputTreeUri: String? = null,
    /** Nombre legible de esa carpeta, para mostrarlo en Ajustes. */
    val outputTreeLabel: String? = null,
) {
    val hasCredentials: Boolean get() = credentials != null

    companion object {
        const val MIN_PARALLEL_DOWNLOADS = 1
        const val MAX_PARALLEL_DOWNLOADS = 6
        const val DEFAULT_PARALLEL_DOWNLOADS = 3
    }
}

/** Preferencias que se recuerdan entre sesiones; el Client Secret se guarda cifrado. */
@Singleton
class SettingsRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
    private val cipher: SecretCipher,
) {
    val settings: Flow<AppSettings> = dataStore.data
        .map { prefs ->
            val clientId = prefs[CLIENT_ID]?.trim().orEmpty()
            val secret = prefs[CLIENT_SECRET]?.let(cipher::decrypt)?.trim().orEmpty()
            AppSettings(
                credentials = if (clientId.isNotEmpty() && secret.isNotEmpty()) SpotifyCredentials(clientId, secret) else null,
                audioFormat = AudioFormat.fromExtension(prefs[AUDIO_FORMAT]),
                parallelDownloads = (prefs[PARALLEL_DOWNLOADS] ?: AppSettings.DEFAULT_PARALLEL_DOWNLOADS)
                    .coerceIn(AppSettings.MIN_PARALLEL_DOWNLOADS, AppSettings.MAX_PARALLEL_DOWNLOADS),
                outputTreeUri = prefs[OUTPUT_TREE_URI],
                outputTreeLabel = prefs[OUTPUT_TREE_LABEL],
            )
        }
        .distinctUntilChanged()

    suspend fun current(): AppSettings = settings.first()

    /** Valores vacíos borran las credenciales. */
    suspend fun saveCredentials(clientId: String, clientSecret: String) {
        dataStore.edit { prefs ->
            val id = clientId.trim()
            val secret = clientSecret.trim()
            if (id.isEmpty() || secret.isEmpty()) {
                prefs.remove(CLIENT_ID)
                prefs.remove(CLIENT_SECRET)
            } else {
                prefs[CLIENT_ID] = id
                prefs[CLIENT_SECRET] = cipher.encrypt(secret)
            }
        }
    }

    suspend fun setAudioFormat(format: AudioFormat) {
        dataStore.edit { it[AUDIO_FORMAT] = format.extension }
    }

    suspend fun setParallelDownloads(value: Int) {
        dataStore.edit {
            it[PARALLEL_DOWNLOADS] = value.coerceIn(AppSettings.MIN_PARALLEL_DOWNLOADS, AppSettings.MAX_PARALLEL_DOWNLOADS)
        }
    }

    /** null vuelve a la carpeta por defecto. */
    suspend fun setOutputTree(uri: String?, label: String?) {
        dataStore.edit { prefs ->
            if (uri == null) {
                prefs.remove(OUTPUT_TREE_URI)
                prefs.remove(OUTPUT_TREE_LABEL)
            } else {
                prefs[OUTPUT_TREE_URI] = uri
                if (label != null) prefs[OUTPUT_TREE_LABEL] = label else prefs.remove(OUTPUT_TREE_LABEL)
            }
        }
    }

    private companion object {
        val CLIENT_ID = stringPreferencesKey("client_id")
        val CLIENT_SECRET = stringPreferencesKey("client_secret_encrypted")
        val AUDIO_FORMAT = stringPreferencesKey("audio_format")
        val PARALLEL_DOWNLOADS = intPreferencesKey("parallel_downloads")
        val OUTPUT_TREE_URI = stringPreferencesKey("output_tree_uri")
        val OUTPUT_TREE_LABEL = stringPreferencesKey("output_tree_label")
    }
}

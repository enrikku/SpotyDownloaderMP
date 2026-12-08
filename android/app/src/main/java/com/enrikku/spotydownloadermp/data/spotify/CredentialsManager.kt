package com.enrikku.spotydownloadermp.data.spotify

import com.enrikku.spotydownloadermp.data.settings.SettingsRepository
import com.enrikku.spotydownloadermp.domain.AppError
import javax.inject.Inject
import javax.inject.Singleton

/** Resultado de guardar credenciales, con un texto para el usuario. */
sealed interface CredentialsCheck {
    val message: String

    data object Valid : CredentialsCheck {
        override val message = "Credenciales de Spotify guardadas."
    }

    data object Cleared : CredentialsCheck {
        override val message = "Credenciales borradas."
    }

    /** Guardadas, pero no se han podido comprobar (sin red, Spotify caído...). */
    data class Unverified(val error: AppError) : CredentialsCheck {
        override val message = "Credenciales guardadas, pero no se pudieron comprobar: ${error.message}"
    }

    data class Invalid(val error: AppError) : CredentialsCheck {
        override val message: String = error.message.orEmpty()
    }
}

@Singleton
class CredentialsManager @Inject constructor(
    private val settings: SettingsRepository,
    private val tokens: SpotifyTokenProvider,
) {
    /** Guarda y pide un token para comprobar que Spotify las acepta. */
    suspend fun saveAndVerify(clientId: String, clientSecret: String): CredentialsCheck {
        settings.saveCredentials(clientId, clientSecret)
        tokens.invalidate()
        if (clientId.isBlank() || clientSecret.isBlank()) return CredentialsCheck.Cleared
        return try {
            tokens.token()
            CredentialsCheck.Valid
        } catch (e: AppError.InvalidCredentials) {
            CredentialsCheck.Invalid(e)
        } catch (e: AppError) {
            CredentialsCheck.Unverified(e)
        }
    }
}

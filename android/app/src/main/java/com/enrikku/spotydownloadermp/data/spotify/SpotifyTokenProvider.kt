package com.enrikku.spotydownloadermp.data.spotify

import android.util.Base64
import com.enrikku.spotydownloadermp.data.settings.SettingsRepository
import com.enrikku.spotydownloadermp.data.settings.SpotifyCredentials
import com.enrikku.spotydownloadermp.domain.AppError
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import retrofit2.HttpException
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Token de aplicación (Client Credentials): no hay usuario ni refresh token, así que se pide uno nuevo
 * cuando caduca (normalmente a la hora) o cuando cambian las credenciales.
 */
@Singleton
class SpotifyTokenProvider @Inject constructor(
    private val authApi: SpotifyAuthApi,
    private val settings: SettingsRepository,
) {
    private data class CachedToken(val credentials: SpotifyCredentials, val value: String, val expiresAtMs: Long)

    private val mutex = Mutex()
    private var cached: CachedToken? = null

    suspend fun token(): String = mutex.withLock {
        val credentials = settings.current().credentials ?: throw AppError.MissingCredentials()
        cached?.takeIf { it.credentials == credentials && System.currentTimeMillis() < it.expiresAtMs }
            ?.let { return it.value }

        val basic = Base64.encodeToString(
            "${credentials.clientId}:${credentials.clientSecret}".toByteArray(Charsets.UTF_8),
            Base64.NO_WRAP,
        )
        val response = try {
            authApi.token("Basic $basic")
        } catch (e: HttpException) {
            // 400 invalid_client o 401: credenciales incorrectas o revocadas
            throw if (e.code() in 400..401) AppError.InvalidCredentials() else AppError.Spotify(e.code(), e.message())
        } catch (e: IOException) {
            throw AppError.Network(e)
        }

        // Un minuto de margen para no usar un token a punto de caducar
        val expiresAt = System.currentTimeMillis() + (response.expiresIn - 60).coerceAtLeast(30) * 1000
        cached = CachedToken(credentials, response.accessToken, expiresAt)
        response.accessToken
    }

    suspend fun invalidate() = mutex.withLock { cached = null }
}

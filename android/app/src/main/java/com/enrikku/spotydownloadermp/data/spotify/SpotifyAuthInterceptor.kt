package com.enrikku.spotydownloadermp.data.spotify

import com.enrikku.spotydownloadermp.domain.AppError
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Añade el token a cada petición. Si Spotify responde 401 (token caducado) pide uno nuevo y reintenta
 * una vez; si responde 429 con un Retry-After corto, espera y reintenta.
 */
@Singleton
class SpotifyAuthInterceptor @Inject constructor(
    private val tokens: SpotifyTokenProvider,
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        var response = proceedWithToken(chain)

        if (response.code == 401) {
            response.close()
            runBlocking { tokens.invalidate() }
            response = proceedWithToken(chain)
        }

        var retries = 0
        while (response.code == 429 && retries < MAX_RATE_LIMIT_RETRIES) {
            val waitSeconds = response.header("Retry-After")?.toLongOrNull() ?: break
            if (waitSeconds > MAX_RETRY_AFTER_SECONDS) break
            response.close()
            Thread.sleep(waitSeconds.coerceAtLeast(1) * 1000)
            response = proceedWithToken(chain)
            retries++
        }

        return response
    }

    private fun proceedWithToken(chain: Interceptor.Chain): Response {
        val token = try {
            runBlocking { tokens.token() }
        } catch (e: AppError) {
            // OkHttp solo deja pasar IOException: se envuelve y el repositorio la desenvuelve
            throw TokenException(e)
        }
        return chain.proceed(
            chain.request().newBuilder().header("Authorization", "Bearer $token").build(),
        )
    }

    private companion object {
        const val MAX_RATE_LIMIT_RETRIES = 2
        const val MAX_RETRY_AFTER_SECONDS = 15L
    }
}

/** Transporta un AppError del token a través de OkHttp. */
class TokenException(val error: AppError) : IOException(error.message, error)

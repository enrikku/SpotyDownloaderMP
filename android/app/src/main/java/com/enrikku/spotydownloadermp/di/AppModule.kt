package com.enrikku.spotydownloadermp.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import com.enrikku.spotydownloadermp.BuildConfig
import com.enrikku.spotydownloadermp.data.spotify.SpotifyApi
import com.enrikku.spotydownloadermp.data.spotify.SpotifyAuthApi
import com.enrikku.spotydownloadermp.data.spotify.SpotifyAuthInterceptor
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Qualifier
import javax.inject.Singleton

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

/** Cliente HTTP sin token: carátulas, token de Spotify. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class PlainHttp

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideDataStore(@ApplicationContext context: Context): DataStore<Preferences> = context.settingsDataStore

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        explicitNulls = false
    }

    @Provides
    @Singleton
    @PlainHttp
    fun providePlainHttpClient(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            chain.proceed(
                chain.request().newBuilder()
                    .header("User-Agent", "SpotyDownloaderMP-Android/${BuildConfig.VERSION_NAME}")
                    .build(),
            )
        }
        .build()

    @Provides
    @Singleton
    fun provideSpotifyAuthApi(@PlainHttp client: OkHttpClient, json: Json): SpotifyAuthApi = Retrofit.Builder()
        .baseUrl(SpotifyAuthApi.BASE_URL)
        .client(client)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(SpotifyAuthApi::class.java)

    @Provides
    @Singleton
    fun provideSpotifyApi(
        @PlainHttp client: OkHttpClient,
        authInterceptor: SpotifyAuthInterceptor,
        json: Json,
    ): SpotifyApi = Retrofit.Builder()
        .baseUrl(SpotifyApi.BASE_URL)
        .client(client.newBuilder().addInterceptor(authInterceptor).build())
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(SpotifyApi::class.java)
}

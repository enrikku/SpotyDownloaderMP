package com.enrikku.spotydownloadermp.di

import android.content.Context
import androidx.room.Room
import androidx.work.WorkManager
import com.enrikku.spotydownloadermp.data.download.AudioTagger
import com.enrikku.spotydownloadermp.data.download.DownloadEngine
import com.enrikku.spotydownloadermp.data.download.HttpCoverLoader
import com.enrikku.spotydownloadermp.data.download.JAudioTagger
import com.enrikku.spotydownloadermp.data.download.YoutubeDlAndroid
import com.enrikku.spotydownloadermp.data.download.YtDlp
import com.enrikku.spotydownloadermp.data.queue.DownloadQueue
import com.enrikku.spotydownloadermp.data.queue.QueueDatabase
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.io.File
import javax.inject.Qualifier
import javax.inject.Singleton

/** Ámbito que vive lo que la app: cargas y guardados que no deben cortarse al cerrar una pantalla. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApplicationScope

@Module
@InstallIn(SingletonComponent::class)
abstract class DownloadBindings {
    @Binds
    abstract fun bindYtDlp(impl: YoutubeDlAndroid): YtDlp

    @Binds
    abstract fun bindTagger(impl: JAudioTagger): AudioTagger
}

@Module
@InstallIn(SingletonComponent::class)
object DownloadModule {

    @Provides
    @Singleton
    @ApplicationScope
    fun provideApplicationScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): QueueDatabase =
        Room.databaseBuilder(context, QueueDatabase::class.java, "queue.db")
            .fallbackToDestructiveMigration(dropAllTables = true)
            .build()

    @Provides
    @Singleton
    fun provideQueue(db: QueueDatabase, json: Json, @ApplicationScope scope: CoroutineScope): DownloadQueue =
        DownloadQueue(db.queueDao(), json, scope)

    @Provides
    @Singleton
    fun provideWorkManager(@ApplicationContext context: Context): WorkManager = WorkManager.getInstance(context)

    @Provides
    @Singleton
    fun provideEngine(
        @ApplicationContext context: Context,
        ytDlp: YtDlp,
        tagger: AudioTagger,
        @PlainHttp client: OkHttpClient,
    ): DownloadEngine = DownloadEngine(
        ytDlp = ytDlp,
        tagger = tagger,
        covers = HttpCoverLoader(client),
        workRoot = File(context.cacheDir, "downloads").also { dir ->
            // Restos de una descarga interrumpida
            dir.deleteRecursively()
            dir.mkdirs()
        },
    )
}

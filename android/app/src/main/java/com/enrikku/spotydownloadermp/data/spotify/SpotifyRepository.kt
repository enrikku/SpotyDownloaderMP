package com.enrikku.spotydownloadermp.data.spotify

import com.enrikku.spotydownloadermp.domain.AppError
import com.enrikku.spotydownloadermp.domain.model.Album
import com.enrikku.spotydownloadermp.domain.model.Playlist
import com.enrikku.spotydownloadermp.domain.model.Track
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import retrofit2.HttpException
import java.io.IOException
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/** Búsquedas en el catálogo público de Spotify con el token de aplicación. */
@Singleton
class SpotifyRepository @Inject constructor(
    private val api: SpotifyApi,
    private val json: Json,
) {
    // Sin mercado, Spotify trata el contenido como no disponible para un token de aplicación
    private val market: String =
        Locale.getDefault().country.takeIf { it.length == 2 }?.uppercase(Locale.ROOT) ?: "US"

    /** El artista más parecido y su discografía propia; null si no hay ninguno. */
    suspend fun searchArtist(query: String): ArtistDiscography? = call {
        val artist = api.search(query, type = "artist", market = market, limit = 1)
            .artists?.items?.firstOrNull { it?.id != null }
            ?: return@call null

        val albums = collectPages(api.artistAlbums(artist.id!!, market = market)) { api.albumsPage(it) }
        SpotifyMappers.discography(artist, albums)
    }

    /** Hasta [MAX_SEARCH_RESULTS] canciones: la API da como mucho 10 por petición. */
    suspend fun searchTracks(query: String): List<Track> = call {
        searchPaged { offset -> api.search(query, "track", market, offset = offset).tracks }
            .map { SpotifyMappers.track(it) }
    }

    suspend fun searchPlaylists(query: String): List<Playlist> = call {
        // La búsqueda de playlists a veces devuelve elementos nulos
        searchPaged { offset -> api.search(query, "playlist", market, offset = offset).playlists }
            .filter { it.id != null }
            .map { SpotifyMappers.playlist(it) }
    }

    /** Una playlist concreta por su id (enlace pegado o compartido). */
    suspend fun playlist(id: String): Playlist = call(playlistContext = true) {
        val dto = api.playlist(id, market)
        // Las editoriales de Spotify se pueden abrir, pero sin canciones: se avisa ya
        if (dto.owner?.id == SPOTIFY_OWNER_ID) throw AppError.PlaylistUnavailable("es una lista editorial de Spotify")
        SpotifyMappers.playlist(dto, fallbackId = id)
    }

    suspend fun albumTracks(album: Album): List<Track> = call {
        collectPages(api.albumTracks(album.id, market)) { api.tracksPage(it) }
            .map { SpotifyMappers.track(it, fallbackAlbum = album) }
    }

    suspend fun playlistTracks(playlist: Playlist): List<Track> = call(playlistContext = true) {
        collectPages(api.playlistItems(playlist.id, market)) { api.playlistItemsPage(it) }
            .mapNotNull { it.content }
            // Los episodios de podcast no son canciones
            .filter { it.type == "track" && it.name.isNotBlank() }
            .map { SpotifyMappers.track(it) }
    }

    private suspend fun <T : Any> collectPages(first: PagingDto<T>, next: suspend (String) -> PagingDto<T>): List<T> {
        val items = first.items.filterNotNull().toMutableList()
        var url = first.next
        while (url != null) {
            val page = next(url)
            items += page.items.filterNotNull()
            url = page.next
        }
        return items
    }

    private suspend fun <T : Any> searchPaged(page: suspend (offset: Int) -> PagingDto<T>?): List<T> {
        val items = mutableListOf<T>()
        var offset = 0
        while (offset < MAX_SEARCH_RESULTS) {
            val result = page(offset) ?: break
            items += result.items.filterNotNull()
            if (result.next == null || result.items.size < SpotifyApi.SEARCH_LIMIT) break
            offset += SpotifyApi.SEARCH_LIMIT
        }
        return items
    }

    /** Convierte los fallos de red y HTTP en errores con un mensaje claro. */
    private suspend fun <T> call(playlistContext: Boolean = false, block: suspend () -> T): T = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: AppError) {
        throw e
    } catch (e: TokenException) {
        throw e.error
    } catch (e: HttpException) {
        val detail = errorDetail(e)
        throw when {
            e.code() == 401 -> AppError.InvalidCredentials()
            e.code() == 429 -> AppError.RateLimited()
            playlistContext && e.code() in setOf(400, 403, 404) -> AppError.PlaylistUnavailable(detail)
            else -> AppError.Spotify(e.code(), detail)
        }
    } catch (e: IOException) {
        throw AppError.Network(e)
    } catch (e: SerializationException) {
        throw AppError.Spotify(0, "respuesta inesperada (${e.message})")
    }

    private fun errorDetail(e: HttpException): String? {
        val body = runCatching { e.response()?.errorBody()?.string() }.getOrNull() ?: return null
        return runCatching { json.decodeFromString<ApiErrorBody>(body).error?.message }.getOrNull()
    }

    companion object {
        /** Como en la versión de escritorio: hasta 50 canciones o playlists por búsqueda. */
        const val MAX_SEARCH_RESULTS = 50
        private const val SPOTIFY_OWNER_ID = "spotify"
    }
}

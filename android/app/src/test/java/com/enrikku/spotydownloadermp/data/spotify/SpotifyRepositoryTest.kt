package com.enrikku.spotydownloadermp.data.spotify

import com.enrikku.spotydownloadermp.domain.AppError
import com.enrikku.spotydownloadermp.domain.model.Album
import com.enrikku.spotydownloadermp.domain.model.Playlist
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

class SpotifyRepositoryTest {
    private val server = MockWebServer()
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true; explicitNulls = false }
    private lateinit var repository: SpotifyRepository
    private val routes = mutableMapOf<String, MockResponse>()

    @Before
    fun setUp() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.requestUrl!!.encodedPath
                val type = request.requestUrl!!.queryParameter("type")
                val offset = request.requestUrl!!.queryParameter("offset")
                return routes["$path?type=$type&offset=$offset"] ?: routes[path] ?: MockResponse().setResponseCode(404)
            }
        }
        server.start()
        val api = Retrofit.Builder()
            .baseUrl(server.url("/v1/"))
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(SpotifyApi::class.java)
        repository = SpotifyRepository(api, json)
    }

    @After
    fun tearDown() = server.shutdown()

    private fun ok(body: String) = MockResponse().setBody(body).setHeader("Content-Type", "application/json")

    @Test
    fun artistDiscographyKeepsOwnReleasesWithoutDuplicatesAndFollowsPages() = runTest {
        routes["/v1/search?type=artist&offset=0"] = ok("""{"artists":{"items":[{"id":"queen","name":"Queen"}]}}""")
        routes["/v1/artists/queen/albums"] = ok(
            """{"items":[
                {"id":"a1","name":"A Night at the Opera","album_type":"album","release_date":"1975-11-21","total_tracks":12,
                 "images":[{"url":"big","width":640},{"url":"mid","width":300},{"url":"small","width":64}],
                 "artists":[{"id":"queen","name":"Queen"}]},
                {"id":"a2","name":"Collab","artists":[{"id":"other","name":"Otro"},{"id":"queen","name":"Queen"}]}
               ],"next":"${server.url("/v1/next-albums")}"}""",
        )
        routes["/v1/next-albums"] = ok(
            """{"items":[{"id":"a3","name":"A Night at the Opera","artists":[{"id":"queen"}]},
                         {"id":"a4","name":"Jazz","artists":[{"id":"queen"}]}],"next":null}""",
        )

        val discography = repository.searchArtist("queen")!!

        assertEquals("Queen", discography.artistName)
        assertEquals(listOf("A Night at the Opera", "Jazz"), discography.albums.map { it.name })
        assertEquals(1, discography.collaborations)
        assertEquals("big", discography.albums[0].imageUrl)
        assertEquals("mid", discography.albums[0].thumbnailUrl)
    }

    @Test
    fun unknownArtistReturnsNull() = runTest {
        routes["/v1/search?type=artist&offset=0"] = ok("""{"artists":{"items":[]}}""")
        assertNull(repository.searchArtist("nadie"))
    }

    @Test
    fun trackSearchPagesInBlocksOfTenUpToFifty() = runTest {
        fun page(offset: Int) = ok(
            """{"tracks":{"items":[${(0 until 10).joinToString(",") { """{"id":"t${offset + it}","name":"Song","artists":[{"name":"A"},{"name":"B"}],"duration_ms":1000}""" }}],
               "next":"more"}}""",
        )
        listOf(0, 10, 20, 30, 40).forEach { routes["/v1/search?type=track&offset=$it"] = page(it) }

        val tracks = repository.searchTracks("song")

        assertEquals(50, tracks.size)
        assertEquals(listOf("A", "B"), tracks[0].artists)
        assertEquals(5, server.requestCount)
    }

    @Test
    fun playlistItemsReadTheNewItemFieldAndSkipEpisodes() = runTest {
        routes["/v1/playlists/p1/items"] = ok(
            """{"items":[
                {"item":{"id":"t1","name":"Uno","type":"track","artists":[{"name":"A"}],"album":{"name":"Disco","release_date":"2020"}}},
                {"track":{"id":"t2","name":"Dos","type":"track","artists":[{"name":"B"}]}},
                {"item":{"id":"e1","name":"Podcast","type":"episode"}},
                {"item":null}
               ]}""",
        )

        val tracks = repository.playlistTracks(Playlist("p1", "Mi lista", "yo", 4, ""))

        assertEquals(listOf("Uno", "Dos"), tracks.map { it.title })
        assertEquals("Disco", tracks[0].albumName)
        assertEquals(2020, tracks[0].year)
    }

    @Test
    fun albumTracksUseTheAlbumMetadata() = runTest {
        routes["/v1/albums/a1/tracks"] = ok("""{"items":[{"id":"t1","name":"Jazz","artists":[{"name":"Queen"}],"track_number":3}]}""")

        val album = Album("a1", "Jazz", "1978-11-10", "album", 1, imageUrl = "cover", thumbnailUrl = "thumb")
        val track = repository.albumTracks(album).single()

        assertEquals("Jazz", track.albumName)
        assertEquals("cover", track.imageUrl)
        assertEquals(1978, track.year)
        assertEquals(3, track.trackNumber)
    }

    @Test
    fun privateOrEditorialPlaylistsGiveAClearWarning() = runTest {
        routes["/v1/playlists/private1"] = MockResponse().setResponseCode(404)
            .setBody("""{"error":{"status":404,"message":"Resource not found"}}""")
        routes["/v1/playlists/editorial"] = ok("""{"id":"editorial","name":"Today's Top Hits","owner":{"id":"spotify"}}""")

        for (id in listOf("private1", "editorial")) {
            try {
                repository.playlist(id)
                fail("Se esperaba PlaylistUnavailable para $id")
            } catch (e: AppError.PlaylistUnavailable) {
                assertTrue(e.message!!.contains("pública"))
            }
        }
    }

    @Test
    fun unauthorizedMeansInvalidCredentials() = runTest {
        routes["/v1/search?type=track&offset=0"] = MockResponse().setResponseCode(401)
        try {
            repository.searchTracks("x")
            fail("Se esperaba InvalidCredentials")
        } catch (e: AppError.InvalidCredentials) {
            assertTrue(e.fixableInSettings)
        }
    }

    @Test
    fun publicPlaylistReadsTheNewItemsTotal() = runTest {
        routes["/v1/playlists/p1"] = ok("""{"id":"p1","name":"Rock","owner":{"id":"u","display_name":"Ana"},"items":{"total":42}}""")
        val playlist = repository.playlist("p1")
        assertEquals(Playlist("p1", "Rock", "Ana", 42, ""), playlist)
    }
}

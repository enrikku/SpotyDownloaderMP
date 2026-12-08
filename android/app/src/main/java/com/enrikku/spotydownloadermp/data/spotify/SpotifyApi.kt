package com.enrikku.spotydownloadermp.data.spotify

import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Url

/** https://api.spotify.com/v1/ (los límites son los de la API desde febrero de 2026). */
interface SpotifyApi {
    @GET("search")
    suspend fun search(
        @Query("q") query: String,
        @Query("type") type: String,
        @Query("market") market: String,
        @Query("limit") limit: Int = SEARCH_LIMIT,
        @Query("offset") offset: Int = 0,
    ): SearchResponse

    @GET("artists/{id}/albums")
    suspend fun artistAlbums(
        @Path("id") artistId: String,
        @Query("include_groups") includeGroups: String = "album,single",
        @Query("market") market: String,
        @Query("limit") limit: Int = ARTIST_ALBUMS_LIMIT,
    ): PagingDto<AlbumDto>

    @GET
    suspend fun albumsPage(@Url url: String): PagingDto<AlbumDto>

    @GET("albums/{id}/tracks")
    suspend fun albumTracks(
        @Path("id") albumId: String,
        @Query("market") market: String,
        @Query("limit") limit: Int = 50,
    ): PagingDto<TrackDto>

    @GET
    suspend fun tracksPage(@Url url: String): PagingDto<TrackDto>

    @GET("playlists/{id}")
    suspend fun playlist(
        @Path("id") playlistId: String,
        @Query("market") market: String,
    ): PlaylistDto

    @GET("playlists/{id}/items")
    suspend fun playlistItems(
        @Path("id") playlistId: String,
        @Query("market") market: String,
        @Query("limit") limit: Int = 100,
        @Query("additional_types") additionalTypes: String = "track",
    ): PagingDto<PlaylistItemDto>

    @GET
    suspend fun playlistItemsPage(@Url url: String): PagingDto<PlaylistItemDto>

    companion object {
        const val BASE_URL = "https://api.spotify.com/v1/"
        const val SEARCH_LIMIT = 10
        const val ARTIST_ALBUMS_LIMIT = 10
    }
}

/** https://accounts.spotify.com/api/ (flujo Client Credentials). */
interface SpotifyAuthApi {
    @FormUrlEncoded
    @POST("token")
    suspend fun token(
        @Header("Authorization") basicAuth: String,
        @Field("grant_type") grantType: String = "client_credentials",
    ): TokenResponse

    companion object {
        const val BASE_URL = "https://accounts.spotify.com/api/"
    }
}

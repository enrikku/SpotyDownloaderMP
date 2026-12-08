package com.enrikku.spotydownloadermp.domain

object SpotifyLinks {
    // https://open.spotify.com/playlist/{id}?si=..., https://open.spotify.com/intl-es/playlist/{id}
    // o la URI spotify:playlist:{id}
    private val PlaylistRegex = Regex(
        """(?:open\.spotify\.com/(?:intl-[a-z]{2}(?:-[a-z]{2})?/)?(?:embed/)?playlist/|spotify:playlist:)([A-Za-z0-9]{22})""",
        RegexOption.IGNORE_CASE,
    )

    /** El id de la playlist si el texto contiene un enlace o URI de playlist; si no, null. */
    fun playlistId(input: String?): String? =
        PlaylistRegex.find(input?.trim().orEmpty())?.groupValues?.get(1)
}

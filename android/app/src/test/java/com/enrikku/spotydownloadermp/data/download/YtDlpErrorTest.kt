package com.enrikku.spotydownloadermp.data.download

import org.junit.Assert.assertEquals
import org.junit.Test

class YtDlpErrorTest {
    @Test
    fun warningsAreRemovedWhenThereIsAnError() {
        val stderr = """
            WARNING: Your yt-dlp version (2025.11.12) is older than 90 days!
                         It is strongly recommended to always use the latest version.
                         Run "yt-dlp --update" or "yt-dlp -U" to update.
                         To suppress this warning, add --no-update to your command/config.
            WARNING: [youtube] l0Wfm0QwzcY: Some web client https formats have been skipped as they are missing a url.
            ERROR: unable to download video data: HTTP Error 403: Forbidden
        """.trimIndent()

        assertEquals("ERROR: unable to download video data: HTTP Error 403: Forbidden", withoutWarnings(stderr))
    }

    @Test
    fun onlyWarningsAreKept() {
        assertEquals("WARNING: algo raro", withoutWarnings("WARNING: algo raro\n"))
    }
}

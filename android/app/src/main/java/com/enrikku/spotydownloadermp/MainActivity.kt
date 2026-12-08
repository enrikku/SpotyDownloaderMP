package com.enrikku.spotydownloadermp

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.enrikku.spotydownloadermp.data.share.IncomingLinks
import com.enrikku.spotydownloadermp.ui.SpotyRoot
import com.enrikku.spotydownloadermp.ui.navigation.TabRequests
import com.enrikku.spotydownloadermp.ui.navigation.TopLevelDestination
import com.enrikku.spotydownloadermp.ui.theme.SpotyTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var incomingLinks: IncomingLinks
    @Inject lateinit var tabRequests: TabRequests

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Solo la primera vez: al recrear la actividad (p. ej. al girar) el intent sería el mismo
        if (savedInstanceState == null) handleIntent(intent)
        setContent {
            SpotyTheme {
                SpotyRoot(tabRequests = tabRequests)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        when {
            intent?.action == ACTION_OPEN_DOWNLOADS -> tabRequests.request(TopLevelDestination.Downloads)
            intent?.action == Intent.ACTION_SEND && intent.type == "text/plain" ->
                intent.getStringExtra(Intent.EXTRA_TEXT)?.takeIf { it.isNotBlank() }?.let { text ->
                    incomingLinks.share(text)
                    // Un enlace compartido siempre se abre en Buscar
                    tabRequests.request(TopLevelDestination.Search)
                }
        }
    }

    companion object {
        /** Desde las notificaciones de descarga. */
        const val ACTION_OPEN_DOWNLOADS = "com.enrikku.spotydownloadermp.OPEN_DOWNLOADS"
    }
}

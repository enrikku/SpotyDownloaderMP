package com.enrikku.spotydownloadermp

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.enrikku.spotydownloadermp.data.share.IncomingLinks
import com.enrikku.spotydownloadermp.ui.SpotyRoot
import com.enrikku.spotydownloadermp.ui.theme.SpotyTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var incomingLinks: IncomingLinks

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Solo la primera vez: al recrear la actividad (p. ej. al girar) el intent sería el mismo
        if (savedInstanceState == null) handleShare(intent)
        setContent {
            SpotyTheme {
                SpotyRoot(incomingLinks = incomingLinks)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShare(intent)
    }

    private fun handleShare(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND || intent.type != "text/plain") return
        intent.getStringExtra(Intent.EXTRA_TEXT)?.takeIf { it.isNotBlank() }?.let(incomingLinks::share)
    }
}

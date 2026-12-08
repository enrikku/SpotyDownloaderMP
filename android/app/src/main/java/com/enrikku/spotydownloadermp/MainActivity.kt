package com.enrikku.spotydownloadermp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.enrikku.spotydownloadermp.ui.SpotyRoot
import com.enrikku.spotydownloadermp.ui.theme.SpotyTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SpotyTheme {
                SpotyRoot()
            }
        }
    }
}

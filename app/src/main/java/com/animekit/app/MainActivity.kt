package com.animekit.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.animekit.app.ui.Aplikasi
import com.animekit.app.ui.TemaAnimekit

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Aplikasi selalu gelap; tema HP tidak diikuti.
        val gaya = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = gaya, navigationBarStyle = gaya)
        val bukaId = intent?.getIntExtra("bukaId", 0) ?: 0
        val episode = intent?.getIntExtra("episode", 1) ?: 1
        setContent {
            TemaAnimekit {
                Aplikasi(bukaId, episode)
            }
        }
    }
}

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
    override fun attachBaseContext(baru: android.content.Context) {
        // Bahasa aplikasi pilihan penonton / ikuti sistem,
        // fallback Bahasa Indonesia.
        super.attachBaseContext(
            com.animekit.app.data.Simpanan.konteksBahasa(baru))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Aplikasi selalu gelap; tema HP tidak diikuti.
        val gaya = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = gaya, navigationBarStyle = gaya)
        // Abaikan data notifikasi lama saat aktivitas dipulihkan atau
        // dibuka lagi dari daftar aplikasi terbaru.
        val baru = savedInstanceState == null &&
            (intent.flags and android.content.Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) == 0
        val bukaId = if (baru) intent.getIntExtra("bukaId", 0) else 0
        val episode = intent?.getIntExtra("episode", 1) ?: 1
        setContent {
            TemaAnimekit {
                Aplikasi(bukaId, episode)
            }
        }
    }
}

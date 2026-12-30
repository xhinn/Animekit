package com.animekit.app

import android.content.res.Configuration
import android.graphics.Color
import android.os.LocaleList
import android.view.View
import java.util.Locale
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.animekit.app.ui.Aplikasi
import com.animekit.app.ui.TemaAnimekit

class MainActivity : ComponentActivity() {
    // Konfigurasi berbahasa pilihan; berganti = teks digambar ulang.
    private var konfigurasi by mutableStateOf<Configuration?>(null)

    /** Ganti bahasa di tempat, tanpa memulai ulang activity. */
    @Suppress("DEPRECATION")
    fun terapkanBahasa() {
        val locale = com.animekit.app.data.Simpanan.localeAplikasi(this)
        Locale.setDefault(locale)
        val baru = Configuration(resources.configuration)
        baru.setLocale(locale)
        baru.setLocales(LocaleList(locale))
        resources.updateConfiguration(baru, resources.displayMetrics)
        window.decorView.layoutDirection = baru.layoutDirection
        konfigurasi = baru
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        com.animekit.app.data.MasukGoogle.terimaDiscord(intent.data)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        terapkanBahasa()
    }

    override fun attachBaseContext(baru: android.content.Context) {
        // Bahasa aplikasi pilihan penonton, atau otomatis.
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
        com.animekit.app.data.MasukGoogle.terimaDiscord(intent?.data)
        konfigurasi = Configuration(resources.configuration)
        setContent {
            val kini = konfigurasi ?: LocalConfiguration.current
            CompositionLocalProvider(
                LocalConfiguration provides kini,
                LocalLayoutDirection provides
                    if (kini.layoutDirection == View.LAYOUT_DIRECTION_RTL)
                        LayoutDirection.Rtl else LayoutDirection.Ltr) {
                TemaAnimekit {
                    Aplikasi(bukaId, episode)
                }
            }
        }
    }
}

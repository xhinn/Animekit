package com.animekit.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.animekit.app.data.MasukGoogle
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Emulator tidak punya akun Google pengguna, jadi uji ini hanya
 * membuktikan inisialisasi sesi, keluar, dan teks tombol.
 * Pemilihan akun nyata tetap bukti HP.
 */
@RunWith(AndroidJUnit4::class)
class UjiAkunGoogleTest {
    @Test fun sesiAwalKeluarDanTeksTombol() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        MasukGoogle.pastikan(ctx)
        runBlocking { MasukGoogle.keluar(ctx) }
        assertNull(MasukGoogle.profil(ctx))
        assertTrue(ctx.getString(R.string.lanjut_google).contains("Google"))
        assertTrue(ctx.getString(R.string.lanjut_email).contains("Email"))
        assertTrue(ctx.getString(R.string.lanjut_apple).contains("Apple"))
        assertEquals(
            "Segera hadir",
            ctx.createConfigurationContext(
                android.content.res.Configuration(
                    ctx.resources.configuration,
                ).apply {
                    setLocale(java.util.Locale.forLanguageTag("id"))
                },
            ).getString(R.string.segera_hadir),
        )
    }
}

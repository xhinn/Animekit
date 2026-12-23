package com.animekit.app

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import android.view.View
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.animekit.app.data.Simpanan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Locale

/**
 * Gerbang bahasa global: string utama benar-benar berganti
 * per locale, Arab RTL, Ikuti Sistem di luar set 11 jatuh ke
 * English, sub ikuti sistem jatuh ke Indonesia.
 */
@RunWith(AndroidJUnit4::class)
class UjiBahasaTest {
    private fun konteks(kode: String): Context {
        val dasar = InstrumentationRegistry.getInstrumentation()
            .targetContext
        val locale = Locale.forLanguageTag(kode)
        val konfigurasi = Configuration(dasar.resources.configuration)
        konfigurasi.setLocale(locale)
        konfigurasi.setLocales(LocaleList(locale))
        return dasar.createConfigurationContext(konfigurasi)
    }

    @Test fun stringUtamaIndonesiaEnglishArab() {
        assertEquals("Beranda",
            konteks("id").getString(R.string.nav_beranda))
        assertEquals("Home",
            konteks("en").getString(R.string.nav_beranda))
        assertEquals("الرئيسية",
            konteks("ar").getString(R.string.nav_beranda))
        assertEquals("Descargar",
            konteks("es").getString(R.string.unduh))
        assertEquals("ダウンロード",
            konteks("ja").getString(R.string.unduh))
        assertEquals("下载",
            konteks("zh-Hans").getString(R.string.unduh))
        // Dialog unduh ringkas ikut bahasa.
        assertEquals("No subtitles",
            konteks("en").getString(R.string.tanpa_sub))
        assertEquals("Tanpa sub",
            konteks("id").getString(R.string.tanpa_sub))
    }

    @Test fun arabRtlIndonesiaEnglishLtr() {
        assertEquals(View.LAYOUT_DIRECTION_RTL,
            konteks("ar").resources.configuration.layoutDirection)
        assertEquals(View.LAYOUT_DIRECTION_LTR,
            konteks("id").resources.configuration.layoutDirection)
        assertEquals(View.LAYOUT_DIRECTION_LTR,
            konteks("en").resources.configuration.layoutDirection)
    }

    @Test fun ikutiSistemSetGlobalDanFallback() {
        assertEquals(11, Simpanan.BAHASA_GLOBAL.size)
        assertEquals("id",
            Simpanan.kodeLocaleAplikasi("sistem", "id"))
        assertEquals("ar",
            Simpanan.kodeLocaleAplikasi("sistem", "ar"))
        assertEquals("zh-Hans",
            Simpanan.kodeLocaleAplikasi("sistem", "zh"))
        // Di luar set standar global: English konsisten.
        assertEquals("en",
            Simpanan.kodeLocaleAplikasi("sistem", "ms"))
        assertEquals("en",
            Simpanan.kodeLocaleAplikasi("sistem", "th"))
        // Pilihan eksplisit menang.
        assertEquals("id",
            Simpanan.kodeLocaleAplikasi("id", "ar"))
        assertTrue("ar" in Simpanan.BAHASA_GLOBAL)
    }

    @Test fun subIkutiSistemFallbackIndonesia() {
        assertEquals("en",
            Simpanan.bahasaSubEfektif("sistem", "en"))
        assertEquals("id",
            Simpanan.bahasaSubEfektif("sistem", "ar"))
        assertEquals("id",
            Simpanan.bahasaSubEfektif("id", "en"))
        assertEquals("off",
            Simpanan.bahasaSubEfektif("off", "en"))
    }
}

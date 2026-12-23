package com.animekit.app

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import android.view.View
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.animekit.app.data.GalatUnduh
import com.animekit.app.data.Pesan
import com.animekit.app.data.Simpanan
import com.animekit.app.data.formatSisaWaktu
import com.animekit.app.data.labelFormat
import com.animekit.app.data.labelGenre
import com.animekit.app.data.labelStatus
import com.animekit.app.data.namaBahasaSub
import com.animekit.app.data.EntriBaru
import com.animekit.app.data.Judul
import com.animekit.app.data.bolehTimpa
import com.animekit.app.data.diffBaru
import com.animekit.app.data.seedBaru
import com.animekit.app.data.versiDariTeks
import org.junit.Assert.assertFalse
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

    // Sinkron bahasa total: Beranda + navigasi satu bahasa yang
    // sama (bukti HP lama: Beranda Indonesia, navigasi English).
    @Test fun berandaDanNavigasiSatuBahasa() {
        val id = konteks("id"); val en = konteks("en")
        val ar = konteks("ar"); val de = konteks("de")
        assertEquals("Baru Masuk", id.getString(R.string.baru_masuk))
        assertEquals("Just Added", en.getString(R.string.baru_masuk))
        assertEquals("أُضيف حديثًا", ar.getString(R.string.baru_masuk))
        assertEquals("Neu hinzugefügt",
            de.getString(R.string.baru_masuk))
        assertEquals("Lanjut Menonton",
            id.getString(R.string.lanjut_menonton))
        assertEquals("Continue Watching",
            en.getString(R.string.lanjut_menonton))
        assertEquals("Sedang Tren", id.getString(R.string.sedang_tren))
        assertEquals("Trending Now", en.getString(R.string.sedang_tren))
        assertEquals("الرئيسية", ar.getString(R.string.nav_beranda))
        assertEquals("متابعة المشاهدة",
            ar.getString(R.string.lanjut_menonton))
        assertEquals("Cari judul, tag",
            id.getString(R.string.cari_placeholder))
        assertEquals("Search titles, tags",
            en.getString(R.string.cari_placeholder))
        assertEquals("Keine passenden Titel. " +
            "Versuche ein anderes Wort.",
            de.getString(R.string.tidak_ada_judul_cocok))
    }

    @Test fun labelDataIkutBahasaAplikasi() {
        val id = konteks("id"); val en = konteks("en")
        val ar = konteks("ar")
        assertEquals("Aksi", labelGenre(id, "Action"))
        assertEquals("Action", labelGenre(en, "Action"))
        assertEquals("أكشن", labelGenre(ar, "Action"))
        assertEquals("Film", labelFormat(id, "MOVIE"))
        assertEquals("Movie", labelFormat(en, "MOVIE"))
        assertEquals("ONA", labelFormat(en, "ONA"))
        assertEquals("Sedang Tayang", labelStatus(id, "RELEASING"))
        assertEquals("Now Airing", labelStatus(en, "RELEASING"))
        assertEquals("Inggris", namaBahasaSub(id, "en"))
        assertEquals("Bahasa Indonesia", namaBahasaSub(id, "id"))
        assertEquals("sisa 5 mnt", formatSisaWaktu(id, 300))
        assertEquals("5 min left", formatSisaWaktu(en, 300))
    }

    @Test fun pesanGalatTersimpanTampilPerBahasa() {
        val tersimpan = GalatUnduh(
            "galat_tautan_kedaluwarsa", 403).tersimpan()
        assertEquals(
            "Tautan video sudah kedaluwarsa (HTTP 403).",
            Pesan.tampil(konteks("id"), tersimpan))
        assertEquals("The video link has expired (HTTP 403).",
            Pesan.tampil(konteks("en"), tersimpan))
        // Angka ikut locale Arab (٤٠٣), teksnya Arab.
        assertTrue(Pesan.tampil(konteks("ar"), tersimpan)
            .contains("انتهت صلاحية رابط الفيديو (HTTP "))
        // Sebab bersarang ikut bahasa yang sama.
        val bersarang = GalatUnduh("galat_verifikasi",
            GalatUnduh("galat_resolusi_sumber", "1280x720", 480))
            .tersimpan()
        assertTrue(Pesan.tampil(konteks("en"), bersarang)
            .contains("Source resolution 1280x720"))
        assertTrue(Pesan.tampil(konteks("id"), bersarang)
            .contains("Resolusi sumber 1280x720"))
        // Pesan lama polos tampil apa adanya.
        assertEquals("pesan lama",
            Pesan.tampil(konteks("en"), "pesan lama"))
    }

    // Fixture Baru Masuk: katalog lama ke baru tanpa restart.
    // Judul baru lencana BARU (0), episode naik lencana EP n,
    // judul sama tidak masuk, tidak ganda, ketemu di daftar
    // baru yang sama dengan yang dipakai Cari.
    @Test fun fixtureBaruMasukDiffSeedAntiTurun() {
        fun judul(id: Int, ep: Int,
                  baris: List<String> = emptyList()) = Judul(
            id = id, judul = "Judul $id", poster = "p$id",
            episode = ep, baris = baris,
            subEpisode = (1..ep).toList())
        val lama = listOf(judul(1, 12), judul(2, 5))
        val baru = listOf(judul(1, 13), judul(2, 5), judul(3, 1))
        assertEquals(listOf(EntriBaru(1, 13), EntriBaru(3, 0)),
            diffBaru(lama, baru))
        assertTrue(baru.any { it.id == 3 })
        assertTrue(diffBaru(baru, baru).isEmpty())
        val daftar = listOf(judul(1, 12, listOf("tren")),
            judul(2, 12, listOf("terbaru")),
            judul(3, 1, listOf("terbaru")),
            judul(4, 1, listOf("terbaru")))
        assertEquals(listOf(4, 3, 2), seedBaru(daftar).map { it.id })
        assertEquals(36, seedBaru((1..50).map {
            judul(it, 1, listOf("terbaru")) }).size)
        assertEquals(418, versiDariTeks("{\"versi\":418}"))
        assertTrue(bolehTimpa(417, 418))
        assertFalse(bolehTimpa(418, 417))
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

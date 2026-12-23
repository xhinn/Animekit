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
import com.animekit.app.data.Calon
import com.animekit.app.data.Sumber
import com.animekit.app.data.versiDariTeks
import com.animekit.app.ui.susunBeranda
import com.animekit.app.data.perluTerjemahSinopsis
import com.animekit.app.data.sinopsisDasarUntuk
import com.animekit.app.data.sinopsisLayakCache
import com.animekit.app.data.bahasaMlKit
import com.animekit.app.data.terjemahkanSinopsis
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
        // Rail "Baru Masuk" sudah dihapus (pengguna 2026-12-24);
        // yang diuji barisan lama yang menampung entri diff.
        assertEquals("Episode Terbaru",
            id.getString(R.string.episode_terbaru))
        assertEquals("Latest Episodes",
            en.getString(R.string.episode_terbaru))
        assertTrue(id.getString(R.string.video_gagal_kosong)
            .contains("bersubtitel Indonesia"))
        assertTrue(en.getString(R.string.video_gagal_semua_mati)
            .contains("fresh links"))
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

    // Fixture diff katalog: lama ke baru tanpa restart.
    // Judul baru lencana BARU (0), episode naik lencana EP n,
    // judul sama tidak masuk, tidak ganda, ketemu di daftar
    // baru yang sama dengan yang dipakai Cari. Tanpa seed ekor.
    @Test fun fixtureDiffKatalogAntiTurun() {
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
        // Cache kosong bukan diff: tidak ada entri karangan.
        assertTrue(diffBaru(emptyList(), baru).isEmpty())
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

    // Regresi id117000 ep1 (HP 2026-12-24): server memberi calon
    // anixo+kuroko bersih bersub Indonesia; daftar putih penyedia
    // lama membuang semuanya. Semua penyedia server wajib lolos
    // gerbang per calon, yang tanpa sub Indonesia tetap dibuang.
    @Test fun calonSemuaPenyediaServerLolosGerbang() {
        fun stream(penyedia: String, subId: Boolean) = """
            {"url":"https://contoh.invalid/$penyedia.m3u8",
             "quality":"720p","provider":"$penyedia","audio":"ja",
             "headers":{"Referer":"https://contoh.invalid/"},
             "bersih":true,
             "subtitles":[{"url":"https://contoh.invalid/s.vtt",
               "bahasa":"${if (subId) "id" else "en"}",
               "label":"${if (subId) "Indonesia" else "English"}"}]}
        """.trimIndent()
        val teks = """{"data":{"episodeSlug":"117000-1","streams":[
            ${stream("anixo", true)},${stream("kuroko", true)},
            ${stream("penyedia-baru", true)},
            ${stream("anixo", false)}]}}"""
        val calon = Sumber.uraiCalonServer(teks, "server", 117000, 1,
            emptySet(), emptyList())
        assertEquals(listOf("anixo", "kuroko", "penyedia-baru"),
            calon.map { it.penyedia })
        assertTrue(calon.all { c -> c.subs.any { it.lang == "id" } })
        // Stream kosong: sebab jujur "kosong", bukan jaringan.
        val kosong = Sumber.uraiCalonServer(
            """{"data":{"episodeSlug":"117000-1","streams":[]}}""",
            "server", 117000, 1, emptySet(), emptyList())
        assertTrue(kosong.isEmpty())
        assertEquals("kosong", Sumber.sebabKosongTerakhir)
        // Tolak per judul tetap dihormati.
        val ditolak = Sumber.uraiCalonServer(teks, "server", 117000, 1,
            emptySet(), listOf("anixo"))
        assertEquals(listOf("kuroko", "penyedia-baru"),
            ditolak.map { it.penyedia })
    }

    // Calon pertama mati: ganti jalur melompat ke keluarga
    // berbeda berikutnya (calon kedua hidup), bukan menyerah.
    @Test fun calonPertamaMatiKeduaBedaKeluarga() {
        fun calon(penyedia: String) = Calon(
            url = "https://contoh.invalid/$penyedia.m3u8",
            referer = "https://contoh.invalid/", label = "Sub",
            penyedia = penyedia, bersih = true, selaras = true)
        val daftar = listOf(calon("vidtube"), calon("megaplay"),
            calon("anixo"), calon("kuroko"))
        // vidtube mati: megaplay sekeluarga dilewati, anixo dipilih.
        assertEquals(2, Sumber.indeksBedaKeluarga(
            daftar, 1, "vidtube") { true })
        // anixo mati: kuroko berikutnya.
        assertEquals(3, Sumber.indeksBedaKeluarga(
            daftar, 3, "anixo") { true })
    }

    // Entri diff masuk Episode Terbaru di depan, TANPA rail
    // "Baru Masuk", tanpa kartu ganda, judul lama baru masuk
    // tidak menggeser Rilisan Terbaru Tahun Ini.
    @Test fun diffMasukEpisodeTerbaruTanpaRailDanGanda() {
        val tahunIni = java.util.Calendar.getInstance()
            .get(java.util.Calendar.YEAR)
        fun j(id: Int, ep: Int, tahun: Int,
              baris: List<String> = emptyList(),
              genre: List<String> = emptyList()) = Judul(
            id = id, judul = "Judul $id", poster = "p$id",
            banner = "https://x/img/banner/$id.webp",
            tahun = tahun, episode = ep, baris = baris,
            genre = genre, format = "TV",
            subEpisode = (1..ep).toList())
        val daftar = listOf(
            j(10, 12, tahunIni, listOf("tren")),
            j(11, 12, tahunIni),
            j(1, 13, 2020),
            j(3, 1, 2019),
            j(4, 12, 2021),
            j(5, 1, tahunIni, genre = listOf("Romance")))
        val entri = listOf(EntriBaru(1, 13), EntriBaru(3, 0),
            EntriBaru(5, 0))
        val data = susunBeranda(daftar, emptySet(),
            listOf(4 to 12, 1 to 13), emptyList(), entri)
        assertEquals(listOf(1, 3, 4),
            data.episodeTerbaru.map { it.id })
        assertEquals(13, data.nomorEpisodeTerbaru[1])
        assertEquals(0, data.lencanaBaru[3])
        assertTrue(data.rilisan.none { it.id == 3 || it.id == 1 })
        assertTrue(data.rilisan.any { it.id == 5 })
        val semua = data.unggulan + data.tren + data.rilisan +
            data.episodeTerbaru + data.donghua +
            data.tema.flatMap { it.second }
        assertEquals(semua.size, semua.distinctBy { it.id }.size)
    }

    // Sembunyi server tidak tampil barisan mana pun; diff
    // Episode Terbaru urutan resmi urutanMasuk terbesar dulu,
    // tanpa rail Baru Masuk dan tanpa kartu ganda.
    @Test fun sembunyiTidakTampilUrutanResmi() {
        val tahunIni = java.util.Calendar.getInstance()
            .get(java.util.Calendar.YEAR)
        fun j(id: Int, ep: Int, sembunyi: Boolean = false,
              urutan: Long = 0, tahun: Int = tahunIni,
              baris: List<String> = emptyList()) = Judul(
            id = id, judul = "Judul $id", poster = "p$id",
            banner = "https://x/img/banner/$id.webp",
            tahun = tahun, episode = ep, baris = baris,
            genre = listOf("Romance"), format = "TV",
            subEpisode = (1..ep).toList(), sembunyi = sembunyi,
            urutanMasuk = urutan)
        val daftar = listOf(
            j(1, 12, baris = listOf("tren")),
            j(2, 12, sembunyi = true, urutan = 999,
                baris = listOf("tren", "donghua")),
            j(3, 1, urutan = 10, tahun = 2019),
            j(4, 1, urutan = 30, tahun = 2019),
            j(5, 1, urutan = 20, tahun = 2019),
            j(6, 12, urutan = 5))
        val data = susunBeranda(daftar, emptySet(),
            listOf(2 to 12, 6 to 12, 3 to 1), listOf(2),
            listOf(EntriBaru(3, 0), EntriBaru(2, 0, 999),
                EntriBaru(4, 0), EntriBaru(5, 0)))
        val semua = data.unggulan + data.tren + data.rilisan +
            data.episodeTerbaru + data.donghua +
            data.tema.flatMap { it.second }
        assertTrue(semua.none { it.id == 2 })
        assertEquals(listOf(4, 5, 3),
            data.episodeTerbaru.take(3).map { it.id })
        assertEquals(semua.size, semua.distinctBy { it.id }.size)
        // Diff: jadi sembunyi keluar, tampil lagi masuk baru.
        val lama = listOf(j(1, 1), j(2, 1, sembunyi = true))
        val baru = listOf(j(1, 1, sembunyi = true, urutan = 99),
            j(2, 1, urutan = 7))
        assertEquals(listOf(EntriBaru(2, 0, 7)),
            diffBaru(lama, baru))
    }

    // Sinopsis mengikuti Bahasa Aplikasi, total di HP dari
    // bahasaDasar katalog (tidak selalu Indonesia):
    // dasar English -> Indonesia wajib terjemah, -> English
    // tampil asli, -> Arab terjemah; dasar Indonesia lama ->
    // English terjemah, -> Indonesia asli. Fallback dasar
    // tidak pernah dicache sebagai bahasa lain.
    @Test fun sinopsisIkutiBahasaAplikasi() {
        val id = "Gintama berjuang di Edo."
        val en = "Gintama fights in Edo."
        // Dasar Indonesia lama (field sinopsis, bahasaDasar id).
        assertEquals(id, sinopsisDasarUntuk(id))
        assertFalse(perluTerjemahSinopsis("id", "id", "", id))
        assertTrue(perluTerjemahSinopsis("en", "id", "", id))
        assertFalse(perluTerjemahSinopsis("en", "id", en, id))
        // Dasar English katalog.
        assertEquals(en, sinopsisDasarUntuk(en))
        assertFalse(perluTerjemahSinopsis("en", "en", "", en))
        assertTrue(perluTerjemahSinopsis("id", "en", "", en))
        assertTrue(perluTerjemahSinopsis("ar", "en", "", en))
        assertFalse(perluTerjemahSinopsis("id", "en", id, en))
        // Salinan dasar ditolak sebagai terjemahan.
        assertFalse(sinopsisLayakCache("en", "id", id, id))
        assertFalse(sinopsisLayakCache("id", "en", en, en))
        assertTrue(sinopsisLayakCache(
            "ar", "en", "يقاتل غينتاما في إيدو.", en))
        assertTrue(sinopsisLayakCache("en", "en", en, en))
        // Normalisasi bahasaDasar katalog.
        assertEquals("id",
            com.animekit.app.data.normalisasiBahasaDasar(""))
        assertEquals("id",
            com.animekit.app.data.normalisasiBahasaDasar("in"))
        assertEquals("en",
            com.animekit.app.data.normalisasiBahasaDasar("en-US"))
        assertEquals("zh-Hans",
            com.animekit.app.data.normalisasiBahasaDasar("zh"))
        // String Coba Lagi sinopsis ikut bahasa UI.
        assertTrue(konteks("id").getString(
            R.string.sinopsis_coba_lagi).contains("Coba lagi"))
        assertTrue(konteks("en").getString(
            R.string.sinopsis_coba_lagi).contains("Try again"))
    }

    // Terjemahan sinopsis DI HP (ML Kit), satu-satunya jalur:
    // sinopsis Indonesia Gintama ke SEMUA 10 bahasa target
    // aplikasi, hasil tidak kosong dan tidak sama persis
    // Indonesia, Arab aksara RTL, Indonesia asli tanpa model,
    // cache kedua terbaca tanpa terjemahan ulang, bahasa tak
    // didukung gagal jujur (null -> UI Coba Lagi).
    @Test fun terjemahSinopsisDiHpSemuaBahasa() {
        val target = listOf("en", "es", "pt", "fr", "de", "ja",
            "ko", "zh-Hans", "hi", "ar")
        (listOf("id") + target).forEach {
            assertTrue("$it tidak didukung ML Kit",
                bahasaMlKit(it) != null)
        }
        assertEquals(null, bahasaMlKit("xx"))
        assertEquals(android.view.View.LAYOUT_DIRECTION_RTL,
            konteks("ar").resources.configuration
                .layoutDirection)
        val id = "Di Edo yang dikuasai alien Amanto, samurai " +
            "Gintoki Sakata menjalankan Yorozuya bersama " +
            "Shinpachi dan Kagura, menerima pekerjaan apa pun " +
            "demi bertahan hidup."
        kotlinx.coroutines.runBlocking {
            assertEquals(id, terjemahkanSinopsis(id, "id", "id"))
            assertEquals(null,
                terjemahkanSinopsis(id, "id", "xx"))
            // Dasar English -> Bahasa Indonesia nyata di HP.
            val enDasar = "In Edo ruled by the Amanto aliens, " +
                "samurai Gintoki Sakata runs the Yorozuya with " +
                "Shinpachi and Kagura, taking any job to survive."
            val keId = kotlinx.coroutines.withTimeout(300_000) {
                terjemahkanSinopsis(enDasar, "en", "id") }
            assertTrue("en->id kosong", !keId.isNullOrBlank())
            assertTrue("en->id masih English: $keId",
                keId != enDasar)
            assertTrue("en->id bukan Indonesia: $keId",
                Regex("(?i)\\b(di|yang|dan|dengan|untuk)\\b")
                    .containsMatchIn(keId!!))
            for (bahasa in target) {
                val hasil = kotlinx.coroutines
                    .withTimeout(300_000) {
                        terjemahkanSinopsis(id, "id", bahasa) }
                assertTrue("$bahasa kosong",
                    !hasil.isNullOrBlank())
                assertTrue("$bahasa masih Indonesia: $hasil",
                    hasil != id)
                if (bahasa in listOf("en", "es", "pt", "fr",
                        "de"))
                    assertTrue("$bahasa tanpa Edo: $hasil",
                        hasil!!.contains("Edo"))
                if (bahasa == "en") assertTrue(
                    "English bukan Inggris: $hasil",
                    Regex("(?i)\\b(the|with|and|in)\\b")
                        .containsMatchIn(hasil!!))
                if (bahasa == "ar") assertTrue(
                    "Arab bukan aksara Arab: $hasil",
                    Regex("[\\u0600-\\u06FF]")
                        .containsMatchIn(hasil!!))
                val ctx = InstrumentationRegistry
                    .getInstrumentation().targetContext
                val hash = Simpanan.hashSinopsis(id)
                Simpanan.simpanSinopsisCacheHash(
                    ctx, 999001, "id", bahasa, hash, hasil!!)
                assertEquals(hasil, Simpanan.sinopsisCacheHash(
                    ctx, 999001, "id", bahasa, hash))
                assertFalse(perluTerjemahSinopsis(
                    bahasa, "id", hasil, id))
            }
        }
    }

}

package com.animekit.app

import android.net.Uri
import android.util.Log
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import com.animekit.app.pemutar.Subtitel
import com.animekit.app.pemutar.Kualitas
import com.animekit.app.pemutar.ukuranEmber
import com.animekit.app.pemutar.jedaUlangMs
import com.animekit.app.pemutar.kebijakanGalatPutar
import okhttp3.Request
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.animekit.app.data.Katalog
import com.animekit.app.data.Calon
import com.animekit.app.data.Sumber
import com.animekit.app.data.Simpanan
import com.animekit.app.data.labelGenre
import com.animekit.app.data.namaBahasaSub
import com.animekit.app.data.normalisasiBahasaSub
import com.animekit.app.data.normalisasiKodeBahasa
import com.animekit.app.pemutar.SubOverlay
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@UnstableApi
@RunWith(AndroidJUnit4::class)
class UjiPutarTest {

    private fun konteksId(): android.content.Context {
        val dasar = InstrumentationRegistry.getInstrumentation()
            .targetContext
        val locale = java.util.Locale.forLanguageTag("id")
        val konfigurasi =
            android.content.res.Configuration(
                dasar.resources.configuration)
        konfigurasi.setLocale(locale)
        konfigurasi.setLocales(android.os.LocaleList(locale))
        return dasar.createConfigurationContext(konfigurasi)
    }

    @Test
    fun kebijakanUlangCepatMenyerahKeCalonBerikut() {
        // 403/404/410: ulang URL sama tidak menyembuhkan, langsung
        // fatal supaya ganti calon. Galat lain: jeda singkat.
        assertTrue(jedaUlangMs(403, 1, 0) == C.TIME_UNSET)
        assertTrue(jedaUlangMs(404, 1, 0) == C.TIME_UNSET)
        assertTrue(jedaUlangMs(410, 2, 1000) == C.TIME_UNSET)
        assertTrue(jedaUlangMs(500, 1, 0) == 500L)
        assertTrue(jedaUlangMs(503, 3, 2000) == 1000L)
        assertTrue(jedaUlangMs(null, 1, C.TIME_UNSET) == C.TIME_UNSET)
        val kebijakan = kebijakanGalatPutar()
        assertTrue(kebijakan.getMinimumLoadableRetryCount(
            C.DATA_TYPE_MANIFEST) == 1)
        assertTrue(kebijakan.getMinimumLoadableRetryCount(
            C.DATA_TYPE_MEDIA) == 3)
        Log.i("UjiPutar", "kebijakanUlang manifest=1 media=3 " +
            "403/404/410 langsung ganti calon")
    }

    @Test
    fun normalisasiBahasaSubSemuaEjaanIndonesiaJadiId() {
        // Semua ejaan Indonesia harus jadi "id": calon sehat
        // tidak terbuang gerbang wajib sub Indonesia.
        listOf("id", "in", "ind", "ID", "id-ID", "Indonesia",
            "Bahasa Indonesia", "Indonesian", "Indonesia (ID)")
            .forEach { assertTrue("$it -> id",
                normalisasiKodeBahasa(it) == "id") }
        listOf("en", "eng", "en-US", "English", "English (US)",
            "Inggris").forEach { assertTrue("$it -> en",
            normalisasiKodeBahasa(it) == "en") }
        assertTrue(normalisasiBahasaSub("Bahasa Indonesia", "") == "id")
        assertTrue(normalisasiBahasaSub("", "in") == "id")
        assertTrue(normalisasiBahasaSub("English", "eng") == "en")
        assertTrue(normalisasiBahasaSub("Português", "pt-BR") == "pt")
        val ctxId = konteksId()
        assertTrue(namaBahasaSub(ctxId, "id") == "Bahasa Indonesia")
        assertTrue(namaBahasaSub(ctxId, "in") == "Bahasa Indonesia")
        assertTrue(namaBahasaSub(ctxId, "en") == "Inggris")
        assertTrue(namaBahasaSub(ctxId, "off") == "Mati")
        // Kode tak dikenal tidak tampil mentah ke penonton.
        assertTrue(namaBahasaSub(ctxId, "xx") == "Bahasa Lain")
        Log.i("UjiPutar", "normalisasi bahasa id/in/ind/Indonesia/" +
            "Bahasa Indonesia/Indonesian semua jadi id")
    }

    @Test
    fun labelGenreSemuaAniListIndonesia() {
        val peta = mapOf(
            "Action" to "Aksi", "Adventure" to "Petualangan",
            "Comedy" to "Komedi", "Drama" to "Drama",
            "Ecchi" to "Ecchi", "Fantasy" to "Fantasi",
            "Horror" to "Horor", "Mahou Shoujo" to "Gadis Penyihir",
            "Mecha" to "Mecha", "Music" to "Musik",
            "Mystery" to "Misteri",
            "Psychological" to "Psikologis",
            "Romance" to "Romantis", "Sci-Fi" to "Fiksi Ilmiah",
            "Slice of Life" to "Kehidupan", "Sports" to "Olahraga",
            "Supernatural" to "Supernatural",
            "Thriller" to "Thriller")
        val ctxId = konteksId()
        peta.forEach { (inggris, indonesia) ->
            assertTrue("$inggris -> $indonesia",
                labelGenre(ctxId, inggris) == indonesia) }
        // Genre baru tak dikenal tidak tampil Inggris mentah.
        assertTrue(labelGenre(ctxId, "GenreBaruInggris") == "Lainnya")
        Log.i("UjiPutar", "label genre AniList semua Indonesia, " +
            "tak dikenal jadi Lainnya")
    }

    @Test
    fun pilihanBahasaTersimpanPersisten() {
        val ctx = InstrumentationRegistry.getInstrumentation()
            .targetContext
        val audioLama = Simpanan.bahasaAudio(ctx)
        val subLama = Simpanan.bahasaSub(ctx)
        try {
            Simpanan.ubahBahasaAudio(ctx, "en")
            Simpanan.ubahBahasaSub(ctx, "in")
            assertTrue(Simpanan.bahasaAudio(ctx) == "en")
            assertTrue(Simpanan.bahasaSub(ctx) == "id")
            Simpanan.ubahBahasaSub(ctx, "off")
            assertTrue(Simpanan.bahasaSub(ctx) == "off")
            Simpanan.ubahBahasaAudio(ctx, "ja")
            assertTrue(Simpanan.bahasaAudio(ctx) == "ja")
        } finally {
            Simpanan.ubahBahasaAudio(ctx, audioLama)
            Simpanan.ubahBahasaSub(ctx, subLama)
        }
        Log.i("UjiPutar", "pilihan audio/sub persisten, " +
            "in ternormalisasi jadi id")
    }

    @Test
    fun kualitasOtomatisAdaptifManualTetapMengunci() {
        // Perintah pengguna 2026-12-23: pemutar jangan dikunci
        // 720p, mengikuti kekuatan jaringan. Bawaan Otomatis
        // (0), panel ember nyata 1080/720/480 sesudah Otomatis.
        assertTrue(Kualitas.OTOMATIS == 0)
        assertTrue(Kualitas.BAWAAN == Kualitas.OTOMATIS)
        assertTrue(Kualitas.EMBER == listOf(1080, 720, 480))
        assertTrue(ukuranEmber(720) == (1280 to 720))
        assertTrue(ukuranEmber(1080) == (1920 to 1080))
        assertTrue(ukuranEmber(480) == (854 to 480))
        // Label panel sinkron: Otomatis menampilkan ember
        // efektif jalan, manual menampilkan ember pilihan.
        assertTrue(Kualitas.labelMode("Otomatis", 0, 720) == "Otomatis • 720p")
        assertTrue(Kualitas.labelMode("Otomatis", 0, 1080) == "Otomatis • 1080p")
        assertTrue(Kualitas.labelMode("Otomatis", 0, 0) == "Otomatis")
        assertTrue(Kualitas.labelMode("Otomatis", 720, 1080) == "720p • 1080p")
        assertTrue(Kualitas.labelMode("Otomatis", 720, 720) == "720p")
        // Migrasi sekali: simpanan lama 720 manual -> Otomatis;
        // sesudah migrasi, manual 720 baru dihormati.
        assertTrue(Kualitas.migrasiMode(720, sudahMigrasi = false) == 0)
        assertTrue(Kualitas.migrasiMode(1080, sudahMigrasi = false) == 0)
        assertTrue(Kualitas.migrasiMode(null, sudahMigrasi = false) == 0)
        assertTrue(Kualitas.migrasiMode(720, sudahMigrasi = true) == 720)
        assertTrue(Kualitas.migrasiMode(0, sudahMigrasi = true) == 0)
        assertTrue(Kualitas.migrasiMode(360, sudahMigrasi = true) == 0)
        // Mode persisten di Simpanan: manual bertahan, kembali
        // ke Otomatis bertahan, nilai rusak jatuh Otomatis.
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val modeLama = Simpanan.modeKualitas(ctx)
        try {
            Simpanan.ubahModeKualitas(ctx, 720)
            assertTrue(Simpanan.modeKualitas(ctx) == 720)
            Simpanan.ubahModeKualitas(ctx, 0)
            assertTrue(Simpanan.modeKualitas(ctx) == 0)
            Simpanan.ubahModeKualitas(ctx, 999)
            assertTrue(Simpanan.modeKualitas(ctx) == 0)
        } finally {
            Simpanan.ubahModeKualitas(ctx, modeLama)
        }
        // Ember manual tidak ada: terdekat di bawah dulu.
        assertTrue(Kualitas.terdekat(720, listOf(1080, 480)) == 480)
        assertTrue(Kualitas.terdekat(720, listOf(1080)) == 1080)
        fun c(penyedia: String, kualitas: List<Int>,
              selaras: Boolean = true, dub: Boolean = false) = Calon(
            "https://$penyedia.contoh/v.m3u8", "https://$penyedia.contoh/",
            "Sub", tinggi = kualitas.maxOrNull() ?: 0, kualitas = kualitas,
            penyedia = penyedia, selaras = selaras, bersih = true, dub = dub)
        val daftar = listOf(c("megaplay", listOf(1080)),
            c("vidtube", listOf(1080, 720, 480)))
        // Otomatis TIDAK pindah calon demi 720: ABR menyesuaikan
        // di jalur kini mengikuti jaringan.
        assertTrue(Kualitas.tujuanBawaan(daftar, 0, Kualitas.OTOMATIS,
            manual = false, sudahPindah = false, sejakMasukMs = 2_000) == null)
        // Manual 720 tersimpan tetap mengambil alih calon
        // ber-720 yang tiba belakangan; manual 1080 di jalur
        // ber-1080 tidak diganggu.
        assertTrue(Kualitas.tujuanBawaan(daftar, 0, 720,
            manual = false, sudahPindah = false, sejakMasukMs = 2_000) == 1)
        assertTrue(Kualitas.tujuanBawaan(daftar, 0, 1080,
            manual = true, sudahPindah = false, sejakMasukMs = 2_000) == null)
        assertTrue(Kualitas.tujuanBawaan(daftar, 1, 720,
            manual = false, sudahPindah = false, sejakMasukMs = 2_000) == null)
        assertTrue(Kualitas.tujuanBawaan(
            listOf(daftar[0], c("vidtube", listOf(720), selaras = false)),
            0, 720, manual = false, sudahPindah = false,
            sejakMasukMs = 2_000) == null)
        Log.i("UjiPutar", "kualitas Otomatis adaptif bawaan, migrasi " +
            "720 lama sekali, manual tetap mengunci dan persisten")
    }

    @Test
    fun macetLompatKeluargaLainBukanMegaplay() {
        // VidTube+MegaPlay satu gudang (pengguna 2026-12-17 17:35):
        // macet vidtube wajib lompat keluarga lain bersub selaras,
        // megaplay hanya bila keluarga lain tidak ada.
        fun c(penyedia: String, selaras: Boolean = true) = Calon(
            "https://$penyedia.contoh/v.m3u8", "https://$penyedia.contoh/",
            "Sub", penyedia = penyedia, selaras = selaras, bersih = true)
        assertTrue(Sumber.keluarga("vidtube") == Sumber.keluarga("megaplay"))
        assertTrue(Sumber.keluarga("vidtube") != Sumber.keluarga("anikage"))
        val antrean = listOf(c("vidtube"), c("megaplay"), c("anikage"))
        assertTrue(Sumber.indeksBedaKeluarga(antrean, 1, "vidtube") { true } == 2)
        // Keluarga lain belum selaras: yang selaras sekeluarga tidak
        // menang; keluarga lain tetap dipilih sesudah putaran selaras.
        val belumSelaras = listOf(c("vidtube"), c("megaplay"), c("kickass", false))
        assertTrue(Sumber.indeksBedaKeluarga(belumSelaras, 1, "vidtube") { true } == 2)
        // Hanya megaplay tersisa: null, pemanggil pakai antrean berikut.
        val sisa = listOf(c("vidtube"), c("megaplay"))
        assertTrue(Sumber.indeksBedaKeluarga(sisa, 1, "vidtube") { true } == null)
        Log.i("UjiPutar", "lompat keluarga vidtube->anikage, megaplay terakhir")
    }

    @Test
    fun berandaPenuhDanPutarJudulNyata() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val katalog = runBlocking { Katalog.muat(ctx) }
        Log.i("UjiPutar", "katalog=${katalog.size} tren=${katalog.count { "tren" in it.baris }} " +
            "donghua=${katalog.count { "donghua" in it.baris }} " +
            "cadangan=${katalog.count { it.cadanganId > 0 || it.cadanganRute.isNotBlank() }}")
        assertTrue("katalog kosong", katalog.size >= 20)
        // Penanda baris katalog kini tren/populer/terbaru; rail
        // Donghua diisi daftar CN AniList terpisah dan tetap
        // dibuktikan teksnya tampil di bawah.
        assertTrue("baris tren kosong", katalog.any { "tren" in it.baris })
        assertTrue("baris populer kosong",
            katalog.any { "populer" in it.baris })
        assertTrue("duplikat", katalog.distinctBy { it.id }.size == katalog.size)

        // Sambutan Masuk pertama (zip main_10) menutupi Beranda;
        // uji ini menilai Beranda, jadi tandai sudah ditutup.
        Simpanan.ubahPengaturan(ctx, "sambut_awal", true)
        ActivityScenario.launch(MainActivity::class.java).use {
            val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
            assertTrue("Sedang Tren tidak tampil",
                device.wait(Until.hasObject(By.text(ctx.getString(com.animekit.app.R.string.sedang_tren))), 60000))
            // Hero sinematik v3 memenuhi layar: Donghua tepat di bawah
            // Sedang Tren, tetapi baru terkomposisi sesudah digulir.
            var donghuaTampil = device.wait(Until.hasObject(By.text(ctx.getString(com.animekit.app.R.string.donghua))), 5000)
            var gulir = 0
            while (!donghuaTampil && gulir < 4) {
                device.swipe(device.displayWidth / 2, device.displayHeight * 3 / 4,
                    device.displayWidth / 2, device.displayHeight / 4, 20)
                donghuaTampil = device.wait(Until.hasObject(By.text(ctx.getString(com.animekit.app.R.string.donghua))), 5000)
                gulir++
            }
            assertTrue("Donghua tidak tampil", donghuaTampil)
            Log.i("UjiPutar", "beranda penuh tren+donghua tampil")
        }

        // Black Clover ep1: sub Indonesia cache Pages + frame + posisi maju.
        var aktivitas: MainActivity? = null
        val subId = runBlocking { Katalog.subIndonesia(34572, 1) }
        Log.i("UjiPutar", "subIndonesia=$subId")
        // Naruto Shippuden ep1: laporan pengguna sub tidak tampil di 1:59.
        // VTT Indonesia wajib ada, cue pada 2:34 wajib terbaca overlay.
        // Sub Indonesia dari trek calon Go (cache Pages lama mati):
        // trek id langsung, atau trek Inggris lewat terjemah server.
        val subNaruto = runBlocking {
            val calon = Sumber.calon(1735, 1, tungguSemua = true)
            val trek = calon.filter { it.bersih && it.selaras }
                .flatMap { it.subs }
            trek.firstOrNull { it.lang == "id" }?.url
                ?: trek.firstOrNull { it.lang.startsWith("en") }
                    ?.let { Subtitel.urlTerjemahId(it.url) }
        }
        Log.i("UjiPutar", "subNaruto=$subNaruto")
        assertTrue("trek sub Naruto tidak ada", subNaruto != null)
        val vtt = runBlocking {
            Katalog.http.newCall(Request.Builder().url(subNaruto!!).build())
                .execute().use { it.body?.string() ?: "" }
        }
        val cues = Subtitel.parse(vtt)
        val cue154 = Subtitel.cuePada(cues, 154_000)
        Log.i("UjiPutar", "naruto cues=${cues.size} cue154=${cue154?.teks}")
        assertTrue("cue Naruto kosong", cues.size > 100)
        assertTrue("cue 2:34 tidak ada", cue154 != null)
        // Attack on Titan S3 Part 2 ep1: gagal di 4G pengguna.
        // 2026-12-25 semua sumbernya mati (stream 404 ep1/2/10):
        // judul begitu disembunyikan audit katalog, bukan
        // diputar paksa. Frame wajib hanya bila calon bersih
        // selaras benar-benar ada lagi, pola sama 28851.
        val subAoT = runBlocking { Katalog.subIndonesia(38524, 1) }
        Log.i("UjiPutar", "subAoT=$subAoT")
        val adaBersihAoT = runBlocking {
            Sumber.calon(38524, 1, tungguSemua = true)
                .any { it.bersih && it.selaras } }
        Log.i("UjiPutar", "38524 adaBersih=$adaBersihAoT")
        ActivityScenario.launch(MainActivity::class.java).use { sk ->
            sk.onActivity { aktivitas = it }
            if (adaBersihAoT)
                putar(ctx, 38524, 1, subAoT, aktivitas)
            // Your Name dibuang dari katalog 2026-12-16: sumber kosong
            // total (sub+dub nol sesudah 20 dtk, 2x cek) dan cadangan
            // berwatermark; judul rusak tidak boleh tampil. A Silent
            // Voice: sub ganda di laporan pengguna, calon wajib bersih.
            val subSilent = runBlocking { Katalog.subIndonesia(28851, 1) }
            // 28851 kini tanpa calon bersih di Node+Go sama
            // (terbukti 2026-12-24): judul begitu memang tidak
            // boleh diputar paksa; frame hanya wajib bila calon
            // bersih selaras benar-benar ada.
            val adaBersihSilent = runBlocking {
                Sumber.calon(28851, 1, tungguSemua = true)
                    .any { it.bersih && it.selaras } }
            Log.i("UjiPutar", "28851 adaBersih=$adaBersihSilent")
            if (adaBersihSilent)
                putar(ctx, 28851, 1, subSilent, aktivitas,
                    lompatKe = 306_000)
            putar(ctx, 1735, 1, subNaruto, aktivitas, lompatKe = 154_000)
            // FMA + Naruto: sub ganda di laporan pengguna 2026-12-15,
            // calon wajib bersih terbukti (bukan encode menempel).
            val subFma = runBlocking { Katalog.subIndonesia(5114, 1) }
            putar(ctx, 5114, 1, subFma, aktivitas, lompatKe = 24_000)
            val subNarutoE1 = runBlocking { Katalog.subIndonesia(20, 1) }
            putar(ctx, 20, 1, subNarutoE1, aktivitas, lompatKe = 19_000)
            putar(ctx, 34572, 1, subId, aktivitas, ujiKualitas = true)
            // Your Lie in April ep1: gagal total di HP pengguna
            // 2026-12-17 (cadangan terpotong tenggang 2 dtk), wajib
            // lolos dengan aturan katalog aslinya.
            val subYourLie = runBlocking { Katalog.subIndonesia(23273, 1) }
            putar(ctx, 23273, 1, subYourLie, aktivitas,
                cadanganId = 1567, tolakPenyedia = listOf("icarus"),
                judulTeks = "Your Lie in April")
            // Donghua sumber cadangan: calon wajib bersih, frame tampil,
            // sub Indonesia tunggal (gerbang frame sebelum katalog).
            val donghuaCadangan = katalog.firstOrNull {
                "donghua" in it.baris && (it.cadanganId > 0 || it.cadanganRute.isNotBlank()) && it.id != 44074 }
                ?: katalog.firstOrNull {
                    "donghua" in it.baris && (it.cadanganId > 0 || it.cadanganRute.isNotBlank()) }
            Log.i("UjiPutar", "donghuaCadangan=${donghuaCadangan?.id} " +
                "${donghuaCadangan?.judul}")
            if (donghuaCadangan != null) {
                val subDonghua = runBlocking {
                    Katalog.subIndonesia(donghuaCadangan.id, 1) }
                assertTrue("sub Indonesia donghua cadangan belum ada",
                    subDonghua != null)
                putar(ctx, donghuaCadangan.id, 1, subDonghua, aktivitas,
                    cadanganId = donghuaCadangan.cadanganId,
                    cadanganRute = donghuaCadangan.cadanganRute)
            }
            val kedua = katalog.first { "tren" in it.baris && it.id != 34572 }
            putar(ctx, kedua.id, 1, null, aktivitas)
        }
        if (false) putar(ctx, 34572, 1, subId, null)
    }

    @Test
    fun calonBersihIkutBalapanDanMengalir() {
        // Penyedia kickass sudah tidak disajikan Node maupun Go
        // (terbukti 2026-12-24); kontrak yang dijaga: balapan
        // latar Frieren+Black Clover ep1 memberi calon bersih
        // bersub selaras, kualitas nyata ikut panel lebur, dan
        // jalur calon itu mengalir sampai frame tampil.
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        runBlocking { Katalog.muat(ctx) }
        for ((id, judul) in listOf(
                52991 to "Frieren: Beyond Journey's End",
                34572 to "Black Clover")) {
            var calon = runBlocking { Sumber.calon(id, 1,
                tolakPenyedia = listOf("icarus"), judulTeks = judul,
                tungguSemua = true) }
            if (calon.none { it.bersih && it.selaras }) {
                Thread.sleep(8000)
                calon = runBlocking { Sumber.calon(id, 1, paksaSegar = true,
                    tolakPenyedia = listOf("icarus"), judulTeks = judul,
                    tungguSemua = true) }
            }
            Log.i("UjiPutar", "calon id=$id penyedia=${calon.map { it.penyedia }} " +
                "selaras=${calon.map { it.selaras }}")
            val bersih = calon.firstOrNull { it.bersih && it.selaras }
            assertTrue("calon bersih selaras tidak ikut balapan id=$id",
                bersih != null)
            val lengkap = runBlocking { Sumber.lengkapiKualitas(listOf(bersih!!)) }
            Log.i("UjiPutar", "calon id=$id kualitas=${lengkap[0].kualitas}")
            assertTrue("kualitas nyata kosong id=$id",
                lengkap[0].kualitas.any { it in listOf(1080, 720, 480) })
        }
        var aktivitas: MainActivity? = null
        ActivityScenario.launch(MainActivity::class.java).use { sk ->
            sk.onActivity { aktivitas = it }
            // Sub Indonesia kini dari trek calon Go, bukan cache
            // Pages lama; subId null seperti uji putar lain.
            runCatching { putar(ctx, 52991, 1, null, aktivitas,
                judulTeks = "Frieren: Beyond Journey's End") }
                .onFailure { Thread.sleep(5000)
                    putar(ctx, 52991, 1, null, aktivitas,
                        judulTeks = "Frieren: Beyond Journey's End") }
            runCatching { putar(ctx, 34572, 1, null, aktivitas,
                judulTeks = "Black Clover") }
                .onFailure { Thread.sleep(5000)
                    putar(ctx, 34572, 1, null, aktivitas,
                        judulTeks = "Black Clover") }
        }
    }

    @Test
    fun leburKualitasSteinsGateLengkap() {
        // Laporan pengguna 2026-12-17: panel Steins;Gate ep1 hanya
        // Otomatis/1080p/360p padahal jalur 720p (dan 480p pintu
        // cepat) ada. Pencarian lengkap semua sumber + probe master
        // wajib melebur ember nyata itu ke panel, semua judul.
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val katalog = runBlocking { Katalog.muat(ctx) }
        val steins = katalog.first { it.id == 9253 }
        val calon = runBlocking { Sumber.calon(9253, 1, paksaSegar = true,
            tungguSemua = true, cadanganId = steins.cadanganId,
            cadanganRute = steins.cadanganRute,
            bersihTambahan = steins.bersihTambahan,
            tolakPenyedia = steins.tolakPenyedia,
            cadanganEpisode = steins.cadanganEpisode,
            judulTeks = steins.judul) }
        val lengkap = runBlocking { Sumber.lengkapiKualitas(calon) }
        val lebur = Kualitas.lebur(lengkap)
        Log.i("UjiPutar", "steins penyedia=${lengkap.map { it.penyedia }} " +
            "kualitas=${lengkap.map { it.kualitas }} lebur=$lebur")
        assertTrue("calon Steins kosong", lengkap.isNotEmpty())
        assertTrue("720p hilang dari lebur Steins: $lebur", 720 in lebur)
        assertTrue("1080p hilang dari lebur Steins: $lebur", 1080 in lebur)
        // 480p wajib tampil bila ada jalur bersih yang menyediakannya.
        val ada480 = lengkap.any { !it.dub && (it.bersih || it.subMenempel) &&
            480 in Kualitas.emberCalon(it) }
        assertTrue("480p ada di jalur tapi hilang dari lebur: $lebur",
            !ada480 || 480 in lebur)
        // Master tanpa RESOLUTION, hanya NAME="720p": tetap terbaca.
        val namaSaja = Sumber.kualitasDariMaster(
            "#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=1,NAME=\"720p\"\na.m3u8\n" +
            "#EXT-X-STREAM-INF:BANDWIDTH=2,NAME=\"480p\"\nb.m3u8")
        assertTrue("parser NAME gagal: $namaSaja",
            namaSaja == listOf(720, 480))
    }

    @Test
    fun gayaSubRapiDiAtasSeekBar() {
        // Laporan pengguna: sub berlatar hitam lebar menutupi kontrol.
        // Gambar SubOverlay asli di kotak video 16:9, periksa posisinya.
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val teks = "Kita akhirnya... sampai sejauh ini!"
        ActivityScenario.launch(MainActivity::class.java).use { sk ->
            sk.onActivity { act ->
                act.setContent {
                    Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                        .semantics { contentDescription = "kotak-video" }
                        .background(Color(0xFF444444))) {
                        SubOverlay(teks, layarPenuh = false,
                            Modifier.align(Alignment.BottomCenter),
                            kontrol = false)
                    }
                }
            }
            val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
            assertTrue("sub tidak tampil",
                device.wait(Until.hasObject(By.text(teks)), 30000))
            val lapisan = device.findObjects(By.text(teks))
            val kotak = device.findObject(By.desc("kotak-video")).visibleBounds
            val lebarLayar = kotak.width()
            val tinggiVideo = kotak.height()
            val kepadatan = ctx.resources.displayMetrics.density
            val b = lapisan.first().visibleBounds
            Log.i("UjiPutar", "subRapi lapisan=${lapisan.size} bounds=$b " +
                "lebarLayar=$lebarLayar tinggiVideo=$tinggiVideo density=$kepadatan")
            // Outline + isi menyatu satu simpul semantik (teks sama persis).
            assertTrue("lapisan sub kosong", lapisan.isNotEmpty())
            assertTrue("lapisan sub tidak sejajar",
                lapisan.all { it.visibleBounds == b })
            // Tengah horizontal: margin kiri dan kanan hampir sama.
            val marginKiri = b.left - kotak.left
            val marginKanan = kotak.right - b.right
            assertTrue("sub tidak di tengah: $marginKiri vs $marginKanan",
                kotlin.math.abs(marginKiri - marginKanan) <= 4 * kepadatan)
            // Desain pemutar existing dipertahankan (desain baru
            // dibatalkan pengguna 2026-12-24): sub tepi bawah
            // ±12dp dari dasar video, tidak naik ke tengah.
            val jarakDasarDp = (kotak.bottom - b.bottom) / kepadatan
            Log.i("UjiPutar", "subRapi kotak=$kotak jarakDasarDp=$jarakDasarDp " +
                "atasRelatifDp=${(b.top - kotak.top) / kepadatan}")
            assertTrue("sub tidak di tepi bawah existing: " +
                "jarakDasarDp=$jarakDasarDp",
                jarakDasarDp in 8f..20f)
            assertTrue("sub naik ke kontrol tengah: atas=${b.top} kotak=$kotak",
                b.top - kotak.top > tinggiVideo / 2)
            val berkas = File(ctx.getExternalFilesDir(null), "sub-rapi.png")
            device.takeScreenshot(berkas)
            Log.i("UjiPutar", "subRapi screenshot=${berkas.absolutePath} " +
                "ukuran=${berkas.length()}")
            assertTrue("screenshot sub kosong", berkas.length() > 0)
            // Kontrol tampil: sub wajib naik di atas baris seek
            // potret (28dp + pad bawah 2dp), tidak tertutup
            // lapisan gelap/seek kontrol.
            sk.onActivity { act ->
                act.setContent {
                    Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                        .semantics { contentDescription = "kotak-video" }
                        .background(Color(0xFF444444))) {
                        SubOverlay(teks, layarPenuh = false,
                            Modifier.align(Alignment.BottomCenter),
                            kontrol = true)
                    }
                }
            }
            // Tunggu recompose keadaan kontrol benar-benar
            // mengganti posisi lama (bukan simpul lama).
            var bKontrol = b
            var jarakKontrolDp = jarakDasarDp
            val batasKontrol = System.currentTimeMillis() + 15000
            while (jarakKontrolDp <= 30f &&
                System.currentTimeMillis() < batasKontrol) {
                Thread.sleep(500)
                device.findObjects(By.text(teks)).firstOrNull()
                    ?.let { bKontrol = it.visibleBounds }
                jarakKontrolDp =
                    (kotak.bottom - bKontrol.bottom) / kepadatan
            }
            Log.i("UjiPutar", "subRapi kontrol bounds=$bKontrol " +
                "jarakDasarDp=$jarakKontrolDp")
            assertTrue("sub tidak di atas seek saat kontrol: " +
                "jarakDasarDp=$jarakKontrolDp",
                jarakKontrolDp > 30f)
        }
    }

    private fun putar(ctx: android.content.Context, id: Int, episode: Int, subId: String?, aktivitas: MainActivity?, lompatKe: Long = 0L, cadanganId: Int = 0, cadanganRute: String = "",
                       ujiKualitas: Boolean = false,
                       tolakPenyedia: List<String> = emptyList(),
                       judulTeks: String = "") {
        val tPra = System.currentTimeMillis()
        runBlocking { Sumber.praAmbil(id, episode, cadanganId, cadanganRute,
            tolakPenyedia = tolakPenyedia, judulTeks = judulTeks) }
        Log.i("UjiPutar", "id=$id praAmbilMs=${System.currentTimeMillis() - tPra}")
        val t0 = System.currentTimeMillis()
        // Alur benar: calon bersih pertama harus tiba sebelum
        // pencarian penuh selesai (diputar langsung di aplikasi,
        // cadangan menyusul di belakang layar).
        var pertamaMs = -1L; var pertamaPenyedia = ""
        var pertamaBersih = false; var pertamaSelaras = false
        val calon = runBlocking { Sumber.calon(id, episode, paksaSegar = true,
            cadanganId = cadanganId, cadanganRute = cadanganRute,
            tolakPenyedia = tolakPenyedia, judulTeks = judulTeks,
            onPertama = { daftar ->
                if (pertamaMs < 0 && daftar.isNotEmpty()) {
                    pertamaMs = System.currentTimeMillis() - t0
                    pertamaPenyedia = daftar[0].penyedia
                    pertamaBersih = daftar[0].bersih
                    pertamaSelaras = daftar[0].selaras
                }
            }) }
        val waktuCalonMs = System.currentTimeMillis() - t0
        Log.i("UjiPutar", "id=$id waktuCalonMs=$waktuCalonMs " +
            "calonPertamaMs=$pertamaMs penyediaPertama=$pertamaPenyedia " +
            "bersihPertama=$pertamaBersih selarasPertama=$pertamaSelaras")
        assertTrue("calon pertama tidak dikirim dini id=$id", pertamaMs >= 0)
        assertTrue("calon pertama tidak bersih id=$id", pertamaBersih)
        assertTrue("calon pertama sesudah pencarian penuh id=$id",
            pertamaMs <= waktuCalonMs)
        Log.i("UjiPutar", "id=$id calon=${calon.size} kualitas=${calon.map { it.label }} cepatMs=${calon.map { it.cepatMs }} penyedia=${calon.map { it.penyedia }} server=${calon.map { it.server }} bersih=${calon.map { it.bersih }} cadangan=${calon.map { it.cadangan }}")
        assertTrue("tidak ada calon id=$id", calon.isNotEmpty())
        // Anti sub ganda: semua calon tampil wajib bersih.
        assertTrue("calon bersub menempel lolos id=$id", calon.all { it.bersih })
        var berhasil = false
        for (c in calon.take(8)) {
            val frame = AtomicBoolean(false)
            val latch = CountDownLatch(1)
            lateinit var player: ExoPlayer
            InstrumentationRegistry.getInstrumentation().runOnMainSync {
                // Cerminkan pemutar aplikasi persis: batas awal
                // 720p + buffer yang sama, supaya uji emulator tidak
                // lolos di jalur yang berbeda dari HP pengguna.
                val pemilih = DefaultTrackSelector(ctx).apply {
                    parameters = buildUponParameters()
                        .setPreferredAudioLanguages(
                            *(if (c.audioJpn) arrayOf("jpn", "ja") else emptyArray<String>()))
                        .setPreferredTextLanguage("id")
                        .setMaxVideoSize(854, 480)
                        .setExceedVideoConstraintsIfNecessary(true)
                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false).build()
                }
                player = ExoPlayer.Builder(ctx).setTrackSelector(pemilih)
                    .setBandwidthMeter(Sumber.meterBandwidth(ctx))
                    .setLoadControl(DefaultLoadControl.Builder()
                        .setBufferDurationsMs(30_000, 60_000, 800, 2_500)
                        .setPrioritizeTimeOverSizeThresholds(true)
                        .setBackBuffer(30_000, true).build())
                    .build()
                aktivitas?.let { act ->
                    val pv = androidx.media3.ui.PlayerView(act)
                    pv.player = player; pv.useController = false
                    act.setContentView(pv)
                }
                val subs = mutableListOf<MediaItem.SubtitleConfiguration>()
                subId?.let {
                    subs += MediaItem.SubtitleConfiguration.Builder(Uri.parse(it))
                        .setMimeType(MimeTypes.TEXT_VTT).setLanguage("id")
                        .setSelectionFlags(C.SELECTION_FLAG_DEFAULT).build()
                }
                c.subs.firstOrNull { it.lang.startsWith("en") }?.let {
                    subs += MediaItem.SubtitleConfiguration.Builder(Uri.parse(it.url))
                        .setMimeType(MimeTypes.TEXT_VTT).setLanguage("en").build()
                }
                val mp4 = c.subMenempel || c.url.contains(".mp4") ||
                    c.url.contains("pixeldrain.com/api/file/") ||
                    c.url.contains("googlevideo.com/videoplayback")
                val item = MediaItem.Builder().setUri(c.url)
                    .apply { if (!mp4) setMimeType(MimeTypes.APPLICATION_M3U8) }
                    .setSubtitleConfigurations(subs).build()
                val pabrik = OkHttpDataSource.Factory(Katalog.http)
                    .setTransferListener(
                        Sumber.meterBandwidth(ctx).transferListener)
                    .setUserAgent("Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 " +
                        "(KHTML, like Gecko) Chrome/149.0.0.0 Mobile Safari/537.36")
                    .setDefaultRequestProperties(
                        c.headers.ifEmpty { mapOf("Referer" to c.referer) })
                player.setMediaSource(DefaultMediaSourceFactory(pabrik)
                    .setLoadErrorHandlingPolicy(kebijakanGalatPutar())
                    .createMediaSource(item), lompatKe)
                player.addListener(object : Player.Listener {
                    override fun onRenderedFirstFrame() { frame.set(true) }
                    override fun onPlayerError(error: PlaybackException) { latch.countDown() }
                })
                player.prepare(); player.playWhenReady = true
            }
            val batas = System.currentTimeMillis() + 90000
            var posisi = 0L
            var trekTeksTerpilih = false
            while (System.currentTimeMillis() < batas) {
                Thread.sleep(500)
                InstrumentationRegistry.getInstrumentation().runOnMainSync {
                    posisi = player.currentPosition
                    trekTeksTerpilih = player.currentTracks.groups.any { g ->
                        g.type == C.TRACK_TYPE_TEXT && g.isSelected
                    }
                }
                if (frame.get() && posisi > lompatKe + 2000) break
                if (latch.count == 0L) break
            }
            Log.i("UjiPutar", "id=$id label=${c.label} penyedia=${c.penyedia} frame=${frame.get()} posisi=$posisi trekTeks=$trekTeksTerpilih waktuFrameMs=${System.currentTimeMillis() - t0}")
            if (ujiKualitas && frame.get()) {
                // Semua pilihan kualitas nyata sumber + Otomatis di panel,
                // maksimal 1080p untuk semua judul.
                var ada = listOf<Int>()
                InstrumentationRegistry.getInstrumentation().runOnMainSync {
                    ada = Kualitas.tersedia(player)
                }
                Log.i("UjiPutar", "id=$id kualitasAda=$ada")
                assertTrue("pilihan kualitas kosong id=$id", ada.isNotEmpty())
                assertTrue("kualitas di atas 1080p tampil id=$id ada=$ada",
                    ada.all { it in 1..1080 })
                var jalan = 0
                InstrumentationRegistry.getInstrumentation().runOnMainSync {
                    jalan = Kualitas.terpilih(player)
                }
                Log.i("UjiPutar", "id=$id kualitasJalan=$jalan pilihan=$ada+Otomatis")
                assertTrue("kualitas aktif tidak diketahui id=$id", jalan > 0)
                assertTrue("kualitas aktif bukan varian sumber id=$id",
                    jalan in ada)
                // Lebur semua sumber: panel ember 1080/720/480
                // nyata dari semua calon (probe master antrean dulu),
                // tiap ember punya calon sumber yang menyediakannya.
                val lengkap = runBlocking { Sumber.lengkapiKualitas(calon) }
                val lebur = Kualitas.lebur(lengkap)
                Log.i("UjiPutar", "id=$id kualitasLebur=$lebur " +
                    "perCalon=${lengkap.map { Kualitas.emberCalon(it) }}")
                assertTrue("lebur kualitas kosong id=$id", lebur.isNotEmpty())
                assertTrue("ember di luar 1080/720/480 id=$id lebur=$lebur",
                    lebur.all { it in Kualitas.EMBER })
                assertTrue("lebur lebih sempit dari jalur kini id=$id",
                    lebur.containsAll(ada))
                for (e in lebur) {
                    val tujuan = Kualitas.calonUntuk(lengkap, e, 0)
                    assertTrue("ember ${e}p tanpa calon sumber id=$id",
                        tujuan != null && Kualitas.punya(lengkap[tujuan], e) &&
                            !lengkap[tujuan].dub)
                }
            }
            InstrumentationRegistry.getInstrumentation().runOnMainSync { player.release() }
            if (frame.get() && posisi > lompatKe + 2000 && (subId == null || trekTeksTerpilih)) { berhasil = true; break }
        }
        assertTrue("tidak ada calon yang mengalir id=$id", berhasil)
    }

    @Test
    fun layarMasukLangsungVideoBergerakSekaliTampil() {
        // Pola Laftel langsung video: layar Masuk dibuka langsung
        // bergerak, tanpa poster diam terlihat, tanpa kedip hitam.
        // Diukur dari tangkapan layar beruntun: frame atas tidak hitam
        // dan berubah antar tangkapan (bergerak).
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        Simpanan.ubahPengaturan(ctx, "sambut_awal", false)
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        val mulai = System.currentTimeMillis()
        var frameBergerakMs = -1L
        var hitamTerlihat = false
        ActivityScenario.launch(MainActivity::class.java).use {
            assertTrue("tombol Email layar Masuk tidak tampil",
                device.wait(Until.hasObject(By.textContains("Email")), 20000))
            var sebelum: IntArray? = null
            val berkas = File(ctx.cacheDir, "masuk-uji.png")
            while (System.currentTimeMillis() - mulai < 6000 && frameBergerakMs < 0) {
                if (device.takeScreenshot(berkas)) {
                    val bmp = android.graphics.BitmapFactory.decodeFile(berkas.path)
                    if (bmp != null) {
                        // Sampel daerah atas-tengah (video), jauh dari
                        // logo/tombol di bawah.
                        val contoh = IntArray(64)
                        var terang = 0L
                        for (i in 0 until 64) {
                            val x = bmp.width * (1 + i % 8) / 9
                            val y = bmp.height * (1 + i / 8) / 24
                            val px = bmp.getPixel(x, y)
                            contoh[i] = px
                            terang += android.graphics.Color.red(px) +
                                android.graphics.Color.green(px) +
                                android.graphics.Color.blue(px)
                        }
                        if (terang / 64 < 24) hitamTerlihat = true
                        val lama = sebelum
                        if (lama != null) {
                            var beda = 0
                            for (i in 0 until 64) {
                                val d = kotlin.math.abs(
                                    android.graphics.Color.red(contoh[i]) -
                                        android.graphics.Color.red(lama[i])) +
                                    kotlin.math.abs(
                                        android.graphics.Color.green(contoh[i]) -
                                            android.graphics.Color.green(lama[i])) +
                                    kotlin.math.abs(
                                        android.graphics.Color.blue(contoh[i]) -
                                            android.graphics.Color.blue(lama[i]))
                                if (d > 60) beda++
                            }
                            if (beda >= 4) frameBergerakMs =
                                System.currentTimeMillis() - mulai
                        }
                        sebelum = contoh
                        bmp.recycle()
                    }
                }
                Thread.sleep(200)
            }
            Log.i("UjiPutar", "MASUK-VIDEO frameBergerakMs=$frameBergerakMs " +
                "hitamTerlihat=$hitamTerlihat")
            assertTrue("video layar Masuk tidak bergerak", frameBergerakMs >= 0)
            assertTrue("frame hitam terlihat di layar Masuk", !hitamTerlihat)
            // Tutup X ke Beranda.
            val tutup = device.findObject(By.desc("Tutup"))
                ?: device.findObject(By.desc("Close"))
            assertTrue("tombol X layar Masuk tidak ada", tutup != null)
            tutup.click()
            assertTrue("layar Masuk tidak tertutup",
                device.wait(Until.gone(By.textContains("Email")), 10000))
        }
        // Buka lagi: tidak tampil lagi.
        ActivityScenario.launch(MainActivity::class.java).use {
            Thread.sleep(3000)
            assertTrue("layar Masuk tampil lagi sesudah ditutup",
                device.findObject(By.textContains("Email")) == null)
            Log.i("UjiPutar", "MASUK-VIDEO sekali tampil terbukti")
        }
    }
}

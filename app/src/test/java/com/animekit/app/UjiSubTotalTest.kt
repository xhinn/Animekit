package com.animekit.app

import com.animekit.app.pemutar.CueSub
import com.animekit.app.pemutar.Subtitel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regresi sub tidak tampil total: antrean habis tidak boleh
 * kosong seumur layar, kunci muat stabil saat daftar calon
 * berubah, jalur langsung ASS samaran + header Origin,
 * terjemah batch, overlay di atas seek, dan 200 cue kosong
 * adalah kegagalan.
 */
class UjiSubTotalTest {

    @Test
    fun cobaLagiBerkalaSampaiSukses() = runBlocking {
        val jeda = mutableListOf<Long>()
        var percobaan = 0
        val hasil = Subtitel.ulangiSampaiAda(10, coba = {
            percobaan++
            // Dua putaran pertama semua calon 502 (86 Part 2
            // ep1), putaran ketiga cache hangat: cue ada.
            if (percobaan < 3) null
            else listOf(CueSub(1_000, 2_000, "Halo"))
        }, tidur = { jeda += it })
        assertEquals(3, percobaan)
        assertEquals(listOf(15_000L, 30_000L), jeda)
        assertEquals("Halo", hasil?.first()?.teks)
        assertEquals(60_000L, Subtitel.jedaCobaLagiMs(2))
        assertEquals(60_000L, Subtitel.jedaCobaLagiMs(9))
    }

    @Test
    fun kunciMuatSamaSaatDaftarCalonBerubah() {
        // URL utama sama: probe kualitas / sumber lengkap
        // menyusul mengubah daftar calon, kunci tidak berubah,
        // muat sub yang jalan tidak dibatalkan.
        val sebelum = Subtitel.kunciMuat(
            "id", "https://utama.contoh/api/sub-terjemah?u=a",
            menempel = false, offline = false)
        val sesudah = Subtitel.kunciMuat(
            "id", "https://utama.contoh/api/sub-terjemah?u=a",
            menempel = false, offline = false)
        assertEquals(sebelum, sesudah)
        // Pilihan/URL/menempel berubah: kunci wajib berubah.
        assertTrue(sebelum != Subtitel.kunciMuat(
            "en", "https://utama.contoh/api/sub-terjemah?u=a",
            menempel = false, offline = false))
        assertTrue(sebelum != Subtitel.kunciMuat(
            "id", "https://utama.contoh/api/sub-terjemah?u=b",
            menempel = false, offline = false))
        assertTrue(sebelum != Subtitel.kunciMuat(
            "id", "https://utama.contoh/api/sub-terjemah?u=a",
            menempel = true, offline = false))
    }

    @Test
    fun parseSemuaAssSamaranDanVttNoteCueKosongGagal() {
        val ass = """
            [Script Info]
            Title: uji
            [Events]
            Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
            Dialogue: 0,0:01:02.50,0:01:04.00,Default,,0,0,0,,{\pos(1,2)}Halo\Ndunia
            Dialogue: 0,0:01:05.00,0:01:06.25,Default,,0,0,0,,Baris, dengan koma
        """.trimIndent()
        val cues = Subtitel.parseSemua(ass)
        assertEquals(2, cues.size)
        assertEquals(62_500L, cues[0].mulaiMs)
        assertEquals("Halo\ndunia", cues[0].teks)
        assertEquals("Baris, dengan koma", cues[1].teks)
        assertTrue(Subtitel.hasilLayak(200, cues))

        // 200 NOTE saja = cue 0 = gagal, lanjut calon berikut.
        val note = "WEBVTT\n\nNOTE belum ada cue\n"
        assertTrue(Subtitel.parseSemua(note).isEmpty())
        assertFalse(Subtitel.hasilLayak(
            200, Subtitel.parseSemua(note)))
        assertFalse(Subtitel.hasilLayak(502, cues))
        // Pembanding sehat: VTT berisi cue layak.
        val vtt = "WEBVTT\n\n00:00:01.000 --> 00:00:02.000\nHalo\n"
        assertTrue(Subtitel.hasilLayak(
            200, Subtitel.parseSemua(vtt)))
    }

    @Test
    fun cueGandaDibuangDanSebagianDigabungUrut() {
        // Tanda ASS berulang + cue tidak urut (Onegai AiPri):
        // satu cue tampil, gabungan awal+sisa urut waktu.
        val vtt = "WEBVTT\n\n00:03:44.010 --> 00:03:48.980\nJudul\n\n" +
            "00:03:44.010 --> 00:03:48.980\nJudul\n\n" +
            "00:00:01.000 --> 00:00:02.000\nHalo\n"
        assertEquals(listOf("Halo", "Judul"),
            Subtitel.parse(vtt).map { it.teks })
        val gabung = Subtitel.gabungCue(
            listOf(CueSub(0, 1_000, "Awal")),
            listOf(CueSub(0, 1_000, "Awal"),
                CueSub(400_000, 401_000, "Sisa")))
        assertEquals(listOf("Awal", "Sisa"), gabung.map { it.teks })
    }

    @Test
    fun headerLangsungMenambahOriginSah() {
        val dariReferer = Subtitel.headerLangsung(
            emptyMap(), "https://gudang.contoh/putar/123?x=1")
        assertEquals("https://gudang.contoh/putar/123?x=1",
            dariReferer["Referer"])
        assertEquals("https://gudang.contoh",
            dariReferer["Origin"])
        // Header pemilik apa adanya, Origin lama tidak ditimpa.
        val pemilik = Subtitel.headerLangsung(
            mapOf("Referer" to "https://a.contoh/",
                "Origin" to "https://a.contoh"),
            "https://lain.contoh/")
        assertEquals("https://a.contoh", pemilik["Origin"])
        assertEquals("https://gudang.contoh:8443",
            Subtitel.originDari("https://gudang.contoh:8443/a"))
        assertNull(Subtitel.originDari("bukan-url"))
    }

    @Test
    fun posisiSubTetapDiBawah() {
        // Sub menempel dekat tepi bawah video.
        assertEquals(10, Subtitel.jarakBawahDp(layarPenuh = false))
        assertEquals(24, Subtitel.jarakBawahDp(layarPenuh = true))
    }

    @Test
    fun terjemahBatchMenjagaWaktuDanAmbangSeparuh() {
        val cues = (0 until 90).map {
            CueSub(it * 1_000L, it * 1_000L + 500, "Line $it")
        }
        val batch = Subtitel.potongBatch(cues)
        assertEquals(listOf(40, 40, 10), batch.map { it.size })

        val gabung = Subtitel.gabungTerjemah(
            cues.take(4), listOf("Satu", null, "Tiga", ""))
        assertEquals(listOf("Satu", "Line 1", "Tiga", "Line 3"),
            gabung?.map { it.teks })
        assertEquals(cues.take(4).map { it.mulaiMs },
            gabung?.map { it.mulaiMs })
        // Di bawah separuh terisi: batch gagal, bukan dipasang.
        assertNull(Subtitel.gabungTerjemah(
            cues.take(4), listOf("Satu", null, null, null)))
        assertNull(Subtitel.gabungTerjemah(emptyList(), emptyList()))
    }

    @Test
    fun titikAkhirDibuangSemuaJalur() {
        // Indonesia asli (kasus Even the Student Council ep1).
        assertEquals("tolong lebih santun, dong",
            Subtitel.rapiTeks("tolong lebih santun, dong."))
        assertEquals("Siapa?", Subtitel.rapiTeks("Siapa?"))
        assertEquals("Tunggu...", Subtitel.rapiTeks("Tunggu..."))
        assertEquals("Dia Monkey D. Luffy",
            Subtitel.rapiTeks("Dia Monkey D. Luffy."))
        assertEquals("Cup F", Subtitel.rapiTeks("Cup F."))
        assertEquals("Bersinarlah ♪",
            Subtitel.rapiTeks("Bersinarlah. ♪"))
        // Lewat parser VTT dan gabung terjemah (cache lama).
        val cues = Subtitel.parse(
            "WEBVTT\n\n00:00:01.000 --> 00:00:03.000\nAku pergi.\n")
        assertEquals("Aku pergi", cues.single().teks)
        val gabung = Subtitel.gabungTerjemah(
            listOf(CueSub(0, 1_000, "I go."),
                CueSub(1_000, 2_000, "Wait.")),
            listOf("Aku pergi.", null))
        assertEquals(listOf("Aku pergi", "Wait"),
            gabung?.map { it.teks })
    }
}

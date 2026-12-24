package com.animekit.app

import com.animekit.app.data.DaftarPutarHls
import com.animekit.app.data.KebijakanCobaLagi
import com.animekit.app.data.KeputusanLanjut
import com.animekit.app.data.PengendaliSambungan
import com.animekit.app.data.SegmenHls
import com.animekit.app.data.contentRangeCocok
import com.animekit.app.data.keputusanLanjut
import com.animekit.app.data.potongRentangSah
import com.animekit.app.data.sidikDaftarPutar
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Uji deterministik kebijakan adaptif + resume aman. */
class UjiAdaptifUnduhTest {

    @Test fun batasTidakPernahMelewatiTiga() {
        val p = PengendaliSambungan(3)
        repeat(100) { p.catatSukses() }
        assertEquals(3, p.batas)
    }

    @Test fun turunSaat429DanNaikBertahap() {
        val p = PengendaliSambungan(3)
        p.catatGalat(429)
        assertEquals(2, p.batas)
        p.catatGalat(503)
        assertEquals(1, p.batas)
        p.catatGalat(429)
        assertEquals(1, p.batas)
        // 7 sukses belum cukup, sukses ke-8 naik satu tingkat.
        repeat(7) { p.catatSukses() }
        assertEquals(1, p.batas)
        p.catatSukses()
        assertEquals(2, p.batas)
        repeat(8) { p.catatSukses() }
        assertEquals(3, p.batas)
    }

    @Test fun galat5xxTurunSesudahTigaBeruntun() {
        val p = PengendaliSambungan(3)
        p.catatGalat(500); p.catatGalat(null)
        assertEquals(3, p.batas)
        p.catatSukses()
        p.catatGalat(502); p.catatGalat(502)
        assertEquals(3, p.batas)
        p.catatGalat(502)
        assertEquals(2, p.batas)
        // 404 bukan sinyal beban: batas tidak berubah.
        p.catatGalat(404)
        assertEquals(2, p.batas)
    }

    @Test fun jedaRetryAfterDihormatiDanDibatasi() {
        assertEquals(5_000L, KebijakanCobaLagi.jedaMs(429, 0, 5))
        assertEquals(60_000L, KebijakanCobaLagi.jedaMs(503, 0, 3600))
        assertEquals(1_000L, KebijakanCobaLagi.jedaMs(429, 0, null))
        assertEquals(2_000L, KebijakanCobaLagi.jedaMs(500, 1, null))
        assertEquals(4_000L, KebijakanCobaLagi.jedaMs(null, 2, null))
        assertEquals(8_000L, KebijakanCobaLagi.jedaMs(500, 9, null))
        assertEquals(7L, KebijakanCobaLagi.retryAfterDetik(" 7 "))
        assertNull(KebijakanCobaLagi.retryAfterDetik(
            "Wed, 21 Oct 2015 07:28:00 GMT"))
        assertTrue(KebijakanCobaLagi.sementara(429))
        assertTrue(KebijakanCobaLagi.sementara(null))
        assertFalse(KebijakanCobaLagi.sementara(403))
        assertFalse(KebijakanCobaLagi.sementara(404))
        assertFalse(KebijakanCobaLagi.sementara(410))
    }

    @Test fun rentangByteDivalidasiPanjangnya() {
        val isi = ByteArray(1000) { (it % 251).toByte() }
        // 206 persis sepanjang rentang diterima apa adanya.
        assertArrayEquals(isi.copyOfRange(100, 600),
            potongRentangSah(isi.copyOfRange(100, 600), 100L to 500L, 206))
        // 206 kependekan/kepanjangan ditolak, tidak ditulis.
        assertNull(potongRentangSah(ByteArray(499), 100L to 500L, 206))
        assertNull(potongRentangSah(ByteArray(501), 100L to 500L, 206))
        // 200 berkas utuh dipotong sendiri.
        assertArrayEquals(isi.copyOfRange(100, 600),
            potongRentangSah(isi, 100L to 500L, 200))
        // 200 yang tidak memuat ujung rentang ditolak.
        assertNull(potongRentangSah(isi, 600L to 500L, 200))
        assertNull(potongRentangSah(isi, 0L to 500L, 500))
    }

    @Test fun contentRangeHarusPersis() {
        assertTrue(contentRangeCocok(null, 100L to 500L))
        assertTrue(contentRangeCocok("bytes 100-599/1000", 100L to 500L))
        assertTrue(contentRangeCocok("bytes 100-599/*", 100L to 500L))
        assertFalse(contentRangeCocok("bytes 0-499/1000", 100L to 500L))
        assertFalse(contentRangeCocok("bytes 100-600/1000", 100L to 500L))
        assertFalse(contentRangeCocok("sampah", 100L to 500L))
    }

    private fun daftar(durasi: List<Double>, bw: Long = 2_000_000) =
        DaftarPutarHls(segmen = durasi.map {
            SegmenHls("https://gudang.example/seg.ts", it) }) to bw

    @Test fun sidikStabilTetapiPekaSusunan() {
        val (a, bw) = daftar(listOf(6.0, 6.0, 4.5))
        val (b, _) = daftar(listOf(6.0, 6.0, 4.5))
        val (c, _) = daftar(listOf(6.0, 5.0, 4.5))
        assertEquals(sidikDaftarPutar(a, bw), sidikDaftarPutar(b, bw))
        assertNotEquals(sidikDaftarPutar(a, bw), sidikDaftarPutar(c, bw))
        // Bandwidth beda = encode beda, tidak boleh disambung.
        assertNotEquals(sidikDaftarPutar(a, bw),
            sidikDaftarPutar(a, 1_000_000))
    }

    @Test fun lanjutHanyaDenganBuktiLengkap() {
        val sidik = "abc123"
        // Berkas lebih panjang dari catatan (segmen dobel sesudah
        // proses mati) tetap LANJUT: pemanggil memotong ke byte
        // tercatat.
        assertEquals(KeputusanLanjut.LANJUT, keputusanLanjut(
            indeksTersimpan = 10, totalTersimpan = 100, totalBaru = 100,
            panjangBerkas = 1_300_000, byteTersimpan = 1_000_000,
            sidikTersimpan = sidik, sidikBaru = sidik))
        // Total berubah.
        assertEquals(KeputusanLanjut.MULAI_NOL, keputusanLanjut(
            10, 100, 99, 1_000_000, 1_000_000, sidik, sidik))
        // Sidik berubah (encode/penyedia lain, total sama).
        assertEquals(KeputusanLanjut.MULAI_NOL, keputusanLanjut(
            10, 100, 100, 1_000_000, 1_000_000, sidik, "lain"))
        // Item lama tanpa catatan byte/sidik tidak ditebak.
        assertEquals(KeputusanLanjut.MULAI_NOL, keputusanLanjut(
            10, 100, 100, 1_000_000, 0, "", sidik))
        // Berkas lebih pendek dari catatan (terpotong di luar).
        assertEquals(KeputusanLanjut.MULAI_NOL, keputusanLanjut(
            10, 100, 100, 900_000, 1_000_000, sidik, sidik))
        assertEquals(KeputusanLanjut.MULAI_NOL, keputusanLanjut(
            0, 100, 100, 0, 0, sidik, sidik))
    }
}

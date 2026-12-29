package com.animekit.app

import com.animekit.app.data.DebugWaktu
import com.animekit.app.data.PenghitungCacheSegmen
import com.animekit.app.pemutar.ruteSegmenCronet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Rute transport segmen: hanya segmen media http(s) yang layak
 * Cronet. Playlist (termasuk master tanpa akhiran .m3u8),
 * kunci AES, dan berkas sub selalu OkHttp supaya interceptor
 * playlist dan lapisan XOR tidak terlewat.
 */
class UjiTransportSegmenTest {

    @Test
    fun segmenMediaLayakCronet() {
        assertTrue(ruteSegmenCronet(
            "https://host.example/seg-001.ts", ""))
        assertTrue(ruteSegmenCronet(
            "https://host.example/seg-001.jpg?token=abc", ""))
        assertTrue(ruteSegmenCronet(
            "https://host.example/init.mp4", ""))
        assertTrue(ruteSegmenCronet(
            "https://host.example/chunk.m4s", ""))
        assertTrue(ruteSegmenCronet(
            "http://host.example/seg-002.ts", ""))
    }

    @Test
    fun playlistSelaluOkHttp() {
        assertFalse(ruteSegmenCronet(
            "https://host.example/master.m3u8", ""))
        assertFalse(ruteSegmenCronet(
            "https://host.example/720.m3u8?token=abc", ""))
        // Master tanpa akhiran .m3u8: URL calon persis.
        assertFalse(ruteSegmenCronet(
            "https://host.example/putar/abc123",
            "https://host.example/putar/abc123"))
        // Segmen dari master yang sama tetap layak.
        assertTrue(ruteSegmenCronet(
            "https://host.example/putar/seg-001.ts",
            "https://host.example/putar/abc123"))
    }

    @Test
    fun kunciSubDanNonHttpOkHttp() {
        assertFalse(ruteSegmenCronet(
            "https://host.example/kunci.key", ""))
        assertFalse(ruteSegmenCronet(
            "https://host.example/sub.vtt", ""))
        assertFalse(ruteSegmenCronet(
            "file:///data/unduhan/episode.mp4", ""))
        assertFalse(ruteSegmenCronet(
            "content://media/external/video/1", ""))
    }

    @Test
    fun panelDebugHidupDiSemuaBuild() {
        // Aturan pengguna: panel DEBUG hidup tiap APK sampai
        // rilis, termasuk release/perkecil yang dikirim.
        // AKTIF tidak boleh kembali digerbang BuildConfig.DEBUG.
        assertTrue(DebugWaktu.AKTIF)
        assertTrue(DebugWaktu.baris().any {
            it.startsWith("cacheSeg kena=") })
    }

    @Test
    fun penghitungCacheSegmenTidakDobel() {
        val hitung = PenghitungCacheSegmen(maksIngat = 3)
        assertTrue(hitung.catat("seg1@0", kenaCache = true))
        // Range/retry permintaan sama tidak dihitung lagi.
        assertFalse(hitung.catat("seg1@0", kenaCache = true))
        assertTrue(hitung.catat("seg2@0", kenaCache = false))
        assertTrue(hitung.catat("seg1@500000", kenaCache = true))
        assertEquals(2, hitung.kena)
        assertEquals(1, hitung.meleset)
        assertEquals("kena=2 meleset=1 66%", hitung.ringkasan())
    }
}

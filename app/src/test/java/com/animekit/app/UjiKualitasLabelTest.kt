package com.animekit.app

import com.animekit.app.data.Calon
import com.animekit.app.data.Sumber
import com.animekit.app.data.UraiHls
import com.animekit.app.pemutar.Kualitas
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Label kualitas tidak boleh mengarang: panel/unduhan hanya dari
 * varian manifest nyata. Manifest contoh deterministik, label
 * calon sengaja salah.
 */
class UjiKualitasLabelTest {

    private fun master(vararg baris: String): String =
        (listOf("#EXTM3U") + baris).joinToString("\n")

    @Test
    fun manifest2160TidakDitawarkan() {
        val kualitas = Sumber.kualitasDariMaster(master(
            "#EXT-X-STREAM-INF:BANDWIDTH=9000000,RESOLUTION=3840x2160",
            "2160.m3u8",
            "#EXT-X-STREAM-INF:BANDWIDTH=4500000,RESOLUTION=1920x1080",
            "1080.m3u8",
            "#EXT-X-STREAM-INF:BANDWIDTH=2100000,RESOLUTION=1280x720",
            "720.m3u8"))
        assertEquals(listOf(1080, 720), kualitas)
        assertNull(Kualitas.ember(2160, 3840))
    }

    @Test
    fun manifest1080Dan360PanelDuaKualitasNyata() {
        val kualitas = Sumber.kualitasDariMaster(master(
            "#EXT-X-STREAM-INF:BANDWIDTH=4500000,RESOLUTION=1920x1080",
            "1080.m3u8",
            "#EXT-X-STREAM-INF:BANDWIDTH=700000,RESOLUTION=640x360",
            "360.m3u8"))
        assertEquals(listOf(1080, 360), kualitas)
        val calon = Calon(url = "https://contoh.test/m.m3u8",
            referer = "", label = "Sub", tinggi = 720,
            kualitas = kualitas, bersih = true)
        // Label tinggi 720 yang salah tidak menambah ember 720;
        // 360 nyata tampil sebagai kualitas keempat.
        assertEquals(setOf(1080, 360), Kualitas.emberCalon(calon))
        assertEquals(listOf(1080, 360), Kualitas.lebur(listOf(calon)))
    }

    @Test
    fun manifestEmpatKualitasTampilPersis() {
        val kualitas = Sumber.kualitasDariMaster(master(
            "#EXT-X-STREAM-INF:BANDWIDTH=4500000,RESOLUTION=1920x1080",
            "1080.m3u8",
            "#EXT-X-STREAM-INF:BANDWIDTH=2100000,RESOLUTION=1280x720",
            "720.m3u8",
            "#EXT-X-STREAM-INF:BANDWIDTH=1300000,RESOLUTION=854x480",
            "480.m3u8",
            "#EXT-X-STREAM-INF:BANDWIDTH=700000,RESOLUTION=640x360",
            "360.m3u8"))
        assertEquals(listOf(1080, 720, 480, 360), kualitas)
        val calon = Calon(url = "https://contoh.test/m.m3u8",
            referer = "", label = "Sub", tinggi = 720,
            kualitas = kualitas, bersih = true)
        assertEquals(listOf(1080, 720, 480, 360),
            Kualitas.lebur(listOf(calon)))
    }

    @Test
    fun hanya480Berlabel720TidakJadi720() {
        // RESOLUTION menang atas NAME pada varian yang sama.
        val kualitas = Sumber.kualitasDariMaster(master(
            "#EXT-X-STREAM-INF:BANDWIDTH=1300000," +
                "RESOLUTION=854x480,NAME=\"720p\"",
            "a.m3u8",
            "#EXT-X-STREAM-INF:BANDWIDTH=900000," +
                "RESOLUTION=854x480,NAME=\"720p\"",
            "b.m3u8"))
        assertEquals(listOf(480), kualitas)
        val calon = Calon(url = "https://contoh.test/m.m3u8",
            referer = "", label = "Sub", tinggi = 720,
            kualitas = kualitas, bersih = true)
        assertEquals(setOf(480), Kualitas.emberCalon(calon))
        assertEquals(listOf(480), Kualitas.lebur(listOf(calon)))
        // Unduhan: kelas manifest 480 saja, manual 720 tidak ada.
        val daftar = UraiHls.urai(master(
            "#EXT-X-STREAM-INF:BANDWIDTH=1300000," +
                "RESOLUTION=854x480,NAME=\"720p\"",
            "a.m3u8"), "https://contoh.test/m.m3u8")
        assertEquals(480, daftar.varian.single().kelasKualitas)
        assertNull(UraiHls.pilihVarian(daftar.varian, 720))
        assertEquals(480,
            UraiHls.pilihVarian(daftar.varian, 480)?.tinggi)
    }

    @Test
    fun bandwidthSajaTanpaTinggiNetral() {
        val kualitas = Sumber.kualitasDariMaster(master(
            "#EXT-X-STREAM-INF:BANDWIDTH=4500000", "a.m3u8",
            "#EXT-X-STREAM-INF:BANDWIDTH=1300000", "b.m3u8"))
        assertTrue(kualitas.isEmpty())
        val calon = Calon(url = "https://contoh.test/m.m3u8",
            referer = "", label = "Sub", tinggi = 720,
            kualitas = kualitas, bersih = true)
        assertTrue(Kualitas.emberCalon(calon).isEmpty())
        assertTrue(Kualitas.lebur(listOf(calon)).isEmpty())
        val daftar = UraiHls.urai(master(
            "#EXT-X-STREAM-INF:BANDWIDTH=4500000", "a.m3u8"),
            "https://contoh.test/m.m3u8")
        assertEquals(0, daftar.varian.single().kelasKualitas)
        assertNull(UraiHls.pilihVarian(daftar.varian, 1080))
    }

    @Test
    fun namaSajaTanpaResolusiTetapTerbaca() {
        assertEquals(listOf(720, 480), Sumber.kualitasDariMaster(
            master(
                "#EXT-X-STREAM-INF:BANDWIDTH=2100000,NAME=\"720p\"",
                "a.m3u8",
                "#EXT-X-STREAM-INF:BANDWIDTH=1300000,NAME=\"480p\"",
                "b.m3u8")))
        // NAME 2160 tetap tidak ditawarkan.
        assertEquals(listOf(720), Sumber.kualitasDariMaster(master(
            "#EXT-X-STREAM-INF:BANDWIDTH=9000000,NAME=\"2160p\"",
            "a.m3u8",
            "#EXT-X-STREAM-INF:BANDWIDTH=2100000,NAME=\"720p\"",
            "b.m3u8")))
    }

    @Test
    fun iframeDanCropTidakMengarang() {
        // Baris I-frame bukan varian putar; crop lebar efektif
        // kelasnya dari lebar.
        assertEquals(listOf(1080, 720), Sumber.kualitasDariMaster(
            master(
                "#EXT-X-I-FRAME-STREAM-INF:BANDWIDTH=1," +
                    "RESOLUTION=3840x2160,URI=\"i.m3u8\"",
                "#EXT-X-STREAM-INF:BANDWIDTH=4500000," +
                    "RESOLUTION=1920x816",
                "a.m3u8",
                "#EXT-X-STREAM-INF:BANDWIDTH=2100000," +
                    "RESOLUTION=1280x544",
                "b.m3u8")))
    }

    @Test
    fun labelEfektifApaAdanya() {
        assertEquals("Otomatis • 480p",
            Kualitas.labelMode("Otomatis", 0, 480))
        assertEquals("Otomatis", Kualitas.labelMode("Otomatis", 0, 0))
        assertEquals("720p", Kualitas.labelMode("Otomatis", 720, 720))
        // Manual 720 jalan di 480: keduanya tampil, tidak
        // diklaim 720 yang jalan.
        assertEquals("720p • 480p",
            Kualitas.labelMode("Otomatis", 720, 480))
        assertEquals(360, Kualitas.ember(360, 640))
        assertNull(Kualitas.ember(240, 426))
        assertEquals(480, Kualitas.ember(360, 854))
    }
}

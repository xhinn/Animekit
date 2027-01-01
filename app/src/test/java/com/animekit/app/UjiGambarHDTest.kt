package com.animekit.app

import com.animekit.app.data.GambarHD
import com.animekit.app.data.kebijakanJaringan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Poster/banner HD: varian terbesar dulu, alamat bersih
 *  tanpa token kedaluwarsa, cache berversi+ukuran, dan
 *  kebijakan jaringan tidak menurunkan ketajaman. */
class UjiGambarHDTest {

    @Test fun bannerOriginalDidahulukan() {
        val k = GambarHD.kandidat(
            "https://media.kitsu.app/anime/cover_images/3936/large.jpg",
            penuh = true)
        assertEquals(
            "https://media.kitsu.app/anime/cover_images/3936/original.jpg",
            k.first())
        assertEquals(2, k.size)
    }

    @Test fun posterKartuTetapVarianKatalog() {
        // 550x780 sudah melebihi kartu; original PNG +-1 MB
        // tidak diambil untuk kartu.
        val k = GambarHD.kandidat(
            "https://media.kitsu.app/anime/poster_images/3936/large.jpg",
            penuh = false)
        assertEquals(listOf(
            "https://media.kitsu.app/anime/poster_images/3936/large.jpg"), k)
    }

    @Test fun posterPenuhOriginalDidahulukan() {
        val k = GambarHD.kandidat(
            "https://media.kitsu.app/anime/poster_images/3936/large.jpg",
            penuh = true)
        assertEquals(
            "https://media.kitsu.app/anime/poster_images/3936/original.png",
            k.first())
    }

    @Test fun coverAniListExtraLarge() {
        val k = GambarHD.kandidat(
            "https://s4.anilist.co/file/anilistcdn/media/anime/cover/large/bx1-a.jpg",
            penuh = false)
        assertTrue(k.first().contains("/cover/extraLarge/"))
    }

    @Test fun alamatBertandaTanganDibersihkan() {
        val k = GambarHD.kandidat(
            "https://kitsu-production-media.s3.us-west-002.backblazeb2.com" +
                "/anime/50497/poster_image/abc.jpg?X-Amz-Expires=900&X-Amz-Signature=x",
            penuh = false)
        assertEquals(listOf(
            "https://media.kitsu.app/anime/50497/poster_image/abc.jpg"), k)
        assertFalse(k.first().contains("?"))
    }

    @Test fun queryHostStabilDibuang() {
        assertEquals(
            "https://media.kitsu.app/anime/1/poster_image/a.jpg",
            GambarHD.bersihkan(
                "https://media.kitsu.app/anime/1/poster_image/a.jpg?token=x"))
    }

    @Test fun kunciCacheBerversiDanUkuran() {
        val kecil = GambarHD.kunciCache("u", 0, 226, 321)
        val besar = GambarHD.kunciCache("u", 0, 343, 487)
        assertTrue(kecil.startsWith(GambarHD.VERSI_CACHE))
        assertFalse(kecil == besar)
    }

    @Test fun hematTidakMenurunkanUkuranGambar() {
        val hemat = kebijakanJaringan(
            wifi = false, terukur = true, dataSaver = false,
            hematBaterai = false, turunKbps = 0)
        val longgar = kebijakanJaringan(
            wifi = true, terukur = false, dataSaver = false,
            hematBaterai = false, turunKbps = 0)
        assertEquals(longgar.lebarPraPoster, hemat.lebarPraPoster)
        assertEquals(longgar.tinggiPraPoster, hemat.tinggiPraPoster)
        assertEquals(longgar.ukuranPraBanner, hemat.ukuranPraBanner)
        assertTrue(hemat.maksPraPoster < longgar.maksPraPoster)
    }

    @Test fun headerBannerLayakMenangPoster() {
        val fanart = "https://artworks.thetvdb.com/banners/v4/series/1/backgrounds/a.jpg"
        val poster = "https://media.kitsu.app/anime/poster_images/1/large.jpg"
        assertEquals(fanart, GambarHD.pilihHeader(poster, fanart))
        // Banner ultra-lebar AniList/Kitsu kalah poster.
        assertEquals(poster, GambarHD.pilihHeader(poster,
            "https://s4.anilist.co/file/anilistcdn/media/anime/banner/1-a.jpg"))
        assertEquals(poster, GambarHD.pilihHeader(poster,
            "https://media.kitsu.app/anime/cover_images/1/large.jpg"))
        assertEquals(poster, GambarHD.pilihHeader(poster, ""))
    }

    @Test fun gambarTerlaluKecilLanjutCadangan() {
        // Huo Wang 225 px di header 900 px dan ubin 374 px.
        assertTrue(GambarHD.terlaluKecil(225, 900))
        assertTrue(GambarHD.terlaluKecil(225, 374))
        assertFalse(GambarHD.terlaluKecil(550, 374))
        assertFalse(GambarHD.terlaluKecil(1280, 900))
        assertFalse(GambarHD.terlaluKecil(225, 0))
    }

    @Test fun ukuranPosterBersamaTetap() {
        // Pola REA Laftel: rail 124x176 dari layar 360,
        // A15 384 -> 132,3x187,7. Jangan membesar diam-diam
        // (tangkapan pengguna 2027-01-01 Sedang Tren).
        val u = com.animekit.app.ui.UkuranPoster
        assertEquals(124, u.LEBAR_RAIL)
        assertEquals(176, u.TINGGI_RAIL)
        assertEquals(124f, u.lebarRailDp(360), 0.01f)
        assertEquals(176f, u.tinggiRailDp(360), 0.01f)
        assertEquals(132.27f, u.lebarRailDp(384), 0.01f)
        assertEquals(187.73f, u.tinggiRailDp(384), 0.01f)
        assertEquals(124f / 176f, u.rasioRail(), 0.0001f)
        // Lanjut Menonton dan poster episode zip 27 tetap.
        assertEquals(196, u.LEBAR_LANJUT)
        assertEquals(110, u.TINGGI_LANJUT)
        assertEquals(136, u.LEBAR_EPISODE)
        assertEquals(77, u.TINGGI_EPISODE)
    }
}

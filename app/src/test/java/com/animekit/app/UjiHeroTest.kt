package com.animekit.app

import com.animekit.app.data.Judul
import com.animekit.app.ui.bolehGeserOtomatisHero
import com.animekit.app.ui.urlDetailStabil
import com.animekit.app.ui.urlHeroStabil
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Hero unggulan tidak berkedip di awal masuk: URL diputuskan
 *  sekali sebelum muat, timer geser hanya sesudah gambar termuat. */
class UjiHeroTest {

    private fun judul(poster: String, banner: String) =
        Judul(id = 1, judul = "Uji", poster = poster, banner = banner)

    @Test fun urlHeroPosterOriginalSejakAwal() {
        val j = judul(
            "https://media.kitsu.app/anime/poster_images/3936/large.jpg",
            "https://media.kitsu.app/anime/cover_images/3936/large.jpg")
        assertEquals(
            "https://media.kitsu.app/anime/poster_images/3936/original.png",
            urlHeroStabil(j))
        // Keputusan sama dipanggil ulang: tidak ada ganti gambar.
        assertEquals(urlHeroStabil(j), urlHeroStabil(j))
    }

    @Test fun urlHeroBannerHanyaBilaPosterKosong() {
        val j = judul("",
            "https://media.kitsu.app/anime/cover_images/3936/large.jpg")
        assertEquals(
            "https://media.kitsu.app/anime/cover_images/3936/original.jpg",
            urlHeroStabil(j))
    }

    @Test fun urlDetailPosterOriginalSejakAwalDanStabil() {
        val j = judul(
            "https://media.kitsu.app/anime/poster_images/3936/large.jpg",
            "https://media.kitsu.app/anime/cover_images/3936/large.jpg")
        assertEquals(
            "https://media.kitsu.app/anime/poster_images/3936/original.png",
            urlDetailStabil(j))
        // Data segar isi sama: keputusan tidak berubah.
        val segar = j.copy()
        assertEquals(urlDetailStabil(j), urlDetailStabil(segar))
        assertEquals(urlDetailStabil(j), urlDetailStabil(j))
    }

    @Test fun urlDetailBannerHanyaBilaPosterKosong() {
        val j = judul("",
            "https://media.kitsu.app/anime/cover_images/3936/large.jpg")
        assertEquals(
            "https://media.kitsu.app/anime/cover_images/3936/original.jpg",
            urlDetailStabil(j))
    }

    @Test fun timerTidakJalanSebelumGambarTermuat() {
        assertFalse(bolehGeserOtomatisHero(10, ditarik = false,
            gambarTermuat = false))
        assertTrue(bolehGeserOtomatisHero(10, ditarik = false,
            gambarTermuat = true))
    }

    @Test fun timerTidakJalanSaatDitarikAtauSatuHalaman() {
        assertFalse(bolehGeserOtomatisHero(10, ditarik = true,
            gambarTermuat = true))
        assertFalse(bolehGeserOtomatisHero(1, ditarik = false,
            gambarTermuat = true))
    }
}

package com.animekit.app

import com.animekit.app.data.Judul
import org.junit.Assert.assertEquals
import org.junit.Test

/** Daftar episode bawah: poster seri yang sama semua
 *  episode dan semua judul. Banner dan cuplikan per
 *  episode tidak dipakai, ubin nomor tidak ada. */
class UjiGambarEpisodeTest {

    @Test
    fun posterSeriSamaSemuaEpisode() {
        val j = Judul(id = 1, judul = "Apa Pun",
            poster = "https://x/poster.jpg",
            posterCadangan = "https://x/poster2.jpg",
            banner = "https://x/banner.jpg",
            gambarEpisode = mapOf(
                1 to "https://x/ep1.jpg",
                2 to "https://x/ep2.jpg"),
            episode = 500, subEpisode = (1..500).toList())
        assertEquals("https://x/poster.jpg", j.posterEpisode())
    }

    @Test
    fun posterKosongPakaiPosterCadanganBukanBanner() {
        val j = Judul(id = 2, judul = "Lain",
            poster = "  ",
            posterCadangan = "https://x/poster2.jpg",
            banner = "https://x/banner.jpg")
        assertEquals("https://x/poster2.jpg", j.posterEpisode())
    }

    @Test
    fun tanpaPosterKosongBukanBanner() {
        val j = Judul(id = 3, judul = "Kosong",
            banner = "https://x/banner.jpg",
            gambarEpisode = mapOf(1 to "https://x/ep1.jpg"))
        assertEquals("", j.posterEpisode())
    }
}

package com.animekit.app

import com.animekit.app.data.Judul
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Kunci regresi 30 Des 2026: tombol Episode Sebelumnya hilang
 * dari pemutar, hanya Episode Berikutnya yang tampil.
 * Sebelumnya DAN Berikutnya wajib selalu berpasangan:
 * di kontrol lanskap pemutar dan bar di bawah pemutar.
 * Jangan hapus/lemahkan uji ini tanpa perintah pengguna.
 */
class UjiTombolEpisodeTest {

    private val judul = Judul(
        id = 7, judul = "Uji Tombol", poster = "p7",
        episode = 5, subEpisode = listOf(1, 2, 3, 4, 5))

    @Test
    fun sebelumDanBerikutBerpasangan() {
        assertNull(judul.episodeSebelum(1))
        assertEquals(2, judul.episodeSesudah(1))
        assertEquals(2, judul.episodeSebelum(3))
        assertEquals(4, judul.episodeSesudah(3))
        assertEquals(4, judul.episodeSebelum(5))
        assertNull(judul.episodeSesudah(5))
    }

    @Test
    fun kabelTombolPemutarTidakHilang() {
        val sumber = cariLayarPutar().readText()
        // Kontrol lanskap: kedua tombol + kedua aksi.
        for (penanda in listOf(
            "adaSebelum", "adaBerikut", "onSebelum", "onBerikut",
            "R.string.episode_sebelumnya",
            "R.string.episode_berikutnya",
            "IkonSebelum", "IkonBerikut",
            "judul.episodeSebelum(episode)",
            "judul.episodeSesudah(episode)",
        )) assertTrue("penanda hilang: $penanda",
            sumber.contains(penanda))
        // Bar bawah pemutar: kedua TombolEpisode.
        assertTrue(sumber.contains("Icons.Filled.SkipPrevious"))
        assertTrue(sumber.contains("Icons.Filled.SkipNext"))
        assertTrue(sumber.contains("onEpisode(sebelum)"))
        assertTrue(sumber.contains("onEpisode(sesudah)"))
    }

    private fun cariLayarPutar(): File {
        var dir: File? = File(System.getProperty("user.dir"))
        while (dir != null) {
            for (calon in listOf(
                File(dir, "src/main/java/com/animekit/app/pemutar/LayarPutar.kt"),
                File(dir, "app/src/main/java/com/animekit/app/pemutar/LayarPutar.kt"),
            )) if (calon.isFile) return calon
            dir = dir.parentFile
        }
        throw AssertionError("LayarPutar.kt tidak ditemukan")
    }
}

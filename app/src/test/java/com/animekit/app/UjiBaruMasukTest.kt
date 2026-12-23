package com.animekit.app

import com.animekit.app.data.EntriBaru
import com.animekit.app.data.GalatUnduh
import com.animekit.app.data.Judul
import com.animekit.app.data.bolehTimpa
import com.animekit.app.data.diffBaru
import com.animekit.app.data.seedBaru
import com.animekit.app.data.versiDariTeks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Uji murni "Baru Masuk": diff katalog lama ke baru, seed ekor,
 *  anti-turun versi, dan bentuk pesan galat tersimpan. */
class UjiBaruMasukTest {

    private fun judul(id: Int, episode: Int,
                      baris: List<String> = emptyList()) = Judul(
        id = id, judul = "Judul $id", poster = "p$id",
        episode = episode, baris = baris,
        subEpisode = (1..episode).toList())

    @Test
    fun diffJudulBaruDanEpisodeBaruTidakGanda() {
        val lama = listOf(judul(1, 12), judul(2, 5))
        val baru = listOf(judul(1, 13), judul(2, 5), judul(3, 1))
        val diff = diffBaru(lama, baru)
        // A episode naik = lencana EP 13, C baru = BARU (0),
        // B sama tidak masuk, tidak ada id ganda.
        assertEquals(
            listOf(EntriBaru(1, 13), EntriBaru(3, 0)), diff)
        assertEquals(diff.size, diff.distinctBy { it.id }.size)
        // Cari memakai daftar baru yang sama: judul baru ketemu.
        assertTrue(baru.any { it.id == 3 })
        // Tanpa perubahan tidak ada entri baru.
        assertTrue(diffBaru(baru, baru).isEmpty())
        // Cache kosong bukan diff (seed yang menangani).
        assertTrue(diffBaru(emptyList(), baru).isEmpty())
    }

    @Test
    fun seedEkorTerbaruKontiguDibatasi() {
        val daftar = listOf(
            judul(1, 12, listOf("tren")),
            judul(2, 12, listOf("terbaru")),
            judul(3, 1, listOf("terbaru")),
            judul(4, 1, listOf("terbaru")))
        // Ekor kontigu dibalik: paling akhir katalog dulu.
        assertEquals(listOf(4, 3, 2), seedBaru(daftar).map { it.id })
        assertTrue(seedBaru(daftar).all { it.episodeBaru == 0 })
        // Ekor bukan terbaru = tidak ada seed karangan.
        assertTrue(seedBaru(listOf(judul(1, 1),
            judul(2, 1, listOf("tren")))).isEmpty())
        // Batas 36.
        val banyak = (1..50).map { judul(it, 1, listOf("terbaru")) }
        assertEquals(36, seedBaru(banyak).size)
        assertEquals(50, seedBaru(banyak).first().id)
    }

    @Test
    fun antiTurunVersiDanBacaVersi() {
        assertEquals(418, versiDariTeks(
            "{\"versi\":418,\"judul\":[]}"))
        assertEquals(0, versiDariTeks("bukan json"))
        assertTrue(bolehTimpa(417, 418))
        assertTrue(bolehTimpa(418, 418))
        assertTrue(bolehTimpa(0, 418))
        // Cadangan lebih lama tidak menimpa cache lebih baru.
        assertFalse(bolehTimpa(418, 417))
        assertFalse(bolehTimpa(418, 0))
    }

    @Test
    fun pesanGalatTersimpanBerkunciStabil() {
        assertEquals("res:galat_tautan_kedaluwarsa\u001fi:403",
            GalatUnduh("galat_tautan_kedaluwarsa", 403).tersimpan())
        val bersarang = GalatUnduh("galat_verifikasi",
            GalatUnduh("galat_resolusi_sumber", "1280x720", 480))
        assertEquals(
            "res:galat_verifikasi\u001fg:res:galat_resolusi_sumber" +
                "\u001es:1280x720\u001ei:480",
            bersarang.tersimpan())
    }
}

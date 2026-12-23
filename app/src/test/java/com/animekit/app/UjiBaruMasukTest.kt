package com.animekit.app

import com.animekit.app.data.EntriBaru
import com.animekit.app.data.GalatUnduh
import com.animekit.app.data.Judul
import com.animekit.app.data.bolehTimpa
import com.animekit.app.data.diffBaru
import com.animekit.app.ui.susunBeranda
import com.animekit.app.data.versiDariTeks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Uji murni diff katalog + integrasi Beranda tanpa rail baru:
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
        // Cache kosong bukan diff: tidak ada entri karangan
        // dari ekor katalog (seed dibuang 2026-12-24).
        assertTrue(diffBaru(emptyList(), baru).isEmpty())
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

    // Entri diff masuk Episode Terbaru di depan, TANPA rail
    // "Baru Masuk", tanpa kartu ganda, dan judul lama yang baru
    // masuk katalog tidak menggeser Rilisan Terbaru Tahun Ini.
    @Test
    fun diffMasukEpisodeTerbaruTanpaRailDanGanda() {
        val tahunIni = java.util.Calendar.getInstance()
            .get(java.util.Calendar.YEAR)
        fun j(id: Int, ep: Int, tahun: Int,
              baris: List<String> = emptyList(),
              genre: List<String> = emptyList()) = Judul(
            id = id, judul = "Judul $id", poster = "p$id",
            banner = "https://x/img/banner/$id.webp",
            tahun = tahun, episode = ep, baris = baris,
            genre = genre, format = "TV",
            subEpisode = (1..ep).toList())
        val daftar = listOf(
            j(10, 12, tahunIni, listOf("tren")),
            j(11, 12, tahunIni),               // rilisan tahun ini
            j(1, 13, 2020),                    // episode naik (diff)
            j(3, 1, 2019),                     // judul lama baru masuk
            j(4, 12, 2021),                    // episode terbaru sumber
            j(5, 1, tahunIni, genre = listOf("Romance")))
        val entri = listOf(EntriBaru(1, 13), EntriBaru(3, 0),
            EntriBaru(5, 0))
        val data = susunBeranda(daftar, emptySet(),
            listOf(4 to 12, 1 to 13), emptyList(), entri)
        // Diff di depan Episode Terbaru, lalu urutan sumber.
        assertEquals(listOf(1, 3, 4),
            data.episodeTerbaru.map { it.id })
        assertEquals(13, data.nomorEpisodeTerbaru[1])
        assertEquals(0, data.lencanaBaru[3])
        // Judul lama baru masuk tidak ada di Rilisan Tahun Ini;
        // judul tahun ini yang baru masuk tetap di Rilisan.
        assertTrue(data.rilisan.none { it.id == 3 || it.id == 1 })
        assertTrue(data.rilisan.any { it.id == 5 })
        // Satu judul satu kartu di seluruh Beranda.
        val semua = data.unggulan + data.tren + data.rilisan +
            data.episodeTerbaru + data.donghua +
            data.tema.flatMap { it.second }
        assertEquals(semua.size, semua.distinctBy { it.id }.size)
    }
}

package com.animekit.app

import com.animekit.app.data.HasilCekVersi
import com.animekit.app.data.Judul
import com.animekit.app.data.bolehCekForeground
import com.animekit.app.data.cobaUlangSinkron
import com.animekit.app.data.diffBaru
import com.animekit.app.data.hasilCekVersi
import com.animekit.app.data.pilihKatalogAman
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Regresi sinkron langsung 2026-12-25: judul baru di server
 *  harus tampil tanpa menunggu cache kedaluwarsa/buka ulang.
 *  Akar lama: cek versi gagal dianggap sama, tanpa coba ulang,
 *  throttle foreground menahan cek sesudah gagal. */
class UjiSinkronKatalogTest {

    private fun judul(id: Int) = Judul(
        id = id, judul = "Judul $id", poster = "p$id",
        episode = 1, subEpisode = listOf(1))

    @Test
    fun cekVersiGagalBukanSama() {
        assertEquals(HasilCekVersi.GAGAL, hasilCekVersi(431, null))
        assertEquals(HasilCekVersi.GAGAL, hasilCekVersi(431, 0))
        assertEquals(HasilCekVersi.SAMA, hasilCekVersi(433, 433))
        assertEquals(HasilCekVersi.SAMA, hasilCekVersi(433, 431))
        assertEquals(HasilCekVersi.LEBIH_BARU, hasilCekVersi(431, 433))
    }

    @Test
    fun throttleHanyaSesudahSuksesTerbukti() {
        val sekarang = 1_000_000L
        // Belum pernah sukses: cek pertama langsung.
        assertTrue(bolehCekForeground(0L, sekarang))
        // Baru saja sukses sama: tahan 60 dtk.
        assertFalse(bolehCekForeground(sekarang - 1_000L, sekarang))
        assertFalse(bolehCekForeground(sekarang - 59_999L, sekarang))
        // Sukses terakhir sudah lewat jeda: cek lagi.
        assertTrue(bolehCekForeground(sekarang - 60_000L, sekarang))
    }

    @Test
    fun cobaUlangSampaiBerhasil() = runBlocking {
        var panggilan = 0
        val jeda = mutableListOf<Long>()
        val hasil = cobaUlangSinkron(
            percobaan = 3, jedaMs = 700L,
            tidur = { jeda += it }) {
            panggilan++
            if (panggilan < 3) null else 433
        }
        assertEquals(433, hasil)
        assertEquals(3, panggilan)
        assertEquals(listOf(700L, 1_400L), jeda)
    }

    @Test
    fun cobaUlangSemuaGagalMengembalikanNull() = runBlocking {
        var panggilan = 0
        val hasil = cobaUlangSinkron<Int>(
            percobaan = 3, jedaMs = 1L, tidur = {}) {
            panggilan++; null
        }
        assertNull(hasil)
        assertEquals(3, panggilan)
        // Sukses percobaan pertama tidak diulang.
        panggilan = 0
        assertEquals(433, cobaUlangSinkron(
            percobaan = 3, jedaMs = 1L, tidur = {}) {
            panggilan++; 433
        })
        assertEquals(1, panggilan)
    }

    @Test
    fun judulBaruLangsungMasukDaftarTampil() {
        // Bentuk kejadian HP: 10.645 lama, server 10.647.
        val lama = (1..10_645).map { judul(it) }
        val baru = lama + judul(10_646) + judul(10_647)
        assertEquals(10_647, baru.count { !it.sembunyi })
        val diff = diffBaru(lama, baru)
        assertEquals(listOf(10_646, 10_647), diff.map { it.id }.sorted())
        // Daftar segar yang dipilih untuk state UI adalah baru.
        assertSame(baru, pilihKatalogAman(lama, baru, 431, 433))
    }

    @Test
    fun versiLamaDanParseGagalTidakMenimpaCacheSehat() {
        val cache = listOf(judul(1), judul(2))
        val mundur = listOf(judul(1))
        assertSame(cache, pilihKatalogAman(cache, mundur, 433, 431))
        // Parse gagal (null/kosong): cache sehat tetap tampil.
        assertSame(cache, pilihKatalogAman(cache, null, 433, 0))
        assertSame(cache, pilihKatalogAman(cache, emptyList(), 433, 434))
        // Tanpa cache, segar sah dipakai.
        assertSame(mundur, pilihKatalogAman(null, mundur, 0, 431))
    }
}

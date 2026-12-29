package com.animekit.app

import com.animekit.app.data.EntriFavoritSinkron
import com.animekit.app.data.EntriProgresSinkron
import com.animekit.app.data.Progres
import com.animekit.app.data.gabungFavoritSinkron
import com.animekit.app.data.gabungProgresSinkron
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UjiSinkronAkunTest {
    private fun pr(pos: Long, waktu: Long) = EntriProgresSinkron(
        Progres(7, 3, pos, 1_400_000, "Judul", "poster", waktu), waktu)

    @Test fun terbaruMenangPerEpisode() {
        val hasil = gabungProgresSinkron(
            mapOf("7:3" to pr(100_000, 10)),
            mapOf("7:3" to pr(500_000, 20), "7:4" to pr(1_000, 5)))
        assertEquals(500_000L, hasil["7:3"]!!.progres!!.posisi)
        assertEquals(2, hasil.size)
    }

    @Test fun lokalLebihBaruTidakHilangSaatLogin() {
        val hasil = gabungProgresSinkron(
            mapOf("7:3" to pr(900_000, 30)),
            mapOf("7:3" to pr(500_000, 20)))
        assertEquals(900_000L, hasil["7:3"]!!.progres!!.posisi)
    }

    @Test fun batuNisanBaruMenghapusDanTidakBangkit() {
        val hasil = gabungProgresSinkron(
            mapOf("7:3" to EntriProgresSinkron(null, 40)),
            mapOf("7:3" to pr(500_000, 20)))
        assertNull(hasil["7:3"]!!.progres)
    }

    @Test fun seriWaktuSelesaiMenang() {
        val hasil = gabungProgresSinkron(
            mapOf("7:3" to pr(100_000, 10)),
            mapOf("7:3" to pr(1_390_000, 10)))
        assertEquals(1_390_000L, hasil["7:3"]!!.progres!!.posisi)
    }

    @Test fun favoritUnionDanNisanTerbaru() {
        val hasil = gabungFavoritSinkron(
            mapOf(1 to EntriFavoritSinkron(true, 0),
                2 to EntriFavoritSinkron(false, 50)),
            mapOf(2 to EntriFavoritSinkron(true, 20),
                3 to EntriFavoritSinkron(true, 20)))
        assertTrue(hasil[1]!!.aktif)
        assertEquals(false, hasil[2]!!.aktif)
        assertTrue(hasil[3]!!.aktif)
    }
}

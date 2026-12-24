package com.animekit.app

import com.animekit.app.data.Judul
import com.animekit.app.data.uraiRingkas2
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Episode ditawarkan bisa jarang sesudah audit server:
 *  ep1 mati berarti Detail/pertama/Next mulai ep2, progres
 *  lama ke episode tercabut diarahkan ke episode layak. */
class UjiEpisodeTampilTest {

    private val jarang = Judul(
        id = 9, judul = "Ep1 Mati", poster = "p9",
        episode = 3, subEpisode = listOf(2, 3, 5))

    @Test
    fun detailPertamaDanBerikutMengikutiDaftarJarang() {
        assertEquals(listOf(2, 3, 5), jarang.episodeTampil)
        assertEquals(2, jarang.episodePertama)
        assertEquals(3, jarang.episodeSesudah(2))
        assertEquals(5, jarang.episodeSesudah(3))
        assertNull(jarang.episodeSesudah(5))
    }

    @Test
    fun progresEpisodeTercabutDiarahkanLayak() {
        assertEquals(2, jarang.episodeLayak(1))
        assertEquals(3, jarang.episodeLayak(3))
        assertEquals(5, jarang.episodeLayak(4))
        // Progres melewati episode terakhir: kembali pertama,
        // bukan menunjuk episode mati/tidak ditawarkan.
        assertEquals(2, jarang.episodeLayak(99))
    }

    @Test
    fun ringkas2SubEpisodeJarangTidakDisintesisUlang() {
        val teks = """{"ringkas":2,"versi":441,"total":1,""" +
            """"totalEpisode":3,"hash":"abc","judul":[""" +
            """{"id":9,"judul":"Ep1 Mati","poster":"p9",""" +
            """"episode":3,"subEpisode":[2,3,5],"format":"TV"}]}"""
        val hasil = uraiRingkas2(teks)!!
        assertEquals(listOf(2, 3, 5), hasil.daftar[0].subEpisode)
        assertEquals(2, hasil.daftar[0].episodePertama)
    }
}

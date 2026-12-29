package com.animekit.app

import com.animekit.app.data.Judul
import com.animekit.app.data.judulDasar
import com.animekit.app.data.tanpaKartuSama
import com.animekit.app.ui.pasangTemaBeranda
import com.animekit.app.ui.susunBeranda
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UjiDedupeKartuTest {
    @Test fun judulDasarMusim() {
        assertEquals("attack on titan", judulDasar("Attack on Titan Final Season"))
        assertEquals("attack on titan", judulDasar("Attack on Titan Final Season Part 2"))
        assertEquals("attack on titan", judulDasar("Attack on Titan Season 3 Part 2"))
        assertEquals("frieren beyond journey s end",
            judulDasar("Frieren: Beyond Journey's End Season 2"))
    }
    @Test fun judulDasarVarianAkhiran() {
        assertEquals("attack on titan",
            judulDasar("Attack on Titan The Final Season"))
        assertEquals("attack on titan",
            judulDasar("Attack on Titan Final Chapters Part 2"))
        assertEquals("jujutsu kaisen", judulDasar("Jujutsu Kaisen 2nd Season"))
        assertEquals("spy x family", judulDasar("SPY x FAMILY Cour 2"))
        assertEquals("one piece", judulDasar("One Piece S21"))
        assertEquals("dandadan", judulDasar("Dandadan"))
        assertEquals("", judulDasar("!!!"))
    }
    // Regresi ANR AK-1227-035202: judulDasar dulu mengompilasi
    // 8 regex baru tiap panggilan di thread utama Beranda.
    // Kini tanpa regex, masukan dibatasi 512, hasil di-cache.
    @Test fun judulDasarMasukanRaksasaTerbatas() {
        val raksasa = "A".repeat(100_000) + " Season 9"
        val hasil = judulDasar(raksasa)
        assertEquals(512, hasil.length)
        assertEquals(hasil, judulDasar(raksasa))
    }
    @Test fun dedupeKatalogBesar() {
        val daftar = (1..10_000).map {
            Judul(it, "Judul $it Season ${it % 5 + 1}",
                poster = "https://x/$it.jpg")
        }
        val hasil = daftar.tanpaKartuSama()
        assertEquals(10_000, hasil.size)
        assertEquals(hasil.map { it.id }, hasil.map { it.id }.distinct())
    }
    @Test fun tanpaKartuSama() {
        val p = "https://x/poster.jpg"
        val daftar = listOf(
            Judul(1, "Attack on Titan Final Season", poster = p),
            Judul(2, "Attack on Titan Final Season Part 2", poster = p),
            Judul(3, "Clannad: After Story", poster = "https://x/c.jpg"),
            Judul(3, "Clannad: After Story", poster = "https://x/c.jpg"),
            Judul(4, "Dandadan", poster = p),
        )
        assertEquals(listOf(1, 3), daftar.tanpaKartuSama().map { it.id })
    }
    // Regresi crash AK-1227-040639: data Beranda async tiba,
    // rail tema baru dipasangkan judul tema lama yang masih
    // kosong -> tTema[0] Index 0 length 0. Rail tanpa judul
    // dilewati, bukan crash.
    @Test fun temaTanpaJudulTidakCrash() {
        val isi = listOf(Judul(1, "Dandadan"))
        assertTrue(pasangTemaBeranda(
            listOf(10 to isi), emptyList()).isEmpty())
        assertTrue(pasangTemaBeranda(
            emptyList(), listOf("Sihir")).isEmpty())
        assertEquals(listOf("Sihir" to isi), pasangTemaBeranda(
            listOf(10 to isi, 11 to isi), listOf("Sihir")))
    }
    @Test fun katalogKosongBerandaKosong() {
        val data = susunBeranda(emptyList(), emptySet(),
            emptyList(), emptyList())
        assertTrue(data.unggulan.isEmpty())
        assertTrue(data.tren.isEmpty())
        assertTrue(data.rilisan.isEmpty())
        assertTrue(data.episodeTerbaru.isEmpty())
        assertTrue(data.donghua.isEmpty())
        assertTrue(data.tema.isEmpty())
    }
    @Test fun katalogTanpaRailTemaTidakCrash() {
        val daftar = listOf(Judul(1, "Dandadan",
            poster = "https://x/1.jpg", banner = "https://x/img/banner/1.jpg",
            episode = 1, subEpisode = listOf(1)))
        val data = susunBeranda(daftar, emptySet(),
            emptyList(), emptyList())
        assertEquals(listOf(1), data.unggulan.map { it.id })
        assertTrue(data.tema.isEmpty())
    }
}

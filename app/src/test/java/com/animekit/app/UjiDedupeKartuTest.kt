package com.animekit.app

import com.animekit.app.data.Judul
import com.animekit.app.data.judulDasar
import com.animekit.app.data.tanpaKartuSama
import org.junit.Assert.assertEquals
import org.junit.Test

class UjiDedupeKartuTest {
    @Test fun judulDasarMusim() {
        assertEquals("attack on titan", judulDasar("Attack on Titan Final Season"))
        assertEquals("attack on titan", judulDasar("Attack on Titan Final Season Part 2"))
        assertEquals("attack on titan", judulDasar("Attack on Titan Season 3 Part 2"))
        assertEquals("frieren beyond journey s end",
            judulDasar("Frieren: Beyond Journey's End Season 2"))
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
}

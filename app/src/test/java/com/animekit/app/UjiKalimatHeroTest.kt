package com.animekit.app

import com.animekit.app.ui.kalimatPertama
import org.junit.Assert.assertEquals
import org.junit.Test

/** Kutipan hero: kalimat pertama utuh, tidak terpotong di singkatan. */
class UjiKalimatHeroTest {
    @Test fun kalimatBerkutipBerhentiSesudahKutip() {
        assertEquals("\"Something must be lost.\"",
            kalimatPertama("\"Something must be lost.\" Alchemy is bound."))
    }

    @Test fun singkatanDanInisialTidakMemotong() {
        assertEquals("Dr. Stone meets Monkey D. Luffy.",
            kalimatPertama("Dr. Stone meets Monkey D. Luffy. Then more."))
    }
}

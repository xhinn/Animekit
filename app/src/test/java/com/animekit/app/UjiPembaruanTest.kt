package com.animekit.app

import com.animekit.app.data.Pembaruan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UjiPembaruanTest {
    private val sha = "a".repeat(64)

    @Test
    fun uraiInfoSah() {
        val info = Pembaruan.uraiInfo(
            """{"versionCode":2,"ukuran":123,"sha256":"$sha","apk":"https://animekit.my.id/Animekit.apk"}""")
        assertEquals(2, info?.versionCode)
        assertTrue(Pembaruan.perluPembaruan(info, 1))
        assertFalse(Pembaruan.perluPembaruan(info, 2))
    }

    @Test
    fun alamatLuarDitolak() {
        assertNull(Pembaruan.uraiInfo(
            """{"versionCode":2,"ukuran":123,"sha256":"$sha","apk":"https://contoh.com/Animekit.apk"}"""))
        assertNull(Pembaruan.uraiInfo("bukan json"))
    }

    @Test
    fun tundaSehari() {
        assertFalse(Pembaruan.bolehTampil(1_000, 1_000 + Pembaruan.TUNDA_MS - 1))
        assertTrue(Pembaruan.bolehTampil(1_000, 1_000 + Pembaruan.TUNDA_MS))
        assertTrue(Pembaruan.bolehTampil(0, Pembaruan.TUNDA_MS))
    }
}

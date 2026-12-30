package com.animekit.app

import com.animekit.app.data.StatusPremium
import com.animekit.app.data.vonisPremium
import org.junit.Assert.assertEquals
import org.junit.Test

class UjiPremiumTest {
    private val kini = 1_000_000L

    @Test fun aktifBilaBelumLewat() {
        val k = vonisPremium("aktif", kini + 1, kini, 0, kini)
        assertEquals(StatusPremium.AKTIF, k.status)
    }

    @Test fun menungguBilaPermintaanLebihBaru() {
        val k = vonisPremium("ditolak", 0, kini - 10, kini, kini)
        assertEquals(StatusPremium.MENUNGGU, k.status)
    }

    @Test fun ditolakBilaKeputusanTerbaru() {
        val k = vonisPremium("ditolak", 0, kini, kini - 10, kini)
        assertEquals(StatusPremium.DITOLAK, k.status)
    }

    @Test fun kedaluwarsaKembaliGratis() {
        val k = vonisPremium("aktif", kini - 1, kini - 10, 0, kini)
        assertEquals(StatusPremium.TIDAK_ADA, k.status)
    }
}

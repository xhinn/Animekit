package com.animekit.app

import com.animekit.app.data.StatusPremium
import com.animekit.app.data.PaketPremium
import com.animekit.app.data.bolehPremium
import com.animekit.app.data.emailQrPremium
import com.animekit.app.data.kunciQrPremium
import com.animekit.app.data.vonisPremium
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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

    @Test fun discordBolehPremiumWalauEmailBelumTerverifikasi() {
        assertTrue(bolehPremium("discord-123", false))
        assertTrue(bolehPremium("uid-biasa", true))
        assertFalse(bolehPremium("uid-biasa", false))
    }

    @Test fun emailKosongDiscordDigantiEmailSahUntukQr() {
        // Login Discord bisa tanpa email: QR tidak boleh ditolak
        // Saweria hanya karena email kosong/tidak sah.
        assertEquals("noreply@animekit.my.id", emailQrPremium(null))
        assertEquals("noreply@animekit.my.id", emailQrPremium(""))
        assertEquals("noreply@animekit.my.id", emailQrPremium("bukan-email"))
        assertEquals("penonton@contoh.id",
            emailQrPremium(" penonton@contoh.id "))
    }

    @Test fun nominalTigaPaketTetap() {
        assertEquals(9900, PaketPremium.PROMO_30.harga)
        assertEquals(15000, PaketPremium.REGULER_30.harga)
        assertEquals(30000, PaketPremium.DUA_BULAN.harga)
    }

    @Test fun kunciQrBedaPerPaketDanAkun() {
        // Cache QR tiga paket tidak boleh saling menimpa,
        // dan QR akun lain tidak ikut tampil.
        val kunci = PaketPremium.values()
            .map { kunciQrPremium("uid-a", it) }
        assertEquals(3, kunci.toSet().size)
        assertFalse(kunci.contains(
            kunciQrPremium("uid-b", PaketPremium.PROMO_30)))
    }

    @Test fun kedaluwarsaKembaliGratis() {
        val k = vonisPremium("aktif", kini - 1, kini - 10, 0, kini)
        assertEquals(StatusPremium.TIDAK_ADA, k.status)
    }
}

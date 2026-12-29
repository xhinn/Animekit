package com.animekit.app

import com.animekit.app.data.GalatMasukGoogle
import com.animekit.app.data.galatMasukDariNamaKelas
import com.animekit.app.data.profilTampil
import org.junit.Assert.assertEquals
import org.junit.Test

class UjiAkunGoogleTest {
    @Test fun batalDanTidakAdaAkunTerpisah() {
        assertEquals(
            GalatMasukGoogle.BATAL,
            galatMasukDariNamaKelas(
                "androidx.credentials.exceptions." +
                    "GetCredentialCancellationException",
            ),
        )
        assertEquals(
            GalatMasukGoogle.TIDAK_ADA_AKUN,
            galatMasukDariNamaKelas(
                "androidx.credentials.exceptions.NoCredentialException",
            ),
        )
    }

    @Test fun jaringanDanKonfigurasiTerpisah() {
        assertEquals(
            GalatMasukGoogle.JARINGAN,
            galatMasukDariNamaKelas(
                "FirebaseAuthException",
                "ERROR_NETWORK_REQUEST_FAILED",
            ),
        )
        assertEquals(
            GalatMasukGoogle.KONFIGURASI,
            galatMasukDariNamaKelas(
                "FirebaseAuthException",
                "ERROR_APP_NOT_AUTHORIZED",
            ),
        )
        assertEquals(
            GalatMasukGoogle.UMUM,
            galatMasukDariNamaKelas("Exception"),
        )
    }

    @Test fun profilSesiMenangDanKredensialMengisiKosong() {
        val profil = profilTampil(
            uid = "uid-1",
            namaSesi = "",
            emailSesi = null,
            avatarSesi = null,
            namaKredensial = "Penonton",
            emailKredensial = "penonton@example.com",
            avatarKredensial = "https://example.com/avatar.png",
        )
        assertEquals("uid-1", profil.uid)
        assertEquals("Penonton", profil.nama)
        assertEquals("penonton@example.com", profil.email)
        assertEquals("https://example.com/avatar.png", profil.avatar)

        val sesi = profilTampil(
            uid = "uid-2",
            namaSesi = "Nama Sesi",
            emailSesi = "sesi@example.com",
            avatarSesi = "https://example.com/sesi.png",
            namaKredensial = "Nama Lain",
            emailKredensial = "lain@example.com",
            avatarKredensial = "https://example.com/lain.png",
        )
        assertEquals("Nama Sesi", sesi.nama)
        assertEquals("sesi@example.com", sesi.email)
        assertEquals("https://example.com/sesi.png", sesi.avatar)
    }

    @Test fun potonganEmailTidakJadiNamaPublik() {
        val profil = profilTampil(
            uid = "uid-3", namaSesi = null,
            emailSesi = "rahasia@example.com", avatarSesi = null,
            namaKredensial = null, emailKredensial = null,
            avatarKredensial = null,
        )
        assertEquals("", profil.nama)
        assertEquals("rahasia@example.com", profil.email)
    }
}

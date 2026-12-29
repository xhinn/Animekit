package com.animekit.app

import com.animekit.app.data.ItemUnduhan
import com.animekit.app.data.MesinUnduh
import com.animekit.app.data.Simpanan
import com.animekit.app.data.StatusUnduhan
import com.animekit.app.data.UraiHls
import com.animekit.app.data.tambahKeAntrean
import com.animekit.app.pemutar.CueSub
import com.animekit.app.pemutar.Subtitel
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/** Uji murni mesin unduhan tanpa Android dan tanpa jaringan. */
class UjiUnduhanUnitTest {

    @Test
    fun kualitasTidakTersediaTidakTurunDiamDiam() {
        val master = UraiHls.urai(
            """
            #EXTM3U
            #EXT-X-STREAM-INF:BANDWIDTH=2000000,RESOLUTION=1280x720
            720.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=1000000,RESOLUTION=854x480
            480.m3u8
            """.trimIndent(), "https://gudang.example/master.m3u8")
        assertEquals(720, UraiHls.pilihVarian(master.varian, 720)?.tinggi)
        assertNull(UraiHls.pilihVarian(master.varian, 1080))
    }

    @Test
    fun rentangByteDanKunciTerurai() {
        val daftar = UraiHls.urai(
            """
            #EXTM3U
            #EXT-X-MEDIA-SEQUENCE:3
            #EXT-X-KEY:METHOD=AES-128,URI="kunci.bin"
            #EXTINF:6.0,
            #EXT-X-BYTERANGE:500@100
            film.mp4
            #EXTINF:6.0,
            #EXT-X-BYTERANGE:500
            film.mp4
            #EXT-X-ENDLIST
            """.trimIndent(), "https://gudang.example/720.m3u8")
        assertEquals(100L to 500L, daftar.segmen[0].rentang)
        assertEquals(600L to 500L, daftar.segmen[1].rentang)
        assertEquals(3L, daftar.segmen[0].urutanMedia)
        assertEquals("https://gudang.example/kunci.bin",
            daftar.segmen[0].kunciUrl)
    }

    @Test
    fun antreanAntiDobel() {
        val a = ItemUnduhan(id = 21, episode = 1, judul = "Uji")
        val (satu, baru1) = tambahKeAntrean(emptyList(), a)
        val (dua, baru2) = tambahKeAntrean(satu,
            a.copy(status = StatusUnduhan.JALAN))
        assertTrue(baru1)
        assertFalse(baru2)
        assertEquals(1, dua.size)
    }

    @Test
    fun bahasaSubPilihanDuluMaksTiga() {
        assertEquals(listOf("es", "id", "en"),
            MesinUnduh.bahasaSubUnduhan("es",
                listOf("en", "id", "es", "ja")))
        assertEquals(listOf("id", "en"),
            MesinUnduh.bahasaSubUnduhan("off", listOf("en", "id")))
    }

    @Test
    fun vttDanAes() {
        val cues = Subtitel.parse(MesinUnduh.cueKeVtt(
            listOf(CueSub(1000, 2000, "Halo"))))
        assertEquals(1, cues.size)
        assertEquals("Halo", cues[0].teks)
        val kunci = ByteArray(16) { it.toByte() }
        val iv = MesinUnduh.ivDariUrutan(3)
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.ENCRYPT_MODE,
            SecretKeySpec(kunci, "AES"), IvParameterSpec(iv))
        val asli = "isi segmen".toByteArray()
        assertArrayEquals(asli, MesinUnduh.dekripsiAes128(
            cipher.doFinal(asli), kunci, iv))
    }

    @Test
    fun audioTerpisahTeruraiDanBahasaTerpilih() {
        // Pola BLEACH 480p: varian video menunjuk grup audio
        // terpisah; rendisi Jepang dan Inggris satu grup.
        val master = UraiHls.urai(
            """
            #EXTM3U
            #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="aud",NAME="English",LANGUAGE="en",URI="audio-en.m3u8"
            #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="aud",NAME="Japanese",LANGUAGE="jpn",DEFAULT=YES,URI="audio-ja.m3u8"
            #EXT-X-STREAM-INF:BANDWIDTH=900000,RESOLUTION=854x480,AUDIO="aud"
            480.m3u8
            """.trimIndent(), "https://gudang.example/master.m3u8")
        val varian = UraiHls.pilihVarian(master.varian, 480)!!
        assertTrue(varian.audioTerpisah)
        assertEquals(2, varian.rendisiAudio.size)
        assertEquals("https://gudang.example/audio-ja.m3u8",
            UraiHls.pilihRendisiAudio(varian.rendisiAudio, "ja")?.url)
        assertEquals("https://gudang.example/audio-en.m3u8",
            UraiHls.pilihRendisiAudio(varian.rendisiAudio, "en")?.url)
        assertEquals("ja", UraiHls.normalisasiBahasaAudio("jpn"))
    }

    @Test
    fun perkiraanUkuranDariBandwidth() {
        // 2 Mbps selama 24 menit = 360 MB.
        assertEquals(360_000_000L,
            UraiHls.perkiraanByte(2_000_000, 24.0 * 60, 720))
    }

    @Test fun bahasaAplikasiIkutiSistemDanFallback() {
        // Ikuti Sistem: bahasa dalam set global 11 diikuti.
        assertEquals("en", Simpanan.kodeLocaleAplikasi("sistem", "en"))
        assertEquals("id", Simpanan.kodeLocaleAplikasi("sistem", "id"))
        assertEquals("id", Simpanan.kodeLocaleAplikasi("sistem", "in"))
        assertEquals("ja", Simpanan.kodeLocaleAplikasi("sistem", "ja"))
        assertEquals("ar", Simpanan.kodeLocaleAplikasi("sistem", "ar"))
        assertEquals("zh-Hans",
            Simpanan.kodeLocaleAplikasi("sistem", "zh"))
        // Di luar set jatuh konsisten ke English.
        assertEquals("en", Simpanan.kodeLocaleAplikasi("sistem", "ms"))
        assertEquals("en", Simpanan.kodeLocaleAplikasi("sistem", "th"))
        // Pilihan eksplisit menang atas sistem.
        assertEquals("id", Simpanan.kodeLocaleAplikasi("id", "en"))
        assertEquals("ar", Simpanan.kodeLocaleAplikasi("ar", "id"))
    }

    @Test fun subBawaanIkutiSistemPilihanLamaDihormati() {
        // Otomatis mengikuti bahasa aplikasi 11 bahasa apa
        // adanya, bukan jatuh ke Indonesia (akar tangkapan
        // Spanyol bersub Indonesia 2026-12-29).
        for (kode in Simpanan.BAHASA_GLOBAL) {
            assertEquals(kode.substringBefore('-'),
                Simpanan.bahasaSubEfektif("sistem", kode))
        }
        assertEquals("id", Simpanan.bahasaSubEfektif("id", "es"))
        assertEquals("off", Simpanan.bahasaSubEfektif("off", "es"))
    }

    @Test fun pilihanSubTersimpanSistemTidakJatuhIndonesia() {
        // Ganti bahasa di Pengaturan menulis "sistem"
        // berstempel bahasa baru: tetap Otomatis.
        for (kode in Simpanan.BAHASA_GLOBAL) {
            assertEquals("sistem",
                Simpanan.pilihanSubDari("sistem", kode, kode))
            assertEquals(kode.substringBefore('-'),
                Simpanan.bahasaSubEfektif(
                    Simpanan.pilihanSubDari("sistem", kode, kode),
                    kode))
        }
        // Belum pernah memilih = Otomatis.
        assertEquals("sistem",
            Simpanan.pilihanSubDari(null, null, "es"))
        // Eksplisit berlaku hanya untuk bahasa saat dibuat.
        assertEquals("id",
            Simpanan.pilihanSubDari("id", "id", "id"))
        assertEquals("sistem",
            Simpanan.pilihanSubDari("id", "id", "es"))
        assertEquals("es",
            Simpanan.pilihanSubDari("es", "es", "es"))
        assertEquals("sistem",
            Simpanan.pilihanSubDari("es", "es", "id"))
        // Mati dihormati lintas bahasa.
        assertEquals("off",
            Simpanan.pilihanSubDari("off", "id", "es"))
        // Kode rusak kembali Otomatis, bukan Indonesia.
        assertEquals("sistem",
            Simpanan.pilihanSubDari("12345", "es", "es"))
    }
}

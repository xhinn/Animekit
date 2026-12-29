package com.animekit.app

import com.animekit.app.data.Calon
import com.animekit.app.data.DaftarPutarHls
import com.animekit.app.data.IdentitasMp4
import com.animekit.app.data.ItemUnduhan
import com.animekit.app.data.Judul
import com.animekit.app.data.KebijakanAntreUlang
import com.animekit.app.data.KeputusanRangeMp4
import com.animekit.app.data.KeputusanSimpanPosisi
import com.animekit.app.data.ModeLayarVideo
import com.animekit.app.data.PengelolaUnduhan
import com.animekit.app.data.Progres
import com.animekit.app.data.SegmenHls
import com.animekit.app.data.Sumber
import com.animekit.app.data.batalBerikutSesudahSeek
import com.animekit.app.data.codecVideoTakBisaMux
import com.animekit.app.data.keputusanRangeMp4
import com.animekit.app.data.keputusanSimpanPosisi
import com.animekit.app.data.modeLayarBerikut
import com.animekit.app.data.perluSiapkanUlang
import com.animekit.app.data.posisiUntukCalon
import com.animekit.app.data.sidikDaftarPutar
import com.animekit.app.data.subWajibHilang
import com.animekit.app.data.tamatProgres
import com.animekit.app.data.targetLanjut
import com.animekit.app.data.uraiIndeksAntrean
import com.animekit.app.pemutar.Kualitas
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Uji murni lanjut posisi, pelebaran, unduhan antre/lanjut. */
class UjiLanjutUnduhanTest {

    private val judul = Judul(id = 7, judul = "Uji",
        episode = 5, subEpisode = listOf(1, 2, 3, 4, 5))

    private fun progres(ep: Int, posisi: Long,
                        durasi: Long = 1_440_000) =
        Progres(7, ep, posisi, durasi, "Uji", "")

    @Test
    fun targetLanjutPerEpisode() {
        // Ep2 belum tamat: resume ep2 posisi tersimpan.
        assertEquals(2, targetLanjut(judul,
            progres(2, 600_000))?.episode)
        assertEquals(600_000L, targetLanjut(judul,
            progres(2, 600_000))?.posisi)
        // Ep5 tamat terakhir: keluar rail.
        assertNull(targetLanjut(judul,
            progres(5, 1_430_000)))
        // Ep2 tamat: lanjut ep3 posisi 0.
        val berikut = targetLanjut(judul, progres(2, 1_430_000))
        assertEquals(3, berikut?.episode)
        assertEquals(0L, berikut?.posisi)
        // Belum ada progres: episode pertama.
        assertEquals(1, targetLanjut(judul, null)?.episode)
        // Daftar kosong: tidak karang ep1.
        val kosong = judul.copy(subEpisode = emptyList())
        assertNull(targetLanjut(kosong, null))
        assertNull(kosong.episodeLayakAtauNull(1))
    }

    @Test
    fun tamatButuhSembilanPuluhPersen() {
        assertTrue(tamatProgres(1_430_000, 1_440_000))
        // Sisa <30 dtk tetapi baru 50%: belum tamat.
        assertFalse(tamatProgres(25_000, 50_000))
        assertFalse(tamatProgres(0, 1_440_000))
    }

    @Test
    fun posisiUntukCalonKoreksiDanJepit() {
        assertEquals(603_000L, posisiUntukCalon(
            600_000, 0, 3_000, 1_440_000))
        assertEquals(1_439_000L, posisiUntukCalon(
            1_439_500, 0, 3_000, 1_440_000))
        assertEquals(0L, posisiUntukCalon(1_000, 3_000, 0,
            1_440_000))
    }

    @Test
    fun gantiSubSajaTanpaSiapkanUlang() {
        assertFalse(perluSiapkanUlang(false, false, true))
        assertTrue(perluSiapkanUlang(false, true, true))
    }

    @Test
    fun keputusanSimpanPosisiNolReset() {
        assertEquals(KeputusanSimpanPosisi.RESET,
            keputusanSimpanPosisi(true, 0))
        assertEquals(KeputusanSimpanPosisi.SIMPAN,
            keputusanSimpanPosisi(true, 5_000))
        assertEquals(KeputusanSimpanPosisi.LEWATI,
            keputusanSimpanPosisi(false, 5_000))
    }

    @Test
    fun batalBerikutResetSeekMundur() {
        assertFalse(batalBerikutSesudahSeek(
            true, 600_000, 1_440_000))
        assertTrue(batalBerikutSesudahSeek(
            true, 1_430_000, 1_440_000))
    }

    @Test
    fun modeLayarBerputar() {
        assertEquals(ModeLayarVideo.PENUHI,
            modeLayarBerikut(ModeLayarVideo.PAS))
        assertEquals(ModeLayarVideo.REGANG,
            modeLayarBerikut(ModeLayarVideo.PENUHI))
        assertEquals(ModeLayarVideo.PAS,
            modeLayarBerikut(ModeLayarVideo.REGANG))
    }

    private fun calon(dub: Boolean, penyedia: String,
                      kualitas: List<Int> = listOf(720)) = Calon(
        url = "https://contoh/$penyedia/$dub",
        referer = "https://contoh/", label = "Sub",
        kualitas = kualitas, dub = dub, penyedia = penyedia,
        bersih = true, selaras = true)

    @Test
    fun gantiCalonTidakGantiAudio() {
        val daftar = listOf(
            calon(false, "s1"), calon(true, "s4"),
            calon(false, "s4"))
        // Dub kini: keluarga beda wajib dub juga.
        assertEquals(1, Sumber.indeksBedaKeluarga(
            daftar, 1, "s1", dubKini = true) { true })
        // Sub kini: lewati dub, ambil sub keluarga beda.
        assertEquals(2, Sumber.indeksBedaKeluarga(
            daftar, 1, "s1", dubKini = false) { true })
        // Kualitas: sub kini dipertahankan, dub tidak dipilih.
        assertEquals(0, Kualitas.calonUntuk(
            daftar, 720, 0, dubKini = false))
        assertEquals(1, Kualitas.calonUntuk(
            daftar, 720, 0, dubKini = true))
    }

    @Test
    fun kodeSumberGenerikDanLama() {
        assertEquals(Sumber.keluarga("megaplay"),
            Sumber.keluarga("s1"))
        assertEquals(Sumber.keluarga("vidtube"),
            Sumber.keluarga("s2"))
        assertEquals("s3", Sumber.kodeTampil("zokoanime"))
        assertEquals("s4", Sumber.kodeTampil("s4"))
        assertTrue(Sumber.penyediaDitolak("s1",
            listOf("megaplay")))
        assertTrue(Sumber.penyediaDitolak("megaplay",
            listOf("s1")))
        // Kontrak final: s3=zoko, asing=s0 diterima.
        assertEquals(Sumber.keluarga("zokoanime"),
            Sumber.keluarga("s3"))
        assertEquals(Sumber.keluarga("zoko"),
            Sumber.keluarga("s3"))
        assertEquals("s0", Sumber.kodeTampil("s0"))
        assertEquals("s0", Sumber.kodeTampil("asing-baru"))
    }

    @Test
    fun keputusanRangeMp4Beridentitas() {
        val simpan = IdentitasMp4(total = 1_000, etag = "a",
            sidikCalon = "x", kualitas = 720)
        val baru = simpan.copy()
        assertEquals(KeputusanRangeMp4.LANJUT,
            keputusanRangeMp4(400, 206, "bytes 400-999/1000",
                simpan, baru))
        // Content-Range mulai beda: mulai nol.
        assertEquals(KeputusanRangeMp4.MULAI_NOL,
            keputusanRangeMp4(400, 206, "bytes 0-999/1000",
                simpan, baru))
        // ETag berubah: mulai nol.
        assertEquals(KeputusanRangeMp4.MULAI_NOL,
            keputusanRangeMp4(400, 206, "bytes 400-999/1000",
                simpan, baru.copy(etag = "b")))
        // 200 abaikan Range: mulai nol.
        assertEquals(KeputusanRangeMp4.MULAI_NOL,
            keputusanRangeMp4(400, 200, null, simpan, baru))
        // 416 utuh persis: selesai.
        assertEquals(KeputusanRangeMp4.SELESAI,
            keputusanRangeMp4(1_000, 416, "bytes */1000",
                simpan, baru))
    }

    @Test
    fun antreUlangSementaraSaja() {
        assertEquals(30_000L, KebijakanAntreUlang.jedaMs(0))
        assertEquals(120_000L, KebijakanAntreUlang.jedaMs(1))
        assertEquals(600_000L, KebijakanAntreUlang.jedaMs(2))
        assertTrue(KebijakanAntreUlang.bolehAntreUlang(
            "galat_segmen", 0))
        assertFalse(KebijakanAntreUlang.bolehAntreUlang(
            "galat_segmen", 3))
        assertFalse(KebijakanAntreUlang.bolehAntreUlang(
            "galat_resolusi_hasil", 0))
    }

    @Test
    fun subWajibHilangJelas() {
        assertEquals(listOf("en"),
            subWajibHilang("id+en", listOf("id")))
        assertTrue(subWajibHilang("id+en",
            listOf("en")).isEmpty())
        assertTrue(subWajibHilang("off",
            emptyList()).isEmpty())
    }

    @Test
    fun namaHasilPotongJudulSaja() {
        val item = ItemUnduhan(id = 1, episode = 12,
            judul = "Judul Sangat Panjang ".repeat(10).trim(),
            kualitas = 480, audio = "ja",
            subPilihan = "id+en",
            subBahasa = listOf("id", "en"),
            kualitasAktual = 480)
        val nama = PengelolaUnduhan.namaHasilUnduhan(item)
        assertTrue(nama.endsWith(
            " Episode 12 480p Audio JA Sub ID+EN.mp4"))
        assertTrue(nama.length <= 110)
        val dub = item.copy(audio = "en",
            audioBahasaAktual = "eng",
            subBahasa = emptyList(), subPilihan = "off")
        assertTrue(PengelolaUnduhan.namaHasilUnduhan(dub)
            .endsWith("480p Audio EN Sub OFF.mp4"))
    }

    @Test
    fun sidikV2BedaResolusiCodecAudio() {
        val daftar = DaftarPutarHls(
            segmen = listOf(SegmenHls("a.ts", 6.0)),
            petaInit = "init.mp4",
            rentangInit = 0L to 800L)
        val dasar = sidikDaftarPutar(daftar, 2_000_000,
            lebar = 1280, tinggi = 720, codecs = "avc1,mp4a",
            audioBahasa = "ja", audioBandwidth = 128_000)
        assertNotEquals(dasar, sidikDaftarPutar(daftar,
            2_000_000, lebar = 854, tinggi = 480,
            codecs = "avc1,mp4a", audioBahasa = "ja",
            audioBandwidth = 128_000))
        assertNotEquals(dasar, sidikDaftarPutar(daftar,
            2_000_000, lebar = 1280, tinggi = 720,
            codecs = "hvc1,mp4a", audioBahasa = "ja",
            audioBandwidth = 128_000))
        assertNotEquals(dasar, sidikDaftarPutar(daftar,
            2_000_000, lebar = 1280, tinggi = 720,
            codecs = "avc1,mp4a", audioBahasa = "en",
            audioBandwidth = 128_000))
    }

    @Test
    fun indeksAntreanRusakNull() {
        assertNull(uraiIndeksAntrean("{rusak"))
        assertNull(uraiIndeksAntrean(null))
        assertEquals(0, uraiIndeksAntrean("[]")?.size)
    }

    @Test
    fun codecTakBisaMuxDitolakAwal() {
        assertTrue(codecVideoTakBisaMux("vp09.00.10.08,opus"))
        assertFalse(codecVideoTakBisaMux("avc1.640028,mp4a"))
        assertFalse(codecVideoTakBisaMux(""))
    }
}

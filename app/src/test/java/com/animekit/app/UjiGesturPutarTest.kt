package com.animekit.app

import com.animekit.app.pemutar.ArahGeser
import com.animekit.app.pemutar.KeadaanUkuranVideo
import com.animekit.app.pemutar.LogikaGestur
import com.animekit.app.pemutar.ModeUkuranVideo
import com.animekit.app.pemutar.ZonaKetuk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Uji murni keputusan gestur pemutar: zona, titik aman, arah
 *  geser, delta seek, nilai tegak, zoom/pan, mode, dan kunci. */
class UjiGesturPutarTest {

    @Test
    fun zonaKetukDanDeltaLompat() {
        assertEquals(ZonaKetuk.KIRI, LogikaGestur.zonaKetuk(0f, 1000f))
        assertEquals(ZonaKetuk.KIRI, LogikaGestur.zonaKetuk(399f, 1000f))
        assertEquals(ZonaKetuk.TENGAH, LogikaGestur.zonaKetuk(400f, 1000f))
        assertEquals(ZonaKetuk.TENGAH, LogikaGestur.zonaKetuk(600f, 1000f))
        assertEquals(ZonaKetuk.KANAN, LogikaGestur.zonaKetuk(601f, 1000f))
        assertEquals(ZonaKetuk.TENGAH, LogikaGestur.zonaKetuk(10f, 0f))
        assertEquals(-10_000L,
            LogikaGestur.deltaKetukGandaMs(ZonaKetuk.KIRI))
        assertEquals(10_000L,
            LogikaGestur.deltaKetukGandaMs(ZonaKetuk.KANAN))
        assertEquals(0L, LogikaGestur.deltaKetukGandaMs(ZonaKetuk.TENGAH))
    }

    @Test
    fun titikAmanMenjagaTombolDanSeekbar() {
        val l = 1000f
        val t = 562f
        // Kontrol tampil: bar atas, tombol tengah, seekbar bawah
        // tidak aman; pita atas-tengah dan sisi aman.
        assertFalse(LogikaGestur.titikAman(500f, 40f, l, t, true))
        assertFalse(LogikaGestur.titikAman(500f, 281f, l, t, true))
        assertFalse(LogikaGestur.titikAman(280f, 281f, l, t, true))
        assertFalse(LogikaGestur.titikAman(500f, 500f, l, t, true))
        assertTrue(LogikaGestur.titikAman(200f, 160f, l, t, true))
        assertTrue(LogikaGestur.titikAman(800f, 160f, l, t, true))
        assertTrue(LogikaGestur.titikAman(60f, 281f, l, t, true))
        // Kontrol sembunyi: tengah aman, tepi sistem tidak.
        assertTrue(LogikaGestur.titikAman(500f, 281f, l, t, false))
        assertFalse(LogikaGestur.titikAman(500f, 10f, l, t, false))
        assertFalse(LogikaGestur.titikAman(500f, 545f, l, t, false))
        assertFalse(LogikaGestur.titikAman(-1f, 281f, l, t, false))
        assertFalse(LogikaGestur.titikAman(500f, 281f, 0f, t, false))
    }

    @Test
    fun arahGeserAmbangDanDominasiSumbu() {
        val ambang = 24f
        assertEquals(ArahGeser.BELUM,
            LogikaGestur.arahGeser(10f, 5f, 100f, 1000f, ambang))
        assertEquals(ArahGeser.MENDATAR,
            LogikaGestur.arahGeser(100f, 20f, 100f, 1000f, ambang))
        assertEquals(ArahGeser.MENDATAR,
            LogikaGestur.arahGeser(-100f, 20f, 900f, 1000f, ambang))
        assertEquals(ArahGeser.TEGAK_KIRI,
            LogikaGestur.arahGeser(10f, -100f, 100f, 1000f, ambang))
        assertEquals(ArahGeser.TEGAK_KANAN,
            LogikaGestur.arahGeser(10f, 100f, 900f, 1000f, ambang))
        // Diagonal seimbang belum diputuskan.
        assertEquals(ArahGeser.BELUM,
            LogikaGestur.arahGeser(60f, 55f, 100f, 1000f, ambang))
        // Sisi tegak dari titik mulai, walau gerak menyeberang.
        assertEquals(ArahGeser.TEGAK_KIRI,
            LogikaGestur.arahGeser(40f, -100f, 400f, 1000f, ambang))
    }

    @Test
    fun deltaDanTargetSeekGeserTerbatas() {
        assertEquals(45_000L, LogikaGestur.deltaSeekMs(500f, 1000f))
        assertEquals(-45_000L, LogikaGestur.deltaSeekMs(-500f, 1000f))
        assertEquals(120_000L, LogikaGestur.deltaSeekMs(5000f, 1000f))
        assertEquals(-120_000L, LogikaGestur.deltaSeekMs(-5000f, 1000f))
        assertEquals(0L, LogikaGestur.deltaSeekMs(500f, 0f))
        assertEquals(105_000L,
            LogikaGestur.targetSeekMs(60_000L, 500f, 1000f, 600_000L))
        // Tepi awal/akhir tidak lepas.
        assertEquals(0L,
            LogikaGestur.targetSeekMs(5_000L, -500f, 1000f, 600_000L))
        assertEquals(600_000L,
            LogikaGestur.targetSeekMs(590_000L, 500f, 1000f, 600_000L))
        // Durasi belum diketahui: posisi tidak berubah.
        assertEquals(60_000L,
            LogikaGestur.targetSeekMs(60_000L, 500f, 1000f, 0L))
    }

    @Test
    fun nilaiTegakVolumeDanKecerahan() {
        // Geser atas menaikkan, bawah menurunkan, terbatas 0..1.
        assertEquals(0.75f,
            LogikaGestur.nilaiTegak(0.5f, -140f, 560f), 0.001f)
        assertEquals(0.25f,
            LogikaGestur.nilaiTegak(0.5f, 140f, 560f), 0.001f)
        assertEquals(1f, LogikaGestur.nilaiTegak(0.9f, -560f, 560f), 0.001f)
        assertEquals(0f, LogikaGestur.nilaiTegak(0.1f, 560f, 560f), 0.001f)
        assertEquals(0, LogikaGestur.langkahVolume(0f, 15))
        assertEquals(8, LogikaGestur.langkahVolume(0.5f, 15))
        assertEquals(15, LogikaGestur.langkahVolume(1f, 15))
        assertEquals(15, LogikaGestur.langkahVolume(2f, 15))
        assertEquals(0, LogikaGestur.langkahVolume(0.5f, 0))
        assertEquals(0.01f, LogikaGestur.kecerahanJendela(0f), 0.001f)
        assertEquals(1f, LogikaGestur.kecerahanJendela(2f), 0.001f)
        assertEquals(0, LogikaGestur.persenKecerahan(0.01f))
        assertEquals(100, LogikaGestur.persenKecerahan(1f))
        assertEquals(50, LogikaGestur.persenKecerahan(0.505f))
    }

    @Test
    fun zoomPanTerbatasTidakLepasTepi() {
        assertEquals(1f, LogikaGestur.skalaTerbatas(0.5f), 0.001f)
        assertEquals(3f, LogikaGestur.skalaTerbatas(9f), 0.001f)
        // Skala 1: pan selalu nol.
        assertEquals(0f to 0f,
            LogikaGestur.panTerbatas(100f, 100f, 1f, 1000f, 562f))
        // Skala 2: maks pan setengah kotak per sumbu.
        assertEquals(500f to -281f,
            LogikaGestur.panTerbatas(900f, -900f, 2f, 1000f, 562f))
        assertEquals(120f to -60f,
            LogikaGestur.panTerbatas(120f, -60f, 2f, 1000f, 562f))
        // Ukuran nol aman.
        assertEquals(0f to 0f,
            LogikaGestur.panTerbatas(10f, 10f, 2f, 0f, 562f))
    }

    @Test
    fun modeSiklusCubitDanResetPas() {
        assertEquals(ModeUkuranVideo.ISI,
            LogikaGestur.modeBerikut(ModeUkuranVideo.PAS))
        assertEquals(ModeUkuranVideo.ZOOM,
            LogikaGestur.modeBerikut(ModeUkuranVideo.ISI))
        assertEquals(ModeUkuranVideo.PAS,
            LogikaGestur.modeBerikut(ModeUkuranVideo.ZOOM))
        // Cubit keluar dari Pas melewati ambang masuk Zoom skala 1.
        assertEquals(ModeUkuranVideo.ZOOM to 1f,
            LogikaGestur.hasilCubit(ModeUkuranVideo.PAS, 1f, 1.2f))
        // Cubit kecil dari Pas tetap zoom bebas di Pas.
        assertEquals(ModeUkuranVideo.PAS to 1.1f,
            LogikaGestur.hasilCubit(ModeUkuranVideo.PAS, 1f, 1.1f))
        // Cubit masuk dari Zoom skala 1 kembali Pas.
        assertEquals(ModeUkuranVideo.PAS to 1f,
            LogikaGestur.hasilCubit(ModeUkuranVideo.ZOOM, 1f, 0.8f))
        // Zoom yang sudah membesar: cubit masuk hanya menurunkan skala.
        assertEquals(ModeUkuranVideo.ZOOM to 1.5f,
            LogikaGestur.hasilCubit(ModeUkuranVideo.ZOOM, 2f, 1.5f))
        // Isi tidak pindah mode karena cubit.
        assertEquals(ModeUkuranVideo.ISI to 2f,
            LogikaGestur.hasilCubit(ModeUkuranVideo.ISI, 1f, 2f))
        assertEquals(ModeUkuranVideo.ISI to 1f,
            LogikaGestur.hasilCubit(ModeUkuranVideo.ISI, 1f, 0.5f))
        // Memilih Pas mereset zoom/pan; mode lain mempertahankan.
        val keadaan = KeadaanUkuranVideo()
        keadaan.pilihMode(ModeUkuranVideo.ZOOM)
        keadaan.skala = 2f; keadaan.panX = 90f; keadaan.panY = -40f
        keadaan.pilihMode(ModeUkuranVideo.ISI)
        assertEquals(2f, keadaan.skala, 0.001f)
        keadaan.pilihMode(ModeUkuranVideo.PAS)
        assertEquals(1f, keadaan.skala, 0.001f)
        assertEquals(0f, keadaan.panX, 0.001f)
        assertEquals(0f, keadaan.panY, 0.001f)
        keadaan.siklusMode()
        assertEquals(ModeUkuranVideo.ISI, keadaan.mode)
    }

    @Test
    fun kunciPanelGalatMematikanGestur() {
        assertTrue(LogikaGestur.gesturHidup(
            terkunci = false, panelTerbuka = false,
            gagal = false, layarBerikut = false))
        assertFalse(LogikaGestur.gesturHidup(true, false, false, false))
        assertFalse(LogikaGestur.gesturHidup(false, true, false, false))
        assertFalse(LogikaGestur.gesturHidup(false, false, true, false))
        assertFalse(LogikaGestur.gesturHidup(false, false, false, true))
    }

    @Test
    fun tahanKecepatanDanPulihPilihan() {
        assertEquals(2f, LogikaGestur.kecepatanSaatTahan(), 0.001f)
        assertEquals(1f, LogikaGestur.kecepatanSesudahTahan(1f), 0.001f)
        assertEquals(1.5f,
            LogikaGestur.kecepatanSesudahTahan(1.5f), 0.001f)
        assertEquals(0.5f,
            LogikaGestur.kecepatanSesudahTahan(0.5f), 0.001f)
    }
}

package com.animekit.app

import com.animekit.app.data.Calon
import com.animekit.app.pemutar.AdaptifPutar
import com.animekit.app.pemutar.Kualitas
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Kebijakan adaptif throughput, fixture bukti HP 2026-12-25:
 * segmen pertama 250KB/12.080ms = 166kbps, Otomatis 720p
 * rebuffer x5/26.580ms buffer depan 2.651ms; manual 480p
 * sesi sama rebuffer x12/51.816ms. Server/playlist/sub
 * sehat, leher botol host segmen.
 */
class UjiAdaptifPutarTest {

    private fun keadaan(
        mode: Int, ember: Int, bitrate: Long, kbps: Int,
        bufferDepan: Long, buffering: Long = 0, rebuffer60: Int = 0,
        adaTujuan: Boolean = true, ganti: Int = 0,
        sejakGanti: Long = Long.MAX_VALUE / 2,
        ttfb: Long = 0, estimasi: Int = 0,
    ) = AdaptifPutar.Keadaan(
        mode = mode, emberJalan = ember,
        tersedia = listOf(1080, 720, 480),
        bitrateVarianBps = bitrate, throughputKbps = kbps,
        sampelSegmen = 1, bufferDepanMs = bufferDepan,
        bufferingMs = buffering, rebufferDalam60Detik = rebuffer60,
        sejakGantiMs = sejakGanti, jumlahGantiThroughput = ganti,
        adaTujuanBersih = adaTujuan, ttfbMs = ttfb,
        estimasiKbps = estimasi)

    @Test fun pengukurSegmenHp() {
        val p = AdaptifPutar.Pengukur()
        p.catat(250 * 1024, 12_080)
        // 250KiB*8/12,08dtk = 170kbps (panel HP ±166-183).
        assertTrue(p.ewmaKbps in 160..185)
        assertEquals(12_080L, p.segmenAwalMs)
        p.catat(900 * 1024, 2_400) // segmen berikut sehat 3Mbps
        assertEquals(2_400L, p.segmenTerakhirMs)
        assertEquals(12_080L, p.segmenAwalMs) // awal tidak basi menimpa akhir
        assertTrue(p.ewmaKbps > 1_000)
        p.reset()
        assertEquals(0, p.sampel)
    }

    @Test fun capAwalDanBatasJaringan() {
        val ada = listOf(1080, 720, 480, 360)
        // Belum terbukti: mulai 480 walau Wi-Fi (kasus HP).
        assertEquals(480, AdaptifPutar.capAwal(0, 0, ada, 0))
        assertEquals(480, AdaptifPutar.capAwal(0, 0, ada, 900_000))
        // Bandwidth terbukti sangat lambat: cap 360, bukan kunci;
        // jaringan terbukti kencang tetap naik ke 720/1080 di atas.
        assertEquals(360, AdaptifPutar.capAwal(0, 0, ada, 500_000))
        assertEquals(360, AdaptifPutar.capAwal(360, 720, ada, 9_000_000))
        assertEquals(720, AdaptifPutar.capAwal(0, 0, ada, 2_500_000))
        assertEquals(1080, AdaptifPutar.capAwal(0, 0, ada, 9_000_000))
        // Batas jaringan pilihan penonton menang atas tebakan.
        assertEquals(480, AdaptifPutar.capAwal(0, 480, ada, 9_000_000))
        assertEquals(720, AdaptifPutar.capAwal(0, 720, ada, 9_000_000))
        // Manual persis tidak diubah batas/cap.
        assertEquals(1080, AdaptifPutar.capAwal(1080, 480, ada, 0))
        assertNull(AdaptifPutar.batasEfektif(480, 720))
        assertEquals(720, AdaptifPutar.batasEfektif(0, 720))
        // Ember cap kosong: di bawah cap, bukan di atasnya.
        assertEquals(480, AdaptifPutar.capAwal(0, 720,
            listOf(1080, 480), 9_000_000))
    }

    @Test fun otomatis720Host180GantiCalon() {
        // Persis angka HP: 720p bitrate nyata 1,8Mbps,
        // throughput 180kbps, buffer depan 2.651ms.
        val h = AdaptifPutar.nilai(keadaan(
            mode = 0, ember = 720, bitrate = 1_800_000, kbps = 180,
            bufferDepan = 2_651, buffering = 500, rebuffer60 = 1))
        // Host tidak sanggup ember mana pun: ganti calon,
        // bukan hanya turun ke 480 yang tetap mustahil.
        assertEquals(AdaptifPutar.Keputusan.GANTI_CALON, h.keputusan)
    }

    @Test fun otomatisTurunSebelumBufferHabis() {
        // Throughput 900kbps: 720p (1,8Mbps) pasti menghabiskan
        // buffer, 480p (900kbps perkiraan, muat 80% = 720kbps
        // tidak muat) -> turun ke ember terendah segera saat
        // buffer depan masih 6 detik, bukan sesudah macet.
        val h = AdaptifPutar.nilai(keadaan(
            mode = 0, ember = 720, bitrate = 1_800_000, kbps = 900,
            bufferDepan = 6_000))
        assertEquals(AdaptifPutar.Keputusan.TURUN, h.keputusan)
        assertEquals(480, h.emberSasaran)
        // Buffer masih sehat 20 detik: ABR biasa yang bekerja,
        // kebijakan tidak ikut campur.
        assertEquals(AdaptifPutar.Keputusan.TETAP,
            AdaptifPutar.nilai(keadaan(
                mode = 0, ember = 720, bitrate = 1_800_000,
                kbps = 900, bufferDepan = 20_000)).keputusan)
    }

    @Test fun manual480TidakTurunTetapiGantiSeEmber() {
        // Manual 480 bitrate nyata 900kbps, throughput 500kbps
        // (di atas ambang host-mati), rebuffer 2x dalam 60dtk:
        // ganti calon, ember tidak pernah diturunkan.
        val h = AdaptifPutar.nilai(keadaan(
            mode = 480, ember = 480, bitrate = 900_000, kbps = 500,
            bufferDepan = 3_000, buffering = 3_000, rebuffer60 = 2))
        assertEquals(AdaptifPutar.Keputusan.GANTI_CALON, h.keputusan)
        // Belum macet terbukti: bertahan, manual dihormati.
        assertEquals(AdaptifPutar.Keputusan.TETAP,
            AdaptifPutar.nilai(keadaan(
                mode = 480, ember = 480, bitrate = 900_000,
                kbps = 500, bufferDepan = 13_928)).keputusan)
        // Cooldown + jatah habis: tidak berpindah terus bila
        // semua calon lambat (rute/jaringan, bukan satu host).
        assertEquals(AdaptifPutar.Keputusan.TETAP,
            AdaptifPutar.nilai(keadaan(
                mode = 480, ember = 480, bitrate = 900_000,
                kbps = 180, bufferDepan = 1_000, buffering = 5_000,
                rebuffer60 = 5, sejakGanti = 5_000)).keputusan)
        assertEquals(AdaptifPutar.Keputusan.TETAP,
            AdaptifPutar.nilai(keadaan(
                mode = 480, ember = 480, bitrate = 900_000,
                kbps = 180, bufferDepan = 1_000, buffering = 5_000,
                rebuffer60 = 5, ganti = 3)).keputusan)
        // Tanpa tujuan bersih: bertahan, gerbang tidak dilonggarkan.
        assertEquals(AdaptifPutar.Keputusan.TETAP,
            AdaptifPutar.nilai(keadaan(
                mode = 480, ember = 480, bitrate = 900_000,
                kbps = 180, bufferDepan = 1_000, buffering = 5_000,
                rebuffer60 = 5, adaTujuan = false)).keputusan)
    }

    @Test fun naikHanyaBufferSehatTerbukti() {
        assertFalse(AdaptifPutar.bolehNaik(
            bufferDepanMs = 14_000, throughputKbps = 5_000,
            bitrateEmberBerikutBps = 1_800_000,
            sejakRebufferTerakhirMs = 60_000, sampelSegmen = 5))
        assertFalse(AdaptifPutar.bolehNaik(
            bufferDepanMs = 30_000, throughputKbps = 2_000,
            bitrateEmberBerikutBps = 1_800_000,
            sejakRebufferTerakhirMs = 60_000, sampelSegmen = 5))
        assertFalse(AdaptifPutar.bolehNaik(
            bufferDepanMs = 30_000, throughputKbps = 5_000,
            bitrateEmberBerikutBps = 1_800_000,
            sejakRebufferTerakhirMs = 5_000, sampelSegmen = 5))
        assertTrue(AdaptifPutar.bolehNaik(
            bufferDepanMs = 15_000, throughputKbps = 2_700,
            bitrateEmberBerikutBps = 1_800_000,
            sejakRebufferTerakhirMs = 20_000, sampelSegmen = 3))
    }

    @Test fun pengukurCepatLambatDanTtfbTerpisah() {
        val p = AdaptifPutar.Pengukur()
        // TTFB 1,2 dtk; segmen 720p 6 dtk = 1.350.000 byte,
        // transfer pada 4.000kbps = 2,7 dtk, total 3,9 dtk.
        // Bandwidth transfer harus terbaca ~4.000, bukan
        // mentah 2.769; efektif berkelanjutan 720p = 2.769.
        p.catatTtfb(1_200)
        p.catat(1_350_000, 3_900)
        assertEquals(1_200L, p.ttfbMs)
        assertTrue("estimasi transfer: ${p.estimasiKbps()}",
            p.estimasiKbps() in 3_900..4_100)
        assertTrue("efektif 720: ${p.efektifKbps(1_800_000)}",
            p.efektifKbps(1_800_000) in 2_700..2_850)
        // Jatuh mendadak: segmen sama selesai 15 dtk
        // (transfer ~780kbps). Cepat jatuh lebih dulu,
        // estimasi = min mengikuti cepat, bukan lambat.
        p.catat(1_350_000, 15_000)
        assertTrue("cepat ${p.cepatKbps} < lambat ${p.lambatKbps}",
            p.cepatKbps < p.lambatKbps)
        assertEquals(p.cepatKbps, p.estimasiKbps())
        // TTFB tidak masuk akal diabaikan, reset membersihkan.
        p.catatTtfb(60_000)
        assertEquals(1_200L, p.ttfbMs)
        p.reset()
        assertEquals(0, p.estimasiKbps())
        assertEquals(0L, p.ttfbMs)
    }

    @Test fun naikFaktor07DanRemAntiAyun() {
        // Faktor naik 0,7: perlu >=1.800.000/0,7 = 2.572kbps.
        assertFalse(AdaptifPutar.bolehNaik(
            bufferDepanMs = 15_000, throughputKbps = 2_571,
            bitrateEmberBerikutBps = 1_800_000,
            sejakRebufferTerakhirMs = 20_000, sampelSegmen = 3))
        assertTrue(AdaptifPutar.bolehNaik(
            bufferDepanMs = 15_000, throughputKbps = 2_572,
            bitrateEmberBerikutBps = 1_800_000,
            sejakRebufferTerakhirMs = 20_000, sampelSegmen = 3))
        // Baru turun / baru naik / sampel basi: rem anti-ayun.
        assertFalse(AdaptifPutar.bolehNaik(
            bufferDepanMs = 30_000, throughputKbps = 6_000,
            bitrateEmberBerikutBps = 1_800_000,
            sejakRebufferTerakhirMs = 60_000, sampelSegmen = 5,
            sejakTurunMs = 5_000))
        assertFalse(AdaptifPutar.bolehNaik(
            bufferDepanMs = 30_000, throughputKbps = 6_000,
            bitrateEmberBerikutBps = 3_500_000,
            sejakRebufferTerakhirMs = 60_000, sampelSegmen = 5,
            sejakNaikMs = 5_000))
        assertFalse(AdaptifPutar.bolehNaik(
            bufferDepanMs = 30_000, throughputKbps = 6_000,
            bitrateEmberBerikutBps = 1_800_000,
            sejakRebufferTerakhirMs = 60_000, sampelSegmen = 5,
            umurSampelMs = 9_000))
    }

    @Test fun turunDaruratDanFaktor095() {
        // Darurat kelaparan: estimasi basi 6.000kbps di 1080p,
        // buffer 3 dtk + buffering 1,5 dtk -> turun ke 720
        // (muat 80% throughput), bukan menunggu sampel baru.
        val darurat = AdaptifPutar.nilai(keadaan(
            mode = 0, ember = 1080, bitrate = 3_500_000,
            kbps = 6_000, bufferDepan = 3_000, buffering = 1_500))
        assertEquals(AdaptifPutar.Keputusan.TURUN,
            darurat.keputusan)
        assertEquals(720, darurat.emberSasaran)
        // Faktor turun 0,95: 720p rasio 1.600/1.800 = 0,89.
        // Buffer 10 dtk di bawah horizon ambil berikut
        // (10.800/1.600 = 6,75 dtk + margin 4 = 10,75 dtk)
        // -> turun 480 sebelum habis (kebijakan lama rasio
        // <0,7 + buffer <10 dtk akan bertahan).
        val turun = AdaptifPutar.nilai(keadaan(
            mode = 0, ember = 720, bitrate = 1_800_000,
            kbps = 1_600, bufferDepan = 10_000))
        assertEquals(AdaptifPutar.Keputusan.TURUN, turun.keputusan)
        assertEquals(480, turun.emberSasaran)
        // Buffer 12 dtk di atas horizon: ABR Media3 yang
        // bekerja, kebijakan cap tidak ikut campur.
        assertEquals(AdaptifPutar.Keputusan.TETAP,
            AdaptifPutar.nilai(keadaan(
                mode = 0, ember = 720, bitrate = 1_800_000,
                kbps = 1_600, bufferDepan = 12_000)).keputusan)
        // Manual 1080 keadaan darurat sama: tidak pernah
        // turun diam-diam.
        assertEquals(AdaptifPutar.Keputusan.TETAP,
            AdaptifPutar.nilai(keadaan(
                mode = 1080, ember = 1080, bitrate = 3_500_000,
                kbps = 6_000, bufferDepan = 3_000,
                buffering = 1_500)).keputusan)
    }

    @Test fun manualGantiDaruratTerprediksiSeEmber() {
        // Manual 720 rasio 900/1.800 = 0,5, buffer 5 dtk,
        // belum buffering/rebuffer: ambil segmen berikut
        // 10.800/900 = 12 dtk > buffer, kelaparan
        // terprediksi -> ganti calon se-720 sekarang,
        // bukan menunggu macet terbukti.
        assertEquals(AdaptifPutar.Keputusan.GANTI_CALON,
            AdaptifPutar.nilai(keadaan(
                mode = 720, ember = 720, bitrate = 1_800_000,
                kbps = 900, bufferDepan = 5_000)).keputusan)
        // Cooldown tetap menang atas darurat.
        assertEquals(AdaptifPutar.Keputusan.TETAP,
            AdaptifPutar.nilai(keadaan(
                mode = 720, ember = 720, bitrate = 1_800_000,
                kbps = 900, bufferDepan = 5_000,
                sejakGanti = 5_000)).keputusan)
    }

    private fun calon(host: String, bersih: Boolean = true,
                      selaras: Boolean = true, dub: Boolean = false,
                      subMenempel: Boolean = false,
                      kualitas: List<Int> = listOf(720, 480),
                      cepatMs: Long = 100) = Calon(
        url = "https://$host/x.m3u8", referer = "", label = "",
        kualitas = kualitas, dub = dub, bersih = bersih,
        selaras = selaras, subMenempel = subMenempel,
        cepatMs = cepatMs, penyedia = "uji")

    @Test fun tujuanGantiBersihSeEmberAudioSama() {
        val daftar = listOf(
            calon("lambat.contoh"),                       // kini
            calon("kotor.contoh", bersih = false, cepatMs = 10),
            calon("menempel.contoh", bersih = false,
                subMenempel = true, cepatMs = 20),
            calon("dub.contoh", dub = true, cepatMs = 30),
            calon("tanpa480.contoh", kualitas = listOf(720),
                cepatMs = 40),
            calon("sehat.contoh", cepatMs = 50),
            calon("lambat.contoh", cepatMs = 5),          // host sama
        )
        // Manual 480: hanya sehat.contoh yang lolos semua.
        assertEquals(5, AdaptifPutar.tujuanGanti(daftar, 0, 480))
        // Otomatis: tanpa480 boleh (ember bebas), tercepat lolos.
        assertEquals(4, AdaptifPutar.tujuanGanti(daftar, 0, 0))
        // Semua tujuan kotor: null, bertahan.
        assertNull(AdaptifPutar.tujuanGanti(
            listOf(calon("lambat.contoh"),
                calon("kotor.contoh", bersih = false)), 0, 480))
    }

    /**
     * Simulasi deterministik 120 detik, langkah 500ms.
     * Model: buffer media (detik) bertambah throughput/bitrate
     * per detik, berkurang 1 per detik saat main; buffer 0 =
     * rebuffer (posisi tidak maju). Segmen pertama selesai
     * pada 12,08 detik memberi sampel throughput; sebelum itu
     * buffer awal 2,65 detik (angka HP) yang menahan.
     * Sebelum: bertahan 720p/1,8Mbps di host 180kbps.
     * Sesudah: keputusan ganti calon pada sampel pertama ke
     * host sehat 3Mbps, ember tetap (manual 480 / otomatis
     * turun-ganti setara bitrate 900kbps di calon baru).
     */
    private fun simulasi(bitrateKbps: Int, throughputKbps: Int,
                         gantiPadaDetik: Double,
                         throughputBaruKbps: Int,
                         bitrateBaruKbps: Int): Pair<Double, Double> {
        var buffer = 2.651
        var rebuffer = 0.0
        var posisi = 0.0
        var t = 0.0
        while (t < 120.0) {
            val langkah = 0.5
            val thr = if (t >= gantiPadaDetik)
                throughputBaruKbps else throughputKbps
            val br = if (t >= gantiPadaDetik)
                bitrateBaruKbps else bitrateKbps
            buffer += thr.toDouble() / br * langkah
            if (buffer >= langkah) {
                buffer -= langkah; posisi += langkah
            } else {
                rebuffer += langkah - buffer
                posisi += buffer; buffer = 0.0
            }
            t += langkah
        }
        return rebuffer to posisi
    }

    @Test fun simulasi180KbpsSebelumSesudah() {
        // Sebelum (perilaku lama bertahan): 720p di 180kbps.
        val (rebufLama, posisiLama) = simulasi(
            bitrateKbps = 1_800, throughputKbps = 180,
            gantiPadaDetik = Double.MAX_VALUE,
            throughputBaruKbps = 180, bitrateBaruKbps = 1_800)
        // Sesudah: sampel segmen pertama 12,08dtk -> ganti
        // calon bersih host 3Mbps, bitrate 900kbps (480p).
        val (rebufBaru, posisiBaru) = simulasi(
            bitrateKbps = 1_800, throughputKbps = 180,
            gantiPadaDetik = 12.08,
            throughputBaruKbps = 3_000, bitrateBaruKbps = 900)
        println("SIMULASI 120dtk sebelum: rebuffer=${rebufLama}dtk " +
            "posisi=${posisiLama}dtk | sesudah: " +
            "rebuffer=${rebufBaru}dtk posisi=${posisiBaru}dtk")
        assertTrue("rebuffer lama harus besar: $rebufLama",
            rebufLama > 90.0)
        assertTrue("rebuffer baru hanya jendela deteksi: $rebufBaru",
            rebufBaru < 12.0)
        assertTrue(posisiBaru > posisiLama + 80.0)

        // Manual 480 host sama 180kbps putus-putus: sebelum
        // bertahan 480/900kbps; sesudah ganti calon se-480
        // host sehat, pilihan manual tidak berubah.
        val (rebufManualLama, _) = simulasi(
            bitrateKbps = 900, throughputKbps = 180,
            gantiPadaDetik = Double.MAX_VALUE,
            throughputBaruKbps = 180, bitrateBaruKbps = 900)
        val (rebufManualBaru, _) = simulasi(
            bitrateKbps = 900, throughputKbps = 180,
            gantiPadaDetik = 12.08,
            throughputBaruKbps = 3_000, bitrateBaruKbps = 900)
        println("SIMULASI manual480 120dtk sebelum: " +
            "rebuffer=${rebufManualLama}dtk | sesudah ganti " +
            "se-ember: rebuffer=${rebufManualBaru}dtk")
        assertTrue(rebufManualLama > 70.0)
        assertTrue(rebufManualBaru < 12.0)
        // Keputusan pada angka manual HP persis = GANTI, dan
        // tujuan wajib punya 480 (uji tujuan di atas).
        assertEquals(AdaptifPutar.Keputusan.GANTI_CALON,
            AdaptifPutar.nilai(keadaan(
                mode = 480, ember = 480, bitrate = 900_000,
                kbps = 180, bufferDepan = 13_928,
                buffering = 500, rebuffer60 = 3)).keputusan)
        assertTrue(Kualitas.EMBER.contains(480))
    }

    @Test fun lantai360DanGantiAwalLambat() {
        // Di bawah ember (240p) ditolak bila ember nyata ada,
        // boleh bila jalur hanya punya itu; 360p ember nyata.
        assertFalse(AdaptifPutar.bolehFormatOtomatis(null, true))
        assertTrue(AdaptifPutar.bolehFormatOtomatis(null, false))
        assertTrue(AdaptifPutar.bolehFormatOtomatis(480, true))
        assertTrue(AdaptifPutar.bolehFormatOtomatis(360, true))
        // Frame pertama: pindah pada 6 dtk sekali saja,
        // hanya ke tujuan bersih.
        assertFalse(AdaptifPutar.gantiAwalLambat(5_999, true, false))
        assertTrue(AdaptifPutar.gantiAwalLambat(6_000, true, false))
        assertFalse(AdaptifPutar.gantiAwalLambat(9_962, false, false))
        assertFalse(AdaptifPutar.gantiAwalLambat(9_962, true, true))
    }
}

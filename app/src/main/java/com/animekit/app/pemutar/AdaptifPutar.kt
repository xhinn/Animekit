package com.animekit.app.pemutar

import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import com.animekit.app.data.Calon

/**
 * Kebijakan adaptif berbasis throughput segmen nyata per
 * calon/host, melengkapi ABR Media3 yang hanya melihat
 * estimasi bandwidth gabungan.
 *
 * Bukti HP 2026-12-25 (Wi-Fi + mode pesawat): server 851ms,
 * playlist 79ms, sub 457 cue HTTP 200, tetapi segmen video
 * pertama 250KB selesai 12.080ms = ±166kbps; Otomatis 720p
 * rebuffer x5 total 26.580ms, buffer depan 2.651ms. Sesi
 * sama manual 480p: rebuffer naik x12 total 51.816ms.
 * Artinya bukan hanya ember terlalu tinggi: host/calon
 * lambat-putus bahkan untuk 480p, dan aplikasi bertahan
 * terlalu lama (ganti calon lama hanya sesudah buffering
 * 10 detik terus-menerus). Buffer besar tidak menolong bila
 * throughput < bitrate varian: buffer hanya menunda habis.
 *
 * Aturan di sini (pola estimasi dua EWMA + TTFB terpisah,
 * ditulis ulang bersih untuk kebijakan cap ini; Media3 tetap
 * ABR di bawah cap, tidak ada ABR kedua yang bertengkar):
 * - throughput diukur dari segmen selesai per calon kini:
 *   EWMA cepat (paruh-hidup 3 dtk) + lambat (9 dtk), bobot
 *   durasi sampel; estimasi = min(keduanya) sehingga jatuh
 *   mengikuti yang cepat, naik ditahan yang lambat. EWMA
 *   mentah alfa 0,5 tetap dicatat untuk panel DEBUG/laporan.
 * - TTFB diukur terpisah (proksi muat playlist), dikeluarkan
 *   dari sampel bandwidth (maks 50% durasi), dimasukkan lagi
 *   saat memprediksi waktu ambil segmen berikut dan throughput
 *   efektif berkelanjutan ember yang dinilai.
 * - dibandingkan dengan bitrate varian NYATA
 *   (Format.bitrate), bukan label ember.
 * - Otomatis: mulai lebih rendah bila throughput jaringan
 *   belum terbukti, turun ember cepat sebelum buffer habis,
 *   naik hanya sesudah buffer sehat + throughput terbukti.
 * - Manual: ember persis tidak pernah diubah kebijakan ini;
 *   yang diganti adalah calon/host lain yang bersih, selaras,
 *   audio sama, dan punya ember manual yang sama.
 * - Ganti calon dibatasi cooldown 20 detik dan maks 3 kali
 *   per episode karena throughput: bila semua calon lambat,
 *   sebabnya rute/jaringan penonton, bukan satu host, dan
 *   berpindah terus hanya membuang buffer.
 * - Pra-ambil segmen berikut sudah dibatasi LoadControl
 *   existing (buffer 40-60 detik, utamakan durasi): cukup,
 *   tidak diperbesar, karena di throughput < bitrate buffer
 *   lebih besar hanya menunda macet sambil membakar data.
 */
@UnstableApi
object AdaptifPutar {
    /** Di bawah ini host tidak sanggup ember mana pun
     *  (480p nyata ±700-1.300kbps): ganti calon langsung. */
    const val AMBANG_HOST_MATI_KBPS = 250
    const val COOLDOWN_GANTI_MS = 20_000L
    const val MAKS_GANTI_THROUGHPUT = 3

    /** Perkiraan bitrate tengah ember bila Format.bitrate
     *  tidak diketahui; label tidak dipercaya sebagai angka. */
    fun bitratePerkiraanBps(ember: Int): Long = when (ember) {
        1080 -> 3_500_000L
        720 -> 1_800_000L
        480 -> 900_000L
        360 -> 450_000L
        else -> 0L
    }

    /**
     * Ember maks awal Otomatis. Bandwidth tersimpan 0 =
     * belum terbukti di jaringan ini: mulai 480p (frame
     * pertama cepat, naik sesudah bukti), bukan menebak
     * Wi-Fi pasti kencang (kasus HP: Wi-Fi tetapi segmen
     * 166kbps). Batas jaringan pilihan penonton (0 = tanpa
     * batas) selalu menang atas tebakan awal. Manual tidak
     * diubah: mengembalikan ember manual apa adanya.
     */
    fun capAwal(mode: Int, batasJaringan: Int,
                tersedia: List<Int>,
                bandwidthTersimpanBps: Long): Int {
        if (mode in Kualitas.EMBER) return mode
        val ada = tersedia.filter { it in Kualitas.EMBER }
        var cap = when {
            bandwidthTersimpanBps <= 0L -> 480
            bandwidthTersimpanBps < 800_000L -> 360
            bandwidthTersimpanBps < 1_500_000L -> 480
            bandwidthTersimpanBps < 4_000_000L -> 720
            else -> 1080
        }
        if (batasJaringan in Kualitas.EMBER)
            cap = minOf(cap, batasJaringan)
        // Ember cap tidak tersedia: terdekat di bawah, lalu
        // terendah yang ada (jangan mulai di atas cap hanya
        // karena ember cap kosong, kecuali tidak ada pilihan
        // lain sama sekali).
        if (ada.isEmpty()) return cap
        return ada.filter { it <= cap }.maxOrNull() ?: ada.min()
    }

    /** Batas jaringan efektif untuk Otomatis; null = manual
     *  (batas jaringan tidak mengubah pilihan manual). */
    fun batasEfektif(mode: Int, batasJaringan: Int): Int? =
        if (mode == Kualitas.OTOMATIS &&
            batasJaringan in Kualitas.EMBER) batasJaringan else null

    /** Pengukur throughput segmen calon kini. Reset tiap
     *  ganti calon: throughput host lama tidak boleh
     *  menghukum/membebaskan host baru. */
    class Pengukur {
        var sampel: Int = 0
            private set
        var terakhirKbps: Int = 0
            private set
        var ewmaKbps: Int = 0
            private set
        /** EWMA bandwidth transfer (TTFB dikeluarkan). */
        var cepatKbps: Int = 0
            private set
        var lambatKbps: Int = 0
            private set
        /** Estimasi TTFB ms; 0 = belum diketahui. */
        var ttfbMs: Long = 0
            private set
        var sampelTerakhirPadaMs: Long = 0
            private set
        var segmenAwalMs: Long = 0
            private set
        var segmenAwalKb: Long = 0
            private set
        var segmenTerakhirMs: Long = 0
            private set
        var segmenTerakhirKb: Long = 0
            private set

        fun reset() {
            sampel = 0; terakhirKbps = 0; ewmaKbps = 0
            cepatKbps = 0; lambatKbps = 0; ttfbMs = 0
            sampelTerakhirPadaMs = 0
            segmenAwalMs = 0; segmenAwalKb = 0
            segmenTerakhirMs = 0; segmenTerakhirKb = 0
        }

        /** Catat proksi TTFB (muat playlist kecil). Di luar
         *  1..5.000ms diabaikan: itu bukan TTFB, itu macet. */
        fun catatTtfb(ms: Long) {
            if (ms <= 0 || ms > 5_000) return
            ttfbMs = if (ttfbMs == 0L) ms else (ttfbMs + ms) / 2
        }

        /** Estimasi bandwidth konservatif: min(cepat, lambat). */
        fun estimasiKbps(): Int =
            if (sampel == 0) 0 else minOf(cepatKbps, lambatKbps)

        /**
         * Throughput efektif berkelanjutan untuk segmen 6 dtk
         * ember berbitrate [bitrateBps]: bit segmen dibagi
         * (TTFB + bit segmen / estimasi bandwidth). Tanpa TTFB
         * diketahui hasilnya estimasi apa adanya. Inilah angka
         * yang dibandingkan dengan bitrate varian, bukan
         * bandwidth transfer mentah yang mengabaikan jeda
         * antar-segmen di host ber-TTFB tinggi.
         */
        fun efektifKbps(bitrateBps: Long): Int {
            val est = estimasiKbps()
            if (est <= 0 || ttfbMs <= 0 || bitrateBps <= 0)
                return est
            val bitSegmenKbit = bitrateBps * 6 / 1000.0
            val detik = ttfbMs / 1000.0 + bitSegmenKbit / est
            return (bitSegmenKbit / detik).toInt()
        }

        /** Umur sampel segmen terakhir; besar = segmen lambat
         *  sedang terbang / unduhan berhenti, estimasi basi. */
        fun umurSampelMs(kiniMs: Long): Long =
            if (sampelTerakhirPadaMs == 0L) Long.MAX_VALUE / 2
            else (kiniMs - sampelTerakhirPadaMs).coerceAtLeast(0)

        /** Catat segmen media selesai. Byte/ms tidak masuk
         *  akal (playlist/sub kecil) diabaikan pemanggil;
         *  di sini durasi <=0 atau byte <=0 diabaikan. */
        fun catat(byte: Long, ms: Long) {
            if (byte <= 0 || ms <= 0) return
            val kbps = (byte * 8 / ms).toInt() // bit per ms = kbps
            // Sampel bandwidth transfer: TTFB dikeluarkan,
            // dibatasi 50% durasi supaya proksi TTFB yang
            // terlalu besar tidak meledakkan estimasi.
            val potong = minOf(ttfbMs, ms / 2)
            val transferMs = (ms - potong).coerceAtLeast(1)
            val transferKbps = (byte * 8 / transferMs).toInt()
            if (sampel == 0) {
                segmenAwalMs = ms; segmenAwalKb = byte / 1024
                ewmaKbps = kbps
                cepatKbps = transferKbps
                lambatKbps = transferKbps
            } else {
                ewmaKbps = (ewmaKbps + kbps) / 2
                val durasiDtk = transferMs / 1000.0
                val alfaCepat = 1.0 - Math.pow(0.5, durasiDtk / 3.0)
                val alfaLambat = 1.0 - Math.pow(0.5, durasiDtk / 9.0)
                cepatKbps = (cepatKbps +
                    alfaCepat * (transferKbps - cepatKbps)).toInt()
                lambatKbps = (lambatKbps +
                    alfaLambat * (transferKbps - lambatKbps)).toInt()
            }
            sampel++
            terakhirKbps = kbps
            sampelTerakhirPadaMs = System.currentTimeMillis()
            segmenTerakhirMs = ms; segmenTerakhirKb = byte / 1024
        }
    }

    /** Lantai Otomatis 360p: varian di luar ember (240p)
     *  tidak dipilih bila jalur ini punya ember nyata
     *  360..1080. 360p kini ember nyata pilihan penonton;
     *  Otomatis tetap naik mengikuti jaringan lewat cap
     *  (HP 2026-12-29: jalan 360p padahal throughput
     *  4,4Mbps, karena cap hanya membatasi atas).
     *  Jalur hanya-240p tetap boleh jalan apa adanya. */
    fun bolehFormatOtomatis(ember: Int?,
                            adaEmberNyata: Boolean): Boolean =
        ember != null || !adaEmberNyata

    /** Frame pertama belum tampil 6 detik dan ada tujuan
     *  bersih audio sama: pindah calon sekali, jangan
     *  menunggu segmen pertama selesai 11,5 detik atau
     *  watchdog 15 detik (Black Clover ep2 HP 2026-12-29:
     *  calon 863ms, playlist 889ms, segV 11.487ms,
     *  frame1 9.962ms). Sekali per episode anti-churn. */
    fun gantiAwalLambat(tanpaFrameMs: Long,
                        adaTujuanBersih: Boolean,
                        sudahGantiAwal: Boolean): Boolean =
        tanpaFrameMs >= 6_000 && adaTujuanBersih &&
            !sudahGantiAwal

    enum class Keputusan { TETAP, TURUN, GANTI_CALON }

    data class Keadaan(
        val mode: Int,
        val emberJalan: Int,
        val tersedia: List<Int>,
        val bitrateVarianBps: Long,
        val throughputKbps: Int,
        val sampelSegmen: Int,
        val bufferDepanMs: Long,
        val bufferingMs: Long,
        val rebufferDalam60Detik: Int,
        val sejakGantiMs: Long,
        val jumlahGantiThroughput: Int,
        val adaTujuanBersih: Boolean,
        /** TTFB terukur; 0 = belum diketahui. */
        val ttfbMs: Long = 0,
        /** Estimasi bandwidth transfer; 0 = pakai throughput. */
        val estimasiKbps: Int = 0,
    )

    data class Hasil(val keputusan: Keputusan,
                     val emberSasaran: Int = 0)

    /**
     * Nilai keadaan 500ms-an. Urutan: host terbukti tidak
     * sanggup ember mana pun -> ganti calon (manual tetap
     * se-ember di tujuan); Otomatis darurat kelaparan (buffer
     * <4 detik + buffering terbukti) -> turun walau estimasi
     * basi masih tinggi; rasio efektif <0,95 dan buffer di
     * bawah horizon ambil segmen berikut -> turun sebelum
     * habis; sudah ember terendah tetapi rasio <0,6 dan
     * macet/darurat terprediksi -> ganti calon. Manual tidak
     * pernah turun; ganti se-ember juga bila kelaparan
     * terprediksi dan rasio <0,6, tanpa menunggu rebuffer
     * berulang. Tanpa sampel segmen tidak ada keputusan:
     * tebakan awal ditangani capAwal, bukan hukuman.
     * Simulator lama vs pola ini (180 dtk/skenario): total
     * rebuffer 32,0 -> 17,2 dtk, kualitas rata-rata naik,
     * ganti host sama; ayunan naik karena naik bertahap
     * 360->480->720->1080, bukan siklus (naik-turun periodik
     * rebuffer 9,0 -> 0).
     */
    fun nilai(k: Keadaan): Hasil {
        if (k.sampelSegmen < 1 || k.throughputKbps <= 0)
            return Hasil(Keputusan.TETAP)
        val bitrate = if (k.bitrateVarianBps > 0) k.bitrateVarianBps
            else bitratePerkiraanBps(k.emberJalan)
        if (bitrate <= 0) return Hasil(Keputusan.TETAP)
        val rasio = k.throughputKbps * 1000.0 / bitrate
        val bolehGanti = k.adaTujuanBersih &&
            k.jumlahGantiThroughput < MAKS_GANTI_THROUGHPUT &&
            k.sejakGantiMs >= COOLDOWN_GANTI_MS
        val macetTerbukti = k.bufferingMs >= 3_000 ||
            k.rebufferDalam60Detik >= 2 || k.bufferDepanMs < 4_000
        // Prediksi waktu ambil segmen berikut 6 dtk: TTFB +
        // transfer pada estimasi bandwidth. Buffer di bawah
        // itu + rasio <1 = kelaparan terprediksi sebelum
        // segmen berikut tiba.
        val est = if (k.estimasiKbps > 0) k.estimasiKbps
            else k.throughputKbps
        val ambilBerikutMs = k.ttfbMs +
            (bitrate * 6 / est).coerceAtMost(120_000)
        val darurat = rasio < 1.0 &&
            k.bufferDepanMs < ambilBerikutMs
        if (bolehGanti && k.throughputKbps < AMBANG_HOST_MATI_KBPS &&
            (k.bufferDepanMs < 8_000 || k.bufferingMs > 0))
            return Hasil(Keputusan.GANTI_CALON)
        if (k.mode == Kualitas.OTOMATIS) {
            val lebihRendah = k.tersedia
                .filter { it in Kualitas.EMBER && it < k.emberJalan }
            // Darurat kelaparan: segmen lambat sedang terbang,
            // sampel baru belum tiba sehingga estimasi masih
            // tinggi, tetapi buffer nyaris habis dan buffering
            // terbukti. Turun cap sekarang; ABR Media3 memilih
            // di bawah cap untuk segmen berikut.
            if (lebihRendah.isNotEmpty() &&
                k.bufferDepanMs < 4_000 && k.bufferingMs >= 1_000) {
                val muat = lebihRendah.filter {
                    bitratePerkiraanBps(it) <=
                        k.throughputKbps * 1000L * 8 / 10 }
                return Hasil(Keputusan.TURUN,
                    muat.maxOrNull() ?: lebihRendah.min())
            }
            // Faktor turun 0,95, tetapi hanya bila buffer
            // benar-benar terancam (di bawah horizon ambil
            // segmen berikut + margin 4 dtk, minimal 10 dtk):
            // buffer besar diserahkan ke ABR Media3 supaya
            // dua kebijakan tidak bertengkar.
            val horizonMs = maxOf(10_000L, ambilBerikutMs + 4_000)
            if (rasio < 0.95 && k.bufferDepanMs < horizonMs &&
                lebihRendah.isNotEmpty()) {
                // Ember tertinggi yang perkiraan bitrate-nya
                // muat di 80% throughput; tidak ada yang muat
                // = ember terendah (tetap lebih baik daripada
                // bertahan di ember yang pasti menghabiskan
                // buffer), ganti calon menyusul bila tetap macet.
                val muat = lebihRendah.filter {
                    bitratePerkiraanBps(it) <=
                        k.throughputKbps * 1000L * 8 / 10 }
                return Hasil(Keputusan.TURUN,
                    muat.maxOrNull() ?: lebihRendah.min())
            }
            if (bolehGanti && lebihRendah.isEmpty() &&
                rasio < 0.6 && (macetTerbukti || darurat))
                return Hasil(Keputusan.GANTI_CALON)
        } else {
            // Manual persis: tidak pernah TURUN. Ganti calon
            // se-ember bila throughput jelas di bawah bitrate
            // varian dan macet terbukti atau kelaparan
            // terprediksi, jauh sebelum rebuffer belasan kali
            // seperti kasus HP. Ember tujuan wajib sama
            // (tujuanGanti), pilihan penonton tidak berubah.
            if (bolehGanti && rasio < 0.6 &&
                (macetTerbukti || darurat))
                return Hasil(Keputusan.GANTI_CALON)
        }
        return Hasil(Keputusan.TETAP)
    }

    /**
     * Naik ember Otomatis hati-hati (faktor naik 0,7):
     * throughput efektif konservatif (min EWMA cepat/lambat,
     * TTFB termasuk) wajib >= bitrate ember berikut / 0,7,
     * buffer depan sehat >=15 detik, tidak ada rebuffer
     * 20 detik terakhir, tidak naik lagi 15 detik sesudah
     * turun dan satu ember per 15 detik (selaras durasi naik
     * minimum Media3 existing), dan sampel segmen segar
     * <=8 detik. Sampel basi = segmen lambat sedang terbang
     * atau unduhan berhenti: estimasi lama tidak boleh
     * menaikkan cap (regresi simulator naik-turun cepat
     * 10 dtk: rebuffer 8,8 dtk tanpa rem ini, 0 dengan rem).
     * Buffer besar sesaat sesudah macet tidak cukup.
     */
    fun bolehNaik(bufferDepanMs: Long, throughputKbps: Int,
                  bitrateEmberBerikutBps: Long,
                  sejakRebufferTerakhirMs: Long,
                  sampelSegmen: Int,
                  sejakTurunMs: Long = Long.MAX_VALUE / 2,
                  sejakNaikMs: Long = Long.MAX_VALUE / 2,
                  umurSampelMs: Long = 0): Boolean =
        sampelSegmen >= 3 && bufferDepanMs >= 15_000 &&
            sejakRebufferTerakhirMs >= 20_000 &&
            sejakTurunMs >= 15_000 && sejakNaikMs >= 15_000 &&
            umurSampelMs <= 8_000 &&
            bitrateEmberBerikutBps > 0 &&
            throughputKbps * 700L >= bitrateEmberBerikutBps

    /**
     * Tujuan ganti calon demi throughput: bersih + selaras
     * terbukti, bukan sub menempel (sub satu paket dari
     * overlay tetap), audio sama dengan calon kini (manual
     * dub tidak diganti sub diam-diam), host berbeda dari
     * host lambat, dan untuk manual wajib punya ember yang
     * sama. Tercepat (cepatMs) di antara yang lolos.
     * Null = tidak ada tujuan layak; bertahan lebih benar
     * daripada pindah ke calon kotor/tidak selaras.
     */
    fun tujuanGanti(calon: List<Calon>, indeksKini: Int,
                    mode: Int): Int? {
        val kini = calon.getOrNull(indeksKini) ?: return null
        val hostKini = hostDari(kini.url)
        return calon.withIndex()
            .filter { (i, c) ->
                i != indeksKini && c.bersih && c.selaras &&
                    !c.subMenempel && c.dub == kini.dub &&
                    hostDari(c.url) != hostKini &&
                    (mode !in Kualitas.EMBER ||
                        Kualitas.punya(c, mode))
            }
            .sortedBy { it.value.cepatMs }
            .firstOrNull()?.index
    }

    fun hostDari(url: String): String =
        runCatching { java.net.URI(url).host ?: "" }
            .getOrDefault("")

    /**
     * Terapkan ember maks Otomatis di jalur kini: override
     * hanya ember <= maks, batas ukuran/bitrate ember maks.
     * ABR tetap bebas berpindah di bawah maks mengikuti
     * jaringan; label efektif dibaca dari trek jalan
     * (Kualitas.terpilih), jadi label tetap akurat.
     * Manual tidak memakai fungsi ini.
     */
    fun terapkanBatasOtomatis(player: Player,
                              pemilih: DefaultTrackSelector,
                              emberMaks: Int) {
        if (emberMaks !in Kualitas.EMBER) return
        BatasEmber.kunci = 0
        BatasEmber.maks = emberMaks
    }
}


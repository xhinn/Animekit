package com.animekit.app.pemutar

import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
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
 * Aturan di sini:
 * - throughput diukur dari segmen selesai (byte/ms) per
 *   calon kini, EWMA alfa 0,5; dibandingkan dengan bitrate
 *   varian NYATA (Format.bitrate), bukan label ember.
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
            segmenAwalMs = 0; segmenAwalKb = 0
            segmenTerakhirMs = 0; segmenTerakhirKb = 0
        }

        /** Catat segmen media selesai. Byte/ms tidak masuk
         *  akal (playlist/sub kecil) diabaikan pemanggil;
         *  di sini durasi <=0 atau byte <=0 diabaikan. */
        fun catat(byte: Long, ms: Long) {
            if (byte <= 0 || ms <= 0) return
            val kbps = (byte * 8 / ms).toInt() // bit per ms = kbps
            if (sampel == 0) {
                segmenAwalMs = ms; segmenAwalKb = byte / 1024
                ewmaKbps = kbps
            } else {
                ewmaKbps = (ewmaKbps + kbps) / 2
            }
            sampel++
            terakhirKbps = kbps
            segmenTerakhirMs = ms; segmenTerakhirKb = byte / 1024
        }
    }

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
    )

    data class Hasil(val keputusan: Keputusan,
                     val emberSasaran: Int = 0)

    /**
     * Nilai keadaan 500ms-an. Urutan: host terbukti tidak
     * sanggup ember mana pun -> ganti calon (manual tetap
     * se-ember di tujuan); Otomatis rasio < 0,7 dan buffer
     * depan < 10 detik -> turun sebelum habis; sudah ember
     * terendah tetapi rasio < 0,6 dan macet terbukti ->
     * ganti calon. Tanpa sampel segmen tidak ada keputusan:
     * tebakan awal ditangani capAwal, bukan hukuman.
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
        if (bolehGanti && k.throughputKbps < AMBANG_HOST_MATI_KBPS &&
            (k.bufferDepanMs < 8_000 || k.bufferingMs > 0))
            return Hasil(Keputusan.GANTI_CALON)
        if (k.mode == Kualitas.OTOMATIS) {
            val lebihRendah = k.tersedia
                .filter { it in Kualitas.EMBER && it < k.emberJalan }
            if (rasio < 0.7 && k.bufferDepanMs < 10_000 &&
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
                rasio < 0.6 && macetTerbukti)
                return Hasil(Keputusan.GANTI_CALON)
        } else {
            // Manual persis: tidak pernah TURUN. Ganti calon
            // se-ember bila throughput jelas di bawah bitrate
            // varian dan macet sudah terbukti, jauh sebelum
            // rebuffer belasan kali seperti kasus HP.
            if (bolehGanti && rasio < 0.6 && macetTerbukti)
                return Hasil(Keputusan.GANTI_CALON)
        }
        return Hasil(Keputusan.TETAP)
    }

    /**
     * Naik ember Otomatis hanya bila buffer depan sehat
     * (>=15 detik), throughput terbukti >=1,5x bitrate ember
     * berikut, dan tidak ada rebuffer 20 detik terakhir.
     * Buffer besar sesaat sesudah macet tidak cukup.
     */
    fun bolehNaik(bufferDepanMs: Long, throughputKbps: Int,
                  bitrateEmberBerikutBps: Long,
                  sejakRebufferTerakhirMs: Long,
                  sampelSegmen: Int): Boolean =
        sampelSegmen >= 3 && bufferDepanMs >= 15_000 &&
            sejakRebufferTerakhirMs >= 20_000 &&
            bitrateEmberBerikutBps > 0 &&
            throughputKbps * 1000L >= bitrateEmberBerikutBps * 3 / 2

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
        val b = pemilih.buildUponParameters()
            .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
            .setMaxVideoSize(
                when (emberMaks) { 1080 -> 1920; 480 -> 854; else -> 1280 },
                when (emberMaks) { 1080 -> 1080; 480 -> 480; else -> 720 })
            .setMaxVideoBitrate(when (emberMaks) {
                1080 -> 4_500_000; 480 -> 1_300_000; else -> 2_100_000
            })
            .setExceedVideoConstraintsIfNecessary(true)
        for (grup in player.currentTracks.groups) {
            if (grup.type != C.TRACK_TYPE_VIDEO) continue
            val indeks = (0 until grup.length).filter {
                val f = grup.getTrackFormat(it)
                val e = Kualitas.ember(f.height, f.width)
                e != null && e <= emberMaks
            }
            if (indeks.isNotEmpty()) {
                b.addOverride(TrackSelectionOverride(
                    grup.mediaTrackGroup, indeks))
                break
            }
        }
        pemilih.parameters = b.build()
    }
}

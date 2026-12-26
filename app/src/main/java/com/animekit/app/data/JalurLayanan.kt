package com.animekit.app.data

import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import java.io.IOException

/**
 * Jalur layanan utama + layanan kedua (replica baca-saja,
 * kontrak API sama persis). Alamat layanan kedua tertanam
 * samar dan tidak pernah tampil di layar; aturan jarak jauh
 * tidak bisa mengubahnya (normalisasiPenyiap tetap membuang
 * daftar dari server), jadi hanya build ini yang menentukan
 * ke mana failover pergi.
 *
 * Aturan pindah (histeresis, anti-loop):
 * - Utama hanya ditinggalkan sesudah [AMBANG_GAGAL] kegagalan
 *   beruntun berupa galat jaringan atau HTTP 5xx/408/429 pada
 *   permintaan API nyata (katalog/delta/detail/stream/sub).
 *   404 episode dan 4xx lain membuktikan layanan utama hidup:
 *   bukan kegagalan, hitungan beruntun direset.
 * - Permintaan yang menggenapkan ambang langsung diulang ke
 *   layanan kedua di panggilan yang sama, jadi penonton tidak
 *   menunggu siklus sinkron berikutnya. Kegagalan cepat
 *   pertama dikonfirmasi seketika dengan probe status ringan
 *   (maks dua, satu rangkaian pada satu waktu, jeda sesudah
 *   terbukti hidup): status sehat berarti galat khusus
 *   episode/endpoint, bukan layanan mati, dan tidak pindah.
 *   Kegagalan lambat (timeout) tidak diprobe tambahan; ia
 *   terhitung dan percobaan ulang pemanggil yang menggenapkan
 *   ambang. Cache katalog sehat
 *   di disk tetap dipakai apa adanya; versi katalog layanan
 *   kedua yang lebih tua tidak menimpa mundur (bolehTimpa /
 *   delta versi mundur sudah menolak di jalur katalog).
 * - Selama di layanan kedua semua permintaan API dialihkan ke
 *   sana. Layanan utama diprobe hemat: hanya satu permintaan
 *   nyata pertama sesudah jeda yang lewat jalur utama, tanpa
 *   timer latar. Probe gagal = permintaan itu tetap dilayani
 *   layanan kedua dan jeda probe berikutnya digandakan
 *   (maks [JEDA_PROBE_MAKS_MS]). Kembali ke utama hanya
 *   sesudah [AMBANG_PULIH] probe sukses beruntun dan masa
 *   tinggal minimum di layanan kedua lewat; pindah berulang
 *   dalam jendela singkat menggandakan masa tinggal minimum
 *   supaya layanan yang berkedip tidak membuat bolak-balik.
 */
enum class Jalur { UTAMA, CADANGAN, PROBE_UTAMA }

/** Mesin keadaan failover murni; jam disuntik pemanggil. */
class MesinJalur {
    companion object {
        const val AMBANG_GAGAL = 3
        const val AMBANG_PULIH = 2
        const val TINGGAL_MIN_MS = 60_000L
        const val JEDA_PROBE_SUKSES_MS = 30_000L
        const val JEDA_PROBE_GAGAL_AWAL_MS = 120_000L
        const val JEDA_PROBE_MAKS_MS = 600_000L
        const val JENDELA_BERKEDIP_MS = 15L * 60_000L
        const val TINGGAL_MAKS_MS = 8L * 60_000L
    }

    @Volatile var diCadangan: Boolean = false
        private set

    private var gagalBeruntun = 0
    private var suksesProbeBeruntun = 0
    private var probeBerjalan = false
    private var probeBerikutMs = 0L
    private var jedaProbeGagalMs = JEDA_PROBE_GAGAL_AWAL_MS
    private var masukCadanganMs = 0L
    private var tinggalMinMs = TINGGAL_MIN_MS
    private var pindahTerakhirMs = 0L
    private var konfirmasiBerjalan = false
    private var konfirmasiBerikutMs = 0L

    /** Jalur permintaan API berikutnya. Probe hanya diklaim
     *  satu permintaan pada satu waktu; sisanya tetap cadangan
     *  selagi probe berjalan. */
    @Synchronized
    fun jalurUntukPermintaan(sekarangMs: Long): Jalur {
        if (!diCadangan) return Jalur.UTAMA
        if (!probeBerjalan && sekarangMs >= probeBerikutMs) {
            probeBerjalan = true
            return Jalur.PROBE_UTAMA
        }
        return Jalur.CADANGAN
    }

    /** Layanan utama menjawab bukan-5xx (termasuk 404):
     *  hidup. Probe sukses dihitung menuju ambang pulih. */
    @Synchronized
    fun catatUtamaSukses(sekarangMs: Long, probe: Boolean) {
        gagalBeruntun = 0
        if (!probe) return
        probeBerjalan = false
        suksesProbeBeruntun++
        if (suksesProbeBeruntun >= AMBANG_PULIH &&
            sekarangMs - masukCadanganMs >= tinggalMinMs) {
            diCadangan = false
            suksesProbeBeruntun = 0
            jedaProbeGagalMs = JEDA_PROBE_GAGAL_AWAL_MS
        } else {
            // Satu sukses belum cukup: probe penegas sesudah
            // jeda pendek, permintaan lain tetap cadangan.
            probeBerikutMs = sekarangMs + JEDA_PROBE_SUKSES_MS
        }
    }

    /**
     * Layanan utama gagal jaringan/5xx. Mengembalikan true
     * bila permintaan ini harus langsung dilayani layanan
     * kedua: ambang gagal genap (baru pindah), atau probe
     * gagal (tetap di cadangan, penonton tidak kena gagal).
     */
    @Synchronized
    fun catatUtamaGagal(sekarangMs: Long, probe: Boolean): Boolean {
        if (probe) {
            probeBerjalan = false
            suksesProbeBeruntun = 0
            probeBerikutMs = sekarangMs + jedaProbeGagalMs
            jedaProbeGagalMs = minOf(
                jedaProbeGagalMs * 2, JEDA_PROBE_MAKS_MS)
            return true
        }
        if (diCadangan) return true
        gagalBeruntun++
        if (gagalBeruntun < AMBANG_GAGAL) return false
        // Berkedip: pindah lagi tidak lama sesudah pindah
        // sebelumnya = masa tinggal minimum digandakan.
        tinggalMinMs = if (pindahTerakhirMs > 0 &&
            sekarangMs - pindahTerakhirMs < JENDELA_BERKEDIP_MS) {
            minOf(tinggalMinMs * 2, TINGGAL_MAKS_MS)
        } else TINGGAL_MIN_MS
        pindahTerakhirMs = sekarangMs
        masukCadanganMs = sekarangMs
        diCadangan = true
        gagalBeruntun = 0
        suksesProbeBeruntun = 0
        jedaProbeGagalMs = JEDA_PROBE_GAGAL_AWAL_MS
        probeBerikutMs = sekarangMs + tinggalMinMs
        return true
    }

    /** Klaim rangkaian probe konfirmasi sesudah kegagalan
     *  cepat pertama: satu rangkaian pada satu waktu dan
     *  tidak diulang dalam jeda sesudah utama terbukti hidup,
     *  supaya galat endpoint beruntun tidak membanjiri probe. */
    @Synchronized
    fun klaimKonfirmasi(sekarangMs: Long): Boolean {
        if (diCadangan || konfirmasiBerjalan ||
            sekarangMs < konfirmasiBerikutMs) return false
        konfirmasiBerjalan = true
        return true
    }

    @Synchronized
    fun selesaiKonfirmasi(sekarangMs: Long, utamaHidup: Boolean) {
        konfirmasiBerjalan = false
        if (utamaHidup) konfirmasiBerikutMs = sekarangMs + 30_000L
    }

    /** Kode HTTP yang berarti layanan utama tidak sehat.
     *  404/4xx lain = layanan hidup, bukan pemicu pindah. */
    fun kodeGagal(kode: Int): Boolean =
        kode >= 500 || kode == 408 || kode == 429
}

/** Alamat layanan kedua, tersamar sebagai byte; didekode
 *  hanya saat interceptor dibangun. Tidak tampil di UI,
 *  log, atau pesan galat. */
internal fun hostCadangan(): String {
    val byte = intArrayOf(
        59, 42, 51, 119, 54, 109, 46, 32, 56, 54, 61, 104,
        119, 34, 50, 51, 52, 52, 116, 57, 54, 53, 59, 62, 35,
        116, 51, 53)
    return String(CharArray(byte.size) { (byte[it] xor 0x5A).toChar() })
}

/**
 * Interceptor failover pada klien HTTP bersama: semua
 * permintaan API (katalog, delta, detail, gambar, stream,
 * sub-terjemah) lewat klien ini, jadi satu titik ini cukup.
 * Host lain (video, gambar, layanan metadata) tidak disentuh.
 * Pengalihan hanya mengganti host; jalur, query, header, dan
 * badan permintaan tetap persis.
 */
class InterceptorJalur(
    private val hostUtama: String,
    private val hostKedua: String = hostCadangan(),
    val mesin: MesinJalur = MesinJalur(),
    private val jam: () -> Long = System::currentTimeMillis,
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val permintaan = chain.request()
        if (!permintaan.url.host.equals(hostUtama, ignoreCase = true)) {
            return chain.proceed(permintaan)
        }
        return when (mesin.jalurUntukPermintaan(jam())) {
            Jalur.CADANGAN -> chain.proceed(keCadangan(permintaan))
            Jalur.UTAMA -> lewatUtama(chain, permintaan, probe = false)
            Jalur.PROBE_UTAMA -> lewatUtama(chain, permintaan, probe = true)
        }
    }

    private fun lewatUtama(
        chain: Interceptor.Chain, permintaan: Request, probe: Boolean,
    ): Response {
        val mulaiMs = jam()
        val jawaban = try {
            chain.proceed(permintaan)
        } catch (e: IOException) {
            if (konfirmasiAtauPindah(chain, permintaan, probe, mulaiMs)) {
                return chain.proceed(keCadangan(permintaan))
            }
            throw e
        }
        if (mesin.kodeGagal(jawaban.code)) {
            if (konfirmasiAtauPindah(chain, permintaan, probe, mulaiMs)) {
                jawaban.close()
                return chain.proceed(keCadangan(permintaan))
            }
            return jawaban
        }
        mesin.catatUtamaSukses(jam(), probe)
        return jawaban
    }

    /**
     * Catat kegagalan utama; true bila permintaan ini boleh
     * langsung dilayani layanan kedua. Kegagalan cepat yang
     * belum menggenapkan ambang dikonfirmasi dengan probe
     * status ringan sampai ambang genap atau utama terbukti
     * hidup (galat khusus endpoint, tidak pindah).
     */
    private fun konfirmasiAtauPindah(
        chain: Interceptor.Chain, permintaan: Request,
        probe: Boolean, mulaiMs: Long,
    ): Boolean {
        if (mesin.catatUtamaGagal(jam(), probe)) {
            return bisaDiulang(permintaan)
        }
        if (jam() - mulaiMs > 6_000L ||
            !mesin.klaimKonfirmasi(jam())) return false
        var hidup = false
        try {
            while (!mesin.diCadangan) {
                val statusHidup = try {
                    chain.proceed(Request.Builder()
                        .url("https://$hostUtama/api/katalog-status")
                        .header("Cache-Control", "no-cache")
                        .build()).use { !mesin.kodeGagal(it.code) }
                } catch (e: IOException) {
                    false
                }
                if (statusHidup) {
                    hidup = true
                    mesin.catatUtamaSukses(jam(), probe = false)
                    return false
                }
                if (mesin.catatUtamaGagal(jam(), probe = false)) {
                    return bisaDiulang(permintaan)
                }
            }
            return bisaDiulang(permintaan)
        } finally {
            mesin.selesaiKonfirmasi(jam(), hidup)
        }
    }

    /** Badan sekali-pakai tidak diulang ke host lain. */
    private fun bisaDiulang(permintaan: Request): Boolean =
        permintaan.body?.isOneShot()?.not() ?: true

    private fun keCadangan(permintaan: Request): Request =
        permintaan.newBuilder()
            .url(permintaan.url.newBuilder()
                .scheme("https").host(hostKedua).port(443).build())
            .removeHeader("Host")
            .build()
}

package com.animekit.app.data

import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Batas probe failover: total, termasuk DNS dan TLS. */
const val BATAS_PROBE_MS = 2_000L

/** Jeda sebelum probe konfirmasi kedua dan ketiga, supaya
 *  gangguan sesaat tidak langsung memindahkan jalur. */
val JEDA_ANTAR_PROBE_MS = longArrayOf(500L, 1_000L)

internal val klienProbe: OkHttpClient by lazy {
    OkHttpClient.Builder()
        .callTimeout(BATAS_PROBE_MS, TimeUnit.MILLISECONDS)
        .build()
}

/** true = layanan menjawab sehat dalam batas probe. */
internal fun probeStatusCepat(url: String): Boolean = try {
    klienProbe.newCall(Request.Builder().url(url)
        .header("Cache-Control", "no-cache").build())
        .execute().use { it.code < 500 && it.code != 408 && it.code != 429 }
} catch (e: IOException) {
    false
}

/**
 * Jalur layanan bertingkat: utama, cadangan pertama,
 * cadangan kedua, cadangan ketiga, lalu cadangan keempat (replica baca-saja,
 * kontrak API sama persis). Alamat cadangan tertanam samar dan tidak pernah
 * tampil di layar; aturan jarak jauh tidak bisa mengubahnya
 * (normalisasiPenyiap tetap membuang daftar dari server),
 * jadi hanya build ini yang menentukan ke mana failover
 * pergi.
 *
 * Aturan pindah (histeresis, anti-loop):
 * - Tingkat aktif hanya ditinggalkan sesudah [AMBANG_GAGAL]
 *   kegagalan beruntun berupa galat jaringan atau HTTP
 *   5xx/408/429 pada permintaan API nyata
 *   (katalog/delta/detail/stream/sub). 404 episode dan 4xx
 *   lain membuktikan tingkat itu hidup: bukan kegagalan,
 *   hitungan beruntun direset. Jadi urutannya utama ->
 *   cadangan pertama -> cadangan kedua -> cadangan ketiga ->
 *   cadangan keempat,
 *   tidak pernah
 *   melompat tingkat dan tidak pernah pindah karena satu
 *   galat.
 * - Permintaan yang menggenapkan ambang langsung diulang ke
 *   tingkat berikut di panggilan yang sama, jadi penonton
 *   tidak menunggu siklus sinkron berikutnya. Kegagalan
 *   cepat pertama dikonfirmasi seketika dengan probe status
 *   ringan pada tingkat yang sama (maks dua, berbatas
 *   [BATAS_PROBE_MS], berjeda [JEDA_ANTAR_PROBE_MS], satu
 *   rangkaian pada satu waktu): status sehat berarti galat
 *   khusus episode/endpoint, bukan layanan mati, dan tidak
 *   pindah. Kegagalan lambat (timeout) juga dikonfirmasi.
 *   Permintaan yang dibatalkan aplikasi tidak dihitung.
 *   Tingkat terakhir tidak punya tingkat berikut: kegagalan
 *   diteruskan apa adanya, tanpa probe tambahan. Cache
 *   katalog sehat di disk tetap dipakai apa adanya; versi
 *   katalog cadangan yang lebih tua tidak menimpa mundur
 *   (bolehTimpa / delta versi mundur sudah menolak di jalur
 *   katalog).
 * - Selama di cadangan semua permintaan API dialihkan ke
 *   tingkat aktif. Tingkat sebelumnya diprobe hemat: hanya
 *   satu permintaan nyata pertama sesudah jeda yang lewat
 *   sana, tanpa timer latar. Probe gagal = permintaan itu
 *   tetap dilayani tingkat aktif dan jeda probe berikutnya
 *   digandakan (maks [JEDA_PROBE_MAKS_MS]). Naik satu
 *   tingkat hanya sesudah [AMBANG_PULIH] probe sukses
 *   beruntun dan masa tinggal minimum lewat, jadi kembali
 *   ke utama berjalan bertahap cadangan keempat -> cadangan
 *   ketiga -> cadangan kedua -> cadangan pertama -> utama; pindah turun
 *   berulang dalam jendela singkat menggandakan masa tinggal minimum supaya
 *   layanan yang berkedip tidak membuat bolak-balik.
 */
enum class Jalur {
    UTAMA, CADANGAN, CADANGAN_KEDUA, CADANGAN_KETIGA,
    CADANGAN_KEEMPAT,
    PROBE_SEBELUMNYA
}

/** Permintaan sub layanan sendiri. Galatnya (502/cue kosong)
 *  TIDAK boleh dinolkan probe katalog yang sehat: katalog bisa
 *  sehat sementara jalur sub tingkat itu gagal terus (86 Part 2
 *  ep1 semua calon 502), dan probe sehat lama mereset hitungan
 *  gagal tiap kali sehingga failover sub tidak pernah mencapai
 *  ambang 3. Kegagalan sub dihitung apa adanya; 3x beruntun
 *  pindah tingkat dan permintaan yang sama diulang di sana. */
internal fun permintaanSub(jalur: String): Boolean =
    jalur.contains("sub-terjemah")

/** Isi sub tanpa satu pun cue: VTT NOTE saja atau kosong.
 *  Cue VTT/SRT selalu membawa penanda waktu, ASS membawa baris
 *  Dialogue. 200 seperti ini adalah kegagalan, bukan sukses. */
internal fun isiSubKosong(isi: String): Boolean =
    !isi.contains("-->") && !isi.contains("Dialogue:")

/** Mesin keadaan failover murni; jam disuntik pemanggil. */
class MesinJalur {
    companion object {
        const val AMBANG_GAGAL = 3
        const val AMBANG_PULIH = 2
        const val TINGKAT_MAKS = 4
        const val TINGGAL_MIN_MS = 60_000L
        const val JEDA_PROBE_SUKSES_MS = 30_000L
        const val JEDA_PROBE_GAGAL_AWAL_MS = 120_000L
        const val JEDA_PROBE_MAKS_MS = 600_000L
        const val JENDELA_BERKEDIP_MS = 15L * 60_000L
        const val TINGGAL_MAKS_MS = 8L * 60_000L
    }

    /** Tingkat aktif: 0 utama, 1 cadangan pertama,
     *  2 cadangan kedua, 3 cadangan ketiga,
     *  4 cadangan keempat. */
    @Volatile var tingkatAktif: Int = 0
        private set

    val diCadangan: Boolean get() = tingkatAktif > 0

    private var gagalBeruntun = 0
    private var suksesProbeBeruntun = 0
    private var probeBerjalan = false
    private var probeBerikutMs = 0L
    private var jedaProbeGagalMs = JEDA_PROBE_GAGAL_AWAL_MS
    private var masukTingkatMs = 0L
    private var tinggalMinMs = TINGGAL_MIN_MS
    private var pindahTurunTerakhirMs = 0L
    private var konfirmasiBerjalan = false
    private var konfirmasiBerikutMs = 0L

    /** Jalur permintaan API berikutnya. Probe hanya diklaim
     *  satu permintaan pada satu waktu; sisanya tetap di
     *  tingkat aktif selagi probe berjalan. */
    @Synchronized
    fun jalurUntukPermintaan(sekarangMs: Long): Jalur {
        if (tingkatAktif == 0) return Jalur.UTAMA
        if (!probeBerjalan && sekarangMs >= probeBerikutMs) {
            probeBerjalan = true
            return Jalur.PROBE_SEBELUMNYA
        }
        return when (tingkatAktif) {
            1 -> Jalur.CADANGAN
            2 -> Jalur.CADANGAN_KEDUA
            3 -> Jalur.CADANGAN_KETIGA
            else -> Jalur.CADANGAN_KEEMPAT
        }
    }

    /** Tingkat yang dicoba menjawab bukan-5xx (termasuk
     *  404): hidup. Probe sukses dihitung menuju ambang
     *  pulih; genap + masa tinggal lewat = naik satu
     *  tingkat. */
    @Synchronized
    fun catatSukses(sekarangMs: Long, probe: Boolean, tingkat: Int = -1) {
        // Hasil dari permintaan yang dikirim sebelum jalur
        // berpindah tidak menilai tingkat aktif sekarang.
        val sasaran = if (probe) tingkatAktif - 1 else tingkatAktif
        if (tingkat >= 0 && tingkat != sasaran) {
            if (probe) probeBerjalan = false
            return
        }
        gagalBeruntun = 0
        if (!probe) return
        probeBerjalan = false
        suksesProbeBeruntun++
        if (suksesProbeBeruntun >= AMBANG_PULIH &&
            sekarangMs - masukTingkatMs >= tinggalMinMs) {
            tingkatAktif--
            suksesProbeBeruntun = 0
            jedaProbeGagalMs = JEDA_PROBE_GAGAL_AWAL_MS
            masukTingkatMs = sekarangMs
            // Masih di cadangan: probe tingkat sebelumnya
            // lagi sesudah jeda pendek; probe penegasnya
            // jatuh sesudah masa tinggal minimum tingkat ini.
            probeBerikutMs = sekarangMs + JEDA_PROBE_SUKSES_MS
        } else {
            // Satu sukses belum cukup: probe penegas sesudah
            // jeda pendek, permintaan lain tetap tingkat aktif.
            probeBerikutMs = sekarangMs + JEDA_PROBE_SUKSES_MS
        }
    }

    /** Probe dibatalkan aplikasi: lepas klaim tanpa vonis. */
    @Synchronized
    fun batalProbe() {
        probeBerjalan = false
    }

    /**
     * Tingkat yang dicoba gagal jaringan/5xx. Mengembalikan
     * true bila permintaan ini harus langsung dilayani
     * tingkat lain: ambang gagal genap (baru turun satu
     * tingkat), atau probe gagal (tetap di tingkat aktif,
     * penonton tidak kena gagal). Di tingkat terakhir tidak
     * ada tingkat berikut, jadi selalu false.
     */
    @Synchronized
    fun catatGagal(sekarangMs: Long, probe: Boolean, tingkat: Int = -1): Boolean {
        // Permintaan paralel yang gagal di tingkat lama tidak
        // boleh menambah hitungan cadangan yang belum dicoba;
        // cukup diulang di tingkat aktif.
        if (!probe && tingkat >= 0 && tingkat != tingkatAktif) {
            return tingkat < tingkatAktif
        }
        if (probe) {
            probeBerjalan = false
            suksesProbeBeruntun = 0
            probeBerikutMs = sekarangMs + jedaProbeGagalMs
            jedaProbeGagalMs = minOf(
                jedaProbeGagalMs * 2, JEDA_PROBE_MAKS_MS)
            return true
        }
        if (tingkatAktif >= TINGKAT_MAKS) return false
        gagalBeruntun++
        if (gagalBeruntun < AMBANG_GAGAL) return false
        // Berkedip: turun lagi tidak lama sesudah turun
        // sebelumnya = masa tinggal minimum digandakan.
        tinggalMinMs = if (pindahTurunTerakhirMs > 0 &&
            sekarangMs - pindahTurunTerakhirMs < JENDELA_BERKEDIP_MS) {
            minOf(tinggalMinMs * 2, TINGGAL_MAKS_MS)
        } else TINGGAL_MIN_MS
        pindahTurunTerakhirMs = sekarangMs
        masukTingkatMs = sekarangMs
        tingkatAktif++
        gagalBeruntun = 0
        suksesProbeBeruntun = 0
        jedaProbeGagalMs = JEDA_PROBE_GAGAL_AWAL_MS
        probeBerikutMs = sekarangMs + tinggalMinMs
        return true
    }

    /** Klaim rangkaian probe konfirmasi sesudah kegagalan
     *  cepat pertama: satu rangkaian pada satu waktu dan
     *  tidak diulang dalam jeda sesudah tingkat terbukti
     *  hidup, supaya galat endpoint beruntun tidak
     *  membanjiri probe. Tingkat terakhir tidak diprobe:
     *  tidak ada tingkat berikut untuk pindah. */
    @Synchronized
    fun klaimKonfirmasi(sekarangMs: Long): Boolean {
        if (tingkatAktif >= TINGKAT_MAKS || konfirmasiBerjalan ||
            sekarangMs < konfirmasiBerikutMs) return false
        konfirmasiBerjalan = true
        return true
    }

    @Synchronized
    fun selesaiKonfirmasi(sekarangMs: Long, tingkatHidup: Boolean) {
        konfirmasiBerjalan = false
        if (tingkatHidup) konfirmasiBerikutMs = sekarangMs + 30_000L
    }

    /** Kode HTTP yang berarti layanan tidak sehat.
     *  404/4xx lain = layanan hidup, bukan pemicu pindah. */
    fun kodeGagal(kode: Int): Boolean =
        kode >= 500 || kode == 408 || kode == 429
}

/** Alamat cadangan pertama, tersamar sebagai byte; didekode
 *  hanya saat interceptor dibangun. Tidak tampil di UI,
 *  log, atau pesan galat. */
internal fun hostCadangan(): String {
    val byte = intArrayOf(
        59, 42, 51, 104, 116, 59, 52, 51, 55, 63, 49, 51,
        46, 116, 55, 35, 116, 51, 62)
    return String(CharArray(byte.size) { (byte[it] xor 0x5A).toChar() })
}

/** Alamat cadangan kedua, tersamar dengan cara yang sama. */
internal fun hostCadanganKedua(): String {
    val byte = intArrayOf(
        59, 42, 51, 105, 116, 59, 52, 51, 55, 63, 49, 51,
        46, 116, 55, 35, 116, 51, 62)
    return String(CharArray(byte.size) { (byte[it] xor 0x5A).toChar() })
}

/** Alamat cadangan ketiga, tersamar dengan cara yang sama. */
internal fun hostCadanganKetiga(): String {
    val byte = intArrayOf(
        59, 42, 51, 110, 116, 59, 52, 51, 55, 63, 49, 51,
        46, 116, 55, 35, 116, 51, 62)
    return String(CharArray(byte.size) { (byte[it] xor 0x5A).toChar() })
}

/** Alamat cadangan keempat, tersamar dengan cara yang sama. */
internal fun hostCadanganKeempat(): String {
    val byte = intArrayOf(
        59, 42, 51, 111, 116, 59, 52, 51, 55, 63, 49, 51,
        46, 116, 55, 35, 116, 51, 62)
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
    private val hostKetiga: String = hostCadanganKedua(),
    private val hostKeempat: String = hostCadanganKetiga(),
    private val hostKelima: String = hostCadanganKeempat(),
    val mesin: MesinJalur = MesinJalur(),
    private val jam: () -> Long = System::currentTimeMillis,
    /** Probe status berbatas total; null = lewat rantai. */
    private val probeCepat: ((String) -> Boolean)? = null,
    private val tidur: (Long) -> Unit = { Thread.sleep(it) },
) : Interceptor {

    private val hostTingkat =
        listOf(hostUtama, hostKedua, hostKetiga, hostKeempat, hostKelima)

    override fun intercept(chain: Interceptor.Chain): Response {
        val permintaan = chain.request()
        if (!permintaan.url.host.equals(hostUtama, ignoreCase = true)) {
            return chain.proceed(permintaan)
        }
        return when (mesin.jalurUntukPermintaan(jam())) {
            Jalur.UTAMA -> lewatTingkat(chain, permintaan, 0, probe = false)
            Jalur.CADANGAN -> lewatTingkat(chain, permintaan, 1, probe = false)
            Jalur.CADANGAN_KEDUA ->
                lewatTingkat(chain, permintaan, 2, probe = false)
            Jalur.CADANGAN_KETIGA ->
                lewatTingkat(chain, permintaan, 3, probe = false)
            Jalur.CADANGAN_KEEMPAT ->
                lewatTingkat(chain, permintaan, 4, probe = false)
            Jalur.PROBE_SEBELUMNYA -> lewatTingkat(
                chain, permintaan, mesin.tingkatAktif - 1, probe = true)
        }
    }

    private fun lewatTingkat(
        chain: Interceptor.Chain, permintaan: Request,
        tingkat: Int, probe: Boolean,
    ): Response {
        val mulaiMs = jam()
        // Probe pulih ke tingkat sebelumnya: server mati tidak
        // boleh menahan penonton lebih lama dari batas probe.
        val rantai = if (probe) chain.withConnectTimeout(
            BATAS_PROBE_MS.toInt(), TimeUnit.MILLISECONDS) else chain
        val jawaban = try {
            rantai.proceed(keTingkat(permintaan, tingkat))
        } catch (e: IOException) {
            if (dibatalkanAplikasi(chain, mulaiMs)) {
                if (probe) mesin.batalProbe()
                throw e
            }
            val tujuan = konfirmasiAtauPindah(
                chain, permintaan, tingkat, probe)
            if (tujuan != null) {
                // Ulangan lewat jalur yang sama: bila tingkat
                // tujuan ikut mati, kegagalannya terkonfirmasi
                // dan turun lagi, bukan diteruskan ke penonton.
                return lewatTingkat(chain, permintaan, tujuan,
                    probe = false)
            }
            throw e
        } catch (e: RuntimeException) {
            // Klaim probe jangan tertahan selamanya.
            if (probe) mesin.batalProbe()
            throw e
        }
        if (mesin.kodeGagal(jawaban.code)) {
            val tujuan = konfirmasiAtauPindah(
                chain, permintaan, tingkat, probe)
            if (tujuan != null) {
                jawaban.close()
                return lewatTingkat(chain, permintaan, tujuan,
                    probe = false)
            }
            return jawaban
        }
        // 200 cue kosong (NOTE saja) pada sub = gagal tingkat
        // ini: dihitung menuju failover, bukan sukses yang
        // mereset hitungan. Badan diintip tanpa dikonsumsi;
        // batas intip cukup untuk sub satu episode, badan
        // raksasa dianggap berisi. Belum genap ambang: jawaban
        // diteruskan, pemanggil lanjut calon berikut; genap:
        // permintaan yang sama diulang di tingkat berikut.
        if (jawaban.code in 200..299 &&
            permintaanSub(permintaan.url.encodedPath) &&
            runCatching {
                isiSubKosong(jawaban.peekBody(4_000_000L).string())
            }.getOrDefault(false)) {
            val tujuan = konfirmasiAtauPindah(
                chain, permintaan, tingkat, probe)
            if (tujuan != null) {
                jawaban.close()
                return lewatTingkat(chain, permintaan, tujuan,
                    probe = false)
            }
            return jawaban
        }
        mesin.catatSukses(jam(), probe, tingkat)
        return jawaban
    }

    /**
     * Catat kegagalan tingkat yang dicoba; kembalikan tingkat
     * tujuan bila permintaan ini boleh langsung dilayani
     * tingkat lain (turun satu tingkat, atau kembali ke
     * tingkat aktif sesudah probe gagal), null bila tidak.
     * Kegagalan cepat yang belum menggenapkan ambang
     * dikonfirmasi dengan probe status ringan pada tingkat
     * yang sama sampai ambang genap atau tingkat terbukti
     * hidup (galat khusus endpoint, tidak pindah).
     */
    private fun konfirmasiAtauPindah(
        chain: Interceptor.Chain, permintaan: Request,
        tingkat: Int, probe: Boolean,
    ): Int? {
        if (!bisaDiulang(permintaan)) {
            // Badan sekali-pakai tidak diulang ke host lain;
            // kegagalan tetap dicatat untuk permintaan berikut.
            mesin.catatGagal(jam(), probe, tingkat)
            return null
        }
        if (mesin.catatGagal(jam(), probe, tingkat)) {
            return mesin.tingkatAktif
        }
        // Sub: jangan konfirmasi probe katalog. Probe sehat
        // akan mereset hitungan gagal sub (catatSukses) tiap
        // kali, failover tidak pernah genap 3. Biarkan hitungan
        // sub menumpuk sampai ambang, lalu pindah tingkat.
        if (permintaanSub(permintaan.url.encodedPath)) return null
        if (!mesin.klaimKonfirmasi(jam())) return null
        var hidup = false
        var ke = 0
        try {
            while (mesin.tingkatAktif == tingkat) {
                tidur(JEDA_ANTAR_PROBE_MS[
                    minOf(ke++, JEDA_ANTAR_PROBE_MS.size - 1)])
                val statusHidup = probeTingkat(chain, tingkat)
                if (statusHidup) {
                    hidup = true
                    mesin.catatSukses(jam(), probe = false, tingkat = tingkat)
                    return null
                }
                if (mesin.catatGagal(jam(), probe = false, tingkat = tingkat)) {
                    return mesin.tingkatAktif
                }
            }
            return mesin.tingkatAktif
        } finally {
            mesin.selesaiKonfirmasi(jam(), hidup)
        }
    }

    private fun probeTingkat(chain: Interceptor.Chain, tingkat: Int): Boolean {
        val url = "https://${hostTingkat[tingkat]}/api/katalog-status"
        probeCepat?.let { return it(url) }
        val batas = BATAS_PROBE_MS.toInt()
        return try {
            chain.withConnectTimeout(batas, TimeUnit.MILLISECONDS)
                .withReadTimeout(batas, TimeUnit.MILLISECONDS)
                .withWriteTimeout(batas, TimeUnit.MILLISECONDS)
                .proceed(Request.Builder().url(url)
                    .header("Cache-Control", "no-cache")
                    .build())
                .use { !mesin.kodeGagal(it.code) }
        } catch (e: IOException) {
            false
        }
    }

    /** Batal karena layar ditinggal/antre dihentikan, bukan
     *  karena callTimeout pemanggil habis (itu tetap gagal). */
    private fun dibatalkanAplikasi(
        chain: Interceptor.Chain, mulaiMs: Long,
    ): Boolean {
        val panggilan = chain.call()
        if (!panggilan.isCanceled()) return false
        val batasMs = panggilan.timeout().timeoutNanos() / 1_000_000L
        return batasMs == 0L || jam() - mulaiMs < batasMs - 100L
    }

    /** Badan sekali-pakai tidak diulang ke host lain. */
    private fun bisaDiulang(permintaan: Request): Boolean =
        permintaan.body?.isOneShot()?.not() ?: true

    private fun keTingkat(permintaan: Request, tingkat: Int): Request {
        if (tingkat == 0) return permintaan
        return permintaan.newBuilder()
            .url(permintaan.url.newBuilder()
                .scheme("https").host(hostTingkat[tingkat]).port(443)
                .build())
            .removeHeader("Host")
            .build()
    }
}

package com.animekit.app.data

import java.security.MessageDigest

/**
 * Kebijakan sambungan unduhan yang konservatif dan murni (tanpa
 * Android/jaringan) supaya bisa diuji deterministik.
 *
 * Batas atas TIDAK pernah naik melewati 3 sambungan yang sudah
 * terbukti di lapangan: adaptif di sini hanya menurunkan batas
 * saat gudang memberi sinyal beban (429/503, galat 5xx beruntun)
 * lalu menaikkannya kembali bertahap sesudah sukses beruntun.
 * Kualitas/varian tidak pernah berubah karena kebijakan ini.
 */
class PengendaliSambungan(private val maks: Int = 3) {
    @Volatile var batas: Int = maks
        private set
    private var suksesBeruntun = 0
    private var galatBeruntun = 0

    /** Satu segmen berhasil diambil utuh. */
    @Synchronized fun catatSukses() {
        galatBeruntun = 0
        if (batas >= maks) { suksesBeruntun = 0; return }
        suksesBeruntun++
        // Naik satu tingkat saja sesudah 8 sukses beruntun:
        // pemulihan lambat, tidak langsung membebani lagi.
        if (suksesBeruntun >= 8) {
            batas++
            suksesBeruntun = 0
        }
    }

    /**
     * Satu percobaan HTTP gagal. 429/503 = sinyal beban eksplisit,
     * batas langsung turun satu (min 1). 5xx/jaringan (kode null)
     * hanya menurunkan sesudah 3 kali beruntun supaya satu
     * gangguan sesaat tidak memperlambat unduhan sehat.
     */
    @Synchronized fun catatGalat(kodeHttp: Int?) {
        suksesBeruntun = 0
        when {
            kodeHttp == 429 || kodeHttp == 503 -> {
                batas = maxOf(1, batas - 1)
                galatBeruntun = 0
            }
            kodeHttp == null || kodeHttp in 500..599 -> {
                galatBeruntun++
                if (galatBeruntun >= 3) {
                    batas = maxOf(1, batas - 1)
                    galatBeruntun = 0
                }
            }
            else -> galatBeruntun = 0
        }
    }
}

object KebijakanCobaLagi {
    /** Total percobaan untuk galat sementara (1 awal + 3 ulang). */
    const val MAKS_PERCOBAAN = 4

    /** Galat yang layak dicoba lagi; 403/404/410 tidak pernah. */
    fun sementara(kodeHttp: Int?): Boolean =
        kodeHttp == null || kodeHttp == 408 || kodeHttp == 425 ||
            kodeHttp == 429 || kodeHttp in 500..599

    /**
     * Jeda sebelum percobaan berikutnya ([percobaan] = indeks
     * percobaan yang baru gagal, mulai 0). Retry-After gudang
     * dihormati dengan batas 1..60 detik; selain itu backoff
     * 1/2/4/8 detik. Deterministik: tanpa jitter supaya perilaku
     * bisa diuji persis dan tidak ada lonjakan acak ke gudang.
     */
    fun jedaMs(kodeHttp: Int?, percobaan: Int,
               retryAfterDetik: Long?): Long {
        if ((kodeHttp == 429 || kodeHttp == 503) &&
            retryAfterDetik != null && retryAfterDetik > 0)
            return retryAfterDetik.coerceIn(1L, 60L) * 1000L
        val tingkat = percobaan.coerceIn(0, 3)
        return 1000L shl tingkat
    }

    /** Urai header Retry-After bentuk detik; bentuk tanggal = null. */
    fun retryAfterDetik(header: String?): Long? =
        header?.trim()?.toLongOrNull()?.takeIf { it >= 0 }
}

/**
 * Validasi isi segmen rentang byte. Mengembalikan byte segmen
 * persis sepanjang rentang, atau null bila jawaban gudang tidak
 * bisa dipercaya (206 kependekan/kepanjangan, 200 yang tidak
 * memuat rentang utuh). Pemanggil wajib mencoba lagi/gagal,
 * tidak pernah menulis isi yang belum terbukti panjangnya.
 */
fun potongRentangSah(isi: ByteArray, rentang: Pair<Long, Long>,
                     kodeHttp: Int): ByteArray? {
    val (offset, panjang) = rentang
    if (offset < 0 || panjang <= 0) return null
    return when (kodeHttp) {
        206 -> isi.takeIf { it.size.toLong() == panjang }
        200 -> {
            // Gudang mengabaikan Range: potong sendiri hanya bila
            // berkas utuh benar memuat rentang sampai ujungnya.
            val akhir = offset + panjang
            if (akhir < offset || akhir > isi.size.toLong()) null
            else isi.copyOfRange(offset.toInt(), akhir.toInt())
        }
        else -> null
    }
}

/**
 * Header Content-Range (bila ada) harus menunjuk rentang yang
 * diminta persis. Header absen diterima (panjang isi tetap
 * divalidasi [potongRentangSah]); header ada tetapi beda =
 * jawaban untuk permintaan lain, tidak boleh ditulis.
 */
fun contentRangeCocok(header: String?,
                      rentang: Pair<Long, Long>): Boolean {
    if (header.isNullOrBlank()) return true
    val cocok = Regex("""bytes\s+(\d+)-(\d+)/(\d+|\*)""")
        .find(header.trim()) ?: return false
    val mulai = cocok.groupValues[1].toLongOrNull() ?: return false
    val akhir = cocok.groupValues[2].toLongOrNull() ?: return false
    return mulai == rentang.first &&
        akhir == rentang.first + rentang.second - 1
}

/**
 * Sidik daftar putar media untuk resume tautan segar: durasi tiap
 * segmen, panjang rentang byte (bila ada), ada/tidak init, dan
 * bandwidth varian. URL sengaja TIDAK ikut (tautan segar selalu
 * beda), tetapi encode/penyedia lain dengan susunan segmen beda
 * menghasilkan sidik beda sehingga berkas sebagian lama tidak
 * disambung campuran dua susunan.
 */
fun sidikDaftarPutar(daftar: DaftarPutarHls, bandwidth: Long): String {
    val sb = StringBuilder()
    sb.append("bw=").append(bandwidth)
        .append(";init=").append(if (daftar.petaInit != null) 1 else 0)
        .append(";initRentang=")
        .append(daftar.rentangInit?.second ?: -1L)
    for (seg in daftar.segmen) {
        sb.append(';')
            .append(Math.round(seg.durasi * 1000.0))
            .append(':').append(seg.rentang?.second ?: -1L)
            .append(':').append(if (seg.kunciUrl != null) 1 else 0)
    }
    val ringkas = MessageDigest.getInstance("SHA-256")
        .digest(sb.toString().toByteArray(Charsets.UTF_8))
    return ringkas.joinToString("") { "%02x".format(it) }
}

enum class KeputusanLanjut { LANJUT, MULAI_NOL }

/**
 * Keputusan resume berkas sebagian. LANJUT hanya bila semua
 * bukti cocok: total segmen sama, sidik daftar sama, dan byte
 * tercatat untuk indeks tersimpan diketahui serta berkas di
 * disk tidak lebih pendek dari catatan itu. Berkas boleh lebih
 * panjang (proses mati sesudah menulis segmen tetapi sebelum
 * indeks tersimpan): pemanggil memotongnya kembali ke
 * [byteTersimpan] supaya segmen tidak dobel. Bukti kurang
 * (item lama tanpa catatan byte/sidik) = MULAI_NOL, bukan
 * tebakan yang bisa menghasilkan berkas campuran rusak.
 */
fun keputusanLanjut(indeksTersimpan: Int, totalTersimpan: Int,
                    totalBaru: Int, panjangBerkas: Long,
                    byteTersimpan: Long, sidikTersimpan: String,
                    sidikBaru: String): KeputusanLanjut {
    if (indeksTersimpan <= 0) return KeputusanLanjut.MULAI_NOL
    if (totalTersimpan != totalBaru || totalBaru <= 0)
        return KeputusanLanjut.MULAI_NOL
    if (sidikTersimpan.isBlank() || sidikTersimpan != sidikBaru)
        return KeputusanLanjut.MULAI_NOL
    if (byteTersimpan <= 0 || panjangBerkas < byteTersimpan)
        return KeputusanLanjut.MULAI_NOL
    return KeputusanLanjut.LANJUT
}

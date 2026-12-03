package com.animekit.app.sumber

import java.util.Locale

/**
 * Penggabung judul antar sumber — satu anime yang sama di beberapa situs
 * hanya tampil SATU kartu di daftar beranda dan hasil cari.
 *
 * ATURAN GABUNG (kunci penggabungan judul):
 * 1. Judul dihurufkecilkan (Locale.ROOT).
 * 2. Penanda musim/bagian diseragamkan: "Season 2", "S2", "2nd Season",
 *    "Season ke-2" -> "season 2"; "Part 2", "2nd Part" -> "part 2".
 *    Angka telanjang (mis. "Show 2") TIDAK dianggap musim — terlalu ambigu,
 *    bisa jadi bagian dari nama (mis. "86").
 * 3. "&" menjadi " dan " (situs menulis "A & B" atau "A dan B").
 * 4. Kata pengganggu dihapus: "batch", "sub indo", "subtitle indonesia".
 * 5. Tahun (19xx/20xx) diambil dari judul. Tahun yang BERBEDA = judul
 *    BERBEDA ("Show (2024)" vs "Show (2023)" tidak digabung, bisa jadi
 *    remake). Judul TANPA tahun boleh bergabung dengan kelompok yang hanya
 *    punya SATU tahun (situs tidak konsisten menulis tahun); bila satu
 *    kelompok dasar punya dua tahun berbeda atau lebih, judul tanpa tahun
 *    ikut kelompok tahun yang variannya paling banyak (seri -> tahun terbaru).
 * 6. Sisa tanda baca dibuang, spasi diringkas.
 * 7. Kunci kelompok = "dasar|musim|bagian" (musim/bagian kosong bila tidak
 *    ada). Tahun disimpan terpisah sebagai subkelompok (aturan 5).
 *
 * CATATAN: kunci memakai "|" sebagai pemisah. Judul yang mengandung "|"
 * tidak mungkin lolos normalisasi (tanda baca dibuang di langkah 6).
 */

/** Satu varian judul dari satu sumber (masukan penggabungan). */
data class VarianJudul(
    val sumber: Sumber,
    val judul: Judul
)

/** Satu kartu gabungan: judul yang ditampilkan + semua varian asalnya. */
data class JudulGabungan(
    val judul: Judul,
    val varian: List<VarianJudul>,
    val tahun: Int?
)

/** Uraian judul yang sudah dinormalisasi (fungsi murni, bisa diuji). */
private data class Uraian(
    val dasar: String,
    val musim: String,
    val bagian: String,
    val tahun: Int?
)

/** Kunci kelompok judul (tanpa tahun) — "dasar|musim|bagian". */
fun kunciKelompok(judul: String): String {
    val u = uraiJudul(judul)
    return "${u.dasar}|${u.musim}|${u.bagian}"
}

/** Tahun judul (19xx/20xx) atau null bila tidak tertulis. */
fun tahunDariJudul(judul: String): Int? = uraiJudul(judul).tahun

/**
 * Gabung daftar varian (sudah urut prioritas sumber) menjadi kartu-kartu.
 * Urutan keluar = urutan kemunculan pertama tiap kelompok di masukan;
 * varian pertama tiap kartu = sumber prioritas tertinggi.
 */
fun gabungJudul(masukan: List<VarianJudul>): List<JudulGabungan> {
    // Langkah 1: kelompokkan per (kelompok, tahun), jaga urutan kemunculan.
    val perKelompok = LinkedHashMap<String, LinkedHashMap<Int?, MutableList<VarianJudul>>>()
    for (v in masukan) {
        val u = uraiJudul(v.judul.judul)
        val kelompok = "${u.dasar}|${u.musim}|${u.bagian}"
        perKelompok.getOrPut(kelompok) { LinkedHashMap() }
            .getOrPut(u.tahun) { mutableListOf() }.add(v)
    }
    // Langkah 2: dalam satu kelompok, satukan entri tanpa tahun (aturan 5).
    val hasil = mutableListOf<JudulGabungan>()
    for ((kelompok, perTahun) in perKelompok) {
        val tanpaTahun = perTahun.remove(null) ?: emptyList()
        val bertahun = perTahun.entries.toList() // urutan kemunculan tahun
        if (bertahun.size <= 1) {
            val tahun = bertahun.firstOrNull()?.key
            val varian = (bertahun.firstOrNull()?.value.orEmpty() + tanpaTahun)
            hasil.add(kartuDari(varian, kelompok, tahun))
        } else {
            // Beberapa tahun berbeda: tiap tahun kartunya sendiri; entri
            // tanpa tahun ikut kelompok tahun yang variannya paling banyak
            // (seri -> tahun terbaru).
            val pemenang = bertahun.maxWithOrNull(
                compareBy<Map.Entry<Int?, List<VarianJudul>>> { it.value.size }
                    .thenBy { it.key ?: 0 }
            )!!
            for ((tahun, varian) in bertahun) {
                val semua = if (tahun == pemenang.key) varian + tanpaTahun else varian
                hasil.add(kartuDari(semua, kelompok, tahun))
            }
        }
    }
    return hasil
}

/** Bentuk satu kartu gabungan dari varian-variannya (sudah urut prioritas). */
private fun kartuDari(
    varian: List<VarianJudul>,
    kelompok: String,
    tahun: Int?
): JudulGabungan {
    val utama = varian.first()
    val poster = varian.firstNotNullOfOrNull { it.judul.poster }
    val judul = Judul(
        id = idGabungan(kelompok, tahun),
        judul = utama.judul.judul,
        poster = poster,
        alamat = utama.judul.alamat,
        info = utama.judul.info
    )
    return JudulGabungan(judul, varian, tahun)
}

/**
 * ID kartu gabungan — stabil dari kuncinya, jadi favorit/riwayat yang
 * menyimpan kartu ini tetap ketemu sesudah aplikasi dibuka lagi.
 * Spasi diganti "_" (kunci tidak pernah mengandung "_" — tanda baca
 * dibuang saat normalisasi, jadi penggantian ini bisa dibalik).
 */
fun idGabungan(kelompok: String, tahun: Int?): String {
    val penuh = kelompok + (tahun?.let { "|tahun $it" } ?: "")
    return "gabung:" + penuh.replace(' ', '_')
}

/** Kelompok ("dasar|musim|bagian") dari ID kartu gabungan; null bila bukan kartu gabungan. */
fun kelompokDariId(id: String): String? {
    if (!id.startsWith("gabung:")) return null
    val isi = id.removePrefix("gabung:").replace('_', ' ')
    return isi.substringBefore("|tahun").trim()
}

/** Tahun dari ID kartu gabungan; null bila bukan kartu gabungan atau tanpa tahun. */
fun tahunDariId(id: String): Int? {
    if (!id.startsWith("gabung:")) return null
    val isi = id.removePrefix("gabung:").replace('_', ' ')
    return Regex("""\|tahun (\d+)""").find(isi)?.groupValues?.get(1)?.toIntOrNull()
}

/** Urai judul mentah menjadi dasar + musim + bagian + tahun (lihat aturan di atas). */
private fun uraiJudul(judul: String): Uraian {
    var teks = judul.lowercase(Locale.ROOT)
    teks = teks.replace("&", " dan ")
    // Musim -> "season N".
    teks = Regex("""season\s*ke-?\s*(\d+)""").replace(teks) { " season ${it.groupValues[1]} " }
    teks = Regex("""(\d+)(?:st|nd|rd|th)\s+season""").replace(teks) { " season ${it.groupValues[1]} " }
    teks = Regex("""season\s*(\d+)""").replace(teks) { " season ${it.groupValues[1]} " }
    teks = Regex("""\bs(\d+)\b""").replace(teks) { " season ${it.groupValues[1]} " }
    // Bagian -> "part N".
    teks = Regex("""part\s*ke-?\s*(\d+)""").replace(teks) { " part ${it.groupValues[1]} " }
    teks = Regex("""(\d+)(?:st|nd|rd|th)\s+part""").replace(teks) { " part ${it.groupValues[1]} " }
    teks = Regex("""part\s*(\d+)""").replace(teks) { " part ${it.groupValues[1]} " }
    // Kata pengganggu.
    teks = Regex("""\bsubtitle indonesia\b""").replace(teks, " ")
    teks = Regex("""\bsub indo\b""").replace(teks, " ")
    teks = Regex("""\bbatch\b""").replace(teks, " ")
    // Tahun: kemunculan pertama 19xx/20xx.
    var tahun: Int? = null
    Regex("""\b(?:19|20)\d{2}\b""").find(teks)?.let {
        tahun = it.value.toInt()
        teks = teks.replaceRange(it.range, " ")
    }
    // Buang tanda baca, ringkas spasi.
    teks = teks.replace(Regex("""[^\p{L}\p{N} ]"""), " ")
    teks = teks.replace(Regex("""\s+"""), " ").trim()
    // Tarik token musim/bagian keluar dari dasar.
    var musim = ""
    Regex("""\bseason (\d+)""").find(teks)?.let {
        musim = "season ${it.groupValues[1]}"
        teks = teks.replaceRange(it.range, " ")
    }
    var bagian = ""
    Regex("""\bpart (\d+)""").find(teks)?.let {
        bagian = "part ${it.groupValues[1]}"
        teks = teks.replaceRange(it.range, " ")
    }
    teks = teks.replace(Regex("""\s+"""), " ").trim()
    return Uraian(teks, musim, bagian, tahun)
}

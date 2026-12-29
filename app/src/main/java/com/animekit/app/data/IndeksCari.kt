package com.animekit.app.data

/**
 * Indeks teks Cari lokal: satu entri ternormalisasi per judul
 * (judul+romaji+genre+label genre bahasa aplikasi), disusun
 * sekali per katalog. Delta katalog hanya mengganti objek
 * judul yang berubah, jadi entri judul yang sama persis
 * (referensi sama dari cache, atau field cari sama sesudah
 * katalog penuh) dipakai ulang; hanya judul baru/berubah
 * yang diindeks ulang. Ganti bahasa aplikasi mengindeks
 * ulang karena label genre ikut berubah.
 */
class IndeksCari {
    private var bahasa: String = ""
    private var entri: Map<Int, Pair<Judul, EntriCari>> = emptyMap()

    @Synchronized
    fun perbarui(
        daftar: List<Judul>, bahasa: String,
        labelGenre: (String) -> String,
    ): Map<Int, EntriCari> {
        val lama = if (bahasa == this.bahasa) entri else emptyMap()
        val baru = HashMap<Int, Pair<Judul, EntriCari>>(daftar.size)
        for (j in daftar) {
            val sebelum = lama[j.id]
            baru[j.id] = if (sebelum != null &&
                (sebelum.first === j ||
                    (sebelum.first.judul == j.judul &&
                        sebelum.first.romaji == j.romaji &&
                        sebelum.first.genre == j.genre)))
                j to sebelum.second
            else j to teksIndeks(j, labelGenre)
        }
        this.bahasa = bahasa
        entri = baru
        return baru.mapValues { it.value.second }
    }

    companion object {
        fun teksIndeks(j: Judul, labelGenre: (String) -> String) = EntriCari(
            rapikanCari(j.judul), rapikanCari(j.romaji),
            rapikanCari(j.genre.joinToString(" ") { g -> g + " " + labelGenre(g) }))
    }
}

class EntriCari(val judul: String, val romaji: String, genre: String) {
    val semua = "$judul $romaji $genre"
    val judulRapat = judul.replace(" ", "")
    val romajiRapat = romaji.replace(" ", "")
    val kata = "$judul $romaji".split(" ").filter { it.length >= 3 }.distinct()

    /** 0 persis, 1 awalan, 2 di judul, 3 lewat genre; null = tidak cocok. */
    fun skor(kueri: String): Int? {
        val rapat = kueri.replace(" ", "")
        val bagian = kueri.split(" ")
        return when {
            judulRapat == rapat || romajiRapat == rapat -> 0
            judulRapat.startsWith(rapat) || romajiRapat.startsWith(rapat) -> 1
            bagian.all { it in judul } || bagian.all { it in romaji } ||
                (rapat.length >= 4 && (rapat in judulRapat || rapat in romajiRapat)) -> 2
            bagian.all { it in semua } -> 3
            else -> null
        }
    }

    /** Toleransi salah ketik: tiap kata kueri mirip satu kata judul. */
    fun mirip(kueri: String): Boolean = kueri.split(" ").all { q ->
        if (q.length < 4) q in semua
        else kata.any { jarakKetik(q, it) <= if (q.length < 7) 1 else 2 }
    }
}

// Dikompilasi sekali (AK-1230-042543).
private val polaBukanHurufCari = Regex("[^\\p{L}\\p{M}\\p{N}]+")

fun rapikanCari(s: String): String = s.lowercase()
    .replace("×", " x ")
    .replace(polaBukanHurufCari, " ")
    .trim()

/** Jarak Levenshtein. */
fun jarakKetik(a: String, b: String): Int {
    if (kotlin.math.abs(a.length - b.length) > 2) return 3
    var lalu = IntArray(b.length + 1) { it }
    for (i in 1..a.length) {
        val kini = IntArray(b.length + 1)
        kini[0] = i
        for (k in 1..b.length) kini[k] = minOf(kini[k - 1] + 1, lalu[k] + 1,
            lalu[k - 1] + if (a[i - 1] == b[k - 1]) 0 else 1)
        lalu = kini
    }
    return lalu[b.length]
}

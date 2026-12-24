package com.animekit.app.data

/**
 * Indeks teks Cari lokal: satu teks ternormalisasi per judul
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
    private var entri: Map<Int, Pair<Judul, String>> = emptyMap()

    fun perbarui(
        daftar: List<Judul>, bahasa: String,
        labelGenre: (String) -> String,
    ): Map<Int, String> {
        val lama = if (bahasa == this.bahasa) entri else emptyMap()
        val baru = HashMap<Int, Pair<Judul, String>>(daftar.size)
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
        fun teksIndeks(j: Judul, labelGenre: (String) -> String): String =
            (j.judul + "\n" + j.romaji + "\n" +
                j.genre.joinToString("\n") { g ->
                    g + "\n" + labelGenre(g) }).lowercase()
    }
}

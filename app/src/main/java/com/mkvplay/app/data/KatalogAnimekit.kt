package com.mkvplay.app.data

import android.content.Context
import com.mkvplay.app.tg.EpisodeGudang
import com.mkvplay.app.tg.PosterGudang

/** Urutan tampil kualitas, tertinggi dulu. */
val URUTAN_KUALITAS = listOf("1080p", "720p", "480p")

/**
 * Satu pilihan kualitas untuk satu episode. [label] null berarti berkas
 * lama tanpa label kualitas di keterangannya (episode uji) — tetap bisa
 * diputar sebagai episode biasa.
 */
data class PilihanKualitas(
    val label: String?,
    val berkas: EpisodeGudang,
) {
    val labelTampil: String get() = label ?: "Standar"
}

/** Satu episode dengan pilihan kualitas yang tersedia. */
data class EpisodeKelompok(
    val judul: String,
    val nomor: Int?,
    val namaEpisode: String,
    val pilihan: List<PilihanKualitas>,
    val durasiDetik: Int,
) {
    /** Kunci posisi tonton: sama untuk semua kualitas episode ini. */
    val kunciPosisi: String
        get() = "ak|${judul.lowercase()}|${nomor ?: namaEpisode.lowercase()}"
}

/** Satu judul dengan daftar episodenya, urut nomor. */
data class JudulKelompok(
    val judul: String,
    val episode: List<EpisodeKelompok>,
    /** Poster judul dari kanal; null bila belum distok. */
    val poster: PosterGudang? = null,
)

// Keterangan pesan kanal: "Judul — Episode N [1080p|720p|480p]".
// Label kualitas boleh tidak ada (berkas lama).
private val POLA_KETERANGAN = Regex(
    """^(.*?)\s*[—–-]\s*Episode\s+(\d+)\s*(?:\[(1080p|720p|480p)\])?\s*$""",
    RegexOption.IGNORE_CASE,
)

// Keterangan pesan poster: "Poster — <Judul>".
private val POLA_POSTER = Regex(
    """^Poster\s*[—–-]\s*(.+?)\s*$""",
    RegexOption.IGNORE_CASE,
)

/**
 * Kelompokkan pesan kanal menjadi judul -> episode -> pilihan kualitas.
 * Pesan yang keterangannya tidak mengikuti pola tampil sebagai judul
 * tersendiri satu episode, supaya tidak ada tontonan yang hilang.
 * Bila kualitas yang sama distok ulang, pesan terbaru yang dipakai.
 * Poster dicocokkan ke judul dari keterangannya; poster terbaru menang.
 */
fun kelompokkan(
    daftar: List<EpisodeGudang>,
    poster: List<PosterGudang> = emptyList(),
): List<JudulKelompok> {
    // judul (huruf kecil) -> poster; daftar lama -> baru, yang baru menimpa.
    val posterPerJudul = HashMap<String, PosterGudang>()
    for (p in poster) {
        val cocok = POLA_POSTER.matchEntire(p.keterangan.trim()) ?: continue
        val judulPoster = cocok.groupValues[1].trim()
        if (judulPoster.isNotBlank()) {
            posterPerJudul[judulPoster.lowercase()] = p
        }
    }
    // judul (kunci huruf kecil) -> nomor/nama episode -> label -> berkas
    val perJudul = LinkedHashMap<String, LinkedHashMap<String, EpisodeSementara>>()

    for (berkas in daftar) {
        val cocok = POLA_KETERANGAN.matchEntire(berkas.judulTampil.trim())
        val judul: String
        val nomor: Int?
        val namaEpisode: String
        val label: String?
        if (cocok != null) {
            judul = cocok.groupValues[1].trim().ifBlank { "Tanpa Judul" }
            nomor = cocok.groupValues[2].toIntOrNull()
            namaEpisode = "Episode ${cocok.groupValues[2]}"
            label = cocok.groupValues[3].lowercase().ifBlank { null }
        } else {
            judul = berkas.judulTampil.trim().ifBlank { "Tanpa Judul" }
            nomor = null
            namaEpisode = judul
            label = null
        }

        val kunciJudul = judul.lowercase()
        val kunciEpisode = nomor?.toString() ?: namaEpisode.lowercase()
        val episodeMap = perJudul.getOrPut(kunciJudul) { LinkedHashMap() }
        val sementara = episodeMap.getOrPut(kunciEpisode) {
            EpisodeSementara(judul, nomor, namaEpisode)
        }
        // Daftar datang lama -> baru; stok ulang menimpa yang lama.
        sementara.perLabel[label] = berkas
        if (berkas.durasiDetik > 0) sementara.durasiDetik = berkas.durasiDetik
    }

    return perJudul.values.map { episodeMap ->
        val episode = episodeMap.values
            .map { s ->
                val pilihan = s.perLabel.entries
                    .map { (label, berkas) -> PilihanKualitas(label, berkas) }
                    .sortedBy { p ->
                        val i = URUTAN_KUALITAS.indexOf(p.label)
                        if (i < 0) URUTAN_KUALITAS.size else i
                    }
                EpisodeKelompok(s.judul, s.nomor, s.namaEpisode, pilihan, s.durasiDetik)
            }
            .sortedWith(compareBy({ it.nomor ?: Int.MAX_VALUE }, { it.namaEpisode }))
        JudulKelompok(
            judul = episode.first().judul,
            episode = episode,
            poster = posterPerJudul[episode.first().judul.lowercase()],
        )
    }
}

private class EpisodeSementara(
    val judul: String,
    val nomor: Int?,
    val namaEpisode: String,
) {
    val perLabel = LinkedHashMap<String?, EpisodeGudang>()
    var durasiDetik: Int = 0
}

/** Pilihan kualitas terakhir penonton, diingat antar sesi. */
class KualitasStore(context: Context) {

    private val prefs =
        context.getSharedPreferences("pilihan_kualitas", Context.MODE_PRIVATE)

    /** Label kualitas terakhir; bawaan awal 720p (seimbang kuota). */
    fun ambil(): String =
        prefs.getString("kualitas_terakhir", null)
            ?.takeIf { it in URUTAN_KUALITAS }
            ?: "720p"

    fun simpan(label: String) {
        if (label in URUTAN_KUALITAS) {
            prefs.edit().putString("kualitas_terakhir", label).apply()
        }
    }
}

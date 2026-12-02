package com.animekit.app.sumber

/** Satu judul anime di daftar (kartu). */
data class Judul(
    val id: String,
    val judul: String,
    val poster: String?,
    val alamat: String,
    val info: String? = null
)

/** Satu episode dari halaman detail judul. */
data class Episode(
    val nomor: Int?,
    val judul: String,
    val alamat: String
)

/** Hasil halaman detail: metadata + daftar episode. */
data class JudulDetail(
    val judul: Judul,
    val sinopsis: String?,
    val episode: List<Episode>
)

/** Satu alamat aliran video yang siap diputar, hasil penyelesaian halaman episode. */
data class VideoSumber(
    val label: String,
    val server: String,
    val url: String,
    /** Header HTTP yang wajib dikirim pemutar saat mengambil aliran ini (mis. Referer). */
    val header: Map<String, String> = emptyMap()
)

/**
 * Antarmuka satu situs sumber. Tiap situs yang didukung menerapkan ini;
 * aplikasi hanya berbicara lewat antarmuka ini.
 */
interface Sumber {
    val id: String
    val nama: String
    val baseUrl: String

    /** Daftar rilisan terbaru / sedang tayang dari halaman depan. */
    suspend fun beranda(): List<Judul>

    /** Cari judul berdasarkan kata kunci. */
    suspend fun cari(kata: String): List<Judul>

    /** Ambil sinopsis + daftar episode satu judul. */
    suspend fun detail(judul: Judul): JudulDetail

    /**
     * Selesaikan halaman episode menjadi daftar alamat aliran yang bisa diputar.
     * Urutan = urutan pintu yang dicoba pemutar (langsung dulu, cadangan terakhir).
     */
    suspend fun selesaikanVideo(episode: Episode): List<VideoSumber>
}

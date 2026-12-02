package com.animekit.app.sumber

import com.animekit.app.config.SumberCfg

/**
 * Sumber Animein (prioritas terakhir di pintu.json).
 *
 * BELUM TERVERIFIKASI — situs kini hanya halaman unduh aplikasi.
 *
 * Hasil riset 2026-12-02 (dari VM, tanpa browser live):
 * - https://animein.net : dari VM hanya membalas halaman tantangan Cloudflare
 *   ("Just a moment...", HTTP 403); salinan cache halaman (crawl 2026-04-20)
 *   menunjukkan situs ini HANYA halaman unduh aplikasi ANIMEIN (APK 5.0.0,
 *   100 ribu unduhan, rating 4.9, 50 MB) — tidak ada daftar judul, kolom cari,
 *   atau halaman streaming web di dalamnya.
 * - https://animeinweb.com : HTTP 200, tapi isinya hanya halaman pemeliharaan
 *   ("ANIMEIN Web sedang dalam pemeliharaan — Akses web dinonaktifkan
 *   sementara"), dan /anime/1280 membalas 404. Jalur web ini MATI untuk saat ini.
 * - https://api.animein.net dan https://xyz-api.animein.net : keduanya juga
 *   membalas halaman tantangan Cloudflare (HTTP 403) dari VM, jadi bentuk
 *   endpoint-nya tidak bisa dibaca dari sini.
 *
 * Petunjuk untuk bedah ulang lewat aplikasi (BELUM TERVERIFIKASI, hanya dari
 * hasil pencarian web — jangan dipakai sebelum dibuktikan lewat APK):
 * - Ekstensi CloudStream (Young12-think/Cloudstream) mendaftarkan provider
 *   "animein" (API) dengan apiBase https://xyz-api.animein.net dan
 *   https://api.animein.net.
 * - Proyek wibu-downloader (ekstraktor yt-dlp) memakai alamat web
 *   https://animeinweb.com/anime/<id> dan berkas video di
 *   https://storages.animein.net/<Judul>/<no>-1080p-<angka>.mp4
 *   (contoh nyata dari laporannya; storages butuh User-Agent browser, tanpa
 *   itu membalas 403).
 * - Aplikasi resminya: paket okeko.animein.stream, versi terbaru 5.2.3 (119)
 *   di luar Play Store; situs resminya tetap 5.0.0. Pengembang: Eko Pranotodarmo.
 *
 * Karena itu kelas ini sengaja berupa stub yang jujur: beranda/cari/detail
 * mengembalikan daftar kosong, dan selesaikanVideo melempar
 * IllegalStateException dengan pesan yang jelas. Jangan menampilkan sumber ini
 * sebagai "berfungsi" di aplikasi sebelum ada yang membedah APK-nya dan
 * membuktikan satu jalur ambil video hidup (mis. lewat REA/jadx atau
 * menangkap lalu lintas API aplikasi di HP).
 */
class AnimeinSrc(
    private val cfg: SumberCfg
) : Sumber {

    override val id: String = cfg.id
    override val nama: String = cfg.nama
    override val baseUrl: String = cfg.baseUrl

    companion object {
        /**
         * Pesan yang sama dipakai di semua jalur: daftar kosong tidak bisa
         * membawa pesan, jadi pesan ini hidup di pengecualian selesaikanVideo
         * dan di komentar tiap fungsi daftar.
         */
        const val PESAN_TIDAK_TERSEDIA =
            "Animein kini hanya aplikasi, belum ada jalur web — " +
                "situs animein.net hanya halaman unduh APK dan animeinweb.com " +
                "sedang pemeliharaan. Jalur ambil videonya perlu dibedah ulang " +
                "lewat aplikasi ANIMEIN sebelum sumber ini dipakai."
    }

    // ---------------------------------------------------------------- Beranda

    /**
     * BELUM TERVERIFIKASI — mengembalikan daftar kosong.
     * Situs tidak lagi menyediakan halaman depan streaming web.
     */
    override suspend fun beranda(): List<Judul> {
        // Lihat PESAN_TIDAK_TERSEDIA: tidak ada daftar yang bisa diambil.
        return emptyList()
    }

    /**
     * BELUM TERVERIFIKASI — mengembalikan daftar kosong.
     * Tidak ada endpoint cari web yang bisa dipakai.
     */
    override suspend fun cari(kata: String): List<Judul> {
        // Lihat PESAN_TIDAK_TERSEDIA: tidak ada pencarian web.
        return emptyList()
    }

    // ----------------------------------------------------------------- Detail

    /**
     * BELUM TERVERIFIKASI — mengembalikan detail kosong.
     * Tidak ada halaman detail web; judul yang masuk tetap dikembalikan
     * apa adanya supaya pemanggil tidak kehilangan judulnya.
     */
    override suspend fun detail(judul: Judul): JudulDetail {
        // Lihat PESAN_TIDAK_TERSEDIA: sinopsis + episode tidak bisa diambil.
        return JudulDetail(
            judul = judul,
            sinopsis = null,
            episode = emptyList()
        )
    }

    // ------------------------------------------------------------------ Video

    /**
     * BELUM TERVERIFIKASI — selalu gagal dengan pesan yang jelas.
     * Tidak ada halaman episode web yang bisa diselesaikan menjadi aliran.
     */
    override suspend fun selesaikanVideo(episode: Episode): List<VideoSumber> {
        throw IllegalStateException(PESAN_TIDAK_TERSEDIA)
    }
}

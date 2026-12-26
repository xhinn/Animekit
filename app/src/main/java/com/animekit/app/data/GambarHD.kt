package com.animekit.app.data

/**
 * Cara poster/banner HD satu jalur (pola Kitshu, disesuaikan
 * kuota): varian terbesar yang sah per sumber, alamat bersih
 * tanpa token/kedaluwarsa, gambar besar diperkecil tampil,
 * bukan gambar kecil dibesarkan. Cara lama (varian kecil,
 * alamat bertanda tangan kedaluwarsa, decode di bawah ukuran
 * tampil) dibuang total, tidak dipertahankan sebagai cadangan
 * selain URL katalog asal bila varian terbesar 404.
 *
 * Bukti ukuran 2026-12-26: poster katalog 550x780 sudah
 * melebihi kartu 132dp (~343px di A15) jadi kartu memakai
 * varian itu; original poster lama 569x798 PNG +-1 MB hanya
 * untuk hero/detail layar penuh. Banner original 1920x1200
 * dan fanart original 1920x1080 selalu didahulukan.
 */
object GambarHD {

    /** Versi kunci cache gambar; naik = cache buram lama mati. */
    const val VERSI_CACHE = "hd2"

    private val hostBersih = setOf(
        "media.kitsu.app", "s4.anilist.co", "artworks.thetvdb.com",
        "cdn.myanimelist.net",
    )

    /**
     * Alamat bersih tanpa query/fragmen untuk host metadata
     * yang polanya stabil terbukti. Alamat bertanda tangan
     * gudang media dipindah ke host CDN stabil dengan path
     * sama (terbukti 200 tanpa tanda tangan), karena tanda
     * tangannya kedaluwarsa 15 menit dan katalog menyimpannya.
     */
    fun bersihkan(url: String): String {
        val u = url.trim()
        if (u.isBlank()) return ""
        val host = u.substringAfter("://", "").substringBefore("/")
        val path = "/" + u.substringAfter("://", "").substringAfter("/", "")
            .substringBefore("?").substringBefore("#")
        return when {
            host == "kitsu-production-media.s3.us-west-002.backblazeb2.com" ->
                "https://media.kitsu.app$path"
            host in hostBersih -> "https://$host$path"
            else -> u
        }
    }

    /**
     * Kandidat URL dari terbesar ke asal katalog. [penuh]=true
     * untuk hero/detail layar penuh (poster original ikut),
     * false untuk kartu (varian katalog sudah melebihi kartu,
     * original PNG belasan kali byte tidak diambil).
     */
    fun kandidat(url: String, penuh: Boolean): List<String> {
        val bersih = bersihkan(url)
        if (bersih.isBlank()) return emptyList()
        val naik = when {
            // Banner katalog: original lebar asli, bukan large
            // ultra-lebar hasil perbesaran.
            "media.kitsu.app/anime/cover_images/" in bersih &&
                bersih.endsWith("/large.jpg") ->
                bersih.removeSuffix("/large.jpg") + "/original.jpg"
            // Poster hero/detail: original dulu, katalog cadangan.
            penuh && "media.kitsu.app/anime/poster_images/" in bersih &&
                bersih.endsWith("/large.jpg") ->
                bersih.removeSuffix("/large.jpg") + "/original.png"
            // Cover AniList: extraLarge adalah varian terbesar.
            "s4.anilist.co" in bersih && "/cover/" in bersih ->
                bersih.replace("/cover/large/", "/cover/extraLarge/")
                    .replace("/cover/medium/", "/cover/extraLarge/")
                    .replace("/cover/small/", "/cover/extraLarge/")
            else -> bersih
        }
        return listOf(naik, bersih).distinct()
    }

    /** Kunci cache memuat versi + ukuran decode: bitmap kecil
     *  lama tidak pernah disajikan untuk permintaan besar. */
    fun kunciCache(url: String, gambarVersi: Int,
                   lebarPx: Int, tinggiPx: Int): String =
        "$VERSI_CACHE|$url|gv$gambarVersi|${lebarPx}x$tinggiPx"
}

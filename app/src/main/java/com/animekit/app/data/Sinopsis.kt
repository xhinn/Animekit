package com.animekit.app.data

/** Sinopsis mengikuti Bahasa Aplikasi persis, diterjemahkan
 *  TOTAL DI HP dari sinopsis Indonesia katalog (ML Kit
 *  on-device, lihat TerjemahSinopsis). Jalur server Altare
 *  dicabut total atas perintah pengguna 2026-12-24: tidak ada
 *  endpoint sinopsis, tidak ada sinopsis bahasa lain dari
 *  katalog. Fallback Indonesia hanya selama model/terjemahan
 *  disiapkan atau gagal, tidak pernah dikunci/dicache sebagai
 *  sinopsis bahasa lain. */
fun bersihkanTeksSinopsis(s: String): String =
    s.replace(Regex("<[^>]*>"), "")
        .replace("&quot;", "\"").replace("&#039;", "'")
        .replace("&amp;", "&")
        .replace(Regex("\\s*\\[Written by [^\\]]*]"), "")
        .replace(Regex("\\s*\\((Source|Sumber):[^)]*\\)"), "")
        .trim()

/** Teks dasar tampil seketika: selalu sinopsis asli
 *  Indonesia. Bahasa lain menggantinya sesudah terjemahan
 *  HP/cache siap; Indonesia memang tampil asli. */
fun sinopsisDasarUntuk(bahasa: String,
                       sinopsisId: String): String =
    bersihkanTeksSinopsis(sinopsisId)

/** Apakah sinopsis bahasa ini perlu diterjemahkan di HP:
 *  bukan Indonesia dan belum ada cache layak. */
fun perluTerjemahSinopsis(bahasa: String, cache: String,
                          sinopsisId: String): Boolean =
    bahasa != "id" &&
        !sinopsisLayakCache(bahasa, cache, sinopsisId)

/** Hasil/cache hanya layak disebut sinopsis [bahasa] bila
 *  tidak kosong dan bukan salinan fallback Indonesia.
 *  Terjemahan yang menjawab teks Indonesia untuk bahasa lain
 *  berarti belum tersedia: jangan dicache, jangan dikunci,
 *  jalur coba lagi tetap terbuka. */
fun sinopsisLayakCache(bahasa: String, teks: String,
                       sinopsisId: String): Boolean {
    val bersih = bersihkanTeksSinopsis(teks)
    if (bersih.isBlank()) return false
    if (bahasa == "id") return true
    return bersih != bersihkanTeksSinopsis(sinopsisId)
}

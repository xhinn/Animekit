package com.animekit.app.data

/** Sinopsis mengikuti Bahasa Aplikasi persis, diterjemahkan
 *  TOTAL DI HP dari sinopsis dasar katalog (ML Kit on-device,
 *  lihat TerjemahSinopsis). Dasar tidak selalu Indonesia:
 *  katalog membawa sinopsisDasar + bahasaDasar, fallback field
 *  lama sinopsis berbahasa Indonesia. Bahasa dasar sama dengan
 *  Bahasa Aplikasi = tampil asli; beda = terjemahkan di HP
 *  dari bahasaDasar ke target (termasuk English dasar ->
 *  Bahasa Indonesia). Jalur server Altare dicabut total atas
 *  perintah pengguna 2026-12-24. Fallback teks dasar hanya
 *  selama model/terjemahan disiapkan atau gagal, tidak pernah
 *  dikunci/dicache sebagai sinopsis bahasa lain. */
fun bersihkanTeksSinopsis(s: String): String =
    s.replace(Regex("<[^>]*>"), "")
        .replace("&quot;", "\"").replace("&#039;", "'")
        .replace("&amp;", "&")
        .replace(Regex("\\s*\\[Written by [^\\]]*]"), "")
        .replace(Regex("\\s*\\((Source|Sumber):[^)]*\\)"), "")
        .trim()

/** Teks dasar tampil seketika: sinopsis dasar asli apa
 *  adanya, bahasa apa pun itu. Target beda menggantinya
 *  sesudah terjemahan HP/cache siap. */
fun sinopsisDasarUntuk(teksDasar: String): String =
    bersihkanTeksSinopsis(teksDasar)

/** Apakah sinopsis perlu diterjemahkan di HP: bahasa dasar
 *  beda dari Bahasa Aplikasi dan belum ada cache layak. */
fun perluTerjemahSinopsis(bahasaTarget: String,
                          bahasaDasar: String, cache: String,
                          teksDasar: String): Boolean =
    bahasaTarget != bahasaDasar &&
        !sinopsisLayakCache(bahasaTarget, bahasaDasar, cache,
            teksDasar)

/** Hasil/cache hanya layak disebut sinopsis [bahasaTarget]
 *  bila tidak kosong dan bukan salinan teks dasar saat
 *  targetnya beda bahasa. Terjemahan yang menjawab teks
 *  dasar apa adanya berarti belum tersedia: jangan dicache,
 *  jangan dikunci, jalur coba lagi tetap terbuka. */
fun sinopsisLayakCache(bahasaTarget: String, bahasaDasar: String,
                       teks: String, teksDasar: String): Boolean {
    val bersih = bersihkanTeksSinopsis(teks)
    if (bersih.isBlank()) return false
    if (bahasaTarget == bahasaDasar) return true
    return bersih != bersihkanTeksSinopsis(teksDasar)
}

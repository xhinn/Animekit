package com.animekit.app.data

/** Sinopsis tetap English saja (perintah pengguna
 *  2026-12-24): tanpa mesin/layanan terjemahan,
 *  tanpa penerjemah sistem, tanpa cache terjemahan.
 *  Detail menampilkan sinopsisDasar asli hanya bila
 *  bahasaDasar katalog = "en", apa pun Bahasa Aplikasi.
 *  Judul lama bahasaDasar bukan en / sinopsis kosong:
 *  teks dasar TIDAK ditampilkan (jangan tampilkan sinopsis
 *  Indonesia), UI menampilkan placeholder singkat mengikuti
 *  Bahasa Aplikasi bahwa sinopsis English sedang disiapkan.
 *  Bahasa UI tetap 11 bahasa resource aplikasi. */
fun bersihkanTeksSinopsis(s: String): String =
    s.replace(Regex("<[^>]*>"), "")
        .replace("&quot;", "\"").replace("&#039;", "'")
        .replace("&amp;", "&")
        .replace(Regex("\\s*\\[Written by [^\\]]*]"), "")
        .replace(Regex("\\s*\\((Source|Sumber):[^)]*\\)"), "")
        .trim()

/** Sinopsis English asli judul ini, atau null bila katalog
 *  belum membawa dasar English (placeholder UI yang tampil,
 *  bukan teks bahasa lain). */
fun sinopsisEnglish(judul: Judul): String? =
    if (judul.bahasaDasar == "en")
        bersihkanTeksSinopsis(judul.sinopsisDasar)
            .takeIf { it.isNotBlank() }
    else null

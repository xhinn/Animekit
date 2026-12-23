package com.animekit.app.data

import org.json.JSONObject

/** Sinopsis mengikuti Bahasa Aplikasi persis.
 *  Dasar katalog: Indonesia selalu ada, English bila katalog
 *  membawa sinopsisEn. Bahasa lain (dan English tanpa
 *  sinopsisEn) diminta ke endpoint server saat Detail dibuka,
 *  di-cache per judul+bahasa. Fallback Indonesia/English hanya
 *  selama memuat atau gagal, tidak pernah dikunci/dicache
 *  sebagai sinopsis bahasa lain. */
fun bersihkanTeksSinopsis(s: String): String =
    s.replace(Regex("<[^>]*>"), "")
        .replace("&quot;", "\"").replace("&#039;", "'")
        .replace("&amp;", "&")
        .replace(Regex("\\s*\\[Written by [^\\]]*]"), "")
        .replace(Regex("\\s*\\((Source|Sumber):[^)]*\\)"), "")
        .trim()

/** Teks dasar tampil seketika untuk bahasa aplikasi [bahasa]:
 *  id = Indonesia, en = English katalog, bahasa lain =
 *  English katalog lalu Indonesia (fallback selama terjemahan
 *  server belum tiba). */
fun sinopsisDasarUntuk(bahasa: String, sinopsisId: String,
                       sinopsisEn: String): String =
    bersihkanTeksSinopsis(when (bahasa) {
        "id" -> sinopsisId
        else -> sinopsisEn.ifBlank { sinopsisId }
    })

/** Apakah sinopsis bahasa ini masih perlu diminta ke server:
 *  bukan Indonesia, belum ada cache layak, dan bukan English
 *  yang sudah dibawa katalog. */
fun perluSinopsisServer(bahasa: String, cache: String,
                        sinopsisId: String,
                        sinopsisEn: String): Boolean =
    bahasa != "id" &&
        !sinopsisLayakCache(bahasa, cache, sinopsisId) &&
        !(bahasa == "en" && sinopsisEn.isNotBlank())

/** Hasil/cache hanya layak disebut sinopsis [bahasa] bila
 *  tidak kosong dan bukan salinan fallback Indonesia.
 *  Server yang menjawab teks Indonesia untuk bahasa lain
 *  berarti terjemahan belum tersedia: jangan dicache, jangan
 *  dikunci, jalur coba lagi tetap terbuka. */
fun sinopsisLayakCache(bahasa: String, teks: String,
                       sinopsisId: String): Boolean {
    val bersih = bersihkanTeksSinopsis(teks)
    if (bersih.isBlank()) return false
    if (bahasa == "id") return true
    return bersih != bersihkanTeksSinopsis(sinopsisId)
}

/** Urai jawaban endpoint /api/sinopsis: bentuk datar
 *  {sinopsis|text} maupun terbungkus {data:{sinopsis|text}}.
 *  Bentuk lain/kosong = "" (gagal jujur, fallback + coba lagi). */
fun uraiSinopsisServer(teks: String): String = runCatching {
    val o = JSONObject(teks)
    val data = o.optJSONObject("data") ?: o
    data.optString("sinopsis").ifBlank { data.optString("text") }
        .ifBlank { o.optString("sinopsis") }
        .ifBlank { o.optString("text") }
}.getOrDefault("")

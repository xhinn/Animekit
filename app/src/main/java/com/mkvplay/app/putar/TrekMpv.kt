package com.mkvplay.app.putar

import dev.jdtech.mpv.MPVLib

/** Satu trek dari daftar trek mpv (`track-list`). */
data class Trek(
    val id: Int,
    val type: String, // "video" | "audio" | "sub"
    val lang: String,
    val title: String,
    val selected: Boolean,
) {
    /** Label ramah untuk menu: "Indonesia — ASS" dsb. */
    val label: String
        get() {
            val bahasa = when (lang.lowercase()) {
                "id", "ind", "in" -> "Indonesia"
                "en", "eng" -> "Inggris"
                "ja", "jpn" -> "Jepang"
                "" -> ""
                else -> lang
            }
            val nama = listOf(bahasa, title).filter { it.isNotBlank() }.joinToString(" — ")
            return nama.ifBlank { "Trek $id" }
        }
}

/**
 * Membaca daftar trek dari mpv yang sedang memutar.
 * Pola pembacaan per-properti ini sama dengan yang terbukti di proyek
 * pengguna (track-list/count, track-list/N/type, ...).
 */
fun bacaTrek(mpv: MPVLib): List<Trek> {
    val count = runCatching { mpv.getPropertyInt("track-list/count") }.getOrNull() ?: return emptyList()
    val hasil = ArrayList<Trek>()
    for (i in 0 until count) {
        val type = runCatching { mpv.getPropertyString("track-list/$i/type") }.getOrNull() ?: continue
        if (type != "audio" && type != "sub") continue
        val id = runCatching { mpv.getPropertyInt("track-list/$i/id") }.getOrNull() ?: continue
        hasil += Trek(
            id = id,
            type = type,
            lang = runCatching { mpv.getPropertyString("track-list/$i/lang") }.getOrNull() ?: "",
            title = runCatching { mpv.getPropertyString("track-list/$i/title") }.getOrNull() ?: "",
            selected = runCatching { mpv.getPropertyBoolean("track-list/$i/selected") }.getOrNull() ?: false,
        )
    }
    return hasil
}

/** Bahasa yang dianggap subtitle Indonesia pada penanda bahasa mpv. */
fun Trek.adalahIndonesia(): Boolean =
    lang.lowercase() in setOf("id", "ind", "in", "may", "msa") ||
        title.contains("indonesia", ignoreCase = true) ||
        title.contains("bahasa", ignoreCase = true)

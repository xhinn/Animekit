package com.animekit.app.data

import android.content.Context
import com.animekit.app.R
import java.util.Locale

/**
 * Normalisasi bahasa trek subtitle.
 *
 * Server bisa menulis bahasa yang sama dengan banyak ejaan:
 * kode "id", kode lama "in", "ind", label "Indonesia",
 * "Bahasa Indonesia", atau "Indonesian". Semua harus jadi
 * satu kode "id", kalau tidak calon sehat terbuang gerbang
 * wajib sub Indonesia hanya karena nama trek beda tulisan.
 * Hal yang sama untuk Inggris: en/eng/English/Inggris -> "en".
 */
fun normalisasiKodeBahasa(mentah: String): String? {
    val s = mentah.trim().lowercase()
        .replace('_', '-')
        .trim('[', ']', '(', ')', '.', ' ')
    if (s.isEmpty()) return null
    // Label panjang yang dikenal persis atau diawali nama bahasa.
    when {
        s == "bahasa indonesia" || s.startsWith("bahasa indonesia ") ||
            s.startsWith("bahasa indonesia(") || s.startsWith("bahasa indonesia[") ||
            s == "indonesia" || s.startsWith("indonesia ") ||
            s.startsWith("indonesia(") || s.startsWith("indonesia[") ||
            s == "indonesian" || s.startsWith("indonesian ") -> return "id"
        s == "english" || s.startsWith("english ") ||
            s.startsWith("english(") || s.startsWith("english[") ||
            s == "inggris" || s.startsWith("inggris ") -> return "en"
        s == "japanese" || s.startsWith("japanese ") ||
            s == "jepang" || s.startsWith("jepang ") -> return "ja"
    }
    // Kode pendek, boleh diikuti wilayah: id, in, ind, en-US, pt-BR.
    val inti = s.substringBefore('-').substringBefore(' ')
        .trim('[', ']', '(', ')', '.')
    return when (inti) {
        "id", "in", "ind" -> "id"
        "en", "eng" -> "en"
        "ja", "jpn", "jp" -> "ja"
        "ms", "msa", "may" -> "ms"
        "zh", "zho", "chi", "cn" -> "zh"
        "ko", "kor" -> "ko"
        "th", "tha" -> "th"
        "vi", "vie" -> "vi"
        "es", "spa" -> "es"
        "pt", "por" -> "pt"
        "fr", "fra", "fre" -> "fr"
        "de", "deu", "ger" -> "de"
        "ru", "rus" -> "ru"
        "ar", "ara" -> "ar"
        "hi", "hin" -> "hi"
        else -> inti.takeIf { it.length in 2..3 && it.all { c -> c in 'a'..'z' } }
    }
}

/** Kode bahasa dari field bahasa dan label server, bahasa didahulukan. */
fun normalisasiBahasaSub(label: String, bahasa: String): String =
    normalisasiKodeBahasa(bahasa)
        ?: normalisasiKodeBahasa(label)
        ?: label.trim().lowercase().ifBlank { bahasa.trim().lowercase() }

/** Nama bahasa untuk panel mengikuti Bahasa Aplikasi; kode mentah
 *  tidak tampil ke penonton. Bahasa lain diterjemahkan sistem ke
 *  locale aplikasi; kode tak dikenal = "Bahasa Lain" terjemahan. */
fun namaBahasaSub(ctx: Context, lang: String): String {
    val kode = normalisasiKodeBahasa(lang) ?: lang.lowercase()
    val res = when (kode) {
        "id" -> R.string.bahasa_indonesia
        "en" -> R.string.inggris
        "ja" -> R.string.jepang
        "ms" -> R.string.bahasa_melayu
        "th" -> R.string.bahasa_thai
        "vi" -> R.string.bahasa_vietnam
        "zh" -> R.string.bahasa_mandarin
        "ko" -> R.string.bahasa_korea
        "es" -> R.string.bahasa_spanyol
        "pt" -> R.string.bahasa_portugis
        "fr" -> R.string.bahasa_prancis
        "de" -> R.string.bahasa_jerman
        "ru" -> R.string.bahasa_rusia
        "ar" -> R.string.bahasa_arab
        "hi" -> R.string.bahasa_hindi
        "off" -> R.string.mati
        else -> 0
    }
    if (res != 0) return ctx.getString(res)
    val lokal = ctx.resources.configuration.locales[0] ?: Locale.getDefault()
    val nama = runCatching {
        Locale(kode).getDisplayLanguage(lokal)
    }.getOrNull()?.trim().orEmpty()
    return if (nama.isNotBlank() && !nama.equals(kode, true))
        nama.replaceFirstChar { it.uppercase(lokal) }
    else ctx.getString(R.string.bahasa_lain)
}

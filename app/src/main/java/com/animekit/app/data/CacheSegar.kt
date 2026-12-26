package com.animekit.app.data

import java.io.File

/** SEGAR: pakai tanpa jaringan. BASI: tampilkan lalu
 *  segarkan. KEDALUWARSA: jangan tampilkan seketika. */
enum class Kesegaran { SEGAR, BASI, KEDALUWARSA }

const val DETAIL_SEGAR_MS = 10L * 60_000L
const val DETAIL_MAKS_MS = 24L * 3_600_000L
const val KATALOG_INSTAN_MAKS_MS = 7L * 24L * 3_600_000L

fun kesegaran(
    disimpanMs: Long, sekarangMs: Long,
    segarMs: Long = DETAIL_SEGAR_MS, maksMs: Long = DETAIL_MAKS_MS,
): Kesegaran {
    val umur = sekarangMs - disimpanMs
    return when {
        umur > maksMs -> Kesegaran.KEDALUWARSA
        // Umur negatif = jam HP mundur: anggap perlu disegarkan.
        umur < 0 || umur > segarMs -> Kesegaran.BASI
        else -> Kesegaran.SEGAR
    }
}

data class EntriCacheDetail(val padaMs: Long, val isi: String)

/** Satu berkas per judul: baris pertama waktu simpan, sisanya
 *  jawaban mentah. Jumlah berkas dibatasi. */
class CacheDetail(private val folder: File, private val maks: Int = 200) {
    fun baca(id: Int): EntriCacheDetail? = runCatching {
        val teks = File(folder, "$id.json").readText()
        val pada = teks.substringBefore('\n').toLong()
        EntriCacheDetail(pada, teks.substringAfter('\n'))
    }.getOrNull()

    fun tulis(id: Int, isi: String, padaMs: Long) {
        runCatching {
            folder.mkdirs()
            val sementara = File(folder, "$id.tmp")
            sementara.writeText("$padaMs\n$isi")
            sementara.setLastModified(padaMs)
            check(sementara.renameTo(File(folder, "$id.json")))
            val semua = folder.listFiles() ?: return
            if (semua.size > maks) semua.sortedBy { it.lastModified() }
                .take(semua.size - maks).forEach { it.delete() }
        }
    }
}

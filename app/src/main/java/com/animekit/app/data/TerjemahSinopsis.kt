package com.animekit.app.data

import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

/** Terjemahan sinopsis DI HP (ML Kit Translate on-device):
 *  sinopsis katalog Indonesia diterjemahkan mengikuti Bahasa
 *  Aplikasi tanpa menunggu server dan tanpa mengirim teks ke
 *  API acak. Model bahasa (±30 MB per bahasa menurut
 *  dokumentasi ML Kit) hanya diunduh saat bahasa itu
 *  dipilih/dibutuhkan di Detail; sesudah model ada,
 *  terjemahan jalan offline. Server sinopsisEn/endpoint tetap
 *  dipakai lebih dulu/diparalel untuk kualitas; jalur ini
 *  membuat sinopsis tetap sinkron walau server belum siap. */

/** Kode ML Kit untuk bahasa aplikasi; null = tidak didukung
 *  model (fallback jujur: dasar English/Indonesia + coba lagi).
 *  Set global 11: id en es pt fr de ja ko zh-Hans hi ar —
 *  semuanya didukung ML Kit. */
fun bahasaMlKit(kode: String): String? = when (kode) {
    "zh-Hans" -> TranslateLanguage.CHINESE
    else -> TranslateLanguage.fromLanguageTag(kode)
}

private suspend fun <T> com.google.android.gms.tasks.Task<T>.tunggu(): T =
    suspendCancellableCoroutine { lanjut ->
        addOnSuccessListener { if (lanjut.isActive) lanjut.resume(it) }
        addOnFailureListener {
            if (lanjut.isActive) lanjut.resumeWithException(it)
        }
        addOnCanceledListener { lanjut.cancel() }
    }

/** Terjemahkan [teks] dari [dari] ke bahasa aplikasi [ke].
 *  [onMenyiapkan] dipanggil sebelum unduh model supaya UI bisa
 *  menampilkan keadaan menyiapkan tanpa mengosongkan Detail.
 *  Null = bahasa tidak didukung / model gagal diunduh /
 *  terjemahan gagal (pemanggil tampilkan fallback + coba lagi).
 *  Teks panjang dipecah per kalimat supaya satu kegagalan
 *  tidak membuang seluruh sinopsis. */
suspend fun terjemahkanSinopsis(
    teks: String, dari: String, ke: String,
    onMenyiapkan: () -> Unit = {},
): String? {
    val sumber = bahasaMlKit(dari) ?: return null
    val tujuan = bahasaMlKit(ke) ?: return null
    if (sumber == tujuan) return teks
    val penerjemah = Translation.getClient(
        TranslatorOptions.Builder()
            .setSourceLanguage(sumber)
            .setTargetLanguage(tujuan)
            .build())
    return try {
        onMenyiapkan()
        // Model hanya bahasa yang dibutuhkan ini; tanpa syarat
        // Wi-Fi karena pengguna sendiri memilih bahasa ini dan
        // membuka Detail (keadaan menyiapkan tampil di UI).
        penerjemah.downloadModelIfNeeded(
            DownloadConditions.Builder().build()).tunggu()
        val potongan = mutableListOf<String>()
        var kini = StringBuilder()
        for (kalimat in teks.split(Regex("(?<=[.!?])\\s+"))) {
            if (kini.length + kalimat.length > 900 &&
                kini.isNotEmpty()) {
                potongan += kini.toString(); kini = StringBuilder()
            }
            if (kini.isNotEmpty()) kini.append(' ')
            kini.append(kalimat)
        }
        if (kini.isNotEmpty()) potongan += kini.toString()
        potongan.map { penerjemah.translate(it).tunggu() }
            .joinToString(" ").trim()
            .takeIf { it.isNotBlank() }
    } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        null
    } finally {
        runCatching { penerjemah.close() }
    }
}

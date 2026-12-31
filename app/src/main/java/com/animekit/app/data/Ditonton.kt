package com.animekit.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Jumlah ditonton per episode (ikon mata di Detail).
 * Server utama menghitung: aplikasi mencatat sekali saat
 * episode benar-benar mulai diputar, Detail membaca
 * hitungan judulnya. Selalu ke api utama langsung (pola
 * LaporPutar) supaya angka tidak terpisah antarserver
 * cadangan. Tanpa identitas pengguna/perangkat; gagal
 * jaringan = tidak tampil/dicatat, tidak pernah menahan
 * putar atau Detail.
 */
object Ditonton {

    /** Hitungan per episode satu judul; kosong bila gagal. */
    suspend fun ambil(id: Int): Map<Int, Long> =
        withContext(Dispatchers.IO) {
            runCatching {
                val sambungan = URL(
                    Katalog.API_UTAMA + "/api/ditonton?id=" + id)
                    .openConnection() as HttpURLConnection
                try {
                    sambungan.connectTimeout = 4_000
                    sambungan.readTimeout = 4_000
                    if (sambungan.responseCode != 200) {
                        return@runCatching emptyMap()
                    }
                    val o = JSONObject(
                        sambungan.inputStream.bufferedReader()
                            .readText())
                    uraiDitonton(o)
                } finally {
                    sambungan.disconnect()
                }
            }.getOrDefault(emptyMap())
        }

    /** Catat satu tontonan episode yang mulai diputar. */
    suspend fun catat(id: Int, ep: Int) {
        if (id <= 0 || ep <= 0) return
        withContext(Dispatchers.IO) {
            runCatching {
                val badan = JSONObject()
                    .put("id", id).put("ep", ep).toString()
                val sambungan = URL(
                    Katalog.API_UTAMA + "/api/ditonton")
                    .openConnection() as HttpURLConnection
                try {
                    sambungan.requestMethod = "POST"
                    sambungan.connectTimeout = 4_000
                    sambungan.readTimeout = 4_000
                    sambungan.doOutput = true
                    sambungan.setRequestProperty(
                        "Content-Type", "application/json")
                    sambungan.outputStream.use {
                        it.write(badan.toByteArray(Charsets.UTF_8))
                    }
                    sambungan.responseCode // picu kirim
                } finally {
                    sambungan.disconnect()
                }
            }
        }
    }
}

/** Urai {"episode":{"4":3}}; kunci/nilai rusak dibuang. */
internal fun uraiDitonton(o: JSONObject): Map<Int, Long> {
    val ep = o.optJSONObject("episode") ?: return emptyMap()
    val hasil = LinkedHashMap<Int, Long>()
    val kunci = ep.keys()
    while (kunci.hasNext()) {
        val k = kunci.next()
        val nomor = k.toIntOrNull() ?: continue
        val jumlah = ep.optLong(k, -1)
        if (nomor > 0 && jumlah >= 0) hasil[nomor] = jumlah
    }
    return hasil
}

/** Angka mata ringkas Indonesia: 999, 1,2 rb, 3,4 jt. */
internal fun formatDitonton(n: Long): String = when {
    n < 1_000 -> n.coerceAtLeast(0).toString()
    n < 1_000_000 -> ringkasSatuDesimal(n / 1_000.0) + " rb"
    else -> ringkasSatuDesimal(n / 1_000_000.0) + " jt"
}

private fun ringkasSatuDesimal(v: Double): String {
    val teks = "%.1f".format(java.util.Locale.US, v)
        .replace('.', ',')
    return teks.removeSuffix(",0")
}

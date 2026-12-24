package com.animekit.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Laporan hasil putar agregat ke server sendiri supaya skor
 * calon persisten belajar host segmen mana yang lambat di
 * jaringan penonton nyata (kasus HP 2026-12-25: server
 * 851ms sehat, segmen gudang 166kbps).
 *
 * Isi hanya: nama penyedia internal + host segmen gudang,
 * sukses/gagal, latensi mulai, throughput segmen terukur,
 * rebuffer/jendela putar, tinggi varian nyata, audio, sub
 * Indonesia bersih. TANPA identitas pengguna/perangkat,
 * tanpa IP (server tidak mencatatnya untuk skor), tanpa
 * judul/episode yang ditonton, tanpa URL penuh. Gagal kirim
 * diabaikan diam-diam; laporan tidak pernah menahan putar.
 */
object LaporPutar {
    suspend fun kirim(
        penyedia: String, host: String, sukses: Boolean,
        durasiMulaiMs: Long, throughputKbps: Int,
        rebufferMs: Long, putarMs: Long, tinggi: Int,
        audio: String, subIdBersih: Boolean,
    ) {
        if (penyedia.isBlank() || host.isBlank()) return
        withContext(Dispatchers.IO) {
            runCatching {
                val badan = JSONObject()
                    .put("provider", penyedia.lowercase())
                    .put("host", host.lowercase())
                    .put("sukses", sukses)
                    .put("durasiMs", durasiMulaiMs.coerceIn(0, 120_000))
                    .put("throughputKbps",
                        throughputKbps.coerceIn(0, 100_000))
                    .put("rebufferMs", rebufferMs.coerceIn(0, 3_600_000))
                    .put("putarMs", putarMs.coerceIn(0, 14_400_000))
                    .put("tinggi", tinggi.coerceIn(0, 2160))
                    .put("audio", if (audio == "en") "en" else "ja")
                    .put("subIdBersih", subIdBersih)
                    .toString()
                val sambungan = URL(
                    Katalog.API_UTAMA + "/api/putar-lapor")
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
                    sambungan.responseCode // picu kirim, abaikan hasil
                } finally {
                    sambungan.disconnect()
                }
            }
        }
    }
}

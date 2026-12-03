package com.animekit.app.sumber

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Klien animekit-api — API sendiri Animekit (Cloudflare Pages Functions).
 *
 * Aplikasi memanggil API ini DULU untuk katalog/cari/detail/episode/video;
 * API yang mengambil dari 9 sumber + memakai cache edge, supaya aplikasi
 * tidak menyentuh situs lain langsung (terlihat independent seperti
 * AnibiPlay). Alamat API datang dari server.json (kolom "apiUrl") —
 * BUKAN dari kode — supaya ganti alamat tidak perlu update aplikasi.
 *
 * API SAJA (perintah pengguna 2026-12-03 "Jangan ada cadangan"):
 * TIDAK ADA cadangan ambil langsung — bila API kosong/gagal (belum
 * deploy, API mati, sumber berubah), jawaban di sini kosong/null dan
 * aplikasi menampilkan kosong. Itu memang maunya tahap uji ini
 * (sama seperti dulu mode "Telegram saja").
 *
 * Semua fungsi di sini TIDAK PERNAH throw — gagal di langkah mana pun =
 * daftar kosong / null. Batas waktu pendek (sambung 5 dtk, baca 10 dtk)
 * supaya API yang lambat tidak menahan daftar.
 */
object ApiKit {

    private val klien: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private const val AGEN_PENGGUNA =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36"

    /** Ambil teks JSON satu alamat API; null bila gagal. */
    private suspend fun ambilJson(alamat: String): JSONObject? =
        withContext(Dispatchers.IO) {
            try {
                val permintaan = Request.Builder()
                    .url(alamat)
                    .header("User-Agent", AGEN_PENGGUNA)
                    .header("Accept", "application/json,*/*")
                    .build()
                klien.newCall(permintaan).execute().use { respons ->
                    if (!respons.isSuccessful) return@withContext null
                    val badan = respons.body?.string() ?: return@withContext null
                    JSONObject(badan)
                }
            } catch (e: Exception) {
                null
            }
        }

    private fun judulDari(o: JSONObject?): Judul? {
        if (o == null) return null
        val alamat = o.optString("alamat").trim()
        val judul = o.optString("judul").trim()
        if (alamat.isBlank() || judul.isBlank()) return null
        return Judul(
            id = o.optString("id").trim().ifBlank { alamat },
            judul = judul,
            poster = o.optString("poster").trim().ifBlank { null },
            alamat = alamat,
            info = o.optString("info").trim().ifBlank { null }
        )
    }

    private fun daftarJudul(arr: JSONArray?): List<Judul> {
        if (arr == null) return emptyList()
        val hasil = ArrayList<Judul>()
        for (i in 0 until arr.length()) {
            judulDari(arr.optJSONObject(i))?.let { hasil.add(it) }
        }
        return hasil
    }

    /** GET /api/katalog?sumber=<id> — daftar rilisan terbaru satu sumber. */
    suspend fun katalog(apiUrl: String, sumberId: String): List<Judul> {
        val json = ambilJson("${apiUrl.trimEnd('/')}/api/katalog?sumber=${URLEncoder.encode(sumberId, "UTF-8")}")
            ?: return emptyList()
        return daftarJudul(json.optJSONArray("judul"))
    }

    /** GET /api/cari?sumber=<id>&q=<kata> — cari judul di satu sumber. */
    suspend fun cari(apiUrl: String, sumberId: String, kata: String): List<Judul> {
        if (kata.isBlank()) return emptyList()
        val json = ambilJson(
            "${apiUrl.trimEnd('/')}/api/cari?sumber=${URLEncoder.encode(sumberId, "UTF-8")}" +
                "&q=${URLEncoder.encode(kata, "UTF-8")}"
        ) ?: return emptyList()
        return daftarJudul(json.optJSONArray("judul"))
    }

    /** GET /api/detail?sumber=<id>&url=<alamat> — sinopsis + episode satu judul. */
    suspend fun detail(apiUrl: String, sumberId: String, alamatJudul: String): JudulDetail? {
        val json = ambilJson(
            "${apiUrl.trimEnd('/')}/api/detail?sumber=${URLEncoder.encode(sumberId, "UTF-8")}" +
                "&url=${URLEncoder.encode(alamatJudul, "UTF-8")}"
        ) ?: return null
        val judul = judulDari(json.optJSONObject("judul")) ?: return null
        val arrEp = json.optJSONArray("episode") ?: JSONArray()
        val episode = ArrayList<Episode>()
        for (i in 0 until arrEp.length()) {
            val o = arrEp.optJSONObject(i) ?: continue
            val alamatEp = o.optString("alamat").trim()
            if (alamatEp.isBlank()) continue
            episode.add(
                Episode(
                    nomor = if (o.has("nomor") && !o.isNull("nomor")) o.optInt("nomor") else null,
                    judul = o.optString("judul").trim().ifBlank { "Episode" },
                    alamat = alamatEp
                )
            )
        }
        return JudulDetail(
            judul = judul,
            sinopsis = json.optString("sinopsis").trim().ifBlank { null },
            episode = episode
        )
    }

    /** GET /api/episode?sumber=<id>&url=<alamat> — alamat aliran satu episode. */
    suspend fun video(apiUrl: String, sumberId: String, alamatEpisode: String): List<VideoSumber> {
        val json = ambilJson(
            "${apiUrl.trimEnd('/')}/api/episode?sumber=${URLEncoder.encode(sumberId, "UTF-8")}" +
                "&url=${URLEncoder.encode(alamatEpisode, "UTF-8")}"
        ) ?: return emptyList()
        val arr = json.optJSONArray("servers") ?: return emptyList()
        val hasil = ArrayList<VideoSumber>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val url = o.optString("url").trim()
            if (url.isBlank()) continue
            val header = mutableMapOf<String, String>()
            val oHeader = o.optJSONObject("header")
            if (oHeader != null) {
                val kunci = oHeader.keys()
                while (kunci.hasNext()) {
                    val k = kunci.next()
                    header[k] = oHeader.optString(k)
                }
            }
            hasil.add(
                VideoSumber(
                    label = o.optString("label").trim().ifBlank { "Video" },
                    server = o.optString("server").trim().ifBlank { "API" },
                    url = url,
                    header = header
                )
            )
        }
        return hasil
    }
}

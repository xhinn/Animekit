package com.animekit.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class Tayang(val id: Int, val episode: Int, val waktu: Long)

/** Gambar cuplikan + judul asli per episode (nomor -> isi);
 *  kosong berarti metadata tidak membawanya. */
data class InfoEpisode(
    val gambar: Map<Int, String> = emptyMap(),
    val nama: Map<Int, String> = emptyMap(),
)

/** Jadwal tayang dari AniList dan waktu pembuka dari AniSkip. */
object AniList {
    /** Batas total per panggilan supaya jadwal dan tombol
     *  lewati tidak menunggu tanpa ujung. */
    private val klien by lazy {
        Katalog.http.newBuilder().callTimeout(10, TimeUnit.SECONDS).build()
    }

    private suspend fun tanya(q: String, v: JSONObject): JSONObject {
        val badan = JSONObject().put("query", q).put("variables", v).toString()
            .toRequestBody("application/json".toMediaType())
        val req = Request.Builder().url("https://graphql.anilist.co").post(badan).build()
        return klien.newCall(req).batalBisa { r ->
            check(r.isSuccessful)
            JSONObject(r.body!!.string()).getJSONObject("data")
        }
    }

    /** null bila gagal dimuat; waktu dalam detik epoch. */
    suspend fun jadwal(id: List<Int>, dari: Long, sampai: Long): List<Tayang>? =
        withContext(Dispatchers.IO) {
            cobaBatal {
                val q = "query(\$p:Int,\$i:[Int],\$a:Int,\$b:Int){Page(page:\$p,perPage:50){" +
                    "pageInfo{hasNextPage} airingSchedules(mediaId_in:\$i,airingAt_greater:\$a," +
                    "airingAt_lesser:\$b,sort:TIME){mediaId episode airingAt}}}"
                val hasil = mutableListOf<Tayang>()
                var hal = 1
                do {
                    val page = tanya(q, JSONObject().put("p", hal).put("i", JSONArray(id))
                        .put("a", dari).put("b", sampai)).getJSONObject("Page")
                    val a = page.getJSONArray("airingSchedules")
                    for (n in 0 until a.length()) a.getJSONObject(n).let {
                        hasil += Tayang(it.getInt("mediaId"), it.getInt("episode"), it.getLong("airingAt"))
                    }
                    val lagi = page.getJSONObject("pageInfo").getBoolean("hasNextPage")
                    hal++
                } while (lagi && hal <= 5)
                hasil
            }.getOrNull()
        }

    /**
     * Rentang lewati intro dan outro dalam milidetik dari AniSkip
     * (op/mixed-op dan ed/mixed-ed), pola tombol Lewati Intro/Outro
     * REA. Masing-masing null bila datanya belum ada.
     */
    suspend fun lewati(id: Int, episode: Int, durasiMs: Long):
        Pair<LongRange?, LongRange?> =
        withContext(Dispatchers.IO) {
            cobaBatal {
                val mal = tanya("query(\$i:Int){Media(id:\$i){idMal}}", JSONObject().put("i", id))
                    .getJSONObject("Media").getInt("idMal")
                val url = "https://api.aniskip.com/v2/skip-times/$mal/$episode" +
                    "?types[]=op&types[]=mixed-op&types[]=ed&types[]=mixed-ed" +
                    "&episodeLength=${durasiMs / 1000}"
                klien.newCall(Request.Builder().url(url).build()).batalBisa { r ->
                    val hasil = JSONObject(r.body!!.string()).getJSONArray("results")
                    var op: LongRange? = null
                    var ed: LongRange? = null
                    for (n in 0 until hasil.length()) {
                        val o = hasil.getJSONObject(n)
                        val i = o.getJSONObject("interval")
                        val rentang = (i.getDouble("startTime") * 1000).toLong()..
                            (i.getDouble("endTime") * 1000).toLong()
                        when (o.optString("skipType")) {
                            "op", "mixed-op" -> if (op == null) op = rentang
                            "ed", "mixed-ed" -> if (ed == null) ed = rentang
                        }
                    }
                    op to ed
                }
            }.getOrElse { null to null }
        }

    private val cacheInfoEpisode =
        java.util.concurrent.ConcurrentHashMap<Int, InfoEpisode>()

    /** Thumbnail cuplikan + judul asli per episode dari
     *  metadata streamingEpisodes AniList, diambil malas
     *  per judul saat Detail dibuka (bukan bulk, bukan
     *  frame video). Satu permintaan untuk keduanya.
     *  Gagal/kosong = peta kosong, UI memakai poster seri
     *  seragam dan teks Episode nomor. */
    suspend fun infoEpisode(id: Int): InfoEpisode {
        cacheInfoEpisode[id]?.let { return it }
        val hasil = withContext(Dispatchers.IO) {
            cobaBatal {
                val media = tanya(
                    "query(\$i:Int){Media(id:\$i){" +
                        "streamingEpisodes{title thumbnail}}}",
                    JSONObject().put("i", id)).getJSONObject("Media")
                val daftar =
                    media.optJSONArray("streamingEpisodes")
                InfoEpisode(
                    gambar = uraiThumbnailStreaming(daftar),
                    nama = uraiNamaEpisode(daftar))
            }.getOrNull()
        } ?: return InfoEpisode()
        if (hasil.gambar.isNotEmpty() || hasil.nama.isNotEmpty())
            cacheInfoEpisode[id] = hasil
        return hasil
    }

    /** Thumbnail saja (kompatibilitas pemanggil lama). */
    suspend fun thumbnailEpisode(id: Int): Map<Int, String> =
        infoEpisode(id).gambar

    /** Rentang pembuka saja (kompatibilitas pemanggil lama). */
    suspend fun pembuka(id: Int, episode: Int, durasiMs: Long): LongRange? =
        lewati(id, episode, durasiMs).first
}




/** Urai streamingEpisodes: nomor dari awal judul
 *  "Episode 12 - ..." / "12 - ...", thumbnail unik saja.
 *  URL berulang dibuang supaya tidak seragam palsu. */
internal fun uraiThumbnailStreaming(a: JSONArray?):
    Map<Int, String> {
    if (a == null) return emptyMap()
    val mentah = LinkedHashMap<Int, String>()
    for (n in 0 until a.length()) {
        val o = a.optJSONObject(n) ?: continue
        val judul = o.optString("title").trim()
        val url = o.optString("thumbnail").trim()
        if (url.isBlank()) continue
        val angka = judul.removePrefix("Episode").trim()
            .takeWhile { it.isDigit() }.toIntOrNull() ?: continue
        if (angka > 0 && angka !in mentah) mentah[angka] = url
    }
    val hitung = mentah.values.groupingBy {
        it.substringBefore('?').lowercase() }.eachCount()
    return mentah.filterValues {
        (hitung[it.substringBefore('?').lowercase()] ?: 0) == 1 }
}

/** Urai judul episode dari streamingEpisodes: nama sesudah
 *  nomor, mis. "Episode 12 - Nama" / "12 - Nama" /
 *  "Episode 12: Nama". Tanpa nama asli (hanya "Episode 12")
 *  tidak dikarang: episode itu absen dari peta dan UI
 *  menampilkan teks Episode nomor. Nama bahasa metadata
 *  apa adanya (umumnya Inggris), tidak diterjemahkan. */
internal fun uraiNamaEpisode(a: JSONArray?):
    Map<Int, String> {
    if (a == null) return emptyMap()
    val hasil = LinkedHashMap<Int, String>()
    for (n in 0 until a.length()) {
        val o = a.optJSONObject(n) ?: continue
        val judul = o.optString("title").trim()
        val sisa = judul.removePrefix("Episode").trim()
        val angka = sisa.takeWhile { it.isDigit() }
            .toIntOrNull() ?: continue
        if (angka <= 0 || angka in hasil) continue
        val nama = sisa.dropWhile { it.isDigit() }.trim()
            .removePrefix("-").removePrefix(":")
            .removePrefix("–").trim()
        if (nama.isNotBlank() &&
            !nama.equals("Episode $angka", ignoreCase = true))
            hasil[angka] = nama
    }
    return hasil
}

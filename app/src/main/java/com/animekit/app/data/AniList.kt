package com.animekit.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

data class Tayang(val id: Int, val episode: Int, val waktu: Long)

/** Jadwal tayang dari AniList dan waktu pembuka dari AniSkip. */
object AniList {
    private fun tanya(q: String, v: JSONObject): JSONObject {
        val badan = JSONObject().put("query", q).put("variables", v).toString()
            .toRequestBody("application/json".toMediaType())
        val req = Request.Builder().url("https://graphql.anilist.co").post(badan).build()
        return Katalog.http.newCall(req).execute().use { r ->
            check(r.isSuccessful)
            JSONObject(r.body!!.string()).getJSONObject("data")
        }
    }

    /** null bila gagal dimuat; waktu dalam detik epoch. */
    suspend fun jadwal(id: List<Int>, dari: Long, sampai: Long): List<Tayang>? =
        withContext(Dispatchers.IO) {
            runCatching {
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
            runCatching {
                val mal = tanya("query(\$i:Int){Media(id:\$i){idMal}}", JSONObject().put("i", id))
                    .getJSONObject("Media").getInt("idMal")
                val url = "https://api.aniskip.com/v2/skip-times/$mal/$episode" +
                    "?types[]=op&types[]=mixed-op&types[]=ed&types[]=mixed-ed" +
                    "&episodeLength=${durasiMs / 1000}"
                Katalog.http.newCall(Request.Builder().url(url).build()).execute().use { r ->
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

    /** Banner + poster besar satu judul untuk hero/detail. */
    data class GambarHD(val banner: String = "", val poster: String = "")

    private val cacheGambar = mutableMapOf<Int, GambarHD>()

    /**
     * Banner/poster resolusi besar untuk hero Unggulan dan banner
     * Detail. Katalog lokal bannernya lebar maks 960 (poster 372):
     * dipotong ke hero potret 530dp / banner detail 360dp hasilnya
     * buram, apalagi banner ultra-lebar 960x202 (rasio 4,75: crop
     * kotak membesarkan 4,6x, versi AniList 1900x400 pun 2,3x).
     * Jadi dua-duanya diambil: banner asli AniList, dan poster
     * besar Kitsu 550x780 (satu permintaan pemetaan AniList->Kitsu
     * untuk semua id; terbukti live Black Clover S2 + FMA). Zona
     * potret/kotak memakai poster bila banner terlalu lebar.
     * Poster asli Kitsu 2715x3840 tidak dipakai: 5 MB per judul
     * terlalu berat kuota; varian large 550x780 hanya +-64 KB.
     * Gagal = kosong, pemanggil tetap memakai gambar katalog.
     */
    suspend fun gambarHD(id: List<Int>): Map<Int, GambarHD> =
        withContext(Dispatchers.IO) {
            val kurang = id.distinct().filter { it !in cacheGambar }
            if (kurang.isNotEmpty()) {
                val hasil = mutableMapOf<Int, GambarHD>()
                runCatching {
                    val q = "query(\$i:[Int]){Page(perPage:50){media(id_in:\$i){" +
                        "id bannerImage coverImage{extraLarge}}}}"
                    val media = tanya(q, JSONObject().put("i", JSONArray(kurang)))
                        .getJSONObject("Page").getJSONArray("media")
                    for (n in 0 until media.length()) {
                        val m = media.getJSONObject(n)
                        hasil[m.getInt("id")] = GambarHD(
                            banner = m.optString("bannerImage"),
                            poster = m.optJSONObject("coverImage")
                                ?.optString("extraLarge") ?: "")
                    }
                }
                // Poster besar Kitsu menggantikan cover AniList yang
                // lebih kecil; gagal = cover AniList tetap dipakai.
                runCatching {
                    val url = "https://kitsu.io/api/edge/mappings" +
                        "?filter[externalSite]=anilist/anime" +
                        "&filter[externalId]=" + kurang.joinToString(",") +
                        "&include=item&fields[anime]=posterImage&page[limit]=20"
                    val teks = Katalog.http.newCall(Request.Builder().url(url)
                        .header("Accept", "application/vnd.api+json").build())
                        .execute().use { r -> check(r.isSuccessful); r.body!!.string() }
                    val akar = JSONObject(teks)
                    val posterKitsu = mutableMapOf<String, String>()
                    val masuk = akar.optJSONArray("included")
                    if (masuk != null) for (n in 0 until masuk.length()) {
                        val a = masuk.getJSONObject(n)
                        val pi = a.optJSONObject("attributes")
                            ?.optJSONObject("posterImage")
                        val besar = pi?.optString("original")
                            ?.ifBlank { pi.optString("large") } ?: ""
                        if (besar.isNotBlank()) posterKitsu[a.getString("id")] = besar
                    }
                    val data = akar.optJSONArray("data")
                    if (data != null) for (n in 0 until data.length()) {
                        val m = data.getJSONObject(n)
                        val anilistId = m.optJSONObject("attributes")
                            ?.optString("externalId")?.toIntOrNull() ?: continue
                        val kitsuId = m.optJSONObject("relationships")
                            ?.optJSONObject("item")?.optJSONObject("data")
                            ?.optString("id") ?: continue
                        val besar = posterKitsu[kitsuId] ?: continue
                        hasil[anilistId] = (hasil[anilistId] ?: GambarHD())
                            .copy(poster = besar)
                    }
                }
                cacheGambar.putAll(hasil)
            }
            id.mapNotNull { i -> cacheGambar[i]?.let { i to it } }.toMap()
        }

    /** Rentang pembuka saja (kompatibilitas pemanggil lama). */
    suspend fun pembuka(id: Int, episode: Int, durasiMs: Long): LongRange? =
        lewati(id, episode, durasiMs).first
}




package com.animekit.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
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
    suspend fun infoEpisode(id: Int,
                            jumlahEpisode: Int = 0,
                            bahasa: String = "en"): InfoEpisode {
        cacheInfoEpisode[id]?.let {
            return it.copy(nama =
                terjemahJudulEpisode(it.nama, bahasa)) }
        val dasar = withContext(Dispatchers.IO) {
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
        } ?: InfoEpisode()
        // streamingEpisodes AniList jarang lengkap: judul
        // berlisensi (mis. Fruits Basket) punya nama semua
        // episode, judul lain kosong/sebagian (akar laporan
        // 2026-12-31 "kenapa cuma ini yang benar"). Episode
        // yang namanya hilang dilengkapi metadata Kitsu
        // lewat pemetaan id AniList yang sama, bukan hanya
        // saat AniList kosong total; nama AniList menang
        // per episode.
        val kurang = jumlahEpisode <= 0 ||
            (1..jumlahEpisode).any { it !in dasar.nama }
        val hasil = if (!kurang) dasar else dasar.copy(
            nama = namaEpisodeKitsu(id, bahasa) + dasar.nama)
        if (hasil.gambar.isNotEmpty() || hasil.nama.isNotEmpty())
            cacheInfoEpisode[id] = hasil
        return hasil.copy(nama =
            terjemahJudulEpisode(hasil.nama, bahasa))
    }

    /** Judul asli per episode dari Kitsu (cadangan saat
     *  streamingEpisodes AniList kosong/gagal), diambil
     *  malas per judul saat Detail dibuka. Pemetaan id
     *  AniList -> id Kitsu, lalu episode per halaman 20
     *  (batas API), maks 50 halaman sejajar bertahap.
     *  Gagal = peta kosong, UI teks Episode nomor. */
    private suspend fun namaEpisodeKitsu(id: Int,
                                         bahasa: String):
        Map<Int, String> = withContext(Dispatchers.IO) {
        cobaBatal {
            suspend fun ambil(url: String): JSONObject =
                klien.newCall(Request.Builder().url(url)
                    .header("Accept",
                        "application/vnd.api+json").build())
                    .batalBisa { r ->
                        check(r.isSuccessful)
                        JSONObject(r.body!!.string())
                    }
            // include=item wajib: tanpa itu relationships
            // .item tidak membawa data id dan cadangan ini
            // tidak pernah jalan (akar judul episode tetap
            // kosong walau metadata Kitsu ada, 2026-12-31).
            val peta = ambil(
                "https://kitsu.app/api/edge/mappings" +
                    "?filter%5BexternalSite%5D=anilist%2Fanime" +
                    "&filter%5BexternalId%5D=$id" +
                    "&include=item" +
                    "&fields%5Banime%5D=episodeCount")
            val kitsuId = peta.optJSONArray("data")
                ?.optJSONObject(0)
                ?.optJSONObject("relationships")
                ?.optJSONObject("item")
                ?.optJSONObject("data")
                ?.optString("id")?.takeIf { it.isNotBlank() }
                ?: return@cobaBatal emptyMap()
            fun urlHalaman(offset: Int) =
                "https://kitsu.app/api/edge/anime/$kitsuId" +
                    "/episodes?page%5Blimit%5D=20" +
                    "&page%5Boffset%5D=$offset" +
                    "&fields%5Bepisodes%5D=number" +
                    ",canonicalTitle,titles"
            val pertama = ambil(urlHalaman(0))
            val hasil = LinkedHashMap(
                uraiNamaKitsu(pertama.optJSONArray("data"), bahasa))
            val total = pertama.optJSONObject("meta")
                ?.optInt("count", 0) ?: 0
            val halaman = minOf(50,
                (total + 19) / 20)
            var berikut = 1
            while (berikut < halaman) {
                val rentang = berikut until
                    minOf(halaman, berikut + 5)
                val petaHalaman = coroutineScope {
                        rentang.map { h ->
                            async {
                                cobaBatal {
                                    uraiNamaKitsu(
                                        ambil(urlHalaman(h * 20))
                                            .optJSONArray("data"),
                                        bahasa)
                                }.getOrElse { emptyMap() }
                            }
                        }.map { it.await() }
                    }
                petaHalaman.forEach { hasil.putAll(it) }
                berikut += 5
            }
            hasil
        }.getOrElse { emptyMap() }
    }

    private val cacheTerjemahJudul =
        java.util.concurrent.ConcurrentHashMap<String, String>()

    /** Judul episode mengikuti bahasa aplikasi: metadata
     *  umumnya Inggris, diterjemahkan per judul saat Detail
     *  dibuka (batch 50, cache per bahasa+teks). Bahasa
     *  Inggris = apa adanya; gagal = teks asli, bukan
     *  karangan. */
    private suspend fun terjemahJudulEpisode(
        nama: Map<Int, String>, bahasa: String):
        Map<Int, String> {
        val tl = when (bahasa) {
            "zh-Hans" -> "zh-CN"
            else -> bahasa
        }
        if (tl == "en" || nama.isEmpty()) return nama
        val belum = nama.values.distinct()
            .filter { !cacheTerjemahJudul.containsKey("$tl\u0000$it") }
        if (belum.isNotEmpty()) withContext(Dispatchers.IO) {
            for (batch in belum.chunked(50)) cobaBatal {
                val q = batch.joinToString("&") {
                    "q=" + java.net.URLEncoder.encode(it, "UTF-8") }
                val url = "https://clients5.google.com" +
                    "/translate_a/t?client=dict-chrome-ex" +
                    "&sl=auto&tl=$tl&$q"
                val isi = klien.newCall(
                    Request.Builder().url(url).build())
                    .batalBisa { r ->
                        check(r.isSuccessful)
                        r.body!!.string() }
                val hasil = uraiTerjemahJudul(isi, batch.size)
                batch.zip(hasil).forEach { (asal, jadi) ->
                    if (jadi.isNotBlank())
                        cacheTerjemahJudul["$tl\u0000$asal"] = jadi }
            }
        }
        return nama.mapValues { (_, teks) ->
            cacheTerjemahJudul["$tl\u0000$teks"] ?: teks }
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

/** Urai judul episode Kitsu: nomor + titles.en, cadangan
 *  canonicalTitle. Tanpa nama asli (kosong / hanya
 *  "Episode nomor") tidak dikarang. */
internal fun uraiNamaKitsu(a: JSONArray?,
                           bahasa: String = "en"):
    Map<Int, String> {
    if (a == null) return emptyMap()
    val hasil = LinkedHashMap<Int, String>()
    for (n in 0 until a.length()) {
        val at = a.optJSONObject(n)
            ?.optJSONObject("attributes") ?: continue
        val angka = at.optInt("number", 0)
        if (angka <= 0 || angka in hasil) continue
        val judul = at.optJSONObject("titles")
        val nama = (if (bahasa == "ja")
            judul?.optString("ja_jp")?.trim()
                ?.takeIf { it.isNotBlank() } else null)
            ?: judul?.optString("en")?.trim()
                ?.takeIf { it.isNotBlank() }
            ?: judul?.optString("en_jp")?.trim()
                ?.takeIf { it.isNotBlank() }
            ?: at.optString("canonicalTitle").trim()
        if (nama.isNotBlank() &&
            !nama.equals("Episode $angka", ignoreCase = true))
            hasil[angka] = nama
    }
    return hasil
}


/** Urai jawaban terjemahan judul: daftar teks polos atau
 *  pasangan [teks, kodeBahasa]; jumlah wajib persis. */
internal fun uraiTerjemahJudul(isi: String, jumlah: Int):
    List<String> {
    val a = JSONArray(isi)
    require(a.length() == jumlah)
    return (0 until a.length()).map { n ->
        val e = a.opt(n)
        when (e) {
            is JSONArray -> e.optString(0).trim()
            else -> e?.toString()?.trim().orEmpty()
        }
    }
}

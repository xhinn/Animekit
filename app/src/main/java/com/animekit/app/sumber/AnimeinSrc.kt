package com.animekit.app.sumber

import com.animekit.app.config.SumberCfg
import org.json.JSONArray
import org.json.JSONObject

/**
 * Sumber Animein — klien API resmi aplikasi ANIMEIN (bukan scrape HTML).
 *
 * PETA ENDPOINT DARI SUMBER TERBUKA, BUKAN KARANGAN: plugin CloudStream
 * Young12-think/Cloudstream, plugin/AnimeinProvider (Animein.kt,
 * AnimeinDomain.kt, AnimeMetadata.kt) — dibaca langsung dari repo itu
 * 2026-12-03. APK-nya sendiri (okeko.animein.stream 5.2.3) TIDAK berhasil
 * diunduh dari VM: apkcube/apkpure menolak curl (403) dan tombol unduhnya
 * digerakkan JavaScript — unduh APK butuh browser. Bila APK kelak didapat,
 * bandingkan peta ini dengan hasil jadx dan perbaiki bila berbeda.
 *
 * VERIFIKASI LIVE DARI VM (2026-12-03, curl + UA okhttp/4.12.0):
 * - Situs web MATI: animeinweb.com masih pemeliharaan
 *   ("ANIMEIN Web sedang dalam pemeliharaan"), animein.net + api.animein.net
 *   + xyz-api.animein.net diblokir Cloudflare (403 "Just a moment...").
 * - Host gate.nextanimelist.com HIDUP dari VM: GET data/setup/data
 *   menjawab 200 dengan domain_api = https://xyz-api.animein.net/
 *   (key_status active) — backend-nya hidup, hanya gerbang VM yang diblokir.
 *   Tapi gate HANYA melayani setup: semua endpoint lain di gate menjawab
 *   403 Forbidden. Jadi jumlah judul TIDAK TERVERIFIKASI dari VM.
 * - storages.animein.net juga 403 dari VM (Cloudflare).
 * - Status remote JSON (raw.githubusercontent.com/Young12-think/cloudstream
 *   /main/sites-anime.json): animein "active", domain
 *   [xyz-api.animein.net, api.animein.net].
 * - HP pengguna yang menentukan: seperti Kuramanime, API ini kemungkinan
 *   besar bisa dijangkau dari HP walau VM diblokir. Bila di HP pun gagal,
 *   sumber ini melempar IllegalStateException dengan pesan yang jelas dan
 *   rantai sumber aplikasi lanjut ke sumber berikutnya.
 *
 * Peta API (auth di tiap panggil: id_user=0&key_client=guest&apk_ver=5.2.2;
 * header User-Agent: okhttp/4.12.0, apk_ver: 5.2.2):
 * - GET data/setup/data -> data.domain_api.value (domain API hidup)
 * - GET data/home/list_new_episode?page&limit=100 (beranda; cadangan
 *   3/2/home/hot, 3/2/home/new, 3/2/home/popular)
 * - GET 3/2/schedule/data?day=SENIN..&page&limit (jadwal; tidak dipakai di sini)
 * - GET data/movie/find?page&query=... (cari; kunci dicoba: query, q, search,
 *   keyword, title, name; cadangan 3/2/explore/movie)
 * - GET 3/2/movie/detail/{id} -> data.movie {title, image_poster,
 *   image_cover, synopsis/description, status, type, score/rating, genre,
 *   aired_start/year} + data.season
 * - GET 3/2/movie/episode/{id} -> larik episode {id, index/episode/number,
 *   title, image} (cadangan: larik episode di dalam detail)
 * - GET 3/2/episode/streamnew/{episodeId} -> data.server[] {link/url, name,
 *   quality, type}; langsung bila type=direct atau tautan mengandung
 *   .mp4/.m3u8/googlevideo/storages.animein/assets_xyz, dengan
 *   Referer = apiBase. Tautan embed lain TIDAK diurai di sini (butuh
 *   ekstraktor generik ala CloudStream) — selesaikanVideo gagal jujur bila
 *   tidak ada satu pun aliran langsung.
 * - Amplop jawaban: {error: bool, data: {...}}; daftar di bawah
 *   data.movie/movies/list/items/results (atau larik apa pun di data).
 */
class AnimeinSrc(
    private val cfg: SumberCfg
) : Sumber {

    override val id: String = cfg.id
    override val nama: String = cfg.nama
    override val baseUrl: String = cfg.baseUrl

    companion object {
        private const val API_UTAMA = "https://xyz-api.animein.net"
        private const val API_CADANGAN = "https://api.animein.net"
        private const val GATE = "https://gate.nextanimelist.com"
        private const val VERSI_APK = "5.2.2"
        private const val BATAS_HALAMAN = 100
        private const val MAKS_HALAMAN_CARI = 10

        private val HEADER_API = mapOf(
            "User-Agent" to "okhttp/4.12.0",
            "apk_ver" to VERSI_APK
        )

        /** Kunci cari yang dicoba berurutan (seperti provider CloudStream). */
        private val KUNCI_CARI = listOf("query", "q", "search", "keyword", "title", "name")

        /** Jalur cari yang dicoba berurutan. */
        private val JALUR_CARI = listOf("data/movie/find", "3/2/explore/movie")

        /** Jalur beranda yang dicoba berurutan sampai ada isinya. */
        private val JALUR_BERANDA = listOf(
            "data/home/list_new_episode",
            "3/2/home/hot",
            "3/2/home/new",
            "3/2/home/popular"
        )

        private fun paramAuth(): String = "id_user=0&key_client=guest&apk_ver=$VERSI_APK"

        /**
         * Pesan yang sama dipakai di semua jalur saat API tidak bisa dijangkau:
         * kemungkinan besar Cloudflare memblokir jaringan itu (terbukti dari VM),
         * bukan salah alamat — HP yang menentukan.
         */
        const val PESAN_API_TIDAK_TERJANGKAU =
            "API Animein tidak bisa dijangkau dari jaringan ini " +
                "(kemungkinan diblokir Cloudflare); coba dari HP."
    }

    /** Domain API yang sedang dipakai (hasil tentukanDasar, atau bawaan). */
    @Volatile
    private var apiDasar: String = API_UTAMA

    /** Sekali ditentukan, jangan panggil setup berulang kali. */
    @Volatile
    private var dasarDitentukan: Boolean = false

    // ------------------------------------------------------------ HTTP + JSON

    /** Ambil satu alamat sebagai JSONObject; null bila gagal / bukan JSON. */
    private suspend fun ambilJson(alamat: String): JSONObject? {
        val teks = try {
            HttpKlien.ambilTeks(alamat, header = HEADER_API)
        } catch (e: Exception) {
            return null
        }
        if (!teks.trimStart().startsWith("{")) return null
        return try {
            JSONObject(teks)
        } catch (e: Exception) {
            null
        }
    }

    /** Tentukan domain API hidup lewat setup (gate ikut dicoba, seperti provider). */
    private suspend fun tentukanDasar(paksa: Boolean = false) {
        if (dasarDitentukan && !paksa) return
        val host = listOf(apiDasar, API_UTAMA, API_CADANGAN, GATE).distinct()
        for (h in host) {
            val json = ambilJson("$h/data/setup/data?${paramAuth()}") ?: continue
            val nilai = json.optJSONObject("data")
                ?.optJSONObject("domain_api")
                ?.opt("value")?.toString()?.trim()?.trimEnd('/')
            if (nilai.isNullOrBlank() || !nilai.startsWith("http", ignoreCase = true)) continue
            apiDasar = nilai
            break
        }
        dasarDitentukan = true
    }

    private fun bangunUrl(dasar: String, jalur: String, param: Map<String, String>): String {
        val tambahan = if (param.isEmpty()) {
            ""
        } else {
            "&" + param.entries.joinToString("&") {
                "${it.key}=${java.net.URLEncoder.encode(it.value, "UTF-8")}"
            }
        }
        return "$dasar/${jalur.trimStart('/')}?${paramAuth()}$tambahan"
    }

    /**
     * Panggil satu endpoint API; coba tiap host berurutan sampai ada jawaban
     * JSON tanpa error. Null bila semua host gagal.
     */
    private suspend fun api(jalur: String, param: Map<String, String> = emptyMap()): JSONObject? {
        tentukanDasar()
        val dicoba = listOf(apiDasar, API_UTAMA, API_CADANGAN).distinct()
        for (dasar in dicoba) {
            val json = ambilJson(bangunUrl(dasar, jalur, param)) ?: continue
            if (json.optBoolean("error", false)) continue
            apiDasar = dasar
            return json
        }
        tentukanDasar(paksa = true)
        if (apiDasar !in dicoba) {
            val json = ambilJson(bangunUrl(apiDasar, jalur, param))
            if (json != null && !json.optBoolean("error", false)) return json
        }
        return null
    }

    /** Ambil larik di bawah data.{kunci...} (atau di akar); kosong bila tidak ada. */
    private fun larikDiBawah(root: JSONObject?, vararg kunci: String, cariApaPun: Boolean = false): JSONArray {
        if (root == null) return JSONArray()
        val data = root.opt("data")
        if (data is JSONArray) return data
        if (data is JSONObject) {
            for (k in kunci) {
                val v = data.optJSONArray(k)
                if (v != null) return v
            }
        }
        for (k in kunci) {
            val v = root.optJSONArray(k)
            if (v != null) return v
        }
        if (cariApaPun && data is JSONObject) {
            val nama = data.keys()
            while (nama.hasNext()) {
                val v = data.optJSONArray(nama.next()) ?: continue
                if (v.length() > 0 && v.opt(0) is JSONObject) return v
            }
        }
        return JSONArray()
    }

    /** Ambil string pertama yang tidak kosong dari beberapa kunci (seperti jStr provider). */
    private fun teks(obj: JSONObject?, vararg kunci: String): String? {
        if (obj == null) return null
        for (k in kunci) {
            val v = obj.opt(k)
            if (v == null || v === JSONObject.NULL || v is Boolean || v is JSONObject || v is JSONArray) continue
            val s = v.toString().trim()
            if (s.isNotBlank() && !s.equals("null", ignoreCase = true)) return s
        }
        return null
    }

    /** Jadikan alamat relatif absolut terhadap apiBase (seperti fullUrl provider). */
    private fun urlPenuh(u: String?): String? {
        val s = u?.trim()
        if (s.isNullOrBlank() || s.equals("null", ignoreCase = true)) return null
        return when {
            s.startsWith("//") -> "https:$s"
            s.contains("://") -> perbaikiUrl(s)
            else -> perbaikiUrl("$apiDasar/${s.trimStart('/')}")
        }
    }

    /** Rapikan garis miring ganda di dalam URL (kecuali sesudah skema). */
    private fun perbaikiUrl(u: String): String {
        val idx = u.indexOf("://")
        if (idx < 0) return u
        val skema = u.substring(0, idx + 3)
        val sisa = u.substring(idx + 3).replace(Regex("/+"), "/")
        return skema + sisa
    }

    /** Bersihkan teks sinopsis dari karakter rusak (seperti cleanText provider). */
    private fun bersihkanTeks(s: String?): String? = s
        ?.replace("\u00e2\u20ac\u0153", "\u201c")
        ?.replace("\u00e2\u20ac\u009d", "\u201d")
        ?.replace("\u00e2\u20ac\u2122", "\u2019")
        ?.replace("\u00e2\u20ac\u201d", "\u2014")
        ?.replace("\u00e2\u20ac\u00a6", "\u2026")
        ?.trim()

    private fun tahunDari(obj: JSONObject?): Int? =
        teks(obj, "aired_start")?.take(4)?.toIntOrNull()?.takeIf { it > 1900 }
            ?: teks(obj, "year")?.toIntOrNull()

    private fun statusDari(s: String?): String? = when (s?.uppercase()) {
        "ONGOING" -> "Ongoing"
        "FINISHED", "COMPLETED" -> "Completed"
        else -> s
    }

    // ---------------------------------------------------------------- Beranda

    override suspend fun beranda(): List<Judul> {
        for (jalur in JALUR_BERANDA) {
            val root = api(jalur, mapOf("page" to "1", "limit" to BATAS_HALAMAN.toString()))
            val daftar = parseFilm(root)
            if (daftar.isNotEmpty()) return daftar
        }
        throw IllegalStateException(PESAN_API_TIDAK_TERJANGKAU)
    }

    // ------------------------------------------------------------------- Cari

    override suspend fun cari(kata: String): List<Judul> {
        val q = kata.trim()
        if (q.isBlank()) return emptyList()
        for (jalur in JALUR_CARI) {
            // Garis dasar: halaman 1 TANPA kata kunci. Bila hasil cari sama
            // persis dengan garis dasar, situs mengabaikan kata kunci —
            // jangan laporkan daftar generik itu sebagai hasil cari.
            val dasar = idDari(cariSatu(jalur, null, 1))
            for (kunci in KUNCI_CARI) {
                val pertama = cariSatu(jalur, kunci to q, 1)
                if (pertama.length() == 0) continue
                if (dasar.isNotEmpty() && idDari(pertama) == dasar) continue
                return kumpulkanCari(jalur, kunci, q, pertama)
            }
        }
        return emptyList()
    }

    /** Satu halaman cari; kunci null = tanpa kata kunci (untuk garis dasar). */
    private suspend fun cariSatu(jalur: String, kunciNilai: Pair<String, String>?, halaman: Int): JSONArray {
        val param = mutableMapOf("page" to halaman.toString())
        if (kunciNilai != null) param[kunciNilai.first] = kunciNilai.second
        return larikDiBawah(api(jalur, param), "movie", "movies", "list", "items", "results", cariApaPun = true)
    }

    private fun idDari(larik: JSONArray): List<String> =
        (0 until minOf(larik.length(), 10)).mapNotNull { teks(larik.optJSONObject(it), "id") }

    /** Kumpulkan semua halaman cari sampai kosong (maks. 10 halaman). */
    private suspend fun kumpulkanCari(jalur: String, kunci: String, q: String, pertama: JSONArray): List<Judul> {
        val terlihat = HashSet<String>()
        val semua = JSONArray()
        var halaman = 1
        var larik = pertama
        while (true) {
            var ditambah = 0
            for (i in 0 until larik.length()) {
                val obj = larik.optJSONObject(i) ?: continue
                val id = teks(obj, "id") ?: continue
                if (terlihat.add(id)) {
                    semua.put(obj)
                    ditambah++
                }
            }
            if (ditambah == 0 || halaman >= MAKS_HALAMAN_CARI) break
            halaman++
            larik = cariSatu(jalur, kunci to q, halaman)
        }
        return parseLarikFilm(semua)
    }

    // ----------------------------------------------------------------- Detail

    override suspend fun detail(judul: Judul): JudulDetail {
        val id = judul.alamat.substringAfterLast("/").substringBefore("?").trim()
        if (id.isBlank()) throw IllegalStateException(PESAN_API_TIDAK_TERJANGKAU)
        val akar = api("3/2/movie/detail/$id")
            ?: throw IllegalStateException(PESAN_API_TIDAK_TERJANGKAU)
        val dataObj = akar.optJSONObject("data")
        val film = dataObj?.optJSONObject("movie") ?: dataObj
        val namaJudul = teks(film, "title") ?: throw IllegalStateException(PESAN_API_TIDAK_TERJANGKAU)

        val poster = urlPenuh(teks(film, "image_poster") ?: teks(film, "image_cover"))
        val sinopsis = bersihkanTeks(teks(film, "synopsis", "description"))

        var larikEp = larikDiBawah(api("3/2/movie/episode/$id"), "episode", "episodes", "list")
        if (larikEp.length() == 0) {
            larikEp = larikDiBawah(akar, "episode", "episodes")
        }
        val episode = parseEpisode(larikEp)
        return JudulDetail(
            judul = judul.copy(judul = namaJudul, poster = poster ?: judul.poster),
            sinopsis = sinopsis?.ifBlank { null },
            episode = episode
        )
    }

    // ------------------------------------------------------------------ Video

    override suspend fun selesaikanVideo(episode: Episode): List<VideoSumber> {
        val epId = episode.alamat
            .removePrefix("animein://episode/")
            .substringAfterLast("/").substringBefore("?").trim()
        if (epId.isBlank()) throw IllegalStateException(PESAN_API_TIDAK_TERJANGKAU)
        val akar = api("3/2/episode/streamnew/$epId")
            ?: throw IllegalStateException(PESAN_API_TIDAK_TERJANGKAU)
        val server = akar.optJSONObject("data")?.optJSONArray("server") ?: JSONArray()
        val terkumpul = LinkedHashMap<String, VideoSumber>()
        for (i in 0 until server.length()) {
            val s = server.optJSONObject(i) ?: continue
            val tautan = urlPenuh(teks(s, "link", "url")) ?: continue
            if (terkumpul.containsKey(tautan)) continue
            val tipe = teks(s, "type").orEmpty()
            val langsung = tipe.equals("direct", ignoreCase = true) ||
                tautan.contains(".mp4", ignoreCase = true) ||
                tautan.contains(".m3u8", ignoreCase = true) ||
                tautan.contains("googlevideo", ignoreCase = true) ||
                tautan.contains("storages.animein", ignoreCase = true) ||
                tautan.contains("assets_xyz", ignoreCase = true)
            if (!langsung) continue
            val namaServer = teks(s, "name") ?: "Animein"
            val kualitas = teks(s, "quality").orEmpty()
            val label = if (kualitas.isBlank()) namaServer else "$kualitas - $namaServer"
            terkumpul[tautan] = VideoSumber(
                label = label,
                server = namaServer,
                url = tautan,
                header = mapOf("Referer" to apiDasar)
            )
        }
        if (terkumpul.isEmpty()) {
            throw IllegalStateException(
                "Tidak ada aliran langsung dari Animein untuk episode ini " +
                    "(server embed belum diurai)."
            )
        }
        return terkumpul.values.toList()
    }

    // ------------------------------------------------------------------ Parse

    private fun parseFilm(root: JSONObject?): List<Judul> {
        if (root == null) return emptyList()
        return parseLarikFilm(
            larikDiBawah(root, "movie", "movies", "list", "items", "results", cariApaPun = true)
        )
    }

    private fun parseLarikFilm(larik: JSONArray): List<Judul> {
        val hasil = ArrayList<Judul>()
        for (i in 0 until larik.length()) {
            val obj = larik.optJSONObject(i) ?: continue
            val id = teks(obj, "id", "id_movie") ?: continue
            val judulTeks = teks(obj, "title", "movie_title") ?: continue
            val poster = urlPenuh(
                teks(obj, "image_poster", "image_cover", "poster", "image")
            )
            val tahun = tahunDari(obj)
            val status = statusDari(teks(obj, "status"))
            val info = listOfNotNull(
                tahun?.toString(),
                status
            ).joinToString(" • ").ifBlank { null }
            hasil.add(
                Judul(
                    id = "animein:$id",
                    judul = judulTeks,
                    poster = poster,
                    alamat = "$API_UTAMA/3/2/movie/detail/$id",
                    info = info
                )
            )
        }
        return hasil
    }

    private fun parseEpisode(larik: JSONArray): List<Episode> {
        val hasil = ArrayList<Episode>()
        for (i in 0 until larik.length()) {
            val obj = larik.optJSONObject(i) ?: continue
            val epId = teks(obj, "id") ?: continue
            val nomor = teks(obj, "index", "episode", "number")
                ?.toDoubleOrNull()?.toInt() ?: (i + 1)
            val judulEp = teks(obj, "title") ?: "Episode $nomor"
            hasil.add(
                Episode(
                    nomor = nomor,
                    judul = judulEp,
                    alamat = "animein://episode/$epId"
                )
            )
        }
        return hasil.sortedBy { it.nomor }
    }
}

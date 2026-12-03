package com.animekit.app.sumber

import com.animekit.app.config.SumberCfg
import org.json.JSONArray
import org.json.JSONObject

/**
 * Sumber Animein — klien API resmi aplikasi ANIMEIN (bukan scrape HTML).
 *
 * PETA ENDPOINT DARI BEDAH APK, BUKAN KARANGAN: jadx pada APK
 * okeko.animein.stream 5.2.3 (build 119, SHA-256 XAPK terverifikasi)
 * 2026-12-03 — Retrofit (paket w9), interceptor network/core.
 * - API utama: https://alpha-api.animein.net (hardcode, base TIDAK berubah
 *   lewat setup). xyz-api.animein.net HANYA host gambar.
 * - api.animein.net + gate.nextanimelist.com TIDAK ADA di APK (0 kemunculan).
 * - Setup: GET data/setup/data -> kunci data.domain_api_alpha.value
 *   (dibaca lalu dibuang; base tetap alpha-api).
 * - Auth: TIDAK ADA param query (interceptor justru menghapus
 *   id_user/key_client/apk_ver/dll). Header: Authorization Bearer +
 *   X-Guest-Token; token tamu dari POST auth/guest
 *   {app_id: "animein-apk", package_name: "okeko.animein.stream",
 *   timestamp: detik epoch} -> tokens.guest_token (+expires_in,
 *   refresh_after). Endpoint publik (beranda/detail/episode/stream)
 *   TIDAK wajib auth.
 * - Cari: 3/2/explore/movie + keyword. data/movie/find ADA di interface
 *   tapi TIDAK ADA pemanggil di 5.2.3 — tidak dipakai.
 * - UA pemutar: UA bawaan + " ANIMEIN/5.2.3".
 *
 * BATASAN (dari bedah): tipe server semi (WebView) dan web (browser luar)
 * belum ditangani — hanya direct yang bisa diputar ExoPlayer.
 *
 * VERIFIKASI LIVE: BELUM terbukti — VM diblokir Cloudflare (403) dan
 * jumlah judul tidak terverifikasi. HP pengguna yang menentukan; bila
 * gagal, sumber ini melempar IllegalStateException dengan pesan yang
 * jelas dan rantai sumber aplikasi lanjut ke sumber berikutnya.
 *
 * Peta API:
 * - GET data/setup/data -> data.domain_api_alpha.value
 * - GET data/home/list_new_episode?page&limit=100 (beranda; cadangan
 *   3/2/home/hot, 3/2/home/new, 3/2/home/popular)
 * - GET 3/2/schedule/data?day=SENIN..&page&limit (jadwal; tidak dipakai di sini)
 * - GET 3/2/explore/movie?keyword=...&page (cari)
 * - GET 3/2/movie/detail/{id} -> data.movie {title, image_poster,
 *   image_cover, synopsis/description, status, type, score/rating, genre,
 *   aired_start/year} + data.season
 * - GET 3/2/movie/episode/{id} -> larik episode {id, index/episode/number,
 *   title, image} (cadangan: larik episode di dalam detail)
 * - GET 3/2/episode/streamnew/{episodeId} -> data.server[] {link/url, name,
 *   quality, type}; langsung bila type=direct atau tautan mengandung
 *   .mp4/.m3u8/googlevideo/storages.animein/assets_xyz, dengan
 *   Referer = apiBase + User-Agent pemutar. Tautan embed lain TIDAK diurai
 *   di sini — selesaikanVideo gagal jujur bila tidak ada satu pun aliran
 *   langsung.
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
        private const val API_UTAMA = "https://alpha-api.animein.net"
        private const val VERSI_APK = "5.2.3"
        private const val BATAS_HALAMAN = 100
        private const val MAKS_HALAMAN_CARI = 10

        /** app_id tamu (hardcode di APK) + package aplikasi ANIMEIN. */
        private const val ID_APLIKASI_TAMU = "animein-apk"
        private const val PAKET_APLIKASI = "okeko.animein.stream"

        /**
         * Kunci cari yang dicoba berurutan. "keyword" dulu — itu kunci
         * nyata 3/2/explore/movie di APK; sisanya cadangan bila situs
         * mengabaikan kunci pertama (dijaga garis dasar di cari()).
         */
        private val KUNCI_CARI = listOf("keyword", "query", "q", "search", "title", "name")

        /**
         * Jalur cari. Hanya 3/2/explore/movie — data/movie/find ADA di
         * interface APK tapi TIDAK ADA pemanggil di 5.2.3 (mati).
         */
        private val JALUR_CARI = listOf("3/2/explore/movie")

        /** Jalur beranda yang dicoba berurutan sampai ada isinya. */
        private val JALUR_BERANDA = listOf(
            "data/home/list_new_episode",
            "3/2/home/hot",
            "3/2/home/new",
            "3/2/home/popular"
        )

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

    /** Token tamu (POST auth/guest) + batas berlakunya (epoch ms). */
    @Volatile
    private var tokenTamu: String? = null

    @Volatile
    private var tokenTamuBerlakuSampaiMs: Long = 0

    /**
     * Ambil token tamu (POST auth/guest) bila belum ada / sudah mau habis.
     * Null bila gagal — endpoint publik tidak wajib auth, jadi pemanggil
     * lanjut tanpa header auth. Token diperbarui sebelum habis, seperti
     * APK (refresh_after, bawaan 540 dtk; potong 30 dtk pengaman). Bila
     * gagal, jangan coba lagi selama 60 dtk. Token basi tidak pernah dikirim.
     */
    private suspend fun ambilTokenTamu(): String? {
        val sekarang = System.currentTimeMillis()
        if (sekarang < tokenTamuBerlakuSampaiMs) return tokenTamu
        tokenTamu = null
        val badan = JSONObject().apply {
            put("app_id", ID_APLIKASI_TAMU)
            put("package_name", PAKET_APLIKASI)
            put("timestamp", sekarang / 1000)
        }.toString()
        val teks = try {
            HttpKlien.ambilTeksPost(
                "$apiDasar/auth/guest",
                badan,
                header = mapOf("User-Agent" to "okhttp/4.12.0")
            )
        } catch (e: Exception) {
            tokenTamuBerlakuSampaiMs = sekarang + 60_000
            return null
        }
        val tokenObj = try {
            JSONObject(teks).optJSONObject("data")?.optJSONObject("tokens")
        } catch (e: Exception) {
            null
        } ?: run {
            tokenTamuBerlakuSampaiMs = sekarang + 60_000
            return null
        }
        val token = tokenObj.optString("guest_token").trim().ifBlank { null }
        val habis = tokenObj.optLong("expires_in", 0)
        if (token == null || habis <= 0) {
            tokenTamuBerlakuSampaiMs = sekarang + 60_000
            return null
        }
        val segar = if (tokenObj.has("refresh_after")) tokenObj.optLong("refresh_after", 540) else 540
        tokenTamu = token
        tokenTamuBerlakuSampaiMs = sekarang + minOf(segar, maxOf(1L, habis - 30)) * 1000
        return token
    }

    /** Header tiap panggil API: UA + auth tamu bila ada token. */
    private suspend fun headerApi(): Map<String, String> {
        val peta = HashMap<String, String>()
        peta["User-Agent"] = "okhttp/4.12.0"
        ambilTokenTamu()?.let {
            peta["Authorization"] = "Bearer $it"
            peta["X-Guest-Token"] = it
        }
        return peta
    }

    // ------------------------------------------------------------ HTTP + JSON

    /** Ambil satu alamat sebagai JSONObject; null bila gagal / bukan JSON. */
    private suspend fun ambilJson(alamat: String): JSONObject? {
        val teks = try {
            HttpKlien.ambilTeks(alamat, header = headerApi())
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

    /**
     * Tentukan domain API hidup lewat setup. Base SELALU alpha-api (seperti
     * APK — nilai setup dibaca lalu dibuang); setup di sini hanya penanda
     * host hidup. Kunci yang dibaca: data.domain_api_alpha.value.
     * Setup gagal pun tidak menggagalkan apa pun; api() tetap mencoba.
     */
    private suspend fun tentukanDasar(paksa: Boolean = false) {
        if (dasarDitentukan && !paksa) return
        ambilJson("$API_UTAMA/data/setup/data")
        dasarDitentukan = true
    }

    /** Bangun URL API tanpa param auth (interceptor APK justru menghapusnya). */
    private fun bangunUrl(dasar: String, jalur: String, param: Map<String, String>): String {
        val query = param.entries.joinToString("&") {
            "${it.key}=${java.net.URLEncoder.encode(it.value, "UTF-8")}"
        }
        return if (query.isEmpty()) {
            "$dasar/${jalur.trimStart('/')}"
        } else {
            "$dasar/${jalur.trimStart('/')}?$query"
        }
    }

    /**
     * Panggil satu endpoint API. Satu host (alpha-api); bila gagal, setup
     * diulang sekali lalu coba sekali lagi. Null bila tetap gagal.
     */
    private suspend fun api(jalur: String, param: Map<String, String> = emptyMap()): JSONObject? {
        tentukanDasar()
        val json = ambilJson(bangunUrl(apiDasar, jalur, param))
        if (json != null && !json.optBoolean("error", false)) return json
        tentukanDasar(paksa = true)
        val ulang = ambilJson(bangunUrl(apiDasar, jalur, param))
        if (ulang != null && !ulang.optBoolean("error", false)) return ulang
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
                header = mapOf(
                    "Referer" to apiDasar,
                    // UA pemutar APK = UA bawaan + " ANIMEIN/5.2.3".
                    "User-Agent" to "okhttp/4.12.0 ANIMEIN/$VERSI_APK"
                )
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
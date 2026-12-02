package com.animekit.app.sumber

import com.animekit.app.config.SumberCfg
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.jsoup.nodes.Document
import java.net.URLDecoder
import java.util.concurrent.TimeUnit

/**
 * Sumber Kazefuri (anime + donghua sub Indo).
 *
 * Situs HIDUP dari VM (2026-12-02 23:20-23:40 WITA): beranda, /anime-list,
 * /donghua-list, detail, episode, dan POST /search semuanya HTTP 200 tanpa
 * Cloudflare dari VM. Aplikasi Laravel.
 *
 * Jalur yang TERVERIFIKASI dari VM:
 * - Judul anime di /kda/<slug>, donghua di /kds/<slug>.
 * - Episode anime di /k-anime/<slug>-episode-<N>-sub-indo (One Piece 1155),
 *   varian lain -sub-indonesia (Ririsa E1) dan -subtitle-indonesia (lama);
 *   donghua di /k-donghua/<slug>-episode-<N>-sub-indo (Swallowed Star 252),
 *   varian lama -subtitle-indonesia (ep 134-140).
 *   (Kartu beranda "Latest" memakai pola pendek /k-anime/<slug>-ep-<N>-sub-indo.)
 * - Arsip: /anime-list/<n> (15 halaman) + /donghua-list/<n> (12 halaman),
 *   20 kartu product-grid-item per halaman. Halaman terakhir: anime 4 kartu,
 *   donghua 2 kartu. Jumlah judul terverifikasi: 284 anime + 222 donghua
 *   = 506 judul (dihitung dari kartu halaman pertama + terakhir tiap arsip).
 * - Kartu: a.product-grid-item > img (poster i*.wp.com) + h6.product-grid-title
 *   + p.product-grid-subtitle (waktu rilis). Kartu beranda "Latest" menaut ke
 *   halaman EPISODE, bukan ke judul.
 * - Detail: sinopsis di .series-article > p (sinopsis asli Bahasa Indonesia);
 *   daftar episode di .episode-table-row > a (span.ep-number + span.ep-title).
 * - Cari: POST /search JSON {"query": ...} + header X-XSRF-TOKEN (nilai cookie
 *   XSRF-TOKEN sesi yang sama, di-URL-decode) + X-Requested-With. Balasan JSON
 *   array [{id, title, slug, image, type}] - type "donghua" -> /kds/,
 *   lainnya -> /kda/. TERVERIFIKASI: "one piece" -> 3 hasil.
 *   PERHATIAN: token meta csrf-token TIDAK cocok dengan sesi (halaman
 *   ter-cache) - pakai X-CSRF-TOKEN dari meta selalu 419. Jangan pakai itu.
 * - Video (halaman episode): dropdown server, tiap pilihan
 *   a.server-select-item[data-embed-url] + label "Server 720p".
 *   TERVERIFIKASI di 1 episode (Ririsa E1): Blogspot 360p (blogger.com/video.g),
 *   Premium 480p (login.wibufile.com/v/...), Premium 720p/1080p (MP4 LANGSUNG
 *   di s0.wibufile.com/video/...mp4), Vidhide 480/720/1080p (vidhidepro.com/v/),
 *   Mega 480/720/1080p (mega.nz/embed/), Nakama 480/720/1080p (pixeldrain.com/u/).
 *   TERVERIFIKASI di 2 episode donghua (Swallowed Star 251-252): server VIP
 *   berupa embed JWPlayer -> berkas /hls/<id>.m3u8 di host embed yang sama
 *   -> playlist master HLS 360-1080p (HTTP 200, varian 360p HEAD 200).
 *   Server lain di episode donghua: Dailymotion + OK.ru (hanya embed).
 *   CATATAN: tautan MP4 bisa mati per episode (Ririsa E1: MP4 720p + berkas
 *   Pixeldrain balas 404 - file lama dihapus host; One Piece 1155 masih 200)
 *   - pemutar harus coba sumber berikutnya. Klaim situs "360p-4K": yang
 *   terlihat hanya sampai 1080p - 4K BELUM TERVERIFIKASI.
 */
class KazefuriSrc(
    private val cfg: SumberCfg
) : Sumber {

    override val id: String = cfg.id
    override val nama: String = cfg.nama
    override val baseUrl: String = cfg.baseUrl

    // ------------------------------------------------------------- CookieJar

    /** CookieJar dalam memori, cukup untuk satu alur cari (GET beranda -> POST). */
    private class CookieJarSederhana : CookieJar {
        private val simpanan = mutableListOf<Cookie>()

        @Synchronized
        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            for (c in cookies) {
                simpanan.removeAll { it.name == c.name && it.domain == c.domain && it.path == c.path }
                simpanan.add(c)
            }
        }

        @Synchronized
        override fun loadForRequest(url: HttpUrl): List<Cookie> {
            val sekarang = System.currentTimeMillis()
            return simpanan.filter { c ->
                c.expiresAt > sekarang && c.matches(url)
            }
        }

        /** Nilai cookie XSRF-TOKEN, di-URL-decode (Laravel mengenkripsi nilainya). */
        @Synchronized
        fun tokenXsrf(): String? {
            val mentah = simpanan.firstOrNull { it.name == "XSRF-TOKEN" }?.value
                ?: return null
            return try {
                URLDecoder.decode(mentah, "UTF-8")
            } catch (e: Exception) {
                mentah
            }
        }
    }

    /** Klien khusus cari: butuh cookie (sesi Laravel) - HttpKlien tidak menyimpan cookie. */
    private fun klienCari(): Pair<OkHttpClient, CookieJarSederhana> {
        val jar = CookieJarSederhana()
        val klien = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .cookieJar(jar)
            .build()
        return klien to jar
    }

    // ---------------------------------------------------------------- Beranda

    /**
     * Beranda: kartu "Latest" di halaman depan menaut ke EPISODE, bukan ke judul,
     * jadi daftar judul diambil dari tautan judul halaman depan (carousel +
     * sidebar populer) ditambah halaman pertama arsip anime + donghua.
     */
    override suspend fun beranda(): List<Judul> {
        val hasil = LinkedHashMap<String, Judul>()
        try {
            val dok = HttpKlien.ambilDokumen(baseUrl)
            for (j in ekstrakTautanJudul(dok)) hasil[j.alamat] = j
        } catch (e: Exception) {
            // Halaman depan gagal; arsip di bawah tetap dicoba.
        }
        for (jalur in listOf("anime-list", "donghua-list")) {
            try {
                val dok = HttpKlien.ambilDokumen("$baseUrl/$jalur", referer = baseUrl)
                for (j in ekstrakKartuGrid(dok)) hasil[j.alamat] = j
            } catch (e: Exception) {
                // Satu arsip gagal; arsip lain + hasil depan tetap dipakai.
            }
        }
        return hasil.values.toList()
    }

    /** Tautan judul (/kda/... atau /kds/...) dari halaman depan: carousel + sidebar. */
    private fun ekstrakTautanJudul(dok: Document): List<Judul> {
        val hasil = LinkedHashMap<String, Judul>()
        for (a in dok.select("a[href]")) {
            val href = a.absUrl("href")
            if (!href.startsWith("$baseUrl/kda/") && !href.startsWith("$baseUrl/kds/")) continue
            if (hasil.containsKey(href)) continue
            val judulTeks = a.selectFirst("h1,h2,h3,h4,h5,h6")?.text()?.trim().orEmpty()
                .ifBlank { a.attr("title").trim() }
                .ifBlank { a.text().trim() }
            if (judulTeks.isBlank()) continue
            val img = a.selectFirst("img")
            val poster = img?.absUrl("src")?.ifBlank { null }
                ?: img?.absUrl("data-src")?.ifBlank { null }
            val jalur = href.removePrefix(baseUrl).trim('/')
            hasil[href] = Judul(
                id = "kazefuri:$jalur",
                judul = judulTeks,
                poster = poster,
                alamat = href
            )
        }
        return hasil.values.toList()
    }

    /** Kartu arsip: a.product-grid-item (poster img + h6.product-grid-title). */
    private fun ekstrakKartuGrid(dok: Document): List<Judul> {
        val hasil = LinkedHashMap<String, Judul>()
        for (a in dok.select("a.product-grid-item[href]")) {
            val href = a.absUrl("href")
            if (!href.startsWith("$baseUrl/kda/") && !href.startsWith("$baseUrl/kds/")) continue
            if (hasil.containsKey(href)) continue
            val img = a.selectFirst("img")
            var judulTeks = a.selectFirst(".product-grid-title")?.text()?.trim().orEmpty()
            if (judulTeks.isBlank()) judulTeks = img?.attr("alt")?.trim().orEmpty()
            if (judulTeks.isBlank()) judulTeks = a.text().trim()
            if (judulTeks.isBlank()) continue
            var poster = img?.absUrl("src").orEmpty()
            if (poster.isBlank()) poster = img?.absUrl("data-src").orEmpty()
            val info = a.selectFirst(".product-grid-subtitle")?.text()?.trim()
                ?.ifBlank { null }
            val jalur = href.removePrefix(baseUrl).trim('/')
            hasil[href] = Judul(
                id = "kazefuri:$jalur",
                judul = judulTeks,
                poster = poster.ifBlank { null },
                alamat = href,
                info = info
            )
        }
        return hasil.values.toList()
    }

    // ------------------------------------------------------------------- Cari

    override suspend fun cari(kata: String): List<Judul> {
        val kunci = kata.trim()
        if (kunci.isEmpty()) return emptyList()
        // Situs mengabaikan query < 3 huruf (app.js) - langsung ke cadangan arsip.
        if (kunci.length < 3) return cariLewatArsip(kunci)
        // Percobaan 1 + 1 ulang dengan sesi segar (cookie/token sesi baru tiap GET).
        repeat(2) { percobaan ->
            try {
                val hasil = cariLewatPost(kunci)
                if (hasil.isNotEmpty() || percobaan == 1) return hasil
            } catch (e: Exception) {
                // Gagal; percobaan berikut memakai sesi segar, lalu arsip.
            }
        }
        // Cadangan tanpa CSRF: pemindaian arsip (27 halaman) tapi tidak butuh
        // token, jadi selalu jalan bila POST ditolak situs.
        return cariLewatArsip(kunci)
    }

    /**
     * POST /search sesuai app.js situs: JSON {"query": ...} + header
     * X-XSRF-TOKEN dari cookie sesi yang sama. Balasan: JSON array
     * [{id, title, slug, image, type}] - type "donghua" -> /kds/, lainnya -> /kda/.
     * TERVERIFIKASI dari VM: "one piece" -> HTTP 200, 3 hasil.
     */
    private suspend fun cariLewatPost(kata: String): List<Judul> = withContext(Dispatchers.IO) {
        val (klien, jar) = klienCari()
        // GET beranda dulu supaya cookie sesi + XSRF-TOKEN tersimpan di jar.
        ambilBerandaUntukCookie(klien)
        val token = jar.tokenXsrf()
            ?: throw IllegalStateException("Cookie XSRF-TOKEN Kazefuri tidak ditemukan.")
        val badan = "{\"query\":\"${kata.replace("\\", "\\\\").replace("\"", "\\\"")}\"}"
            .toRequestBody("application/json; charset=utf-8".toMediaType())
        val permintaan = Request.Builder()
            .url("$baseUrl/search")
            .post(badan)
            .header("User-Agent", HttpKlien.AGEN_PENGGUNA)
            .header("Accept", "application/json, text/plain, */*")
            .header("Content-Type", "application/json")
            .header("X-XSRF-TOKEN", token)
            .header("X-Requested-With", "XMLHttpRequest")
            .header("Origin", baseUrl)
            .header("Referer", "$baseUrl/")
            .build()
        klien.newCall(permintaan).execute().use { respons ->
            if (!respons.isSuccessful) {
                throw IllegalStateException("HTTP ${respons.code} dari $baseUrl/search")
            }
            val teks = respons.body?.string().orEmpty()
            val array = JSONArray(teks)
            val hasil = ArrayList<Judul>()
            for (i in 0 until array.length()) {
                val item = array.getJSONObject(i)
                val slug = item.optString("slug").trim()
                val judulTeks = item.optString("title").trim()
                if (slug.isBlank() || judulTeks.isBlank()) continue
                val jalur = if (item.optString("type") == "donghua") "kds/$slug" else "kda/$slug"
                hasil.add(
                    Judul(
                        id = "kazefuri:$jalur",
                        judul = judulTeks,
                        poster = item.optString("image").trim().ifBlank { null },
                        alamat = "$baseUrl/$jalur"
                    )
                )
            }
            hasil
        }
    }

    /** GET beranda dengan klien berkuki, hanya untuk mengisi cookie sesi. */
    private fun ambilBerandaUntukCookie(klien: OkHttpClient) {
        val permintaan = Request.Builder()
            .url(baseUrl)
            .header("User-Agent", HttpKlien.AGEN_PENGGUNA)
            .header("Accept", "text/html,application/xhtml+xml,*/*")
            .build()
        klien.newCall(permintaan).execute().use { respons ->
            if (!respons.isSuccessful) {
                throw IllegalStateException("HTTP ${respons.code} dari $baseUrl")
            }
            respons.body?.close()
        }
    }

    /** Cadangan tanpa CSRF: pindai semua halaman arsip, saring judul yang mengandung kata. */
    private suspend fun cariLewatArsip(kata: String): List<Judul> {
        val hasil = LinkedHashMap<String, Judul>()
        for (jalur in listOf("anime-list", "donghua-list")) {
            var halaman = 1
            while (halaman <= 30) {
                val alamat = if (halaman == 1) "$baseUrl/$jalur" else "$baseUrl/$jalur/$halaman"
                val kartu = try {
                    ekstrakKartuGrid(HttpKlien.ambilDokumen(alamat, referer = baseUrl))
                } catch (e: Exception) {
                    break
                }
                if (kartu.isEmpty()) break
                for (j in kartu) {
                    if (j.judul.contains(kata, ignoreCase = true)) hasil[j.alamat] = j
                }
                halaman++
            }
        }
        return hasil.values.toList()
    }

    // ----------------------------------------------------------------- Detail

    override suspend fun detail(judul: Judul): JudulDetail {
        val dok = HttpKlien.ambilDokumen(judul.alamat, referer = baseUrl)

        val poster = dok.selectFirst("meta[property=og:image]")?.attr("content")
            ?.ifBlank { null } ?: judul.poster

        val sinopsis = bacaSinopsis(dok)

        val petaEp = LinkedHashMap<String, Episode>()
        for (a in dok.select("a[href]")) {
            val href = a.absUrl("href")
            if (!href.startsWith("$baseUrl/k-anime/") && !href.startsWith("$baseUrl/k-donghua/")) continue
            if (!href.contains("-episode-") && !Regex("""-ep-\d+""").containsMatchIn(href)) continue
            if (petaEp.containsKey(href)) continue
            val nomor = Regex("""-episode-(\d+)""").find(href)?.groupValues?.get(1)?.toIntOrNull()
                ?: Regex("""-ep-(\d+)""").find(href)?.groupValues?.get(1)?.toIntOrNull()
                ?: a.selectFirst(".ep-number")?.text()?.trim()?.toIntOrNull()
                ?: Regex("""\d+""").find(a.text())?.value?.toIntOrNull()
            var teks = a.selectFirst(".ep-title")?.text()?.trim().orEmpty()
            if (teks.isBlank()) teks = a.text().trim()
            petaEp[href] = Episode(
                nomor = nomor,
                judul = if (teks.isNotBlank()) teks else "Episode ${nomor ?: "?"}",
                alamat = href
            )
        }
        val episode = petaEp.values.sortedWith(
            compareBy<Episode> { it.nomor == null }.thenBy { it.nomor ?: Int.MAX_VALUE }
        )

        return JudulDetail(
            judul = judul.copy(poster = poster),
            sinopsis = sinopsis,
            episode = episode
        )
    }

    /**
     * Sinopsis: paragraf .series-article (artikel tempelan dari situs asal).
     * Paragraf pertama biasanya hanya berisi gambar poster; ekor promosi
     * ("Rekomendasi ...", "Jangan lupa ...") dipotong. Cadangan: meta description.
     */
    private fun bacaSinopsis(dok: Document): String? {
        val artikel = dok.selectFirst(".series-article")
        if (artikel != null) {
            val potongan = ArrayList<String>()
            for (p in artikel.select("p")) {
                val teks = p.text().trim()
                if (teks.isBlank()) continue
                if (teks.startsWith("Rekomendasi", ignoreCase = true)) break
                if (teks.startsWith("Jangan lupa", ignoreCase = true)) break
                // Paragraf yang hanya berisi gambar (poster) dilewati.
                if (p.select("img").isNotEmpty() && teks.length < 40) continue
                potongan.add(teks)
            }
            val gabung = potongan.joinToString("\n\n").trim()
            if (gabung.length > 40) return gabung
        }
        val meta = dok.selectFirst("meta[name=description]")?.attr("content")?.trim()
        if (!meta.isNullOrBlank()) {
            // Deskripsi situs mengandung placeholder "%title%" yang tidak diganti.
            return meta.replace("%title%", "").replace("  ", " ").trim().ifBlank { null }
        }
        return null
    }

    // ------------------------------------------------------------------ Video

    /**
     * Halaman episode -> dropdown server (a.server-select-item[data-embed-url]).
     *
     * Urutan: MP4 langsung dulu (ExoPlayer bisa putar tanpa perantara),
     * lalu Pixeldrain yang diubah ke alamat berkas langsung, terakhir embed
     * (iframe) yang BELUM TERVERIFIKASI bisa diputar ExoPlayer - pemutar
     * mungkin perlu WebView atau penyelesaian lanjutan untuk server itu.
     */
    override suspend fun selesaikanVideo(episode: Episode): List<VideoSumber> {
        val html = HttpKlien.ambilTeks(episode.alamat, referer = baseUrl)
        val dok = org.jsoup.Jsoup.parse(html, episode.alamat)

        val langsung = LinkedHashMap<String, VideoSumber>()
        val pixeldrain = LinkedHashMap<String, VideoSumber>()
        val hls = LinkedHashMap<String, VideoSumber>()
        val embed = LinkedHashMap<String, VideoSumber>()

        for (a in dok.select("a.server-select-item[data-embed-url]")) {
            val url = a.absUrl("data-embed-url").trim()
            if (url.isBlank()) continue
            val label = a.text().trim().ifBlank { "SD" }
            // Server = kata pertama label ("Premium 720p" -> "Premium").
            val server = label.substringBefore(' ').trim().ifBlank { "Kazefuri" }
            when {
                url.endsWith(".mp4") || url.contains(".mp4?") -> {
                    // MP4 langsung - TERVERIFIKASI ada di halaman (wibufile 720p/1080p).
                    if (!langsung.containsKey(url)) {
                        langsung[url] = VideoSumber(label = label, server = server, url = url)
                    }
                }
                url.contains("pixeldrain.com/u/") -> {
                    // BELUM TERVERIFIKASI: /u/<id> adalah halaman penampil;
                    // alamat berkas langsung Pixeldrain berpola /api/file/<id>.
                    val idBerkas = url.substringAfter("/u/").substringBefore('?')
                        .substringBefore('#').trim()
                    if (idBerkas.isNotBlank()) {
                        val langsungUrl = "https://pixeldrain.com/api/file/$idBerkas"
                        if (!pixeldrain.containsKey(langsungUrl)) {
                            pixeldrain[langsungUrl] =
                                VideoSumber(label = label, server = server, url = langsungUrl)
                        }
                    }
                }
                adalahEmbedVip(url) -> {
                    // VIP donghua: embed JWPlayer -> /hls/<id>.m3u8 di host yang sama.
                    // TERVERIFIKASI (Swallowed Star 251-252): playlist master 200.
                    val hlsUrl = selesaikanVip(url)
                    if (hlsUrl != null) {
                        if (!hls.containsKey(hlsUrl)) {
                            hls[hlsUrl] =
                                VideoSumber(label = "HLS 360-1080p", server = "VIP", url = hlsUrl)
                        }
                    } else if (!embed.containsKey(url)) {
                        embed[url] = VideoSumber(label = label, server = server, url = url)
                    }
                }
                else -> {
                    // Embed (Blogspot, Vidhide, Mega, login.wibufile): alamat iframe,
                    // bukan aliran langsung - BELUM TERVERIFIKASI di ExoPlayer.
                    if (!embed.containsKey(url)) {
                        embed[url] = VideoSumber(label = label, server = server, url = url)
                    }
                }
            }
        }

        // Cadangan: iframe pemutar utama bila dropdown tidak terbaca.
        if (langsung.isEmpty() && pixeldrain.isEmpty() && hls.isEmpty() && embed.isEmpty()) {
            val iframe = dok.selectFirst("iframe#video-player-iframe")?.absUrl("src")?.trim()
            if (!iframe.isNullOrBlank()) {
                // BELUM TERVERIFIKASI: alamat iframe, bukan aliran langsung.
                embed[iframe] = VideoSumber(label = "Default", server = "Kazefuri", url = iframe)
            }
        }

        val hasil = ArrayList<VideoSumber>()
        hasil += langsung.values.sortedByDescending { kualitasDariLabel(it.label) }
        hasil += hls.values
        hasil += pixeldrain.values.sortedByDescending { kualitasDariLabel(it.label) }
        hasil += embed.values
        if (hasil.isEmpty()) {
            throw IllegalStateException(
                "Tidak ada aliran yang bisa diselesaikan dari halaman episode Kazefuri."
            )
        }
        return hasil
    }

    /**
     * Embed VIP dikenali dari pola alamatnya: jalur root ("/") dengan
     * parameter query "id". Pemutar umum lain memakai jalur khusus
     * (mis. /player/, /videoembed/, /embed/), jadi tidak ikut kena.
     * Host-nya TIDAK ditulis keras - selesaikanVip memakai host dari
     * alamat embed itu sendiri.
     */
    private fun adalahEmbedVip(urlEmbed: String): Boolean {
        val parsed = urlEmbed.toHttpUrlOrNull() ?: return false
        if (parsed.encodedPath != "/") return false
        return !parsed.queryParameter("id").isNullOrBlank()
    }

    /**
     * Selesaikan embed VIP menjadi HLS.
     * Halaman embed memuat JWPlayer dengan konfigurasi ter-packing;
     * berkasnya selalu /hls/<id>.m3u8 di host yang sama - dibuktikan pada
     * episode 251 dan 252. Bila suatu hari pola berubah, regex literal di
     * bawah menangkap alamat /hls/...m3u8 yang tertulis jelas.
     */
    private suspend fun selesaikanVip(urlEmbed: String): String? {
        val html = try {
            HttpKlien.ambilTeks(urlEmbed, referer = baseUrl)
        } catch (e: Exception) {
            null
        }
        if (html != null) {
            val literal = Regex("""["']((?:https?://[^"']+)?/hls/[^"']+\.m3u8(?:\?[^"']*)?)["']""")
                .find(html)?.groupValues?.get(1)
            if (!literal.isNullOrBlank()) return jadikanAbsolut(literal, urlEmbed)
        }
        val id = Regex("""[?&]id=([A-Za-z0-9_-]+)""").find(urlEmbed)?.groupValues?.get(1)
            ?: return null
        val dasar = urlEmbed.toHttpUrlOrNull() ?: return null
        return dasar.newBuilder()
            .encodedPath("/hls/$id.m3u8")
            .query(null)
            .fragment(null)
            .build()
            .toString()
    }

    /** Jadikan alamat relatif menjadi absolut terhadap halaman embed. */
    private fun jadikanAbsolut(url: String, dasar: String): String {
        if (url.startsWith("http")) return url
        val dasarUrl = dasar.toHttpUrlOrNull() ?: return url
        return dasarUrl.resolve(url)?.toString() ?: url
    }

    /** Kualitas dari label ("720p" -> 720); 0 bila tidak ada angka kualitas. */
    private fun kualitasDariLabel(label: String): Int {
        return Regex("""(\d{3,4})p""").find(label)?.groupValues?.get(1)?.toIntOrNull() ?: 0
    }
}

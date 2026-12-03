package com.animekit.app.sumber

import com.animekit.app.config.SumberCfg
import okhttp3.FormBody
import okhttp3.Request
import org.json.JSONObject
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

/**
 * Sumber Oploverz (pintu campuran, id "oploverz" di pintu.json).
 *
 * Beranda/cari/detail: uraikan HTML situs dengan pola longgar berbasis kartu
 * `div.xrelated > a` dan tautan `/anime/...-episode-NN-subtitle-indonesia/`
 * — tahan perubahan tema ringan.
 *
 * KEADAAN SITUS 2026-12-03 (diukur dari VM, curl + UA Android Chrome):
 * - Beranda, /ongoing/, /complete/, /anime-list/ dan halaman judul (/{slug}/)
 *   hidup, HTTP 200, tanpa tantangan Cloudflare.
 * - Beranda: 24 kartu (12 ongoing + 12 completed), markup tidak berubah
 *   (div.xrelated > a, titlelist/eplist/starlist) — beranda() jalan dan
 *   daftarnya MUTAKHIR (Dr. Stone Season 4 ada di dalamnya).
 * - /anime-list/: 314 judul via ul.maxullink (selector yang dipakai cari()),
 *   TAPI daftarnya basi: judul musim terbaru (dr-stone-season-4,
 *   mato-seihei-no-slave-season-2) tidak ada di dalamnya.
 * - Poster: SEMUA berkas /assets/covers/ yang diuji (6 sampel beranda)
 *   menjawab 301 ke beranda — poster di beranda saat ini rusak.
 *   Poster tetap diambil dari atribut src apa adanya — kalau situs
 *   memulihkan berkasnya, poster muncul.
 * - Halaman episode MATI: semua URL episode yang diuji menjawab 301 ke
 *   beranda — termasuk URL ASLI yang disalin dari halaman judul
 *   (Dr. Stone S4 ep 01 & 26, One Piece ep 001). Situs mengalihkan SEMUA
 *   alamat tak dikenal ke beranda. selesaikanVideo() sudah mendeteksi
 *   pengalihan ini dan gagal dengan pesan jujur. Cache mesin cari
 *   menunjukkan halaman episode dulu berisi pemutar "Cinema" + tabel
 *   unduh (GD / GOFILE / Qiwi / PIXEL, 360p-1080p, mkv/mp4/x265).
 *   Penyelesaian video di bawah ini best-effort untuk pola itu.
 * - Pencarian: formulir GET /search/?q= TIDAK menyaring (q=dr+stone
 *   mengembalikan 24 judul generik yang sama). Saran langsung
 *   POST /ajax/search_suggests.php juga 301 ke beranda dari VM. Karena itu
 *   cari() memakai saran AJAX bila hidup, dan menyaring /anime-list/ sebagai
 *   cadangan yang selalu jalan.
 */
class OploverzSrc(
    private val cfg: SumberCfg
) : Sumber {

    override val id: String = cfg.id
    override val nama: String = cfg.nama
    override val baseUrl: String = cfg.baseUrl

    // ---------------------------------------------------------------- Beranda

    override suspend fun beranda(): List<Judul> {
        val dok = HttpKlien.ambilDokumen(baseUrl)
        return ekstrakKartu(dok)
    }

    override suspend fun cari(kata: String): List<Judul> {
        // Jalan 1: saran langsung situs (POST kw -> JSON {status, data}).
        // BELUM TERVERIFIKASI dari VM: endpoint ini 301 ke beranda (2026-12-02).
        // Di jaringan HP mungkin hidup, jadi tetap dicoba dulu.
        try {
            val hasil = cariLewatSaran(kata)
            if (hasil.isNotEmpty()) return hasil
        } catch (e: Exception) {
            // Saran mati; lanjut ke cadangan di bawah.
        }

        // Jalan 2 (terverifikasi): saring /anime-list/ di sisi aplikasi.
        // Catatan: daftarnya basi (judul musim terbaru belum masuk), dan tanpa
        // poster — tautan daftar hanya teks, tanpa <img>.
        val kunci = normalisasi(kata)
        if (kunci.isBlank()) return emptyList()
        val dok = HttpKlien.ambilDokumen("$baseUrl/anime-list/", referer = baseUrl)
        val hasil = LinkedHashMap<String, Judul>()
        for (a in dok.select("ul.maxullink a[href]")) {
            val href = a.absUrl("href")
            if (hasil.containsKey(href)) continue
            val slug = href.removePrefix(baseUrl).trim('/')
            if (slug in SLUG_NAVIGASI) continue
            val judulTeks = a.text().trim()
            if (judulTeks.isBlank()) continue
            if (!normalisasi(judulTeks).contains(kunci)) continue
            hasil[href] = Judul(
                id = "oploverz:$slug",
                judul = judulTeks,
                poster = null,
                alamat = href
            )
        }
        return hasil.values.toList()
    }

    /**
     * Samakan teks untuk cari: huruf kecil, semua tanda baca jadi spasi,
     * spasi rangkap jadi satu. Tanpa ini "dr stone" tidak pernah cocok
     * dengan "Dr. Stone" (ada titik di tengahnya).
     */
    private fun normalisasi(teks: String): String =
        teks.lowercase()
            .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
            .trim()

    /**
     * Saran langsung situs: POST /ajax/search_suggests.php {kw}.
     * Jawaban JSON: {"status":1, "data":[{"slug","title","img"}], "more":0/1}.
     * Poster dari pola templat situs: /assets/covers/{img}.
     */
    private suspend fun cariLewatSaran(kata: String): List<Judul> {
        val badan = FormBody.Builder().add("kw", kata).build()
        val permintaan = Request.Builder()
            .url("$baseUrl/ajax/search_suggests.php")
            .header("User-Agent", HttpKlien.AGEN_PENGGUNA)
            .header("Referer", baseUrl)
            .header("X-Requested-With", "XMLHttpRequest")
            .post(badan)
            .build()
        val teks = HttpKlien.okHttp.newCall(permintaan).execute().use { respons ->
            if (!respons.isSuccessful) {
                throw IllegalStateException("HTTP ${respons.code} dari saran Oploverz")
            }
            respons.body?.string()
                ?: throw IllegalStateException("Badan kosong dari saran Oploverz")
        }
        val json = JSONObject(teks)
        if (json.optInt("status", 0) != 1) return emptyList()
        val data = json.optJSONArray("data") ?: return emptyList()
        val hasil = ArrayList<Judul>()
        for (i in 0 until data.length()) {
            val item = data.optJSONObject(i) ?: continue
            val slug = item.optString("slug").trim()
            val judulTeks = item.optString("title").trim()
            if (slug.isBlank() || judulTeks.isBlank()) continue
            val img = item.optString("img").trim()
            hasil.add(
                Judul(
                    id = "oploverz:$slug",
                    judul = judulTeks,
                    poster = if (img.isBlank()) null else "$baseUrl/assets/covers/$img",
                    alamat = "$baseUrl/$slug/"
                )
            )
        }
        return hasil
    }

    /**
     * Kumpulkan kartu judul dari beranda (/ongoing/ dan /complete/ memakai
     * markup yang sama): div.xrelated > a[href="/{slug}/"] berisi
     * <img> poster, div.eplist ("Episode 01 - 26"), div.starlist (skor),
     * div.titlelist (judul). Perhatian: hanya kartu On-Going yang memakai
     * class "rt" pada tautannya; kartu Completed memakai <a> polos —
     * jadi selectornya div.xrelated a[href], BUKAN a.rt (a.rt hanya
     * mengembalikan 12 dari 24 kartu). Cadangan: tautan /{slug}/ mana pun
     * yang punya gambar di dalamnya.
     */
    private fun ekstrakKartu(dok: Document): List<Judul> {
        val hasil = LinkedHashMap<String, Judul>()
        val tautan = dok.select("div.xrelated a[href]")
            .ifEmpty { dok.select("a[href]") }
        for (a in tautan) {
            val href = a.absUrl("href")
            if (!href.startsWith(baseUrl)) continue
            val slug = href.removePrefix(baseUrl).trim('/')
            if (slug.isBlank() || slug.contains("/")) continue
            if (slug in SLUG_NAVIGASI) continue
            if (slug.startsWith("anime/")) continue
            if (hasil.containsKey(href)) continue

            val img: Element? = a.selectFirst("img")
            var poster = img?.absUrl("src").orEmpty()
            if (poster.isBlank()) poster = img?.absUrl("data-src").orEmpty()

            var judulTeks = a.selectFirst(".titlelist")?.text().orEmpty()
            if (judulTeks.isBlank()) judulTeks = img?.attr("alt").orEmpty()
            if (judulTeks.isBlank()) judulTeks = a.attr("title")
            if (judulTeks.isBlank()) judulTeks = a.text()
            if (judulTeks.isBlank()) continue

            // "Episode 01 - 26" + skor, mis. "Episode 01 - 26 • 8.11".
            val rentang = a.selectFirst(".eplist")?.text().orEmpty()
            val skor = a.selectFirst(".starlist")?.text()?.trim().orEmpty()
            val info = listOf(rentang, skor)
                .filter { it.isNotBlank() }
                .joinToString(" • ")
                .ifBlank { null }

            hasil[href] = Judul(
                id = "oploverz:$slug",
                judul = judulTeks.trim(),
                poster = poster.ifBlank { null },
                alamat = href,
                info = info
            )
        }
        return hasil.values.toList()
    }

    // ----------------------------------------------------------------- Detail

    override suspend fun detail(judul: Judul): JudulDetail {
        val dok = HttpKlien.ambilDokumen(judul.alamat, referer = baseUrl)

        // Poster: img.cover di halaman judul; cadangan og:image, lalu poster kartu.
        var poster = dok.selectFirst("img.cover")?.absUrl("src").orEmpty()
        if (poster.isBlank()) {
            poster = dok.selectFirst("meta[property=og:image]")?.attr("content").orEmpty()
        }
        if (poster.isBlank()) poster = judul.poster.orEmpty()

        // Sinopsis: paragraf di dalam div.sinops ("Sinopsis : {judul}" + <p>).
        var sinopsis = dok.selectFirst("div.sinops p")?.text()
        if (sinopsis.isNullOrBlank()) {
            sinopsis = dok.selectFirst("meta[name=description]")?.attr("content")
        }

        // Daftar episode: tautan a.othereps ke /anime/{slug}-episode-{NN}-.../
        // Nomor dua digit (01..26); sebagian bersufiks "-bersambung".
        val petaEp = LinkedHashMap<String, Episode>()
        val tautanEp = dok.select("a.othereps[href]")
            .ifEmpty { dok.select("a[href*=episode-]") }
        for (a in tautanEp) {
            val href = a.absUrl("href")
            // Tautan episode berbentuk /anime/{slug}-episode-{NN}-.../ :
            // "episode-" didahului tanda hubung, BUKAN garis miring —
            // "/episode-" tidak pernah cocok dan semua episode terbuang.
            if (!href.contains("-episode-")) continue
            if (petaEp.containsKey(href)) continue
            val nomor = Regex("""episode-(\d+)""").find(href)
                ?.groupValues?.get(1)?.toIntOrNull()
                ?: Regex("""\d+""").find(a.text())?.value?.toIntOrNull()
            val teks = a.text().trim()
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
            judul = judul.copy(poster = poster.ifBlank { null }),
            sinopsis = sinopsis?.ifBlank { null },
            episode = episode
        )
    }

    // ------------------------------------------------------------------ Video

    /**
     * TERVERIFIKASI MATI 2026-12-03: semua halaman episode yang diuji dari
     * VM menjawab 301 ke beranda — termasuk URL asli dari halaman judul —
     * jadi alur di bawah ini belum pernah melihat halaman episode asli.
     * Implementasinya best-effort dari pola umum situs
     * ini (cache mesin cari: pemutar "Cinema" + cermin streaming + tabel
     * unduh) dan pola situs sejenis:
     *  1. MP4 / HLS (.m3u8) yang tertulis langsung di halaman episode.
     *  2. <iframe> cermin streaming -> ambil halamannya -> cari MP4/HLS di sana.
     *  3. <video>/<source> di halaman episode.
     * Tabel unduh (Google Drive / GOFILE / dsb.) sengaja TIDAK dipakai:
     * itu tautan unduh berkas, bukan aliran yang bisa diputar ExoPlayer.
     * Bila situs memulihkan halaman episode, tes di HP yang menentukan.
     */
    override suspend fun selesaikanVideo(episode: Episode): List<VideoSumber> {
        val html = HttpKlien.ambilTeks(episode.alamat, referer = baseUrl)
        val terkumpul = LinkedHashMap<String, VideoSumber>()

        // Halaman episode yang dialihkan ke beranda: jangan menebak dari
        // beranda — langsung gagal dengan pesan jujur.
        if (terlihatSepertiBeranda(html)) {
            throw IllegalStateException(
                "Halaman episode Oploverz dialihkan ke beranda " +
                    "(pos ${episode.alamat} tidak bisa dibuka); " +
                    "video belum bisa diselesaikan."
            )
        }

        // Jalan 1: aliran langsung di halaman episode.
        for (url in ekstrakAliran(html)) tambah(terkumpul, url, "Oploverz")

        // Jalan 2: iframe cermin streaming -> uraikan halaman cerminnya.
        if (terkumpul.isEmpty()) {
            val dok = org.jsoup.Jsoup.parse(html, episode.alamat)
            for (bingkai in dok.select("iframe[src]")) {
                val src = bingkai.absUrl("src")
                if (src.isBlank()) continue
                if (src.contains("oploverz.org", ignoreCase = true)) continue
                try {
                    val halamanCermin = HttpKlien.ambilTeks(src, referer = episode.alamat)
                    for (url in ekstrakAliran(halamanCermin)) {
                        tambah(terkumpul, url, namaCermin(src))
                    }
                    if (terkumpul.isNotEmpty()) break
                } catch (e: Exception) {
                    // Cermin ini gagal; coba cermin berikutnya.
                }
            }
        }

        // Jalan 3: tag <video>/<source> di halaman episode.
        if (terkumpul.isEmpty()) {
            val dok = org.jsoup.Jsoup.parse(html, episode.alamat)
            for (el in dok.select("video[src], video source[src], source[src]")) {
                val src = el.absUrl("src")
                if (src.isNotBlank()) tambah(terkumpul, src, "Oploverz")
            }
        }

        if (terkumpul.isEmpty()) {
            throw IllegalStateException(
                "Tidak ada aliran yang bisa diselesaikan dari halaman episode Oploverz."
            )
        }
        return terkumpul.values.sortedByDescending { kualitasDari(it.url) }
    }

    /** Beranda memuat panel "Anime On-Going" dan "Anime Completed". */
    private fun terlihatSepertiBeranda(html: String): Boolean {
        return html.contains("Anime On-Going", ignoreCase = true) &&
            html.contains("Anime Completed", ignoreCase = true)
    }

    private fun tambah(peta: MutableMap<String, VideoSumber>, url: String, server: String) {
        if (peta.containsKey(url)) return
        val q = kualitasDari(url)
        val label = when {
            url.contains(".m3u8") -> if (q > 0) "HLS ${q}p" else "HLS"
            q > 0 -> "${q}p"
            else -> "SD"
        }
        peta[url] = VideoSumber(label = label, server = server, url = url)
    }

    private fun kualitasDari(url: String): Int {
        Regex("""(\d{3,4})p""").find(url)?.let { return it.groupValues[1].toInt() }
        Regex("""\d{3,4}x(\d{3,4})""").find(url)?.let { return it.groupValues[1].toInt() }
        return 0
    }

    private fun namaCermin(src: String): String {
        val host = try {
            java.net.URI(src).host?.removePrefix("www.") ?: src
        } catch (e: Exception) {
            src
        }
        return host.ifBlank { "Cermin" }
    }

    /** Ekstrak alamat .mp4 / .m3u8 langsung dari teks HTML/JS satu halaman. */
    private fun ekstrakAliran(teks: String): List<String> {
        val hasil = LinkedHashSet<String>()
        for (m in Regex("""https?://[^\s"'<>]+\.(?:mp4|m3u8)(?:\?[^\s"'<>]*)?""").findAll(teks)) {
            hasil.add(m.value)
        }
        // Pola pemutar umum: "file":"...mp4" / file: "...m3u8" / source: "...".
        for (m in Regex("""["']?(?:file|source|src)["']?\s*[:=]\s*["']([^"']+\.(?:mp4|m3u8)[^"']*)["']""").findAll(teks)) {
            val v = m.groupValues[1]
            if (v.startsWith("http")) hasil.add(v)
        }
        return hasil.toList()
    }

    companion object {
        /** Slug halaman situs di /anime-list/ yang bukan judul anime. */
        private val SLUG_NAVIGASI = setOf("complete", "faqs", "movie", "ongoing")
    }
}

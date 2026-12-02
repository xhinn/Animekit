package com.animekit.app.sumber

import android.util.Base64
import com.animekit.app.config.SumberCfg
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.Request
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.net.URLEncoder

/**
 * Sumber Otakudesu (otakudesu.blog).
 *
 * Hasil riset 2026-12-02 (dari VM + perayap teks, tanpa browser live):
 * - Situs HIDUP: beranda, /anime-list, /ongoing-anime, halaman detail, halaman
 *   episode, dan pencarian semuanya terambil hari itu; episode baru terbit
 *   02 Des 2026 (mis. "Tantei wa Mou, Shindeiru. Season 2" Episode 9).
 * - Situs ini WordPress. Detail: /anime/<slug>-sub-indo/ ; episode:
 *   /episode/<slug>-episode-<n>-sub-indo/ ; cari: /?s=<kata>&post_type=anime.
 * - /anime-list memuat SEMUA judul dalam satu halaman: 1.884 judul terverifikasi
 *   (tautan judul bernomor 4 s.d. 1887 pada salinan perayap 2026-12-02).
 * - Video: pemutar DesuStream + cermin lain (FileLions, VidHide, YourUpload,
 *   Mp4Upload) lewat admin-ajax WordPress — lihat selesaikanVideo.
 *
 * PERINGATAN CLOUDFLARE: dari VM, curl langsung ke situs ini membalas HTTP 403
 * "Attention Required!" (IP datacenter diblokir), sementara perayap teks lolos.
 * Di HP pengguna (IP residensial) kemungkinan besar lolos, TAPI BELUM
 * TERBUKTI — tes pertama di HP harus membuktikan beranda() mengembalikan
 * daftar, bukan 403. Bila 403 juga di HP, satu kenop yang bisa dicoba adalah
 * cookie "sg=1" (dipakai scraper publik untuk lolos searchguard Otakudesu).
 *
 * Pola video di bawah mengikuti ekstensi Aniyomi OtakuDesu (yuzuno backup,
 * master) + pola scraper publik rzkfyn/otakudesu-scraper. Nama aksi AJAX dan
 * bentuk responsnya dibaca dari halaman episode saat jalan, bukan ditulis
 * keras — tapi KESELURUHAN ALUR VIDEO BELUM TERVERIFIKASI HIDUP di
 * otakudesu.blog, karena HTML mentah halaman episode tidak bisa diambil dari
 * VM (Cloudflare 403; proxy publik 522; penampil teks tidak menampilkan
 * <script> dan <iframe>). Tiap langkah yang belum terverifikasi ditandai.
 */
class OtakudesuSrc(
    private val cfg: SumberCfg
) : Sumber {

    override val id: String = cfg.id
    override val nama: String = cfg.nama
    override val baseUrl: String = cfg.baseUrl

    // ---------------------------------------------------------------- Beranda

    /**
     * Daftar anime ongoing (rilisan terbaru) dari /ongoing-anime/.
     * Kartu: div.detpost div.thumb > a, gambar di dalam <img>, judul di <h2>.
     */
    override suspend fun beranda(): List<Judul> {
        val dok = HttpKlien.ambilDokumen("$baseUrl/ongoing-anime/", referer = baseUrl)
        val hasil = ekstrakKartuDetpost(dok)
        if (hasil.isNotEmpty()) return hasil
        // Cadangan: halaman depan memakai kartu yang sama.
        val depan = HttpKlien.ambilDokumen(baseUrl)
        val dariDepan = ekstrakKartuDetpost(depan)
        if (dariDepan.isNotEmpty()) return dariDepan
        return ekstrakKartuLonggar(depan)
    }

    /** Kartu gaya detpost (beranda / ongoing / complete): tautan berisi img + h2. */
    private fun ekstrakKartuDetpost(dok: Document): List<Judul> {
        val hasil = LinkedHashMap<String, Judul>()
        for (a in dok.select("div.detpost div.thumb > a[href]")) {
            val href = a.absUrl("href")
            if (href.isBlank() || hasil.containsKey(href)) continue
            var judulTeks = a.selectFirst("h2")?.text().orEmpty()
            if (judulTeks.isBlank()) judulTeks = a.attr("title")
            if (judulTeks.isBlank()) judulTeks = a.text()
            if (judulTeks.isBlank()) continue
            val img = a.selectFirst("img")
            var poster = img?.absUrl("src").orEmpty()
            if (poster.isBlank()) poster = img?.absUrl("data-src").orEmpty()
            val info = Regex("""Episode\s*\d+""").find(a.parent()?.text().orEmpty())?.value
            hasil[href] = Judul(
                id = "otakudesu:${href.removePrefix(baseUrl).trim('/')}",
                judul = judulTeks.trim().removeSuffix(" Subtitle Indonesia").trim(),
                poster = poster.ifBlank { null },
                alamat = href,
                info = info
            )
        }
        return hasil.values.toList()
    }

    /**
     * Cadangan longgar: semua tautan /anime/ di halaman (dipakai juga untuk
     * /anime-list yang memuat 1.884 judul tanpa gambar — judul dari teks tautan).
     */
    private fun ekstrakKartuLonggar(dok: Document): List<Judul> {
        val hasil = LinkedHashMap<String, Judul>()
        for (a in dok.select("a[href]")) {
            val href = a.absUrl("href")
            if (!href.contains("/anime/")) continue
            if (href.contains("/episode/")) continue
            if (hasil.containsKey(href)) continue
            val judulTeks = a.text().trim()
            if (judulTeks.isBlank()) continue
            val img: Element? = a.selectFirst("img") ?: a.parent()?.selectFirst("img")
            var poster = img?.absUrl("src").orEmpty()
            if (poster.isBlank()) poster = img?.absUrl("data-src").orEmpty()
            hasil[href] = Judul(
                id = "otakudesu:${href.removePrefix(baseUrl).trim('/')}",
                judul = judulTeks.removeSuffix(" Subtitle Indonesia").trim(),
                poster = poster.ifBlank { null },
                alamat = href
            )
        }
        return hasil.values.toList()
    }

    // ------------------------------------------------------------------- Cari

    /**
     * Cari WordPress: /?s=<kata>&post_type=anime (terverifikasi: "naruto"
     * mengembalikan kartu Boruto lengkap dengan poster, genre, status, rating).
     * Hasil kartu: li berisi h2 > a + img. Maks. 12 hasil per halaman situs.
     */
    override suspend fun cari(kata: String): List<Judul> {
        val q = URLEncoder.encode(kata, "UTF-8")
        val dok = HttpKlien.ambilDokumen("$baseUrl/?s=$q&post_type=anime", referer = baseUrl)
        val hasil = LinkedHashMap<String, Judul>()
        for (li in dok.select("#venkonten > div > div.venser > div > div > ul > li")) {
            val a = li.selectFirst("h2 > a[href]") ?: li.selectFirst("a[href]") ?: continue
            val href = a.absUrl("href")
            if (href.isBlank() || hasil.containsKey(href)) continue
            val judulTeks = a.text().trim()
            if (judulTeks.isBlank()) continue
            val img = li.selectFirst("img")
            var poster = img?.absUrl("src").orEmpty()
            if (poster.isBlank()) poster = img?.absUrl("data-src").orEmpty()
            val info = li.selectFirst(".status, .epx")?.text()?.trim()
            hasil[href] = Judul(
                id = "otakudesu:${href.removePrefix(baseUrl).trim('/')}",
                judul = judulTeks.removeSuffix(" Subtitle Indonesia").trim(),
                poster = poster.ifBlank { null },
                alamat = href,
                info = info
            )
        }
        if (hasil.isNotEmpty()) return hasil.values.toList()
        return ekstrakKartuLonggar(dok)
    }

    // ----------------------------------------------------------------- Detail

    /**
     * Halaman detail /anime/<slug>-sub-indo/ (terverifikasi dari salinan teks):
     * info di div.infozingle ("Judul: ...", "Skor: ...", "Status: ...",
     * "Total Episode: ...", "Studio: ...", "Genre: ..."), sinopsis di
     * div.sinopc > p, daftar episode di #venkonten ... div:nth-child(8) > ul > li
     * (tautan span > a, teks "Episode N ... Subtitle Indonesia").
     */
    override suspend fun detail(judul: Judul): JudulDetail {
        val dok = HttpKlien.ambilDokumen(judul.alamat, referer = baseUrl)

        val poster = dok.selectFirst("meta[property=og:image]")?.attr("content")
            ?.ifBlank { null } ?: judul.poster

        val infoBox = dok.selectFirst("div.infozingle")
        val status = infoBox?.let { ambilInfo(it, "Status") }
        val totalEp = infoBox?.let { ambilInfo(it, "Total Episode") }
        val skor = infoBox?.let { ambilInfo(it, "Skor") }

        var sinopsis = dok.select("div.sinopc > p").eachText()
            .filter { it.isNotBlank() }.joinToString("\n\n").ifBlank { null }
        if (sinopsis.isNullOrBlank()) {
            sinopsis = dok.selectFirst("meta[name=description]")?.attr("content")?.ifBlank { null }
        }
        if (sinopsis.isNullOrBlank()) {
            sinopsis = dok.select("p").map { it.text() }
                .filter { it.length > 60 }.maxByOrNull { it.length }
        }

        val petaEp = LinkedHashMap<String, Episode>()
        val daftar = dok.select("#venkonten > div.venser > div:nth-child(8) > ul > li")
        for (li in daftar) {
            val a = li.selectFirst("span > a[href]") ?: li.selectFirst("a[href]") ?: continue
            tambahEpisode(petaEp, a)
        }
        if (petaEp.isEmpty()) {
            // Cadangan: semua tautan -episode- di halaman (lewati tautan batch).
            for (a in dok.select("a[href*=-episode-]")) {
                val teks = a.text()
                if (teks.contains("Batch", ignoreCase = true)) continue
                if (teks.contains("Lengkap", ignoreCase = true)) continue
                tambahEpisode(petaEp, a)
            }
        }
        val episode = petaEp.values.sortedWith(
            compareBy<Episode> { it.nomor == null }.thenBy { it.nomor ?: Int.MAX_VALUE }
        )

        val infoRingkas = listOfNotNull(status, totalEp?.let { "$it episode" }, skor?.let { "Skor $it" })
            .joinToString(" • ").ifBlank { null }

        return JudulDetail(
            judul = judul.copy(poster = poster, info = infoRingkas ?: judul.info),
            sinopsis = sinopsis?.ifBlank { null },
            episode = episode
        )
    }

    /** Ambil nilai "Label: nilai" dari kotak info (p > span > b berisi label). */
    private fun ambilInfo(infoBox: Element, label: String): String? {
        // Pola Aniyomi: p > span:has(b:contains(Label)) -> teks "Label: nilai".
        val el = infoBox.selectFirst("p > span:has(b:contains($label))")
        val teks = el?.text() ?: return null
        return teks.substringAfter(":").trim().ifBlank { null }
    }

    private fun tambahEpisode(peta: MutableMap<String, Episode>, a: Element) {
        val href = a.absUrl("href")
        if (href.isBlank() || peta.containsKey(href)) return
        val teks = a.text().trim()
        val nomor = Regex("""-episode-(\d+)""").find(href)?.groupValues?.get(1)?.toIntOrNull()
            ?: Regex("""Episode\s*(\d+)""").find(teks)?.groupValues?.get(1)?.toIntOrNull()
        peta[href] = Episode(
            nomor = nomor,
            judul = if (teks.isNotBlank()) teks else "Episode ${nomor ?: "?"}",
            alamat = href
        )
    }

    // ------------------------------------------------------------------ Video

    /**
     * BELUM TERVERIFIKASI HIDUP di otakudesu.blog — alur ini mengikuti
     * ekstensi Aniyomi OtakuDesu (yuzuno backup, master) dan pola scraper
     * publik; HTML mentah halaman episode tidak bisa diambil dari VM
     * (Cloudflare 403), jadi tiap langkah di bawah perlu dibuktikan di HP:
     * (1) ada <script> berisi {action:"..."} di halaman episode,
     * (2) POST admin-ajax.php mengembalikan nonce + iframe embed,
     * (3) halaman embed DesuStream berisi sources:[{file:'...'}].
     *
     * Alur yang diikuti:
     * 1. MP4/m3u8 yang sudah tertulis langsung di halaman episode (jalan pintas).
     * 2. Cermin streaming (div.mirrorstream ul li > a): atribut data-content
     *    adalah base64 dari string seperti {"id":"...","i":"...","q":"720p"}
     *    (buka: decode base64, buang karakter pertama & terakhir, pecah koma).
     *    Lalu POST ke /wp-admin/admin-ajax.php (id, i, q, nonce, action) ->
     *    respons JSON berisi base64 HTML -> <iframe src> = halaman embed.
     *    Nonce didapat dulu lewat POST admin-ajax.php action=<nama-aksi-nonce>.
     * 3. Halaman embed dibuka sesuai hostnya:
     *    - desustream.me: skrip berisi "sources" -> sources:[{file:'<URL>'}
     *      (URL video langsung, siap untuk ExoPlayer).
     *    - filelions/streamwish, vidhide, yourupload, mp4upload: TIDAK ADA
     *      ekstraktornya di pustaka aplikasi (hanya OkHttp/Jsoup/org.json/
     *      coroutines) — dicoba pola umum (file:/sources:/.m3u8/.mp4 di HTML
     *      embed), selebihnya dilewati.
     * 4. Cadangan terakhir: tautan unduh .dlbox/.downloadbox (OtakuFiles,
     *    KrakenFiles, PixelDrain, AceFile, Mega) lewat link.desustream.com —
     *    BELUM TERVERIFIKASI apakah tautan pendek itu redirect langsung ke
     *    berkas (bisa diputar) atau halaman perantara (tidak bisa diputar).
     *    Karena itu tautan ini hanya dikembalikan bila tidak ada aliran
     *    langsung sama sekali, dengan label berawalan "Unduh".
     */
    override suspend fun selesaikanVideo(episode: Episode): List<VideoSumber> {
        val html = HttpKlien.ambilTeks(episode.alamat, referer = baseUrl)
        val terkumpul = LinkedHashMap<String, VideoSumber>()

        // 1. Jalan pintas: MP4/m3u8 yang sudah tertulis langsung di halaman.
        for (url in ekstrakMediaLangsung(html)) {
            tambah(terkumpul, url, "DesuStream")
        }
        if (terkumpul.isNotEmpty()) return urutkan(terkumpul)

        // 2. Cermin streaming lewat admin-ajax WordPress.
        try {
            val dok = Jsoup.parse(html, episode.alamat)
            val (aksiNonce, aksiVideo) = bacaAksiAjax(dok)
            if (aksiNonce != null && aksiVideo != null) {
                val nonce = mintaNonce(aksiNonce, episode.alamat)
                if (!nonce.isNullOrBlank()) {
                    for (a in dok.select("div.mirrorstream ul li > a[data-content]")) {
                        try {
                            val embed = selesaikanCermin(a, aksiVideo, nonce, episode.alamat)
                                ?: continue
                            for (video in videoDariEmbed(embed.first, embed.second, episode.alamat)) {
                                tambah(terkumpul, video.url, video.server)
                            }
                            if (terkumpul.isNotEmpty()) break
                        } catch (e: Exception) {
                            // Cermin ini gagal; coba cermin berikutnya.
                        }
                    }
                }
            }
        } catch (e: Exception) {
            // Alur AJAX gagal total; lanjut ke cadangan unduh di bawah.
        }
        if (terkumpul.isNotEmpty()) return urutkan(terkumpul)

        // 3. Iframe embed langsung di halaman episode (tanpa AJAX), bila ada.
        try {
            val dok = Jsoup.parse(html, episode.alamat)
            for (frame in dok.select("iframe[src], iframe[data-src]")) {
                val src = frame.absUrl("src").ifBlank { frame.absUrl("data-src") }
                if (src.isBlank()) continue
                try {
                    for (video in videoDariEmbed("360p", src, episode.alamat)) {
                        tambah(terkumpul, video.url, video.server)
                    }
                } catch (e: Exception) {
                    // Embed ini gagal; coba berikutnya.
                }
                if (terkumpul.isNotEmpty()) break
            }
        } catch (e: Exception) {
            // Abaikan; cadangan unduh di bawah masih dicoba.
        }
        if (terkumpul.isNotEmpty()) return urutkan(terkumpul)

        // 4. Cadangan terakhir: tautan unduh (BELUM TERVERIFIKASI bisa diputar).
        try {
            val dok = Jsoup.parse(html, episode.alamat)
            for (a in dok.select(".dlbox a[href], .downloadbox a[href]")) {
                val href = a.absUrl("href")
                if (href.isBlank() || href == "#") continue
                val namaHost = a.text().trim().ifBlank { "Unduh" }
                val kualitas = Regex("""(\d{3,4})p""").find(
                    a.parent()?.text().orEmpty()
                )?.groupValues?.get(1)
                val label = if (kualitas != null) "Unduh ${kualitas}p" else "Unduh"
                terkumpul[href] = VideoSumber(label = label, server = namaHost, url = href)
            }
        } catch (e: Exception) {
            // Abaikan.
        }
        if (terkumpul.isNotEmpty()) return terkumpul.values.toList()

        throw IllegalStateException(
            "Tidak ada aliran yang bisa diselesaikan dari halaman episode Otakudesu."
        )
    }

    /**
     * Baca nama aksi AJAX dari <script> halaman episode.
     * BELUM TERVERIFIKASI: bentuk persis skrip di otakudesu.blog belum
     * terlihat; mengikuti pola ekstensi Aniyomi (script:containsData({action:)).
     * Mengembalikan (aksiNonce, aksiVideo): aksiNonce = nilai sesudah "{action:",
     * aksiVideo = nilai action lain yang pertama (bila sama, pakai nilai itu).
     */
    private fun bacaAksiAjax(dok: Document): Pair<String?, String?> {
        val skrip = dok.select("script").firstOrNull { it.data().contains("{action:") }
            ?.data() ?: return null to null
        val aksiNonce = Regex("""\{action:\s*["']([^"']+)["']""").find(skrip)
            ?.groupValues?.get(1)
        val semuaAksi = Regex("""action:\s*["']([^"']+)["']""").findAll(skrip)
            .map { it.groupValues[1] }.toList()
        val aksiVideo = semuaAksi.firstOrNull { it != aksiNonce } ?: aksiNonce
        return aksiNonce to aksiVideo
    }

    /** POST admin-ajax.php dengan form action=<aksiNonce> -> nonce (string). */
    private suspend fun mintaNonce(aksiNonce: String, referer: String): String? {
        val isi = posAjax(
            mapOf("action" to aksiNonce),
            referer = referer
        )
        // Respons JSON seperti {"success":true,"data":"<nonce>"}.
        return isi.substringAfter(":\"", "").substringBefore('"').ifBlank { null }
    }

    /**
     * Selesaikan satu cermin: data-content base64 -> (id, mirror, quality),
     * lalu POST admin-ajax.php -> base64 HTML -> <iframe src>.
     * Mengembalikan (kualitas, urlEmbed) atau null bila gagal.
     */
    private suspend fun selesaikanCermin(
        a: Element,
        aksiVideo: String,
        nonce: String,
        referer: String
    ): Pair<String, String>? {
        val mentah = a.attr("data-content")
        if (mentah.isBlank()) return null
        val didekode = try {
            String(Base64.decode(mentah, Base64.DEFAULT))
        } catch (e: Exception) {
            return null
        }
        // Buang karakter pertama & terakhir (kurung pembungkus), pecah koma:
        // {"id":"...","i":"...","q":"720p"} -> id, i, q.
        val isi = didekode.drop(1).dropLast(1)
        val nilai = isi.split(",").map {
            it.substringAfter(":").replace("\"", "").trim()
        }
        if (nilai.size < 3) return null
        val (id, mirror, kualitas) = nilai
        val respons = posAjax(
            mapOf(
                "id" to id,
                "i" to mirror,
                "q" to kualitas,
                "nonce" to nonce,
                "action" to aksiVideo
            ),
            referer = referer
        )
        val b64 = respons.substringAfter(":\"", "").substringBefore('"')
        if (b64.isBlank()) return null
        val htmlEmbed = try {
            String(Base64.decode(b64, Base64.DEFAULT))
        } catch (e: Exception) {
            return null
        }
        val src = Jsoup.parse(htmlEmbed).selectFirst("iframe")?.attr("src")
            .orEmpty()
        if (src.isBlank()) return null
        return kualitas to src
    }

    /**
     * Buka satu halaman embed dan ambil URL video langsungnya.
     * - DesuStream: skrip berisi "sources" -> sources:[{file:'<URL>'}.
     * - Host lain: pola umum file:/sources:/.m3u8/.mp4 di HTML embed.
     * Mengembalikan daftar kosong bila tidak ada URL langsung yang ketemu.
     */
    private suspend fun videoDariEmbed(
        kualitas: String,
        urlEmbed: String,
        referer: String
    ): List<VideoSumber> {
        val hasil = LinkedHashMap<String, VideoSumber>()
        val host = Regex("""https?://(?:www\.)?([^/]+)""").find(urlEmbed)
            ?.groupValues?.get(1).orEmpty()
        val namaServer = when {
            host.contains("desustream", ignoreCase = true) -> "DesuStream"
            host.contains("filelions", ignoreCase = true) -> "FileLions"
            host.contains("vidhide", ignoreCase = true) -> "VidHide"
            host.contains("yourupload", ignoreCase = true) -> "YourUpload"
            host.contains("mp4upload", ignoreCase = true) -> "Mp4Upload"
            else -> host.ifBlank { "Embed" }
        }
        val halaman = try {
            HttpKlien.ambilTeks(urlEmbed, referer = referer)
        } catch (e: Exception) {
            return emptyList()
        }
        // DesuStream: sources:[{file:'https://...'}]
        for (m in Regex("""sources:\s*\[\s*\{\s*file:\s*['"]([^'"]+)['"]""").findAll(halaman)) {
            tambah(terkumpul = hasil, url = m.groupValues[1], server = namaServer, kualitas = kualitas)
        }
        // Pola umum pemutar lain: file:"..." / file:'...' / src: "...mp4/.m3u8".
        for (m in Regex("""file\s*[:=]\s*["']([^"']+\.(?:mp4|m3u8)[^"']*)["']""").findAll(halaman)) {
            tambah(terkumpul = hasil, url = m.groupValues[1], server = namaServer, kualitas = kualitas)
        }
        for (m in Regex("""https?://[^\s"'<>]+\.m3u8(?:\?[^\s"'<>]*)?""").findAll(halaman)) {
            tambah(terkumpul = hasil, url = m.value, server = namaServer, kualitas = kualitas)
        }
        for (m in Regex("""https?://[^\s"'<>]+\.mp4(?:\?[^\s"'<>]*)?""").findAll(halaman)) {
            tambah(terkumpul = hasil, url = m.groupValues[0], server = namaServer, kualitas = kualitas)
        }
        return hasil.values.toList()
    }

    /** POST form ke /wp-admin/admin-ajax.php; mengembalikan badan respons. */
    private suspend fun posAjax(params: Map<String, String>, referer: String): String =
        withContext(Dispatchers.IO) {
            val form = FormBody.Builder().apply {
                for ((k, v) in params) add(k, v)
            }.build()
            val permintaan = Request.Builder()
                .url("$baseUrl/wp-admin/admin-ajax.php")
                .header("User-Agent", HttpKlien.AGEN_PENGGUNA)
                .header("Referer", referer)
                .header("X-Requested-With", "XMLHttpRequest")
                .post(form)
                .build()
            HttpKlien.okHttp.newCall(permintaan).execute().use { respons ->
                if (!respons.isSuccessful) {
                    throw IllegalStateException("HTTP ${respons.code} dari admin-ajax.php")
                }
                respons.body?.string()
                    ?: throw IllegalStateException("Badan kosong dari admin-ajax.php")
            }
        }

    // ----------------------------------------------------------------- Util

    private fun tambah(
        terkumpul: MutableMap<String, VideoSumber>,
        url: String,
        server: String,
        kualitas: String? = null
    ) {
        if (url.isBlank() || terkumpul.containsKey(url)) return
        val q = kualitas ?: Regex("""(\d{3,4})p""").find(url)?.groupValues?.get(1)
        terkumpul[url] = VideoSumber(
            label = if (q != null) "${q}p" else "SD",
            server = server,
            url = url
        )
    }

    private fun urutkan(terkumpul: Map<String, VideoSumber>): List<VideoSumber> =
        terkumpul.values.sortedByDescending { kualitasDari(it.url, it.label) }

    private fun kualitasDari(url: String, label: String): Int {
        Regex("""(\d{3,4})p""").find(url)?.let { return it.groupValues[1].toInt() }
        Regex("""(\d{3,4})p""").find(label)?.let { return it.groupValues[1].toInt() }
        Regex("""\d{3,4}x(\d{3,4})""").find(url)?.let { return it.groupValues[1].toInt() }
        return 0
    }

    /** Ekstrak alamat MP4/m3u8 langsung dari teks HTML/JS satu halaman. */
    private fun ekstrakMediaLangsung(teks: String): List<String> {
        val hasil = LinkedHashSet<String>()
        for (m in Regex("""https?://[^\s"'<>]+\.(?:mp4|m3u8)(?:\?[^\s"'<>]*)?""").findAll(teks)) {
            hasil.add(m.value)
        }
        return hasil.toList()
    }
}

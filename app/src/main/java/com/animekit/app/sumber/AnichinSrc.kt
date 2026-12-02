package com.animekit.app.sumber

import android.util.Base64
import com.animekit.app.config.SumberCfg
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.net.URLEncoder

/**
 * Sumber Anichin (donghua sub Indonesia, prioritas di pintu.json).
 *
 * Situs: https://anichin.co — WordPress (tema anime), PINDAH DOMAIN dari
 * anichin.stream; pengumuman di beranda menyatakan anichin.co satu-satunya
 * domain resmi. Banyak situs lain memakai nama Anichin; yang ini yang
 * diverifikasi hidup dari VM pada 2026-12-02, dan diverifikasi ULANG
 * 2026-12-02 23:3x WITA (beranda 200, list-mode 200, tetap 562 judul,
 * episode 100.000 Years E399: mirror 5 server, OK.ru -> hlsManifestUrl).
 *
 * Struktur yang TERVERIFIKASI dari VM (curl, 2026-12-02):
 * - Beranda: HTTP 200. Kartu judul = article.bs > .bsx > a[href=/donghua/...]
 *   dengan img.ts-post-image (lewat i3.wp.com), atribut title + h2, status di
 *   .epx (Ongoing/Completed) dan .sb (Sub). Slider atas memakai
 *   background-image (.backdrop), bukan <img> — lihat cariGambarLatar().
 * - Daftar lengkap: https://anichin.co/donghua/list-mode/ — SATU daftar A-Z
 *   (blok .soralist, huruf # lalu A-Z), 562 tautan judul unik, dari
 *   "100.000 Years of Refining Qi" sampai "Zhu Tian Ji". JUMLAH JUDUL = 562.
 *   PERHATIAN: paginasi /donghua/page/N/ RUSAK — halaman 2, 5, 10, ... 57
 *   semuanya menampilkan 20 kartu yang SAMA (Awal "100.000 Years..." sampai
 *   "Against the Sky Supreme"), halaman 58+ jadi 404. Jadi JANGAN menghitung
 *   judul lewat paginasi; pakai list-mode.
 * - /anime-list/ = HTTP 404 (jalur itu tidak ada di situs ini).
 * - Detail: /donghua/<slug>/ — sinopsis di .bixbox.synp .entry-content
 *   (paragraf pertama; sisanya promo situs), poster di meta og:image,
 *   status/tipe di .spe (mis. "Status: Completed", "Tipe: Donghua"),
 *   daftar episode LENGKAP di .eplister (28/28 tautan pada contoh
 *   Stellar Transformation Season 6, tanpa paginasi).
 * - Episode: /<slug>-episode-<n>-subtitle-indonesia/ (episode terakhir
 *   memakai varian -tamat-: ...-episode-28-tamat-subtitle-indonesia/;
 *   nomor bisa ber-nol di depan: -episode-01-).
 * - Cari: GET /?s=<kata> (form WordPress standar, name="s").
 *
 * Video — alur TERVERIFIKASI ujung-ke-ujung dari VM (contoh: Spirit Realm
 * Walker Episode 15, 2026-12-02):
 * - Halaman episode TIDAK memuat .m3u8/.mp4 langsung.
 * - Pemilih server = <select class="mirror">; tiap <option value="...">
 *   berisi HTML <iframe> yang di-Base64. Contoh episode ini: 5 server
 *   (OK.ru, Dailymotion [Ads], Rumble [Setting DNS], New Player [Ads],
 *   Drive [ADS]).
 * - Server OK.ru: ambil halaman embed https://ok.ru/videoembed/<id> dengan
 *   Referer = alamat episode, lalu baca "hlsManifestUrl" dari JSON di
 *   halaman itu (tanda kutip ter-escape jadi &quot;, & jadi \u0026).
 *   Manifest terverifikasi: HTTP 200 application/x-mpegURL, master playlist
 *   3 varian (sd 852x356, low 640x268, lowest 426x178); playlist varian
 *   HTTP 200; satu segmen .ts HTTP 200 video/MP2T (691 KB). Ini HLS
 *   langsung yang bisa diputar ExoPlayer — sesuai bentuk "langsung-hls"
 *   di pintu.json, TAPI jalurnya lewat OK.ru, bukan dari anichin.co sendiri.
 *   Halaman embed yang sama juga membawa larik "videos" (mobile/lowest/
 *   low/sd/hd/full) berisi alamat progresif vkuser.net — dipakai sebagai
 *   cadangan bila HLS gagal.
 * - Server lain (Dailymotion, Rumble, morencius/VidHide, play.d.tube):
 *   BELUM TERVERIFIKASI — dikembalikan apa adanya sebagai entri "Embed"
 *   supaya aplikasi bisa menawarkannya lewat WebView; ExoPlayer TIDAK bisa
 *   memutar halaman embed HTML. Khusus morencius.com: halaman embed-nya
 *   memuat JWPlayer dengan skrip packer; URL berkas HLS-nya dimuat
 *   asinkron (links.hls2/hls3/hls4 = null di HTML statis), jadi TIDAK bisa
 *   diekstrak statis — butuh resolver JS/AJAX, belum dikerjakan.
 */
class AnichinSrc(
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
        val q = URLEncoder.encode(kata, "UTF-8")
        val dok = HttpKlien.ambilDokumen("$baseUrl/?s=$q", referer = baseUrl)
        return ekstrakKartu(dok)
    }

    /**
     * Kumpulkan kartu judul: tautan /donghua/<slug>/ yang bukan halaman
     * daftar/filter itu sendiri (/donghua/, /donghua/list-mode/,
     * /donghua/?status=...). Pola longgar berbasis tautan, tahan perubahan
     * tema ringan; satu judul yang muncul di beberapa blok (slider, grid,
     * sidebar) hanya diambil sekali.
     */
    private fun ekstrakKartu(dok: Document): List<Judul> {
        val hasil = LinkedHashMap<String, Judul>()
        for (a in dok.select("a[href]")) {
            val href = a.absUrl("href")
            if (!href.startsWith("$baseUrl/donghua/")) continue
            val slug = href.removePrefix("$baseUrl/donghua/").trim('/')
            if (slug.isEmpty() || slug.contains("/") || slug.contains("?")) continue
            if (slug == "list-mode") continue
            if (hasil.containsKey(href)) continue

            val img: Element? = a.selectFirst("img") ?: a.parent()?.selectFirst("img")
            var poster = img?.absUrl("src").orEmpty()
            if (poster.isBlank()) poster = img?.absUrl("data-src").orEmpty()
            // Slider beranda memakai gambar latar CSS (background-image) pada
            // div.backdrop di dalam kartu, bukan tag <img>.
            if (poster.isBlank()) poster = cariGambarLatar(a).orEmpty()

            var judulTeks = a.attr("title")
            if (judulTeks.isBlank()) judulTeks = a.selectFirst("h2")?.text().orEmpty()
            if (judulTeks.isBlank()) judulTeks = img?.attr("alt").orEmpty()
            if (judulTeks.isBlank()) judulTeks = a.text()
            if (judulTeks.isBlank()) continue

            // Status kartu ("Ongoing"/"Completed") + "Sub" dari blok kartu.
            val kartu = a.parents().firstOrNull { it.hasClass("bsx") } ?: a.parent()
            val info = kartu?.text()?.let { teks ->
                val status = Regex("""(Ongoing|Completed)""").find(teks)?.value
                val sub = if (teks.contains("Sub")) "Sub" else null
                listOfNotNull(status, sub).joinToString(" • ").ifBlank { null }
            }

            hasil[href] = Judul(
                id = "${cfg.id}:$slug",
                judul = judulTeks.trim(),
                poster = poster.ifBlank { null },
                alamat = href,
                info = info
            )
        }
        return hasil.values.toList()
    }

    /**
     * Cari URL background-image di dalam kartu: gaya inline pada tautan,
     * turunannya, atau induk kartu. Menangani url('...'), url("..."), url(...)
     * dan alamat relatif (diawali /). Melewati data: URI (piksel placeholder).
     */
    private fun cariGambarLatar(a: Element): String? {
        val pola = Regex("""url\(\s*['"]?([^'")\s]+)['"]?\s*\)""")
        val kandidat = ArrayList<Element>()
        kandidat.add(a)
        a.parent()?.let { induk ->
            kandidat.add(induk)
            kandidat.addAll(induk.select("[style]"))
            kandidat.addAll(induk.select("[data-bg],[data-background]"))
        }
        kandidat.addAll(a.select("[style]"))
        for (el in kandidat) {
            val gaya = el.attr("style")
            if (gaya.contains("background-image", ignoreCase = true)) {
                val cocok = pola.find(gaya)
                if (cocok != null) {
                    var url = cocok.groupValues[1]
                    if (!url.startsWith("data:")) {
                        if (url.startsWith("/")) url = baseUrl + url
                        if (url.startsWith("http")) return url
                    }
                }
            }
            var url = el.attr("data-bg").ifBlank { el.attr("data-background") }
            if (url.startsWith("/")) url = baseUrl + url
            if (url.startsWith("http")) return url
        }
        return null
    }

    // ----------------------------------------------------------------- Detail

    override suspend fun detail(judul: Judul): JudulDetail {
        val dok = HttpKlien.ambilDokumen(judul.alamat, referer = baseUrl)

        val posterMeta = dok.selectFirst("meta[property=og:image]")?.attr("content")
        val poster = posterMeta?.ifBlank { null } ?: judul.poster

        // Sinopsis = paragraf pertama .bixbox.synp .entry-content. Paragraf itu
        // mengulang judul di baris pertama ("<Judul><br/>Isi sinopsis..."),
        // jadi awalan judul yang terulang dibuang sekali.
        var sinopsis: String? = dok.selectFirst(".bixbox.synp .entry-content p")?.text()
        if (sinopsis.isNullOrBlank()) {
            sinopsis = dok.selectFirst("meta[name=description]")?.attr("content")
        }
        if (!sinopsis.isNullOrBlank() && sinopsis.startsWith(judul.judul)) {
            sinopsis = sinopsis.removePrefix(judul.judul).trim()
        }
        if (sinopsis.isNullOrBlank()) {
            sinopsis = dok.select(".bixbox.synp .entry-content p")
                .map { it.text() }
                .filter { it.length > 60 }
                .maxByOrNull { it.length }
        }

        val status = dok.select(".spe span").map { it.text() }
            .firstOrNull { it.startsWith("Status:", ignoreCase = true) }

        val petaEp = LinkedHashMap<String, Episode>()
        for (a in dok.select(".eplister a[href]")) {
            val href = a.absUrl("href")
            if (petaEp.containsKey(href)) continue
            // Pola alamat episode: -episode-<n>-subtitle-indonesia/ atau
            // -episode-<n>-tamat-subtitle-indonesia/ (episode terakhir);
            // nomor boleh ber-nol di depan (-episode-01-).
            val nomor = Regex("""-episode-0*(\d+)""").find(href)?.groupValues?.get(1)?.toIntOrNull()
                ?: Regex("""\d+""").find(a.selectFirst(".epl-num")?.text().orEmpty())?.value?.toIntOrNull()
                ?: Regex("""\d+""").find(a.text())?.value?.toIntOrNull()
            val judulEp = a.selectFirst(".epl-title")?.text()?.trim().orEmpty()
                .ifBlank { a.text().trim() }
            petaEp[href] = Episode(
                nomor = nomor,
                judul = if (judulEp.isNotBlank()) judulEp else "Episode ${nomor ?: "?"}",
                alamat = href
            )
        }
        val episode = petaEp.values.sortedWith(
            compareBy<Episode> { it.nomor == null }.thenBy { it.nomor ?: Int.MAX_VALUE }
        )

        return JudulDetail(
            judul = judul.copy(poster = poster, info = status ?: judul.info),
            sinopsis = sinopsis?.ifBlank { null },
            episode = episode
        )
    }

    // ------------------------------------------------------------------ Video

    override suspend fun selesaikanVideo(episode: Episode): List<VideoSumber> {
        val html = HttpKlien.ambilTeks(episode.alamat, referer = baseUrl)
        val terkumpul = LinkedHashMap<String, VideoSumber>()

        // Jalan pintas: .m3u8 yang sudah tertulis langsung di halaman episode.
        // (Pada contoh yang diverifikasi tidak ada — halaman hanya berisi embed.)
        for (url in ekstrakM3u8(html)) {
            tambah(terkumpul, url, "HLS", "Anichin")
        }

        // Jalan utama: <select class="mirror"> -> tiap option berisi <iframe>
        // yang di-Base64 -> ambil src + nama server dari teks option.
        val dok = org.jsoup.Jsoup.parse(html, episode.alamat)
        val embed = kumpulkanEmbed(dok)
        // Cadangan bila select.mirror hilang: iframe pemutar bawaan #pembed.
        if (embed.isEmpty()) {
            dok.selectFirst("#pembed iframe[src]")?.absUrl("src")?.let { src ->
                if (src.isNotBlank()) embed.add("Pemutar" to src)
            }
        }

        for ((server, srcEmbed) in embed) {
            if (srcEmbed.contains("ok.ru", ignoreCase = true)) {
                // OK.ru: HLS langsung — TERVERIFIKASI (lihat komentar kepala).
                try {
                    for (video in selesaikanOkRu(srcEmbed, episode.alamat)) {
                        tambah(terkumpul, video.url, video.label, "OK.ru")
                    }
                } catch (e: Exception) {
                    // Embed OK.ru gagal diurai; server lain masih dicoba.
                }
            } else {
                // BELUM TERVERIFIKASI: alamat embed HTML, bukan aliran video.
                // ExoPlayer tidak bisa memutarnya langsung; aplikasi perlu
                // membukanya di WebView, atau resolver khusus per host
                // (Dailymotion/Rumble/morencius/play.d.tube) perlu dibuat.
                tambah(terkumpul, srcEmbed, "Embed", server)
            }
        }

        if (terkumpul.isEmpty()) {
            throw IllegalStateException(
                "Tidak ada aliran yang bisa diselesaikan dari halaman episode Anichin."
            )
        }
        // HLS langsung dulu, lalu progresif menurut kualitas, embed terakhir.
        return terkumpul.values.sortedWith(
            compareByDescending<VideoSumber> { it.label == "HLS" }
                .thenByDescending { kualitasDari(it.url, it.label) }
                .thenBy { it.label == "Embed" }
        )
    }

    /** Pasangan (nama server -> alamat iframe) dari select.mirror. */
    private fun kumpulkanEmbed(dok: Document): MutableList<Pair<String, String>> {
        val hasil = ArrayList<Pair<String, String>>()
        val terlihat = HashSet<String>()
        for (opsi in dok.select("select.mirror option[value]")) {
            val nama = opsi.text().trim().ifBlank { "Server" }
            val terkode = opsi.attr("value").trim()
            if (terkode.isBlank()) continue
            val src = try {
                val bingkai = String(
                    Base64.decode(terkode, Base64.DEFAULT),
                    Charsets.UTF_8
                )
                Regex("""src\s*=\s*["']([^"']+)["']""").find(bingkai)?.groupValues?.get(1)
            } catch (e: Exception) {
                null
            } ?: continue
            if (src.isBlank() || !terlihat.add(src)) continue
            hasil.add(nama to src)
        }
        return hasil
    }

    /**
     * Selesaikan embed OK.ru menjadi HLS + cadangan progresif.
     * TERVERIFIKASI 2026-12-02 (Spirit Realm Walker E15, id 16759390538418):
     * halaman embed memuat "hlsManifestUrl" (JSON, kutip ter-escape &quot;,
     * & ter-escape \u0026) -> master .m3u8 (HTTP 200) -> varian (HTTP 200)
     * -> segmen .ts (HTTP 200 video/MP2T). Larik "videos" membawa alamat
     * progresif per nama kualitas (mobile/lowest/low/sd/hd/full).
     */
    private suspend fun selesaikanOkRu(
        srcEmbed: String,
        referer: String
    ): List<VideoSumber> {
        val halaman = HttpKlien.ambilTeks(srcEmbed, referer = referer)
        val hasil = ArrayList<VideoSumber>()

        // Manifest HLS — coba bentuk ter-escape (&quot; + \u0026) dulu,
        // lalu bentuk JSON polos.
        val mentah = Regex("""hlsManifestUrl&quot;:&quot;([^&]+?)&quot;""").find(halaman)?.groupValues?.get(1)
            ?: Regex("""hlsManifestUrl"\s*:\s*"([^"]+)""").find(halaman)?.groupValues?.get(1)
        val manifest = mentah
            ?.replace("\\u0026", "&")
            ?.replace("&amp;", "&")
        if (!manifest.isNullOrBlank() && manifest.contains(".m3u8")) {
            hasil.add(VideoSumber(label = "HLS", server = "OK.ru", url = manifest))
        }

        // Cadangan progresif: "name":"hd","url":"https://ok6-8.vkuser.net/?..."
        // (bentuk ter-escape &quot; maupun polos). Pemetaan nama -> label
        // kualitas bersifat best-effort dari nama OK.ru itu sendiri.
        val polaNama = Regex("""name&quot;:&quot;(mobile|lowest|low|sd|hd|full)&quot;,&quot;url&quot;:&quot;(https?://[^&]+?)&quot;""")
        val polaNamaPolos = Regex(""""name"\s*:\s*"(mobile|lowest|low|sd|hd|full)"\s*,\s*"url"\s*:\s*"(https?://[^"]+)""")
        val labelKualitas = mapOf(
            "full" to "1080p",
            "hd" to "720p",
            "sd" to "480p",
            "low" to "360p",
            "lowest" to "240p",
            "mobile" to "144p"
        )
        val progresif = LinkedHashMap<String, String>()
        for (m in polaNama.findAll(halaman)) {
            progresif[m.groupValues[1]] = m.groupValues[2]
                .replace("\\u0026", "&").replace("&amp;", "&")
        }
        for (m in polaNamaPolos.findAll(halaman)) {
            progresif[m.groupValues[1]] = m.groupValues[2]
                .replace("\\u0026", "&").replace("&amp;", "&")
        }
        for ((nama, url) in progresif) {
            hasil.add(
                VideoSumber(
                    label = labelKualitas[nama] ?: nama,
                    server = "OK.ru",
                    url = url
                )
            )
        }
        return hasil
    }

    private fun tambah(peta: MutableMap<String, VideoSumber>, url: String, label: String, server: String) {
        if (peta.containsKey(url)) return
        peta[url] = VideoSumber(label = label, server = server, url = url)
    }

    private fun kualitasDari(url: String, label: String): Int {
        Regex("""(\d{3,4})p""").find(label)?.let { return it.groupValues[1].toInt() }
        Regex("""(\d{3,4})p""").find(url)?.let { return it.groupValues[1].toInt() }
        Regex("""\d{3,4}x(\d{3,4})""").find(url)?.let { return it.groupValues[1].toInt() }
        return 0
    }

    /** Ekstrak alamat .m3u8 langsung dari teks HTML/JS satu halaman. */
    private fun ekstrakM3u8(teks: String): List<String> {
        val hasil = LinkedHashSet<String>()
        for (m in Regex("""https?://[^\s"'<>\\]+\.m3u8(?:\?[^\s"'<>\\]*)?""").findAll(teks)) {
            hasil.add(m.value)
        }
        return hasil.toList()
    }
}

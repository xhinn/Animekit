package com.animekit.app.sumber

import android.util.Base64
import com.animekit.app.config.SumberCfg
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.net.URLEncoder

/**
 * Sumber Samehadaku (tema WordPress "animestream", prioritas di pintu.json).
 *
 * Situs HIDUP dari VM (2026-12-02 23:20 WITA): https://samehadaku.io beranda
 * HTTP 200, tanpa Cloudflare dari VM. Cermin https://samehadaku.li juga 200.
 * JANGAN pakai samehadaku.sbs (sudah diambil alih pihak lain, isi bukan anime)
 * dan samehadaku.care (kini hanya halaman pengantar, bukan situs streaming).
 *
 * Jalur yang TERVERIFIKASI dari VM:
 * - Daftar lengkap: $baseUrl/anime/ (arsip Series, 30 kartu/halaman,
 *   33 halaman — judul "Page 2 of 33" — total ±990 judul; halaman terakhir
 *   penuh 30 kartu. Paginasi: /anime/page/N/?status=&type=&order=update).
 *   Jalur /anime-list/ SALAH (HTTP 404); daftar A-Z ada di /az-list/?show=A
 *   tapi tidak dipakai karena /anime/ sudah mencakup semuanya.
 * - Kartu judul: article.bs > div.bsx > a.tip[href=/anime/<slug>/]
 *   (atribut title = judul, img = poster i*.wp.com, span.epx = status,
 *   div.typez = tipe TV/Movie). Pola yang sama dipakai hasil cari.
 * - Cari: $baseUrl/?s=<kata> (WordPress standar; terverifikasi: "?s=one piece"
 *   mengembalikan 2 kartu: One Piece + One Piece: Heroines).
 * - Detail: /anime/<slug>/ — sinopsis di .bixbox.synp .entry-content,
 *   skor di .numscore, status/tipe di .spe, daftar episode di .eplister.
 *   Pola alamat episode: /<slug>-episode-<N>-sub-indo/ atau
 *   /<slug>-episode-<N>-subtitle-indonesia/ (keduanya terlihat hidup).
 * - Episode: pemutar di #pembed iframe[src] + pemilih server
 *   select.mirror > option[value] — nilai option adalah HTML iframe yang
 *   dikodekan base64 (loadMi() di tema mendekode dan menaruhnya di #pembed).
 *   Varian tema baru memakai tombol button.aspd-server[data-url/data-embed].
 *
 * BATASAN yang TERVERIFIKASI:
 * - Halaman detail hanya memuat 25 episode TERBARU (.eplister, tanpa
 *   paginasi/load-more di HTML). Seri panjang (mis. One Piece, 1180 episode)
 *   hanya menampilkan 25 terakhir lewat jalur ini.
 *
 * VIDEO — BEST-EFFORT, BELUM TERVERIFIKASI:
 * - Yang dikembalikan selesaikanVideo() adalah alamat EMBED pihak ketiga
 *   (terlihat: upbolt.to/e/..., turbovidhls.com/t/...), BUKAN berkas MP4/M3U8
 *   langsung. ExoPlayer tidak bisa memutar alamat embed begitu saja;
 *   butuh WebView atau penyelesaian lanjutan di dalam halaman embed itu.
 * - Dari VM: upbolt.to membalas Cloudflare "Just a moment..." (HTTP 403),
 *   turbovidhls.com tidak bisa dijangkau sama sekali (koneksi gagal).
 *   Jadi isi embed BELUM bisa dibedah/dites dari VM — perlu tes di HP.
 * - Halaman episode tema sekarang TIDAK memuat tautan unduhan MP4 langsung
 *   (tidak ada panel download; kata "Download" hanya ada di teks prosa).
 */
class SamehadakuSrc(
    private val cfg: SumberCfg
) : Sumber {

    override val id: String = cfg.id
    override val nama: String = cfg.nama
    override val baseUrl: String = cfg.baseUrl

    // ---------------------------------------------------------------- Beranda

    /**
     * Arsip /anime/ (diurutkan update terbaru), bukan beranda campuran —
     * beranda mencampur rilis terbaru + widget populer sehingga kartu bisa
     * ganda; arsip memberi 30 judul unik per halaman secara stabil.
     */
    override suspend fun beranda(): List<Judul> {
        val dok = HttpKlien.ambilDokumen("$baseUrl/anime/?status=&type=&order=update")
        return ekstrakKartu(dok)
    }

    override suspend fun cari(kata: String): List<Judul> {
        val q = URLEncoder.encode(kata, "UTF-8")
        val dok = HttpKlien.ambilDokumen("$baseUrl/?s=$q", referer = baseUrl)
        return ekstrakKartu(dok)
    }

    /**
     * Kumpulkan kartu judul. Jalur utama: kartu .bsx (arsip + hasil cari).
     * Jalur cadangan: semua tautan /anime/... (menahan perubahan tema ringan).
     */
    private fun ekstrakKartu(dok: Document): List<Judul> {
        val hasil = LinkedHashMap<String, Judul>()

        // Jalur utama: kartu tema animestream.
        for (kartu in dok.select("article.bs .bsx")) {
            val a = kartu.selectFirst("a[href]") ?: continue
            val href = a.absUrl("href")
            if (!href.contains("/anime/")) continue
            if (hasil.containsKey(href)) continue

            var judulTeks = a.attr("title")
            if (judulTeks.isBlank()) judulTeks = kartu.selectFirst("h2")?.text().orEmpty()
            if (judulTeks.isBlank()) judulTeks = a.text()
            if (judulTeks.isBlank()) continue

            val img = kartu.selectFirst("img")
            var poster = img?.absUrl("src").orEmpty()
            if (poster.isBlank()) poster = img?.absUrl("data-src").orEmpty()
            if (poster.isBlank()) poster = cariGambarLatar(kartu).orEmpty()

            val status = kartu.selectFirst(".epx")?.text().orEmpty()
            val tipe = kartu.selectFirst(".typez")?.text().orEmpty()
            val info = listOf(tipe, status).filter { it.isNotBlank() }.joinToString(" · ")
                .ifBlank { null }

            hasil[href] = Judul(
                id = "samehadaku:${slugDariAlamat(href)}",
                judul = judulTeks.trim(),
                poster = poster.ifBlank { null },
                alamat = href,
                info = info
            )
        }

        // Jalur cadangan: tautan /anime/ di luar kartu (mis. tema berubah).
        if (hasil.isEmpty()) {
            for (a in dok.select("a[href]")) {
                val href = a.absUrl("href")
                if (!href.contains("/anime/")) continue
                if (hasil.containsKey(href)) continue
                val judulTeks = a.attr("title").ifBlank { a.text() }.trim()
                if (judulTeks.isBlank()) continue
                val img: Element? = a.selectFirst("img") ?: a.parent()?.selectFirst("img")
                val poster = img?.absUrl("src").orEmpty()
                    .ifBlank { img?.absUrl("data-src").orEmpty() }
                hasil[href] = Judul(
                    id = "samehadaku:${slugDariAlamat(href)}",
                    judul = judulTeks,
                    poster = poster.ifBlank { null },
                    alamat = href
                )
            }
        }
        return hasil.values.toList()
    }

    /** Slug dari alamat /anime/<slug>/ (atau potongan terakhir jalur). */
    private fun slugDariAlamat(alamat: String): String {
        val bersih = alamat.substringBefore("?").trimEnd('/')
        return bersih.substringAfterLast('/')
    }

    /**
     * Cari URL background-image di dalam kartu (pola yang sama seperti
     * KuramanimeSrc: sebagian tema memakai CSS, bukan tag <img>).
     */
    private fun cariGambarLatar(kartu: Element): String? {
        val pola = Regex("""url\(\s*['"]?([^'")\s]+)['"]?\s*\)""")
        for (el in kartu.select("[style]")) {
            val gaya = el.attr("style")
            if (gaya.contains("background-image", ignoreCase = true)) {
                val cocok = pola.find(gaya) ?: continue
                var url = cocok.groupValues[1]
                if (url.startsWith("data:")) continue
                if (url.startsWith("/")) url = baseUrl + url
                if (url.startsWith("http")) return url
            }
        }
        return null
    }

    // ----------------------------------------------------------------- Detail

    override suspend fun detail(judul: Judul): JudulDetail {
        val dok = HttpKlien.ambilDokumen(judul.alamat, referer = baseUrl)

        val posterMeta = dok.selectFirst("meta[property=og:image]")?.attr("content")
        val poster = posterMeta?.ifBlank { null } ?: judul.poster

        // Sinopsis: paragraf di .bixbox.synp .entry-content. Meta description
        // situs ini hanya teks SEO generik ("Nonton ... full episode ..."),
        // jadi jangan dipakai sebagai sinopsis.
        var sinopsis: String? = dok.select(".bixbox.synp .entry-content p")
            .map { it.text().trim() }
            .filter { it.isNotBlank() }
            .joinToString("\n\n")
            .ifBlank { null }
        if (sinopsis.isNullOrBlank()) {
            sinopsis = dok.select("p")
                .map { it.text() }
                .filter { it.length > 60 }
                .maxByOrNull { it.length }
        }

        // Info: status + skor (mis. "Ongoing · 8.73").
        val status = dok.select(".spe span").firstOrNull {
            it.text().contains("Status:", ignoreCase = true)
        }?.text()?.substringAfter("Status:", "")?.trim().orEmpty()
        val skor = dok.selectFirst(".numscore")?.text()?.trim().orEmpty()
        val info = listOf(status, skor).filter { it.isNotBlank() }.joinToString(" · ")
            .ifBlank { null }

        // Daftar episode: .eplister (25 TERBARU saja — lihat catatan kelas).
        // Kotak "New Episode" (.inepcx) berisi tautan yang sama; dedupe by href.
        val petaEp = LinkedHashMap<String, Episode>()
        for (a in dok.select(".eplister a[href], .inepcx a[href]")) {
            val href = a.absUrl("href")
            if (!href.contains("-episode-")) continue
            if (petaEp.containsKey(href)) continue
            val nomor = Regex("""-episode-(\d+)""").find(href)
                ?.groupValues?.get(1)?.toIntOrNull()
                ?: a.selectFirst(".epl-num")?.text()?.trim()?.toIntOrNull()
                ?: Regex("""\d+""").find(a.text())?.value?.toIntOrNull()
            val teks = a.selectFirst(".epl-title")?.text()?.trim().orEmpty()
                .ifBlank { a.text().trim() }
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
            judul = judul.copy(poster = poster, info = info ?: judul.info),
            sinopsis = sinopsis?.ifBlank { null },
            episode = episode
        )
    }

    // ------------------------------------------------------------------ Video

    /**
     * BELUM TERVERIFIKASI penuh (lihat catatan kelas): yang dikembalikan
     * adalah alamat EMBED pihak ketiga (upbolt.to, turbovidhls.com, ...),
     * bukan MP4/M3U8 langsung. Server diambil dari, berurutan:
     * 1) iframe bawaan #pembed,
     * 2) pemilih server select.mirror (nilai option = iframe base64),
     * 3) tombol tema baru button.aspd-server (data-url / data-embed base64),
     * 4) MP4/M3U8 yang tertulis langsung di halaman (bila ada).
     * Bila tidak ada satu pun, lempar agar pemanggil menampilkan galat
     * yang jujur, bukan daftar kosong.
     */
    override suspend fun selesaikanVideo(episode: Episode): List<VideoSumber> {
        val html = HttpKlien.ambilTeks(episode.alamat, referer = baseUrl)
        val dok = org.jsoup.Jsoup.parse(html, episode.alamat)
        val terkumpul = LinkedHashMap<String, VideoSumber>()

        // 1) Iframe bawaan pemutar.
        dok.selectFirst("#pembed iframe[src]")?.absUrl("src")?.let { src ->
            tambahEmbed(terkumpul, src, "Server 1")
        }

        // 2) Pemilih server: tiap option membawa HTML iframe base64.
        var nomorServer = 2
        for (opt in dok.select("select.mirror option[value]")) {
            val nilai = opt.attr("value")
            if (nilai.isBlank()) continue
            val src = srcDariIframeBerkode(nilai) ?: srcDariTeks(nilai)
            if (src != null) {
                val labelTeks = opt.text().trim()
                tambahEmbed(
                    terkumpul, src,
                    if (labelTeks.isNotBlank() && !labelTeks.equals("Select Video Server", ignoreCase = true))
                        labelTeks else "Server $nomorServer"
                )
                nomorServer++
            }
        }

        // 3) Tombol server tema baru (data-url langsung / data-embed base64).
        for (tombol in dok.select("button.aspd-server[data-url], button.aspd-server[data-embed]")) {
            val urlLangsung = tombol.absUrl("data-url").ifBlank { tombol.attr("data-url") }
            val src = if (urlLangsung.isNotBlank()) urlLangsung
            else srcDariIframeBerkode(tombol.attr("data-embed"))
            if (src != null) {
                val labelTeks = tombol.text().trim()
                tambahEmbed(
                    terkumpul, src,
                    if (labelTeks.isNotBlank()) labelTeks else "Server $nomorServer"
                )
                nomorServer++
            }
        }

        // 4) Jalan pintas: MP4/M3U8 langsung di halaman (bila tema berubah
        //    atau episode tertentu menuliskannya).
        for (url in ekstrakMediaLangsung(html)) {
            tambah(terkumpul, url, "Langsung")
        }

        if (terkumpul.isEmpty()) {
            throw IllegalStateException(
                "Tidak ada server video yang bisa diselesaikan dari halaman episode Samehadaku."
            )
        }
        return terkumpul.values.toList()
    }

    /** Tambah satu alamat embed; server = host embed (mis. upbolt.to). */
    private fun tambahEmbed(peta: MutableMap<String, VideoSumber>, url: String, label: String) {
        if (url.isBlank() || peta.containsKey(url)) return
        val host = try {
            java.net.URI(url).host?.removePrefix("www.") ?: "Embed"
        } catch (e: Exception) {
            "Embed"
        }
        peta[url] = VideoSumber(label = label, server = host, url = url)
    }

    private fun tambah(peta: MutableMap<String, VideoSumber>, url: String, server: String) {
        if (url.isBlank() || peta.containsKey(url)) return
        peta[url] = VideoSumber(label = "Langsung", server = server, url = url)
    }

    /**
     * Dekode nilai base64 berisi HTML <iframe src="..."> lalu ambil src-nya.
     * Mengembalikan null bila nilainya bukan base64 iframe yang sah.
     */
    private fun srcDariIframeBerkode(nilai: String): String? {
        return try {
            val bersih = nilai.trim()
            if (bersih.isEmpty() || bersih.contains(" ") || bersih.contains("<")) return null
            val terdekode = String(
                Base64.decode(bersih, Base64.DEFAULT),
                Charsets.UTF_8
            )
            srcDariTeks(terdekode)
        } catch (e: Exception) {
            null
        }
    }

    /** Ambil src dari potongan HTML iframe, atau kembalikan teks bila itu URL. */
    private fun srcDariTeks(teks: String): String? {
        val m = Regex("""<iframe[^>]*\ssrc=["']([^"']+)["']""").find(teks)
        if (m != null) return m.groupValues[1]
        val t = teks.trim()
        if (t.startsWith("http")) return t.substringBefore("\"").substringBefore("'")
        return null
    }

    /** Ekstrak alamat .mp4 / .m3u8 langsung dari teks halaman. */
    private fun ekstrakMediaLangsung(teks: String): List<String> {
        val hasil = LinkedHashSet<String>()
        for (m in Regex("""https?://[^\s"'<>]+\.(?:mp4|m3u8)(?:\?[^\s"'<>]*)?""").findAll(teks)) {
            hasil.add(m.value)
        }
        return hasil.toList()
    }
}

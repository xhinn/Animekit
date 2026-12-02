package com.animekit.app.sumber

import android.util.Base64
import com.animekit.app.config.SumberCfg
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.parser.Parser
import java.net.URLEncoder

/**
 * Sumber Kopidong (fansub Anixverse, isi donghua).
 *
 * Situs WordPress (tema Themesia): judul di /anime/<slug>/, episode di
 * /<slug>-episode-<n>-subtitle-indonesia/, daftar lengkap di /anime/
 * (40 kartu per halaman, paginasi ?page=N), cari standar WordPress /?s=<kata>.
 *
 * Video: halaman episode TIDAK memuat alamat video langsung. Pemilih server
 * <select class="mirror"> berisi <option> yang nilainya iframe HTML
 * di-encode Base64 — di-decode, lalu tiap embed diselesaikan per host:
 *  - Mp4Upload (mp4upload.com/embed-*.html): halaman embed memuat alamat
 *    MP4 langsung (player.src videojs) — TERVERIFIKASI dari VM, HTTP 200.
 *  - Ok.ru (ok.ru/videoembed/<id>): halaman embed memuat flashvars JSON
 *    berisi alamat HLS master okcdn.ru — TERVERIFIKASI dari VM, HTTP 200,
 *    daftar varian lengkap. Alamatnya bertanda tangan dan terikat IP
 *    peminta (srcIp), tapi aplikasi mengambilnya langsung di HP jadi
 *    IP-nya sudah IP HP.
 *  - All In One (videoplayer.vip/embed/...): pemutar JWPlayer + CryptoJS,
 *    alamat aliran dimuat JS saat jalan — BELUM TERVERIFIKASI: kode hanya
 *    mencoba pola umum .mp4/.m3u8 di halaman embed, lewati bila kosong.
 *  - DoodStream (playmogo.com/e/...) dan LuluStream (lplaygo.com/e/...):
 *    BELUM TERVERIFIKASI — dari VM DoodStream 403 dan LuluStream hanya
 *    JS ter-obfuscate tanpa alamat langsung; kode mencoba pola umum saja.
 *
 * Sinopsis: halaman detail TIDAK memuat sinopsis asli (div .desc hanya
 * berisi teks baku "Tonton streaming ... subtitle bahasa indonesia di
 * Kopidong."). Dua judul dicek 2026-12-02 (Renegade Immortal,
 * One Slash Splits the Heavens) — keduanya sama. Jadi sinopsis dibuang
 * bila hanya teks baku itu, dan detail mengembalikan null.
 *
 * Jumlah judul TERVERIFIKASI 2026-12-02: 639 (halaman /anime/ 1-15 penuh
 * 40 kartu, halaman 16 berisi 39 kartu dan tanpa tautan "Berikutnya").
 */
class KopidongSrc(
    private val cfg: SumberCfg
) : Sumber {

    override val id: String = cfg.id
    override val nama: String = cfg.nama
    override val baseUrl: String = cfg.baseUrl

    // ---------------------------------------------------------------- Beranda

    override suspend fun beranda(): List<Judul> {
        // Daftar lengkap, urutan pembaruan terbaru dulu.
        val dok = HttpKlien.ambilDokumen("$baseUrl/anime/", referer = baseUrl)
        return ekstrakKartu(dok)
    }

    override suspend fun cari(kata: String): List<Judul> {
        // Cari standar WordPress: /?s=<kata>.
        val q = URLEncoder.encode(kata, "UTF-8")
        val dok = HttpKlien.ambilDokumen("$baseUrl/?s=$q", referer = baseUrl)
        return ekstrakKartu(dok)
    }

    /**
     * Kumpulkan kartu judul: tautan /anime/<slug>/ (bukan tautan filter
     * /anime/?..., bukan /anime/feed/, bukan episode). Kartu memakai
     * <article class="bs"><div class="bsx"><a title="..."><img ...>
     * <div class="tt"><h2>Judul</h2>.
     */
    private fun ekstrakKartu(dok: Document): List<Judul> {
        val hasil = LinkedHashMap<String, Judul>()
        for (a in dok.select("a[href]")) {
            val href = a.absUrl("href")
            if (!href.startsWith("$baseUrl/anime/")) continue
            if (href.contains("/episode/")) continue
            if (href.contains("?")) continue // tautan filter /anime/?status=...
            if (href.endsWith("/feed/")) continue
            if (href.removeSuffix("/") == "$baseUrl/anime") continue
            if (hasil.containsKey(href)) continue

            val img: Element? = a.selectFirst("img") ?: a.parent()?.selectFirst("img")
            var poster = img?.absUrl("src").orEmpty()
            if (poster.isBlank()) poster = img?.absUrl("data-src").orEmpty()
            // Cadangan: gambar latar CSS (dipakai slider beranda).
            if (poster.isBlank()) poster = cariGambarLatar(a).orEmpty()

            var judulTeks = a.attr("title")
            if (judulTeks.isBlank()) judulTeks = a.selectFirst("h2")?.text().orEmpty()
            if (judulTeks.isBlank()) judulTeks = img?.attr("alt").orEmpty()
            if (judulTeks.isBlank()) judulTeks = a.selectFirst(".tt")?.text().orEmpty()
            if (judulTeks.isBlank()) judulTeks = a.text()
            if (judulTeks.isBlank()) continue

            // Info kartu: status (Ongoing/Completed) + nomor episode terakhir.
            val kartu = a.closest(".bsx") ?: a.parent()
            val status = kartu?.selectFirst(".status")?.text().orEmpty()
            val ep = kartu?.selectFirst(".epx")?.text().orEmpty()
            val info = listOf(status, ep).filter { it.isNotBlank() }
                .distinct().joinToString(" · ").ifBlank { null }

            val jalur = href.removePrefix(baseUrl).trim('/')
            hasil[href] = Judul(
                id = "kopidong:$jalur",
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

        // Poster: gambar utama .thumb (ukuran 404x548), cadangan poster lama.
        val poster = dok.selectFirst(".thumb img")?.absUrl("src")?.ifBlank { null }
            ?: dok.selectFirst("img.ts-post-image")?.absUrl("src")?.ifBlank { null }
            ?: judul.poster

        // Sinopsis: .desc hanya berisi teks baku di semua judul yang dicek —
        // buang teks baku itu supaya aplikasi tidak menampilkan sinopsis palsu.
        var sinopsis = dok.selectFirst(".desc")?.text()?.trim()
        if (!sinopsis.isNullOrBlank() && sinopsis.startsWith("Tonton streaming")) {
            sinopsis = null
        }
        if (sinopsis.isNullOrBlank()) {
            sinopsis = dok.selectFirst("meta[name=description]")?.attr("content")
                ?.trim()?.ifBlank { null }
        }

        // Status dari .spe ("Status: Ongoing"), untuk info kartu.
        val status = dok.select(".spe span").firstOrNull { it.text().contains("Status:") }
            ?.text()?.substringAfter("Status:")?.trim()
        val judulBaru = if (status.isNullOrBlank()) judul.copy(poster = poster)
        else judul.copy(poster = poster, info = status)

        // Daftar episode: .eplister ul li a — nomor di .epl-num, judul
        // episode Bahasa Indonesia di .epl-title, tanggal di .epl-date.
        val petaEp = LinkedHashMap<String, Episode>()
        for (a in dok.select(".eplister ul li a[href]")) {
            val href = a.absUrl("href")
            if (href.isBlank() || petaEp.containsKey(href)) continue
            val nomor = a.selectFirst(".epl-num")?.text()?.trim()?.toIntOrNull()
                ?: Regex("""episode[-_ ]?(\d+)""", RegexOption.IGNORE_CASE)
                    .find(href)?.groupValues?.get(1)?.toIntOrNull()
                ?: Regex("""\d+""").find(a.text())?.value?.toIntOrNull()
            val judulEp = a.selectFirst(".epl-title")?.text()?.trim().orEmpty()
            val teks = if (judulEp.isNotBlank() && nomor != null) {
                "Episode $nomor: $judulEp"
            } else if (judulEp.isNotBlank()) {
                judulEp
            } else if (nomor != null) {
                "Episode $nomor"
            } else {
                a.text().trim()
            }
            if (teks.isBlank()) continue
            petaEp[href] = Episode(
                nomor = nomor,
                judul = teks,
                alamat = href
            )
        }
        val episode = petaEp.values.sortedWith(
            compareBy<Episode> { it.nomor == null }.thenBy { it.nomor ?: Int.MAX_VALUE }
        )

        return JudulDetail(
            judul = judulBaru,
            sinopsis = sinopsis?.ifBlank { null },
            episode = episode
        )
    }

    // ------------------------------------------------------------------ Video

    override suspend fun selesaikanVideo(episode: Episode): List<VideoSumber> {
        val html = HttpKlien.ambilTeks(episode.alamat, referer = baseUrl)
        val terkumpul = LinkedHashMap<String, VideoSumber>()

        // Jalan pintas: alamat video langsung yang tertulis di halaman episode.
        for (url in ekstrakMp4(html)) tambah(terkumpul, url, "Langsung")
        for (url in ekstrakM3u8(html)) tambah(terkumpul, url, "Langsung")

        // Jalan utama: pemilih server <select class="mirror"> — tiap <option>
        // bernilai iframe HTML di-encode Base64. Dekode lalu selesaikan per host.
        val dok = org.jsoup.Jsoup.parse(html, episode.alamat)
        val embed = kumpulkanEmbed(dok)
        for ((label, src) in embed) {
            try {
                when {
                    src.contains("mp4upload.com", ignoreCase = true) -> {
                        for (mp4 in selesaikanMp4Upload(src, episode.alamat)) {
                            tambah(terkumpul, mp4, "Mp4Upload", label)
                        }
                    }
                    src.contains("ok.ru", ignoreCase = true) -> {
                        for (m3u8 in selesaikanOkRu(src, episode.alamat)) {
                            tambah(terkumpul, m3u8, "Ok.ru", label)
                        }
                    }
                    // BELUM TERVERIFIKASI: videoplayer.vip, DoodStream,
                    // LuluStream — hanya coba pola umum, lewati bila kosong.
                    else -> {
                        val halaman = try {
                            HttpKlien.ambilTeks(src, referer = episode.alamat)
                        } catch (e: Exception) {
                            continue
                        }
                        for (mp4 in ekstrakMp4(halaman)) {
                            tambah(terkumpul, mp4, namaHost(src), label)
                        }
                        for (m3u8 in ekstrakM3u8(halaman)) {
                            tambah(terkumpul, m3u8, namaHost(src), label)
                        }
                    }
                }
            } catch (e: Exception) {
                // Server ini gagal; sumber lain masih dicoba.
            }
        }

        if (terkumpul.isEmpty()) {
            throw IllegalStateException(
                "Tidak ada aliran yang bisa diselesaikan dari halaman episode Kopidong."
            )
        }
        return terkumpul.values.sortedByDescending { kualitasDari(it.url, it.label) }
    }

    /**
     * Kumpulkan embed dari halaman episode: utama dari <select class="mirror">
     * (nilai option = iframe Base64), cadangan dari iframe #pembed yang
     * tampil langsung. Hasil: daftar (label opsi, alamat src) tanpa duplikat.
     */
    private fun kumpulkanEmbed(dok: Document): List<Pair<String, String>> {
        val hasil = LinkedHashMap<String, String>()
        for (opsi in dok.select("select.mirror option[value]")) {
            val label = opsi.text().trim()
            if (label.isBlank() || label.equals("Pilih Server Video", ignoreCase = true)) continue
            val iframe = dekodeBase64(opsi.attr("value")) ?: continue
            val src = Regex("""src\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
                .find(iframe)?.groupValues?.get(1) ?: continue
            val penuh = when {
                src.startsWith("//") -> "https:$src"
                src.startsWith("/") -> baseUrl + src
                src.startsWith("http") -> src
                else -> continue
            }
            if (!hasil.containsKey(penuh)) hasil[penuh] = label
        }
        // Cadangan: iframe pemutar yang tampil langsung di halaman.
        for (bingkai in dok.select("#pembed iframe[src], .player-embed iframe[src]")) {
            val src = bingkai.absUrl("src")
            if (src.isNotBlank() && !hasil.containsKey(src)) {
                hasil[src] = "All In One"
            }
        }
        return hasil.entries.map { it.value to it.key }
    }

    private fun dekodeBase64(nilai: String): String? {
        val bersih = nilai.trim()
        if (bersih.isBlank()) return null
        return try {
            val bita = Base64.decode(bersih, Base64.DEFAULT)
            String(bita, Charsets.UTF_8)
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Mp4Upload: halaman embed memuat videojs player.src dengan alamat MP4
     * langsung (https://a<N>.mp4upload.com:183/d/.../video.mp4).
     * TERVERIFIKASI dari VM pada 2 episode berbeda (HTTP 200).
     */
    private suspend fun selesaikanMp4Upload(embed: String, referer: String): List<String> {
        val halaman = HttpKlien.ambilTeks(embed, referer = referer)
        val hasil = LinkedHashSet<String>()
        for (m in Regex("""https?://[a-z0-9.-]*mp4upload\.com[^\s"'<>]+\.mp4(?:\?[^\s"'<>]*)?""").findAll(halaman)) {
            hasil.add(m.value)
        }
        for (mp4 in ekstrakMp4(halaman)) hasil.add(mp4)
        return hasil.toList()
    }

    /**
     * Ok.ru: halaman embed memuat flashvars JSON (ter-encode entitas HTML)
     * berisi alamat HLS master okcdn.ru ("ondemand":"https://vd...m3u8").
     * TERVERIFIKASI dari VM: master playlist HTTP 200, banyak varian.
     * Alamatnya bertanda tangan + terikat IP peminta (srcIp) — karena
     * diambil langsung di HP, IP-nya sudah IP HP.
     */
    private suspend fun selesaikanOkRu(embed: String, referer: String): List<String> {
        val halaman = HttpKlien.ambilTeks(embed, referer = referer)
        val polos = Parser.unescapeEntities(halaman, false)
        val hasil = LinkedHashSet<String>()
        for (m in Regex("""https://[^\s"'<>\\]+\.m3u8(?:\?[^\s"'<>\\]*)?""").findAll(polos)) {
            val url = m.value.trimEnd('.', ',', ')')
            if (url.contains("okcdn.ru")) hasil.add(url)
        }
        for (m3u8 in ekstrakM3u8(polos)) hasil.add(m3u8)
        return hasil.toList()
    }

    private fun tambah(
        peta: MutableMap<String, VideoSumber>,
        url: String,
        server: String,
        labelOpsi: String? = null
    ) {
        if (peta.containsKey(url)) return
        val q = kualitasDari(url, labelOpsi)
        val label = when {
            labelOpsi != null && Regex("""\d{3,4}p""", RegexOption.IGNORE_CASE).containsMatchIn(labelOpsi) ->
                Regex("""(\d{3,4}p)""", RegexOption.IGNORE_CASE).find(labelOpsi)!!.groupValues[1].lowercase()
            labelOpsi != null && labelOpsi.contains("4K", ignoreCase = true) -> "4K"
            url.contains(".m3u8") -> "HLS"
            q > 0 -> "${q}p"
            else -> "SD"
        }
        peta[url] = VideoSumber(label = label, server = server, url = url)
    }

    private fun kualitasDari(url: String, label: String? = null): Int {
        if (label != null) {
            if (label.contains("4K", ignoreCase = true)) return 2160
            Regex("""(\d{3,4})p""").find(label)?.let { return it.groupValues[1].toInt() }
        }
        Regex("""(\d{3,4})p""").find(url)?.let { return it.groupValues[1].toInt() }
        Regex("""\d{3,4}x(\d{3,4})""").find(url)?.let { return it.groupValues[1].toInt() }
        return 0
    }

    private fun namaHost(url: String): String {
        return try {
            java.net.URL(url).host.removePrefix("www.")
        } catch (e: Exception) {
            "Embed"
        }
    }

    /** Ekstrak alamat MP4 langsung dari teks HTML/JS satu halaman. */
    private fun ekstrakMp4(teks: String): List<String> {
        val hasil = LinkedHashSet<String>()
        for (m in Regex("""https?://[^\s"'<>]+\.mp4(?:\?[^\s"'<>]*)?""").findAll(teks)) {
            hasil.add(m.value)
        }
        for (m in Regex(""""file"\s*:\s*"([^"]+)"""").findAll(teks)) {
            val v = m.groupValues[1]
            if (v.contains(".mp4")) hasil.add(v)
        }
        return hasil.toList()
    }

    /** Ekstrak alamat HLS (.m3u8) langsung dari teks HTML/JS satu halaman. */
    private fun ekstrakM3u8(teks: String): List<String> {
        val hasil = LinkedHashSet<String>()
        for (m in Regex("""https?://[^\s"'<>\\]+\.m3u8(?:\?[^\s"'<>\\]*)?""").findAll(teks)) {
            hasil.add(m.value.trimEnd('.', ',', ')'))
        }
        return hasil.toList()
    }
}

package com.animekit.app.sumber

import com.animekit.app.config.AturanKuramanime
import com.animekit.app.config.SumberCfg
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.net.URLEncoder

/**
 * Sumber Kuramanime (pintu utama, prioritas 1 di pintu.json).
 *
 * Beranda/cari/detail: uraikan HTML situs dengan pola longgar berbasis tautan
 * /anime/ dan /episode/ — tahan perubahan tema ringan.
 *
 * Video: halaman episode -> variabel token MIX_* (nama kuncinya dibaca dari
 * konfigurasi, bukan ditulis keras di sini) -> endpoint auth situs -> alamat
 * aliran KuramaDrive -> MP4 langsung untuk ExoPlayer.
 *
 * CATATAN: alur auth ini mengikuti pola ekstensi sumber terbuka (Aniyomi) dan
 * nama kunci dari pintu.json; bentuk persis URL auth + format responsnya BELUM
 * terverifikasi hidup — lihat CATATAN-BANGUN.md.
 */
class KuramanimeSrc(
    private val cfg: SumberCfg,
    private val aturan: AturanKuramanime?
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
        val dok = HttpKlien.ambilDokumen("$baseUrl/anime?search=$q", referer = baseUrl)
        return ekstrakKartu(dok)
    }

    /** Kumpulkan kartu judul dari halaman daftar: tautan /anime/... yang bukan episode. */
    private fun ekstrakKartu(dok: Document): List<Judul> {
        val hasil = LinkedHashMap<String, Judul>()
        for (a in dok.select("a[href]")) {
            val href = a.absUrl("href")
            if (!href.contains("/anime/")) continue
            if (href.contains("/episode/")) continue
            if (hasil.containsKey(href)) continue

            val img: Element? = a.selectFirst("img") ?: a.parent()?.selectFirst("img")
            var poster = img?.absUrl("src").orEmpty()
            if (poster.isBlank()) poster = img?.absUrl("data-src").orEmpty()
            // Kuramanime memakai gambar latar CSS (background-image) pada div
            // di dalam kartu, bukan tag <img> — tanpa ini semua poster kosong.
            if (poster.isBlank()) poster = cariGambarLatar(a).orEmpty()

            var judulTeks = a.attr("title")
            if (judulTeks.isBlank()) judulTeks = img?.attr("alt").orEmpty()
            // Judul bersih dari heading kartu (h5 "Fool Night") sebelum memakai
            // teks tautan utuh ("7.79 WEB-DL SELESAI Fool Night").
            if (judulTeks.isBlank()) judulTeks = a.parent()?.selectFirst("h1,h2,h3,h4,h5,h6")?.text().orEmpty()
            if (judulTeks.isBlank()) judulTeks = a.text()
            if (judulTeks.isBlank()) continue

            val info = a.parent()?.text()?.let { teks ->
                Regex("""Episode\s*\d+""").find(teks)?.value
            }

            val jalur = href.removePrefix(baseUrl).trim('/')
            hasil[href] = Judul(
                id = "kuramanime:$jalur",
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

        var sinopsis = dok.selectFirst("meta[name=description]")?.attr("content")
        if (sinopsis.isNullOrBlank()) {
            sinopsis = dok.select("p")
                .map { it.text() }
                .filter { it.length > 60 }
                .maxByOrNull { it.length }
        }

        val petaEp = LinkedHashMap<String, Episode>()
        for (a in dok.select("a[href]")) {
            val href = a.absUrl("href")
            if (!href.contains("/episode/")) continue
            if (petaEp.containsKey(href)) continue
            val nomor = Regex("""/episode/(\d+)""").find(href)?.groupValues?.get(1)?.toIntOrNull()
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
            judul = judul.copy(poster = poster),
            sinopsis = sinopsis?.ifBlank { null },
            episode = episode
        )
    }

    // ------------------------------------------------------------------ Video

    override suspend fun selesaikanVideo(episode: Episode): List<VideoSumber> {
        val html = HttpKlien.ambilTeks(episode.alamat, referer = baseUrl)
        val terkumpul = LinkedHashMap<String, VideoSumber>()

        // Jalan pintas: MP4 yang sudah tertulis langsung di halaman episode.
        for (url in ekstrakMp4(html)) tambah(terkumpul, url, "KuramaDrive")

        // Jalan utama: token MIX_* -> endpoint auth -> daftar server -> MP4.
        val aturanAktif = aturan
        if (aturanAktif != null) {
            val peta = ekstrakVariabelMix(html)
            val route = peta[aturanAktif.kunciAuth]
            if (!route.isNullOrBlank()) {
                val urlAuth = try {
                    bangunUrlAuth(peta, html, route, aturanAktif)
                } catch (e: Exception) {
                    emptyList()
                }
                for (alamatAuth in urlAuth) {
                    try {
                        val respons = HttpKlien.ambilTeks(alamatAuth, referer = episode.alamat)
                        val urlServer = kumpulkanUrl(respons)
                        for (url in urlServer) {
                            when {
                                url.contains(".mp4") -> tambah(terkumpul, url, "KuramaDrive")
                                didukung(url, aturanAktif) -> {
                                    try {
                                        val halaman = HttpKlien.ambilTeks(url, referer = episode.alamat)
                                        for (mp4 in ekstrakMp4(halaman)) {
                                            tambah(terkumpul, mp4, "KuramaDrive")
                                        }
                                    } catch (e: Exception) {
                                        // Server ini gagal; sumber lain masih dicoba.
                                    }
                                }
                            }
                        }
                        if (terkumpul.isNotEmpty()) break
                    } catch (e: Exception) {
                        // Bentuk URL auth ini gagal; coba bentuk berikutnya.
                    }
                }
            }
        }

        if (terkumpul.isEmpty()) {
            throw IllegalStateException(
                "Tidak ada aliran yang bisa diselesaikan dari halaman episode Kuramanime."
            )
        }
        return terkumpul.values.sortedByDescending { kualitasDari(it.url) }
    }

    private fun tambah(peta: MutableMap<String, VideoSumber>, url: String, server: String) {
        if (peta.containsKey(url)) return
        val q = kualitasDari(url)
        peta[url] = VideoSumber(
            label = if (q > 0) "${q}p" else "SD",
            server = server,
            url = url
        )
    }

    private fun kualitasDari(url: String): Int {
        Regex("""(\d{3,4})p""").find(url)?.let { return it.groupValues[1].toInt() }
        Regex("""\d{3,4}x(\d{3,4})""").find(url)?.let { return it.groupValues[1].toInt() }
        return 0
    }

    private fun didukung(url: String, aturanAktif: AturanKuramanime): Boolean {
        if (url.contains("kuramadrive", ignoreCase = true)) return true
        return aturanAktif.serverDidukung.any { url.contains(it, ignoreCase = true) }
    }

    /** Ambil semua variabel MIX_* dari teks halaman: nama -> nilai. */
    private fun ekstrakVariabelMix(html: String): Map<String, String> {
        val hasil = mutableMapOf<String, String>()
        val pola = Regex("""(MIX_[A-Z0-9_]+)\s*[:=]\s*["']([^"']*)["']""")
        for (m in pola.findAll(html)) {
            val nama = m.groupValues[1]
            if (!hasil.containsKey(nama)) hasil[nama] = m.groupValues[2]
        }
        return hasil
    }

    /**
     * Bentuk kandidat URL auth dari variabel MIX.
     * Nama parameter query diambil dari NILAI variabel kunci di konfigurasi
     * (mis. nilai MIX_AUTH_KEY menjadi nama parameter untuk nilai MIX_AUTH_TOKEN).
     */
    private fun bangunUrlAuth(
        peta: Map<String, String>,
        html: String,
        route: String,
        aturanAktif: AturanKuramanime
    ): List<String> {
        val params = mutableListOf<Pair<String, String>>()

        val namaParamKey = peta[aturanAktif.kunciKey]
        val token = peta[aturanAktif.kunciToken]
        if (!namaParamKey.isNullOrBlank() && !token.isNullOrBlank()) {
            params.add(namaParamKey to token)
        }

        // Token halaman: nama parameternya dari nilai MIX_PAGE_TOKEN_KEY,
        // nilainya dicari dari input/meta/variabel bernama sama di halaman.
        val namaParamToken = peta[aturanAktif.kunciParamToken]
        if (!namaParamToken.isNullOrBlank()) {
            val nilaiToken = cariNilaiTokenHalaman(html, namaParamToken)
            if (!nilaiToken.isNullOrBlank()) params.add(namaParamToken to nilaiToken)
        }

        val query = params.joinToString("&") { (k, v) ->
            "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8")}"
        }
        val prefix = peta[aturanAktif.kunciPrefixAuth].orEmpty()
        val kandidat = listOf(
            "$baseUrl/auth/$prefix$route",
            "$baseUrl/auth/$route"
        ).distinct()
        return kandidat.map { if (query.isBlank()) it else "$it?$query" }
    }

    private fun cariNilaiTokenHalaman(html: String, nama: String): String? {
        val dok = org.jsoup.Jsoup.parse(html)
        dok.selectFirst("input[name=$nama]")?.attr("value")?.let {
            if (it.isNotBlank()) return it
        }
        dok.selectFirst("meta[name=$nama]")?.attr("content")?.let {
            if (it.isNotBlank()) return it
        }
        val pola = Regex("""["']?${Regex.escape(nama)}["']?\s*[:=]\s*["']([^"']+)["']""")
        for (m in pola.findAll(html)) {
            // Lewati definisi variabel MIX_* itu sendiri.
            val mulai = (m.range.first - 4).coerceAtLeast(0)
            if (html.substring(mulai, m.range.first).contains("MIX_")) continue
            return m.groupValues[1]
        }
        return null
    }

    /** Kumpulkan semua string URL dari respons (JSON rekursif, atau regex bila bukan JSON). */
    private fun kumpulkanUrl(respons: String): List<String> {
        val hasil = LinkedHashSet<String>()
        try {
            val terpangkas = respons.trim()
            val akar: Any = if (terpangkas.startsWith("{")) JSONObject(terpangkas)
            else if (terpangkas.startsWith("[")) JSONArray(terpangkas)
            else throw IllegalArgumentException("bukan JSON")
            jalanJson(akar, hasil)
        } catch (e: Exception) {
            for (m in Regex("""https?://[^\s"'<>\\]+""").findAll(respons)) {
                hasil.add(m.value.trimEnd('.', ',', ')'))
            }
        }
        return hasil.toList()
    }

    private fun jalanJson(node: Any?, hasil: MutableSet<String>) {
        when (node) {
            is JSONObject -> {
                val kunci = node.keys()
                while (kunci.hasNext()) jalanJson(node.get(kunci.next()), hasil)
            }
            is JSONArray -> {
                for (i in 0 until node.length()) jalanJson(node.get(i), hasil)
            }
            is String -> {
                if (node.startsWith("http")) hasil.add(node)
            }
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
}

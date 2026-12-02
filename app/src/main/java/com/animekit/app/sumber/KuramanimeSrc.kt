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
            // Judul bersih dari heading kartu (h5 "Fool Night") — dicari dengan
            // naik dari tautan sampai wadah yang memuat TEPAT SATU heading.
            // Bila wadah memuat >1 heading, itu wadah bagian bersama (mis.
            // "Selesai Tayang") — berhenti, jangan pakai heading pertamanya
            // (dulu membuat semua kartu di satu bagian berjudul sama).
            if (judulTeks.isBlank()) judulTeks = judulDariHeadingTerdekat(a).orEmpty()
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
     * Judul dari heading terdekat: naik dari tautan sampai wadah yang memuat
     * TEPAT SATU heading (h1-h6). Wadah dengan >1 heading adalah wadah bagian
     * bersama — kembalikan null supaya pemanggil memakai a.text().
     */
    private fun judulDariHeadingTerdekat(a: Element): String? {
        var wadah = a.parent()
        repeat(4) {
            if (wadah == null) return null
            val kepala = wadah.select("h1,h2,h3,h4,h5,h6")
            if (kepala.size == 1) return kepala.first()?.text()?.ifBlank { null }
            if (kepala.size > 1) return null
            wadah = wadah.parent()
        }
        return null
    }

    /**
     * Cari URL poster di dalam kartu. Poster Kuramanime adalah tautan <a> itu
     * sendiri (tanpa <img>, tanpa image_url) — alamat gambarnya entah di gaya
     * inline tautan/leluhurnya, di atribut data-* apa pun, atau di aturan
     * background pada <style> halaman. Karena atribut pastinya TIDAK berhasil
     * dibaca perkakas browser, pencarian dibuat seluas mungkin secara defensif:
     * url(...) di style tautan + semua anaknya + leluhur sampai 3 tingkat,
     * SEMUA atribut data-* yang nilainya mengandung http atau diawali /,
     * anak langsung wadah kartu, lalu aturan <style> per kelas kartu.
     * Melewati data: URI (piksel placeholder).
     */
    private fun cariGambarLatar(a: Element): String? {
        val polaUrl = Regex("""url\(\s*['"]?([^'")\s]+)['"]?\s*\)""")
        val hasil = ArrayList<String>()

        // 1) Tautan itu sendiri + semua anaknya: style dan semua atribut data-*.
        hasil += urlDariElemen(a, polaUrl)
        for (anak in a.allElements) hasil += urlDariElemen(anak, polaUrl)

        // 2) Leluhur sampai 3 tingkat: atributnya sendiri + anak langsungnya.
        //    Anak langsung hanya dipindai bila leluhur itu wadah kartu
        //    (memuat paling banyak satu heading) — bila leluhur adalah wadah
        //    bagian bersama (>1 heading), anak langsungnya adalah kartu lain
        //    dan posternya bukan milik kartu ini.
        var leluhur = a.parent()
        repeat(3) {
            if (leluhur == null) return@repeat
            hasil += urlDariElemen(leluhur, polaUrl)
            if (leluhur.select("h1,h2,h3,h4,h5,h6").size <= 1) {
                for (anak in leluhur.children()) hasil += urlDariElemen(anak, polaUrl)
            }
            leluhur = leluhur.parent()
        }

        for (url in hasil) {
            val bersih = rapikanUrlGambar(url) ?: continue
            return bersih
        }

        // 3) Aturan background pada <style> halaman, dicocokkan dengan kelas
        //    tautan / leluhurnya (mis. .poster-123 { background-image: ... }).
        val kelas = ArrayList<String>()
        var el: Element? = a
        repeat(4) {
            if (el == null) return@repeat
            kelas += el.classNames()
            el = el.parent()
        }
        val gaya = a.ownerDocument()?.select("style")?.joinToString("\n") { it.data() }.orEmpty()
        for (namaKelas in kelas) {
            if (namaKelas.isBlank()) continue
            val polaAturan = Regex(
                """\.${Regex.escape(namaKelas)}\s*\{[^}]*?url\(\s*['"]?([^'")\s]+)['"]?\s*\)"""
            )
            val cocok = polaAturan.find(gaya) ?: continue
            rapikanUrlGambar(cocok.groupValues[1])?.let { return it }
        }
        return null
    }

    /** Semua URL gambar yang bisa dibaca dari satu elemen: url(...) di style + semua atribut data-*. */
    private fun urlDariElemen(el: Element, polaUrl: Regex): List<String> {
        val hasil = ArrayList<String>()
        val gaya = el.attr("style")
        if (gaya.isNotBlank()) {
            for (m in polaUrl.findAll(gaya)) hasil.add(m.groupValues[1])
        }
        for (attr in el.attributes()) {
            if (!attr.key.startsWith("data-")) continue
            val nilai = attr.value.trim()
            if (nilai.startsWith("http") || nilai.startsWith("/")) hasil.add(nilai)
        }
        return hasil
    }

    /** Jadikan alamat relatif absolut terhadap baseUrl; tolak data: URI dan yang bukan gambar. */
    private fun rapikanUrlGambar(url: String): String? {
        var bersih = url.trim()
        if (bersih.startsWith("data:")) return null
        if (bersih.startsWith("/")) bersih = baseUrl + bersih
        if (!bersih.startsWith("http")) return null
        return bersih
    }

    // ----------------------------------------------------------------- Detail

    override suspend fun detail(judul: Judul): JudulDetail {
        val dok = HttpKlien.ambilDokumen(judul.alamat, referer = baseUrl)

        val posterMeta = dok.selectFirst("meta[property=og:image]")?.attr("content")
        val poster = posterMeta?.ifBlank { null } ?: judul.poster

        // Sinopsis: utamakan teks panjang yang terlihat di halaman (sinopsis
        // asli berbahasa Indonesia, mis. "Bumi di masa depan..."). Meta
        // description situs berisi spam kata kunci SEO ("li xiongmao raised
        // by demons...") — hanya cadangan bila tidak ada paragraf panjang.
        var sinopsis = sinopsisDariTeksTerlihat(dok)
        if (sinopsis.isNullOrBlank()) {
            sinopsis = dok.selectFirst("meta[name=description]")?.attr("content")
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
        if (petaEp.isEmpty()) {
            // Tautan episode tampil di popup sesudah klik "DAFTAR EPISODE" —
            // di HTML mentah kadang hanya ada sebagai data JSON/skrip, bukan
            // <a>. Bangun daftar dari pola alamat yang SUDAH terverifikasi
            // ({alamat}/episode/1..N) hanya bila jumlah episode bisa dibaca.
            val maks = episodeTerakhirDariHalaman(dok, judul)
            if (maks != null) {
                val dasar = judul.alamat.trimEnd('/')
                for (n in 1..maks) {
                    val alamatEp = "$dasar/episode/$n"
                    petaEp[alamatEp] = Episode(nomor = n, judul = "Episode $n", alamat = alamatEp)
                }
            }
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

    /** Paragraf/blok teks terlihat terpanjang (>60 karakter), lewati yang berbau spam kata kunci. */
    private fun sinopsisDariTeksTerlihat(dok: Document): String? {
        val kandidat = ArrayList<String>()
        for (el in dok.select("p")) {
            val teks = el.text().trim()
            if (teks.length > 60) kandidat.add(teks)
        }
        for (el in dok.select("div")) {
            val teks = el.ownText().trim()
            if (teks.length > 60) kandidat.add(teks)
        }
        return kandidat.filter { !tampakSpam(it) }.maxByOrNull { it.length }
    }

    /** Spam kata kunci: kata download/streaming/nonton/unduh berulang dalam satu teks. */
    private fun tampakSpam(teks: String): Boolean {
        val kecil = teks.lowercase()
        var hitung = 0
        for (kata in listOf("download", "streaming", "nonton", "unduh")) {
            hitung += Regex(Regex.escape(kata)).findAll(kecil).count()
        }
        return hitung >= 4
    }

    /**
     * Nomor episode terakhir yang bisa dibaca dari halaman: cari
     * {jalur-judul}/episode/N di HTML mentah (data JSON/skrip popup),
     * lalu "Ep N"/"Episode N" di teks terlihat. Null bila tidak ada.
     */
    private fun episodeTerakhirDariHalaman(dok: Document, judul: Judul): Int? {
        val jalur = judul.alamat.removePrefix(baseUrl).trim('/')
        if (jalur.isNotBlank()) {
            val pola = Regex("${Regex.escape(jalur)}/episode/(\\d+)")
            val maks = pola.findAll(dok.html())
                .mapNotNull { it.groupValues[1].toIntOrNull() }.maxOrNull()
            if (maks != null) return maks
        }
        val polaTeks = Regex("""(?:Ep|Episode)\s*(\d+)""", RegexOption.IGNORE_CASE)
        return polaTeks.findAll(dok.text())
            .mapNotNull { it.groupValues[1].toIntOrNull() }.maxOrNull()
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

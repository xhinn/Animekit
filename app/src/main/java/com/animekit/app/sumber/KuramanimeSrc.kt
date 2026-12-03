package com.animekit.app.sumber

import com.animekit.app.config.AturanKuramanime
import com.animekit.app.config.KonfigurasiPintu
import com.animekit.app.config.SumberCfg
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.net.URLEncoder
import kotlin.random.Random

/**
 * Sumber Kuramanime (pintu utama, prioritas 1 di pintu.json).
 *
 * Beranda/cari/detail: uraikan HTML situs dengan pola dari ekstensi sumber
 * terbuka Aniyomi (Kuramanime.kt) — kartu `div.filter__gallery > a`,
 * poster `div.set-bg` + `data-setbg`, judul `div > h5`, detail
 * `div.anime__details__pic` / `p#synopsisField`, episode dari
 * `a#episodeLists` (data-content berisi HTML daftar).
 *
 * Video: halaman episode -> [data-kps] (nama skrip) -> JS aset
 * `$baseUrl/assets/js/<nama>.js` -> window.process.env (nilai MIX_*) ->
 * GET `$baseUrl/<authPath>` dengan header X-CSRF-TOKEN + X-Fuck-ID
 * ("<MIX_AUTH_KEY>:<MIX_AUTH_TOKEN>") + X-Request-ID acak + X-Request-Index
 * -> hash -> buka halaman episode + param token & server -> baca
 * `video#player > source` (KuramaDrive) atau iframe `div.video-content`
 * -> pengekstrak hostnya (Filemoon, StreamWish/Filelions, StreamTape,
 * VidGuard — port dari aniyomi-extensions). Mega dilewati (dikomentari
 * di referensi). Tiap server dicoba sendiri-sendiri; satu gagal tidak
 * menggagalkan yang lain.
 *
 * Alur lama (MIX_* dibaca dari HTML episode + `$baseUrl/auth/...` tanpa
 * header) adalah DUGAAN yang terbukti salah — itulah kenapa video selalu
 * gagal ("Aliran video tidak bisa diambil") walau daftar dan detail jalan.
 */
class KuramanimeSrc(
    private val cfg: SumberCfg,
    @Suppress("unused") private val aturan: AturanKuramanime?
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

            // Poster: div.set-bg + data-setbg DI DALAM tautan (pola resmi).
            var poster = rapikanUrlGambar(
                a.selectFirst("div.set-bg")?.attr("data-setbg").orEmpty()
            ).orEmpty()
            val img: Element? = a.selectFirst("img") ?: a.parent()?.selectFirst("img")
            if (poster.isBlank()) poster = img?.absUrl("src").orEmpty()
            if (poster.isBlank()) poster = img?.absUrl("data-src").orEmpty()
            if (poster.isBlank()) poster = cariGambarLatar(a).orEmpty()

            // Judul: h5 DI DALAM tautan dulu (div > h5), baru heading terdekat.
            var judulTeks = a.selectFirst("div > h5")?.text().orEmpty()
            if (judulTeks.isBlank()) judulTeks = a.selectFirst("h1,h2,h3,h4,h5,h6")?.text().orEmpty()
            if (judulTeks.isBlank()) judulTeks = a.attr("title")
            if (judulTeks.isBlank()) judulTeks = img?.attr("alt").orEmpty()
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
        if (bersih.startsWith("//")) bersih = "https:$bersih"
        if (bersih.startsWith("/")) bersih = baseUrl + bersih
        if (!bersih.startsWith("http")) return null
        return bersih
    }

    // ----------------------------------------------------------------- Detail

    override suspend fun detail(judul: Judul): JudulDetail {
        val dok = HttpKlien.ambilDokumen(judul.alamat, referer = baseUrl)

        var poster = rapikanUrlGambar(
            dok.selectFirst("div.anime__details__pic")?.attr("data-setbg").orEmpty()
        )
        if (poster == null) poster = dok.selectFirst("meta[property=og:image]")?.attr("content")?.ifBlank { null }
        if (poster == null) poster = judul.poster

        // Sinopsis: p#synopsisField dulu (teks asli berbahasa Indonesia).
        // Meta description situs berisi spam kata kunci SEO — hanya cadangan.
        var sinopsis = dok.selectFirst("p#synopsisField")?.text()?.trim()?.ifBlank { null }
        if (sinopsis.isNullOrBlank()) sinopsis = sinopsisDariTeksTerlihat(dok)
        if (sinopsis.isNullOrBlank()) {
            sinopsis = dok.selectFirst("meta[name=description]")?.attr("content")
        }

        val episode = episodeDariDetail(dok, judul)

        return JudulDetail(
            judul = judul.copy(poster = poster),
            sinopsis = sinopsis?.ifBlank { null },
            episode = episode
        )
    }

    /** Daftar episode: tautan /episode/ langsung, lalu data-content a#episodeLists, lalu pola alamat. */
    private fun episodeDariDetail(dok: Document, judul: Judul): List<Episode> {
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
            // Daftar episode tampil di popup — di HTML mentah ia tersimpan
            // sebagai HTML di dalam atribut data-content a#episodeLists.
            val isi = dok.selectFirst("a#episodeLists")?.attr("data-content").orEmpty()
            if (isi.isNotBlank()) {
                val dokEp = Jsoup.parse(isi, judul.alamat)
                val batas = dokEp.select("a.btn-secondary")
                if (batas.isEmpty()) {
                    // 12 episode atau kurang: semua tautan kecuali batch.
                    for (a in dokEp.select("a")) {
                        val href = a.absUrl("href")
                        if (!href.contains("/episode/")) continue
                        if (href.contains("batch")) continue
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
                } else {
                    // Lebih dari 12 episode: dua batas pertama = awal & akhir.
                    val angka = batas.eachText().take(2)
                        .mapNotNull { it.filter(Char::isDigit).toIntOrNull() }
                    if (angka.size == 2) {
                        val dasar = judul.alamat.trimEnd('/')
                        for (n in angka[1] downTo angka[0]) {
                            val alamatEp = "$dasar/episode/$n"
                            petaEp[alamatEp] = Episode(nomor = n, judul = "Episode $n", alamat = alamatEp)
                        }
                    }
                }
            }
        }
        if (petaEp.isEmpty()) {
            val maks = episodeTerakhirDariHalaman(dok, judul)
            if (maks != null) {
                val dasar = judul.alamat.trimEnd('/')
                for (n in 1..maks) {
                    val alamatEp = "$dasar/episode/$n"
                    petaEp[alamatEp] = Episode(nomor = n, judul = "Episode $n", alamat = alamatEp)
                }
            }
        }
        return petaEp.values.sortedWith(
            compareBy<Episode> { it.nomor == null }.thenBy { it.nomor ?: Int.MAX_VALUE }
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

    /**
     * Selesaikan halaman episode menjadi alamat aliran yang bisa diputar.
     * Alur (ekstensi Aniyomi): [data-kps] -> JS aset -> window.process.env
     * -> GET auth dengan header khusus -> hash -> halaman pemutar ->
     * video#player > source (KuramaDrive).
     */
    override suspend fun selesaikanVideo(episode: Episode): List<VideoSumber> =
        withContext(Dispatchers.IO) {
            selesaikanVideoInternal(episode)
        }

    companion object {
        /** Catatan dianggap segar di bawah umur ini (30 menit, sesuai rancangan v1). */
        private const val UMUR_CATATAN_SEGAR_DETIK = 1800

        /** Lingkup untuk titip ke catatan — tidak pernah menahan pemutaran. */
        private val lingkupSimpan = CoroutineScope(Dispatchers.IO + SupervisorJob())
    }

    /**
     * Rantai diam-diam "satu ketukan langsung putar": catatan repo ->
     * Telegram -> buku catatan -> dapur -> ambil sendiri. Tiap lapisan gagal
     * senyap (batas waktu habis / galat jaringan / jawaban kosong) dan lanjut
     * ke lapisan berikutnya tanpa pesan apa pun ke pengguna. Bila ambil
     * langsung berhasil dan catatan terisi, hasilnya dititipkan ke catatan
     * secara fire-and-forget.
     *
     * Catatan repo dibaca DULU karena Telegram tidak bisa dibaca aplikasi:
     * Telegram sengaja tidak mengirimkan pesan bot itu sendiri lewat
     * getUpdates (terverifikasi 2026-12-03) — jadi tautan yang ditulis
     * workflow/bot ke channel tidak pernah terlihat aplikasi. Telegram
     * tinggal jadi pengumuman + cadangan pesan manusia.
     *
     * Mode uji (ujiTelegramSaja = true): HANYA lapisan catatan yang
     * dijalankan (repo JSON + Telegram). Bila keduanya tidak memberi
     * apa-apa, langsung kembalikan kosong TANPA mencoba buku catatan,
     * dapur, atau ambil langsung — supaya uji benar-benar membuktikan
     * catatan bekerja. Kode cadangan TIDAK dihapus, hanya dilewati
     * selama mode uji.
     */
    suspend fun selesaikanVideoLengkap(episode: Episode): List<VideoSumber> {
        val pintu = KonfigurasiPintu.kini()

        // (a) Catatan repo dulu — berkas JSON di repo, batas 8 detik.
        try {
            val dariRepo = withTimeout(8_000) {
                CatatanRepo.ambil(episode.alamat)
            }
            if (dariRepo.isNotEmpty()) return dariRepo
        } catch (e: TimeoutCancellationException) {
            // Batas waktu habis — lanjut ke Telegram.
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Senyap — lanjut ke Telegram.
        }

        // (b) Telegram — catatan bersama di channel, batas 8 detik.
        val tokenTg = pintu?.telegramToken?.trim()?.takeIf { it.isNotEmpty() }
        val channelTg = pintu?.telegramChannel?.trim()?.takeIf { it.isNotEmpty() }
        if (tokenTg != null && channelTg != null) {
            try {
                val dariTelegram = withTimeout(8_000) {
                    TelegramCatatan.ambil(tokenTg, channelTg, episode.alamat)
                }
                if (dariTelegram.isNotEmpty()) return dariTelegram
            } catch (e: TimeoutCancellationException) {
                // Batas waktu habis — lanjut ke buku catatan (atau kosong bila mode uji).
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Senyap — lanjut ke buku catatan (atau kosong bila mode uji).
            }
        }

        // Mode uji: hanya lapisan catatan (repo + Telegram); keduanya tidak
        // memberi apa-apa -> kosong, tanpa mencoba lapisan lain apa pun.
        if (pintu?.ujiTelegramSaja == true) return emptyList()

        // (c) Buku catatan — cepat, batas 5 detik.
        pintu?.cacheVideo?.trim()?.takeIf { it.isNotEmpty() }?.let { cache ->
            try {
                val dariCatatan = withTimeout(5_000) { ambilDariCatatan(cache, episode.alamat) }
                if (dariCatatan.isNotEmpty()) return dariCatatan
            } catch (e: TimeoutCancellationException) {
                // Batas waktu habis — lanjut ke dapur.
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Senyap — lanjut ke dapur.
            }
        }

        // (d) Dapur — batas 8 detik.
        pintu?.serverVideo?.trim()?.takeIf { it.isNotEmpty() }?.let { dapur ->
            try {
                val dariDapur = withTimeout(8_000) { ambilDariDapur(dapur, episode.alamat) }
                if (dariDapur.isNotEmpty()) return dariDapur
            } catch (e: TimeoutCancellationException) {
                // Batas waktu habis — lanjut ke ambil langsung.
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Senyap — lanjut ke ambil langsung.
            }
        }

        // (e) Ambil langsung seperti sekarang.
        val hasil = selesaikanVideo(episode)

        // (f) Titip ke catatan — fire-and-forget; gagal simpan = diam saja.
        pintu?.cacheVideo?.trim()?.takeIf { it.isNotEmpty() }?.let { cache ->
            lingkupSimpan.launch {
                try {
                    simpanKeCatatan(cache, episode.alamat, hasil)
                } catch (e: Exception) {
                    // Diam saja: catatan hanya bonus, bukan jalan utama.
                }
            }
        }
        return hasil
    }

    /** Baca catatan: GET {cache}/ambil?episode=...; kosong/basi -> daftar kosong. */
    private suspend fun ambilDariCatatan(cache: String, alamatEpisode: String): List<VideoSumber> {
        val alamat = "${cache.trimEnd('/')}/ambil?episode=${URLEncoder.encode(alamatEpisode, "UTF-8")}"
        val json = JSONObject(HttpKlien.ambilTeks(alamat))
        if (!json.optBoolean("ada", false)) return emptyList()
        if (json.optInt("umurDetik", Int.MAX_VALUE) >= UMUR_CATATAN_SEGAR_DETIK) return emptyList()
        val arr = json.optJSONArray("tautan") ?: return emptyList()
        val hasil = ArrayList<VideoSumber>()
        for (i in 0 until arr.length()) {
            val url = arr.optString(i).trim()
            if (url.isBlank()) continue
            val q = kualitasDari(url)
            hasil.add(
                VideoSumber(
                    label = if (q > 0) "${q}p" else "SD",
                    server = "Catatan",
                    url = url
                )
            )
        }
        return hasil.sortedByDescending { kualitasDari(it.url) }
    }

    /** Tanya dapur: GET {dapur}/video?episode=...; kosong -> daftar kosong. */
    private suspend fun ambilDariDapur(dapur: String, alamatEpisode: String): List<VideoSumber> {
        val alamat = "${dapur.trimEnd('/')}/video?episode=${URLEncoder.encode(alamatEpisode, "UTF-8")}"
        val json = JSONObject(HttpKlien.ambilTeks(alamat))
        val arr = json.optJSONArray("servers") ?: return emptyList()
        val hasil = ArrayList<VideoSumber>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val url = o.optString("url").trim()
            if (url.isBlank()) continue
            hasil.add(
                VideoSumber(
                    label = o.optString("label").ifBlank { "SD" },
                    server = o.optString("server").ifBlank { "Dapur" },
                    url = url
                )
            )
        }
        return hasil.sortedByDescending { kualitasDari(it.url) }
    }

    /** Titip hasil ke catatan: POST {cache}/simpan {episode, tautan (maks 10)}. */
    private suspend fun simpanKeCatatan(
        cache: String,
        alamatEpisode: String,
        hasil: List<VideoSumber>
    ) {
        val tautan = hasil.map { it.url }.distinct().take(10)
        if (tautan.isEmpty()) return
        val badan = JSONObject().apply {
            put("episode", alamatEpisode)
            put("tautan", JSONArray(tautan))
        }.toString()
        HttpKlien.ambilTeksPost("${cache.trimEnd('/')}/simpan", badan)
    }

    /** Semua server dicoba satu-satu; satu gagal tidak menggagalkan yang lain. */
    private suspend fun selesaikanVideoInternal(episode: Episode): List<VideoSumber> {
        val terkumpul = LinkedHashMap<String, VideoSumber>()
        try {
            val html = HttpKlien.ambilTeks(episode.alamat, referer = baseUrl)
            // Jalan pintas: MP4 yang sudah tertulis langsung di halaman episode.
            for (url in ekstrakMp4(html)) tambah(terkumpul, url, "KuramaDrive")
            if (terkumpul.isEmpty()) {
                val dok = Jsoup.parse(html, episode.alamat)
                val data = bacaDataSkrip(dok)
                val csrf = csrfDari(dok)
                val server = serverDari(dok)
                if (data != null && csrf != null && server.isNotEmpty()) {
                    val hash = mintaHash(data, csrf, episode.alamat)
                    if (hash != null) {
                        for ((idServer, namaServer) in server) {
                            try {
                                val alamatPemutar = alamatPemutar(episode.alamat, data, hash, idServer)
                                    ?: continue
                                var sumber = sumberDariPemutar(alamatPemutar, episode.alamat, idServer, namaServer)
                                if (sumber.isEmpty()) {
                                    // Muat pertama situsnya kadang galat (terbukti di
                                    // peramban: jalan sesudah dimuat ulang sekali) —
                                    // coba sekali lagi sebelum menyerah di server ini.
                                    sumber = sumberDariPemutar(alamatPemutar, episode.alamat, idServer, namaServer)
                                }
                                for (sumberSatu in sumber) {
                                    tambah(terkumpul, sumberSatu.url, sumberSatu.server, sumberSatu.label, sumberSatu.header)
                                }
                            } catch (e: Exception) {
                                // Server ini gagal — lanjut ke server berikutnya.
                            }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            // Jatuh ke pemeriksaan kosong di bawah — UI menampilkan pesan gagal.
        }
        if (terkumpul.isEmpty()) {
            throw IllegalStateException(
                "Tidak ada aliran yang bisa diselesaikan dari halaman episode Kuramanime."
            )
        }
        return terkumpul.values.sortedByDescending { kualitasDari(it.url) }
    }

    /** Data dari JS aset: jalur auth + token + nama parameter query. */
    private data class DataSkrip(
        val authPath: String,
        val tokenId: String,
        val tokenParam: String,
        val serverParam: String
    )

    /** Baca nilai MIX_* dari JS aset yang dirujuk [data-kps] di halaman episode. */
    private suspend fun bacaDataSkrip(dok: Document): DataSkrip? {
        val nama = dok.selectFirst("[data-kps]")?.attr("data-kps")?.trim().orEmpty()
        if (nama.isBlank()) return null
        val js = try {
            HttpKlien.ambilTeks("$baseUrl/assets/js/$nama.js", referer = baseUrl)
        } catch (e: Exception) {
            return null
        }
        val cocok = Regex("""window\.process\s*=\s*\{[\s\S]*?env:\s*\{([\s\S]*?)\}[\s\S]*?\}""").find(js)
            ?: return null
        val nilai = mutableMapOf<String, String>()
        for (m in Regex("""(\w+):\s*['"]([^'"]+)['"]""").findAll(cocok.groupValues[1])) {
            nilai[m.groupValues[1]] = m.groupValues[2]
        }
        val prefix = nilai["MIX_PREFIX_AUTH_ROUTE_PARAM"].orEmpty()
        val suffix = nilai["MIX_AUTH_ROUTE_PARAM"].orEmpty()
        val kunci = nilai["MIX_AUTH_KEY"].orEmpty()
        val token = nilai["MIX_AUTH_TOKEN"].orEmpty()
        val paramToken = nilai["MIX_PAGE_TOKEN_KEY"].orEmpty()
        val paramServer = nilai["MIX_STREAM_SERVER_KEY"].orEmpty()
        if (suffix.isBlank() || kunci.isBlank() || token.isBlank() ||
            paramToken.isBlank() || paramServer.isBlank()
        ) return null
        return DataSkrip(
            authPath = prefix + suffix,
            tokenId = "$kunci:$token",
            tokenParam = paramToken,
            serverParam = paramServer
        )
    }

    /** Token CSRF dari meta csrf-token (atribut csrf-token, cadangan content). */
    private fun csrfDari(dok: Document): String? {
        val meta = dok.selectFirst("meta[name=csrf-token]") ?: return null
        val nilai = meta.attr("csrf-token").ifBlank { meta.attr("content") }
        return nilai.ifBlank { null }
    }

    /** Server pemutar dari select#changeServer — yang punya pengekstrak. */
    private fun serverDari(dok: Document): List<Pair<String, String>> {
        val didukung = setOf(
            "kuramadrive", "kuramadrive-v2",
            "filemoon", "filelions", "streamwish", "streamtape", "vidguard"
        )
        return dok.select("select#changeServer > option").mapNotNull { opt ->
            val idServer = opt.attr("value").trim()
            if (idServer !in didukung) return@mapNotNull null
            val nama = opt.text().substringBefore(" (").trim().ifBlank { idServer }
            idServer to nama
        }
    }

    /** Minta hash auth: GET $baseUrl/<authPath> dengan header khusus situs. */
    private suspend fun mintaHash(data: DataSkrip, csrf: String, alamatEpisode: String): String? {
        val header = mapOf(
            "Referer" to alamatEpisode,
            "X-Requested-With" to "XMLHttpRequest",
            "X-CSRF-TOKEN" to csrf,
            "X-Fuck-ID" to data.tokenId,
            "X-Request-ID" to acak(8),
            "X-Request-Index" to "0"
        )
        return try {
            HttpKlien.ambilTeks("$baseUrl/${data.authPath}", header = header)
                .trim().trim('"').ifBlank { null }
        } catch (e: Exception) {
            null
        }
    }

    /** Alamat halaman pemutar: URL episode + param token & server. */
    private fun alamatPemutar(
        alamatEpisode: String,
        data: DataSkrip,
        hash: String,
        server: String
    ): String? {
        return alamatEpisode.toHttpUrlOrNull()?.newBuilder()
            ?.addQueryParameter(data.tokenParam, hash)
            ?.addQueryParameter(data.serverParam, server)
            ?.build()?.toString()
    }

    /** Baca video dari halaman pemutar: KuramaDrive langsung, host lain lewat pengekstrak. */
    private suspend fun sumberDariPemutar(
        alamatPemutar: String,
        alamatEpisode: String,
        idServer: String,
        namaServer: String
    ): List<VideoSumber> {
        val halaman = try {
            HttpKlien.ambilTeks(
                alamatPemutar,
                referer = alamatEpisode,
                header = mapOf("X-Requested-With" to "XMLHttpRequest")
            )
        } catch (e: Exception) {
            return emptyList()
        }
        val dok = Jsoup.parse(halaman, alamatPemutar)
        if (idServer == "kuramadrive" || idServer == "kuramadrive-v2") {
            val hasil = ArrayList<VideoSumber>()
            for (sumber in dok.select("video#player > source")) {
                val src = sumber.absUrl("src").ifBlank { sumber.attr("src") }
                if (src.isBlank()) continue
                val ukuran = sumber.attr("size")
                    .ifBlank { kualitasDari(src).takeIf { it > 0 }?.toString().orEmpty() }
                val label = if (ukuran.isBlank()) namaServer else "$ukuran" + "p - $namaServer"
                hasil.add(VideoSumber(label = label, server = namaServer, url = src))
            }
            return hasil
        }
        // Host lain: ambil iframe `div.video-content` lalu jalankan pengekstraknya.
        val iframe = dok.selectFirst("div.video-content iframe")?.absUrl("src")
            ?.ifBlank { null } ?: return emptyList()
        return try {
            when (idServer) {
                "filemoon" -> EkstraktorFilemoon.videosFromUrl(iframe, referer = alamatPemutar)
                "filelions", "streamwish" -> Ekstraktor.streamWish(iframe, referer = alamatPemutar)
                "streamtape" -> Ekstraktor.streamTape(iframe, referer = alamatPemutar)
                "vidguard" -> Ekstraktor.vidGuard(iframe, referer = alamatPemutar)
                else -> emptyList()
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    /** String acak [a-z0-9] untuk header X-Request-ID. */
    private fun acak(panjang: Int = 8): String {
        val huruf = ('a'..'z') + ('0'..'9')
        return (1..panjang).map { huruf[Random.nextInt(huruf.size)] }.joinToString("")
    }

    private fun tambah(peta: MutableMap<String, VideoSumber>, url: String, server: String) {
        tambah(peta, url, server, null, emptyMap())
    }

    private fun tambah(
        peta: MutableMap<String, VideoSumber>,
        url: String,
        server: String,
        label: String?,
        header: Map<String, String> = emptyMap()
    ) {
        if (peta.containsKey(url)) return
        val q = kualitasDari(url)
        peta[url] = VideoSumber(
            label = label ?: if (q > 0) "${q}p" else "SD",
            server = server,
            url = url,
            header = header
        )
    }

    private fun kualitasDari(url: String): Int {
        Regex("""(\d{3,4})p""").find(url)?.let { return it.groupValues[1].toInt() }
        Regex("""\d{3,4}x(\d{3,4})""").find(url)?.let { return it.groupValues[1].toInt() }
        return 0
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

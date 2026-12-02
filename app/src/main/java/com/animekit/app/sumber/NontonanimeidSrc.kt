package com.animekit.app.sumber

import android.util.Base64
import com.animekit.app.config.SumberCfg
import org.json.JSONObject
import org.jsoup.nodes.Document
import java.net.URLEncoder

/**
 * Sumber NontonAnimeID (anime + donghua, prioritas di pintu.json).
 *
 * Situs: Blogger (bukan WordPress). TIDAK ADA jalur /anime-list/,
 * /daftar-anime/, atau /list/ — semuanya HTTP 404 (halaman 404-nya sendiri
 * 279 KB, situs tetap merespons). Daftar + cari + beranda semuanya lewat
 * feed JSON Blogger, bukan HTML:
 * - Beranda/daftar: {baseUrl}/feeds/posts/summary?alt=json&max-results=N
 *   (urut terbaru dulu; start-index= untuk halaman berikutnya).
 * - Cari: {baseUrl}/feeds/posts/summary?q=<kata>&alt=json — TERVERIFIKASI
 *   ("one piece" -> 1 hasil, "One Piece"). /search?q= di HTML juga 200,
 *   tapi itu halaman JS, bukan data.
 *
 * JUMLAH JUDUL TERVERIFIKASI dari VM 2026-12-02 23:3x WITA:
 * feed openSearch$totalResults = 72 postingan = 72 judul (satu postingan
 * per judul, diperbarui tiap episode baru). Rincian label: 44 Donghua,
 * 27 Anime, 1 tanpa label Donghua/Anime (Solo Leveling Season 2).
 *
 * Porsi sub (dihitung dari label tab server di isi 72 postingan):
 * - Ada tab SUB INDO: 65/72 judul (47 hanya Indo, 18 Indo + Inggris).
 * - Hanya SUB ENG (tanpa Indo): 6/72 — I'm Dating a Dark Summoner,
 *   Click Me All Over, My Girlfriend's Friend, The Iceblade Sorcerer
 *   Shall Rule the World 2, Tetsuryou! Meet with Tetsudou Musume, dan
 *   Solo Leveling Season 2. Jadi sub Indo MASIH mayoritas; yang murni
 *   English Sub hanya segelintir judul anime musim ini.
 * - 1 judul tanpa tab server (Renegade Immortal Movie).
 * Catatan: label "Sub" di feed (65/72) hanya berarti "bersubtitle",
 * bukan bukti sub Indo — yang dihitung di atas adalah label tab server
 * ("SUB INDO" / "SUB ENG"), bukan label feed.
 *
 * Detail: SATU halaman per judul, mis. /2026/10/spiritual-realm-walker.html
 * (tautan "alternate" di feed). TIDAK ADA halaman per episode — daftar
 * episode ada DI halaman judul itu sendiri sebagai tombol:
 *   <div class="DagPlayOpt" data-embed="<url>" data-id="Server-1">
 *     <span>15</span>
 *   </div>
 * di dalam <ul class="serverEpisode" id="Server 1"> (dan "Server 2" bila
 * ada). Karena itu Episode.alamat = alamat judul + "#ep-<nomor>"; 
 * selesaikanVideo() mengambil ulang halaman judul dan memilih data-embed
 * yang nomor span-nya cocok. Sinopsis berbahasa Indonesia di halaman
 * judul ("Sinopsis: ..." + "Status: Ongoing", "Total Episode: 26",
 * "Rating: 8.8"). Poster: media$thumbnail feed (s72-c -> s1600) atau
 * meta og:image di halaman judul.
 *
 * Video — TERVERIFIKASI ujung-ke-ujung dari VM (contoh: Spiritual Realm
 * Walker, 2026-12-02):
 * - Sebagian besar data-embed adalah alamat LANGSUNG yang bisa diputar
 *   ExoPlayer: Rumble CDN hugh.cdn.rumble.cloud — .mp4 langsung
 *   (HTTP 206 video/mp4, terverifikasi) dan .m3u8 HLS
 *   (HTTP 200 application/vnd.apple.mpegurl, playlist VOD valid,
 *   terverifikasi). Cermin 1a-1791.com dan s3.animeverse.id juga .mp4
 *   langsung (pola sama, BELUM TERVERIFIKASI satu-satu).
 * - Dailymotion: geo.dailymotion.com/player/x1h6z6.html?video=<id> —
 *   halaman embed HTML, BUKAN aliran langsung; dikembalikan sebagai
 *   entri "Embed" (butuh WebView/resolver, BELUM TERVERIFIKASI).
 * - urlmp41.blogspot.com/p/embedz.html?data=<base64> — pembungkus;
 *   data-nya JSON {"video":"<id Dailymotion>","color":"#e50914"}.
 *   Kelas ini mendekode id-nya dan membangun URL pemutar Dailymotion
 *   yang sama seperti embed langsung di situs ini — BELUM TERVERIFIKASI
 *   (pola id-nya cocok, pemutar x1h6z6 diambil dari contoh embed
 *   langsung situs yang sama).
 * - Sisa (drakorku.pro/embed, gogoanime proxy, my.1anime.site,
 *   animetrilogy archive.org, blogger video.g, urlmp41 woe.html):
 *   dikembalikan apa adanya sebagai "Embed", BELUM TERVERIFIKASI.
 */
class NontonanimeidSrc(
    private val cfg: SumberCfg
) : Sumber {

    override val id: String = cfg.id
    override val nama: String = cfg.nama
    override val baseUrl: String = cfg.baseUrl

    // ------------------------------------------------------- Beranda dan cari

    override suspend fun beranda(): List<Judul> {
        val json = HttpKlien.ambilTeks(
            "$baseUrl/feeds/posts/summary?alt=json&max-results=50",
            referer = baseUrl
        )
        return ekstrakDariFeed(json)
    }

    override suspend fun cari(kata: String): List<Judul> {
        val q = URLEncoder.encode(kata, "UTF-8")
        val json = HttpKlien.ambilTeks(
            "$baseUrl/feeds/posts/summary?q=$q&alt=json&max-results=50",
            referer = baseUrl
        )
        return ekstrakDariFeed(json)
    }

    /**
     * Uraikan feed JSON Blogger: tiap entri = satu judul. Tautan "alternate"
     * adalah alamat halaman judul; media$thumbnail adalah poster kecil
     * (s72-c) yang dinaikkan ke s1600; label membawa "Ep N", status
     * (Ongoing/Completed), dan tipe (Donghua/Anime).
     */
    private fun ekstrakDariFeed(json: String): List<Judul> {
        val hasil = LinkedHashMap<String, Judul>()
        val umpan = JSONObject(json).optJSONObject("feed") ?: return emptyList()
        val entri = umpan.optJSONArray("entry") ?: return emptyList()
        for (i in 0 until entri.length()) {
            val e = entri.optJSONObject(i) ?: continue
            val judulTeks = e.optJSONObject("title")?.optString("\$t").orEmpty().trim()
            if (judulTeks.isBlank()) continue

            var alamat = ""
            val tautan = e.optJSONArray("link")
            if (tautan != null) {
                for (j in 0 until tautan.length()) {
                    val l = tautan.optJSONObject(j) ?: continue
                    if (l.optString("rel") == "alternate") {
                        alamat = l.optString("href")
                        break
                    }
                }
            }
            if (alamat.isBlank() || hasil.containsKey(alamat)) continue

            var poster = e.optJSONObject("media\$thumbnail")?.optString("url").orEmpty()
            if (poster.contains("/s72-c/")) poster = poster.replace("/s72-c/", "/s1600/")
            if (poster.isBlank()) poster = ""

            val label = ArrayList<String>()
            val kategori = e.optJSONArray("category")
            if (kategori != null) {
                for (j in 0 until kategori.length()) {
                    kategori.optJSONObject(j)?.optString("term")?.let { label.add(it) }
                }
            }
            val info = listOfNotNull(
                label.firstOrNull { it.startsWith("Ep ", ignoreCase = true) },
                label.firstOrNull { it == "Ongoing" || it == "Completed" },
                label.firstOrNull { it == "Donghua" || it == "Anime" }
            ).joinToString(" • ").ifBlank { null }

            val slug = alamat.removePrefix(baseUrl).trim('/').ifBlank { alamat }
            hasil[alamat] = Judul(
                id = "${cfg.id}:$slug",
                judul = judulTeks,
                poster = poster.ifBlank { null },
                alamat = alamat,
                info = info
            )
        }
        return hasil.values.toList()
    }

    // ----------------------------------------------------------------- Detail

    override suspend fun detail(judul: Judul): JudulDetail {
        val dok = HttpKlien.ambilDokumen(judul.alamat, referer = baseUrl)

        val posterMeta = dok.selectFirst("meta[property=og:image]")?.attr("content")
        val poster = posterMeta?.ifBlank { null } ?: judul.poster

        // Sinopsis Bahasa Indonesia di teks halaman ("Sinopsis: ..." sampai
        // blok berikutnya). Meta description situs hanya berisi tagline
        // berbahasa Inggris — bukan sinopsis, jadi tidak dipakai.
        val sinopsis = sinopsisDariTeks(dok)

        // Status + rating dibaca longgar dari teks halaman; boleh kosong.
        val teks = dok.text()
        val status = Regex("""Status:\s*(Ongoing|Completed)""", RegexOption.IGNORE_CASE)
            .find(teks)?.groupValues?.get(1)
        val rating = Regex("""Rating:\s*([0-9]+(?:\.[0-9]+)?)""")
            .find(teks)?.groupValues?.get(1)

        val petaEp = LinkedHashMap<Int, Episode>()
        for (tombol in dok.select(".DagPlayOpt[data-embed]")) {
            val nomor = tombol.selectFirst("span")?.text()?.trim()?.toIntOrNull()
                ?: Regex("""\d+""").find(tombol.text())?.value?.toIntOrNull()
                ?: continue
            if (petaEp.containsKey(nomor)) continue
            // TIDAK ADA halaman per episode: alamat episode = alamat judul
            // + penanda nomor; selesaikanVideo() memakainya untuk memilih
            // data-embed yang cocok dari halaman judul yang sama.
            petaEp[nomor] = Episode(
                nomor = nomor,
                judul = "Episode $nomor",
                alamat = "${judul.alamat}#ep-$nomor"
            )
        }
        val episode = petaEp.values.sortedBy { it.nomor }

        val infoBaru = listOfNotNull(
            status,
            rating?.let { "Rating $it" },
            if (episode.isNotEmpty()) "Ep ${episode.last().nomor}" else null
        ).joinToString(" • ").ifBlank { null }

        return JudulDetail(
            judul = judul.copy(poster = poster, info = infoBaru ?: judul.info),
            sinopsis = sinopsis,
            episode = episode
        )
    }

    /** Ambil teks sesudah "Sinopsis:" sampai blok info berikutnya (maks 2000 karakter). */
    private fun sinopsisDariTeks(dok: Document): String? {
        val teks = dok.text()
        val awal = teks.indexOf("Sinopsis:")
        if (awal < 0) return null
        var isi = teks.substring(awal + "Sinopsis:".length).trim()
        // Potong di penanda blok berikutnya bila ada.
        val batas = listOf("Judul Alternatif:", "Genre:", "Status:", "Total Episode:")
            .mapNotNull { penanda ->
                val i = isi.indexOf(penanda).takeIf { it >= 0 }
                i
            }.minOrNull()
        if (batas != null) isi = isi.substring(0, batas).trim()
        if (isi.length > 2000) isi = isi.substring(0, 2000).trim()
        return isi.ifBlank { null }
    }

    // ------------------------------------------------------------------ Video

    override suspend fun selesaikanVideo(episode: Episode): List<VideoSumber> {
        val nomor = Regex("""#ep-(\d+)""").find(episode.alamat)?.groupValues?.get(1)?.toIntOrNull()
            ?: episode.nomor
            ?: throw IllegalStateException(
                "Alamat episode NontonAnimeID tidak membawa nomor episode: ${episode.alamat}"
            )
        val dasar = episode.alamat.substringBefore("#ep-")
        val dok = HttpKlien.ambilDokumen(dasar, referer = baseUrl)

        val terkumpul = LinkedHashMap<String, VideoSumber>()
        for (tombol in dok.select(".DagPlayOpt[data-embed]")) {
            val n = tombol.selectFirst("span")?.text()?.trim()?.toIntOrNull()
                ?: Regex("""\d+""").find(tombol.text())?.value?.toIntOrNull()
                ?: continue
            if (n != nomor) continue
            val mentah = tombol.attr("data-embed").trim()
                .replace("&amp;", "&")
            if (mentah.isBlank()) continue
            val server = tombol.attr("data-id").ifBlank { "Server" }
                .removePrefix("Server-").let { "Server $it" }
            for (video in uraikanEmbed(mentah, server)) {
                if (!terkumpul.containsKey(video.url)) terkumpul[video.url] = video
            }
        }

        if (terkumpul.isEmpty()) {
            throw IllegalStateException(
                "Tidak ada aliran yang bisa diselesaikan dari halaman judul NontonAnimeID " +
                    "untuk episode $nomor."
            )
        }
        // Aliran langsung dulu (HLS/MP4), embed terakhir.
        return terkumpul.values.sortedWith(
            compareByDescending<VideoSumber> { it.label == "HLS" || it.label == "MP4" }
                .thenBy { it.label == "Embed" }
        )
    }

    /**
     * Uraikan satu nilai data-embed menjadi entri video.
     * - .m3u8 / .mp4 langsung (Rumble CDN + cermin): HLS/MP4, TERVERIFIKASI
     *   untuk hugh.cdn.rumble.cloud; cermin lain BELUM TERVERIFIKASI satu-satu.
     * - Dailymotion embed: "Embed" (halaman HTML, bukan aliran).
     * - embedz blogspot: dekode base64 -> id Dailymotion -> URL pemutar yang
     *   sama seperti embed langsung situs ini (BELUM TERVERIFIKASI).
     * - Lainnya: dikembalikan apa adanya sebagai "Embed".
     */
    private fun uraikanEmbed(mentah: String, server: String): List<VideoSumber> {
        val hasil = ArrayList<VideoSumber>()
        val url = mentah.trim()
        when {
            url.contains(".m3u8") -> hasil.add(
                VideoSumber(label = "HLS", server = serverNamaHost(url, server), url = url)
            )
            url.contains(".mp4") -> hasil.add(
                VideoSumber(label = "MP4", server = serverNamaHost(url, server), url = url)
            )
            url.contains("dailymotion.com", ignoreCase = true) -> hasil.add(
                VideoSumber(label = "Embed", server = "Dailymotion", url = url)
            )
            url.contains("embedz.html", ignoreCase = true) -> {
                // BELUM TERVERIFIKASI: data=<base64 {"video":"<id>","color":...}>
                // -> bangun URL pemutar Dailymotion seperti embed langsung.
                val idVideo = idDariEmbedz(url)
                if (idVideo != null) {
                    hasil.add(
                        VideoSumber(
                            label = "Embed",
                            server = "Dailymotion",
                            url = "https://geo.dailymotion.com/player/x1h6z6.html?video=$idVideo"
                        )
                    )
                } else {
                    hasil.add(VideoSumber(label = "Embed", server = server, url = url))
                }
            }
            else -> hasil.add(VideoSumber(label = "Embed", server = server, url = url))
        }
        return hasil
    }

    /** Nama server dari host alamat langsung (Rumble/cermin), kalau tidak ya nama tab server. */
    private fun serverNamaHost(url: String, server: String): String {
        return when {
            url.contains("rumble.cloud", ignoreCase = true) -> "Rumble"
            url.contains("1a-1791.com", ignoreCase = true) -> "Rumble"
            url.contains("animeverse.id", ignoreCase = true) -> "AnimeVerse"
            else -> server
        }
    }

    /** Dekode parameter data= pada embedz blogspot menjadi id video Dailymotion. */
    private fun idDariEmbedz(url: String): String? {
        return try {
            val terkode = Regex("""[?&]data=([^&]+)""").find(url)?.groupValues?.get(1)
                ?: return null
            val json = String(
                Base64.decode(
                    java.net.URLDecoder.decode(terkode, "UTF-8"),
                    Base64.DEFAULT
                ),
                Charsets.UTF_8
            )
            JSONObject(json).optString("video").ifBlank { null }
        } catch (e: Exception) {
            null
        }
    }
}

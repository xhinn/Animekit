package com.animekit.app.pemutar

/** Satu baris subtitle WebVTT. */
data class CueSub(val mulaiMs: Long, val selesaiMs: Long, val teks: String)

/**
 * Parser WebVTT sendiri untuk overlay subtitle.
 *
 * Akar bug 1.0.0: MediaItem.SubtitleConfiguration hanya digabungkan
 * DefaultMediaSourceFactory; HlsMediaSource langsung mengabaikannya,
 * jadi panel tercentang Indonesia tapi sub tidak pernah tampil.
 * Overlay ini menggambar cue mengikuti posisi pemutar (pola Anidesu),
 * jadi tampilnya tidak bergantung renderer teks Media3/PlayerView.
 */
object Subtitel {
    private val polaWaktu = Regex(
        """(?:(\d+):)?(\d{1,2}):(\d{2})[.,](\d{3})\s*-->\s*(?:(\d+):)?(\d{1,2}):(\d{2})[.,](\d{3})""")

    private fun ms(jam: String?, menit: String, detik: String, mili: String): Long =
        ((jam?.toLongOrNull() ?: 0) * 3600 + menit.toLong() * 60 + detik.toLong()) * 1000 +
            mili.toLong()

    fun parse(vtt: String): List<CueSub> {
        val hasil = mutableListOf<CueSub>()
        val baris = vtt.replace("\r\n", "\n").split("\n")
        var i = 0
        while (i < baris.size) {
            val m = polaWaktu.find(baris[i].trim())
            if (m == null) { i++; continue }
            val g = m.groupValues
            val mulai = ms(g[1].ifEmpty { null }, g[2], g[3], g[4])
            val selesai = ms(g[5].ifEmpty { null }, g[6], g[7], g[8])
            val teks = StringBuilder()
            i++
            while (i < baris.size && baris[i].isNotBlank()) {
                if (teks.isNotEmpty()) teks.append("\n")
                teks.append(baris[i].trim())
                i++
            }
            val bersih = teks.toString()
                .replace(Regex("<[^>]+>"), "")
                .replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
                .replace("&quot;", "\"").replace("&#39;", "'")
                .trim()
            if (bersih.isNotEmpty() && selesai > mulai) hasil += CueSub(mulai, selesai, bersih)
        }
        return hasil
    }

    fun cuePada(cues: List<CueSub>, posisiMs: Long): CueSub? =
        cues.firstOrNull { posisiMs in it.mulaiMs until it.selesaiMs }

    /**
     * Server memberi URL sub http://<host>.altare.global:<port nonstandar>/...
     * (audit 2026-12-23: 100% trek sampel begitu). Di HP jalur itu rapuh
     * (cleartext + port nonstandar bisa ditolak jaringan), padahal pintu
     * https resmi server yang sama melayani path+query persis sama
     * (terbukti byte-identik 18.378, 252 cue). Selalu pakai pintu https.
     */
    fun normalisasiUrl(url: String): String {
        val m = Regex("""^https?://[^/]*\.altare\.global(?::\d+)?(/.*)$""")
            .find(url.trim()) ?: return url.trim()
        return "https://animekit.go.altare.global" + m.groupValues[1]
    }

    /** URL berkas sub asli di dalam parameter u= URL sub-terjemah. */
    fun sumberDalam(url: String): String? {
        val q = url.substringAfter('?', "")
        if (q.isEmpty()) return null
        for (pasang in q.split('&')) {
            if (pasang.startsWith("u=")) return runCatching {
                java.net.URLDecoder.decode(pasang.substring(2), "UTF-8")
            }.getOrNull()
        }
        return null
    }

    /**
     * Akar sub kosong 2026-12-23: trek Indonesia server diterjemahkan
     * dari berkas .jpeg samaran STRM.CX; server gagal mengambilnya
     * (502, direct 403) sehingga overlay kosong walau video jalan
     * (8 dari 10 judul sampel). Bila trek lain satu paket punya berkas
     * .vtt asli, minta server menerjemahkan berkas itu ke Indonesia
     * (cue/waktu tetap persis; terbukti trek Portugis -> 234 cue
     * Indonesia). Null bila trek ini bukan .vtt asli.
     */
    fun urlTerjemahId(urlTrek: String): String? {
        val asli = sumberDalam(urlTrek) ?: urlTrek
        val jalur = asli.substringBefore('?').lowercase()
        if (!jalur.endsWith(".vtt")) return null
        if (urlTrek.contains("tl=id")) return normalisasiUrl(urlTrek)
        return "https://animekit.go.altare.global/api/sub-terjemah?u=" +
            java.net.URLEncoder.encode(asli, "UTF-8") + "&tl=id&sl=auto"
    }
}

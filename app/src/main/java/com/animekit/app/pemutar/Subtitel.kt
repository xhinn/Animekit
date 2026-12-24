package com.animekit.app.pemutar

import com.animekit.app.data.Katalog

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
     * Urai berkas sub apa pun dari gudang langsung: VTT, SRT, atau
     * ASS tersamar .jpeg (STRM.CX). Server gagal mengambil .jpeg
     * itu (502, Origin wajib), HP bisa mengambilnya langsung
     * dengan Origin; cue/waktu tidak diubah.
     */
    fun parseSemua(isi: String): List<CueSub> {
        if (isi.contains("[Script Info]") || isi.contains("Dialogue:")) {
            val hasil = mutableListOf<CueSub>()
            var format: List<String>? = null
            for (baris in isi.lines()) {
                when {
                    baris.startsWith("Format:", true) ->
                        format = baris.substring(7).split(",")
                            .map { it.trim().lowercase() }
                    baris.startsWith("Dialogue:", true) && format != null -> {
                        val f = format!!
                        val potong = mutableListOf<String>()
                        var sisa = baris.substring(9)
                        for (i in 0 until f.size - 1) {
                            val koma = sisa.indexOf(',')
                            if (koma < 0) break
                            potong += sisa.substring(0, koma)
                            sisa = sisa.substring(koma + 1)
                        }
                        potong += sisa
                        fun ambil(nama: String) =
                            potong.getOrNull(f.indexOf(nama)) ?: ""
                        fun waktu(t: String): Long? {
                            val m = Regex("""(\d+):(\d{2}):(\d{2})[.,](\d{1,3})""")
                                .find(t.trim()) ?: return null
                            val g = m.groupValues
                            return ((g[1].toLong() * 3600 + g[2].toLong() * 60 +
                                g[3].toLong()) * 1000 +
                                g[4].padEnd(3, '0').toLong())
                        }
                        val mulai = waktu(ambil("start"))
                        val selesai = waktu(ambil("end"))
                        val teks = ambil("text")
                            .replace(Regex("""\{[^}]*\}"""), "")
                            .replace("\\N", "\n", true)
                            .replace("\\h", " ", true).trim()
                        if (mulai != null && selesai != null &&
                            selesai > mulai && teks.isNotEmpty())
                            hasil += CueSub(mulai, selesai, teks)
                    }
                }
            }
            if (hasil.isNotEmpty()) return hasil.sortedBy { it.mulaiMs }
        }
        return parse(isi)
    }

    /**
     * Server memberi URL sub http://<host>.altare.global:<port nonstandar>/...
     * (audit 2026-12-23: 100% trek sampel begitu) atau
     * https://<domain sendiri>/api/sub-terjemah?... dari Go
     * (basisServer Go tidak membawa jalur bayangan). Di HP jalur
     * port nonstandar rapuh (cleartext + port bisa ditolak
     * jaringan) dan /api/sub-terjemah akar adalah pintu Node,
     * bukan Go. Normalisasi ke basis Go aktif:
     * {basisAktif}/sub-terjemah?... supaya sub-terjemah selalu
     * dilayani Go lewat domain yang terbukti sehat (utama atau
     * cadangan), bukan hardcode domain lama. Path altare lain
     * di luar sub-terjemah tetap pintu https domain cadangan.
     * URL penyedia lain tidak disentuh.
     */
    fun normalisasiUrl(url: String,
                       basis: String = Katalog.basisAktifAtauUtama()): String {
        val bersih = url.trim()
        // Host 127.0.0.1/localhost: Go di belakang tunnel menulis
        // alamat internalnya sendiri (terbukti 2026-12-24); di HP
        // alamat itu mati, wajib dipindah ke basis Go aktif.
        val m = Regex(
            """^https?://(?:[^/]*\.altare\.global|api\.animekit\.my\.id|127\.0\.0\.1|localhost)(?::\d+)?(/.*)$""")
            .find(bersih) ?: return bersih
        val jalur = m.groupValues[1]
        // Host lokal di luar sub-terjemah bukan alamat Go:
        // jangan dipindah (mis. server lokal uji unduhan).
        val hostLokal = bersih.contains("://127.0.0.1") ||
            bersih.contains("://localhost")
        if (hostLokal && !jalur.startsWith("/api/sub-terjemah") &&
            !jalur.startsWith("/sub-terjemah")) return bersih
        return when {
            jalur.startsWith("/api/sub-terjemah") ->
                basis + jalur.removePrefix("/api")
            jalur.startsWith("/sub-terjemah") -> basis + jalur
            jalur.startsWith(Katalog.JALUR_BAYANGAN + "/") ->
                basis.removeSuffix(Katalog.JALUR_BAYANGAN) + jalur
            else -> Katalog.API_CADANGAN + jalur
        }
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
    fun urlTerjemahId(urlTrek: String,
                      basis: String = Katalog.basisAktifAtauUtama()): String? {
        val asli = sumberDalam(urlTrek) ?: urlTrek
        val jalur = asli.substringBefore('?').lowercase()
        if (!jalur.endsWith(".vtt")) return null
        if (urlTrek.contains("tl=id")) return normalisasiUrl(urlTrek, basis)
        return "$basis/sub-terjemah?u=" +
            java.net.URLEncoder.encode(asli, "UTF-8") + "&tl=id&sl=auto"
    }
}


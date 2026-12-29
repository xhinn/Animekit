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
            if (bersih.isNotEmpty() && selesai > mulai) hasil += CueSub(mulai, selesai, rapiTeks(bersih))
        }
        return gabungCue(hasil)
    }

    fun cuePada(cues: List<CueSub>, posisiMs: Long): CueSub? =
        cues.firstOrNull { posisiMs in it.mulaiMs until it.selesaiMs }

    /** Gabung cue sebagian + sisa: buang ganda persis
     *  (tanda ASS sering berulang belasan kali) dan urutkan
     *  waktu. Cue beda teks pada waktu sama tetap disimpan. */
    fun gabungCue(vararg daftar: List<CueSub>): List<CueSub> =
        daftar.flatMap { it }
            .distinctBy { Triple(it.mulaiMs, it.selesaiMs, it.teks) }
            .sortedWith(compareBy<CueSub> { it.mulaiMs }
                .thenBy { it.selesaiMs }.thenBy { it.teks })

    /**
     * Buang titik akhir kalimat tiap baris cue supaya tampil
     * rapi ala fansub di SEMUA jalur: sub server terjemahan,
     * Indonesia asli, ambil langsung gudang, dan cache lama.
     * ? ! elipsis …/... dan ♪ dipertahankan; inisial satu
     * huruf pun dibuang titiknya (F. -> F) supaya titik akhir
     * benar-benar 0; titik tengah kalimat tetap.
     */
    fun rapiTeks(teks: String): String =
        teks.lines().joinToString("\n") { baris ->
            var inti = baris.trim()
            var penutup = ""
            while (inti.isNotEmpty() &&
                inti.last() in listOf('"', '\'', '”', '’', ')', ']', '♪', '♫')) {
                penutup = inti.last() + penutup
                inti = inti.dropLast(1).trim()
            }
            if (inti.endsWith("...") || inti.endsWith("…") ||
                !(inti.endsWith(".") || inti.endsWith("。"))) {
                return@joinToString baris.trim()
            }
            val tanpa = inti.dropLast(1).trim()
            if (tanpa.isEmpty() || tanpa.endsWith(".")) {
                return@joinToString baris.trim()
            }
            if (penutup.startsWith("♪") || penutup.startsWith("♫")) {
                "$tanpa $penutup"
            } else {
                tanpa + penutup
            }
        }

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
                            hasil += CueSub(mulai, selesai, rapiTeks(teks))
                    }
                }
            }
            if (hasil.isNotEmpty()) return gabungCue(hasil)
        }
        return parse(isi)
    }

    /**
     * Server memberi URL sub http://<host>.altare.global:<port nonstandar>/...
     * (audit 2026-12-23: 100% trek sampel begitu) atau
     * https://<domain sendiri>/api/sub-terjemah?... dari Go
     * (basisServer ServerGO resmi /api). Di HP jalur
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
            else -> Katalog.API_UTAMA + jalur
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
    /** Bahasa yang bisa diterjemahkan di HP selain Indonesia. */
    val BAHASA_TERJEMAH = setOf(
        "en", "es", "pt", "fr", "de", "ja", "ko", "zh", "hi", "ar")

    /** Pilihan tanpa trek asli tetap dipakai bila bisa
     *  diterjemahkan (perlu jaringan), selain itu Indonesia. */
    fun subEfektif(pilihan: String, tersedia: List<String>,
                   offline: Boolean): String =
        if (pilihan == "id" || pilihan == "off" || tersedia.isEmpty() ||
            pilihan in tersedia ||
            (!offline && pilihan in BAHASA_TERJEMAH)) pilihan
        else "id"

    fun urlTerjemahId(urlTrek: String,
                      basis: String = Katalog.basisAktifAtauUtama()): String? {
        val asli = sumberDalam(urlTrek) ?: urlTrek
        val jalur = asli.substringBefore('?').lowercase()
        if (!jalur.endsWith(".vtt")) return null
        if (urlTrek.contains("tl=id")) return normalisasiUrl(urlTrek, basis)
        return "$basis/sub-terjemah?u=" +
            java.net.URLEncoder.encode(asli, "UTF-8") + "&tl=id&sl=auto"
    }

    /** Hasil ambil sub hanya layak bila HTTP sukses DAN ada cue.
     *  200 berisi NOTE saja (cue 0) adalah kegagalan: pemanggil
     *  wajib lanjut calon/layanan berikut, bukan memasang kosong. */
    fun hasilLayak(kode: Int, cues: List<CueSub>): Boolean =
        kode in 200..299 && cues.isNotEmpty()

    /** Jeda antar putaran coba lagi sub sesudah antrean habis:
     *  15, 30, lalu 60 dtk tetap. Layar yang masih terbuka tidak
     *  pernah menyerah kosong seumur layar (86 Part 2 ep1: semua
     *  calon 502 di putaran pertama, cache server bisa hangat
     *  belakangan), tetapi juga tidak menghajar server. */
    fun jedaCobaLagiMs(putaran: Int): Long = when {
        putaran <= 0 -> 15_000L
        putaran == 1 -> 30_000L
        else -> 60_000L
    }

    /** Ulangi [coba] berkala sampai ada hasil atau putaran habis.
     *  Produksi memakai putaran tak terbatas (dibatalkan kunci
     *  efek saat pilihan/episode berubah); tes memakai batas. */
    suspend fun <T> ulangiSampaiAda(
        maksPutaran: Int,
        coba: suspend (Int) -> T?,
        tidur: suspend (Long) -> Unit,
    ): T? {
        var putaran = 0
        while (putaran < maksPutaran) {
            coba(putaran)?.let { return it }
            if (putaran + 1 < maksPutaran) tidur(jedaCobaLagiMs(putaran))
            putaran++
        }
        return null
    }

    /** Kunci muat sub yang stabil: hanya pilihan + URL utama +
     *  keadaan menempel/offline. Daftar calon yang berubah
     *  (probe kualitas, sumber lengkap menyusul) TIDAK mengubah
     *  kunci selama URL utama sama, jadi muat yang sedang jalan
     *  tidak dibatalkan di tengah; pool terbaru dibaca ulang
     *  tiap putaran coba lagi. */
    fun kunciMuat(pilihan: String, utama: String?,
                  menempel: Boolean, offline: Boolean): String =
        "$pilihan|${utama ?: ""}|$menempel|$offline"

    /** Origin sah dari Referer: skema + host (+port), tanpa path. */
    fun originDari(referer: String): String? {
        val m = Regex("""^(https?://[^/]+)""").find(referer.trim())
            ?: return null
        return m.groupValues[1]
    }

    /** Header ambil langsung berkas asli dari gudang: header
     *  pemilik trek apa adanya (Referer bila kosong), Origin
     *  ditambah bila belum ada. Tanpa Origin berkas ASS samaran
     *  .jpeg ditolak gudang; server pun gagal mengambilnya. */
    fun headerLangsung(headers: Map<String, String>,
                       referer: String): Map<String, String> {
        val hasil = (headers.ifEmpty {
            if (referer.isBlank()) emptyMap()
            else mapOf("Referer" to referer)
        }).toMutableMap()
        if (hasil.keys.none { it.equals("Origin", true) }) {
            val sumber = hasil.entries
                .firstOrNull { it.key.equals("Referer", true) }
                ?.value ?: referer
            originDari(sumber)?.let { hasil["Origin"] = it }
        }
        return hasil
    }

    /** Jarak bawah overlay sub (dp): tetap dekat tepi bawah video,
     *  tidak ikut tampil atau hilangnya kontrol. */
    fun jarakBawahDp(layarPenuh: Boolean): Int = if (layarPenuh) 24 else 10

    /** Potong cue jadi batch terjemah; waktu cue tidak diubah. */
    fun potongBatch(cues: List<CueSub>, ukuran: Int = 40):
            List<List<CueSub>> =
        if (cues.isEmpty()) emptyList() else cues.chunked(ukuran)

    /** Pasang hasil terjemah batch ke cue asal. Diterima hanya
     *  bila minimal separuh cue terisi; cue yang kosong memakai
     *  teks asal supaya dialog tidak hilang. Di bawah separuh =
     *  batch gagal, pemanggil lanjut calon berikut. */
    fun gabungTerjemah(cues: List<CueSub>,
                       hasil: List<String?>): List<CueSub>? {
        if (cues.isEmpty()) return null
        val terisi = hasil.count { !it.isNullOrBlank() }
        if (terisi * 2 < cues.size) return null
        return cues.mapIndexed { i, cue ->
            val teks = hasil.getOrNull(i)?.trim()
            if (teks.isNullOrEmpty()) cue.copy(teks = rapiTeks(cue.teks)) else cue.copy(teks = rapiTeks(teks))
        }
    }
}


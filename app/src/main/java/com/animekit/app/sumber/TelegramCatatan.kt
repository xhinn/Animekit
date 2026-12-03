package com.animekit.app.sumber

import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

/**
 * Pembaca catatan Telegram — satu-satunya catatan di jalur tonton
 * ("Telegram saja"): yang mengambil menulis tautan ke channel privat,
 * aplikasi membaca pesan channel itu lewat Bot API.
 *
 * Token bot + ID channel datang dari server.json (kolom telegramToken +
 * telegramChannel), BUKAN dari kode — supaya token bisa diganti tanpa
 * update aplikasi. Bila salah satu kosong, lapisan ini dilewati diam-diam.
 * Bot HANYA admin di SATU channel ini dan tidak diberi kuasa lain; bila
 * token bocor, cabut lewat BotFather /revoke lalu ganti token di server.json
 * + secret GitHub — tidak perlu build baru, karena token dibaca dari
 * server.json.
 *
 * Cara baca: GET getUpdates (offset negatif = 100 pembaruan TERBARU,
 * tanpa mengonfirmasi antrean) -> baca pesan channel_post TERBARU dulu:
 * bila itu pesan indeks (baris pertama "INDEKS", atau JSON dengan kunci
 * "episode" berbentuk peta), pakai isinya langsung — satu pesan indeks
 * memuat SEMUA episode di daftar, jadi batas 100 pembaruan tidak lagi
 * menyembunyikan episode lama. Bila pesan terbaru bukan indeks, atau
 * episode yang dicari tidak ada di indeks, cari pesan per episode seperti
 * dulu (baris pertama = URL halaman episode, lalu parse JSON sesudahnya).
 * Bila ada lebih dari satu pesan yang cocok, yang PALING BARU yang dipakai.
 *
 * Segar: kolom "diambil"/"diperbarui" (ISO-8601) di bawah 2 jam; bila tidak
 * bisa dibaca, anggap segar bila servers ada. Semua kegagalan (token kosong,
 * channel kosong, tidak ketemu, JSON rusak, basi, timeout) = daftar
 * kosong — pemanggil lanjut ke lapisan berikutnya tanpa pesan galat.
 */
object TelegramCatatan {

    /** Pesan catatan dianggap segar di bawah umur ini (2 jam). */
    private const val UMUR_PESAN_SEGAR_DETIK = 7200

    /** Baca tautan episode dari channel Telegram. Tidak pernah throw. */
    suspend fun ambil(token: String, channelId: String, alamatEpisode: String): List<VideoSumber> {
        return try {
            val alamat = "https://api.telegram.org/bot${token.trim()}/getUpdates" +
                "?limit=100&offset=-100&allowed_updates=" +
                URLEncoder.encode("[\"channel_post\"]", "UTF-8")
            val balasan = HttpKlien.ambilTeks(alamat)
            cariDariBalasan(balasan, channelId.trim(), alamatEpisode.trim())
        } catch (e: Exception) {
            emptyList()
        }
    }

    /**
     * Cari tautan episode di dalam satu balasan getUpdates (fungsi murni —
     * bisa diuji tanpa jaringan). Urutan: (1) pesan TERBARU di channel —
     * bila itu pesan indeks dan memuat episode ini, pakai isinya langsung;
     * (2) bila bukan indeks / episode tidak ada di indeks, cari pesan per
     * episode yang cocok dan paling baru. Daftar kosong bila tidak ada
     * yang cocok / segar / bisa dibaca.
     */
    internal fun cariDariBalasan(
        teks: String,
        channelId: String,
        alamatEpisode: String
    ): List<VideoSumber> {
        val akar = try {
            JSONObject(teks)
        } catch (e: Exception) {
            return emptyList()
        }
        if (!akar.optBoolean("ok", false)) return emptyList()
        val arr = akar.optJSONArray("result") ?: return emptyList()
        // (1) Pesan channel_post TERBARU di channel ini.
        var terbaru: JSONObject? = null
        var tanggalTerbaru = Long.MIN_VALUE
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val post = item.optJSONObject("channel_post") ?: continue
            val chatId = post.optJSONObject("chat")?.opt("id")?.toString().orEmpty()
            if (chatId != channelId) continue
            val tanggal = post.optLong("date", 0)
            if (terbaru == null || tanggal >= tanggalTerbaru) {
                terbaru = post
                tanggalTerbaru = tanggal
            }
        }
        if (terbaru != null) {
            val jsonIndeks = jsonIndeksDari(terbaru.optString("text"))
            if (jsonIndeks != null) {
                val dariIndeks = cariDariIndeks(jsonIndeks, alamatEpisode)
                if (dariIndeks.isNotEmpty()) return dariIndeks
                // Indeks tidak memuat episode ini (atau basi/rusak) —
                // lanjut cari pesan per episode di bawah.
            }
        }
        // (2) Cara lama: pesan per episode yang cocok dan paling baru.
        var cocok: JSONObject? = null
        var tanggalCocok = Long.MIN_VALUE
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val post = item.optJSONObject("channel_post") ?: continue
            val chatId = post.optJSONObject("chat")?.opt("id")?.toString().orEmpty()
            if (chatId != channelId) continue
            val tanggal = post.optLong("date", 0)
            val pesan = post.optString("text").trim()
            if (pesan.isBlank()) continue
            val barisPertama = pesan.lineSequence().first().trim()
            if (barisPertama != alamatEpisode) continue
            // Pesan cocok — simpan yang PALING BARU (tanggal terbesar).
            if (cocok == null || tanggal >= tanggalCocok) {
                cocok = post
                tanggalCocok = tanggal
            }
        }
        val pesan = cocok?.optString("text")?.trim() ?: return emptyList()
        val jsonTeks = pesan.lineSequence().drop(1).joinToString("\n").trim()
        if (jsonTeks.isBlank()) return emptyList()
        val json = try {
            JSONObject(jsonTeks)
        } catch (e: Exception) {
            return emptyList()
        }
        if (!pesanSegar(json)) return emptyList()
        val arrServer = json.optJSONArray("servers") ?: return emptyList()
        return serverDariJson(arrServer)
    }

    /**
     * Kenali pesan indeks dari teksnya. Baris pertama "INDEKS" (JSON sesudah
     * baris itu), atau seluruh teks adalah JSON dengan kunci "episode"
     * berbentuk peta. Null bila bukan indeks. Catatan: pesan per episode
     * punya kunci "episode" berbentuk STRING (URL), bukan peta — jadi tidak
     * pernah tertukar dengan indeks.
     */
    internal fun jsonIndeksDari(teksPesan: String): JSONObject? {
        val teks = teksPesan.trim()
        if (teks.isBlank()) return null
        val barisPertama = teks.lineSequence().first().trim()
        val jsonTeks = if (barisPertama == "INDEKS") {
            teks.lineSequence().drop(1).joinToString("\n").trim()
        } else {
            teks
        }
        if (jsonTeks.isBlank()) return null
        val json = try {
            JSONObject(jsonTeks)
        } catch (e: Exception) {
            return null
        }
        if (json.optJSONObject("episode") == null) return null
        return json
    }

    /**
     * Ambil server episode dari pesan indeks (fungsi murni). Daftar kosong
     * bila indeks basi, episode tidak ada di indeks, atau servers rusak.
     */
    internal fun cariDariIndeks(json: JSONObject, alamatEpisode: String): List<VideoSumber> {
        if (!pesanSegar(json)) return emptyList()
        val peta = json.optJSONObject("episode") ?: return emptyList()
        val entri = peta.optJSONObject(alamatEpisode) ?: return emptyList()
        val arrServer = entri.optJSONArray("servers") ?: return emptyList()
        return serverDariJson(arrServer)
    }

    /** Ubah array servers JSON menjadi daftar VideoSumber (urut kualitas turun). */
    internal fun serverDariJson(arrServer: JSONArray): List<VideoSumber> {
        val hasil = ArrayList<VideoSumber>()
        for (i in 0 until arrServer.length()) {
            val o = arrServer.optJSONObject(i) ?: continue
            val url = o.optString("url").trim()
            if (url.isBlank()) continue
            val header = mutableMapOf<String, String>()
            val oHeader = o.optJSONObject("header")
            if (oHeader != null) {
                val kunci = oHeader.keys()
                while (kunci.hasNext()) {
                    val k = kunci.next()
                    header[k] = oHeader.optString(k)
                }
            }
            val q = kualitasDari(url)
            hasil.add(
                VideoSumber(
                    label = o.optString("label").ifBlank { if (q > 0) "${q}p" else "SD" },
                    server = "Telegram",
                    url = url,
                    header = header
                )
            )
        }
        return hasil.sortedByDescending { kualitasDari(it.url) }
    }

    /** Segar bila kolom waktu ("diperbarui" indeks / "diambil" pesan) kosong/tidak bisa dibaca, atau umurnya < 2 jam. */
    internal fun pesanSegar(json: JSONObject): Boolean {
        val diambil = json.optString("diperbarui").trim().ifBlank { json.optString("diambil").trim() }
        if (diambil.isBlank()) return true
        val saat = parseWaktuIso(diambil) ?: return true
        val umurDetik = System.currentTimeMillis() / 1000 - saat
        return umurDetik < UMUR_PESAN_SEGAR_DETIK
    }

    /** Parse waktu ISO-8601 (dengan Z, offset, atau angka epoch) ke detik epoch. Null bila gagal. */
    internal fun parseWaktuIso(teks: String): Long? {
        val bersih = teks.trim()
        if (bersih.isBlank()) return null
        // Angka polos = epoch (detik bila < 10^12, milidetik bila lebih).
        if (bersih.all { it.isDigit() }) {
            val angka = bersih.toLongOrNull() ?: return null
            return if (angka >= 1_000_000_000_000L) angka / 1000 else angka
        }
        return try {
            java.time.Instant.parse(bersih).epochSecond
        } catch (e: Exception) {
            // Bukan bentuk Z — coba dengan offset (+07:00).
            try {
                java.time.OffsetDateTime.parse(bersih).toInstant().epochSecond
            } catch (e: Exception) {
                null
            }
        }
    }

    private fun kualitasDari(url: String): Int {
        Regex("""(\d{3,4})p""").find(url)?.let { return it.groupValues[1].toInt() }
        Regex("""\d{3,4}x(\d{3,4})""").find(url)?.let { return it.groupValues[1].toInt() }
        return 0
    }
}

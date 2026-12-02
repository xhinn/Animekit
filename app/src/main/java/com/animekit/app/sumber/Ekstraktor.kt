package com.animekit.app.sumber

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONObject
import org.jsoup.Jsoup
import org.mozilla.javascript.Context
import org.mozilla.javascript.NativeJSON
import org.mozilla.javascript.NativeObject
import org.mozilla.javascript.Scriptable

/**
 * Pengekstrak video untuk server Kuramanime selain KuramaDrive — port dari
 * aniyomi-extensions (lib/streamtapeextractor, lib/streamwishextractor,
 * lib/vidguardextractor). Filemoon ada di berkas sendiri
 * (EkstraktorFilemoon.kt) karena alurnya paling panjang.
 *
 * Prinsip tahan: tiap pengekstrak mengembalikan daftar kosong bila gagal
 * (JANGAN throw) — pemanggil mencoba server berikutnya.
 *
 * Catatan jujur per port:
 * - StreamTape: port penuh (satu pola).
 * - StreamWish: port jalur langsung (m3u8 di halaman embed, packed ->
 *   JsUnpacker) + tarian main.js dengan daftar server dibaca mentah dari
 *   skrip (tanpa Deobfuscator QuickJS — tidak portabel). Varian kualitas
 *   HLS dan subtitle TIDAK diurai — ExoPlayer memutar master .m3u8 langsung.
 * - VidGuard: port penuh (Rhino JS + sigDecode) — butuh dependensi
 *   org.mozilla:rhino di app/build.gradle.kts.
 */
object Ekstraktor {

    // ------------------------------------------------------------- StreamTape

    suspend fun streamTape(url: String, referer: String? = null): List<VideoSumber> {
        return try {
            val dasar = "https://streamtape.com/e/"
            val alamatBaru = if (!url.startsWith(dasar)) {
                val id = url.split("/").getOrNull(4) ?: return emptyList()
                dasar + id
            } else {
                url
            }
            val html = HttpKlien.ambilTeks(alamatBaru, referer = referer)
            val dok = Jsoup.parse(html, alamatBaru)
            val target = "document.getElementById('robotlink')"
            val skrip = dok.selectFirst("script:containsData($target)")
                ?.data()
                ?.substringAfter("$target.innerHTML = '")
                ?: return emptyList()
            val alamatVideo = "https:" + skrip.substringBefore("'") +
                skrip.substringAfter("+ ('xcd").substringBefore("'")
            if (!alamatVideo.startsWith("https://")) return emptyList()
            listOf(VideoSumber(label = "Streamtape", server = "Streamtape", url = alamatVideo))
        } catch (e: Exception) {
            emptyList()
        }
    }

    // ------------------------------------------------------------- StreamWish

    private val polaDmca = """dmca\s*=\s*\[(.*?)]""".toRegex(RegexOption.DOT_MATCHES_ALL)
    private val polaMain = """main\s*=\s*\[(.*?)]""".toRegex(RegexOption.DOT_MATCHES_ALL)
    private val polaRules = """rules\s*=\s*\[(.*?)]""".toRegex(RegexOption.DOT_MATCHES_ALL)
    private val polaM3u8 = Regex("""https[^"]*m3u8[^"]*""")
    private val domainStreamWish = listOf("streamwish.com", "niramirus.com", "medixiru.com")

    suspend fun streamWish(url: String, referer: String? = null): List<VideoSumber> {
        val id = ambilIdStreamWish(url)
        val idAbsolut = id.startsWith("https://") || id.startsWith("http://")
        val domainCoba = if (idAbsolut) listOf("") else domainStreamWish
        val hostEmbed = try {
            java.net.URL(urlDaruratStreamWish(url)).host
        } catch (e: Exception) {
            ""
        }
        for (domain in domainCoba) {
            val alamatPenuh = if (idAbsolut) id else "https://$domain/$id"
            try {
                var html = HttpKlien.ambilTeks(alamatPenuh, referer = referer)
                var dok = Jsoup.parse(html, alamatPenuh)

                // Tarian main.js: pindah host bila daftar server bisa dibaca
                // mentah dari skrip (tanpa Deobfuscator QuickJS).
                val elSkripUtama = dok.selectFirst("body > script[src*=/main.js]")
                if (elSkripUtama != null) {
                    val alamatSkrip = elSkripUtama.absUrl("src")
                    val isiSkrip = try {
                        HttpKlien.ambilTeks(alamatSkrip, referer = alamatPenuh)
                    } catch (e: Exception) {
                        ""
                    }
                    val daftarDmca = daftarServer(polaDmca, isiSkrip)
                    val daftarMain = daftarServer(polaMain, isiSkrip)
                    val daftarRules = daftarServer(polaRules, isiSkrip)
                    val tujuan = if (hostEmbed in daftarRules) {
                        daftarMain.randomOrNull()
                    } else {
                        daftarDmca.randomOrNull()
                    }
                    if (tujuan.isNullOrBlank()) continue
                    val alamatPindah = alamatPenuh.replace(
                        Regex("""https://[^/]+"""),
                        "https://$tujuan"
                    )
                    html = HttpKlien.ambilTeks(urlDaruratStreamWish(alamatPindah), referer = referer)
                    dok = Jsoup.parse(html, alamatPindah)
                }

                val badanSkrip = dok.selectFirst("script:containsData(m3u8)")?.data()
                    ?.let { skrip ->
                        if (skrip.contains("eval(function(p,a,c")) {
                            JsUnpacker.unpackAndCombine(skrip)
                        } else {
                            skrip
                        }
                    } ?: continue
                val master = polaM3u8.find(badanSkrip)?.value ?: continue
                val refererPutar = try {
                    val u = java.net.URL(master)
                    "${u.protocol}://${u.host}/"
                } catch (e: Exception) {
                    "https://${url.toHttpUrlOrNull()?.host ?: "streamwish.com"}/"
                }
                return listOf(
                    VideoSumber(
                        label = "StreamWish",
                        server = "StreamWish",
                        url = master,
                        header = mapOf("Referer" to refererPutar)
                    )
                )
            } catch (e: Exception) {
                if (idAbsolut) return emptyList()
            }
        }
        return emptyList()
    }

    private fun daftarServer(pola: Regex, skrip: String): List<String> {
        return pola.find(skrip)?.groupValues?.get(1)
            ?.split(",")
            ?.map { it.trim().removeSurrounding("\"").removeSurrounding("'") }
            ?.filter { it.isNotEmpty() }
            ?: emptyList()
    }

    private fun urlDaruratStreamWish(url: String): String {
        return if (url.contains("/f/")) {
            val id = url.substringAfter("/f/")
            "https://streamwish.com/$id"
        } else {
            url
        }
    }

    private fun ambilIdStreamWish(url: String): String {
        val cocok = Regex(""".*/[efd]/([a-zA-Z0-9]+)""").find(url)
        return cocok?.groupValues?.get(1) ?: url
    }

    // -------------------------------------------------------------- VidGuard

    suspend fun vidGuard(url: String, referer: String? = null): List<VideoSumber> {
        return try {
            val html = HttpKlien.ambilTeks(url, referer = referer)
            val dok = Jsoup.parse(html, url)
            val dataSkrip = dok.selectFirst("script:containsData(eval)")?.data()
                ?: return emptyList()
            val jsonStr = jalankanJsVidGuard(dataSkrip)
            if (jsonStr.isBlank()) return emptyList()
            val obj = JSONObject(jsonStr)
            val stream = obj.optString("stream")
            if (stream.isBlank()) return emptyList()
            val daftar = decodeTandaTangan(stream)
            listOf(VideoSumber(label = "VidGuard", server = "VidGuard", url = daftar))
        } catch (e: Exception) {
            emptyList()
        }
    }

    /** Jalankan skrip halaman dengan Rhino, ambil objek `svg` sebagai JSON. */
    private fun jalankanJsVidGuard(kode: String): String {
        var hasil = ""
        val tugas = Runnable {
            val rhino = Context.enter()
            rhino.optimizationLevel = -1
            val scope: Scriptable = rhino.initSafeStandardObjects()
            scope.put("window", scope, scope)
            try {
                rhino.evaluateString(scope, kode, "JavaScript", 1, null)
                val svg = scope.get("svg", scope)
                hasil = if (svg is NativeObject) {
                    NativeJSON.stringify(Context.getCurrentContext(), scope, svg, null, null).toString()
                } else {
                    Context.toString(svg)
                }
            } catch (e: Exception) {
                hasil = ""
            } finally {
                Context.exit()
            }
        }
        val thread = Thread(ThreadGroup("A"), tugas, "thread_rhino", 8 * 1024 * 1024)
        thread.start()
        thread.join()
        thread.interrupt()
        return hasil
    }

    /** Buka sandi `sig` di URL daftar putar (hex -> xor 2 -> base64 -> balik + tukar). */
    private fun decodeTandaTangan(url: String): String {
        val sig = url.split("sig=")[1].split("&")[0]
        val t = sig.decodeHex()
            .joinToString("") { ((it.toInt() and 0xFF) xor 2).toChar().toString() }
            .let {
                val padding = when (it.length % 4) {
                    2 -> "=="
                    3 -> "="
                    else -> ""
                }
                String(
                    android.util.Base64.decode(
                        (it + padding).toByteArray(Charsets.UTF_8),
                        android.util.Base64.DEFAULT
                    )
                )
            }
            .dropLast(5)
            .reversed()
            .toCharArray()
            .apply {
                for (i in indices step 2) {
                    if (i + 1 < size) {
                        this[i] = this[i + 1].also { this[i + 1] = this[i] }
                    }
                }
            }
            .concatToString()
            .dropLast(5)
        return url.replace(sig, t)
    }

    private fun String.decodeHex(): ByteArray {
        require(length % 2 == 0) { "Hex harus berpanjang genap" }
        return chunked(2).map { it.toInt(16).toByte() }.toByteArray()
    }
}

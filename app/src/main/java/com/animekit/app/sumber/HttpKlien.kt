package com.animekit.app.sumber

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.util.concurrent.TimeUnit

/** Klien HTTP bersama: satu OkHttp untuk semua pengambilan halaman. */
object HttpKlien {

    const val AGEN_PENGGUNA =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36"

    /**
     * Toples kuki dalam ingatan: kuki yang diberikan situs di satu
     * pengambilan dipakai lagi di pengambilan berikut (satu sesi).
     *
     * WAJIB untuk Kuramanime: situsnya memakai Laravel — token CSRF di
     * meta hanya sah bersama kuki sesi yang diberikan halaman episode.
     * Tanpa toples ini tiap pengambilan adalah sesi baru: halaman daftar
     * jalan, tapi GET auth (X-CSRF-TOKEN) ditolak karena tanpa kuki sesi,
     * jadi semua video Kuramanime gagal. Peramban dan klien Aniyomi
     * menyimpan kuki — klien kita dulu tidak.
     * Kuki hanya dikirim ke host yang memberikannya (per host).
     */
    private val toplesKuki = object : CookieJar {
        private val kunci = Any()
        private val simpan = HashMap<String, MutableList<Cookie>>()

        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            if (cookies.isEmpty()) return
            synchronized(kunci) {
                val lama = simpan.getOrPut(url.host) { mutableListOf() }
                for (kuki in cookies) {
                    lama.removeAll { it.name == kuki.name }
                    if (kuki.expiresAt > System.currentTimeMillis()) lama.add(kuki)
                }
            }
        }

        override fun loadForRequest(url: HttpUrl): List<Cookie> {
            synchronized(kunci) {
                val sekarang = System.currentTimeMillis()
                return simpan[url.host].orEmpty()
                    .filter { it.expiresAt > sekarang && it.matches(url) }
            }
        }
    }

    val okHttp: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .cookieJar(toplesKuki)
        .build()

    suspend fun ambilTeks(
        alamat: String,
        referer: String? = null,
        header: Map<String, String> = emptyMap()
    ): String =
        withContext(Dispatchers.IO) {
            val pembangun = Request.Builder()
                .url(alamat)
                .header("User-Agent", AGEN_PENGGUNA)
                .header("Accept", "text/html,application/json,*/*")
            if (referer != null) pembangun.header("Referer", referer)
            for ((kunci, nilai) in header) pembangun.header(kunci, nilai)
            okHttp.newCall(pembangun.build()).execute().use { respons ->
                if (!respons.isSuccessful) {
                    throw IllegalStateException("HTTP ${respons.code} dari $alamat")
                }
                respons.body?.string()
                    ?: throw IllegalStateException("Badan kosong dari $alamat")
            }
        }

    suspend fun ambilDokumen(alamat: String, referer: String? = null): Document {
        val teks = ambilTeks(alamat, referer)
        return Jsoup.parse(teks, alamat)
    }

    /** POST JSON, kembalikan badan jawaban sebagai teks. */
    suspend fun ambilTeksPost(
        alamat: String,
        badan: String,
        header: Map<String, String> = emptyMap()
    ): String =
        withContext(Dispatchers.IO) {
            val pembangun = Request.Builder()
                .url(alamat)
                .header("User-Agent", AGEN_PENGGUNA)
                .header("Accept", "application/json,*/*")
                .post(badan.toRequestBody("application/json".toMediaType()))
            for ((kunci, nilai) in header) pembangun.header(kunci, nilai)
            okHttp.newCall(pembangun.build()).execute().use { respons ->
                if (!respons.isSuccessful) {
                    throw IllegalStateException("HTTP ${respons.code} dari $alamat")
                }
                respons.body?.string()
                    ?: throw IllegalStateException("Badan kosong dari $alamat")
            }
        }
}

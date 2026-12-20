package com.animekit.app.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

/** Katalog dan aturan Animekit di alamat Pages sendiri. */
object Katalog {
    const val PAGES = "https://animekit-3jw.pages.dev"
    @Volatile var basisSumber = "https://tsukuyomi.tv"
    @Volatile var basisCadangan = "https://anipm.pk"
    // Pintu cepat ketiga (lolos frame+selaras 3/3, 2026-12-16): alamat
    // bisa diganti lewat aturan Pages bila domain pintunya pindah.
    @Volatile var basisMegaplay = "https://megaplay.buzz"
    // Pintu cepat kedua (vidtube, lolos frame 3 titik 6/6 dan
    // median hangat 174 ms vs megaplay 245 ms, 2026-12-17):
    // gudang/encode sama megaplay, host CDN beda.
    @Volatile var basisVidtube = "https://vidtube.site"
    // Sumber keempat (lolos pilot frame donghua+anime, 2026-12-16).
    @Volatile var basisAnikage = "https://anikage.cc"
    @Volatile var basisAnikageProxy = "https://og.bakayaro.live"
    // Sumber mandiri kelima (CDN sendiri, frame 3 titik 6/6 bersih
    // 2026-12-17): domainnya berputar, alamat wajib dari aturan Pages
    // kunci "kickass" supaya bisa diganti tanpa APK baru.
    @Volatile var basisKickass = "https://kaa.lt"
    // Sumber mandiri keenam (shikai server Karl/FlixCloud, CDN
    // fernbucket beda dari semua sumber lama, frame 3 titik 12/12
    // bersih Frieren/Black Clover/One Piece/Link Click 2026-12-17):
    // alamat API dari aturan Pages kunci "shikai".
    @Volatile var basisShikai = "https://api.shikai.biz"
    // Sumber mandiri ketujuh (STRM.CX lewat proxy NekoWatch, host
    // segmen *.top beda dari semua sumber lama, frame 3 titik 12/12
    // bersih Frieren/Black Clover/One Piece/Link Click 2026-12-17): alamat
    // proxy dari aturan Pages kunci "nekowatch".
    @Volatile var basisNekowatch = "https://nekowatch.xyz"
    // Sumber donghua mandiri kedelapan (rajadonghua, gudang MP4
    // sendiri beda dari semua sumber lama, frame 3 titik bersih
    // Link Click/Immortal King S2/S3/S4/King's Avatar ep1
    // 2026-12-17): hanya episode gratisnya, sisanya VIP tidak
    // pernah ditampilkan. Alamat dari aturan Pages kunci
    // "rajadonghua".
    @Volatile var basisRajadonghua = "https://rajadonghua.com"
    // Server penyiap gabungan langsung (pengguna 2026-12-18:
    // "buang cache, pasang server gabungan langsung"): tanpa
    // cache tautan. Server kecil menyiapkan calon pintu cepat
    // saat episode diketuk, jawaban di-cache di edge servernya.
    // Daftar urut failover dari aturan Pages kunci "penyiap"
    // (array alamat https); platform baru ditambah/diurutkan/
    // dimatikan (array kosong) tanpa APK baru. Bawaan di bawah
    // dipakai bila aturan belum memuat kuncinya. HP tetap
    // cadangan penuh: penyiap gagal = balapan 9 sumber jalan.
    // Bawaan utama+cadangan, sama isi aturan live. Wajib dua:
    // cache katalog segar 10 menit kembali tanpa mengambil
    // aturan, dan aturan bisa gagal di 4G; bawaan Altare saja
    // membuat judul yang 502 di utama gagal total di HP walau
    // cadangan punya calon selaras (Apothecary Diaries ep1
    // id 54492, 2026-12-21: utama 502, cadangan 5 selaras).
    // Pola Anidesu: utama+cadangan SELALU terdaftar di APK.
    // Aturan Pages boleh menambah/mengurutkan, tidak boleh
    // membuang salah satu (aturan basi/satu alamat = judul
    // gagal total saat utama 502, Apothecary 2026-12-21).
    val penyiapBawaan = listOf(
        "https://animekit.go.altare.global",
        "https://cadangan-3e18-3000.prg1.zerops.app")
    @Volatile var daftarPenyiap: List<String> = penyiapBawaan
    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        // Satu kolam bersama katalog+validasi+pra-ambil+pemutar
        // (pola aplikasi streaming matang/Media3): 10 koneksi idle
        // 5 menit, jabat tangan TLS host segmen dipakai ulang saat
        // ganti calon/episode, bukan dibangun dari nol di 4G.
        .connectionPool(ConnectionPool(10, 5, TimeUnit.MINUTES))
        .dispatcher(okhttp3.Dispatcher().apply {
            // Validasi calon paralel tidak boleh antre di batas bawaan OkHttp.
            maxRequests = 64; maxRequestsPerHost = 16
        })
        .build()

    /** Katalog dari cache disk (tanpa jaringan); null bila belum ada/rusak. */
    suspend fun dariCache(ctx: Context): List<Judul>? = withContext(Dispatchers.IO) {
        runCatching {
            uraiKatalog(File(ctx.filesDir, "katalog.json").readText())
                .takeIf { it.isNotEmpty() }
        }.getOrNull()
    }

    suspend fun muat(ctx: Context, paksa: Boolean = false): List<Judul> = withContext(Dispatchers.IO) {
        val berkas = File(ctx.filesDir, "katalog.json")
        // Cache pola REA Laftel: data segar 10 menit dipakai dulu
        // tanpa jaringan (data lama tampil seketika), sesudah itu
        // segarkan di belakang. Coba Lagi memaksa ambil baru.
        if (!paksa && berkas.exists() &&
            System.currentTimeMillis() - berkas.lastModified() < 10 * 60 * 1000L) {
            uraiKatalog(runCatching { berkas.readText() }.getOrDefault(""))
                .takeIf { it.isNotEmpty() }?.let { return@withContext it }
        }
        // Batas total 15 dtk per permintaan: tanpa ini respons yang menetes
        // pelan menahan skeleton Beranda sangat lama.
        val cepat = http.newBuilder().callTimeout(15, TimeUnit.SECONDS).build()
        // Aturan jarak jauh dan katalog diambil PARALEL, bukan berurutan.
        // Semua kunci alamat 9 sumber dipertahankan.
        val (segar, _) = coroutineScope {
            val aturan = async {
                runCatching {
                    val r = cepat.newCall(Request.Builder().url("$PAGES/aturan.json").build()).execute()
                    r.use {
                        if (it.isSuccessful) {
                            val o = JSONObject(it.body?.string() ?: "")
                            o.optString("sumber").takeIf { v -> v.startsWith("https://") }?.let { v -> basisSumber = v }
                            o.optString("cadangan").takeIf { v -> v.startsWith("https://") }?.let { v -> basisCadangan = v }
                            o.optString("megaplay").takeIf { v -> v.startsWith("https://") }?.let { v -> basisMegaplay = v }
                            o.optString("vidtube").takeIf { v -> v.startsWith("https://") }?.let { v -> basisVidtube = v }
                            o.optString("anikage").takeIf { v -> v.startsWith("https://") }?.let { v -> basisAnikage = v }
                            o.optString("anikageProxy").takeIf { v -> v.startsWith("https://") }?.let { v -> basisAnikageProxy = v }
                            o.optString("kickass").takeIf { v -> v.startsWith("https://") }?.let { v -> basisKickass = v.trimEnd('/') }
                            o.optString("shikai").takeIf { v -> v.startsWith("https://") }?.let { v -> basisShikai = v.trimEnd('/') }
                            o.optString("nekowatch").takeIf { v -> v.startsWith("https://") }?.let { v -> basisNekowatch = v.trimEnd('/') }
                            o.optString("rajadonghua").takeIf { v -> v.startsWith("https://") }?.let { v -> basisRajadonghua = v.trimEnd('/') }
                            // Daftar penyiap gabungan: array alamat
                            // https berurutan (failover), atau satu
                            // string. Array kosong = penyiap mati.
                            when (val p = o.opt("penyiap")) {
                                is org.json.JSONArray -> daftarPenyiap =
                                    (List(p.length()) { p.optString(it) }
                                        .filter { it.startsWith("https://") }
                                        .map { it.trimEnd('/') } + penyiapBawaan)
                                        .distinct()
                                is String -> if (p.startsWith("https://"))
                                    daftarPenyiap =
                                        (listOf(p.trimEnd('/')) + penyiapBawaan)
                                            .distinct()
                            }
                        }
                    }
                }
            }
            val katalogTeks = async {
                runCatching {
                    cepat.newCall(Request.Builder().url("$PAGES/katalog.json").build()).execute().use { r ->
                        if (r.isSuccessful) r.body?.string() else null
                    }
                }.getOrNull()
            }
            katalogTeks.await() to aturan.await()
        }
        // Cache hanya ditimpa bila respons benar-benar katalog; respons rusak
        // (HTML portal WiFi, JSON terpotong) jatuh ke cache lama.
        fun urai(teks: String?): List<Judul>? = runCatching {
            teks?.let { uraiKatalog(it) }?.takeIf { it.isNotEmpty() }
        }.getOrNull()
        urai(segar)?.let {
            runCatching { berkas.writeText(segar!!) }
            return@withContext it
        }
        urai(runCatching { berkas.readText() }.getOrNull()) ?: emptyList()
    }

    private fun uraiKatalog(teks: String): List<Judul> {
        val arr = JSONObject(teks).optJSONArray("judul") ?: return emptyList()
        val hasil = mutableListOf<Judul>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            hasil += Judul(
                id = o.optInt("id"), judul = o.optString("judul"),
                romaji = o.optString("romaji"), poster = o.optString("poster"),
                banner = o.optString("banner"), skor = o.optDouble("skor"),
                tahun = o.optInt("tahun"), episode = o.optInt("episode"),
                genre = o.optJSONArray("genre")?.let { g -> List(g.length()) { g.optString(it) } } ?: emptyList(),
                status = o.optString("status"), format = o.optString("format"),
                sinopsis = o.optString("sinopsis"),
                baris = o.optJSONArray("baris")?.let { g -> List(g.length()) { g.optString(it) } } ?: emptyList(),
                subEpisode = o.optJSONArray("subEpisode")?.let { g -> List(g.length()) { g.optInt(it) } } ?: emptyList(),
                durasiDetik = o.optInt("durasi"),
                cadanganId = o.optInt("cadanganId"),
                cadanganRute = o.optString("cadanganRute"),
                bersihTambahan = o.optJSONArray("bersihTambahan")?.let { g -> List(g.length()) { g.optString(it) } } ?: emptyList(),
                tolakPenyedia = o.optJSONArray("tolakPenyedia")?.let { g -> List(g.length()) { g.optString(it) } } ?: emptyList(),
                cadanganEpisode = o.optJSONArray("cadanganEpisode")?.let { g -> List(g.length()) { g.optInt(it) } } ?: emptyList(),
            )
        }
        return hasil.filter { it.id > 0 && it.judul.isNotBlank() && it.poster.isNotBlank() && it.subEpisode.isNotEmpty() }
            .distinctBy { it.id }
    }

    // Cache alamat+isi sub Indonesia: pra-ambil di Detail membuat overlay
    // langsung siap saat Putar diketuk, tanpa HEAD/GET tambahan.
    private val cacheSub = mutableMapOf<String, Pair<String, String>>()

    /** Sub Indonesia hasil terjemahan di cache Pages; null bila belum ada. */
    suspend fun subIndonesia(id: Int, episode: Int): String? {
        synchronized(cacheSub) { cacheSub["$id/$episode"]?.let { return it.first } }
        return withContext(Dispatchers.IO) {
            val url = "$PAGES/sub/$id/$episode.vtt"
            runCatching {
                val r = http.newBuilder().callTimeout(6, TimeUnit.SECONDS).build()
                    .newCall(Request.Builder().url(url).build()).execute()
                val isi = if (r.isSuccessful) r.body?.string() ?: "" else ""
                // Isi kosong/gagal TIDAK di-cache: cache kosong membuat
                // overlay sub kosong seumur proses (audit donghua
                // 2026-12-16). Gagal sekali harus bisa dicoba lagi.
                if (isi.contains("-->")) {
                    synchronized(cacheSub) { cacheSub["$id/$episode"] = url to isi }
                    url
                } else null
            }.getOrNull()
        }
    }

    /** Isi VTT Indonesia yang sudah diunduh (dari pra-ambil), bila ada. */
    fun isiSubIndonesia(id: Int, episode: Int): String? =
        synchronized(cacheSub) { cacheSub["$id/$episode"]?.second }
            ?.takeIf { it.contains("-->") }
}





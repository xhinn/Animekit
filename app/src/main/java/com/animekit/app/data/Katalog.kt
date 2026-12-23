package com.animekit.app.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

/** Katalog Animekit di Pages sendiri; sumber pola Only!:
 *  Miruro (provider MegaPlay, VidTube, STRM.CX) disiapkan server
 *  Animekit di Altare, video langsung gudang ke HP, sub satu paket
 *  dengan video sehingga cue ikut jam video (sinkron).
 *  Sumber lama dibuang 2026-12-22 atas perintah pengguna. */
object Katalog {
    const val PAGES = "https://animekit-3jw.pages.dev"
    const val SERVER = "https://animekit.go.altare.global"
    val penyiapBawaan = listOf(SERVER)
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

    // Pola Anidesu cache HP: katalog + aturan + sub disimpan di
    // disk HP terpisah dari unduhan. Aturan yang tersimpan dipakai
    // seketika saat aplikasi dibuka, lalu SELALU disegarkan di latar
    // walau katalog masih segar (akar Apothecary 2026-12-21: cache
    // katalog segar 10 menit dulu kembali tanpa mengambil aturan).
    @Volatile private var konteks: Context? = null
    @Volatile var versiKatalog: Int = 0
        private set
    private val lingkupLatar =
        CoroutineScope(Dispatchers.IO + SupervisorJob())

    private fun terapkanAturan(o: JSONObject) {
        // Hanya server pola Only! yang diterima; alamat sumber lama
        // di aturan/cache lama diabaikan total.
        val p = o.optJSONArray("penyiap")
        if (p != null) {
            val daftar = List(p.length()) { p.optString(it).trimEnd('/') }
                .filter { it == SERVER }
            if (daftar.isNotEmpty()) daftarPenyiap = daftar
        }
    }

    private fun muatAturanCache(ctx: Context) {
        runCatching {
            val teks = File(ctx.filesDir, "aturan.json").readText()
            terapkanAturan(JSONObject(teks))
        }
    }

    private suspend fun segarkanAturan(ctx: Context) {
        runCatching {
            val cepat = http.newBuilder()
                .callTimeout(15, TimeUnit.SECONDS).build()
            cepat.newCall(Request.Builder().url("$PAGES/aturan.json").build())
                .execute().use { r ->
                    if (r.isSuccessful) {
                        val teks = r.body?.string() ?: ""
                        terapkanAturan(JSONObject(teks))
                        runCatching {
                            File(ctx.filesDir, "aturan.json").writeText(teks)
                        }
                    }
                }
        }
    }

    /** Catat versi katalog; versi naik = cache sub lama dibuang. */
    private fun catatVersi(ctx: Context, teks: String) {
        // Versi di kepala katalog; jangan urai JSON multi-MB lagi.
        val versi = Regex("\"versi\"\\s*:\\s*(\\d+)")
            .find(teks.take(200))?.groupValues?.get(1)?.toIntOrNull() ?: 0
        if (versi <= 0) return
        val prefs = ctx.getSharedPreferences("katalog", Context.MODE_PRIVATE)
        val lama = prefs.getInt("versiSub", 0)
        versiKatalog = versi
        if (lama < versi) {
            runCatching {
                File(ctx.filesDir, "sub-cache").listFiles()
                    ?.filter { !it.name.startsWith("${versi}_") }
                    ?.forEach { it.delete() }
            }
        }
        if (lama != versi) prefs.edit().putInt("versiSub", versi).apply()
    }

    /** Katalog dari cache disk (tanpa jaringan); null bila belum ada/rusak. */
    suspend fun dariCache(ctx: Context): List<Judul>? = withContext(Dispatchers.IO) {
        konteks = ctx.applicationContext
        muatAturanCache(ctx)
        runCatching {
            val teks = File(ctx.filesDir, "katalog.json").readText()
            catatVersi(ctx, teks)
            uraiKatalog(teks).takeIf { it.isNotEmpty() }
        }.getOrNull()
    }

    suspend fun muat(ctx: Context, paksa: Boolean = false): List<Judul> = withContext(Dispatchers.IO) {
        konteks = ctx.applicationContext
        muatAturanCache(ctx)
        val berkas = File(ctx.filesDir, "katalog.json")
        // Cache pola REA Laftel: data segar 10 menit dipakai dulu
        // tanpa jaringan (data lama tampil seketika), sesudah itu
        // segarkan di belakang. Coba Lagi memaksa ambil baru.
        if (!paksa && berkas.exists() &&
            System.currentTimeMillis() - berkas.lastModified() < 10 * 60 * 1000L) {
            val teksCache = runCatching { berkas.readText() }.getOrDefault("")
            runCatching { uraiKatalog(teksCache) }.getOrNull()
                ?.takeIf { it.isNotEmpty() }?.let {
                    catatVersi(ctx, teksCache)
                    // Aturan SELALU disegarkan di latar walau
                    // katalog segar: alamat penyiap/sumber bisa
                    // berubah tanpa katalog berubah.
                    lingkupLatar.launch { segarkanAturan(ctx) }
                    return@withContext it
                }
        }
        // Batas total 15 dtk per permintaan: tanpa ini respons yang menetes
        // pelan menahan skeleton Beranda sangat lama.
        val cepat = http.newBuilder().callTimeout(15, TimeUnit.SECONDS).build()
        // Aturan jarak jauh dan katalog diambil PARALEL, bukan berurutan.
        // Semua kunci alamat 9 sumber dipertahankan.
        val (segar, _) = coroutineScope {
            val aturan = async { segarkanAturan(ctx) }
            val katalogTeks = async {
                // Katalog otomatis di Altare dibaca DULU.
                // Pages cadangan saja bila Altare tidak menjawab.
                fun ambil(url: String): String? = runCatching {
                    cepat.newCall(Request.Builder().url(url).build()).execute().use { r ->
                        if (r.isSuccessful) r.body?.string() else null
                    }
                }.getOrNull()
                ambil("$SERVER/api/katalog.json")?.takeIf {
                    runCatching { uraiKatalog(it).isNotEmpty() }.getOrDefault(false)
                } ?: ambil("$PAGES/katalog.json")
            }
            katalogTeks.await() to aturan.await()
        }
        // Cache hanya ditimpa bila respons benar-benar katalog; respons rusak
        // (HTML portal WiFi, JSON terpotong) jatuh ke cache lama.
        fun urai(teks: String?): List<Judul>? = runCatching {
            teks?.let { uraiKatalog(it) }?.takeIf { it.isNotEmpty() }
        }.getOrNull()
        urai(segar)?.let {
            // Tulis ke berkas sementara dulu supaya cache tidak setengah jadi.
            runCatching {
                val sementara = File(ctx.filesDir, "katalog.tmp")
                sementara.writeText(segar!!)
                check(sementara.renameTo(berkas))
            }
            catatVersi(ctx, segar!!)
            return@withContext it
        }
        val teksCache = runCatching { berkas.readText() }.getOrNull()
        teksCache?.let { catatVersi(ctx, it) }
        urai(teksCache) ?: emptyList()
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
                sinopsisEn = o.optString("sinopsisEn")
                    .ifBlank { o.optString("sinopsis_en") },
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

    /** Sub Indonesia kini satu paket dengan calon video (pola
     *  Only!): tidak ada lagi berkas sub katalog lama. */
    suspend fun subIndonesia(id: Int, episode: Int): String? = null

    fun isiSubIndonesia(id: Int, episode: Int): String? = null
}

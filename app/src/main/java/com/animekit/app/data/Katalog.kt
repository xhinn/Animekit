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
        o.optString("sumber").takeIf { it.startsWith("https://") }?.let { basisSumber = it }
        o.optString("cadangan").takeIf { it.startsWith("https://") }?.let { basisCadangan = it }
        o.optString("megaplay").takeIf { it.startsWith("https://") }?.let { basisMegaplay = it }
        o.optString("vidtube").takeIf { it.startsWith("https://") }?.let { basisVidtube = it }
        o.optString("anikage").takeIf { it.startsWith("https://") }?.let { basisAnikage = it }
        o.optString("anikageProxy").takeIf { it.startsWith("https://") }?.let { basisAnikageProxy = it }
        o.optString("kickass").takeIf { it.startsWith("https://") }?.let { basisKickass = it.trimEnd('/') }
        o.optString("shikai").takeIf { it.startsWith("https://") }?.let { basisShikai = it.trimEnd('/') }
        o.optString("nekowatch").takeIf { it.startsWith("https://") }?.let { basisNekowatch = it.trimEnd('/') }
        o.optString("rajadonghua").takeIf { it.startsWith("https://") }?.let { basisRajadonghua = it.trimEnd('/') }
        // Utama+cadangan bawaan selalu digabung: aturan tidak
        // pernah bisa membuang cadangan (Apothecary 2026-12-21).
        when (val p = o.opt("penyiap")) {
            is org.json.JSONArray -> daftarPenyiap =
                (List(p.length()) { p.optString(it) }
                    .filter { it.startsWith("https://") }
                    .map { it.trimEnd('/') } + penyiapBawaan).distinct()
            is String -> if (p.startsWith("https://"))
                daftarPenyiap =
                    (listOf(p.trimEnd('/')) + penyiapBawaan).distinct()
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
            synchronized(cacheSub) { cacheSub.clear() }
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
            uraiKatalog(teksCache)
                .takeIf { it.isNotEmpty() }?.let {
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

    // Cache sub Indonesia per episode di memori + disk HP (pola
    // Anidesu): pra-ambil di Detail membuat overlay langsung siap
    // saat Putar diketuk dan putar ulang/lanjut tidak mengunduh
    // sub lagi. Nama berkas memuat versi katalog, jadi katalog
    // versi naik otomatis menginvalidasi sub lama (catatVersi
    // membuang berkas versi lama).
    private val cacheSub = LinkedHashMap<String, Pair<String, String>>()

    private fun berkasSub(id: Int, episode: Int): File? =
        konteks?.let {
            File(File(it.filesDir, "sub-cache"),
                "${versiKatalog}_${id}_$episode.vtt")
        }

    private fun simpanSubMemori(kunci: String, url: String, isi: String) {
        synchronized(cacheSub) {
            cacheSub[kunci] = url to isi
            while (cacheSub.size > 24) cacheSub.remove(cacheSub.keys.first())
        }
    }

    /** Sub Indonesia hasil terjemahan di cache Pages; null bila belum ada. */
    suspend fun subIndonesia(id: Int, episode: Int): String? {
        synchronized(cacheSub) { cacheSub["$id/$episode"]?.let { return it.first } }
        isiSubIndonesia(id, episode)?.let {
            return "$PAGES/sub/$id/$episode.vtt"
        }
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
                    simpanSubMemori("$id/$episode", url, isi)
                    runCatching {
                        berkasSub(id, episode)?.also {
                            it.parentFile?.mkdirs(); it.writeText(isi)
                        }
                    }
                    url
                } else null
            }.getOrNull()
        }
    }

    /** Isi VTT Indonesia dari cache memori/disk HP, bila ada. */
    fun isiSubIndonesia(id: Int, episode: Int): String? {
        synchronized(cacheSub) { cacheSub["$id/$episode"]?.second }
            ?.takeIf { it.contains("-->") }?.let { return it }
        val isi = runCatching { berkasSub(id, episode)?.readText() }
            .getOrNull()?.takeIf { it.contains("-->") } ?: return null
        simpanSubMemori("$id/$episode", "$PAGES/sub/$id/$episode.vtt", isi)
        return isi
    }
}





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
/** Satu entri diff katalog: judul yang baru ada di katalog
 *  (episodeBaru=0) atau judul lama yang episode tertingginya naik
 *  (episodeBaru=nomor episode baru tertinggi). Bukan barisan
 *  Beranda sendiri: entri ini diintegrasikan ke barisan yang
 *  sudah ada (Episode Terbaru di depan, lencana BARU/EP n). */
data class EntriBaru(
    val id: Int, val episodeBaru: Int,
    val urutanMasuk: Long = 0, val masukPadaMs: Long = 0,
)

/** Urutan resmi server: urutanMasuk terbesar dulu, lalu
 *  masukPada terbaru. Tanpa metadata resmi urutan asal
 *  dipertahankan (sort stabil), tidak dikarang. */
fun urutResmiMasuk(entri: List<EntriBaru>): List<EntriBaru> =
    entri.sortedWith(
        compareByDescending<EntriBaru> { it.urutanMasuk }
            .thenByDescending { it.masukPadaMs })

/** masukPada server bisa epoch detik/ms (angka/teks angka)
 *  atau ISO-8601. Gagal urai = 0, bukan waktu karangan. */
fun uraiMasukPadaMs(nilai: Any?): Long {
    val angka = when (nilai) {
        is Number -> nilai.toLong()
        is String -> nilai.trim().toLongOrNull()
        else -> null
    }
    if (angka != null && angka > 0) {
        // Epoch detik 10 digit -> ms; ms 13 digit apa adanya.
        return if (angka < 100_000_000_000L) angka * 1000 else angka
    }
    val teks = (nilai as? String)?.trim().orEmpty()
    if (teks.isBlank()) return 0
    return runCatching { java.time.Instant.parse(teks).toEpochMilli() }
        .recoverCatching {
            java.time.OffsetDateTime.parse(teks).toInstant().toEpochMilli()
        }.getOrDefault(0)
}

/** Diff murni katalog lama -> baru. Katalog tidak membawa tanggal
 *  masuk per judul, jadi jalur paling benar di HP adalah membanding
 *  cache lama dengan katalog segar: id yang belum ada = judul baru,
 *  id lama yang episode/subEpisode tertingginya naik = episode baru.
 *  Judul baru didahulukan sesuai urutan katalog baru, lalu episode
 *  baru; tidak ada id ganda. */
fun diffBaru(lama: List<Judul>, baru: List<Judul>): List<EntriBaru> {
    if (lama.isEmpty() || baru.isEmpty()) return emptyList()
    val lamaPerId = lama.associateBy { it.id }
    fun tertinggi(j: Judul) = maxOf(j.episode, j.subEpisode.maxOrNull() ?: 0)
    val hasil = mutableListOf<EntriBaru>()
    for (j in baru) {
        // Judul sembunyi tidak pernah jadi entri tampil.
        if (j.sembunyi) continue
        val l = lamaPerId[j.id]
        // Belum ada, atau dulu sembunyi lalu tampil lagi:
        // sama-sama baru masuk katalog tampil.
        if (l == null || l.sembunyi) hasil += EntriBaru(
            j.id, 0, j.urutanMasuk, j.masukPadaMs)
        else if (tertinggi(j) > tertinggi(l)) hasil += EntriBaru(
            j.id, tertinggi(j), j.urutanMasuk, j.masukPadaMs)
    }
    return urutResmiMasuk(hasil.distinctBy { it.id })
}

/** Versi dari kepala teks katalog; 0 bila tidak terbaca. */
fun versiDariTeks(teks: String): Int =
    Regex("\"versi\"\\s*:\\s*(\\d+)").find(teks.take(200))
        ?.groupValues?.get(1)?.toIntOrNull() ?: 0

/** Anti-turun versi: katalog segar hanya boleh menimpa cache bila
 *  versinya tidak lebih lama. Versi tak terbaca (0) tidak menimpa
 *  cache berversi; tanpa cache apa pun boleh dipakai. */
fun bolehTimpa(versiCache: Int, versiSegar: Int): Boolean =
    versiCache <= 0 || versiSegar >= versiCache

/** Normalisasi bahasaDasar katalog ke kode aplikasi:
 *  kosong/field lama = "id", in->id, zh*->zh-Hans,
 *  en-US->en dan sejenisnya. Kode di luar set global tetap
 *  dikembalikan apa adanya sebagai bahasa sumber terjemahan
 *  (ML Kit yang menilai dukungannya), bukan dikarang id. */
fun normalisasiBahasaDasar(kode: String): String {
    val bersih = kode.trim().lowercase()
    if (bersih.isBlank()) return "id"
    if (bersih.startsWith("zh")) return "zh-Hans"
    val dasar = bersih.substringBefore('-').substringBefore('_')
    return if (dasar == "in") "id" else dasar
}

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
    /** Batch diff katalog terakhir; diintegrasikan ke barisan
     *  Beranda yang sudah ada, bukan rail tersendiri. */
    @Volatile var baruMasuk: List<EntriBaru> = emptyList()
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
        val versi = versiDariTeks(teks)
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

    private fun simpanBaruMasuk(ctx: Context, entri: List<EntriBaru>, versi: Int) {
        baruMasuk = entri
        runCatching {
            val arr = org.json.JSONArray()
            entri.forEach { arr.put(org.json.JSONArray().put(it.id)
                .put(it.episodeBaru).put(it.urutanMasuk)
                .put(it.masukPadaMs)) }
            val o = JSONObject().put("versi", versi)
                .put("waktu", System.currentTimeMillis())
                .put("sumber", "diff").put("entri", arr)
            File(ctx.filesDir, "baru-masuk.json").writeText(o.toString())
        }
    }

    /** Baca batch diff tersimpan; batch lebih tua dari 14 hari
     *  dibuang. Tanpa berkas = belum ada diff terbukti, kosong.
     *  Seed ekor katalog DIBUANG (tangkapan HP 2026-12-24: ekor
     *  "terbaru" menangkap batch lama Guan Hai Ce dkk, bukan judul
     *  yang benar baru masuk): batch lama tanpa penanda
     *  sumber=diff adalah seed, hapus dan jangan tampilkan. */
    private fun muatBaruMasuk(ctx: Context, daftar: List<Judul>) {
        val berkas = File(ctx.filesDir, "baru-masuk.json")
        if (!berkas.exists()) { baruMasuk = emptyList(); return }
        runCatching {
            val o = JSONObject(berkas.readText())
            if (o.optString("sumber") != "diff") {
                baruMasuk = emptyList(); berkas.delete(); return
            }
            val umur = System.currentTimeMillis() - o.optLong("waktu")
            if (umur > 14L * 24 * 60 * 60 * 1000) {
                baruMasuk = emptyList(); berkas.delete(); return
            }
            val arr = o.optJSONArray("entri") ?: org.json.JSONArray()
            val tampilPerId = daftar.filter { !it.sembunyi }
                .associateBy { it.id }
            baruMasuk = urutResmiMasuk(List(arr.length()) {
                val a = arr.getJSONArray(it)
                val j = tampilPerId[a.optInt(0)]
                EntriBaru(a.getInt(0), a.getInt(1),
                    // Metadata resmi katalog segar menang atas
                    // simpanan lama; format lama 2 kolom tetap bisa.
                    j?.urutanMasuk ?: a.optLong(2),
                    j?.masukPadaMs ?: a.optLong(3))
            }.filter { daftar.isEmpty() || it.id in tampilPerId })
        }
    }

    /** Versi katalog di server (cek ringan); null bila gagal.
     *  Dipakai supaya cache 10 menit tidak menahan judul baru:
     *  server lebih baru = ambil katalog segar sekarang. */
    suspend fun versiServer(): Int? = withContext(Dispatchers.IO) {
        runCatching {
            val cepat = http.newBuilder().callTimeout(5, TimeUnit.SECONDS).build()
            cepat.newCall(Request.Builder().url("$SERVER/api/katalog-status").build())
                .execute().use { r ->
                    if (!r.isSuccessful) return@use null
                    val o = JSONObject(r.body?.string() ?: "")
                    val d = o.optJSONObject("data") ?: o
                    d.optInt("versi").takeIf { it > 0 }
                }
        }.getOrNull()
    }

    /** Katalog dari cache disk (tanpa jaringan); null bila belum ada/rusak. */
    suspend fun dariCache(ctx: Context): List<Judul>? = withContext(Dispatchers.IO) {
        konteks = ctx.applicationContext
        muatAturanCache(ctx)
        runCatching {
            val teks = File(ctx.filesDir, "katalog.json").readText()
            catatVersi(ctx, teks)
            uraiKatalog(teks).takeIf { it.isNotEmpty() }
                ?.also { muatBaruMasuk(ctx, it) }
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
            val daftarCache = runCatching { uraiKatalog(teksCache) }.getOrNull()
                ?.takeIf { it.isNotEmpty() }
            if (daftarCache != null) {
                catatVersi(ctx, teksCache)
                muatBaruMasuk(ctx, daftarCache)
                val vServer = versiServer()
                if (vServer == null || vServer <= versiKatalog) {
                    // Aturan SELALU disegarkan di latar walau
                    // katalog segar: alamat penyiap/sumber bisa
                    // berubah tanpa katalog berubah.
                    lingkupLatar.launch { segarkanAturan(ctx) }
                    return@withContext daftarCache
                }
                // Server lebih baru: jatuh ke pengambilan segar di bawah
                // walau cache belum 10 menit, supaya judul/episode baru
                // langsung terlihat tanpa menunggu cache kedaluwarsa.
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
        val teksSegar = segar
        urai(teksSegar)?.let { daftarSegar ->
            val teksCacheLama = runCatching { berkas.readText() }.getOrNull()
            val versiCache = teksCacheLama?.let { versiDariTeks(it) } ?: 0
            val versiSegar = versiDariTeks(teksSegar!!)
            if (!bolehTimpa(versiCache, versiSegar)) {
                // Cadangan Pages lebih lama dari cache: jangan timpa,
                // jangan tampilkan katalog mundur.
                val lama = urai(teksCacheLama)
                if (lama != null) {
                    catatVersi(ctx, teksCacheLama!!)
                    muatBaruMasuk(ctx, lama)
                    return@withContext lama
                }
            }
            // Diff SEBELUM cache ditimpa: inilah sumber entri baru.
            val daftarLama = urai(teksCacheLama)
            val diff = if (daftarLama != null) diffBaru(daftarLama, daftarSegar)
                else emptyList()
            // Tulis ke berkas sementara dulu supaya cache tidak setengah jadi.
            runCatching {
                val sementara = File(ctx.filesDir, "katalog.tmp")
                sementara.writeText(teksSegar)
                check(sementara.renameTo(berkas))
            }
            catatVersi(ctx, teksSegar)
            when {
                diff.isNotEmpty() -> simpanBaruMasuk(ctx, diff, versiSegar)
                // Tanpa cache lama tidak ada diff terbukti:
                // jangan karang dari ekor katalog.
                daftarLama == null -> simpanBaruMasuk(ctx, emptyList(), versiSegar)
                else -> muatBaruMasuk(ctx, daftarSegar)
            }
            return@withContext daftarSegar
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
                // Dasar baru sinopsisDasar+bahasaDasar;
                // fallback field lama sinopsis = Indonesia
                // (katalog lama memang berbahasa Indonesia,
                // penanda jujur bahasaDasar="id" di bawah).
                sinopsisDasar = o.optString("sinopsisDasar")
                    .ifBlank { o.optString("sinopsis") },
                bahasaDasar = normalisasiBahasaDasar(
                    o.optString("bahasaDasar")),
                baris = o.optJSONArray("baris")?.let { g -> List(g.length()) { g.optString(it) } } ?: emptyList(),
                subEpisode = o.optJSONArray("subEpisode")?.let { g -> List(g.length()) { g.optInt(it) } } ?: emptyList(),
                durasiDetik = o.optInt("durasi"),
                cadanganId = o.optInt("cadanganId"),
                cadanganRute = o.optString("cadanganRute"),
                bersihTambahan = o.optJSONArray("bersihTambahan")?.let { g -> List(g.length()) { g.optString(it) } } ?: emptyList(),
                tolakPenyedia = o.optJSONArray("tolakPenyedia")?.let { g -> List(g.length()) { g.optString(it) } } ?: emptyList(),
                cadanganEpisode = o.optJSONArray("cadanganEpisode")?.let { g -> List(g.length()) { g.optInt(it) } } ?: emptyList(),
                sembunyi = o.optBoolean("sembunyi", false),
                urutanMasuk = o.optLong("urutanMasuk", 0),
                masukPadaMs = uraiMasukPadaMs(o.opt("masukPada")),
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

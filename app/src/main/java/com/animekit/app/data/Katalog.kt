package com.animekit.app.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
    // Episode tertinggi TERBUKTI tampil, bukan angka
    // metadata rencana: metadata naik tanpa episode
    // terbukti bukan episode baru di Episode Terbaru.
    fun tertinggi(j: Judul) = j.episodeTampil.maxOrNull() ?: 0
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

/** Hasil cek versi server. GAGAL bukan SAMA: jaringan gagal
 *  tidak boleh dianggap katalog sudah terbaru (akar judul baru
 *  tidak tampil 2026-12-25). */
enum class HasilCekVersi { SAMA, LEBIH_BARU, GAGAL }

fun hasilCekVersi(versiCache: Int, versiServer: Int?): HasilCekVersi =
    when {
        versiServer == null || versiServer <= 0 -> HasilCekVersi.GAGAL
        versiServer > versiCache -> HasilCekVersi.LEBIH_BARU
        else -> HasilCekVersi.SAMA
    }

/** Throttle foreground hanya sesudah sinkron TERBUKTI sama/baru
 *  berhasil. Belum pernah sukses (0) atau sukses terakhir sudah
 *  lewat jeda = cek sekarang juga; kegagalan tidak dicatat
 *  sebagai sukses sehingga tidak pernah menahan cek berikut. */
fun bolehCekForeground(suksesTerakhirMs: Long, sekarangMs: Long,
                       jedaMs: Long = 60_000L): Boolean =
    suksesTerakhirMs <= 0L || sekarangMs - suksesTerakhirMs >= jedaMs

/** Coba ulang terbatas untuk cek versi/unduh katalog: gagal
 *  sesaat di jaringan seluler dicoba lagi dengan jeda pendek,
 *  bukan menyerah diam-diam sampai aplikasi dibuka ulang.
 *  Mengembalikan null hanya bila semua percobaan gagal. */
suspend fun <T> cobaUlangSinkron(
    percobaan: Int = 3,
    jedaMs: Long = 700L,
    tidur: suspend (Long) -> Unit = { delay(it) },
    blok: suspend () -> T?,
): T? {
    repeat(percobaan.coerceAtLeast(1)) { ke ->
        blok()?.let { return it }
        if (ke < percobaan - 1) tidur(jedaMs * (ke + 1))
    }
    return null
}

/** Pilih daftar yang tampil: segar hanya bila terurai utuh dan
 *  versinya tidak mundur; selain itu cache sehat tetap tampil
 *  (parse gagal tidak merusak yang sudah benar). */
fun pilihKatalogAman(cache: List<Judul>?, segar: List<Judul>?,
                     versiCache: Int, versiSegar: Int): List<Judul>? =
    if (!segar.isNullOrEmpty() && bolehTimpa(versiCache, versiSegar))
        segar else cache

/** Normalisasi bahasaDasar katalog ke kode aplikasi:
 *  kosong/field lama = "id", in->id, zh*->zh-Hans,
 *  en-US->en dan sejenisnya. Kode lain dikembalikan apa
 *  adanya; hanya "en" yang sinopsisnya ditampilkan. */
fun normalisasiBahasaDasar(kode: String): String {
    val bersih = kode.trim().lowercase()
    if (bersih.isBlank()) return "id"
    if (bersih.startsWith("zh")) return "zh-Hans"
    val dasar = bersih.substringBefore('-').substringBefore('_')
    return if (dasar == "in") "id" else dasar
}

object Katalog {
    /** Basis utama APK: domain API resmi. Layanan cadangan
     *  bertingkat (replica baca-saja, kontrak sama) hanya
     *  dipakai failover otomatis di InterceptorJalur sesudah
     *  kegagalan tingkat aktif terkonfirmasi; alamatnya
     *  tertanam samar, tidak tampil di layar, dan aturan
     *  jarak jauh tidak bisa mengubahnya. Cache katalog sehat
     *  di disk tetap dipakai dan versi lebih tua dari
     *  cadangan tidak menimpa mundur (bolehTimpa/delta versi
     *  mundur). */
    const val API_UTAMA = "https://api.animekit.my.id"
    /** ServerGO resmi (Animekit Go): rute eksternal
     *  {host}/api/{katalog.ringkas,aturan.json,katalog-status,
     *  stream/...,sub-terjemah,gambar/...}. */
    const val JALUR_API = "/api"
    val basisUtama = API_UTAMA + JALUR_API
    /** Basis penyiap yang terlihat kode: utama saja; failover
     *  ke cadangan terjadi di lapisan HTTP, bukan daftar
     *  ini, supaya tidak ada alamat cadangan di UI/aturan. */
    val penyiapBawaan = listOf(basisUtama)
    @Volatile var daftarPenyiap: List<String> = penyiapBawaan
    /** Basis Go aktif untuk membangun URL: utama; interceptor
     *  mengalihkan ke cadangan saat failover aktif. */
    @Volatile var basisAktif: String? = null
        private set

    fun catatBasisAktif(basis: String) {
        if (basis in penyiapBawaan) basisAktif = basis
    }

    fun basisAktifAtauUtama(): String =
        basisAktif?.takeIf { it in daftarPenyiap }
            ?: daftarPenyiap.firstOrNull() ?: basisUtama

    /** Urutan coba basis Go: utama saja di permukaan kode. */
    fun urutanBasis(): List<String> =
        (listOfNotNull(basisAktif) + daftarPenyiap).distinct()

    /**
     * Daftar penyiap dari aturan jarak jauh TIDAK mengubah
     * basis APK: apa pun isi aturan (domain lama, cadangan
     * pihak ketiga, kosong), basis tetap utama dan failover
     * hanya ke cadangan tertanam di build.
     */
    fun normalisasiPenyiap(daftar: List<String>): List<String> =
        penyiapBawaan

    /** Failover bertingkat dari layanan utama; satu mesin
     *  bersama semua turunan klien di bawah (newBuilder
     *  mewarisi interceptor), jadi katalog/delta/detail/
     *  stream/sub berpindah dan kembali bersama. */
    val jalurLayanan = InterceptorJalur(
        hostUtama = java.net.URI(API_UTAMA).host,
        probeCepat = ::probeStatusCepat)

    val http: OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(jalurLayanan)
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

    /** Konteks aplikasi untuk cache disk prefetch sinopsis. */
    fun konteksAplikasi(): Context? = konteks
    @Volatile var versiKatalog: Int = 0
        private set
    /** Batch diff katalog terakhir; diintegrasikan ke barisan
     *  Beranda yang sudah ada, bukan rail tersendiri. */
    @Volatile var baruMasuk: List<EntriBaru> = emptyList()
        private set
    private val lingkupLatar =
        CoroutineScope(Dispatchers.IO + SupervisorJob())
    /** Satu unduhan katalog pada satu waktu: pemicu awal,
     *  foreground, dan pekerja latar tidak mengunduh dobel dan
     *  cache lama tidak bisa menimpa hasil yang lebih baru. */
    private val kunciMuat = Mutex()
    /** Waktu sinkron terakhir yang TERBUKTI sama atau berhasil
     *  mengambil yang baru. Kegagalan tidak mengisi ini. */
    @Volatile var sinkronSuksesTerakhirMs: Long = 0L
        private set

    private fun catatSinkronSukses() {
        sinkronSuksesTerakhirMs = System.currentTimeMillis()
    }

    private fun terapkanAturan(o: JSONObject) {
        // Alamat statis tambahan dari konfigurasi (mis. Pages)
        // hanya menambah cermin artefak sesudah cdn utama;
        // basis API tidak berubah oleh aturan.
        konteks?.let { ctx ->
            for (kunci in listOf("statis", "pages", "cdn")) {
                val url = o.optString(kunci).ifBlank {
                    o.optJSONObject(kunci)?.optString("url") ?: ""
                }
                if (url.isNotBlank())
                    Statis.simpanCerminTambahan(ctx, url)
            }
        }
        // Isi penyiap aturan/cache lama diabaikan total:
        // basis APK tetap utama; failover tertanam saja.
        val p = o.optJSONArray("penyiap")
        if (p != null) {
            daftarPenyiap = normalisasiPenyiap(
                List(p.length()) { p.optString(it) })
        }
    }

    private fun muatAturanCache(ctx: Context) {
        runCatching {
            val teks = File(ctx.filesDir, "aturan.json").readText()
            terapkanAturan(JSONObject(teks))
        }
    }

    private suspend fun segarkanAturan(ctx: Context) {
        // Aturan dari basis utama (/api/aturan.json); saat
        // failover aktif interceptor mengalihkannya ke layanan
        // kedua berkontrak sama. Gagal total: aturan cache
        // disk tetap dipakai.
        val cepat = http.newBuilder()
            .callTimeout(8, TimeUnit.SECONDS).build()
        for (basis in urutanBasis()) {
            val teks = cobaBatal {
                cepat.newCall(Request.Builder()
                    .url("$basis/aturan.json").build())
                    .batalBisa { r ->
                        if (r.isSuccessful) r.body?.string() else null
                    }
            }.getOrNull()
            if (!teks.isNullOrBlank() && runCatching {
                    terapkanAturan(JSONObject(teks)); true
                }.getOrDefault(false)) {
                catatBasisAktif(basis)
                runCatching {
                    File(ctx.filesDir, "aturan.json").writeText(teks)
                }
                return
            }
        }
    }

    /** Catat versi katalog; versi naik = cache sub lama dibuang. */
    private fun catatVersi(ctx: Context, teks: String) {
        // Versi di kepala katalog; jangan urai JSON multi-MB lagi.
        catatVersiAngka(ctx, versiDariTeks(teks))
    }

    private fun catatVersiAngka(ctx: Context, versi: Int) {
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

    private fun berkasOverlay(ctx: Context) =
        File(ctx.filesDir, "katalog-delta.json")

    /** Overlay delta persisten; rusak/absen = null dan cache
     *  dasar sehat yang dipakai, bukan galat tampil. */
    private fun bacaOverlay(ctx: Context): OverlayDelta? =
        runCatching {
            berkasOverlay(ctx).takeIf { it.exists() }
                ?.readText()?.let { uraiOverlay(it) }
        }.getOrNull()

    /** Daftar cache efektif: dasar + overlay yang cocok versi
     *  dasarnya. Overlay tidak cocok/rusak diabaikan. */
    private fun gabungCacheOverlay(
        daftarDasar: List<Judul>?, versiDasar: Int,
        overlay: OverlayDelta?,
    ): List<Judul>? {
        if (daftarDasar == null || overlay == null) return daftarDasar
        return terapkanOverlay(daftarDasar, versiDasar, overlay)
            ?.daftar ?: daftarDasar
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
        // 8 dtk per percobaan, 3 percobaan jeda pendek: cek
        // ringan di 4G yang sesaat macet tidak langsung menyerah.
        // no-cache supaya perantara tidak menyajikan versi basi.
        cobaUlangSinkron(percobaan = 3, jedaMs = 600L) {
            val cepat = http.newBuilder()
                .callTimeout(8, TimeUnit.SECONDS).build()
            var hasil: Int? = null
            for (url in urutanBasis().map { "$it/katalog-status" }) {
                val versi = cobaBatal {
                    cepat.newCall(Request.Builder().url(url)
                        .header("Cache-Control", "no-cache").build())
                        .batalBisa { r ->
                            if (!r.isSuccessful) return@batalBisa null
                            val o = JSONObject(r.body?.string() ?: "")
                            val d = o.optJSONObject("data") ?: o
                            d.optInt("versi").takeIf { it > 0 }
                        }
                }.getOrNull()
                if (versi != null) {
                    urutanBasis().firstOrNull { url.startsWith(it) }
                        ?.let { catatBasisAktif(it) }
                    hasil = versi
                    break
                }
            }
            hasil
        }
    }

    private data class HasilSegar(
        val teks: String?, val dariRingkas: Boolean,
        val ringkas304: Boolean = false,
        /** ETag respons segar; disimpan pemanggil HANYA sesudah
         *  teks terurai utuh dan cache tertulis, supaya ETag
         *  isi baru tidak pernah menempel pada cache lama. */
        val etagBaru: String? = null)

    /** ETag hanya dipercaya bila tercatat milik versi cache
     *  yang sama. ETag lama tanpa versi pasangan (keadaan
     *  sebelum perbaikan ini) tidak dikirim: satu unduh penuh
     *  menyembuhkan pasangan cache+ETag yang mungkin timpang. */
    private fun etagRingkas(ctx: Context, versiCache: Int): String {
        val prefs = ctx.getSharedPreferences("katalog", Context.MODE_PRIVATE)
        if (versiCache <= 0 ||
            prefs.getInt("etagVersi", 0) != versiCache) return ""
        return prefs.getString("etagRingkas", "") ?: ""
    }

    private fun simpanEtagRingkas(ctx: Context, etag: String,
                                  versi: Int = 0) {
        ctx.getSharedPreferences("katalog", Context.MODE_PRIVATE)
            .edit().putString("etagRingkas", etag)
            .putInt("etagVersi", versi).apply()
    }

    /**
     * Ambil katalog segar dari basis utama (failover lapisan
     * HTTP ke layanan kedua bila utama gagal terkonfirmasi):
     * ringkas Go dengan
     * If-None-Match ETag tersimpan (304 = cache masih persis);
     * hasil ringkas diubah Ringkas.keTeksPenuh ke format penuh
     * lama supaya cache/diff/anti-turun satu jalur. Gagal
     * jaringan mengembalikan teks null dan pemanggil memakai
     * cache katalog sehat terakhir di disk HP. katalog.json
     * Go TIDAK dipakai: handler itu
     * membuang masukPada/urutanMasuk/bahasaDasar/sinopsisDasar.
     */
    private suspend fun ambilKatalogSegar(
        ctx: Context, berkas: File, pakaiEtag: Boolean,
        versiCache: Int = 0,
    ): HasilSegar {
        val etag = if (pakaiEtag && berkas.exists() && berkas.length() > 0)
            etagRingkas(ctx, versiCache) else ""
        // 25 dtk per percobaan (dokumen terkompres ~2 MB di 4G
        // lambat), 3 percobaan jeda pendek. 304 adalah sukses
        // dan tidak diulang; gagal jaringan/5xx/isi rusak diulang.
        val hasil = cobaUlangSinkron(percobaan = 3, jedaMs = 800L) {
            var satu: HasilSegar? = null
            for (basis in urutanBasis()) {
                val klien = http.newBuilder()
                    .callTimeout(25, TimeUnit.SECONDS).build()
                satu = cobaBatal {
                    val permintaan = Request.Builder()
                        .url("$basis/katalog.ringkas")
                        .header("Cache-Control", "no-cache")
                    if (etag.isNotBlank())
                        permintaan.header("If-None-Match", etag)
                    klien.newCall(permintaan.build()).batalBisa { r ->
                        when {
                            r.code == 304 ->
                                HasilSegar(null, true, ringkas304 = true)
                            r.isSuccessful -> {
                                val teksPenuh = r.body?.string()
                                    ?.let { Ringkas.keTeksPenuh(it) }
                                if (teksPenuh != null) HasilSegar(
                                    teksPenuh, dariRingkas = true,
                                    etagBaru = r.header("ETag")
                                        ?.takeIf { it.isNotBlank() })
                                else null
                            }
                            else -> null
                        }
                    }
                }.getOrNull()
                if (satu != null) {
                    catatBasisAktif(basis)
                    break
                }
            }
            satu
        }
        // Semua percobaan gagal: teks null, muat() memakai cache
        // disk dan TIDAK menandai sinkron berhasil.
        return hasil ?: HasilSegar(null, dariRingkas = false)
    }

    /** Katalog dari cache disk (tanpa jaringan); null bila belum ada/rusak. */
    suspend fun dariCache(ctx: Context): List<Judul>? = withContext(Dispatchers.IO) {
        konteks = ctx.applicationContext
        muatAturanCache(ctx)
        runCatching {
            // Cache terlalu tua tidak tampil seketika: muat()
            // mencoba jaringan dulu (luring tetap memakainya).
            val ubah = maxOf(File(ctx.filesDir, "katalog.json").lastModified(),
                berkasOverlay(ctx).lastModified())
            if (kesegaran(ubah, System.currentTimeMillis(),
                    maksMs = KATALOG_INSTAN_MAKS_MS) ==
                Kesegaran.KEDALUWARSA) return@runCatching null
            val teks = File(ctx.filesDir, "katalog.json").readText()
            val versiDasar = versiDariTeks(teks)
            val overlay = bacaOverlay(ctx)
                ?.takeIf { it.dari == versiDasar }
            catatVersiAngka(ctx, overlay?.versi ?: versiDasar)
            val dasar = uraiKatalog(teks).takeIf { it.isNotEmpty() }
            gabungCacheOverlay(dasar, versiDasar, overlay)
                ?.also { muatBaruMasuk(ctx, it) }
        }.getOrNull() ?: Statis.dariLokal(ctx)
            ?.also { muatBaruMasuk(ctx, it) }
    }

    /**
     * Muat katalog dengan sinkron langsung:
     * - cache tampil seketika dari disk (dariCache di UI), lalu
     *   fungsi ini membuktikan ke server apakah ada yang baru;
     * - ada ETag: langsung permintaan bersyarat (304 kecil bila
     *   sama, isi penuh bila berubah), tanpa cek status berurutan
     *   yang menambah satu perjalanan jaringan;
     * - tanpa ETag: cek versi dulu supaya tidak unduh penuh
     *   percuma; cek GAGAL bukan berarti sama, tetap unduh;
     * - gagal jaringan tidak menandai sinkron berhasil, jadi
     *   pemicu berikut (foreground/ulang UI) langsung mencoba
     *   lagi, tidak ditahan throttle;
     * - aturan disegarkan di latar dan TIDAK ditunggu, katalog
     *   segar mengganti UI begitu terurai.
     */
    suspend fun muat(ctx: Context, paksa: Boolean = false): List<Judul> =
        kunciMuat.withLock { muatDalam(ctx, paksa) }

    private suspend fun muatDalam(
        ctx: Context, paksa: Boolean,
    ): List<Judul> = withContext(Dispatchers.IO) {
        konteks = ctx.applicationContext
        muatAturanCache(ctx)
        lingkupLatar.launch { segarkanAturan(ctx) }
        val berkas = File(ctx.filesDir, "katalog.json")
        fun urai(teks: String?): List<Judul>? = runCatching {
            teks?.let { uraiKatalog(it) }?.takeIf { it.isNotEmpty() }
        }.getOrNull()

        // Cache dibaca sekali; urainya malas (lazy) supaya
        // unduhan jaringan mulai duluan dan urai cache berjalan
        // bersamaan, bukan antre di depan jaringan. Hasil urai
        // dipakai ulang untuk tampil, diff, dan jalan pulang:
        // dokumen 10 ribu judul tidak diurai tiga kali di HP.
        val teksCacheAwal = runCatching { berkas.readText() }.getOrNull()
        val versiDasarAwal = teksCacheAwal?.let { versiDariTeks(it) } ?: 0
        // Overlay delta di atas cache dasar: versi efektif dan
        // daftar efektif yang dipakai delta/diff/tampil.
        val overlayAwal = bacaOverlay(ctx)
            ?.takeIf { it.dari == versiDasarAwal }
        val daftarCacheAwal: List<Judul>? by lazy {
            gabungCacheOverlay(
                urai(teksCacheAwal), versiDasarAwal, overlayAwal) }
        val versiCacheAwal = overlayAwal?.versi ?: versiDasarAwal
        if (teksCacheAwal != null) catatVersiAngka(ctx, versiCacheAwal)
        val ubahTerakhir = maxOf(
            if (berkas.exists()) berkas.lastModified() else 0L,
            berkasOverlay(ctx).takeIf { it.exists() }
                ?.lastModified() ?: 0L)
        val cacheSegarUmur = berkas.exists() &&
            System.currentTimeMillis() - ubahTerakhir < 10 * 60 * 1000L

        // Statis dulu: manifest ETag/304 di cdn utama lalu
        // cadangan api..api5, hanya shard berubah diunduh dan
        // hash-nya diverifikasi. Berhasil = katalog lokal
        // utuh (Beranda/Cari/Detail nol server). Gagal/lebih
        // tua = null dan seluruh jalur lama di bawah berjalan
        // persis seperti sebelum statis ada.
        val hasilStatis = Statis.sinkron(
            ctx, versiCacheAwal, paksa = paksa)
        if (hasilStatis != null) {
            val cacheLama = daftarCacheAwal
            if (hasilStatis.tidakBerubah && cacheLama != null &&
                hasilStatis.versi == versiCacheAwal) {
                runCatching {
                    berkas.setLastModified(System.currentTimeMillis())
                }
                muatBaruMasuk(ctx, cacheLama)
                catatSinkronSukses()
                return@withContext cacheLama
            }
            val daftarStatis = hasilStatis.daftar
            val diffStatis = if (cacheLama != null)
                diffBaru(cacheLama, daftarStatis) else emptyList()
            val tertulisStatis = runCatching {
                val sementara = File(ctx.filesDir, "katalog.tmp")
                sementara.writeText(
                    teksKatalog(daftarStatis, hasilStatis.versi))
                check(sementara.renameTo(berkas))
                true
            }.getOrDefault(false)
            if (tertulisStatis) {
                runCatching { berkasOverlay(ctx).delete() }
                // Dasar statis bukan pasangan ETag ringkas lama.
                simpanEtagRingkas(ctx, "")
                simpanEtagRingkas2(ctx, "")
            }
            catatVersiAngka(ctx, hasilStatis.versi)
            when {
                diffStatis.isNotEmpty() -> simpanBaruMasuk(
                    ctx, diffStatis, hasilStatis.versi)
                cacheLama == null -> simpanBaruMasuk(
                    ctx, emptyList(), hasilStatis.versi)
                else -> muatBaruMasuk(ctx, daftarStatis)
            }
            catatSinkronSukses()
            return@withContext daftarStatis
        }

        // Tanpa ETag dan cache masih muda: cek versi ringan dulu.
        // Sama terbukti = selesai; lebih baru/gagal = unduh.
        var versiTarget = 0
        if (!paksa && cacheSegarUmur && teksCacheAwal != null &&
            etagRingkas(ctx, versiCacheAwal).isBlank()) {
            val vServer = versiServer()
            when (hasilCekVersi(versiCacheAwal, vServer)) {
                HasilCekVersi.SAMA -> daftarCacheAwal?.let {
                    muatBaruMasuk(ctx, it)
                    catatSinkronSukses()
                    return@withContext it
                }
                HasilCekVersi.LEBIH_BARU -> versiTarget = vServer ?: 0
                HasilCekVersi.GAGAL -> Unit // tetap unduh bersyarat
            }
        }

        // Delta dulu bila ada cache berversi: permintaan kecil
        // jalan bersamaan urai cache. Delta terbukti sama =
        // selesai tanpa unduh; delta berubah diterapkan dan
        // disimpan atomik sebagai overlay kecil di atas cache
        // dasar (kompaksi penuh hanya bila overlay membesar); delta
        // 404/penuh/rusak/hash tidak cocok = jatuh ke unduhan
        // penuh di bawah persis seperti sebelum delta ada.
        if (teksCacheAwal != null && versiCacheAwal > 0) {
            val hasilDelta = coroutineScope {
                val permintaan = async { ambilDeltaTeks(versiCacheAwal) }
                val cacheDelta = daftarCacheAwal
                cacheDelta?.let { muatBaruMasuk(ctx, it) }
                val teksDelta = permintaan.await()
                if (teksDelta != null && cacheDelta != null)
                    terapkanDelta(teksDelta, versiCacheAwal, cacheDelta,
                        hashCache = hashTersimpan(ctx, versiCacheAwal))
                else null
            }
            if (hasilDelta != null) {
                simpanHash(ctx, hasilDelta.hash, hasilDelta.versi)
                if (!hasilDelta.berubah) {
                    runCatching {
                        berkas.setLastModified(System.currentTimeMillis())
                    }
                    catatSinkronSukses()
                    return@withContext hasilDelta.daftar
                }
                val cacheLama = daftarCacheAwal
                val diff = if (cacheLama != null)
                    diffBaru(cacheLama, hasilDelta.daftar) else emptyList()
                // Persistensi atomik berkas kecil: overlay
                // akumulasi di atas cache dasar. Overlay yang
                // melewati batas perubahan dikompaksi sekali
                // menjadi katalog penuh baru + overlay dibuang.
                val overlayBaru = gabungOverlay(
                    overlayAwal, versiCacheAwal, hasilDelta)
                val perluKompaksi = overlayBaru.item.size +
                    overlayBaru.hapus.size >
                    batasPerubahanDelta(hasilDelta.daftar.size)
                if (perluKompaksi) {
                    val teksPenuhBaru = teksKatalog(
                        hasilDelta.daftar, hasilDelta.versi)
                    val tertulisPenuh = runCatching {
                        val sementara = File(ctx.filesDir, "katalog.tmp")
                        sementara.writeText(teksPenuhBaru)
                        check(sementara.renameTo(berkas))
                        true
                    }.getOrDefault(false)
                    if (tertulisPenuh) {
                        runCatching { berkasOverlay(ctx).delete() }
                        // Dasar baru bukan pasangan ETag ringkas
                        // lama; jalur penuh berikut ambil penuh
                        // sekali untuk memasang ETag baru.
                        simpanEtagRingkas(ctx, "")
                    }
                } else {
                    // Gagal tulis overlay: daftar sesi ini tetap
                    // tampil, sinkron berikut meminta delta dari
                    // versi efektif lama lagi. ETag dasar tetap
                    // sah karena berkas dasar tidak berubah.
                    runCatching {
                        val sementara =
                            File(ctx.filesDir, "katalog-delta.tmp")
                        sementara.writeText(teksOverlay(overlayBaru))
                        check(sementara.renameTo(berkasOverlay(ctx)))
                    }
                }
                catatVersiAngka(ctx, hasilDelta.versi)
                when {
                    diff.isNotEmpty() ->
                        simpanBaruMasuk(ctx, diff, hasilDelta.versi)
                    cacheLama == null ->
                        simpanBaruMasuk(ctx, emptyList(), hasilDelta.versi)
                    else -> muatBaruMasuk(ctx, hasilDelta.daftar)
                }
                catatSinkronSukses()
                return@withContext hasilDelta.daftar
            }
        }

        // Katalog ringan ringkas=2 sebelum katalog penuh lama:
        // jauh lebih kecil, field detail judul lama dipertahankan
        // dari cache, sinopsis judul baru diambil Detail saat
        // dibuka. Gagal/field kurang = jatuh ke jalur lama di
        // bawah persis seperti sebelum ringkas=2 ada.
        val mentah2 = ambilRingkas2(ctx, versiCacheAwal)
        if (mentah2 != null && mentah2.tidakBerubah304) {
            val cache304 = daftarCacheAwal
            if (cache304 != null && versiCacheAwal >= versiTarget) {
                runCatching {
                    berkas.setLastModified(System.currentTimeMillis())
                }
                catatSinkronSukses()
                return@withContext cache304
            }
            simpanEtagRingkas2(ctx, "")
        }
        val hasil2 = mentah2?.teks?.let { uraiRingkas2(it) }
        if (hasil2 != null) {
            val cacheLama2 = daftarCacheAwal
            if (cacheLama2 != null && hasil2.versi < versiCacheAwal) {
                // Anti-turun sama jalur penuh: cache lebih baru
                // tetap tampil, server terbukti tidak lebih baru.
                catatSinkronSukses()
                return@withContext cacheLama2
            }
            val perIdLama = cacheLama2?.associateBy { it.id }
                ?: emptyMap()
            val daftarGabung = hasil2.daftar.map {
                gabungJudulBaru(perIdLama[it.id], it) }
            val diff2 = if (cacheLama2 != null)
                diffBaru(cacheLama2, daftarGabung) else emptyList()
            val tertulis2 = runCatching {
                val sementara = File(ctx.filesDir, "katalog.tmp")
                sementara.writeText(
                    teksKatalog(daftarGabung, hasil2.versi))
                check(sementara.renameTo(berkas))
                true
            }.getOrDefault(false)
            if (tertulis2) {
                runCatching { berkasOverlay(ctx).delete() }
                if (mentah2.etagBaru != null)
                    simpanEtagRingkas2(
                        ctx, mentah2.etagBaru, hasil2.versi)
                simpanHash(ctx, hasil2.hash, hasil2.versi)
            } else {
                // Tampil sesi ini; ETag tidak disimpan supaya
                // berikut mengambil isi lagi, bukan 304 kosong.
                simpanEtagRingkas2(ctx, "")
            }
            catatVersiAngka(ctx, hasil2.versi)
            when {
                diff2.isNotEmpty() ->
                    simpanBaruMasuk(ctx, diff2, hasil2.versi)
                cacheLama2 == null ->
                    simpanBaruMasuk(ctx, emptyList(), hasil2.versi)
                else -> muatBaruMasuk(ctx, daftarGabung)
            }
            catatSinkronSukses()
            return@withContext daftarGabung
        }

        // Unduhan mulai sekarang; urai cache berjalan bersamaan
        // di utas ini selagi jaringan bekerja.
        var hasilSegar = coroutineScope {
            val unduhan = async {
                ambilKatalogSegar(ctx, berkas, pakaiEtag = true,
                    versiCache = versiCacheAwal)
            }
            daftarCacheAwal?.let { muatBaruMasuk(ctx, it) }
            unduhan.await()
        }
        if (hasilSegar.ringkas304) {
            // 304 hanya dipercaya bila cache utuh dan tidak lebih
            // lama dari versi target yang sudah terbukti dari
            // status; selain itu ETag basi/racun, ambil penuh.
            val cache304 = daftarCacheAwal
            if (cache304 != null && teksCacheAwal != null &&
                versiCacheAwal >= versiTarget) {
                runCatching {
                    berkas.setLastModified(System.currentTimeMillis())
                }
                catatSinkronSukses()
                return@withContext cache304
            }
            simpanEtagRingkas(ctx, "")
            hasilSegar = ambilKatalogSegar(ctx, berkas, pakaiEtag = false)
        }

        val teksSegar = hasilSegar.teks
        val daftarSegar = urai(teksSegar)
        if (daftarSegar != null && teksSegar != null) {
            val versiSegar = versiDariTeks(teksSegar)
            val cacheLama = daftarCacheAwal
            val pilihan = pilihKatalogAman(
                cacheLama, daftarSegar, versiCacheAwal, versiSegar)
            if (pilihan === cacheLama && cacheLama != null) {
                // Segar lebih lama dari cache: jangan tampilkan
                // katalog mundur. Server terbukti tidak lebih
                // baru, jadi throttle foreground boleh berlaku.
                catatSinkronSukses()
                return@withContext cacheLama
            }
            val diff = if (cacheLama != null)
                diffBaru(cacheLama, daftarSegar) else emptyList()
            // Tulis sementara lalu ganti atomik; ETag baru hanya
            // disimpan sesudah tulisan berhasil.
            val tertulis = runCatching {
                val sementara = File(ctx.filesDir, "katalog.tmp")
                sementara.writeText(teksSegar)
                check(sementara.renameTo(berkas))
                true
            }.getOrDefault(false)
            if (tertulis) {
                // Dasar baru menggantikan overlay lama; overlay
                // yang gagal dibuang pun diabaikan karena versi
                // dasarnya tidak lagi cocok.
                runCatching { berkasOverlay(ctx).delete() }
                if (hasilSegar.dariRingkas && hasilSegar.etagBaru != null)
                    simpanEtagRingkas(ctx, hasilSegar.etagBaru, versiSegar)
                else if (!hasilSegar.dariRingkas)
                    simpanEtagRingkas(ctx, "")
            } else {
                // Isi segar tetap ditampilkan sesi ini, tetapi
                // ETag-nya tidak disimpan: unduhan berikut harus
                // mengambil penuh lagi, bukan 304 ke cache lama.
                simpanEtagRingkas(ctx, "")
            }
            catatVersi(ctx, teksSegar)
            when {
                diff.isNotEmpty() -> simpanBaruMasuk(ctx, diff, versiSegar)
                cacheLama == null ->
                    simpanBaruMasuk(ctx, emptyList(), versiSegar)
                else -> muatBaruMasuk(ctx, daftarSegar)
            }
            catatSinkronSukses()
            return@withContext daftarSegar
        }

        // Unduhan/urai gagal: cache sehat tetap tampil, ETag
        // dibuang supaya percobaan berikut mengambil penuh, dan
        // sinkron TIDAK ditandai berhasil.
        if (teksSegar != null) simpanEtagRingkas(ctx, "")
        daftarCacheAwal ?: emptyList()
    }

    private fun uraiKatalog(teks: String): List<Judul> {
        val arr = JSONObject(teks).optJSONArray("judul") ?: return emptyList()
        val hasil = mutableListOf<Judul>()
        for (i in 0 until arr.length()) {
            hasil += uraiJudul(arr.getJSONObject(i))
        }
        return hasil.filter { it.layakTampil() }.distinctBy { it.id }
    }

    /** Teks delta mentah; null = jalur penuh. 404/4xx dan isi
     *  kegedean berhenti seketika (server belum/tidak melayani
     *  delta untuk versi ini), gagal jaringan/5xx dicoba sekali
     *  lagi karena delta kecil jauh lebih murah daripada penuh. */
    private suspend fun ambilDeltaTeks(versiCache: Int): String? {
        repeat(2) { ke ->
            var berhenti = false
            var teks: String? = null
            for (basis in urutanBasis()) {
                val klien = http.newBuilder()
                    .callTimeout(12, TimeUnit.SECONDS).build()
                val hasil = cobaBatal {
                    klien.newCall(Request.Builder()
                        .url("$basis/katalog-delta?dari=$versiCache")
                        .header("Cache-Control", "no-cache").build())
                        .batalBisa { r ->
                            when {
                                r.isSuccessful ->
                                    r.body?.string()
                                        ?.takeIf { it.length <= 2_000_000 }
                                r.code in 400..499 -> { berhenti = true; null }
                                else -> null
                            }
                        }
                }.getOrNull()
                if (hasil != null) { teks = hasil; catatBasisAktif(basis); break }
                if (berhenti) break
            }
            if (teks != null) return teks
            if (berhenti) return null
            if (ke == 0) delay(600L)
        }
        return null
    }

    /** Token hash keadaan katalog tersimpan untuk versi itu;
     *  kosong bila tidak ada/tidak sepasang versi. */
    private fun hashTersimpan(ctx: Context, versi: Int): String {
        val prefs = ctx.getSharedPreferences("katalog", Context.MODE_PRIVATE)
        if (versi <= 0 || prefs.getInt("hashVersi", 0) != versi) return ""
        return prefs.getString("hashKatalog", "") ?: ""
    }

    private fun simpanHash(ctx: Context, hash: String, versi: Int) {
        if (hash.isBlank() || versi <= 0) return
        ctx.getSharedPreferences("katalog", Context.MODE_PRIVATE)
            .edit().putString("hashKatalog", hash)
            .putInt("hashVersi", versi).apply()
    }

    private fun etagRingkas2(ctx: Context, versiCache: Int): String {
        val prefs = ctx.getSharedPreferences("katalog", Context.MODE_PRIVATE)
        if (versiCache <= 0 ||
            prefs.getInt("etagVersi2", 0) != versiCache) return ""
        return prefs.getString("etagRingkas2", "") ?: ""
    }

    private fun simpanEtagRingkas2(
        ctx: Context, etag: String, versi: Int = 0,
    ) {
        ctx.getSharedPreferences("katalog", Context.MODE_PRIVATE)
            .edit().putString("etagRingkas2", etag)
            .putInt("etagVersi2", versi).apply()
    }

    private data class HasilRingkas2Mentah(
        val teks: String?, val etagBaru: String? = null,
        val tidakBerubah304: Boolean = false)

    /** Katalog ringan ringkas=2 (gzip jauh lebih kecil dari
     *  katalog penuh lama) dengan ETag bersyarat. Null/gagal =
     *  pemanggil jatuh ke katalog.ringkas lama yang utuh. */
    private suspend fun ambilRingkas2(
        ctx: Context, versiCache: Int,
    ): HasilRingkas2Mentah? {
        val etag = etagRingkas2(ctx, versiCache)
        repeat(2) { ke ->
            var berhenti = false
            var hasil: HasilRingkas2Mentah? = null
            for (basis in urutanBasis()) {
                val klien = http.newBuilder()
                    .callTimeout(15, TimeUnit.SECONDS).build()
                hasil = cobaBatal {
                    val permintaan = Request.Builder()
                        .url("$basis/katalog.json?ringkas=2")
                        .header("Cache-Control", "no-cache")
                    if (etag.isNotBlank())
                        permintaan.header("If-None-Match", etag)
                    klien.newCall(permintaan.build()).batalBisa { r ->
                        when {
                            r.code == 304 -> HasilRingkas2Mentah(
                                null, tidakBerubah304 = true)
                            r.isSuccessful -> r.body?.string()
                                ?.takeIf { it.length <= 8_000_000 }
                                ?.let { HasilRingkas2Mentah(
                                    it, etagBaru = r.header("ETag")
                                        ?.takeIf { e -> e.isNotBlank() }) }
                            r.code in 400..499 -> {
                                berhenti = true; null }
                            else -> null
                        }
                    }
                }.getOrNull()
                if (hasil != null) { catatBasisAktif(basis); break }
                if (berhenti) break
            }
            if (hasil != null) return hasil
            if (berhenti) return null
            if (ke == 0) delay(600L)
        }
        return null
    }

    // Cache Detail terbatas 64 judul seumur proses:
    // katalog ringan tidak membawa sinopsis/status tayang,
    // Detail mengambil sinopsis English + info tayang
    // judul itu saja saat dibuka, satu permintaan.
    data class DetailJudul(
        val sinopsis: String? = null,
        val infoTayang: InfoTayang = InfoTayang(),
    )

    private val cacheDetailJudul =
        object : LinkedHashMap<Int, Pair<Long, DetailJudul>>(64, 0.75f, true) {
            override fun removeEldestEntry(
                eldest: MutableMap.MutableEntry<Int, Pair<Long, DetailJudul>>?,
            ) = size > 64
        }

    /** Sinopsis English dari Detail terpisah; null bila gagal/
     *  kosong, placeholder UI tetap tampil. */
    suspend fun sinopsisDetail(id: Int): String? =
        detailJudul(id)?.sinopsis

    private fun cacheDisk(): CacheDetail? =
        konteks?.let { CacheDetail(File(it.filesDir, "detail-cache")) }

    private fun uraiDetail(teks: String): DetailJudul {
        val o = JSONObject(teks)
        val d = o.optJSONObject("data") ?: o
        // English saja: penanda payload bukan "en" atau teks
        // jelas Indonesia/non-Latin ditolak, placeholder tampil.
        return DetailJudul(
            sinopsis = sinopsisDetailEnglish(
                d.optString("synopsis")
                    .ifBlank { d.optString("sinopsis") },
                d.optString("synopsisLanguage")
                    .ifBlank { d.optString("bahasaDasar") }
                    .ifBlank { d.optString("language") }),
            infoTayang = uraiInfoTayang(d))
    }

    /** Detail yang sudah ada di memori, tanpa menunggu, supaya
     *  frame pertama Detail langsung lengkap. */
    fun detailMemori(id: Int): DetailJudul? =
        synchronized(cacheDetailJudul) { cacheDetailJudul[id] }
            ?.takeIf {
                kesegaran(it.first, System.currentTimeMillis()) !=
                    Kesegaran.KEDALUWARSA
            }?.second

    private fun bacaDetail(id: Int): Pair<Long, DetailJudul>? {
        synchronized(cacheDetailJudul) {
            cacheDetailJudul[id]?.let { return it }
        }
        val simpan = cacheDisk()?.baca(id) ?: return null
        val urai = runCatching { uraiDetail(simpan.isi) }.getOrNull()
            ?: return null
        return (simpan.padaMs to urai).also {
            synchronized(cacheDetailJudul) { cacheDetailJudul[id] = it }
        }
    }

    /** Detail dari cache HP (tanpa jaringan) selama belum
     *  kedaluwarsa (24 jam); tampil dulu, detailJudul menyegarkan. */
    suspend fun detailCache(id: Int): DetailJudul? =
        withContext(Dispatchers.IO) {
            bacaDetail(id)?.takeIf {
                kesegaran(it.first, System.currentTimeMillis()) !=
                    Kesegaran.KEDALUWARSA
            }?.second
        }

    /** Detail satu judul: sinopsis English + status tayang/
     *  episode berikutnya/jumlah tersedia bila server
     *  membawanya. Daftar episode katalog yang terbukti
     *  tetap dipakai; info ini tidak mengarang episode.
     *  Cache masih segar (10 menit) dipakai tanpa jaringan;
     *  gagal jaringan memakai cache yang belum kedaluwarsa. */
    suspend fun detailJudul(id: Int): DetailJudul? =
        withContext(Dispatchers.IO) {
            if (id <= 0) return@withContext null
            // Detail dari shard statis lokal: nol server bila
            // shard membawa sinopsis English judul ini.
            Statis.detailLokal(id)?.let { return@withContext it }
            val lama = bacaDetail(id)
            val umur = lama?.let {
                kesegaran(it.first, System.currentTimeMillis()) }
            if (umur == Kesegaran.SEGAR) return@withContext lama?.second
            val cepat = http.newBuilder()
                .callTimeout(8, TimeUnit.SECONDS).build()
            for (basis in urutanBasis()) {
                var mentah = ""
                val hasil = cobaBatal {
                    cepat.newCall(Request.Builder()
                        .url("$basis/detail/$id").build())
                        .batalBisa { r ->
                            if (!r.isSuccessful) return@batalBisa null
                            mentah = r.body?.string() ?: ""
                            uraiDetail(mentah)
                        }
                }.getOrNull()
                if (hasil != null) {
                    catatBasisAktif(basis)
                    // Cache hanya hasil yang membawa bukti;
                    // kosong total boleh dicoba lagi nanti.
                    val info = hasil.infoTayang
                    if (hasil.sinopsis != null ||
                        info.status.isNotBlank() ||
                        info.episodeBerikutPadaMs > 0 ||
                        info.episodeTersedia >= 0) {
                        val kini = System.currentTimeMillis()
                        synchronized(cacheDetailJudul) {
                            cacheDetailJudul[id] = kini to hasil
                        }
                        cacheDisk()?.tulis(id, mentah, kini)
                    }
                    return@withContext hasil
                }
            }
            if (umur == Kesegaran.BASI) lama?.second else null
        }

    /** Kandidat gambar berikutnya dari Go untuk satu judul. */
    data class GambarGo(
        val poster: String = "", val posterCadangan: String = "",
        val banner: String = "", val bannerCadangan: String = "",
        val gambarVersi: Int = 0)

    private val cacheGambarGo =
        java.util.concurrent.ConcurrentHashMap<Int, GambarGo>()

    /**
     * GET {basis}/gambar/{id} saat gambar katalog gagal dimuat:
     * kandidat berikutnya tanpa membebani katalog bulk.
     * Basis utama/failover; gagal diam-diam
     * (null) supaya placeholder tetap tampil, bukan galat.
     * Hasil di-cache seumur proses per id.
     */
    suspend fun gambarCadangan(id: Int): GambarGo? =
        withContext(Dispatchers.IO) {
            if (id <= 0) return@withContext null
            cacheGambarGo[id]?.let { return@withContext it }
            val cepat = http.newBuilder()
                .callTimeout(6, TimeUnit.SECONDS).build()
            for (basis in urutanBasis()) {
                val hasil = cobaBatal {
                    cepat.newCall(Request.Builder()
                        .url("$basis/gambar/$id").build())
                        .batalBisa { r ->
                            if (!r.isSuccessful) return@batalBisa null
                            val o = JSONObject(r.body?.string() ?: "")
                            val d = o.optJSONObject("data") ?: o
                            GambarGo(
                                poster = d.optString("poster"),
                                posterCadangan = d.optString("posterCadangan"),
                                banner = d.optString("banner"),
                                bannerCadangan = d.optString("bannerCadangan"),
                                gambarVersi = d.optInt("gambarVersi", 0))
                                .takeIf {
                                    it.poster.isNotBlank() ||
                                        it.posterCadangan.isNotBlank() ||
                                        it.banner.isNotBlank() ||
                                        it.bannerCadangan.isNotBlank()
                                }
                        }
                }.getOrNull()
                if (hasil != null) {
                    catatBasisAktif(basis)
                    cacheGambarGo[id] = hasil
                    return@withContext hasil
                }
            }
            null
        }

    /** Sub Indonesia kini satu paket dengan calon video (pola
     *  Only!): tidak ada lagi berkas sub katalog lama. */
    suspend fun subIndonesia(id: Int, episode: Int): String? = null

    fun isiSubIndonesia(id: Int, episode: Int): String? = null
}

package com.animekit.app.data

import com.animekit.app.pemutar.lengkapiResolusi

import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.CompletableDeferred
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.util.Base64
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.common.C
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import javax.crypto.SecretKey
import com.animekit.app.pemutar.Subtitel

/**
 * Provider modular: sumber utama + sumber cadangan, banyak host di belakangnya.
 * Semua sumber dicari paralel, calon bersih divalidasi di jaringan HP,
 * gagal langsung ganti calon berikutnya, tautan mati tidak diulang.
 * Nama sumber dan host tidak pernah tampil ke penonton.
 */
object Sumber {
    // Kontrak server: kode sumber generik s1-s4 menggantikan
    // nama lama di field provider/source yang sama. APK
    // menerima kode s1-s4 DAN nama lama; pemetaan di bawah
    // hanya internal (keluarga gudang, urutan pintu, pintu
    // cepat, daftar putih persisten). Nilai yang diterima
    // disimpan apa adanya di Calon.penyedia supaya skor
    // laporan putar/unduhan mengirim kode itu kembali persis.
    // Nama sumber tidak pernah tampil ke penonton.
    internal fun kodeInternal(penyedia: String): String =
        when (penyedia.trim().lowercase()) {
            "s1" -> "megaplay"
            "s2" -> "vidtube"
            "s3", "zoko" -> "zokoanime"
            "s4" -> "strmcx"
            "s0" -> "asing"
            else -> penyedia.trim().lowercase()
        }

    /** Kode generik internal saja; nama/kode sumber tidak
     *  pernah tampil ke UI, termasuk panel DEBUG. */
    internal fun kodeTampil(penyedia: String): String =
        when (kodeInternal(penyedia)) {
            "megaplay" -> "s1"
            "vidtube" -> "s2"
            "zokoanime" -> "s3"
            "strmcx" -> "s4"
            else -> "s0"
        }

    /** Penyedia ditolak per judul: cocok kode generik maupun
     *  nama lama, dua arah. */
    internal fun penyediaDitolak(penyedia: String,
                                 tolak: List<String>): Boolean {
        val kode = kodeInternal(penyedia)
        return tolak.any {
            it.trim().lowercase() == penyedia.trim().lowercase() ||
                kodeInternal(it) == kode
        }
    }

    // Dua pintu cepat gudang sama: vidtube terukur lebih cepat
    // (median hangat 174 ms) daripada megaplay (245 ms).
    private val PINTU_CEPAT = setOf("vidtube", "megaplay")

    // VidTube dan MegaPlay dua pintu ke gudang video yang SAMA:
    // dihitung satu keluarga di mana pun keragaman dinilai
    // (antrean dini, syarat 2 penyedia, ganti jalur saat macet).
    // Menghitungnya dua sumber membuat macet vidtube pindah ke
    // megaplay dengan masalah gudang yang sama (tangkapan layar
    // pengguna 2026-12-17 17:35, berlaku semua judul).
    fun keluarga(penyedia: String): String =
        when (val kode = kodeInternal(penyedia)) {
            in PINTU_CEPAT -> "pintu-cepat"
            else -> kode
        }

    /**
     * Indeks calon pertama dari keluarga gudang BERBEDA sesudah
     * [mulai]: sub terbukti selaras didahulukan, lalu keluarga
     * berbeda apa pun yang bukan dub. Null bila tidak ada —
     * pemanggil jatuh ke antrean berikutnya (mis. megaplay
     * sesudah vidtube) sebagai jalan terakhir.
     */
    fun indeksBedaKeluarga(calon: List<Calon>, mulai: Int,
                           penyediaGagal: String?,
                           dubKini: Boolean = false,
                           kualitasCocok: (Calon) -> Boolean): Int? {
        val keluargaGagal = penyediaGagal?.let { keluarga(it) }
        fun cocok(i: Int, wajibSelaras: Boolean): Boolean {
            val c = calon[i]
            // Ganti calon tidak mengganti audio diam-diam:
            // keluarga beda wajib keluarga audio yang sama.
            // Gerbang bersih mutlak: calon tidak bersih atau
            // sub menempel tidak pernah menang, termasuk
            // cadangan keluarga beda dan tidak selaras.
            return c.bersih && !c.subMenempel &&
                c.dub == dubKini &&
                keluarga(c.penyedia) != keluargaGagal &&
                (!wajibSelaras || c.selaras) && kualitasCocok(c)
        }
        return (mulai until calon.size).firstOrNull { cocok(it, true) }
            ?: (mulai until calon.size).firstOrNull { cocok(it, false) }
    }

    // Ukuran lokal (latensi penyedia, kecepatan unduh terakhir)
    // dibaca/ditulis lewat konteks aplikasi yang sudah disimpan
    // untuk calon persisten di bawah.
    private fun latensiPenyedia(penyedia: String): Long =
        konteks?.let { Simpanan.latensi(it, penyedia) } ?: 0L

    /** Kunci urut calon antar-penyedia: latensi terukur (ember 100 ms)
     *  bila ada; belum terukur memakai tebakan lama (vidtube, megaplay,
     *  lalu sisanya). Hanya pemecah seri sesudah gerbang bersih/selaras. */
    private fun urutanPintu(penyedia: String): Int {
        val ms = latensiPenyedia(penyedia)
        if (ms > 0) return (ms / 100).toInt().coerceAtMost(500)
        return when (kodeInternal(penyedia)) {
            "vidtube" -> 2
            "megaplay" -> 3
            "anixo" -> 4
            "zokoanime" -> 5
            "strmcx" -> 6
            "kuroko" -> 7
            "animepapa" -> 8
            else -> 50
        }
    }

    /** Segmen-cepat: ember kualitas nyata calon (dari server).
     *  Otomatis: calon berentang lebar didahulukan (punya
     *  1080+720, lalu 720+480) supaya ABR benar bisa naik
     *  saat jaringan kuat dan turun saat lemah di jalur yang
     *  sama; calon satu-ember sempit di belakang, hanya-1080p
     *  paling belakang (irisan pertama ±4x lebih berat dan
     *  tidak ada jalan turun: Romeo ep2 HP strmcx 1080p
     *  1.003KB frame 7.851ms, vidtube 720p 247KB).
     *  Manual: calon ber-ember pilihan didahulukan. */
    private fun skorEmber(c: Calon): Int {
        val mode = konteks?.let { Simpanan.modeKualitas(it) } ?: 0
        val ada = c.kualitas.toSet()
        if (mode != 0) return when {
            mode in ada -> 0
            ada.isEmpty() -> 1
            else -> 2
        }
        return when {
            1080 in ada && 720 in ada -> 0
            720 in ada && 480 in ada -> 1
            1080 in ada && 480 in ada -> 2
            720 in ada -> 3
            480 in ada -> 4
            ada.isEmpty() -> 5
            else -> 6
        }
    }

    /** Pintu cepat: ukuran nyata menang (<= 1 dtk); belum terukur
     *  memakai daftar tetap. Keluarga gudang tetap vidtube+megaplay. */
    private fun pintuCepat(penyedia: String): Boolean {
        val ms = latensiPenyedia(penyedia)
        return if (ms > 0) ms <= 1000 else kodeInternal(penyedia) in PINTU_CEPAT
    }

    private fun catatLatensiHasil(hasil: List<Calon>, ms: Long) {
        val ctx = konteks ?: return
        hasil.filter { it.bersih && !it.dub && it.penyedia.isNotBlank() }
            .map { it.penyedia }.distinct()
            .forEach { Simpanan.catatLatensi(ctx, it, ms) }
    }

    /** Sebab pencarian calon terakhir kosong, untuk pesan galat
     *  jujur per tahap di pemutar (nama sumber tidak tampil):
     *  "jaringan" = server tidak menjawab/HTTP gagal,
     *  "kosong" = server menjawab tetapi tidak ada calon bersih
     *  bersub Indonesia yang lolos gerbang. Kosong = belum tahu. */
    @Volatile var sebabKosongTerakhir: String = ""
        private set

    private const val UA =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/149.0.0.0 Mobile Safari/537.36"
    // Cache calon 30 menit: pra-ambil di Detail membuat ketuk Putar langsung jalan.
    private val cacheCalon = mutableMapOf<String, Pair<Long, List<Calon>>>()

    // Siap-±1-detik tanpa server penyiap: calon bersih+selaras yang
    // sudah terbukti mengalir disimpan di HP (umur 30 menit) supaya
    // buka aplikasi lagi / ketuk judul yang sama tidak mencari dari
    // nol. Hanya calon bersih+selaras bukan dub yang disimpan;
    // sebelum dipakai segmen pertamanya divalidasi ulang, gagal =
    // dibuang dan balapan segar jalan (kegagalan tidak dikunci).
    @Volatile private var konteks: Context? = null
    private const val UMUR_PERSISTEN_MS = 30L * 60 * 1000

    private fun prefsCalon() = konteks?.getSharedPreferences(
        "calon-siap", Context.MODE_PRIVATE)

    // Gudang STRM.CX (*.top) menolak playlist+segmen+trek sub
    // tanpa header Origin (403, terbukti Gintama S3 ep1 di HP
    // 2026-12-23; Referer saja tidak cukup, Origin strm.cx =
    // 200 semua). Server lama/cache lama hanya memberi Referer,
    // jadi Origin dilengkapi dari Referer di aplikasi.
    private fun lengkapiOrigin(headers: MutableMap<String, String>,
            referer: String) {
        if (headers.keys.none { it.equals("Origin", true) } &&
            referer.startsWith("https://")) {
            val asal = runCatching {
                val u = java.net.URI(referer)
                "https://" + u.host
            }.getOrNull()
            if (!asal.isNullOrBlank() && asal != "https://null")
                headers["Origin"] = asal
        }
    }

    private fun calonKeJson(c: Calon): JSONObject = JSONObject()
        .put("url", c.url).put("referer", c.referer).put("label", c.label)
        .put("tinggi", c.tinggi).put("kualitas", JSONArray(c.kualitas))
        .put("subs", JSONArray(c.subs.map {
            JSONObject().put("lang", it.lang).put("url", it.url) }))
        .put("dub", c.dub)
        .put("headers", JSONObject(c.headers))
        .put("cepatMs", c.cepatMs).put("penyedia", c.penyedia)
        .put("server", c.server).put("bersih", c.bersih)
        .put("cadangan", c.cadangan).put("geserSubMs", c.geserSubMs)
        .put("selaras", c.selaras).put("subMenempel", c.subMenempel)
        .put("audioJpn", c.audioJpn).put("kunciPlaylist", c.kunciPlaylist)

    private fun calonDariJson(o: JSONObject): Calon? = runCatching {
        val hdr = mutableMapOf<String, String>()
        o.optJSONObject("headers")?.let { h ->
            h.keys().forEach { hdr[it] = h.optString(it) } }
        lengkapiOrigin(hdr, o.optString("referer"))
        val kual = o.optJSONArray("kualitas")
        val subs = o.optJSONArray("subs")
        Calon(url = o.optString("url"), referer = o.optString("referer"),
            label = o.optString("label"),
            // Tinggi hanya sah bila daftar kualitas manifest
            // ikut tersimpan; tinggi sendirian adalah label
            // lama yang belum terbukti, dinetralkan.
            tinggi = if (kual == null || kual.length() == 0) 0
                else o.optInt("tinggi"),
            kualitas = if (kual == null) emptyList()
                else List(kual.length()) { kual.optInt(it) },
            subs = if (subs == null) emptyList() else List(subs.length()) {
                val s = subs.getJSONObject(it)
                SubBerkas(normalisasiBahasaSub("", s.optString("lang")),
                    com.animekit.app.pemutar.Subtitel
                        .normalisasiUrl(s.optString("url"))) },
            dub = o.optBoolean("dub"), headers = hdr,
            cepatMs = o.optLong("cepatMs", Long.MAX_VALUE),
            penyedia = o.optString("penyedia"), server = o.optString("server"),
            bersih = o.optBoolean("bersih"),
            cadangan = o.optBoolean("cadangan"),
            geserSubMs = o.optLong("geserSubMs"),
            selaras = o.optBoolean("selaras"),
            subMenempel = o.optBoolean("subMenempel"),
            audioJpn = o.optBoolean("audioJpn"),
            kunciPlaylist = o.optString("kunciPlaylist"))
            .takeIf { it.url.isNotBlank() && it.bersih && it.selaras && !it.dub &&
                kodeInternal(it.penyedia) in setOf("megaplay", "vidtube", "strmcx", "zokoanime") }
    }.getOrNull()

    private fun simpanPersisten(kunci: String, daftar: List<Calon>) {
        val siap = daftar.filter { it.bersih && it.selaras && !it.dub }.take(6)
        if (siap.isEmpty()) return
        runCatching {
            val p = prefsCalon() ?: return
            val isi = JSONObject().put("waktu", System.currentTimeMillis())
                .put("calon", JSONArray(siap.map { calonKeJson(it) }))
            val e = p.edit().putString(kunci, isi.toString())
            // Pangkas entri tertua supaya simpanan tidak membengkak.
            val semua = p.all.entries.mapNotNull { (k, v) ->
                (v as? String)?.let { t -> runCatching {
                    k to JSONObject(t).optLong("waktu") }.getOrNull() } }
            if (semua.size > 40) semua.sortedBy { it.second }
                .take(semua.size - 40).forEach { e.remove(it.first) }
            e.apply()
        }
    }

    private fun bacaPersisten(kunci: String): List<Calon> = runCatching {
        val p = prefsCalon() ?: return emptyList()
        val teks = p.getString(kunci, null) ?: return emptyList()
        val o = JSONObject(teks)
        if (System.currentTimeMillis() - o.optLong("waktu") > UMUR_PERSISTEN_MS) {
            p.edit().remove(kunci).apply(); return emptyList()
        }
        val arr = o.optJSONArray("calon") ?: return emptyList()
        List(arr.length()) { calonDariJson(arr.getJSONObject(it)) }
            .filterNotNull()
    }.getOrDefault(emptyList())

    private fun hapusPersisten(kunci: String) {
        runCatching { prefsCalon()?.edit()?.remove(kunci)?.apply() }
    }

    // Cache segmen video di HP pola Anidesu (512 MB LRU, folder
    // filesDir/cache-video terpisah dari unduhan dan tidak dibuang
    // sistem seperti cacheDir): segmen yang sudah diputar tidak
    // diunduh ulang saat putar ulang/lanjut/ganti jalur.
    @Volatile private var cacheSegmen: SimpleCache? = null

    // Meter bandwidth bersama seumur proses (pola Media3): estimasi
    // jaringan yang terukur di episode/calon sebelumnya dipakai ABR
    // episode berikut, tidak menebak dari nol tiap pemutar dibuat.
    // Tebakan awal konservatif per jenis jaringan supaya segmen
    // pertama tidak langsung 1080p di 4G lambat; ABR naik sendiri
    // sesudah segmen sehat terukur. Ditulis mandiri dari dokumentasi
    // resmi, tanpa kode salinan.
    @Volatile private var meter: DefaultBandwidthMeter? = null

    @OptIn(UnstableApi::class)
    fun meterBandwidth(ctx: Context): DefaultBandwidthMeter {
        meter?.let { return it }
        synchronized(this) {
            meter?.let { return it }
            // Urutan penting: setInitialBitrateEstimate(Long) menimpa
            // SEMUA jenis jaringan, jadi harus dipanggil lebih dulu;
            // dulu dipanggil terakhir sehingga tebakan per jenis
            // jaringan terhapus jadi 1 Mbps di semua jaringan.
            val b = DefaultBandwidthMeter.Builder(ctx.applicationContext)
                .setInitialBitrateEstimate(1_000_000)
                .setInitialBitrateEstimate(C.NETWORK_TYPE_2G, 300_000)
                .setInitialBitrateEstimate(C.NETWORK_TYPE_3G, 700_000)
                .setInitialBitrateEstimate(C.NETWORK_TYPE_4G, 1_200_000)
                .setInitialBitrateEstimate(C.NETWORK_TYPE_WIFI, 4_000_000)
                .setInitialBitrateEstimate(C.NETWORK_TYPE_ETHERNET, 8_000_000)
            // Kecepatan terukur sesi sebelumnya (70% demi konservatif)
            // menggantikan tebakan umum untuk jenis jaringan yang sama.
            val wifi = Simpanan.bandwidthTerakhir(ctx.applicationContext, "wifi")
            if (wifi > 0) {
                val v = (wifi * 7 / 10).coerceIn(1_000_000L, 12_000_000L)
                b.setInitialBitrateEstimate(C.NETWORK_TYPE_WIFI, v)
                b.setInitialBitrateEstimate(C.NETWORK_TYPE_ETHERNET, v)
            }
            val selular = Simpanan.bandwidthTerakhir(ctx.applicationContext, "selular")
            if (selular > 0) {
                val v = (selular * 7 / 10).coerceIn(400_000L, 6_000_000L)
                b.setInitialBitrateEstimate(C.NETWORK_TYPE_3G, v)
                b.setInitialBitrateEstimate(C.NETWORK_TYPE_4G, v)
                b.setInitialBitrateEstimate(C.NETWORK_TYPE_5G_NSA, v)
                b.setInitialBitrateEstimate(C.NETWORK_TYPE_5G_SA, v)
            }
            val baru = b.build()
            meter = baru
            return baru
        }
    }

    private fun jenisJaringan(ctx: Context): String = runCatching {
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        val caps = cm.getNetworkCapabilities(cm.activeNetwork)
        if (caps != null && (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))) "wifi"
        else "selular"
    }.getOrDefault("selular")

    /** Simpan estimasi kecepatan terukur untuk tebakan awal sesi berikut.
     *  Hanya dipanggil sesudah video sempat diputar (sampel nyata ada). */
    @OptIn(UnstableApi::class)
    fun simpanBandwidth(ctx: Context) {
        val m = meter ?: return
        val app = ctx.applicationContext
        Simpanan.simpanBandwidth(app, jenisJaringan(app), m.bitrateEstimate)
    }

    @OptIn(UnstableApi::class)
    fun siapkanCache(ctx: Context) {
        konteks = ctx.applicationContext
        if (cacheSegmen != null) return
        synchronized(this) {
            if (cacheSegmen == null) runCatching {
                cacheSegmen = SimpleCache(
                    File(ctx.filesDir, "cache-video"),
                    LeastRecentlyUsedCacheEvictor(512L * 1024 * 1024),
                    StandaloneDatabaseProvider(ctx))
                // Cache segmen lama di cacheDir tidak dipakai lagi;
                // buang di latar supaya tidak makan ruang ganda.
                lingkupBersama.launch {
                    runCatching {
                        File(ctx.cacheDir, "segmen").deleteRecursively()
                    }
                }
            }
        }
    }

    /**
     * Pabrik pemutar dengan cache segmen HP. Hanya segmen media
     * nyata (.ts/.m4s/.mp4 dsb. + berkas progresif) yang masuk
     * SimpleCache; playlist .m3u8 dan permintaan lain SELALU ke
     * jaringan. Akar stuck 2026-12-17 adalah playlist ikut
     * ter-cache dan disajikan basi, bukan segmennya: SimpleCache
     * menyimpan span parsial dengan benar dan melanjutkannya.
     * Segmen berekstensi tak dikenal tidak di-cache (gagal aman:
     * playlist tanpa .m3u8 tidak pernah bisa basi dari cache).
     */
    @OptIn(UnstableApi::class)
    fun pabrikCache(upstream: DataSource.Factory): DataSource.Factory {
        val cache = cacheSegmen ?: return upstream
        val pabrikSegmen = CacheDataSource.Factory().setCache(cache)
            .setUpstreamDataSourceFactory(upstream)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        return DataSource.Factory {
            object : DataSource {
                private var aktif: DataSource? = null
                private val pendengar =
                    mutableListOf<androidx.media3.datasource.TransferListener>()
                override fun addTransferListener(
                    listener: androidx.media3.datasource.TransferListener) {
                    pendengar += listener
                    aktif?.addTransferListener(listener)
                }
                override fun open(dataSpec: DataSpec): Long {
                    val jalur = (dataSpec.uri.path ?: "").lowercase()
                    val host = dataSpec.uri.host ?: ""
                    // Segmen samaran gambar (.jpg/.jpeg/.png/.webp)
                    // WAJIB ikut: segmen megaplay/vidtube bernama
                    // seg-*.jpg (terukur Dandadan ep1 2026-12-23),
                    // dulu tidak masuk cache HP sama sekali sehingga
                    // geser/ulang/rebuffer mengunduh segmen lagi.
                    // Pabrik ini hanya dipakai pemutar, bukan poster.
                    val segmen = jalur.endsWith(".ts") ||
                        jalur.endsWith(".m4s") || jalur.endsWith(".mp4") ||
                        jalur.endsWith(".aac") || jalur.endsWith(".m4a") ||
                        jalur.endsWith(".mp3") || jalur.endsWith(".webm") ||
                        jalur.endsWith(".jpg") || jalur.endsWith(".jpeg") ||
                        jalur.endsWith(".png") || jalur.endsWith(".webp") ||
                        jalur.endsWith(".gif") || jalur.endsWith(".m4v") ||
                        host.contains("googlevideo.com") ||
                        jalur.contains("pixeldrain.com/api/file/")
                    // Ukur kena/meleset cache segmen sesi ini
                    // untuk panel DEBUG: segmen layak cache
                    // kena bila span tersimpan menutup posisi
                    // permintaan; segmen media tanpa ekstensi
                    // dikenal selalu meleset (tidak pernah
                    // masuk cache) dan ikut terhitung supaya
                    // celahnya terlihat angka. Playlist, kunci,
                    // dan sub tidak dihitung. Kunci cache tidak
                    // diubah tanpa angka HP ini.
                    if (DebugWaktu.AKTIF) {
                        val kunciCache = dataSpec.key
                            ?: dataSpec.uri.toString()
                        val kunciHitung =
                            kunciCache + "@" + dataSpec.position
                        if (segmen) {
                            val kena = runCatching {
                                cache.getCachedSpans(kunciCache)
                                    .any { it.isCached &&
                                        it.position <=
                                            dataSpec.position &&
                                        it.position + it.length >
                                            dataSpec.position }
                            }.getOrDefault(false)
                            DebugWaktu.cacheSegmen(
                                kunciHitung, kena)
                        } else if ((dataSpec.uri.scheme == "http" ||
                                dataSpec.uri.scheme == "https") &&
                            !jalur.endsWith(".m3u8") &&
                            !jalur.endsWith(".key") &&
                            !jalur.endsWith(".vtt") &&
                            !jalur.endsWith(".srt") &&
                            !jalur.endsWith(".ass")) {
                            DebugWaktu.cacheSegmen(
                                kunciHitung, false)
                        }
                    }
                    val ds = if (segmen) pabrikSegmen.createDataSource()
                        else upstream.createDataSource()
                    pendengar.forEach { ds.addTransferListener(it) }
                    aktif = ds
                    return ds.open(dataSpec)
                }
                override fun read(buffer: ByteArray, offset: Int,
                                  length: Int): Int =
                    aktif?.read(buffer, offset, length) ?: -1
                override fun getUri(): android.net.Uri? = aktif?.uri
                override fun getResponseHeaders(): Map<String, List<String>> =
                    aktif?.responseHeaders ?: emptyMap()
                override fun close() {
                    aktif?.close(); aktif = null
                }
            }
        }
    }

    /** Hangatkan sambungan API sejak Beranda. */
    suspend fun hangatkan(ctx: Context? = null) = withContext(Dispatchers.IO) {
        if (ctx != null) konteks = ctx.applicationContext
        // Basis penyiap ServerGO /api; yang dihangatkan
        // akar host-nya (jabat tangan TLS yang sama).
        val basis = listOf(Katalog.API_UTAMA)
        basis.forEach { b ->
            lingkupBersama.launch {
                cobaBatal {
                    Katalog.http.newBuilder()
                        .callTimeout(4, TimeUnit.SECONDS).build()
                        .newCall(Request.Builder().url("$b/")
                            .header("User-Agent", UA).head().build())
                        .batalBisa { }
                }
            }
        }
        Unit
    }

    private class Pencarian(val pertama: CompletableDeferred<List<Calon>>,
                            val hasil: Deferred<List<Calon>>)
    private val berjalan = mutableMapOf<String, Pencarian>()
    // Lingkup seumur proses: pindah layar tidak membatalkan pencarian.
    private val lingkupBersama = CoroutineScope(Dispatchers.IO + SupervisorJob() + LaporanGalat.penangkap)

    /**
     * Pencarian yang sama dan masih berjalan dipakai bersama: Putar yang
     * diketuk saat pra-ambil belum selesai tidak mencari lagi dari nol.
     * Cari ulang (paksaSegar, tungguSemua, kecualiHost) tetap baru.
     */
    suspend fun calon(id: Int, episode: Int,
                      kecualiHost: Set<String> = emptySet(),
                      paksaSegar: Boolean = false,
                      cadanganId: Int = 0, cadanganRute: String = "",
                      bersihTambahan: List<String> = emptyList(),
                      tolakPenyedia: List<String> = emptyList(),
                      cadanganEpisode: List<Int> = emptyList(),
                      judulTeks: String = "", donghua: Boolean = false,
                      tungguSemua: Boolean = false,
                      dariPraAmbil: Boolean = false,
                      onPertama: ((List<Calon>) -> Unit)? = null): List<Calon> {
        // Ketuk Putar nyata: antre pra-ambil spekulatif berhenti,
        // bandwidth penuh untuk episode yang benar-benar diputar.
        // Pra-ambil sendiri memakai onPertama untuk hangatkan dini
        // dan tidak boleh membatalkan antreannya sendiri.
        if (onPertama != null && !dariPraAmbil) antrePra?.cancel()
        if (paksaSegar || tungguSemua || kecualiHost.isNotEmpty())
            return cariCalon(id, episode, kecualiHost, paksaSegar, cadanganId,
                cadanganRute, bersihTambahan, tolakPenyedia, cadanganEpisode,
                judulTeks, donghua, tungguSemua, onPertama)
        val kunciCari = listOf(id, episode, cadanganId, cadanganRute, bersihTambahan,
            tolakPenyedia, cadanganEpisode, judulTeks, donghua).joinToString("/")
        val cari = synchronized(berjalan) {
            berjalan[kunciCari] ?: run {
                val pertama = CompletableDeferred<List<Calon>>()
                val baru = Pencarian(pertama, lingkupBersama.async {
                    cariCalon(id, episode, emptySet(), false, cadanganId,
                        cadanganRute, bersihTambahan, tolakPenyedia, cadanganEpisode,
                        judulTeks, donghua, false) { pertama.complete(it) }
                })
                berjalan[kunciCari] = baru
                baru.hasil.invokeOnCompletion {
                    synchronized(berjalan) {
                        if (berjalan[kunciCari] === baru) berjalan.remove(kunciCari)
                    }
                }
                baru
            }
        }
        return coroutineScope {
            val kabar = onPertama?.let { kirim -> launch { kirim(cari.pertama.await()) } }
            val hasil = cari.hasil.await()
            if (cari.pertama.isCompleted) kabar?.join() else kabar?.cancel()
            hasil
        }
    }

    private suspend fun cariCalon(id: Int, episode: Int,
                      kecualiHost: Set<String> = emptySet(),
                      paksaSegar: Boolean = false,
                      cadanganId: Int = 0, cadanganRute: String = "",
                      bersihTambahan: List<String> = emptyList(),
                      tolakPenyedia: List<String> = emptyList(),
                      cadanganEpisode: List<Int> = emptyList(),
                      judulTeks: String = "", donghua: Boolean = false,
                      tungguSemua: Boolean = false,
                      onPertama: ((List<Calon>) -> Unit)? = null): List<Calon> = withContext(Dispatchers.IO) {
        // Alur benar (pengguna 2026-12-17 03:32 "Terapkan"): calon
        // bersih+selaras pertama langsung diputar, tidak menunggu
        // tenggang balapan sumber dan validasi segmen selesai.
        // Sumber lain tetap dicari di belakang layar; hasil penuh
        // fungsi ini jadi antrean cadangan ganti-jalur. Sub tidak
        // menahan video (diambil paralel di pemutar). Calon belum
        // terbukti selaras tidak dikirim dini: sub bisa meleset.
        var pertamaTerkirim = false
        fun kirimPertama(daftar: List<Calon>, paksa: Boolean = false) {
            if (pertamaTerkirim || onPertama == null) return
            // FAIL-CLOSED (2026-12-18 panel HP: vidtube
            // selaras=false menang dan diputar): hanya calon
            // bersih+selaras terbukti yang boleh dikirim ke
            // pemutar, termasuk jalur cache dan paksa. Tanpa
            // calon selaras: tidak kirim, tunggu/siapkan ulang.
            // Tanpa cadangan tidak bersih: daftar hanya
            // selaras tidak cukup, wajib bersih terbukti.
            val siap = daftar.distinctBy { it.url }
                .filter { it.bersih && !it.subMenempel &&
                    it.selaras && !it.dub }
                .sortedWith(compareBy<Calon> { it.subMenempel }
                    .thenBy { skorEmber(it) }
                    .thenBy { urutanPintu(it.penyedia) }
                    .thenBy { it.cadangan })
            if (siap.isNotEmpty()) {
                pertamaTerkirim = true
                // Antrean dini beragam per penyedia sesudah calon
                // pertama: kepala antrean tidak boleh satu keluarga
                // gudang semua, cadangan mandiri harus ikut sejak
                // awal untuk semua judul (2026-12-17).
                val beragamDini = mutableListOf(siap.first())
                val sisaDini = siap.drop(1).toMutableList()
                while (sisaDini.isNotEmpty() && beragamDini.size < 12) {
                    val beda = sisaDini.firstOrNull {
                        keluarga(it.penyedia) !in beragamDini.map { c -> keluarga(c.penyedia) } }
                    beragamDini += (beda ?: sisaDini.first())
                    sisaDini.remove(beragamDini.last())
                }
                runCatching { onPertama(beragamDini) }
            }
        }
        // Pengecualian per judul ikut kunci cache: katalog berubah,
        // calon lama dengan aturan lama tidak boleh terpakai lagi.
        val kunciCache = "$id/$episode/${bersihTambahan.joinToString(",")}" +
            "/${tolakPenyedia.joinToString(",")}/${cadanganEpisode.joinToString(",")}" +
            "/$cadanganId/$cadanganRute/$donghua"
        // Pencarian lengkap latar tidak boleh dijawab cache balapan
        // sebagian: ember sumber lambat hilang lagi dari panel.
        if (!paksaSegar && !tungguSemua && kecualiHost.isEmpty())
            synchronized(cacheCalon) {
            cacheCalon[kunciCache]?.takeIf { System.currentTimeMillis() - it.first < 1_800_000 }
                ?.let {
                    // Cache hit wajib kirim dini juga: tanpa ini
                    // pemutar menunggu daftar penuh dan kehilangan
                    // frame pertama cepat pra-ambil Detail.
                    val selarasSaja = it.second.filter {
                        c -> c.bersih && !c.subMenempel &&
                            c.selaras && !c.dub }
                    if (selarasSaja.isNotEmpty()) {
                        kirimPertama(selarasSaja)
                        return@withContext it.second }
                    // Cache tanpa selaras: buang, cari segar.
                    cacheCalon.remove(kunciCache) }
        }
        // Calon persisten antar-restart: validasi segmen pertama
        // calon teratas (batas 3 dtk) sebelum dipakai. Lolos =
        // langsung putar tanpa balapan 9 sumber; gagal/basi =
        // dibuang lalu balapan segar di bawah, tidak dikunci.
        // Pola Anidesu cache siapkan: calon bersih+selaras dari
        // server yang sudah terbukti disimpan HP 30 menit dan
        // divalidasi ulang segmen pertamanya sebelum dipakai;
        // gagal/basi dibuang lalu balapan server segar jalan.
        if (!paksaSegar && !tungguSemua && kecualiHost.isEmpty()) {
            val tersimpan = bacaPersisten(kunciCache)
            if (tersimpan.isNotEmpty()) {
                val terbukti = validasi(tersimpan.first(), batasDetik = 3)
                if (terbukti != null) {
                    val siap = listOf(terbukti) +
                        tersimpan.drop(1).filter { it.url != terbukti.url }
                    synchronized(cacheCalon) {
                        cacheCalon[kunciCache] =
                            System.currentTimeMillis() to siap }
                    kirimPertama(siap)
                    return@withContext siap
                }
                hapusPersisten(kunciCache)
            }
        }
        // Semua sumber dicari paralel: utama + cadangan. Yang lambat/mati
        // ditinggal sesudah batas, tidak menahan calon yang sudah siap.
        // Lingkup lepas: membatalkan tugas tidak menghentikan permintaan
        // jaringan yang sedang jalan, dan coroutineScope akan tetap
        // menunggu yang paling lambat. Tugas sumber jalan di lingkup
        // sendiri supaya yang lambat benar-benar bisa ditinggal;
        // permintaan sisanya selesai sendiri di latar (timeout HTTP).
        val lingkupSumber = CoroutineScope(Dispatchers.IO + SupervisorJob() + LaporanGalat.penangkap)
        val mentah = try {
            // Server penyiap gabungan langsung (pengguna
            // 2026-12-18: buang cache tautan, pasang
            // server gabungan langsung): calon pintu cepat
            // disiapkan server saat episode diketuk (jawaban
            // di-cache di edge-nya), gerbang HP sama persis
            // calon pintu cepat hidup. Paralel dengan balapan
            // 9 sumber, tidak pernah menghalangi: calon bersih+
            // selaras dari mana pun tiba langsung diputar lewat
            // kirimPertama. Failover urut daftar aturan Pages,
            // timeout pendek per platform di mentahPenyiap.
            // Server gagal = HP cadangan penuh (9 sumber utuh).
            val penyiap = lingkupSumber.async {
                // 25 dtk: siapkan sibuk 10-20 dtk saat antre slot
                // (audit 2026-12-21); batas 9/15 dtk membuang calon sah
                // dan memvonis 'Sumber tidak ditemukan' palsu.
                withTimeoutOrNull(25000) {
                    mentahPenyiap(id, episode, donghua, kecualiHost,
                        bersihTambahan, tolakPenyedia, judulTeks) { kirimPertama(it) }
                } ?: emptyList()
            }
            // walau pintu cepat sudah siap 2 dtk (Naruto Shippuden ep1
            // memuat lama di HP pengguna 2026-12-17). Begitu ada calon
            // bersih+selaras, beri tenggang 1,2 dtk untuk calon
            // pembanding/cadangan lalu lanjut validasi; sumber lambat
            // ditinggal. Tanpa calon bersih sama sekali, tunggu semua
            // sampai batas masing-masing (gagal jujur, bukan menyerah
            // dini). Berlaku semua judul/episode, bukan satu judul.
            val kanalSumber = Channel<List<Calon>>(Channel.UNLIMITED)
            val semuaTugas = listOf(penyiap)
            val mulaiTugas = System.currentTimeMillis()
            semuaTugas.forEach { tugas ->
                lingkupSumber.async {
                    val hasilTugas = runCatching { tugas.await() }
                        .getOrDefault(emptyList())
                    // Ukur kecepatan tiap penyedia di HP ini: dipakai
                    // urutan calon dan penentuan pintu cepat.
                    catatLatensiHasil(
                        hasilTugas.filter { it.server != "penyiap" },
                        System.currentTimeMillis() - mulaiTugas)
                    kanalSumber.trySend(hasilTugas)
                }
            }
            val terkumpulSumber = mutableListOf<Calon>()
            var sumberSelesai = 0
            var bersihSejak = 0L
            var bersihApapunSejak = 0L
            val mulaiSumber = System.currentTimeMillis()
            while (sumberSelesai < semuaTugas.size) {
                val adaBersih = terkumpulSumber.any { it.bersih && it.selaras && !it.dub }
                // Calon bersih dari satu penyedia saja belum cukup
                // untuk meninggalkan sumber lain: penyedia itu bisa
                // mati semua di jaringan HP (Your Lie in April ep1
                // gagal total 2026-12-17, cadangan terpotong).
                // Tenggang pendek hanya bila sudah ada calon bersih
                // dari minimal 2 penyedia; kalau baru satu, tunggu
                // keragaman sampai 7 dtk dari awal (paralel sejak
                // awal, pra-ambil Detail menyembunyikan tunggu ini).
                val penyediaBersih = terkumpulSumber
                    .filter { it.bersih && !it.dub }
                    .map { keluarga(it.penyedia) }.distinct().size
                // Batas tunggu dipotong (pengguna 2026-12-17 01:56
                // "Masih lambat memuat"): pintu cepat siap 0,2-0,5 dtk
                // terukur, sumber utama 3-25 dtk; batas lama 7-8 dtk +
                // validasi 6 dtk = memuat +-14 dtk walau calon bersih
                // sudah di tangan. Calon yang akhirnya diputar sama,
                // hanya menunggu lebih singkat; validasi segmen di
                // jaringan HP + antrean sisa + cari ulang menjaga
                // ganti jalur bila calon pertama mati.
                val pintuSiap = terkumpulSumber.any {
                    pintuCepat(it.penyedia) && it.bersih && it.selaras && !it.dub }
                val batas = when {
                    // Lengkapi kualitas di latar: semua sumber ditunggu
                    // (Steins;Gate ep1 panel hanya 1080/360 karena
                    // balapan memotong sumber ber-720/480 sebelum
                    // terkumpul, laporan pengguna 2026-12-17).
                    tungguSemua -> mulaiSumber + 15000
                    pintuSiap -> bersihSejak + 800
                    adaBersih && penyediaBersih >= 2 -> bersihSejak + 600
                    adaBersih -> bersihSejak + 2500
                    terkumpulSumber.any { it.bersih || it.subMenempel } ->
                        bersihApapunSejak + 3000
                    else -> mulaiSumber + 30000 // audit 2026-12-21: belum ada calon bersih, tunggu penyiap sibuk
                }
                val sisa = batas - System.currentTimeMillis()
                if (sisa <= 0) break
                val hasil = withTimeoutOrNull(sisa) { kanalSumber.receive() } ?: break
                sumberSelesai++
                terkumpulSumber += hasil
                if (bersihSejak == 0L &&
                    terkumpulSumber.any { it.bersih && it.selaras && !it.dub })
                    bersihSejak = System.currentTimeMillis()
                // Syarat harus sama dengan cabang batas di atas; kalau tidak,
                // calon dub/sub menempel membuat batas = 0 + 3000 (sudah lewat)
                // dan sumber lain langsung ditinggal.
                if (bersihApapunSejak == 0L &&
                    terkumpulSumber.any { it.bersih || it.subMenempel })
                    bersihApapunSejak = System.currentTimeMillis()
                // Calon bersih+selaras pertama tiba: putar sekarang,
                // balapan sumber lanjut di belakang layar.
                kirimPertama(terkumpulSumber)
                if (!tungguSemua &&
                    terkumpulSumber.count { it.bersih && it.selaras && !it.dub } >= 6 &&
                    terkumpulSumber.filter { it.bersih && !it.dub }
                        .map { keluarga(it.penyedia) }.distinct().size >= 2 &&
                    System.currentTimeMillis() - bersihSejak >= 600) break
            }
            terkumpulSumber
        } finally { lingkupSumber.cancel() }
        val semuaUnik = mentah.distinctBy { it.url }
        // Sub ganda tidak boleh terjadi: hanya calon terbukti bersih yang
        // boleh diputar, ditambah calon sub Indonesia menempel tunggal
        // terbukti frame per judul (overlay mati untuk calon itu).
        // Tanpa keduanya, gagal jujur, jangan putar stream bersub
        // menempel di bawah overlay Indonesia.
        // Fail-closed: antrean putar/ganti-jalur hanya selaras.
        // Gerbang bersih mutlak: tanpa calon bersih, antrean
        // kosong dan gagal jujur. Calon selaras tetapi tidak
        // bersih / sub menempel tidak jadi cadangan apa pun.
        val unik = semuaUnik.filter {
            it.bersih && !it.subMenempel && (it.selaras || it.dub) }
        // Balapan sumber selesai tanpa calon selaras: calon bersih
        // yang ada langsung diputar, validasi segmen tidak menahan
        // frame pertama; gagal di pemutar = ganti jalur otomatis.
        kirimPertama(unik)
        // Balapan validasi: ambil yang lolos duluan, jangan tunggu yang lambat/mati.
        val lingkupValidasi = CoroutineScope(Dispatchers.IO + SupervisorJob() + LaporanGalat.penangkap)
        val lolos = try {
            val kanal = Channel<Calon>(Channel.UNLIMITED)
            val izinValidasi = Semaphore(6)
            val urutValidasi = unik.sortedWith(
                compareBy<Calon> { it.dub }.thenBy { !it.selaras }
                    .thenBy { it.subMenempel }
                    .thenBy { skorEmber(it) }
                    .thenBy { urutanPintu(it.penyedia) }
                    .thenBy { it.cadangan })
            val tugas = urutValidasi.map { c -> lingkupValidasi.async {
                izinValidasi.withPermit {
                    validasi(c)?.let { kanal.trySend(it) } } } }
            val terkumpul = mutableListOf<Calon>()
            // Calon pertama diberi 12 dtk: validasi 3 permintaan berurutan
            // di 4G lambat melewati batas lama 3,5 dtk sehingga semua
            // calon gugur padahal stream hidup (Naruto Shippuden ep1
            // gagal total di HP pengguna 2026-12-16). Sesudah calon
            // pertama lolos, sisanya hanya ditunggu sampai 3,5 dtk total.
            val mulai = System.currentTimeMillis()
            while (terkumpul.size < 6 && terkumpul.size < unik.size) {
                val batas = when {
                    tungguSemua -> mulai + 12000
                    terkumpul.isEmpty() -> mulai + 12000
                    terkumpul.none { !it.dub && it.selaras } -> mulai + 3000
                    else -> mulai + 2500
                }
                val sisa = batas - System.currentTimeMillis()
                if (sisa <= 0) break
                val c = withTimeoutOrNull(sisa) { kanal.receive() } ?: break
                terkumpul += c
                // Dua calon lolos dan salah satunya bersih+selaras:
                // cukup untuk mulai + satu cadangan ganti jalur.
                // Menunggu calon ke-3/4 hanya menambah memuat.
                if (!tungguSemua && terkumpul.size >= 2 && terkumpul.any {
                        !it.dub && it.selaras && !it.subMenempel }) break
                // Satu calon selaras lolos validasi segmen di jaringan
                // HP dan sudah 1,5 dtk: cukup untuk mulai, cadangan
                // menyusul dari antrean sisa. Menunggu calon kedua
                // hanya menambah memuat.
                if (!tungguSemua && terkumpul.any { !it.dub && it.selaras && !it.subMenempel } &&
                    System.currentTimeMillis() - mulai >= 1500) break
            }
            terkumpul
        } finally { lingkupValidasi.cancel() }
        // Sub bersih + selaras dulu, lalu tercepat. Calon yang timeline-nya
        // tidak terbukti selaras tidak boleh menang hanya karena cepat:
        // sub Indonesia akan meleset dari audio (Black Clover ep23).
        val urut = lolos.sortedWith(
            compareBy<Calon> { it.dub }.thenBy { !it.selaras }
                .thenBy { it.subMenempel }
                .thenBy { skorEmber(it) }
                .thenBy { urutanPintu(it.penyedia) }
                .thenBy { it.cadangan }.thenBy { it.cepatMs })
        // Sisa calon bersih belum tervalidasi ikut antrean ganti-jalur
        // pemutar, beragam per penyedia: calon lolos validasi bisa
        // tetap mati di pemutar (host segmen beda), dan tanpa sisa
        // ini cadangan tidak pernah dicoba.
        fun beragam(daftar: List<Calon>): List<Calon> {
            val perPenyedia = daftar.groupBy { keluarga(it.penyedia) }.values.map { grup ->
                grup.sortedWith(compareBy<Calon> { it.dub }.thenBy { !it.selaras }
                    .thenBy { it.subMenempel }
                    .thenBy { skorEmber(it) }
                    .thenBy { urutanPintu(it.penyedia) }
                    .thenBy { it.cadangan })
                    .toMutableList()
            }
            val hasil = mutableListOf<Calon>()
            while (perPenyedia.any { it.isNotEmpty() }) {
                for (grup in perPenyedia) {
                    if (grup.isNotEmpty()) hasil += grup.removeAt(0)
                }
            }
            return hasil
        }
        if (urut.isNotEmpty()) {
            val sisa = beragam(unik.filter { c -> urut.none { it.url == c.url } })
            val penuh = (urut + sisa).take(12)
            // Hasil balapan sebagian (1 penyedia/1-2 calon) jangan
            // di-cache: calon tunggal itu bisa mati dan semua judul
            // stuck di cache buruk 5 menit (AoT ep1 2026-12-17).
            if (kecualiHost.isEmpty() &&
                (penuh.map { keluarga(it.penyedia) }.distinct().size >= 2 || penuh.size >= 4))
                synchronized(cacheCalon) {
                    cacheCalon[kunciCache] = System.currentTimeMillis() to penuh }
            simpanPersisten(kunciCache, penuh)
            return@withContext penuh
        }
        // Validasi gugur semua (jaringan sangat lambat/host menolak
        // pemeriksaan) bukan berarti stream mati: calon bersih tetap
        // dicoba pemutar satu per satu, gagal langsung ganti. Menyerah
        // di sini membuat episode hidup tampil gagal total. Urutan
        // beragam per penyedia supaya cadangan tidak terpotong di
        // belakang calon utama dari host yang sama-sama mati.
        beragam(unik).take(12)
    }

    private suspend fun mentahPenyiap(id: Int, episode: Int,
                              donghua: Boolean,
                              kecualiHost: Set<String>,
                              bersihTambahan: List<String>,
                              tolakPenyedia: List<String>,
                              judulTeks: String = "",
                              onSiap: ((List<Calon>) -> Unit)? = null): List<Calon> {
        // Server Go menyiapkan calon semua penyedia saat episode
        // diketuk. Video langsung gudang ke HP, tidak lewat
        // server. Dua basis Go TIDAK dibalapkan bersamaan:
        // basis aktif/utama dulu, kosong atau gagal jaringan
        // baru basis cadangan. Balapan dua basis menggandakan
        // beban provider untuk isi yang sama dan mengaburkan
        // urutan calon; fallback berurutan menjaga satu sumber
        // hasil yang jelas. Domain utama yang belum Active
        // dibatasi 15 dtk supaya jatuh ke cadangan tidak lama.
        // Judul wajib dikirim: server memakai sub cadangan
        // OpenSubtitles cocok ketat bila provider tanpa trek
        // asli; tanpa judul sub cadangan tidak pernah jalan
        // (Shin Chan id966 ep1 gagal total 2026-12-22).
        val qJudul = if (judulTeks.isBlank()) "" else
            "&judul=" + java.net.URLEncoder.encode(judulTeks, "UTF-8")
        for (basis in Katalog.urutanBasis()) {
            val batas = 20000L
            val teks = ambilJsonServer(
                "$basis/stream/$id-$episode?source=miruro$qJudul", batas)
            if (teks == null) {
                sebabKosongTerakhir = "jaringan"
                continue
            }
            val hasil = uraiCalonServer(teks, basis, id, episode,
                kecualiHost, tolakPenyedia)
            if (hasil.isNotEmpty()) {
                Katalog.catatBasisAktif(basis)
                runCatching { onSiap?.invoke(hasil) }
                return hasil.distinctBy { it.url }
            }
            // Basis menjawab tapi kosong: coba basis berikutnya
            // sebelum menyerah (isi sama, tetapi cache/keadaan
            // provider per basis bisa berbeda sesaat).
        }
        return emptyList()
    }

    private suspend fun ambilJsonServer(url: String, batasMs: Long): String? {
        val klien = Katalog.http.newBuilder()
            .callTimeout(batasMs, TimeUnit.MILLISECONDS).build()
        val t0 = System.currentTimeMillis() // DEBUG-WAKTU
        return cobaBatal {
            klien.newCall(Request.Builder().url(url)
                .header("User-Agent", UA).build()).batalBisa { r ->
                DebugWaktu.siapkanTiba(System.currentTimeMillis() - t0,
                    r.header("X-Cache") ?: "", r.header("X-Ms") ?: "")
                if (r.isSuccessful) r.body?.string() else null }
        }.getOrNull()
    }

    /**
     * Urai calon server pola Only!: data.streams dari SEMUA
     * penyedia yang server kirim. Daftar putih lama
     * (megaplay/vidtube/strmcx) DIBUANG: id117000 ep1 server
     * memberi calon anixo+kuroko bersih bersub Indonesia, semua
     * dibuang aplikasi dan tampil "Sumber video tidak ditemukan"
     * (HP pengguna 2026-12-24 05.20). Gerbang keamanan bukan nama
     * penyedia, melainkan per calon: https, Referer https, sub
     * Indonesia satu paket, tanda bersih server, tolakPenyedia
     * per judul. Penyedia baru dari server otomatis ikut dicoba,
     * urutan belakang sampai latensinya terukur.
     * Sub satu paket dengan video: cue ikut jam video, selaras
     * tanpa geser. Sub Indonesia asli atau terjemahan server
     * dengan waktu cue tetap persis.
     */
    internal fun uraiCalonServer(teks: String, server: String,
                                id: Int, episode: Int,
                                kecualiHost: Set<String>,
                                tolakPenyedia: List<String>): List<Calon> {
        val berkas = runCatching { JSONObject(teks) }.getOrNull()
            ?: return emptyList()
        val data = berkas.optJSONObject("data") ?: return emptyList()
        if (data.optString("episodeSlug") != "$id-$episode")
            return emptyList()
        val arr = data.optJSONArray("streams")
        if (arr == null || arr.length() == 0) {
            sebabKosongTerakhir = "kosong"; return emptyList()
        }
        val mentah = mutableListOf<Calon>()
        for (i in 0 until arr.length()) {
            val c = arr.optJSONObject(i) ?: continue
            // Field provider lama atau source generik s1-s4:
            // terima dua-duanya, simpan apa adanya untuk skor.
            val penyedia = c.optString("provider")
                .ifBlank { c.optString("source") }
                .trim().lowercase()
            if (penyedia.isBlank() ||
                penyediaDitolak(penyedia, tolakPenyedia))
                continue
            // Calon hardsub/tersangka (bersih=false) hanya cadangan
            // terakhir bila tidak ada calon bersih Jepang ber-sub
            // Indonesia; latar cue pekat menutup teks menempel
            // (pola Only!). Tanpa sub Indonesia tetap dibuang di
            // bawah, hardsub Inggris tidak tampil sendirian.
            val bersihCalon = c.optBoolean("bersih")
            val url = c.optString("url")
            if (!url.startsWith("https://")) continue
            if (runCatching { java.net.URI(url).host }.getOrNull()
                    in kecualiHost) continue
            val headers = mutableMapOf<String, String>()
            c.optJSONObject("headers")?.let { h ->
                h.keys().forEach { k -> h.optString(k)
                    .takeIf { it.isNotBlank() }?.let { headers[k] = it } }
            }
            val referer = headers["Referer"]
                ?.takeIf { it.startsWith("https://") } ?: continue
            lengkapiOrigin(headers, referer)
            val subs = mutableListOf<SubBerkas>()
            val trek = c.optJSONArray("subtitles")
            if (trek != null) for (j in 0 until trek.length()) {
                val t = trek.optJSONObject(j) ?: continue
                val berkasSub = t.optString("url")
                if (berkasSub.isBlank()) continue
                val label = t.optString("label")
                val bahasa = t.optString("bahasa")
                // Sprite/thumbnail bukan sub dialog.
                if (label.contains("thumbnail", true) ||
                    berkasSub.contains("sprite", true)) continue
                // id/in/ind/Indonesia/Bahasa Indonesia/Indonesian
                // semua jadi "id"; en/eng/English/Inggris jadi
                // "en". Calon sehat tidak terbuang nama trek.
                val lang = normalisasiBahasaSub(label, bahasa)
                // Jangan dedupe per bahasa: trek bahasa sama bisa
                // satu .jpeg samaran (502) dan satu .vtt asli;
                // membuang .vtt-nya membuang jalan cadangan sub
                // Indonesia (audit 2026-12-23). Panel tetap unik
                // per bahasa. URL dinormalisasi ke pintu https
                // resmi server (server memberi http port nonstandar).
                val urlSub = com.animekit.app.pemutar.Subtitel
                    .normalisasiUrl(berkasSub)
                if (subs.none { it.url == urlSub })
                    subs += SubBerkas(lang, urlSub)
            }
            // Wajib sub Indonesia satu paket; tanpa itu calon
            // tidak diputar (hardsub Inggris tidak boleh tampil
            // sendirian, laporan HP 2026-12-22).
            if (subs.none { it.lang == "id" }) continue
            val dub = c.optString("audio") == "en"
            // Label kualitas calon dari server TIDAK dipakai:
            // label itu belum terbukti (semua calon pernah
            // berlabel 720p untuk manifest 480p/1080p/2160p).
            // Tinggi/kualitas hanya diisi validasi dan probe
            // master dari varian manifest nyata; sebelum itu
            // netral 0/kosong, panel tidak mengarang ember.
            mentah += Calon(url, referer,
                if (dub) "Dub" else "Sub",
                tinggi = 0,
                kualitas = emptyList(),
                subs = subs, dub = dub, headers = headers,
                penyedia = penyedia, server = server, bersih = bersihCalon,
                cadangan = false, selaras = true, geserSubMs = 0)
        }
        // Server menjawab tetapi semua calon gugur gerbang
        // (tanpa sub Indonesia / ditolak per judul / host mati):
        // sebabnya "kosong", bukan jaringan.
        if (mentah.isEmpty()) sebabKosongTerakhir = "kosong"
        else sebabKosongTerakhir = ""
        // Jepang bersih dulu, tersangka hardsub paling belakang.
        return mentah.sortedWith(compareBy<Calon> { it.dub }
            .thenBy { !it.bersih }
            .thenBy { urutanPintu(it.penyedia) })
    }

    /**
     * Buka playlist ter-XOR (warisan): isi base64 di-XOR kunci
     * playlistKey (32 byte) menjadi playlist HLS biasa. Playlist
     * polos sumber lain dikembalikan apa adanya.
     */
    fun bukaPlaylist(teks: String, kunciB64: String): String {
        if (kunciB64.isBlank() || teks.contains("#EXTM3U")) return teks
        return runCatching {
            val kunci = Base64.decode(kunciB64, Base64.DEFAULT)
            val data = Base64.decode(teks.trim(), Base64.DEFAULT)
            val hasil = ByteArray(data.size) {
                (data[it].toInt() xor kunci[it % kunci.size].toInt()).toByte()
            }
            String(hasil, Charsets.UTF_8)
        }.getOrDefault(teks)
    }

    /**
     * Lapisan DataSource pemutar untuk playlist ter-XOR: permintaan
     * .m3u8 dibuka XOR-nya dan URI relatif di dalamnya dibuat
     * absolut, segmen/kunci AES lewat apa adanya. Tanpa lapisan
     * ini pemutar membaca master base64 sebagai playlist rusak.
     * Ditulis mandiri dari pola DataSource Media3 resmi.
     */
    @OptIn(UnstableApi::class)
    fun pabrikPlaylist(upstream: DataSource.Factory,
                       kunciB64: String,
                       urlPlaylist: String = ""): DataSource.Factory =
        if (kunciB64.isBlank()) upstream
        else DataSource.Factory {
            PlaylistXorDataSource(upstream.createDataSource(), kunciB64,
                urlPlaylist)
        }

    @OptIn(UnstableApi::class)
    private class PlaylistXorDataSource(
        private val hulu: DataSource,
        private val kunciB64: String,
        private val urlPlaylist: String,
    ) : DataSource {
        private var isi: ByteArray? = null
        private var posisi = 0
        private var uriTerakhir: android.net.Uri? = null

        override fun addTransferListener(
            listener: androidx.media3.datasource.TransferListener) {
            hulu.addTransferListener(listener)
        }

        override fun open(dataSpec: DataSpec): Long {
            uriTerakhir = dataSpec.uri
            val jalur = dataSpec.uri.path ?: ""
            // Master tanpa akhiran .m3u8 (proxy) tetap playlist.
            if (!jalur.endsWith(".m3u8", ignoreCase = true) &&
                dataSpec.uri.toString() != urlPlaylist) {
                isi = null
                return hulu.open(dataSpec)
            }
            // Playlist kecil: baca penuh dari hulu, buka XOR,
            // buat URI relatif absolut terhadap URL playlist ini.
            val penuh = DataSpec.Builder().setUri(dataSpec.uri)
                .setFlags(dataSpec.flags).build()
            hulu.open(penuh)
            val mentah = java.io.ByteArrayOutputStream()
            val buf = ByteArray(16384)
            while (true) {
                val n = hulu.read(buf, 0, buf.size)
                if (n == -1) break
                mentah.write(buf, 0, n)
            }
            // URL sesudah alihan: basis URI relatif yang benar.
            val akhir = hulu.uri ?: dataSpec.uri
            uriTerakhir = akhir
            hulu.close()
            val teks = bukaPlaylist(String(mentah.toByteArray(),
                Charsets.UTF_8), kunciB64)
            val absolut = teks.lines().joinToString("\n") { baris ->
                val t = baris.trim()
                when {
                    t.isEmpty() || t.startsWith("http") -> baris
                    t.startsWith("#") -> Regex("URI=\"([^\"]+)\"")
                        .replace(baris) { m ->
                            val rel = m.groupValues[1]
                            if (rel.startsWith("http")) m.value
                            else "URI=\"" + gabung(
                                akhir.toString(), rel) + "\""
                        }
                    else -> gabung(akhir.toString(), t)
                }
            }
            isi = lengkapiResolusi(absolut).toByteArray(Charsets.UTF_8)
            posisi = dataSpec.position.toInt().coerceIn(0, isi!!.size)
            val sisa = isi!!.size - posisi
            return if (dataSpec.length >= 0) minOf(sisa.toLong(),
                dataSpec.length) else sisa.toLong()
        }

        override fun read(buffer: ByteArray, offset: Int,
                          length: Int): Int {
            val data = isi ?: return hulu.read(buffer, offset, length)
            if (posisi >= data.size) return -1
            val n = minOf(length, data.size - posisi)
            System.arraycopy(data, posisi, buffer, offset, n)
            posisi += n
            return n
        }

        override fun getUri(): android.net.Uri? =
            if (isi != null) uriTerakhir else hulu.uri

        override fun getResponseHeaders(): Map<String, List<String>> =
            hulu.responseHeaders

        override fun close() {
            if (isi != null) isi = null else hulu.close()
        }
    }

    private fun permintaan(c: Calon, url: String, range: Boolean = false): Request {
        val b = Request.Builder().url(url).header("User-Agent", UA)
        c.headers.forEach { (k, v) -> b.header(k, v) }
        if (range) b.header("Range", "bytes=0-32767")
        return b.build()
    }

    private fun gabung(basis: String, relatif: String): String =
        if (relatif.startsWith("http")) relatif
        else runCatching { java.net.URI(basis).resolve(relatif).toString() }
            .getOrDefault(basis.substringBeforeLast("/") + "/" + relatif)

    /**
     * Validasi sampai segmen pertama benar mengalir, bukan master saja:
     * master bisa 200 tapi segmen 403/macet (penyebab gagal sesudah lama menunggu).
     */
    private suspend fun validasi(c: Calon, batasDetik: Long = 8): Calon? = cobaBatal {
        val t0 = System.currentTimeMillis()
        val klien = Katalog.http.newBuilder().callTimeout(batasDetik, TimeUnit.SECONDS).build()
        // Pasangan (teks, URL sesudah alihan).
        suspend fun teks(url: String): Pair<String, String>? =
            klien.newCall(permintaan(c, url)).batalBisa { r ->
                if (r.isSuccessful) r.body?.string()?.let {
                    bukaPlaylist(it, c.kunciPlaylist) to
                        r.request.url.toString() } else null }
        // Calon berkas MP4 langsung (sub menempel): validasi Range awal,
        // bukan playlist. Tinggi/label dari metadata sumber dipertahankan.
        if (c.subMenempel || c.url.contains(".mp4") ||
            c.url.contains("pixeldrain.com/api/file/") ||
            c.url.contains("googlevideo.com/videoplayback")) {
            val okMp4 = klien.newCall(permintaan(c, c.url, range = true))
                .batalBisa { r -> r.isSuccessful && (r.body?.bytes()?.size ?: 0) > 0 }
            if (!okMp4) return null
            return c.copy(cepatMs = System.currentTimeMillis() - t0)
        }
        val (master, basisMaster) = teks(c.url)?.takeIf {
            it.first.contains("#EXTM3U") && !it.first.contains("copy-notice") } ?: return null
        // Semua varian nyata master (maks 1080p) untuk panel kualitas;
        // varian di atas 1080p tidak ditampilkan dan tidak dipilih.
        val kualitas = kualitasDariMaster(master)
        val tinggi = kualitas.maxOrNull() ?: 0
        // Pilih varian <=720p supaya frame pertama cepat; tanpa varian = daftar segmen.
        var daftar = master; var basisDaftar = basisMaster
        val barisMaster = master.lines().map { it.trim() }
        val idxVarian = barisMaster.indices.filter {
            barisMaster[it].startsWith("#EXT-X-STREAM-INF") }
        if (idxVarian.isNotEmpty()) {
            val pilihan = idxVarian.mapNotNull { i ->
                val h = Regex("RESOLUTION=\\d+x(\\d+)").find(barisMaster[i])
                    ?.groupValues?.get(1)?.toIntOrNull() ?: 0
                barisMaster.getOrNull(i + 1)?.takeIf { it.isNotBlank() && !it.startsWith("#") }
                    ?.let { h to it }
            }.sortedBy { if (it.first in 1..720) -it.first else it.first }
                .firstOrNull() ?: return null
            val varian = teks(gabung(basisMaster, pilihan.second))
                ?.takeIf { it.first.contains("#EXTM3U") } ?: return null
            daftar = varian.first; basisDaftar = varian.second
        }
        val segmen = daftar.lines().map { it.trim() }
            .firstOrNull { it.isNotBlank() && !it.startsWith("#") } ?: return null
        val ok = klien.newCall(permintaan(c, gabung(basisDaftar, segmen), range = true))
            .batalBisa { r -> r.isSuccessful && (r.body?.bytes()?.size ?: 0) > 0 }
        if (!ok) return null
        c.copy(tinggi = tinggi, kualitas = kualitas,
            label = if (tinggi > 0) "${tinggi}p" else c.label,
            cepatMs = System.currentTimeMillis() - t0)
    }.getOrNull()

    /**
     * Tinggi varian nyata dari master HLS: RESOLUTION=1280x720,
     * atau NAME="720p" pada master tanpa RESOLUTION (sebagian
     * penyedia). Tanpa ini ember 720/480 hilang dari panel lebur
     * walau jalurnya ada. Maks 1080p, tidak mengarang.
     */
    fun kualitasDariMaster(master: String): List<Int> {
        // Per varian EXT-X-STREAM-INF saja (baris I-frame dan
        // EXT-X-MEDIA tidak ikut): RESOLUTION varian itu yang
        // menentukan, NAME="720p" hanya bila varian itu benar
        // tanpa RESOLUTION. Gabungan semua RESOLUTION + semua
        // NAME dulu membuat varian 854x480 ber-NAME 720p tampil
        // sebagai 720p di panel. Lebar ikut dihitung: 1920x816
        // (crop) efektif 1080p, bukan 720p. Bandwidth saja
        // tanpa tinggi/nama tidak mengarang kualitas. Maks
        // 1080p: 2160 tidak ditawarkan.
        return master.lines().map { it.trim() }
            .filter { it.startsWith("#EXT-X-STREAM-INF") }
            .mapNotNull { baris ->
                val resolusi = Regex("RESOLUTION=\\s*(\\d+)x(\\d+)")
                    .find(baris)
                if (resolusi != null) {
                    maxOf(resolusi.groupValues[2].toInt(),
                        resolusi.groupValues[1].toInt() * 9 / 16)
                } else {
                    Regex("NAME=\"(\\d{3,4})p\"").find(baris)
                        ?.groupValues?.get(1)?.toIntOrNull()
                }
            }
            .filter { it in 1..1080 }
            .distinct().sortedDescending().toList()
    }

    /**
     * Lengkapi daftar kualitas nyata calon yang belum tervalidasi
     * (antrean ganti-jalur) dengan membaca master HLS saja, paralel,
     * tanpa segmen: panel kualitas lebur semua sumber butuh tahu
     * ember tiap calon sebelum penonton memilih. Dijalankan di
     * latar sesudah putar mulai, tidak menahan frame pertama.
     * Gagal probe = calon apa adanya (ember tidak dikarang).
     */
    suspend fun lengkapiKualitas(calon: List<Calon>): List<Calon> =
        withContext(Dispatchers.IO) {
            calon.map { c ->
                async {
                    if (c.kualitas.isNotEmpty() || c.subMenempel ||
                        c.url.contains(".mp4") ||
                        c.url.contains("pixeldrain.com/api/file/") ||
                        c.url.contains("googlevideo.com/videoplayback")) c
                    else cobaBatal {
                        val klien = Katalog.http.newBuilder()
                            .callTimeout(5, TimeUnit.SECONDS).build()
                        val master = klien.newCall(permintaan(c, c.url))
                            .batalBisa { r ->
                                if (r.isSuccessful) r.body?.string()?.let {
                                    bukaPlaylist(it, c.kunciPlaylist) }
                                else null }
                            ?.takeIf { it.contains("#EXTM3U") }
                        val kualitas = master?.let { kualitasDariMaster(it) }
                            ?: emptyList()
                        // Manifest nyata menggantikan label apa
                        // pun yang menempel di calon: calon hanya
                        // 480p tidak lagi membawa tinggi 720.
                        // Manifest gagal/asing/tanpa varian =
                        // netral, ember tidak dikarang.
                        if (kualitas.isEmpty()) c.copy(tinggi = 0)
                        else c.copy(
                            kualitas = kualitas,
                            tinggi = kualitas.max())
                    }.getOrDefault(c.copy(tinggi = 0))
                }
            }.map { it.await() }
        }

    /** Satu episode sasaran pra-ambil spekulatif Beranda. */
    data class PraSiap(val id: Int, val episode: Int,
                       val cadanganId: Int = 0, val cadanganRute: String = "",
                       val bersihTambahan: List<String> = emptyList(),
                       val tolakPenyedia: List<String> = emptyList(),
                       val cadanganEpisode: List<Int> = emptyList(),
                       val judulTeks: String = "", val donghua: Boolean = false)

    @Volatile private var antrePra: Job? = null

    /**
     * Pra-ambil spekulatif sejak Beranda (maks 5 episode: Lanjutkan
     * Menonton + hero karusel teratas), berurutan satu-satu di
     * lingkup seumur proses supaya tidak berebut bandwidth dan
     * tidak mati saat penonton pindah layar. Ketuk Putar/Detail
     * membatalkan antre ini (lihat calon/praAmbil); yang sedang
     * dicari tetap dipakai bersama lewat pencarian berjalan.
     * Hasilnya masuk cache memori + persisten, jadi ketuk Putar
     * sesudahnya mulai dari calon siap, bukan balapan dari nol.
     */
    fun praAmbilAntre(ctx: Context, daftar: List<PraSiap>) {
        konteks = ctx.applicationContext
        antrePra?.cancel()
        val sasaran = daftar.distinctBy { it.id to it.episode }.take(5)
        if (sasaran.isEmpty()) return
        antrePra = lingkupBersama.launch {
            for (t in sasaran) {
                if (!isActive) break
                runCatching {
                    praAmbil(t.id, t.episode, t.cadanganId, t.cadanganRute,
                        bersihTambahan = t.bersihTambahan,
                        tolakPenyedia = t.tolakPenyedia,
                        cadanganEpisode = t.cadanganEpisode,
                        judulTeks = t.judulTeks, donghua = t.donghua,
                        ctx = ctx, dariAntre = true)
                }
                delay(300)
            }
        }
    }

    /** Layar asal antre ditinggal: hentikan pra-ambil Beranda. */
    fun batalPraAntre() {
        antrePra?.cancel()
    }

    /**
     * Pra-ambil sub utama calon teratas: URL yang sama persis
     * dengan yang akan diminta pemutar, lewat ambil-sekali
     * bersama (klik Putar di tengah pra-ambil tidak mengunduh
     * dua kali), hasil utuh layak masuk cache cue persisten.
     * Pilihan sub mati = tidak pra-ambil. Jaringan hemat/
     * terukur = tidak pra-ambil. Bahasa tanpa trek asli
     * (jalur terjemah di HP) dilewati: pemutar yang bekerja.
     * Tidak memblokir Putar, gagal diam (pemutar mencoba lagi
     * dengan antrean lengkapnya).
     */
    private suspend fun praAmbilSub(id: Int, episode: Int,
                                    teratas: Calon) {
        val ctx = konteks ?: return
        if (teratas.subMenempel || !teratas.bersih) return
        if (HematData.kebijakan(ctx).hemat) return
        val pilihan = Simpanan.bahasaSub(ctx)
        if (pilihan == "off") return
        val bahasa = Subtitel.subEfektif(pilihan,
            teratas.subs.map { it.lang }, offline = false)
        val utama = teratas.subs
            .firstOrNull { it.lang == bahasa }?.url
            ?.let { Subtitel.normalisasiUrl(it) } ?: return
        val kunci = Subtitel.kunciCacheCue(
            id, episode, bahasa, utama)
        if (Subtitel.bacaCacheCue(ctx, kunci) != null) return
        // Sub final dari bundle statis (cdn utama, cadangan
        // api..api5) didahulukan: cue final masuk cache cue
        // yang sama dengan jalur lama, pemutar tidak berubah.
        // Bundle episode berikut dipra-ambil di latar selagi
        // episode ini disiapkan. Bundle absen/gagal = jalur
        // sub progresif/terjemah lama di bawah persis.
        lingkupBersama.launch {
            Statis.praAmbilBundle(ctx, id, episode + 1, bahasa)
        }
        val teksBundle = try {
            Statis.subFinalTeks(ctx, id, episode, bahasa)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        if (teksBundle != null) {
            val cuesBundle = Subtitel.parseSemua(teksBundle)
            if (Subtitel.hasilLayak(200, cuesBundle)) {
                Subtitel.simpanCacheCue(ctx, kunci, cuesBundle)
                return
            }
        }
        // Utama dulu, cadangan terjemah server sesudahnya,
        // sama urutan antrean pemutar untuk bahasa ini.
        val cadangan = if (bahasa == "id") {
            teratas.subs.sortedBy { if (it.lang == "en") 0 else 1 }
                .mapNotNull { Subtitel.urlTerjemahId(it.url) }
                .distinct().filter { it != utama }.take(2)
        } else emptyList()
        for (url in listOf(utama) + cadangan) {
            val hasil = try {
                Subtitel.ambilUrlSekali(url,
                    tampilSebagian = false,
                    simpan = { cues ->
                        Subtitel.simpanCacheCue(ctx, kunci, cues) })
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                continue
            }
            if (hasil.third && Subtitel.hasilLayak(
                    hasil.first, hasil.second)) return
        }
    }

    /** Pra-ambil saat Detail dibuka: calon tersimpan di cache calon +
     *  dua segmen pertama varian <=720p calon teratas disimpan ke cache
     *  segmen HP, jadi ketuk Putar langsung frame dari lokal, bukan
     *  menunggu jaringan. Berlaku semua judul/episode. */
    @OptIn(UnstableApi::class)
    suspend fun praAmbil(id: Int, episode: Int, cadanganId: Int = 0, cadanganRute: String = "",
                         bersihTambahan: List<String> = emptyList(),
                         tolakPenyedia: List<String> = emptyList(),
                         cadanganEpisode: List<Int> = emptyList(),
                         judulTeks: String = "", donghua: Boolean = false,
                         ctx: Context? = null, dariAntre: Boolean = false,
                         segmenPertama: Boolean = false,
                         onDurasi: ((Int) -> Unit)? = null) {
        // Pra-ambil nyata (Detail/episode berikut) mengalahkan
        // antre spekulatif Beranda.
        if (!dariAntre) antrePra?.cancel()
        if (ctx != null) { konteks = ctx.applicationContext; siapkanCache(ctx) }
        // Semua pekerjaan hangat adalah anak pemanggil: layar
        // ditinggal = panggilan jaringannya ikut dibatalkan.
        // Pencarian calon() tetap bersama (dipakai tombol Putar).
        coroutineScope {
        val induk = this
        // Potongan video hanya di jaringan longgar (tak terukur).
        val bolehSegmen = segmenPertama && konteks?.let {
            HematData.kebijakan(it).praEpisodeBerikut } == true
        // Hangatkan playlist+segmen sejak calon bersih+selaras
        // pertama tiba, jangan tunggu daftar penuh calon()
        // (balapan+validasi bisa 2,5 dtk sesudah calon pertama):
        // ketuk Putar cepat sesudah Detail dibuka tetap frame
        // dari playlist lokal. Sekali saja per pra-ambil.
        val sudahHangat = java.util.concurrent.atomic.AtomicBoolean(false)
        suspend fun hangatkanCalon(teratas: Calon) {
            if (!sudahHangat.compareAndSet(false, true)) return
            withContext(Dispatchers.IO) {
            cobaBatal {
                val klien = Katalog.http.newBuilder().callTimeout(8, TimeUnit.SECONDS).build()
                suspend fun teks(url: String): Pair<String, String> =
                    klien.newCall(permintaan(teratas, url))
                        .batalBisa { r -> bukaPlaylist(
                        r.body?.string() ?: "", teratas.kunciPlaylist) to
                            r.request.url.toString() }
                        // Playlist (sudah dibuka XOR-nya) disimpan singkat
                        // di memori: pemutar memakainya sekali, tanpa
                        // unduh ulang. Segmen tidak pernah disimpan.
                        // Yang dialihkan TIDAK disimpan: jawaban cache
                        // memakai URL asal sebagai basis, URI relatifnya
                        // akan menunjuk alamat salah.
                        .also { (isi, akhir) ->
                            if (akhir == url.toHttpUrlOrNull()?.toString())
                                CachePlaylist.simpan(url, isi) }
                if (teratas.subMenempel) {
                    // Berkas MP4: hangatkan Range awal saja, bukan playlist.
                    if (bolehSegmen)
                        klien.newCall(permintaan(teratas, teratas.url, range = true))
                            .batalBisa { it.body?.bytes() }
                    return@cobaBatal
                }
                val (master, basisMaster) = teks(teratas.url)
                // Varian <=720p tertinggi dihangatkan: titik mulai aman
                // Otomatis; ABR naik ke 1080p sendiri bila jaringan
                // kuat, segmen 720p dari cache tetap terpakai awal.
                val baris = master.lines().map { it.trim() }
                val pilihanVarian = baris.indices
                    .filter { baris[it].startsWith("#EXT-X-STREAM-INF") }
                    .mapNotNull { i ->
                        val h = Regex("RESOLUTION=\\d+x(\\d+)").find(baris[i])
                            ?.groupValues?.get(1)?.toIntOrNull() ?: 0
                        baris.getOrNull(i + 1)?.takeIf { it.isNotBlank() && !it.startsWith("#") }
                            ?.let { h to it }
                    }
                    .sortedBy { if (it.first in 1..720) -it.first else it.first }
                    .firstOrNull()
                val varian = pilihanVarian?.second
                val tinggiVarian = pilihanVarian?.first ?: 0
                val (daftar, urlVarian) = if (varian == null)
                    master to basisMaster
                else teks(gabung(basisMaster, varian))
                // Durasi asli episode dari EXTINF playlist yang
                // sudah diambil pra-ambil ini: katalog/AniList
                // kosong (donghua durasi metadata null) tetap
                // tampil durasi tanpa permintaan baru.
                durasiPlaylistDetik(daftar).takeIf { it > 60 }
                    ?.let { d -> runCatching { onDurasi?.invoke(d) } }
                // Segmen pertama ke cache segmen HP, HANYA episode
                // aktif di Detail (segmenPertama=true dari
                // LayarDetail; antre Beranda/episode berikut tidak,
                // jangan boros kuota spekulatif) dan hanya varian
                // <=720p. Dibatasi 2 MB pertama: segmen 720p utuh
                // umumnya di bawah itu, segmen raksasa hanya
                // terisi sebagian dan pemutar melanjutkannya dari
                // cache (span parsial SimpleCache). Ketuk Putar
                // lalu frame dari lokal, bukan menunggu jaringan.
                val cache = cacheSegmen
                if (bolehSegmen && cache != null &&
                    (tinggiVarian in 1..720 || varian == null)) {
                    val seg1 = daftar.lines().map { it.trim() }
                        .firstOrNull { it.isNotBlank() && !it.startsWith("#") }
                    val urlSeg = seg1?.let { gabung(urlVarian, it) }
                    val jalurSeg = urlSeg?.substringBefore("?")
                        ?.lowercase() ?: ""
                    if (urlSeg != null && listOf(".ts", ".m4s", ".mp4",
                            ".jpg", ".jpeg", ".png", ".webp")
                            .any { jalurSeg.endsWith(it) }) {
                        val upstream = OkHttpDataSource.Factory(
                            Katalog.http.newBuilder()
                                .callTimeout(15, TimeUnit.SECONDS).build())
                            .setUserAgent(UA)
                            .setDefaultRequestProperties(
                                teratas.headers.ifEmpty {
                                    mapOf("Referer" to teratas.referer) })
                        // CacheWriter Media3 1.5 menerima
                        // CacheDataSource (bukan Cache mentah).
                        val sumberCache = CacheDataSource.Factory()
                            .setCache(cache)
                            .setUpstreamDataSourceFactory(upstream)
                            .setFlags(
                                CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
                            .createDataSource() as CacheDataSource
                        val penulis = CacheWriter(sumberCache,
                            DataSpec.Builder().setUri(Uri.parse(urlSeg))
                                .setLength(2_000_000).build(),
                            null, null)
                        val penjaga = this@withContext.launch(
                            start = CoroutineStart.UNDISPATCHED) {
                            try { awaitCancellation() }
                            finally { penulis.cancel() }
                        }
                        try { penulis.cache() } finally { penjaga.cancel() }
                    }
                }
            }
            }
        }
        val teratas = runCatching { calon(id, episode, cadanganId = cadanganId, cadanganRute = cadanganRute,
            bersihTambahan = bersihTambahan, tolakPenyedia = tolakPenyedia,
            cadanganEpisode = cadanganEpisode, judulTeks = judulTeks,
            donghua = donghua, dariPraAmbil = true,
            onPertama = { daftar ->
                daftar.firstOrNull()?.let { c ->
                    induk.launch { hangatkanCalon(c) }
                    if (!dariAntre) induk.launch {
                        praAmbilSub(id, episode, c) }
                }
            }).firstOrNull() }.getOrNull() ?: return@coroutineScope
        hangatkanCalon(teratas)
        if (!dariAntre) praAmbilSub(id, episode, teratas)
        }
    }

}









/** Total durasi playlist media (detik) dari EXTINF;
 *  0 bila bukan playlist media/tidak terbaca. */
internal fun durasiPlaylistDetik(daftar: String): Int =
    Regex("""#EXTINF:([0-9]+(?:\.[0-9]+)?)""").findAll(daftar)
        .sumOf { it.groupValues[1].toDoubleOrNull() ?: 0.0 }
        .let { if (it in 1.0..21600.0) it.toInt() else 0 }

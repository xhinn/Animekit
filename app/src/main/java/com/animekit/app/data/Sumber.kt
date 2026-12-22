package com.animekit.app.data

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
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.common.C
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import java.security.KeyFactory
import java.security.SecureRandom
import java.security.spec.MGF1ParameterSpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import javax.crypto.spec.OAEPParameterSpec
import javax.crypto.spec.PSource

/**
 * Provider modular: sumber utama + sumber cadangan, banyak host di belakangnya.
 * Semua sumber dicari paralel, calon bersih divalidasi di jaringan HP,
 * gagal langsung ganti calon berikutnya, tautan mati tidak diulang.
 * Nama sumber dan host tidak pernah tampil ke penonton.
 */
object Sumber {
    // Dua pintu cepat gudang sama: vidtube terukur lebih cepat
    // (median hangat 174 ms) daripada megaplay (245 ms).
    private val PINTU_CEPAT = setOf("vidtube", "megaplay")

    // VidTube dan MegaPlay dua pintu ke gudang video yang SAMA:
    // dihitung satu keluarga di mana pun keragaman dinilai
    // (antrean dini, syarat 2 penyedia, ganti jalur saat macet).
    // Menghitungnya dua sumber membuat macet vidtube pindah ke
    // megaplay dengan masalah gudang yang sama (tangkapan layar
    // pengguna 2026-12-17 17:35, berlaku semua judul).
    fun keluarga(penyedia: String): String = when (penyedia) {
        in PINTU_CEPAT, "anikoto" -> "pintu-cepat" // anikoto = gudang megaplay
        "kickass", "kickassanime" -> "kickass"
        else -> penyedia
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
                           kualitasCocok: (Calon) -> Boolean): Int? {
        val keluargaGagal = penyediaGagal?.let { keluarga(it) }
        fun cocok(i: Int, wajibSelaras: Boolean): Boolean {
            val c = calon[i]
            return !c.dub && keluarga(c.penyedia) != keluargaGagal &&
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
        return when (penyedia) {
            "vidtube" -> 2
            "megaplay" -> 3
            else -> 50
        }
    }

    /** Segmen-cepat: ember kualitas nyata calon (dari server).
     *  Bawaan penonton 720p tetap; calon hanya-1080p membuat
     *  irisan pertama ±4x lebih berat (Romeo ep2 HP: strmcx
     *  1080p 1.003KB frame 7.851ms, vidtube 720p 247KB).
     *  Calon ber-720p didahulukan, lalu 480p, tak diketahui,
     *  terakhir terbukti hanya 1080p. */
    private fun skorEmber(c: Calon): Int = when {
        720 in c.kualitas -> 0
        480 in c.kualitas -> 1
        c.kualitas.isEmpty() -> 2
        1080 in c.kualitas -> 3
        else -> 4
    }

    /** Pintu cepat: ukuran nyata menang (<= 1 dtk); belum terukur
     *  memakai daftar tetap. Keluarga gudang tetap vidtube+megaplay. */
    private fun pintuCepat(penyedia: String): Boolean {
        val ms = latensiPenyedia(penyedia)
        return if (ms > 0) ms <= 1000 else penyedia in PINTU_CEPAT
    }

    private fun catatLatensiHasil(hasil: List<Calon>, ms: Long) {
        val ctx = konteks ?: return
        hasil.filter { it.bersih && !it.dub && it.penyedia.isNotBlank() }
            .map { it.penyedia }.distinct()
            .forEach { Simpanan.catatLatensi(ctx, it, ms) }
    }

    private const val UA =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/149.0.0.0 Mobile Safari/537.36"
    @Volatile private var csrf: String? = null
    @Volatile private var kunci: SecretKey? = null
    @Volatile private var terbungkus: String? = null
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
        val kual = o.optJSONArray("kualitas")
        val subs = o.optJSONArray("subs")
        Calon(url = o.optString("url"), referer = o.optString("referer"),
            label = o.optString("label"), tinggi = o.optInt("tinggi"),
            kualitas = if (kual == null) emptyList()
                else List(kual.length()) { kual.optInt(it) },
            subs = if (subs == null) emptyList() else List(subs.length()) {
                val s = subs.getJSONObject(it)
                SubBerkas(s.optString("lang"), s.optString("url")) },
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
            .takeIf { it.url.isNotBlank() && it.bersih && it.selaras && !it.dub }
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
                    val segmen = jalur.endsWith(".ts") ||
                        jalur.endsWith(".m4s") || jalur.endsWith(".mp4") ||
                        jalur.endsWith(".aac") || jalur.endsWith(".m4a") ||
                        jalur.endsWith(".mp3") || jalur.endsWith(".webm") ||
                        host.contains("googlevideo.com") ||
                        jalur.contains("pixeldrain.com/api/file/")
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

    private fun ambilTeks(url: String): String {
        // Batas keras: siapkan() memegang kunci synchronized selama
        // ambil csrf/kunci; tanpa callTimeout satu hang di 4G
        // mengunci sumber utama untuk SEMUA judul berikutnya
        // (pengguna 2026-12-18: masih banyak tidak bisa ditonton).
        return Katalog.http.newBuilder()
            .callTimeout(6, TimeUnit.SECONDS).build()
            .newCall(Request.Builder().url(url)
                .header("User-Agent", UA)
                .header("Referer", Katalog.basisSumber + "/").build())
            .execute().use { it.body?.string() ?: "" }
    }

    @Synchronized
    private fun siapkan() {
        if (csrf != null && kunci != null) return
        val basis = Katalog.basisSumber
        // csrf + kunci publik diambil paralel: hemat satu putaran jaringan di 4G.
        val fCsrf = java.util.concurrent.CompletableFuture.supplyAsync {
            JSONObject(ambilTeks("$basis/api/csrf")).optString("token") }
        val fPk = java.util.concurrent.CompletableFuture.supplyAsync {
            JSONObject(ambilTeks("$basis/api/.ek")).optString("pk") }
        csrf = fCsrf.get(); val pk = fPk.get()
        val pub = KeyFactory.getInstance("RSA")
            .generatePublic(X509EncodedKeySpec(Base64.decode(pk, Base64.DEFAULT)))
        val gen = KeyGenerator.getInstance("AES"); gen.init(256)
        kunci = gen.generateKey()
        val cipher = Cipher.getInstance("RSA/ECB/OAEPWithSHA-256AndMGF1Padding")
        cipher.init(Cipher.WRAP_MODE, pub,
            OAEPParameterSpec("SHA-256", "MGF1", MGF1ParameterSpec.SHA256, PSource.PSpecified.DEFAULT))
        terbungkus = Base64.encodeToString(cipher.wrap(kunci), Base64.NO_WRAP)
    }

    /** Hangatkan sesi enkripsi + sambungan semua host sumber sejak
     *  Beranda, supaya ketuk episode tidak menunggu csrf+kunci dan
     *  jabat tangan DNS/TLS tiap host (penyebab calon pertama lama).
     *  Preconnect paralel di latar, tidak menahan Beranda; kolam
     *  OkHttp bersama memakai ulang sambungannya saat balapan. */
    suspend fun hangatkan(ctx: Context? = null) = withContext(Dispatchers.IO) {
        if (ctx != null) konteks = ctx.applicationContext
        val basis = listOf(Katalog.basisSumber, Katalog.basisCadangan,
            Katalog.basisMegaplay, Katalog.basisVidtube, Katalog.basisAnikage,
            Katalog.basisAnikageProxy, Katalog.basisKickass,
            Katalog.basisShikai, Katalog.basisNekowatch,
            Katalog.basisRajadonghua, Katalog.PAGES,
            "https://graphql.anilist.co")
            // Host penyiap ikut dihangatkan: hanya-server membuat
            // permintaan pertama ke Altare/CF membayar DNS+TLS
            // penuh di 4G bila tidak dipanaskan sejak Beranda.
            .plus(Katalog.daftarPenyiap).distinct()
        basis.forEach { b ->
            lingkupBersama.launch {
                runCatching {
                    Katalog.http.newBuilder()
                        .callTimeout(4, TimeUnit.SECONDS).build()
                        .newCall(Request.Builder().url("$b/")
                            .header("User-Agent", UA).head().build())
                        .execute().use { }
                }
            }
        }
        runCatching { siapkan() }
        Unit
    }

    private fun tanya(path: String): JSONObject {
        siapkan()
        val basis = Katalog.basisSumber
        val tanya = path.substringAfter('?', "")
        val payload = JSONObject().put("p", path.substringBefore('?')).put("m", "GET")
            .put("b", JSONObject.NULL)
        if (tanya.isNotEmpty()) payload.put("q", tanya)
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val enc = Cipher.getInstance("AES/GCM/NoPadding")
        enc.init(Cipher.ENCRYPT_MODE, kunci, GCMParameterSpec(128, iv))
        enc.updateAAD(csrf!!.toByteArray())
        val data = enc.doFinal(payload.toString().toByteArray())
        val nonce = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val amplop = JSONObject()
            .put("k", terbungkus)
            .put("iv", Base64.encodeToString(iv, Base64.NO_WRAP))
            .put("d", Base64.encodeToString(data, Base64.NO_WRAP))
            .put("n", Base64.encodeToString(nonce, Base64.NO_WRAP))
        val r = Katalog.http.newBuilder()
            .callTimeout(12, TimeUnit.SECONDS).build()
            .newCall(Request.Builder().url("$basis/api/q")
            .header("User-Agent", UA).header("Referer", "$basis/")
            .header("X-CSRF-Token", csrf!!)
            .post(amplop.toString().toRequestBody("application/json".toMediaType())).build()).execute()
        val j = JSONObject(r.body?.string() ?: "{}")
        val encB64 = j.optString("enc")
        if (encB64.isBlank()) return j
        val raw = Base64.decode(encB64, Base64.DEFAULT)
        val dec = Cipher.getInstance("AES/GCM/NoPadding")
        dec.init(Cipher.DECRYPT_MODE, kunci, GCMParameterSpec(128, raw.copyOfRange(0, 12)))
        dec.updateAAD(csrf!!.toByteArray())
        return JSONObject(String(dec.doFinal(raw.copyOfRange(12, raw.size))))
    }

    private fun subsDari(o: JSONObject): List<SubBerkas> {
        val arr = o.optJSONArray("subtitles") ?: return emptyList()
        return List(arr.length()) {
            val s = arr.getJSONObject(it)
            SubBerkas(s.optString("lang"), s.optString("url"))
        }.filter { it.url.isNotBlank() }
    }

    /**
     * Calon tercepat untuk satu episode, tanpa menunggu semua calon selesai:
     * validasi paralel master+segmen pertama di jaringan HP, begitu 4 calon
     * lolos (atau batas 3,5 detik) langsung kembali, tercepat di depan.
     * Host di [kecualiHost] (sudah terbukti mati) tidak dicoba lagi.
     */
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
            val siap = daftar.distinctBy { it.url }
                .filter { it.bersih && it.selaras && !it.dub }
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
                        c -> c.bersih && c.selaras && !c.dub }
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
            val utama = lingkupSumber.async {
                // HANYA SERVER: ambil langsung dimatikan.
                return@async emptyList<Calon>()
                // Judul belum ter-cache di sumber bisa 20 dtk (Your Name
                // 2026-12-16: jawaban kosong sesudah 20,5 dtk); batas
                // pendek membunuhnya jadi gagal total. Pra-ambil di
                // Detail membuat ketuk Putar tetap langsung dari cache.
                withTimeoutOrNull(15000) {
                    mentahUtama(id, episode, kecualiHost, bersihTambahan, tolakPenyedia)
                } ?: emptyList()
            }
            val cadangan = lingkupSumber.async {
                // HANYA SERVER: ambil langsung dimatikan.
                return@async emptyList<Calon>()
                withTimeoutOrNull(15000) {
                    mentahCadangan(id, episode, cadanganId, cadanganRute, kecualiHost,
                        tolakPenyedia, cadanganEpisode)
                } ?: emptyList()
            }
            // Pintu cepat ketiga dicari paralel juga: 2 permintaan kecil,
            // melewati API utama yang bisa lambat/gagal (2026-12-16).
            val megaplay = lingkupSumber.async {
                // HANYA SERVER: ambil langsung dimatikan.
                return@async emptyList<Calon>()
                withTimeoutOrNull(15000) {
                    mentahPintuCepat(Katalog.basisMegaplay, "megaplay",
                        id, episode, judulTeks, donghua, kecualiHost,
                        bersihTambahan, tolakPenyedia)
                } ?: emptyList()
            }
            // Pintu cepat kedua (vidtube) paralel juga: pola embed
            // sama persis megaplay, median hangat terukur 174 ms
            // vs 245 ms (2026-12-17). Gudang sama, host beda:
            // cadangan bila pintu megaplay lambat/mati.
            val vidtube = lingkupSumber.async {
                // HANYA SERVER: ambil langsung dimatikan.
                return@async emptyList<Calon>()
                withTimeoutOrNull(15000) {
                    mentahPintuCepat(Katalog.basisVidtube, "vidtube",
                        id, episode, judulTeks, donghua, kecualiHost,
                        bersihTambahan, tolakPenyedia)
                } ?: emptyList()
            }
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
                        bersihTambahan, tolakPenyedia) { kirimPertama(it) }
                } ?: emptyList()
            }
            val anikage = lingkupSumber.async {
                // HANYA SERVER: ambil langsung dimatikan.
                return@async emptyList<Calon>()
                withTimeoutOrNull(15000) {
                    mentahAnikage(id, episode, judulTeks, donghua, kecualiHost,
                        bersihTambahan, tolakPenyedia)
                } ?: emptyList()
            }
            // Sumber mandiri kelima dicari paralel juga: CDN sendiri,
            // tidak ikut tumbang bersama keluarga pintu cepat.
            val kickass = lingkupSumber.async {
                // HANYA SERVER: ambil langsung dimatikan.
                return@async emptyList<Calon>()
                withTimeoutOrNull(15000) {
                    mentahKickass(id, episode, judulTeks, donghua, kecualiHost,
                        bersihTambahan, tolakPenyedia)
                } ?: emptyList()
            }
            // Sumber mandiri keenam dicari paralel juga: gudang
            // FlixCloud/fernbucket, tidak ikut tumbang bersama
            // keluarga pintu cepat maupun krussdomi.
            val shikai = lingkupSumber.async {
                // HANYA SERVER: ambil langsung dimatikan.
                return@async emptyList<Calon>()
                withTimeoutOrNull(15000) {
                    mentahShikai(id, episode, judulTeks, donghua, kecualiHost,
                        bersihTambahan, tolakPenyedia)
                } ?: emptyList()
            }
            // Sumber mandiri ketujuh dicari paralel juga: gudang
            // STRM.CX host *.top, tidak ikut tumbang bersama
            // keluarga pintu cepat, krussdomi, maupun fernbucket.
            val strmcx = lingkupSumber.async {
                // HANYA SERVER: ambil langsung dimatikan.
                return@async emptyList<Calon>()
                withTimeoutOrNull(15000) {
                    mentahStrmcx(id, episode, judulTeks, donghua, kecualiHost,
                        bersihTambahan, tolakPenyedia)
                } ?: emptyList()
            }
            // Balapan antar-sumber, bukan antre di belakang sumber utama:
            // dulu hasilUtama.await() menahan semuanya sampai 25 dtk
            // walau pintu cepat sudah siap 2 dtk (Naruto Shippuden ep1
            // memuat lama di HP pengguna 2026-12-17). Begitu ada calon
            // bersih+selaras, beri tenggang 1,2 dtk untuk calon
            // pembanding/cadangan lalu lanjut validasi; sumber lambat
            // ditinggal. Tanpa calon bersih sama sekali, tunggu semua
            // sampai batas masing-masing (gagal jujur, bukan menyerah
            // dini). Berlaku semua judul/episode, bukan satu judul.
            val kanalSumber = Channel<List<Calon>>(Channel.UNLIMITED)
            // Sumber donghua mandiri kedelapan dicari paralel juga:
            // gudang MP4 sendiri, hanya judul donghua yang katalog
            // tandai bersihTambahan dan hanya episode gratisnya.
            val rajadonghua = lingkupSumber.async {
                // HANYA SERVER: ambil langsung dimatikan.
                return@async emptyList<Calon>()
                withTimeoutOrNull(20000) {
                    mentahRajadonghua(id, episode, judulTeks, donghua,
                        kecualiHost, bersihTambahan, tolakPenyedia)
                } ?: emptyList()
            }
            val semuaTugas = listOf(utama, cadangan, megaplay, vidtube, penyiap, anikage, kickass, shikai, strmcx, rajadonghua)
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
        val unik = semuaUnik.filter { it.bersih && (it.selaras || it.dub) }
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

    /** Calon sumber utama (belum divalidasi); hanya encode terbukti bersih
     *  yang ditandai bersih, sisanya dibuang di calon(). */
    private fun mentahUtama(id: Int, episode: Int,
                            kecualiHost: Set<String>,
                            bersihTambahan: List<String> = emptyList(),
                            tolakPenyedia: List<String> = emptyList()): List<Calon> {
        val hasil = runCatching {
            tanya("/api/miruro/all-sources?anilistId=$id&episode=$episode")
        }.getOrNull() ?: run {
            // Sesi enkripsi basi: buat baru sekali, lalu coba lagi.
            csrf = null; kunci = null; terbungkus = null
            runCatching { tanya("/api/miruro/all-sources?anilistId=$id&episode=$episode") }
                .getOrNull() ?: return emptyList()
        }
        val mentah = mutableListOf<Calon>()
        // Acuan timing sub Indonesia: intro penyedia asal sub (anikoto-sub).
        // Calon penyedia lain digeser sebesar selisih intronya terhadap
        // acuan, hanya bila start+end konsisten (selisih <=2 dtk); intro
        // yang tidak konsisten adalah beda definisi segmen, bukan geser
        // dialog, offset buta akan merusak (audit 2026-12-16).
        fun introDari(kat: String, prov: String): Pair<Double, Double>? {
            val arr = hasil.optJSONArray(kat) ?: return null
            for (i in 0 until arr.length()) {
                val p = arr.getJSONObject(i)
                if (p.optString("provider") == prov) {
                    val intro = p.optJSONObject("intro") ?: continue
                    if (!intro.has("start") || !intro.has("end")) continue
                    val a = intro.optDouble("start"); val b = intro.optDouble("end")
                    if (a >= 0 && b > a) return a to b
                }
            }
            return null
        }
        val acuanIntro = introDari("sub", "anikoto") ?: introDari("dub", "anikoto")
        for ((kunciKat, dub) in listOf("sub" to false, "dub" to true)) {
            val kat: JSONArray = hasil.optJSONArray(kunciKat) ?: continue
            for (i in 0 until kat.length()) {
                val penyedia = kat.getJSONObject(i)
                val subs = subsDari(penyedia)
                val streams = penyedia.optJSONArray("streams") ?: continue
                for (j in 0 until streams.length()) {
                    val st = streams.getJSONObject(j)
                    val url = st.optString("url")
                    if (!url.contains(".m3u8")) continue
                    if (runCatching { java.net.URI(url).host }.getOrNull() in kecualiHost) continue
                    // Semua header penyedia wajib ikut (Referer + Origin);
                    // membuang Origin membuat sebagian host menjawab 403.
                    val headers = mutableMapOf<String, String>()
                    st.optJSONObject("headers")?.let { h ->
                        h.keys().forEach { k -> h.optString(k).takeIf { it.isNotBlank() }
                            ?.let { headers[k] = it } }
                    }
                    val ref = headers["Referer"] ?: (Katalog.basisSumber + "/")
                    headers.putIfAbsent("Referer", ref)
                    val namaPenyedia = penyedia.optString("provider")
                    val namaServer = st.optString("server")
                    // Bersih terbukti frame detik dialog (audit 2026-12-15),
                    // BUKAN metadata: icarus encode-2 sub Inggrisnya
                    // MENEMPEL walau penyedianya sama (FMA 0:24, Naruto
                    // 0:19, laporan pengguna); encode-3 sub bersih,
                    // encode-1 dub bersih. anikoto bersub terpisah bersih,
                    // tanpa sub terpisah menempel (Your Name/A Silent
                    // Voice); dub anikoto bersih; HD-1 tidak terbukti (frame hijau). Penyedia lain tidak
                    // terbukti bersih, dibuang.
                    val encode = Regex("""(?:icarus-|cloudflare-|direct-)(\d+)""")
                        .find(namaServer)?.groupValues?.get(1)?.toIntOrNull()
                    // Pengecualian per judul dari katalog (gerbang frame
                    // per judul): tolakPenyedia mengalahkan semuanya;
                    // bersihTambahan bersih khusus judul ini. Syarat
                    // .m3u8 di atas tetap wajib untuk keduanya.
                    val bersih = when {
                        namaPenyedia in tolakPenyedia -> false
                        namaPenyedia in bersihTambahan -> true
                        namaPenyedia == "icarus" -> encode == 3 || (dub && encode == 1)
                        namaPenyedia == "anikoto" ->
                            namaServer != "HD-1" && (subs.isNotEmpty() || dub)
                        else -> false
                    }
                    val intro = penyedia.optJSONObject("intro")?.takeIf {
                        it.has("start") && it.has("end") &&
                        it.optDouble("start") >= 0 &&
                        it.optDouble("end") > it.optDouble("start") }?.let {
                        it.optDouble("start") to it.optDouble("end") }
                    var geserMs = 0L; var selaras = true
                    if (acuanIntro != null && intro != null) {
                        val dMulai = intro.first - acuanIntro.first
                        val dAkhir = intro.second - acuanIntro.second
                        if (kotlin.math.abs(dAkhir - dMulai) <= 2.0) {
                            // Rata-rata start+end: Black Clover ep23 intro +3/+5,
                        // offset audio terbukti +4,00 dtk (skor 1,00).
                        geserMs = ((dMulai + dAkhir) / 2 * 1000).toLong()
                        } else selaras = false
                    } else if (namaPenyedia != "anikoto") {
                        // Tanpa acuan intro asal sub, offset calon lain
                        // TIDAK terbukti (One Piece ep1, laporan pengguna
                        // 2026-12-16 sub tidak pas di 6:31).
                        selaras = false
                    }
                    mentah += Calon(url, ref, if (dub) "Dub" else "Sub",
                        subs = subs, dub = dub, headers = headers,
                        penyedia = namaPenyedia, server = namaServer,
                        bersih = bersih, geserSubMs = geserMs,
                        selaras = selaras)
                }
            }
        }
        return mentah
    }


    private const val UA_CADANGAN =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/149.0.0.0 Mobile Safari/537.36"

    private fun ambilJson(url: String, headers: Map<String, String>): JSONObject? =
        runCatching {
            val b = Request.Builder().url(url).header("User-Agent", UA_CADANGAN)
                .header("Accept", "application/json, text/plain, */*")
            headers.forEach { (k, v) -> b.header(k, v) }
            Katalog.http.newBuilder().callTimeout(6, TimeUnit.SECONDS).build()
                .newCall(b.build()).execute().use { r ->
                    if (r.isSuccessful) JSONObject(r.body?.string() ?: "") else null
                }
        }.getOrNull()

    // Peta id katalog -> id AniList untuk pintu cepat; katalog memakai
    // id MAL untuk anime Jepang dan id AniList untuk sebagian donghua,
    // jadi keduanya dicoba dan dicocokkan judulnya (Black Clover katalog
    // 34572 = MAL, pintu butuh AniList 97940; Immortal King 126357 sudah
    // AniList). Salah id = salah judul, tidak boleh ditebak.
    private val cacheAnilist = mutableMapOf<Int, Int>()

    private fun idAnilist(id: Int, judulTeks: String,
                          donghua: Boolean = false): Int {
        // Id katalog donghua sudah id AniList (21840 Hitori, 126357
        // Immortal King): lookup GraphQL yang kena 403/lambat di 4G
        // mematikan semua sumber alternatif donghua sekaligus dan
        // menyisakan sumber utama lambat (gagal 0:00 pengguna
        // 2026-12-17). Donghua langsung pakai id katalog.
        if (donghua) return id
        synchronized(cacheAnilist) { cacheAnilist[id]?.let { return it } }
        // Simpanan antar-restart: lookup yang sudah terbukti tidak
        // diulang tiap aplikasi dibuka.
        runCatching {
            konteks?.getSharedPreferences("anilist-id", Context.MODE_PRIVATE)
                ?.getInt(id.toString(), 0)?.takeIf { it > 0 }
        }.getOrNull()?.let {
            synchronized(cacheAnilist) { cacheAnilist[id] = it }; return it
        }
        // Jaringan di LUAR kunci: dulu synchronized menahan semua
        // sumber lain antre di belakang satu lookup (sampai 8 dtk).
        val hasil = idAnilistDalam(id, judulTeks)
        if (hasil > 0) {
            synchronized(cacheAnilist) { cacheAnilist[id] = hasil }
            runCatching {
                konteks?.getSharedPreferences("anilist-id",
                    Context.MODE_PRIVATE)?.edit()
                    ?.putInt(id.toString(), hasil)?.apply()
            }
        }
        return hasil
    }

    private fun idAnilistDalam(id: Int, judulTeks: String): Int {
        fun norm(t: String) = t.lowercase().replace(Regex("[^a-z0-9]"), "")
        fun cocok(o: JSONObject?): Boolean {
            val t = o?.optJSONObject("title") ?: return false
            val target = norm(judulTeks)
            return target.isNotEmpty() && listOf(t.optString("english"),
                t.optString("romaji")).any { norm(it) == target }
        }
        fun tanyaAniList(query: String, variabel: JSONObject): JSONObject? =
            runCatching {
                val badan = JSONObject().put("query", query)
                    .put("variables", variabel).toString()
                    .toRequestBody("application/json".toMediaType())
                val teks = Katalog.http.newBuilder()
                    .callTimeout(5, TimeUnit.SECONDS).build()
                    .newCall(Request.Builder()
                        .url("https://graphql.anilist.co")
                        .header("User-Agent", UA).post(badan).build())
                    .execute().use {
                        if (it.isSuccessful) it.body?.string() ?: "" else "" }
                JSONObject(teks).optJSONObject("data")
            }.getOrNull()
        val data = tanyaAniList(
            "query(\$i:Int){a:Media(idMal:\$i){id title{english romaji}}" +
                " b:Media(id:\$i){id title{english romaji}}}",
            JSONObject().put("i", id))
        val a = data?.optJSONObject("a"); val b = data?.optJSONObject("b")
        if (cocok(a)) return a!!.optInt("id")
        if (cocok(b)) return b!!.optInt("id")
        // Id katalog sebagian judul bukan id MAL yang dikenal
        // AniList (terukur 2026-12-17: Frieren 52991 -> idMal
        // menjawab judul lain, Beerus 63367 sama): cadangan lama
        // memakai id judul lain itu, pintu cepat mencari episode
        // judul yang salah dan selalu kosong. Cari lewat judul
        // persis; hanya hasil yang judulnya cocok persis dipakai,
        // sisanya 0 (pintu dilewati, judul salah tidak pernah
        // diambil).
        if (judulTeks.isBlank()) return 0
        val cari = tanyaAniList(
            "query(\$s:String){Page(perPage:5){" +
                "media(search:\$s,type:ANIME){id idMal title{english romaji}}}}",
            JSONObject().put("s", judulTeks))
        val media = cari?.optJSONObject("Page")?.optJSONArray("media")
            ?: return 0
        val calonId = (0 until media.length())
            .map { media.getJSONObject(it) }.filter { cocok(it) }
        return (calonId.firstOrNull { it.optInt("idMal") == id }
            ?: calonId.firstOrNull())?.optInt("id") ?: 0
    }


    /**
     * Bukti selaras per episode untuk pintu cepat: timing cue VTT
     * Inggris calon dibandingkan cue VTT Indonesia katalog (timing
     * warisan sub asal). Selisih median kecil + sebaran kecil =
     * timeline calon sama dengan asal sub, geserSubMs = selisih itu.
     * Tanpa bukti ini calon pintu cepat selaras=false dan aplikasi
     * menunggu sumber utama 3-25 dtk walau calon bersih siap
     * 0,2-0,5 dtk (akar lambat memuat, pengguna 2026-12-17).
     * Gagal/tidak cocok = null, calon tetap cadangan tidak selaras.
     */
    private fun buktikanSelaras(id: Int, episode: Int,
                                subs: List<SubBerkas>,
                                headers: Map<String, String> = emptyMap()): Long? {
        // Trek Inggris dulu, Indonesia calon sebagai cadangan bukti.
        val en = subs.firstOrNull { it.lang == "en" }?.url
            ?: subs.firstOrNull { it.lang == "id" }?.url ?: return null
        // Format VTT bisa HH:MM:SS.mmm atau MM:SS.mmm; regex lama
        // hanya menerima yang pertama sehingga bukti pintu cepat
        // gagal diam-diam dan calonnya kalah dari sumber lain
        // (log emulator 2026-12-17: megaplay selalu kedua).
        fun cueMs(vtt: String): List<Long> =
            Regex("""(?:(\d+):)?(\d{2}):(\d{2})[.,](\d{3})\s*-->""")
                .findAll(vtt).map {
                    val (h, m, d, ms) = it.destructured
                    (((h.toLongOrNull() ?: 0L) * 60 + m.toLong()) * 60 +
                        d.toLong()) * 1000 + ms.toLong()
                }.toList()
        val klien = Katalog.http.newBuilder()
            .callTimeout(4, TimeUnit.SECONDS).build()
        fun ambil(url: String, hdr: Map<String, String> = emptyMap()): String? =
            runCatching {
                // CDN sub menolak tanpa header pintunya: pintu cepat
                // Referer megaplay, sumber kelima Referer+Origin
                // host player-nya (diteruskan pemanggil).
                val b = Request.Builder().url(url).header("User-Agent", UA)
                if (hdr.isEmpty()) b.header("Referer", Katalog.basisMegaplay + "/")
                else hdr.forEach { (k, v) -> b.header(k, v) }
                klien.newCall(b.build()).execute().use { r ->
                    if (r.isSuccessful) r.body?.string() else null }
            }.getOrNull()
        val tugasEn = java.util.concurrent.CompletableFuture.supplyAsync {
            ambil(en, headers) }
        val isiId = Katalog.isiSubIndonesia(id, episode)
            ?: ambil("https://animekit-3jw.pages.dev/sub/$id/$episode.vtt")
            ?: return null
        val isiEn = runCatching { tugasEn.get() }.getOrNull() ?: return null
        val cueId = cueMs(isiId); val cueEn = cueMs(isiEn)
        if (cueId.size < 20 || cueEn.size < 20) return null
        // Jumlah cue Inggris jauh lebih banyak = trek lain
        // (tanda/karaoke), bukan dialog sama.
        val rasio = cueEn.size.toDouble() / cueId.size
        if (rasio > 1.18) return null
        if (rasio < 0.85) {
            // Sub katalog bisa memuat cue bunyi tambahan
            // ([ponsel bergetar] dsb.) yang tidak ada di trek
            // Inggris dialog: Solo Leveling S2 ep1 ID 537 cue
            // lawan EN 331, rasio 0,62, timeline sama persis
            // tetapi calon Altare/pintu cepat ditolak selaras
            // dan tidak dikirim dini (macet 0:00 di HP pengguna
            // 2026-12-18). Buktikan dengan pencocokan urutan:
            // cue Inggris harus jadi himpunan bagian cue ID
            // dalam urutan yang sama, selisih <=800 ms.
            // Terukur Solo S2 ep1: cocok 296/331 (89%),
            // median 45 ms; digeser 4 dtk hanya 69% = gugur.
            var i = 0
            val selisih = mutableListOf<Long>()
            for (e in cueEn) {
                while (i < cueId.size && cueId[i] < e - 800) i++
                if (i < cueId.size &&
                    kotlin.math.abs(cueId[i] - e) <= 800) {
                    selisih += e - cueId[i]; i++
                }
            }
            if (selisih.size < 20 ||
                selisih.size.toDouble() / cueEn.size < 0.80)
                return null
            val urut = selisih.sorted()
            val median = urut[urut.size / 2]
            return if (kotlin.math.abs(median) <= 600) median
                else null
        }
        // Cue branding di awal VTT calon (nama situs 0-5 dtk)
        // menggeser pasangan indeks satu cue: coba geser indeks
        // -2..2, ambil pasangan tersebar paling rapat. Tanpa ini
        // timeline yang persis sama terbaca meleset satu dialog.
        var terbaik: Long? = null; var skorTerbaik = -1.0
        for (geserIndeks in -2..2) {
            val pasangan = cueId.indices.mapNotNull { i ->
                cueEn.getOrNull(i + geserIndeks)?.let { it - cueId[i] } }
            if (pasangan.size < 20) continue
            val urut = pasangan.sorted()
            val median = urut[urut.size / 2]
            if (kotlin.math.abs(median) > 600) continue
            val sebaran = pasangan.count {
                kotlin.math.abs(it - median) <= 800 }.toDouble() / pasangan.size
            if (sebaran >= 0.75 && sebaran > skorTerbaik) {
                skorTerbaik = sebaran; terbaik = median
            }
        }
        return terbaik
    }

    /**
     * Calon pintu cepat (megaplay + vidtube): HLS + VTT Inggris terpisah,
     * frame detik dialog bersih dan selarasan audio-sub katalog lolos
     * 3/3 judul uji 2026-12-16 (offset median 0,00 dtk, timeline sama
     * keluarga anikoto asal sub). Donghua hanya bersih bila katalog
     * menandainya bersihTambahan (Soul Land terbukti Mandarin menempel
     * walau VTT ada); anime Jepang bersih bila trek Inggris ada.
     * Kunci/IV dekripsi dari JS pemutar publiknya, bukan kunci akun;
     * kegagalan apa pun jatuh ke calon lain, bukan layar error.
     */
    private fun mentahPintuCepat(basis: String, penyedia: String,
                                 id: Int, episode: Int, judulTeks: String,
                                 donghua: Boolean, kecualiHost: Set<String>,
                                 bersihTambahan: List<String>,
                                 tolakPenyedia: List<String>): List<Calon> {
        // Encode/timeline kedua pintu identik (master path sama,
        // terbukti 2026-12-17): penolakan katalog untuk satu pintu
        // (timeline geser/sub menempel) berlaku untuk keduanya.
        if (penyedia in tolakPenyedia || "megaplay" in tolakPenyedia)
            return emptyList()
        val klien = Katalog.http.newBuilder().callTimeout(10, TimeUnit.SECONDS).build()
        fun teks(url: String, headers: Map<String, String>): String? = runCatching {
            val b = Request.Builder().url(url).header("User-Agent", UA)
            headers.forEach { (k, v) -> b.header(k, v) }
            klien.newCall(b.build()).execute().use { r ->
                if (r.isSuccessful) r.body?.string()
                else { Log.w("UjiPutar", "pintu-cepat http ${r.code} ${url.substringBefore('?')}")
                    null } }
        }.onFailure { Log.w("UjiPutar", "pintu-cepat galat ${it.javaClass.simpleName} " +
            url.substringBefore('?')) }.getOrNull()
        val anilistId = idAnilist(id, judulTeks, donghua)
        if (anilistId <= 0) return emptyList()
        val embedUrl = "$basis/stream/ani/$anilistId/$episode/sub"
        val embed = teks(embedUrl, mapOf("Referer" to "https://anikoto.cz/"))
            ?: return emptyList()
        val dataId = Regex("""data-id="(\d+)"""").find(embed)?.groupValues?.get(1)
            ?: return emptyList()
        val sumberTeks = teks("$basis/stream/getSources?id=$dataId",
            mapOf("Referer" to embedUrl, "X-Requested-With" to "XMLHttpRequest"))
            ?: return emptyList()
        val sumber = runCatching { JSONObject(sumberTeks) }.getOrNull()
            ?: return emptyList()
        val enc = sumber.optString("enc")
        if (enc.isBlank()) return emptyList()
        val url = runCatching {
            val kunci = "i?LMTAx0Q6,:}50U".toByteArray().copyOf(32)
            val iv = "W0;27ToaUpl_P%'c".toByteArray()
            val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(kunci, "AES"),
                IvParameterSpec(iv))
            val raw = Base64.decode(enc, Base64.URL_SAFE)
            JSONObject(String(cipher.doFinal(raw))).optString("file")
        }.getOrDefault("")
        if (!url.contains(".m3u8")) return emptyList()
        if (runCatching { java.net.URI(url).host }.getOrNull() in kecualiHost) {
            return emptyList()
        }
        val subs = mutableListOf<SubBerkas>()
        val arr = sumber.optJSONArray("tracks")
        if (arr != null) for (i in 0 until arr.length()) {
            val t = arr.optJSONObject(i) ?: continue
            val berkas = t.optString("file")
            if (berkas.isBlank() || !berkas.contains(".vtt")) continue
            val label = t.optString("label").lowercase()
            val lang = when {
                label.startsWith("english") -> "en"
                label.startsWith("indonesia") -> "id"
                else -> label.take(2)
            }
            subs += SubBerkas(lang, berkas)
        }
        val bersih = subs.any { it.lang == "en" } &&
            (!donghua || penyedia in bersihTambahan ||
                "megaplay" in bersihTambahan)
        val geser = if (bersih) buktikanSelaras(id, episode, subs) else null
        return listOf(Calon(url, "$basis/", "Sub", subs = subs, dub = false,
            headers = mapOf("Referer" to "$basis/"),
            penyedia = penyedia, server = "ani", bersih = bersih,
            geserSubMs = geser ?: 0L,
            cadangan = true, selaras = geser != null))
    }

    /**
     * Calon dari server penyiap gabungan langsung (pengguna
     * 2026-12-18: tanpa cache tautan): GET
     * {basis}/siapkan?id=&ep= per platform berurutan sesuai
     * daftar aturan Pages (Katalog.daftarPenyiap), timeout pendek
     * 2,5 dtk per platform supaya platform lambat tidak menunda
     * (tugas ini sendiri paralel, tidak menghalangi balapan HP).
     * Platform pertama yang memberi calon bersih dipakai, sisanya
     * tidak diketuk (hemat kuota gabungan). Gerbang HP sama
     * persis calon pintu cepat hidup di uraiCalonServer: calon
     * server tidak memintas tolakPenyedia,
     * donghua bersihTambahan, trek Inggris, maupun selaras
     * sub-audio. Semua gagal = kosong, HP cadangan penuh.
     */
    private fun mentahPenyiap(id: Int, episode: Int,
                              donghua: Boolean,
                              kecualiHost: Set<String>,
                              bersihTambahan: List<String>,
                              tolakPenyedia: List<String>,
                              onSiap: ((List<Calon>) -> Unit)? = null): List<Calon> {
        // HANYA SERVER (pengguna 2026-12-18): HP tidak ambil
        // langsung ke sumber mana pun. Semua platform penyiap
        // ditanya PARALEL, calon digabung beragam penyedia.
        val tugas = Katalog.daftarPenyiap.map { basis ->
            java.util.concurrent.CompletableFuture.supplyAsync {
                val teks = ambilJsonServer(
                    "$basis/siapkan?id=$id&ep=$episode", 25000)
                val hasil = if (teks == null) emptyList()
                else uraiCalonServer(teks, basis, id, episode,
                    donghua, kecualiHost, bersihTambahan,
                    tolakPenyedia)
                // Platform pertama yang siap langsung diputar:
                // menunggu platform lambat (flatMap get) menahan
                // frame pertama semua judul (2026-12-18).
                if (hasil.isNotEmpty()) runCatching { onSiap?.invoke(hasil) }
                hasil
            }
        }
        return tugas.flatMap {
            runCatching { it.get() }.getOrDefault(emptyList())
        }.distinctBy { it.url }
    }

    private fun ambilJsonServer(url: String, batasMs: Long): String? {
        val klien = Katalog.http.newBuilder()
            .callTimeout(batasMs, TimeUnit.MILLISECONDS).build()
        val t0 = System.currentTimeMillis() // DEBUG-WAKTU
        return runCatching {
            klien.newCall(Request.Builder().url(url)
                .header("User-Agent", UA).build()).execute().use { r ->
                // DEBUG-WAKTU: durasi /siapkan + cache/kerja server.
                DebugWaktu.siapkanTiba(System.currentTimeMillis() - t0,
                    r.header("X-Cache") ?: "", r.header("X-Ms") ?: "")
                if (r.isSuccessful) r.body?.string() else null }
        }.getOrNull()
    }

    /** Minta server penyiap menghangatkan episode ini (calon +
     *  playlist masuk cache server) selagi penonton di Detail.
     *  Lepas-tangan: gagal diam, pra-ambil HP tetap jalan. */
    fun hangatkanServer(id: Int, episode: Int) {
        // Segmen-cepat: SEMUA penyiap dihangatkan paralel, bukan
        // utama saja. Balapan putar bisa dimenangkan cadangan;
        // cadangan dingin = playlist+segmen ambil hulu lagi.
        for (basis in Katalog.daftarPenyiap) {
            lingkupBersama.launch(Dispatchers.IO) {
                runCatching {
                    Katalog.http.newBuilder()
                        .callTimeout(20, TimeUnit.SECONDS).build()
                        .newCall(Request.Builder()
                            .url("$basis/hangatkan?daftar=$id:$episode,$id:${episode + 1}")
                            .header("User-Agent", UA).build())
                        .execute().use { it.body?.string() }
                }
            }
        }
    }

    /**
     * Urai calon format server penyiap gabungan langsung.
     * Diperlakukan PERSIS calon pintu cepat:
     * penolakan katalog untuk satu pintu berlaku keduanya,
     * donghua hanya bersih bila bersihTambahan memuat
     * penyedia/megaplay, bersih hanya bila trek Inggris ada,
     * selaras hanya bila buktikanSelaras yang sama lolos,
     * header Referer dari berkas. Umur >6 jam diabaikan.
     * Nama/URL server tidak tampil ke UI.
     */
    private fun uraiCalonServer(teks: String, server: String,
                                id: Int, episode: Int,
                                donghua: Boolean,
                                kecualiHost: Set<String>,
                                bersihTambahan: List<String>,
                                tolakPenyedia: List<String>): List<Calon> {
        val berkas = runCatching { JSONObject(teks) }.getOrNull()
            ?: return emptyList()
        if (berkas.optInt("id") != id || berkas.optInt("ep") != episode)
            return emptyList()
        val dibuat = berkas.optLong("dibuat")
        val umur = System.currentTimeMillis() - dibuat
        if (dibuat <= 0 || umur > 6 * 3600_000L || umur < -600_000L)
            return emptyList()
        val arr = berkas.optJSONArray("calon") ?: return emptyList()
        // Penyedia yang boleh datang dari server penyiap: semua sumber
        // mandiri yang gerbang frame/selarasnya sama dengan jalur HP.
        // HANYA tautan segar langsung gudang (pengguna 2026-12-22
        // "Server siapkan tautan segar hanya itu", tanpa cadangan
        // proksi): hanya 7 sumber aman teruji. anikage (403 IP lain)
        // dan shikai (playlist XOR) TIDAK diputar lewat proksi;
        // tanpa calon aman lain = gagal jujur.
        val penyediaServer = setOf("vidtube", "megaplay",
            "strmcx", "kickass", "kickassanime", "rajadonghua",
            "cadangan", "anikoto", "icarus")
        val mentah = mutableListOf<Calon>()
        for (i in 0 until arr.length()) {
            val c = arr.optJSONObject(i) ?: continue
            val penyedia = c.optString("penyedia")
            if (penyedia !in penyediaServer || penyedia in tolakPenyedia)
                continue
            // Pintu-cepat satu gudang: tolak megaplay = tolak vidtube
            // dan anikoto (host/timeline sama).
            if (keluarga(penyedia) == "pintu-cepat" &&
                "megaplay" in tolakPenyedia) continue
            val url = c.optString("url")
            // anikage token dan strmcx /proxy/hls tidak berakhiran .m3u8;
            // rajadonghua MP4 progresif. Yang wajib: https.
            if (!url.startsWith("https://")) continue
            if (runCatching { java.net.URI(url).host }.getOrNull()
                    in kecualiHost) continue
            val referer = c.optString("referer")
                .takeIf { it.startsWith("https://") } ?: continue
            val subs = mutableListOf<SubBerkas>()
            val trek = c.optJSONArray("tracks")
            if (trek != null) for (j in 0 until trek.length()) {
                val t = trek.optJSONObject(j) ?: continue
                val berkasSub = t.optString("file")
                if (berkasSub.isBlank()) continue
                val label = t.optString("label").lowercase()
                val lang = when {
                    label.startsWith("english") || label == "en" -> "en"
                    label.startsWith("indonesia") || label == "id" -> "id"
                    else -> label.take(2)
                }
                subs += SubBerkas(lang, berkasSub)
            }
            // Bersih cermin gerbang server + jalur HP: donghua hanya
            // bersihTambahan (alias megaplay=vidtube, kickassanime=
            // kickass), cadangan soft-sub buktinya cadanganId katalog
            // di server; anime lain wajib trek dialog terpisah kecuali
            // penyedia yang treknya memang hanya bukti (kickass).
            val alias = when (penyedia) {
                "vidtube" -> "megaplay"
                "kickass" -> "kickassanime"
                else -> penyedia
            }
            val bersih = when {
                penyedia == "cadangan" -> true
                donghua -> penyedia in bersihTambahan ||
                    alias in bersihTambahan
                penyedia == "kickass" || penyedia == "kickassanime" -> true
                else -> c.optBoolean("dub") || subs.any { it.lang == "en" || it.lang == "id" }
            }
            if (!bersih) continue
            // Video LANGSUNG dari gudang sumber, tanpa proksi server.
            // Server hanya menyiapkan tautan segar ini saat detail
            // diklik; gagal putar = siapkan tautan baru (paksaSegar
            // di pemutar) lalu calon berikut, bukan /putar.
            val urlPutar = url
            val headers = mutableMapOf("Referer" to referer)
            // Header h server = JSON b64url (Origin dll per calon).
            c.optString("h").takeIf { it.isNotBlank() }?.let { hb ->
                runCatching {
                    val isi = String(Base64.decode(hb,
                        Base64.URL_SAFE or Base64.NO_WRAP))
                    val h = JSONObject(isi)
                    h.keys().forEach { k -> h.optString(k)
                        .takeIf { it.isNotBlank() }?.let { headers[k] = it } }
                }
            }
            c.optJSONObject("headers")?.let { h ->
                h.keys().forEach { k -> h.optString(k)
                    .takeIf { it.isNotBlank() }?.let { headers[k] = it } }
            }
            // KickAss segmen 403 tanpa Origin (uji 2026-12-22).
            if ((penyedia == "kickass" || penyedia == "kickassanime") &&
                "Origin" !in headers) {
                runCatching { java.net.URI(referer) }.getOrNull()?.let { u ->
                    headers["Origin"] = "${u.scheme}://${u.host}" }
            }
            // VTT Inggris kickass/shikai/strmcx/rajadonghua hanya bukti
            // selaras (cue branding/CC haram tampil); yang digambar
            // penonton sub Indonesia katalog.
            val subsPemutar = if (penyedia in setOf("kickass",
                    "kickassanime", "shikai", "strmcx", "rajadonghua"))
                emptyList() else subs
            val kualitas = c.optJSONArray("kualitas")?.let { a ->
                (0 until a.length()).map { a.optInt(it) }.filter { it > 0 }
            } ?: emptyList()
            mentah += Calon(urlPutar, referer,
                c.optInt("tinggi").takeIf { it > 0 }?.let { "${it}p" } ?: "Sub",
                tinggi = c.optInt("tinggi"), kualitas = kualitas,
                subs = subsPemutar, dub = c.optBoolean("dub"), headers = headers,
                penyedia = penyedia, server = server, bersih = true,
                cadangan = true, selaras = c.optBoolean("selaras"),
                geserSubMs = c.optLong("geserSubMs"),
                audioJpn = c.optBoolean("audioJpn"),
                kunciPlaylist = c.optString("kunciPlaylist"))
        }
        if (mentah.isEmpty()) return emptyList()
        // Selaras sudah dibuktikan server per calon; calon tanpa bukti
        // tetap cadangan ganti-jalur, tidak mendahului yang selaras.
        // Bukti ulang di HP hanya untuk server lama (semua calon
        // pintu-cepat tanpa field selaras sama sekali).
        val adaFieldSelaras = (0 until arr.length()).any {
            arr.optJSONObject(it)?.has("selaras") == true }
        if (adaFieldSelaras || mentah.any { it.selaras }) return mentah
        val geser = runCatching {
            java.util.concurrent.CompletableFuture.supplyAsync {
                buktikanSelaras(id, episode, mentah.first().subs,
                    mentah.first().headers) }
                .get(1500, TimeUnit.MILLISECONDS)
        }.getOrNull()
        return mentah.map { c ->
            c.copy(geserSubMs = geser ?: 0L, selaras = geser != null)
        }
    }

    /**
     * Calon sumber keempat (anikage, server koto/rai/kite SAJA): frame
     * donghua+anime bersih, sub VTT terpisah (Indonesia+Inggris), timing
     * cue vs audio ±0,3 dtk di pilot 2026-12-16. Server pam/kage/embed
     * lain haram (mesin lama/belum teruji). Timeline terhadap sub
     * katalog belum terukur per judul, jadi selaras=false: tidak boleh
     * menang atas calon selaras terbukti. Donghua hanya bersih bila
     * katalog menandainya bersihTambahan.
     */
    private fun mentahAnikage(id: Int, episode: Int, judulTeks: String,
                              donghua: Boolean, kecualiHost: Set<String>,
                              bersihTambahan: List<String>,
                              tolakPenyedia: List<String>): List<Calon> {
        if ("anikage" in tolakPenyedia) return emptyList()
        val basis = Katalog.basisAnikage
        val hdr = mapOf(
            "Accept" to "application/json", "Referer" to "$basis/",
            "Sec-Fetch-Dest" to "empty", "Sec-Fetch-Mode" to "cors",
            "Sec-Fetch-Site" to "same-origin",
            "sec-ch-ua" to "\"Chromium\";v=\"131\", \"Google Chrome\";v=\"131\"",
            "sec-ch-ua-mobile" to "?1", "sec-ch-ua-platform" to "\"Android\"")
        val anilistId = idAnilist(id, judulTeks, donghua)
        if (anilistId <= 0) return emptyList()
        val slugJson = ambilJson("$basis/api/media/anime/slugs?ids=$anilistId", hdr)
            ?: return emptyList()
        val slug = slugJson.optString(anilistId.toString())
        if (slug.isBlank()) return emptyList()
        for (prov in listOf("koto", "rai", "kite")) {
            val j = ambilJson(
                "$basis/api/media/anime/$slug/episodes/$episode/sources" +
                    "?provider=$prov&lang=sub&server=$prov", hdr) ?: continue
            val token = j.optJSONArray("sources")?.optJSONObject(0)
                ?.optString("url") ?: continue
            if (token.isBlank()) continue
            val url = if (token.startsWith("http")) token
                else "${Katalog.basisAnikageProxy}/stream/$token"
            if (runCatching { java.net.URI(url).host }.getOrNull() in kecualiHost) {
                continue
            }
            val subs = mutableListOf<SubBerkas>()
            val arr = j.optJSONArray("subtitles")
            if (arr != null) for (i in 0 until arr.length()) {
                val s = arr.optJSONObject(i) ?: continue
                val berkas = s.optString("file")
                if (berkas.isBlank()) continue
                val label = (s.optString("label").ifBlank { s.optString("lang") })
                    .lowercase()
                val lang = when {
                    label.startsWith("english") || label == "en" -> "en"
                    label.startsWith("indonesia") || label == "id" -> "id"
                    else -> label.take(2)
                }
                val subUrl = if (berkas.startsWith("http")) berkas
                    else "${Katalog.basisAnikageProxy}/stream/$berkas"
                subs += SubBerkas(lang, subUrl)
            }
            val bersih = subs.any { it.lang == "en" || it.lang == "id" } &&
                (!donghua || "anikage" in bersihTambahan)
            val geser = if (bersih) buktikanSelaras(id, episode, subs) else null
            return listOf(Calon(url, "$basis/", "Sub", subs = subs, dub = false,
                headers = mapOf("Referer" to "$basis/"),
                penyedia = "anikage", server = prov, bersih = bersih,
                geserSubMs = geser ?: 0L,
                cadangan = true, selaras = geser != null))
        }
        return emptyList()
    }


    // Slug judul di sumber kelima, dicocokkan sekali per judul.
    private val cacheKickass = mutableMapOf<Int, String>()
    // Slug episode juga di-cache: putar ulang/cari ulang tidak
    // mengetuk API sumber kelima berulang (rawan dibatasi 429).
    private val cacheKickassEp = mutableMapOf<String, String>()

    /**
     * Calon sumber mandiri kelima (KickAssAnime, CDN krussdomi beda
     * dari megaplay/anikoto/anikage/anipm): frame 3 titik 6/6 bersih
     * Frieren+Black Clover/One Piece, HLS 1080/720/360, VTT terpisah,
     * offset sub Frieren 0,00 dtk (uji 2026-12-17). Anime Jepang
     * saja (donghua kosong di sana, tidak pernah dicoba untuk
     * donghua). Pola: fsearch judul katalog -> slug cocok persis
     * judul (salah musim = tidak ada calon, tidak ditebak) ->
     * episodes lang=ja-JP -> servers -> props player (manifest+VTT).
     * Master/segmen/VTT wajib Referer+Origin host player. Audio
     * rendition banyak bahasa: pemutar wajib memilih jpn eksplisit
     * (audioJpn). Cue branding situs di VTT Inggrisnya haram tampil:
     * VTT itu hanya bukti selaras di sini, yang digambar penonton
     * sub Indonesia katalog. Selaras hanya bila timing VTT Inggris
     * cocok sub katalog (buktikanSelaras); selain itu selaras=false
     * dan tidak mendahului calon terbukti. Alamat dari aturan Pages
     * kunci "kickass".
     */
    private fun mentahKickass(id: Int, episode: Int, judulTeks: String,
                              donghua: Boolean, kecualiHost: Set<String>,
                              bersihTambahan: List<String>,
                              tolakPenyedia: List<String>): List<Calon> {
        if (donghua || "kickass" in tolakPenyedia || judulTeks.isBlank()) {
            return emptyList()
        }
        val basis = Katalog.basisKickass
        val klien = Katalog.http.newBuilder().callTimeout(8, TimeUnit.SECONDS).build()
        fun teks(url: String, headers: Map<String, String>): String? = runCatching {
            val b = Request.Builder().url(url).header("User-Agent", UA)
            headers.forEach { (k, v) -> b.header(k, v) }
            klien.newCall(b.build()).execute().use { r ->
                if (r.isSuccessful) r.body?.string()
                else { Log.w("UjiPutar", "kickass http ${r.code} " +
                    url.substringBefore('?')); null } }
        }.onFailure { Log.w("UjiPutar", "kickass galat " +
            "${it.javaClass.simpleName} " + url.substringBefore('?')) }
            .getOrNull()
        fun json(url: String): JSONObject? =
            teks(url, mapOf("Referer" to "$basis/"))
                ?.let { runCatching { JSONObject(it) }.getOrNull() }
        fun norm(s: String) = s.lowercase().replace(Regex("[^a-z0-9]"), "")
        var slug = synchronized(cacheKickass) { cacheKickass[id] } ?: ""
        if (slug.isBlank()) {
            val kueri = listOf(judulTeks,
                judulTeks.substringBefore(":").trim(),
                judulTeks.substringBefore(" Season").trim())
                .filter { it.isNotBlank() }.distinct()
            for (q in kueri) {
                val badan = JSONObject().put("query", q).put("page", 1).toString()
                    .toRequestBody("application/json".toMediaType())
                val hasil = runCatching {
                    klien.newCall(Request.Builder().url("$basis/api/fsearch")
                        .header("User-Agent", UA).header("Referer", "$basis/")
                        .post(badan).build()).execute().use { r ->
                            if (r.isSuccessful) JSONObject(r.body?.string() ?: "")
                            else { Log.w("UjiPutar", "kickass fsearch http ${r.code}")
                                null } }
                }.getOrNull()?.optJSONArray("result") ?: continue
                for (i in 0 until hasil.length()) {
                    val o = hasil.optJSONObject(i) ?: continue
                    val cocok = norm(o.optString("title_en")) == norm(judulTeks) ||
                        norm(o.optString("title")) == norm(judulTeks)
                    if (!cocok) continue
                    // Wajib ada trek sub Jepang; entri tanpa locale
                    // ja-JP (spin-off/mini) bukan judul ini.
                    val locales = o.optJSONArray("locales")
                    val adaJa = locales != null && (0 until locales.length())
                        .any { locales.optString(it) == "ja-JP" }
                    if (!adaJa) continue
                    slug = o.optString("slug"); break
                }
                if (slug.isNotBlank()) break
            }
            if (slug.isBlank()) {
                Log.w("UjiPutar", "kickass slug tidak cocok id=$id judul=$judulTeks")
                return emptyList()
            }
            synchronized(cacheKickass) { cacheKickass[id] = slug }
        }
        var slugEp = synchronized(cacheKickassEp) {
            cacheKickassEp["$id/$episode"] } ?: ""
        if (slugEp.isBlank()) {
            val eps = json("$basis/api/show/$slug/episodes?ep=$episode&lang=ja-JP")
                ?.optJSONArray("result") ?: return emptyList()
            for (i in 0 until eps.length()) {
                val e = eps.optJSONObject(i) ?: continue
                if (e.optDouble("episode_number", -1.0) == episode.toDouble()) {
                    slugEp = e.optString("slug"); break
                }
            }
            if (slugEp.isBlank()) return emptyList()
            synchronized(cacheKickassEp) {
                cacheKickassEp["$id/$episode"] = slugEp }
        }
        val servers = json("$basis/api/show/$slug/episode/ep-$episode-$slugEp")
            ?.optJSONArray("servers") ?: return emptyList()
        var cadanganCalon: Calon? = null
        for (i in 0 until servers.length()) {
            val srv = servers.optJSONObject(i) ?: continue
            val srcMentah = srv.optString("src")
            if (srcMentah.isBlank()) continue
            val src = when {
                srcMentah.startsWith("http") -> srcMentah
                srcMentah.startsWith("//") -> "https:$srcMentah"
                else -> basis + "/" + srcMentah.trimStart('/')
            }
            // Props player HTML-escaped (&quot;): buka dulu, kalau
            // tidak regex tuple sub tidak pernah ketemu dan yang
            // tertangkap hanya preview-*.vtt (terbukti simulasi E2B).
            val html = teks(src, mapOf("Referer" to "$basis/"))
                ?.replace("&quot;", "\"")?.replace("&#34;", "\"")
                ?.replace("&amp;", "&") ?: continue
            val manifestMentah = Regex("""(?:https?:)?//[^\s"'<>]+master\.m3u8""")
                .find(html)?.value ?: continue
            val url = if (manifestMentah.startsWith("//")) "https:$manifestMentah"
                else manifestMentah
            if (runCatching { java.net.URI(url).host }.getOrNull() in kecualiHost) {
                continue
            }
            // Origin diturunkan dari host player, jangan hardcode:
            // host player bisa pindah mengikuti domain sumber.
            val origin = runCatching {
                val u = java.net.URI(src); "${u.scheme}://${u.host}"
            }.getOrDefault("https://krussdomi.com")
            val headers = mapOf("Referer" to "$origin/", "Origin" to origin)
            // Sub tuple Astro [0, nilai]; format server lain bisa
            // beda (CatStream tanpa daftar tuple), cadangan regex
            // .vtt polos tanpa preview-*.vtt (trek pratinjau kosong).
            val subs = Regex(
                """"language":\[0,"([a-zA-Z-]+)"\],"name":\[0,"[^"]*"\],"src":\[0,"([^"]+\.vtt)\"""")
                .findAll(html).map {
                    SubBerkas(it.groupValues[1].lowercase().take(2),
                        it.groupValues[2])
                }.distinctBy { it.url }.toList()
                .ifEmpty {
                    Regex("""https?://[^\s"'<>]+\.vtt""").findAll(html)
                        .map { it.value }
                        .filter { "/preview-" !in it }
                        .map { SubBerkas("", it) }
                        .distinctBy { it.url }.toList()
                }
            // Bersih dari frame pilot 2 judul x 2 server (soft-sub
            // player lang=ja-JP); tanpa VTT Inggris terukur calon
            // tetap selaras=false, hanya cadangan ganti-jalur.
            val geser = if (subs.any { it.lang == "en" })
                buktikanSelaras(id, episode, subs, headers) else null
            val calon = Calon(url, "$origin/", "Sub",
                // VTT Inggris tidak diteruskan ke pemutar: cue
                // branding situsnya haram tampil, sub Indonesia
                // katalog yang digambar.
                subs = emptyList(), dub = false, headers = headers,
                penyedia = "kickass", server = srv.optString("name"),
                bersih = true, geserSubMs = geser ?: 0L,
                cadangan = true, selaras = geser != null, audioJpn = true)
            // Server pertama yang daftar subnya lengkap menang;
            // yang manifest saja disimpan cadangan sambil server
            // berikut dicoba (nama server berputar, jangan kunci).
            if (subs.isNotEmpty()) return listOf(calon)
            if (cadanganCalon == null) cadanganCalon = calon
        }
        return listOfNotNull(cadanganCalon)
    }

    /**
     * Calon sumber cadangan, channel soft-sub SAJA.
     * Channel hard-sub sumber ini sub Inggrisnya menempel + watermark
     * (terbukti frame 2026-12-15) dan situs justru mendahulukannya,
     * jadi tidak pernah diminta. Soft bersih terbukti frame detik dialog
     * (One Piece, FMA, Link Click + donghua gerbang katalog).
     * Manifest/segmen/sub wajib trio header Sec-Fetch same-site; tanpa itu
     * server menjawab umpan copy-notice 200 yang ditolak validasi().
     */
    private fun mentahCadangan(id: Int, episode: Int, cadanganId: Int,
                               cadanganRute: String,
                               kecualiHost: Set<String>,
                               tolakPenyedia: List<String> = emptyList(),
                               cadanganEpisode: List<Int> = emptyList()): List<Calon> {
        // Cadangan hanya episode yang disiapkan katalog (mis. timing
        // episode lain meleset dari sub Indonesia): di luar daftar,
        // tanpa calon cadangan sama sekali. Kosong = semua episode.
        if (cadanganEpisode.isNotEmpty() && episode !in cadanganEpisode) {
            return emptyList()
        }
        val basis = Katalog.basisCadangan
        val hdrSitus = mapOf("Referer" to "$basis/", "Origin" to basis)
        // Gerbang frame: cadangan hanya untuk judul yang ID-nya disiapkan
        // katalog Pages sesudah lolos frame detik dialog. Judul lain tidak
        // dicoba, supaya stream belum terbukti bersih tidak pernah tampil.
        val rute = cadanganRute.ifBlank {
            if (cadanganId > 0) "settlar/$cadanganId" else ""
        }
        if (rute.isBlank()) return emptyList()
        val boot = ambilJson(
            "$basis/api/anime/playback-bootstrap/$rute?ep=$episode&lang=sub&routes=e4",
            hdrSitus) ?: return emptyList()
        // Bendera paket episode: soft-sub wajib ada; hard-sub saja = gugur.
        val paket = boot.optJSONObject("anipmPackages")
            ?.optJSONObject("episodes")?.optJSONObject(episode.toString())
            ?: boot.optJSONObject("packages")
                ?.optJSONObject("episodes")?.optJSONObject(episode.toString())
        if (paket != null && paket.has("sub") && !paket.optBoolean("sub")) {
            return emptyList()
        }
        val selection = boot.optString("settlarSelection")
        if (selection.isBlank()) return emptyList()
        val sesi = ambilJson(
            "$basis/api/anime/settlar/session?selection=" +
                URLEncoder.encode(selection, "UTF-8") +
                "&provider=anipm&ep=$episode&channel=sub&telemetry=0",
            hdrSitus) ?: return emptyList()
        val embedUrl = sesi.optString("embedUrl")
        val token = runCatching {
            val q = embedUrl.substringAfter('?', "")
            q.split('&').firstOrNull { it.startsWith("t=") }
                ?.substringAfter('=')?.let { java.net.URLDecoder.decode(it, "UTF-8") }
        }.getOrNull()
        if (embedUrl.isBlank() || token.isNullOrBlank()) return emptyList()
        val embedAsal = runCatching {
            val u = java.net.URI(embedUrl); "${u.scheme}://${u.host}"
        }.getOrDefault("https://embed.settlar.io")
        val embed = ambilJson(
            "$embedAsal/api/embed/session?t=" + URLEncoder.encode(token, "UTF-8"),
            mapOf("Referer" to embedUrl, "Origin" to basis)) ?: return emptyList()
        val url = embed.optString("source")
        if (!url.contains(".m3u8")) return emptyList()
        if (runCatching { java.net.URI(url).host }.getOrNull() in kecualiHost) {
            return emptyList()
        }
        val subs = mutableListOf<SubBerkas>()
        val arrSub = embed.optJSONArray("subtitles") ?: embed.optJSONArray("tracks")
        if (arrSub != null) for (i in 0 until arrSub.length()) {
            val s = arrSub.optJSONObject(i) ?: continue
            val u = s.optString("url").ifBlank { s.optString("src") }
                .ifBlank { s.optString("file") }
            if (u.isBlank()) continue
            val kode = s.optString("srclang").ifBlank { s.optString("lang") }
                .lowercase()
            val lang = when {
                kode.startsWith("eng") || kode == "en" -> "en"
                kode.startsWith("ind") || kode == "id" -> "id"
                kode.startsWith("chi") || kode == "zh" -> "zh"
                else -> kode
            }
            subs += SubBerkas(lang, u)
        }
        val headers = mutableMapOf(
            "User-Agent" to UA_CADANGAN,
            "Referer" to embedUrl,
            "Origin" to embedAsal,
            "Sec-Fetch-Dest" to "empty",
            "Sec-Fetch-Mode" to "cors",
            "Sec-Fetch-Site" to "same-site",
        )
        embed.optString("keyProof").takeIf { it.isNotBlank() }
            ?.let { headers["X-Settlar-Key-Proof"] = it }
        return listOf(Calon(url, embedUrl, "Sub", subs = subs, dub = false,
            headers = headers, penyedia = "cadangan", server = "soft",
            bersih = "cadangan" !in tolakPenyedia, cadangan = true,
            selaras = false))
    }

    private fun ambilTeksHeader(url: String, headers: Map<String, String>): String? =
        runCatching {
            val b = Request.Builder().url(url).header("User-Agent", UA)
            headers.forEach { (k, v) -> b.header(k, v) }
            Katalog.http.newBuilder().callTimeout(8, TimeUnit.SECONDS).build()
                .newCall(b.build()).execute().use { r ->
                    if (r.isSuccessful) r.body?.string() else null }
        }.getOrNull()

    /**
     * Pintu stream cepat (sumber ketiga, pilot lolos frame 2026-12-16:
     * Black Clover, Naruto Shippuden, donghua Immortal King S2 bersih
     * sub terpisah, selarasan audio LOLOS, maks 1080p pilihan nyata).
     * Pola: stream/ani/<idAniList>/<ep>/sub (wajib Referer situs
     * pemutar, tanpa itu Error 410) -> data-id -> getSources -> field
     * enc terenkripsi AES-256-CBC kunci statis JS pemutar publiknya ->
     * master HLS + trek VTT terpisah. Master/segmen/VTT wajib Referer
     * basis pintu ini. Bersih hanya bila gerbang katalog per judul
     * ("megaplay" di bersihTambahan) atau berkasnya sama persis dengan
     * calon anikoto bersih (diangkat di calon()); encode donghua lain
     * bisa sub Mandarin menempel (Soul Land gugur pilot).
     */

    /**
     * Calon sumber mandiri keenam (shikai server Karl - 2 =
     * MegaCloud/FlixCloud, CDN segmen fernbucket, beda gudang dari
     * tsukuyomi/anipm/megaplay/vidtube/anikage/kickass): frame 3
     * titik 12/12 bersih Frieren, Black Clover, One Piece, dan
     * donghua Link Click (awal/dialog/akhir, tanpa kredit situs,
     * watermark, promo, atau sub menempel) 2026-12-17. HLS nyata
     * 1080p + 480p, audio native/English terpisah, VTT Inggris
     * dialog terpisah. Playlist master/varian/audio dikirim base64
     * ter-XOR playlistKey dari API; segmen AES-128 standar yang
     * dibuka pemutar sesudah playlist dibuka lapisan DataSource
     * (Sumber.pabrikPlaylist). Hanya server Karl - 2 yang dipakai:
     * Karl - 3 hard-sub menempel haram, Koto = megaplay gudang
     * sama, server lain belum lolos frame. Donghua hanya bersih
     * bila katalog menandainya bersihTambahan "shikai" (Link Click
     * frame bersih tetapi timeline-nya geser -32 dtk dari sub
     * katalog, jadi tidak boleh menang tanpa bukti selaras).
     * Selaras hanya bila timing VTT Inggris dialog cocok sub
     * katalog (buktikanSelaras; trek Signs/Songs, Episode Name,
     * dan Dubtitle AI tidak pernah dipakai bukti). Alamat API dari
     * aturan Pages kunci "shikai".
     */
    private fun mentahShikai(id: Int, episode: Int, judulTeks: String,
                             donghua: Boolean, kecualiHost: Set<String>,
                             bersihTambahan: List<String>,
                             tolakPenyedia: List<String>): List<Calon> {
        if ("shikai" in tolakPenyedia) return emptyList()
        val anilistId = idAnilist(id, judulTeks, donghua)
        if (anilistId <= 0) return emptyList()
        val basis = Katalog.basisShikai
        val urlApi = "$basis/api/stream/direct?animeId=$anilistId" +
            "&episode=$episode&provider=" +
            URLEncoder.encode("Karl - 2", "UTF-8").replace("+", "%20") + "&audio=sub"
        val j = ambilJson(urlApi, mapOf("Referer" to "https://www.shikai.biz/"))
            ?: return emptyList()
        if (!j.optBoolean("success")) return emptyList()
        val url = j.optString("streamUrl")
        val kunci = j.optString("playlistKey")
        if (!url.contains(".m3u8") || kunci.isBlank()) return emptyList()
        if (runCatching { java.net.URI(url).host }.getOrNull() in kecualiHost) {
            return emptyList()
        }
        val subs = mutableListOf<SubBerkas>()
        val arr = j.optJSONArray("subtitles")
        // Trek dialog Inggris: labelnya berputar antar judul
        // ("Full Subtitles", "English Full Dialogue",
        // "English (United States)", "Track 3 (ENG)") — mengunci
        // satu label mematikan calon bersih+selaras terbukti frame
        // (Hitori ep1/ep2, gerbang 2026-12-17). Signs/Songs,
        // Episode Name, dan Dubtitle AI tetap haram (gerbang trek);
        // bukti selaras cue tetap penentu menang.
        var trekTerbaik: Pair<Int, String>? = null
        if (arr != null) for (i in 0 until arr.length()) {
            val s = arr.optJSONObject(i) ?: continue
            if (s.optString("language") != "en") continue
            val label = s.optString("label")
            val l = label.lowercase()
            if ("sign" in l || "song" in l || "episode name" in l ||
                "dubtitle" in l) continue
            var berkas = s.optString("url")
            if (berkas.isBlank()) continue
            if (berkas.startsWith("/")) berkas = basis + berkas
            val skor = when {
                "full subtitles" in l || "full dialogue" in l -> 0
                "english" in l -> 1
                else -> 2
            }
            if (trekTerbaik == null || skor < trekTerbaik.first)
                trekTerbaik = skor to berkas
        }
        trekTerbaik?.let { subs += SubBerkas("en", it.second) }
        val bersih = subs.isNotEmpty() &&
            (!donghua || "shikai" in bersihTambahan)
        val headers = mapOf("Referer" to "https://flixcloud.cc/")
        val geser = if (bersih) buktikanSelaras(id, episode, subs,
            mapOf("Referer" to "https://www.shikai.biz/")) else null
        return listOf(Calon(url, "https://flixcloud.cc/", "Sub",
            // VTT Inggris hanya bukti selaras; yang digambar
            // penonton sub Indonesia katalog.
            subs = emptyList(), dub = false, headers = headers,
            penyedia = "shikai", server = "Karl - 2",
            bersih = bersih, geserSubMs = geser ?: 0L,
            cadangan = true, selaras = geser != null,
            // Donghua audio native Mandarin: preferensi jpn bisa
            // memilih rendition English sebagai dub tanpa sadar.
            audioJpn = !donghua, kunciPlaylist = kunci))
    }


    /**
     * Calon sumber mandiri ketujuh (STRM.CX lewat proxy bertanda
     * tangan NekoWatch; host segmen *.top berputar, beda gudang
     * dari tsukuyomi/anipm/megaplay/vidtube/anikage/kickass/
     * shikai): frame 3 titik 12/12 bersih Frieren, Black Clover,
     * One Piece, dan donghua Link Click (awal/dialog/akhir, tanpa kredit situs,
     * watermark, promo, atau sub menempel) 2026-12-17. HLS nyata
     * 1080p + 480p (One Piece 1080p + 720p), audio Jepang
     * rendition terpisah (banyak bahasa: pemutar memilih Jepang
     * eksplisit lewat audioJpn), VTT Inggris dialog terpisah.
     * Hanya provider strm-cx yang dipakai: provider NekoWatch
     * lain gudang lama (flixcloud/megaplay/anipm) atau hardsub.
     * Donghua hanya bersih bila katalog menandainya
     * bersihTambahan "strmcx" (Link Click frame bersih, selaras
     * per judul tetap wajib dibuktikan).
     * Selaras hanya bila timing VTT Inggris dialog cocok sub
     * katalog (buktikanSelaras). Alamat proxy dari aturan Pages
     * kunci "nekowatch". Playlist/segmen/sub wajib header
     * Referer+Origin+X-Requested-With proxy-nya.
     */
    private fun mentahStrmcx(id: Int, episode: Int, judulTeks: String,
                             donghua: Boolean, kecualiHost: Set<String>,
                             bersihTambahan: List<String>,
                             tolakPenyedia: List<String>): List<Calon> {
        if ("strmcx" in tolakPenyedia) return emptyList()
        val anilistId = idAnilist(id, judulTeks, donghua)
        if (anilistId <= 0) return emptyList()
        val basis = Katalog.basisNekowatch
        if (runCatching { java.net.URI(basis).host }.getOrNull() in kecualiHost) {
            return emptyList()
        }
        val headers = mapOf(
            "Referer" to "$basis/watch/$anilistId",
            "Origin" to basis,
            "X-Requested-With" to "NekoWatch",
            "X-Neko-Provider-Purpose" to "playback")
        val j = ambilJson(
            "$basis/api/anime/watch/strm-cx/$anilistId/sub/strm-cx-$episode",
            headers) ?: return emptyList()
        if (!j.optBoolean("ok")) return emptyList()
        val streams = j.optJSONArray("streams") ?: return emptyList()
        var url = ""
        for (i in 0 until streams.length()) {
            val s = streams.optJSONObject(i) ?: continue
            val u = s.optString("url")
            if (u.contains("/proxy/hls")) { url = u; break }
        }
        if (url.isBlank()) return emptyList()
        if (url.startsWith("/")) url = basis + url
        val subs = mutableListOf<SubBerkas>()
        val arr = j.optJSONArray("subtitles")
        if (arr != null) for (i in 0 until arr.length()) {
            val s = arr.optJSONObject(i) ?: continue
            if (s.optString("lang") != "en") continue
            var berkas = s.optString("url")
            if (berkas.isBlank()) continue
            if (berkas.startsWith("/")) berkas = basis + berkas
            subs += SubBerkas("en", berkas)
            break
        }
        val bersih = subs.isNotEmpty() &&
            (!donghua || "strmcx" in bersihTambahan)
        val geser = if (bersih) buktikanSelaras(id, episode, subs, headers)
            else null
        return listOf(Calon(url, "$basis/", "Sub",
            // VTT Inggris hanya bukti selaras; yang digambar
            // penonton sub Indonesia katalog.
            subs = emptyList(), dub = false, headers = headers,
            penyedia = "strmcx", server = "STRM.CX",
            bersih = bersih, geserSubMs = geser ?: 0L,
            cadangan = true, selaras = geser != null, audioJpn = true))
    }


    /**
     * Calon sumber donghua mandiri kedelapan (rajadonghua): API JSON
     * publik tanpa login, MP4 progresif faststart Range 206 di
     * gudang sendiri (host media-nya beda dari semua sumber lama),
     * kualitas nyata 1080/720/480/360 per berkas, sub Indonesia SRT
     * terpisah. Frame 3 titik bersih terbukti 2026-12-17 di Link
     * Click E1, Immortal King S2/S3/S4 E1, King's Avatar E1; offset
     * median SRT terhadap sub katalog -0,10..+0,19 dtk.
     * Hanya donghua yang katalog tandai bersihTambahan
     * "rajadonghua" (gerbang frame per judul) dan hanya episode
     * is_free: episode VIP menjawab 403 dan tidak pernah
     * ditampilkan ke penonton. Selaras hanya bila timing SRT
     * Indonesia calon cocok sub katalog (buktikanSelaras); yang
     * digambar penonton tetap sub Indonesia katalog.
     * Alamat dari aturan Pages kunci "rajadonghua".
     */
    private fun mentahRajadonghua(id: Int, episode: Int, judulTeks: String,
                                  donghua: Boolean, kecualiHost: Set<String>,
                                  bersihTambahan: List<String>,
                                  tolakPenyedia: List<String>): List<Calon> {
        if (!donghua || "rajadonghua" in tolakPenyedia ||
            "rajadonghua" !in bersihTambahan) return emptyList()
        val basis = Katalog.basisRajadonghua
        if (runCatching { java.net.URI(basis).host }.getOrNull() in kecualiHost) {
            return emptyList()
        }
        // API-nya lambat (terukur 3-17 dtk dari mesin uji): batas
        // per permintaan longgar, tugasnya paralel dan tidak menahan
        // calon bersih sumber lain yang sudah siap.
        val klien = Katalog.http.newBuilder()
            .callTimeout(12, TimeUnit.SECONDS).build()
        fun json(url: String): JSONObject? = runCatching {
            klien.newCall(Request.Builder().url(url)
                .header("User-Agent", UA)
                .header("Accept", "application/json").build())
                .execute().use { r ->
                    if (r.isSuccessful) JSONObject(r.body?.string() ?: "")
                    else null }
        }.getOrNull()
        // Slug dari judul katalog: musim dari akhir judul, slug
        // musim lain tidak boleh tertukar (Link Click S1 vs S2).
        val musim = Regex("""(?i)season\s*(\d+)""").find(judulTeks)
            ?.groupValues?.get(1)?.toIntOrNull() ?: 1
        val dasarJudul = judulTeks.replace(
            Regex("""(?i)\s*season\s*\d+\s*$"""), "").trim()
        val slugDasar = dasarJudul.lowercase()
            .replace(Regex("[^a-z0-9]+"), "-").trim('-')
        if (slugDasar.isBlank()) return emptyList()
        val cari = json("$basis/api/v1/search?q=" +
            URLEncoder.encode(dasarJudul, "UTF-8")) ?: return emptyList()
        val hasil = cari.optJSONArray("data") ?: return emptyList()
        var slug = ""
        for (i in 0 until hasil.length()) {
            val calonSlug = hasil.optJSONObject(i)?.optString("slug") ?: continue
            val bersihSlug = calonSlug.removePrefix("bilibili-")
                .removePrefix("wetv-").removePrefix("iqiyi-")
            val ekor = Regex("""(?:-s(\d+)|-(\d+))$""").find(bersihSlug)
            val musimSlug = ekor?.let {
                (it.groupValues[1].ifBlank { it.groupValues[2] })
                    .toIntOrNull() } ?: 1
            val dasarSlug = if (ekor == null) bersihSlug
                else bersihSlug.removeSuffix(ekor.value)
            if (musimSlug == musim &&
                (dasarSlug == slugDasar || dasarSlug.endsWith("-$slugDasar"))) {
                slug = calonSlug; break
            }
        }
        if (slug.isBlank()) return emptyList()
        val eps = json("$basis/api/v1/donghua/$slug/episodes?limit=200&page=1")
            ?.optJSONArray("data") ?: return emptyList()
        var uuid = ""
        for (i in 0 until eps.length()) {
            val e = eps.optJSONObject(i) ?: continue
            if (e.optInt("episode_number") == episode) {
                // Hanya episode gratis; VIP tidak pernah dicoba.
                if (e.optBoolean("is_free")) uuid = e.optString("id")
                break
            }
        }
        if (uuid.isBlank()) return emptyList()
        val stream = json("$basis/api/v1/episode/$uuid/stream")
            ?.optJSONObject("data") ?: return emptyList()
        val subs = mutableListOf<SubBerkas>()
        val arrSub = stream.optJSONArray("subtitles")
        if (arrSub != null) for (i in 0 until arrSub.length()) {
            val sub = arrSub.optJSONObject(i) ?: continue
            if (sub.optString("lang") != "id") continue
            var berkas = sub.optString("url")
            if (berkas.isBlank()) continue
            if (berkas.startsWith("/")) berkas = basis + berkas
            subs += SubBerkas("id", berkas)
            break
        }
        if (subs.isEmpty()) return emptyList()
        val geser = buktikanSelaras(id, episode, subs,
            mapOf("Referer" to "$basis/"))
        // Satu calon per kualitas nyata (berkas MP4 terpisah):
        // memilih ember di panel pindah ke berkas kualitas itu.
        // Urutan 720 dulu supaya calon pertama tidak berat di 4G.
        val kualitas = stream.optJSONArray("qualities") ?: return emptyList()
        val daftar = mutableListOf<Pair<Int, String>>()
        for (i in 0 until kualitas.length()) {
            val q = kualitas.optJSONObject(i) ?: continue
            val tinggi = q.optInt("height")
            var url = q.optString("url")
            if (tinggi !in 1..1080 || url.isBlank()) continue
            if (url.startsWith("/")) url = basis + url
            if (!url.contains(".mp4")) continue
            daftar += tinggi to url
        }
        return daftar.distinctBy { it.first }
            .sortedBy { if (it.first == 720) 0 else it.first }
            .map { (tinggi, url) ->
                Calon(url, "$basis/", "${tinggi}p", tinggi = tinggi,
                    kualitas = listOf(tinggi),
                    // SRT Indonesia hanya bukti selaras; yang
                    // digambar penonton sub Indonesia katalog.
                    subs = emptyList(), dub = false,
                    headers = mapOf("Referer" to "$basis/"),
                    penyedia = "rajadonghua", server = "RajaDonghua",
                    bersih = true, geserSubMs = geser ?: 0L,
                    cadangan = true, selaras = geser != null)
            }
    }

    /**
     * Buka playlist ter-XOR sumber keenam: isi base64 di-XOR kunci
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
                       kunciB64: String): DataSource.Factory =
        if (kunciB64.isBlank()) upstream
        else DataSource.Factory {
            PlaylistXorDataSource(upstream.createDataSource(), kunciB64)
        }

    @OptIn(UnstableApi::class)
    private class PlaylistXorDataSource(
        private val hulu: DataSource,
        private val kunciB64: String,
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
            if (!jalur.endsWith(".m3u8")) {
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
                                dataSpec.uri.toString(), rel) + "\""
                        }
                    else -> gabung(dataSpec.uri.toString(), t)
                }
            }
            isi = absolut.toByteArray(Charsets.UTF_8)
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
    private fun validasi(c: Calon, batasDetik: Long = 8): Calon? = runCatching {
        val t0 = System.currentTimeMillis()
        val klien = Katalog.http.newBuilder().callTimeout(batasDetik, TimeUnit.SECONDS).build()
        fun teks(url: String): String? = klien.newCall(permintaan(c, url)).execute().use { r ->
            if (r.isSuccessful) r.body?.string()?.let {
                bukaPlaylist(it, c.kunciPlaylist) } else null }
        // Calon berkas MP4 langsung (sub menempel): validasi Range awal,
        // bukan playlist. Tinggi/label dari metadata sumber dipertahankan.
        if (c.subMenempel || c.url.contains(".mp4") ||
            c.url.contains("pixeldrain.com/api/file/") ||
            c.url.contains("googlevideo.com/videoplayback")) {
            val okMp4 = klien.newCall(permintaan(c, c.url, range = true))
                .execute().use { r -> r.isSuccessful && (r.body?.bytes()?.size ?: 0) > 0 }
            if (!okMp4) return null
            return c.copy(cepatMs = System.currentTimeMillis() - t0)
        }
        val master = teks(c.url)?.takeIf { it.contains("#EXTM3U") && !it.contains("copy-notice") } ?: return null
        // Semua varian nyata master (maks 1080p) untuk panel kualitas;
        // varian di atas 1080p tidak ditampilkan dan tidak dipilih.
        val kualitas = kualitasDariMaster(master)
        val tinggi = kualitas.maxOrNull() ?: 0
        // Pilih varian <=720p supaya frame pertama cepat; tanpa varian = daftar segmen.
        var daftar = master; var basisDaftar = c.url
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
            basisDaftar = gabung(c.url, pilihan.second)
            daftar = teks(basisDaftar)?.takeIf { it.contains("#EXTM3U") } ?: return null
        }
        val segmen = daftar.lines().map { it.trim() }
            .firstOrNull { it.isNotBlank() && !it.startsWith("#") } ?: return null
        val ok = klien.newCall(permintaan(c, gabung(basisDaftar, segmen), range = true))
            .execute().use { r -> r.isSuccessful && (r.body?.bytes()?.size ?: 0) > 0 }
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
        // Lebar ikut dihitung: 1920x816 (crop) adalah 1080p, bukan 720p.
        val dariResolusi = Regex("RESOLUTION=\\s*(\\d+)x(\\d+)")
            .findAll(master).map {
                maxOf(it.groupValues[2].toInt(), it.groupValues[1].toInt() * 9 / 16) }
        val dariNama = Regex("NAME=\"(\\d{3,4})p\"")
            .findAll(master).map { it.groupValues[1].toInt() }
        return (dariResolusi + dariNama).filter { it in 1..1080 }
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
                    else runCatching {
                        val klien = Katalog.http.newBuilder()
                            .callTimeout(5, TimeUnit.SECONDS).build()
                        val master = klien.newCall(permintaan(c, c.url))
                            .execute().use { r ->
                                if (r.isSuccessful) r.body?.string()?.let {
                                    bukaPlaylist(it, c.kunciPlaylist) }
                                else null }
                            ?.takeIf { it.contains("#EXTM3U") }
                        val kualitas = master?.let { kualitasDariMaster(it) }
                            ?: emptyList()
                        if (kualitas.isEmpty()) c else c.copy(
                            kualitas = kualitas,
                            tinggi = maxOf(c.tinggi, kualitas.max()))
                    }.getOrDefault(c)
                }
            }.map { it.await() }
        }

    /** Pencarian katalog sumber untuk Jelajah di luar katalog siap. */
    suspend fun cari(q: String): List<Judul> = withContext(Dispatchers.IO) {
        runCatching {
            val teks = ambilTeks(Katalog.basisSumber +
                "/api/library/media/search?q=" + URLEncoder.encode(q, "UTF-8") + "&perPage=24")
            val media = JSONObject(teks).optJSONObject("data")?.optJSONObject("Page")
                ?.optJSONArray("media") ?: return@runCatching emptyList()
            List(media.length()) { i ->
                val m = media.getJSONObject(i)
                val t = m.optJSONObject("title")
                Judul(
                    id = m.optInt("id"),
                    judul = t?.optString("english")?.takeIf { it.isNotBlank() }
                        ?: t?.optString("romaji") ?: "",
                    romaji = t?.optString("romaji") ?: "",
                    poster = m.optJSONObject("coverImage")?.optString("extraLarge") ?: "",
                    banner = m.optString("bannerImage"),
                    skor = m.optDouble("averageScore", 0.0) / 10.0,
                    tahun = m.optInt("seasonYear"), episode = m.optInt("episodes"),
                    genre = m.optJSONArray("genres")?.let { g -> List(g.length()) { g.optString(it) } }
                        ?: emptyList(),
                    status = m.optString("status"), format = m.optString("format"),
                    sinopsis = m.optString("description").replace(Regex("<[^>]+>"), "").trim(),
                )
            }.filter { it.id > 0 && it.judul.isNotBlank() && it.poster.isNotBlank() }
                .distinctBy { it.id }
        }.getOrDefault(emptyList())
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
                         ctx: Context? = null, dariAntre: Boolean = false) {
        // Pra-ambil nyata (Detail/episode berikut) mengalahkan
        // antre spekulatif Beranda.
        if (!dariAntre) antrePra?.cancel()
        if (ctx != null) { konteks = ctx.applicationContext; siapkanCache(ctx) }
        // Sub Indonesia + calon dicari paralel selagi penonton di
        // Detail: sub tidak memblokir pintu cepat.
        val lingkupPra = CoroutineScope(Dispatchers.IO + SupervisorJob() + LaporanGalat.penangkap)
        lingkupPra.async { runCatching { Katalog.subIndonesia(id, episode) } }
        // Hangatkan playlist+segmen sejak calon bersih+selaras
        // pertama tiba, jangan tunggu daftar penuh calon()
        // (balapan+validasi bisa 2,5 dtk sesudah calon pertama):
        // ketuk Putar cepat sesudah Detail dibuka tetap frame
        // dari playlist lokal. Sekali saja per pra-ambil.
        val sudahHangat = java.util.concurrent.atomic.AtomicBoolean(false)
        suspend fun hangatkanCalon(teratas: Calon) {
            if (!sudahHangat.compareAndSet(false, true)) return
            withContext(Dispatchers.IO) {
            runCatching {
                val klien = Katalog.http.newBuilder().callTimeout(8, TimeUnit.SECONDS).build()
                fun teks(url: String): String =
                    klien.newCall(permintaan(teratas, url))
                        .execute().use { bukaPlaylist(
                        it.body?.string() ?: "", teratas.kunciPlaylist) }
                        // Playlist (sudah dibuka XOR-nya) disimpan singkat
                        // di memori: pemutar memakainya sekali, tanpa
                        // unduh ulang. Segmen tidak pernah disimpan.
                        .also { CachePlaylist.simpan(url, it) }
                if (teratas.subMenempel) {
                    // Berkas MP4: hangatkan Range awal saja, bukan playlist.
                    klien.newCall(permintaan(teratas, teratas.url, range = true))
                        .execute().use { it.body?.bytes() }
                    return@runCatching
                }
                val master = teks(teratas.url)
                // Varian <=480p tertinggi, sama dengan batas awal
                // pemutar (frame pertama ringan, naik sesudah buffer
                // sehat); varian pertama playlist bisa 1080p berat.
                val baris = master.lines().map { it.trim() }
                val varian = baris.indices
                    .filter { baris[it].startsWith("#EXT-X-STREAM-INF") }
                    .mapNotNull { i ->
                        val h = Regex("RESOLUTION=\\d+x(\\d+)").find(baris[i])
                            ?.groupValues?.get(1)?.toIntOrNull() ?: 0
                        baris.getOrNull(i + 1)?.takeIf { it.isNotBlank() && !it.startsWith("#") }
                            ?.let { h to it }
                    }
                    .sortedBy { if (it.first in 1..480) -it.first else it.first }
                    .firstOrNull()?.second
                val urlVarian = if (varian == null) teratas.url else gabung(teratas.url, varian)
                val daftar = if (urlVarian == teratas.url) master else teks(urlVarian)
                // Segmen TIDAK dihangatkan ke HP: Range 32KB ke
                // proksi memaksa server mengambil seluruh grup
                // segmen dan berebut 4G dengan ketuk Putar
                // (panel DEBUG 2026-12-18: frame1 4.444 ms).
                // Segmen pertama dihangatkan di cache server
                // lewat /hangatkan saat Detail dibuka.
            }
            }
        }
        val teratas = runCatching { calon(id, episode, cadanganId = cadanganId, cadanganRute = cadanganRute,
            bersihTambahan = bersihTambahan, tolakPenyedia = tolakPenyedia,
            cadanganEpisode = cadanganEpisode, judulTeks = judulTeks,
            donghua = donghua, dariPraAmbil = true,
            onPertama = { daftar ->
                daftar.firstOrNull()?.let { c ->
                    lingkupPra.launch { hangatkanCalon(c) } }
            }).firstOrNull() }.getOrNull() ?: return
        hangatkanCalon(teratas)
    }

}









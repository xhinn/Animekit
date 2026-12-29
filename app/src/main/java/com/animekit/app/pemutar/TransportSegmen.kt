package com.animekit.app.pemutar

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.cronet.CronetDataSource
import com.animekit.app.data.DebugWaktu
import com.google.android.gms.net.CronetProviderInstaller
import org.chromium.net.CronetEngine
import java.io.IOException
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicInteger

/**
 * Transport segmen video: Cronet dari Play Services (HTTP/2,
 * QUIC/HTTP/3, Brotli) hanya untuk segmen media, OkHttp tetap
 * untuk playlist dan semua jalur lain (katalog, poster, sub,
 * unduhan tidak berubah).
 *
 * Kenapa playlist tetap OkHttp: interceptor playlist (cache
 * pra-ambil sekali pakai + pelengkap RESOLUTION) dan lapisan
 * playlist ter-XOR hanya bekerja di jalur OkHttp. Segmen tidak
 * butuh keduanya, dan segmenlah yang menentukan buffering.
 *
 * Cadangan OkHttp berlapis, pemutaran tidak pernah bergantung
 * pada Cronet:
 * 1) Play Services tidak ada/gagal pasang/mesin gagal dibuat
 *    -> semua segmen OkHttp seperti sebelumnya.
 * 2) Mesin belum siap saat segmen pertama diminta -> segmen
 *    itu OkHttp, segmen berikutnya Cronet begitu siap.
 * 3) Buka segmen lewat Cronet gagal -> permintaan yang sama
 *    langsung diulang lewat OkHttp pada buka yang sama.
 * 4) Dua kali berturut-turut Cronet gagal sedangkan OkHttp
 *    berhasil untuk permintaan yang sama -> Cronet dimatikan
 *    untuk sisa sesi proses ini.
 * Kegagalan host yang juga gagal di OkHttp tidak menghitung
 * sebagai kegagalan Cronet (host mati bukan salah transport).
 */
object TransportSegmen {
    private const val TAG = "TransportSegmen"

    // Sama dengan UA pemutar jalur OkHttp: host segmen yang
    // memeriksa UA tidak melihat perbedaan antartransport.
    const val UA = "Mozilla/5.0 (Linux; Android 14) " +
        "AppleWebKit/537.36 (KHTML, like Gecko) " +
        "Chrome/149.0.0.0 Mobile Safari/537.36"

    @Volatile private var mesin: CronetEngine? = null
    @Volatile private var memasang = false
    @Volatile private var tidakTersedia = false
    @Volatile private var dimatikanSesi = false
    private val gagalBeruntun = AtomicInteger(0)

    // Executor langsung: callback Cronet hanya menyalin buffer
    // dan membangunkan pembaca, tanpa lompat thread per potong.
    private val executorLangsung = Executor { it.run() }

    /** Pasang penyedia Cronet Play Services di latar; aman
     *  dipanggil berulang, tidak pernah melempar. Dipanggil
     *  sejak aplikasi mulai supaya mesin siap sebelum Putar. */
    fun siapkan(ctx: Context) {
        if (mesin != null || memasang || tidakTersedia) return
        synchronized(this) {
            if (mesin != null || memasang || tidakTersedia) return
            memasang = true
        }
        val app = ctx.applicationContext
        runCatching {
            CronetProviderInstaller.installProvider(app)
                .addOnSuccessListener {
                    runCatching {
                        // Cache HTTP Cronet mati: cache segmen
                        // aplikasi (SimpleCache) sudah yang
                        // berwenang, cache kedua hanya menggandakan
                        // ruang dan bisa menyajikan segmen basi.
                        mesin = CronetEngine.Builder(app)
                            .enableHttp2(true)
                            .enableQuic(true)
                            .enableBrotli(true)
                            .enableHttpCache(
                                CronetEngine.Builder
                                    .HTTP_CACHE_DISABLED, 0)
                            .setUserAgent(UA)
                            .build()
                        Log.i(TAG, "cronet siap")
                        DebugWaktu.transport("cronet-siap")
                    }.onFailure { e ->
                        tidakTersedia = true
                        Log.i(TAG, "cronet tidak tersedia: " +
                            e.javaClass.simpleName)
                        DebugWaktu.transport("okhttp-saja")
                    }
                    memasang = false
                }
                .addOnFailureListener { e ->
                    tidakTersedia = true
                    memasang = false
                    Log.i(TAG, "cronet tidak tersedia: " +
                        e.javaClass.simpleName)
                    DebugWaktu.transport("okhttp-saja")
                }
        }.onFailure { e ->
            tidakTersedia = true
            memasang = false
            Log.i(TAG, "cronet tidak tersedia: " +
                e.javaClass.simpleName)
            DebugWaktu.transport("okhttp-saja")
        }
    }

    /** Status ringkas untuk panel DEBUG dan uji instrumentasi. */
    fun status(): String = when {
        dimatikanSesi -> "okhttp-sesi"
        mesin != null -> "cronet-siap"
        tidakTersedia -> "okhttp-saja"
        memasang -> "cronet-memasang"
        else -> "cronet-belum"
    }

    internal fun catatSuksesCronet() {
        gagalBeruntun.set(0)
    }

    /** Cronet gagal, OkHttp berhasil untuk permintaan sama. */
    internal fun catatGagalCronetOkHttpSukses() {
        if (gagalBeruntun.incrementAndGet() >= 2 &&
            !dimatikanSesi) {
            dimatikanSesi = true
            Log.i(TAG, "cronet dimatikan sesi ini")
            DebugWaktu.transport("okhttp-sesi")
        }
    }

    /**
     * Pabrik pemutar: playlist/kunci/sub lewat [pabrikOkHttp]
     * apa adanya (interceptor playlist tetap bekerja), segmen
     * media lewat Cronet bila mesin siap, selain itu OkHttp.
     * [urlPlaylist] adalah URL master calon ini bila HLS
     * (kosong untuk berkas progresif): master tanpa akhiran
     * .m3u8 tetap OkHttp supaya cache pra-ambil dan pelengkap
     * RESOLUTION tidak terlewat.
     * [pendengar] meter bandwidth bersama, dipasang ke kedua
     * transport supaya estimasi ABR tidak buta di Cronet.
     */
    @OptIn(UnstableApi::class)
    fun pabrik(
        ctx: Context,
        pabrikOkHttp: DataSource.Factory,
        headers: Map<String, String>,
        urlPlaylist: String,
        pendengar: TransferListener? = null,
    ): DataSource.Factory {
        siapkan(ctx)
        return DataSource.Factory {
            DataSourceRute(
                pabrikOkHttp = pabrikOkHttp,
                pabrikCronet = {
                    val m = mesin
                    if (m == null || dimatikanSesi) null
                    else CronetDataSource.Factory(
                        m, executorLangsung)
                        .setUserAgent(UA)
                        .setDefaultRequestProperties(headers)
                        // Batas sama dengan klien OkHttp katalog:
                        // sambung 8 dtk, baca 20 dtk. Host lambat
                        // gagal dengan tenggat yang sama, lalu
                        // cadangan OkHttp/ganti calon berjalan.
                        .setConnectionTimeoutMs(8_000)
                        .setReadTimeoutMs(20_000)
                        .setTransferListener(pendengar)
                },
                urlPlaylist = urlPlaylist,
            )
        }
    }
}

/**
 * Keputusan rute murni (diuji unit JVM): true hanya untuk
 * segmen media http(s). Playlist (.m3u8 atau URL master
 * calon), kunci AES, dan berkas sub selalu false (OkHttp).
 */
internal fun ruteSegmenCronet(url: String,
                              urlPlaylist: String): Boolean {
    if (!url.startsWith("https://") &&
        !url.startsWith("http://")) return false
    if (urlPlaylist.isNotBlank() && url == urlPlaylist)
        return false
    val jalur = url.substringBefore('?')
        .substringBefore('#').lowercase()
    if (jalur.endsWith(".m3u8") || jalur.endsWith(".key") ||
        jalur.endsWith(".vtt") || jalur.endsWith(".srt") ||
        jalur.endsWith(".ass") || jalur.endsWith(".ssa"))
        return false
    return true
}

/**
 * DataSource perute satu permintaan: memilih transport saat
 * open(), mengulang permintaan yang sama lewat OkHttp bila
 * Cronet gagal membuka, dan meneruskan read/close/uri/header
 * ke transport aktif. Satu instans satu permintaan, pola sama
 * dengan perute cache segmen yang sudah ada.
 */
@OptIn(UnstableApi::class)
internal class DataSourceRute(
    private val pabrikOkHttp: DataSource.Factory,
    private val pabrikCronet: () -> DataSource.Factory?,
    private val urlPlaylist: String,
) : DataSource {
    private var aktif: DataSource? = null
    private var aktifCronet = false
    private var specKini: DataSpec? = null
    private var terbaca = 0L
    private val pendengar = mutableListOf<TransferListener>()

    override fun addTransferListener(
        listener: TransferListener) {
        pendengar += listener
        aktif?.addTransferListener(listener)
    }

    private fun pasang(ds: DataSource) {
        pendengar.forEach { ds.addTransferListener(it) }
        aktif = ds
    }

    override fun open(dataSpec: DataSpec): Long {
        specKini = dataSpec
        terbaca = 0L
        val url = dataSpec.uri.toString()
        val cronet = if (ruteSegmenCronet(url, urlPlaylist))
            pabrikCronet() else null
        if (cronet == null) {
            aktifCronet = false
            val ds = pabrikOkHttp.createDataSource()
            pasang(ds)
            return ds.open(dataSpec)
        }
        val dsCronet = cronet.createDataSource()
        pasang(dsCronet)
        aktifCronet = true
        try {
            val hasil = dsCronet.open(dataSpec)
            TransportSegmen.catatSuksesCronet()
            return hasil
        } catch (e: IOException) {
            // Permintaan sama langsung lewat OkHttp. Bila
            // OkHttp juga gagal, galat OkHttp yang naik ke
            // pemutar (ganti calon seperti sebelumnya) dan
            // Cronet tidak disalahkan atas host mati.
            runCatching { dsCronet.close() }
            aktif = null
            aktifCronet = false
            val ds = pabrikOkHttp.createDataSource()
            pasang(ds)
            val hasil = ds.open(dataSpec)
            TransportSegmen.catatGagalCronetOkHttpSukses()
            Log.i("TransportSegmen",
                "segmen pindah okhttp: " +
                    e.javaClass.simpleName)
            return hasil
        }
    }

    override fun read(buffer: ByteArray, offset: Int,
                      length: Int): Int {
        val ds = aktif ?: return -1
        try {
            val n = ds.read(buffer, offset, length)
            if (n > 0) terbaca += n
            return n
        } catch (e: IOException) {
            // Gagal di tengah segmen lewat Cronet: permintaan
            // yang sama dilanjutkan lewat OkHttp dari byte
            // terakhir terbaca. Kegagalan hanya dihitung
            // menuju mati-sisa-sesi bila OkHttp terbukti
            // berhasil membuka kelanjutannya; host mati yang
            // juga gagal di OkHttp bukan salah transport dan
            // tidak mematikan Cronet.
            val spec = specKini
            if (!aktifCronet || spec == null) throw e
            runCatching { ds.close() }
            aktif = null
            aktifCronet = false
            val sisa = if (spec.length ==
                androidx.media3.common.C.LENGTH_UNSET.toLong())
                androidx.media3.common.C.LENGTH_UNSET.toLong()
            else (spec.length - terbaca).coerceAtLeast(0)
            val lanjut = spec.buildUpon()
                .setPosition(spec.position + terbaca)
                .setLength(sisa)
                .build()
            val dsOk = pabrikOkHttp.createDataSource()
            pasang(dsOk)
            try {
                dsOk.open(lanjut)
            } catch (eOk: IOException) {
                aktif = null
                throw eOk
            }
            TransportSegmen.catatGagalCronetOkHttpSukses()
            Log.i("TransportSegmen",
                "segmen lanjut okhttp: " +
                    e.javaClass.simpleName)
            val n = dsOk.read(buffer, offset, length)
            if (n > 0) terbaca += n
            return n
        }
    }

    override fun getUri(): Uri? = aktif?.uri

    override fun getResponseHeaders():
        Map<String, List<String>> =
        aktif?.responseHeaders ?: emptyMap()

    override fun close() {
        aktif?.close()
        aktif = null
        aktifCronet = false
        specKini = null
        terbaca = 0L
    }
}

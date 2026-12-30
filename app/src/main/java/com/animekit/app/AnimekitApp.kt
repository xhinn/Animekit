package com.animekit.app

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import kotlinx.coroutines.launch
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okio.Path.Companion.toOkioPath

class AnimekitApp : Application(), SingletonImageLoader.Factory {
    override fun onCreate() {
        super.onCreate()
        com.animekit.app.data.LaporanGalat.pasang(this)
        runCatching { com.animekit.app.data.MasukGoogle.pastikan(this) }
        // Sinkron progres akun: login = gabung lokal+akun.
        runCatching { com.animekit.app.data.SinkronAkun.mulai(this) }
        // QR Premium disiapkan sejak aplikasi dibuka.
        runCatching {
            val lingkup = kotlinx.coroutines.CoroutineScope(
                kotlinx.coroutines.Dispatchers.IO)
            // Terpanggil saat aplikasi dibuka dan tiap ganti akun.
            com.google.firebase.auth.FirebaseAuth.getInstance()
                .addAuthStateListener {
                    lingkup.launch {
                        runCatching {
                            com.animekit.app.data.SaweriaPremium
                                .praAmbilSemua(this@AnimekitApp)
                                .forEach {
                                    com.animekit.app.ui.gambarQr(it.qr) }
                        }
                    }
                }
        }
        // App Check Play Integrity: mode pantau sampai konsol
        // menegakkan; tanpa penegakan tidak memblokir apa pun.
        runCatching {
            com.google.firebase.appcheck.FirebaseAppCheck.getInstance()
                .installAppCheckProviderFactory(
                    com.google.firebase.appcheck.playintegrity
                        .PlayIntegrityAppCheckProviderFactory
                        .getInstance())
        }
        // Mesin segmen video disiapkan sejak awal di latar
        // supaya siap sebelum Putar; gagal = OkHttp saja.
        runCatching {
            com.animekit.app.pemutar.TransportSegmen.siapkan(this)
        }
        // Preconnect secukupnya ke cermin statis utama +
        // satu cadangan, di latar, sekali per proses.
        runCatching {
            com.animekit.app.data.Statis.panaskan(this)
        }
    }
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        com.animekit.app.data.LaporanGalat.jejak("memori: onTrimMemory level=$level")
    }

    // Cache gambar HP: poster/banner Pages alamatnya tetap per judul dan
    // isinya tidak berubah, jadi simpan lama di disk (256 MB, muat semua
    // poster+banner WebP katalog sekarang ±135 MB) dan abaikan header
    // Cache-Control Pages (max-age=0) yang membuat Coil memeriksa ulang
    // ke jaringan tiap aplikasi dibuka — itu yang membuat banner
    // Unggulan lama tampil walau sudah pernah dimuat. Buka berikutnya
    // gambar langsung dari disk HP tanpa jaringan.
    override fun newImageLoader(context: PlatformContext): ImageLoader {
        // Cara lama dibuang: cache gambar lama bisa menyajikan
        // versi buram; folder baru + folder lama dihapus sekali.
        runCatching { cacheDir.resolve("image_cache").deleteRecursively() }
        return ImageLoader.Builder(context)
            .crossfade(true)
            // Bawaan OkHttp hanya 5 unduhan per host; poster
            // di layar jangan antre di belakang pra-ambil.
            .components {
                add(OkHttpNetworkFetcherFactory(callFactory = {
                    OkHttpClient.Builder()
                        .dispatcher(Dispatcher().apply {
                            maxRequests = 64
                            maxRequestsPerHost = 16
                        })
                        .build()
                }))
            }
            // Coil 3 mengabaikan header Cache-Control secara
            // bawaan: alamat gambar stabil, kunci cache berversi.
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, 0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache_hd").toOkioPath())
                    .maxSizeBytes(256L * 1024 * 1024)
                    .build()
            }
            .build()
    }
}


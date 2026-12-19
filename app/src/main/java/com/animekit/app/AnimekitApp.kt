package com.animekit.app

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import java.io.File

class AnimekitApp : Application(), ImageLoaderFactory {
    override fun onCreate() {
        super.onCreate()
        com.animekit.app.data.LaporanGalat.pasang(this)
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
    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .crossfade(true)
            .respectCacheHeaders(false)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(cacheDir, "image_cache"))
                    .maxSizeBytes(256L * 1024 * 1024)
                    .build()
            }
            .build()
}

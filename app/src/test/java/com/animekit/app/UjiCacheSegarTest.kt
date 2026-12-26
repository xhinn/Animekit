package com.animekit.app

import com.animekit.app.data.CacheDetail
import com.animekit.app.data.DETAIL_MAKS_MS
import com.animekit.app.data.DETAIL_SEGAR_MS
import com.animekit.app.data.Kesegaran
import com.animekit.app.data.batalBisa
import com.animekit.app.data.kesegaran
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class UjiCacheSegarTest {

    @Test
    fun staleWhileRevalidatePunyaBatas() {
        val t = 1_000_000_000L
        assertEquals(Kesegaran.SEGAR, kesegaran(t, t + DETAIL_SEGAR_MS))
        assertEquals(Kesegaran.BASI, kesegaran(t, t + DETAIL_SEGAR_MS + 1))
        assertEquals(Kesegaran.KEDALUWARSA, kesegaran(t, t + DETAIL_MAKS_MS + 1))
        assertEquals(Kesegaran.BASI, kesegaran(t, t - 1))
    }

    @Test
    fun cacheDetailBertahanDanDibatasi() {
        val dir = File.createTempFile("detail", "").apply { delete(); mkdirs() }
        try {
            val cache = CacheDetail(dir, maks = 2)
            cache.tulis(1, "{\"a\":1}\nbaris", 1_000L)
            cache.tulis(2, "dua", 2_000L)
            assertEquals("{\"a\":1}\nbaris", cache.baca(1)?.isi)
            cache.tulis(3, "tiga", 3_000L)
            assertEquals(null, cache.baca(1))
            assertEquals(3_000L, cache.baca(3)?.padaMs)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun prefetchDibatalkanIkutMembatalkanPanggilan() = runBlocking {
        val mulai = CountDownLatch(1)
        val batal = CountDownLatch(1)
        val klien = OkHttpClient.Builder().addInterceptor(Interceptor { c ->
            mulai.countDown()
            val akhir = System.currentTimeMillis() + 5_000
            while (!c.call().isCanceled() && System.currentTimeMillis() < akhir)
                Thread.sleep(10)
            if (c.call().isCanceled()) batal.countDown()
            throw IOException("selesai")
        }).build()
        val tugas = launch(Dispatchers.IO) {
            klien.newCall(Request.Builder().url("https://uji.contoh/").build())
                .batalBisa { it.code }
        }
        assertTrue(mulai.await(5, TimeUnit.SECONDS))
        tugas.cancelAndJoin()
        assertTrue(batal.await(5, TimeUnit.SECONDS))
    }
}

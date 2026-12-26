package com.animekit.app

import android.net.Uri
import android.util.Log
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.animekit.app.pemutar.DataSourceRute
import com.animekit.app.pemutar.TransportSegmen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException

/**
 * Transport segmen di emulator: penyedia Cronet Play Services
 * boleh siap (emulator GMS) atau tidak tersedia (non-GMS),
 * keduanya tidak boleh menggagalkan pemutaran. Cadangan
 * OkHttp dibuktikan deterministik dengan pabrik palsu:
 * Cronet gagal membuka -> permintaan sama dibuka OkHttp.
 * Playlist tidak pernah menyentuh pabrik Cronet.
 */
@UnstableApi
@RunWith(AndroidJUnit4::class)
class UjiTransportSegmenTest {

    private class SumberPalsu(
        private val isi: ByteArray?,
    ) : DataSource {
        private var posisi = 0
        override fun addTransferListener(
            listener: TransferListener) = Unit
        override fun open(dataSpec: DataSpec): Long {
            val data = isi ?: throw IOException("palsu gagal")
            posisi = 0
            return data.size.toLong()
        }
        override fun read(buffer: ByteArray, offset: Int,
                          length: Int): Int {
            val data = isi ?: return -1
            if (posisi >= data.size) return -1
            val n = minOf(length, data.size - posisi)
            System.arraycopy(data, posisi, buffer, offset, n)
            posisi += n
            return n
        }
        override fun getUri(): Uri? = null
        override fun getResponseHeaders():
            Map<String, List<String>> = emptyMap()
        override fun close() = Unit
    }

    private fun spec(url: String): DataSpec =
        DataSpec.Builder().setUri(url).build()

    @Test
    fun cronetGagalBukaPindahOkHttp() {
        val rute = DataSourceRute(
            pabrikOkHttp = DataSource.Factory {
                SumberPalsu("segmen-okhttp".toByteArray()) },
            pabrikCronet = {
                DataSource.Factory { SumberPalsu(null) } },
            urlPlaylist = "",
        )
        val panjang = rute.open(
            spec("https://host.example/seg-001.ts"))
        assertEquals(13L, panjang)
        val buf = ByteArray(13)
        assertEquals(13, rute.read(buf, 0, 13))
        assertEquals("segmen-okhttp", String(buf))
        rute.close()
    }

    @Test
    fun playlistTidakMenyentuhCronet() {
        var cronetDitanya = 0
        val rute = DataSourceRute(
            pabrikOkHttp = DataSource.Factory {
                SumberPalsu("#EXTM3U".toByteArray()) },
            pabrikCronet = {
                cronetDitanya++
                DataSource.Factory { SumberPalsu(null) }
            },
            urlPlaylist = "https://host.example/putar/abc",
        )
        assertEquals(7L, rute.open(
            spec("https://host.example/putar/abc")))
        rute.close()
        assertEquals(7L, rute.open(
            spec("https://host.example/master.m3u8")))
        rute.close()
        assertEquals(0, cronetDitanya)
    }

    @Test
    fun cronetTidakSiapSegmenOkHttp() {
        val rute = DataSourceRute(
            pabrikOkHttp = DataSource.Factory {
                SumberPalsu("segmen".toByteArray()) },
            pabrikCronet = { null },
            urlPlaylist = "",
        )
        assertEquals(6L, rute.open(
            spec("https://host.example/seg-002.ts")))
        rute.close()
    }

    @Test
    fun penyediaCronetEmulatorTidakMenggagalkan() {
        val ctx = InstrumentationRegistry
            .getInstrumentation().targetContext
        TransportSegmen.siapkan(ctx)
        // Tunggu pemasangan selesai (maks 15 dtk): hasil akhir
        // siap atau tidak tersedia sama-sama sah, yang wajib
        // adalah status jelas dan pabrik tetap bisa dibuat.
        val batas = System.currentTimeMillis() + 15_000
        while (System.currentTimeMillis() < batas &&
            TransportSegmen.status() in
            setOf("cronet-memasang", "cronet-belum")) {
            Thread.sleep(250)
        }
        val status = TransportSegmen.status()
        Log.i("UjiTransport", "status=$status")
        assertTrue(status in setOf(
            "cronet-siap", "okhttp-saja", "okhttp-sesi",
            "cronet-memasang"))
        val pabrik = TransportSegmen.pabrik(
            ctx,
            DataSource.Factory {
                SumberPalsu("x".toByteArray()) },
            mapOf("Referer" to "https://host.example/"),
            urlPlaylist = "",
        )
        val ds = pabrik.createDataSource()
        ds.close()
    }
}

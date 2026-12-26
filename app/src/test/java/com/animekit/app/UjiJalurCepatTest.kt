package com.animekit.app

import com.animekit.app.data.BATAS_PROBE_MS
import com.animekit.app.data.InterceptorJalur
import com.animekit.app.data.klienProbe
import okhttp3.*
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException

class UjiJalurCepatTest {

    private fun klien(jalur: InterceptorJalur, tangani: (Interceptor.Chain) -> Response) =
        OkHttpClient.Builder().addInterceptor(jalur)
            .addInterceptor(Interceptor { tangani(it) }).build()

    private fun minta(k: OkHttpClient) = runCatching {
        k.newCall(Request.Builder().url("https://utama.contoh/api/detail/1").build())
            .execute().use { it.code }
    }

    @Test
    fun probeDuaDetikDenganJedaTerukur() {
        assertEquals(BATAS_PROBE_MS.toInt(), klienProbe.callTimeoutMillis)
        val jeda = mutableListOf<Long>()
        val probe = mutableListOf<String>()
        val jalur = InterceptorJalur("utama.contoh", "kedua.contoh", "ketiga.contoh",
            jam = { 1_000_000L }, probeCepat = { probe += it; false },
            tidur = { jeda += it })
        val k = klien(jalur) { c ->
            if (c.request().url.host == "utama.contoh") throw IOException("mati")
            Response.Builder().request(c.request()).protocol(Protocol.HTTP_1_1)
                .code(200).message("uji").body("{}".toResponseBody()).build()
        }
        assertEquals(200, minta(k).getOrNull())
        assertEquals(listOf(500L, 1_000L), jeda)
        assertEquals(2, probe.size)
        assertEquals(1, jalur.mesin.tingkatAktif)
    }

    @Test
    fun permintaanDibatalkanTidakMemindahkanJalur() {
        val jalur = InterceptorJalur("utama.contoh", "kedua.contoh", "ketiga.contoh",
            jam = { 1_000_000L }, probeCepat = { false }, tidur = { })
        val k = klien(jalur) { c ->
            c.call().cancel()
            throw IOException("Canceled")
        }
        repeat(5) { minta(k) }
        assertEquals(0, jalur.mesin.tingkatAktif)
    }
}

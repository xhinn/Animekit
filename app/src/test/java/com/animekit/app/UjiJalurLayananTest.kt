package com.animekit.app

import com.animekit.app.data.InterceptorJalur
import com.animekit.app.data.Jalur
import com.animekit.app.data.Judul
import com.animekit.app.data.MesinJalur
import com.animekit.app.data.bolehTimpa
import com.animekit.app.data.hostCadangan
import com.animekit.app.data.hostCadanganKedua
import com.animekit.app.data.hostCadanganKetiga
import com.animekit.app.data.hostCadanganKeempat
import com.animekit.app.data.pilihKatalogAman
import com.animekit.app.data.terapkanDelta
import okhttp3.*
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/**
 * Failover bertingkat utama -> cadangan pertama -> cadangan
 * kedua -> cadangan ketiga: pindah hanya sesudah
 * kegagalan terkonfirmasi,
 * kembali bertahap hanya sesudah probe pulih terkonfirmasi,
 * anti-loop, dan katalog versi mundur dari cadangan tidak
 * menimpa cache HP.
 */
class UjiJalurLayananTest {

    @Test
    fun pindahSesudahTigaGagalBeruntunLaluKembaliSesudahDuaProbeSukses() {
        val m = MesinJalur()
        val t0 = 1_000_000L
        assertEquals(Jalur.UTAMA, m.jalurUntukPermintaan(t0))
        assertFalse(m.catatGagal(t0, probe = false))
        assertFalse(m.catatGagal(t0 + 1, probe = false))
        assertFalse(m.diCadangan)
        assertTrue(m.catatGagal(t0 + 2, probe = false))
        assertTrue(m.diCadangan)
        // Masa tinggal minimum: belum probe sebelum 60 dtk.
        assertEquals(Jalur.CADANGAN, m.jalurUntukPermintaan(t0 + 59_000))
        // Probe pertama diklaim satu permintaan saja.
        assertEquals(Jalur.PROBE_SEBELUMNYA, m.jalurUntukPermintaan(t0 + 60_100))
        assertEquals(Jalur.CADANGAN, m.jalurUntukPermintaan(t0 + 60_100))
        m.catatSukses(t0 + 60_200, probe = true)
        // Satu sukses belum kembali; jeda probe penegas 30 dtk.
        assertTrue(m.diCadangan)
        assertEquals(Jalur.CADANGAN, m.jalurUntukPermintaan(t0 + 89_000))
        assertEquals(Jalur.PROBE_SEBELUMNYA, m.jalurUntukPermintaan(t0 + 90_200))
        m.catatSukses(t0 + 90_300, probe = true)
        assertFalse(m.diCadangan)
        assertEquals(Jalur.UTAMA, m.jalurUntukPermintaan(t0 + 90_400))
    }

    @Test
    fun probeGagalTetapCadanganDanJedaDigandakan() {
        val m = MesinJalur()
        val t0 = 2_000_000L
        repeat(3) { m.catatGagal(t0 + it, probe = false) }
        assertEquals(Jalur.PROBE_SEBELUMNYA, m.jalurUntukPermintaan(t0 + 60_100))
        // Probe gagal: permintaan itu dilayani cadangan (true).
        assertTrue(m.catatGagal(t0 + 60_200, probe = true))
        assertTrue(m.diCadangan)
        // Jeda berikut 120 dtk, bukan 60 dtk.
        assertEquals(Jalur.CADANGAN, m.jalurUntukPermintaan(t0 + 179_000))
        assertEquals(Jalur.PROBE_SEBELUMNYA, m.jalurUntukPermintaan(t0 + 180_200))
        assertTrue(m.catatGagal(t0 + 180_300, probe = true))
        // Jeda berikutnya digandakan jadi 240 dtk.
        assertEquals(Jalur.CADANGAN, m.jalurUntukPermintaan(t0 + 419_000))
        assertEquals(Jalur.PROBE_SEBELUMNYA, m.jalurUntukPermintaan(t0 + 420_300))
    }

    @Test
    fun berkedipMenggandakanMasaTinggalMinimum() {
        val m = MesinJalur()
        var t = 3_000_000L
        fun pindahDanKembali() {
            repeat(3) { m.catatGagal(t + it, probe = false) }
            assertTrue(m.diCadangan)
            // Probe sampai kembali; jeda mengikuti masa tinggal.
            var langkah = 0
            while (m.diCadangan && langkah < 10) {
                t += 30_000L
                if (m.jalurUntukPermintaan(t) == Jalur.PROBE_SEBELUMNYA) {
                    m.catatSukses(t, probe = true)
                }
                langkah++
            }
            assertFalse(m.diCadangan)
        }
        pindahDanKembali()
        // Pindah lagi dalam jendela berkedip 15 menit.
        t += 60_000L
        repeat(3) { m.catatGagal(t + it, probe = false) }
        assertTrue(m.diCadangan)
        // Masa tinggal kini 120 dtk: probe di +60 dtk ditolak.
        assertEquals(Jalur.CADANGAN, m.jalurUntukPermintaan(t + 60_000))
        assertEquals(Jalur.PROBE_SEBELUMNYA, m.jalurUntukPermintaan(t + 120_100))
    }

    @Test
    fun kode404BukanKegagalan() {
        val m = MesinJalur()
        assertFalse(m.kodeGagal(200))
        assertFalse(m.kodeGagal(304))
        assertFalse(m.kodeGagal(400))
        assertFalse(m.kodeGagal(404))
        assertTrue(m.kodeGagal(408))
        assertTrue(m.kodeGagal(429))
        assertTrue(m.kodeGagal(500))
        assertTrue(m.kodeGagal(502))
        assertTrue(m.kodeGagal(503))
    }

    @Test
    fun suksesMerisetHitunganGagalBeruntun() {
        val m = MesinJalur()
        val t0 = 4_000_000L
        m.catatGagal(t0, probe = false)
        m.catatGagal(t0 + 1, probe = false)
        // 404 episode / jawaban sehat: utama hidup, hitungan nol.
        m.catatSukses(t0 + 2, probe = false)
        assertFalse(m.catatGagal(t0 + 3, probe = false))
        assertFalse(m.catatGagal(t0 + 4, probe = false))
        assertFalse(m.diCadangan)
    }

    @Test
    fun versiCadanganLebihTuaTidakMenimpaCache() {
        val cache = listOf(
            Judul(id = 1, judul = "Satu", poster = "p1",
                episode = 1, subEpisode = listOf(1)),
            Judul(id = 2, judul = "Dua", poster = "p2",
                episode = 1, subEpisode = listOf(1)))
        val mundur = cache.take(1)
        // Keadaan nyata: cache HP versi 578, layanan kedua 571.
        assertFalse(bolehTimpa(578, 571))
        assertSame(cache, pilihKatalogAman(cache, mundur, 578, 571))
        // Delta versi mundur: cache apa adanya, tidak berubah.
        val delta = """{"status":true,"data":{"dari":578,"versi":571,""" +
            """"penuh":false,"tambah":[],"ubah":[],"hapus":[]}}"""
        val hasil = terapkanDelta(delta, 578, cache)
        assertSame(cache, hasil?.daftar)
        assertEquals(578, hasil?.versi)
        assertEquals(false, hasil?.berubah)
        // Tanpa cache, katalog layanan kedua tetap boleh dipakai.
        assertSame(mundur, pilihKatalogAman(null, mundur, 0, 571))
    }

    @Test
    fun alamatCadanganTertanamSamarDanSah() {
        for (host in listOf(
            hostCadangan(), hostCadanganKedua(),
            hostCadanganKetiga(), hostCadanganKeempat())) {
            assertTrue(host.contains('.'))
            assertFalse(host.contains(' '))
            assertFalse(host.contains('/'))
            assertTrue(host != "api.animekit.my.id")
        }
        assertTrue(hostCadangan() != hostCadanganKedua())
        assertTrue(hostCadanganKedua() != hostCadanganKetiga())
        assertTrue(hostCadangan() != hostCadanganKetiga())
        assertTrue(hostCadanganKetiga() != hostCadanganKeempat())
    }

    @Test
    fun mesinTurunBertahapKeCadanganKeempatLaluNaikSampaiUtama() {
        val m = MesinJalur()
        var t = 8_000_000L
        // Utama mati: 3 gagal terkonfirmasi -> cadangan pertama.
        assertFalse(m.catatGagal(t, probe = false))
        assertFalse(m.catatGagal(t + 1, probe = false))
        assertTrue(m.catatGagal(t + 2, probe = false))
        assertEquals(1, m.tingkatAktif)
        // Cadangan pertama ikut mati: 3 gagal lagi -> kedua.
        // (Probe ke utama belum jatuh, jadi ini gagal tingkat
        // aktif, bukan probe.)
        t += 1_000L
        assertFalse(m.catatGagal(t, probe = false))
        assertFalse(m.catatGagal(t + 1, probe = false))
        assertEquals(1, m.tingkatAktif)
        assertTrue(m.catatGagal(t + 2, probe = false))
        assertEquals(2, m.tingkatAktif)
        assertEquals(Jalur.CADANGAN_KEDUA, m.jalurUntukPermintaan(t + 3))
        // Cadangan kedua ikut mati: 3 gagal lagi -> ketiga.
        // Dua gagal pertama belum pindah (tetap 3 kegagalan).
        t += 1_000L
        assertFalse(m.catatGagal(t, probe = false))
        assertFalse(m.catatGagal(t + 1, probe = false))
        assertEquals(2, m.tingkatAktif)
        assertTrue(m.catatGagal(t + 2, probe = false))
        assertEquals(3, m.tingkatAktif)
        assertEquals(Jalur.CADANGAN_KETIGA, m.jalurUntukPermintaan(t + 3))
        // Cadangan ketiga ikut mati: 3 gagal lagi -> keempat.
        t += 1_000L
        assertFalse(m.catatGagal(t, probe = false))
        assertFalse(m.catatGagal(t + 1, probe = false))
        assertEquals(3, m.tingkatAktif)
        assertTrue(m.catatGagal(t + 2, probe = false))
        assertEquals(4, m.tingkatAktif)
        assertEquals(Jalur.CADANGAN_KEEMPAT, m.jalurUntukPermintaan(t + 3))
        // Tingkat terakhir: gagal diteruskan, tidak ada turun lagi.
        assertFalse(m.catatGagal(t + 4, probe = false))
        assertEquals(4, m.tingkatAktif)
        // Naik bertahap: probe tiap tingkat sebelumnya 2x
        // sukses sampai kembali utama.
        var langkah = 0
        while (m.tingkatAktif > 0 && langkah < 90) {
            t += 30_000L
            if (m.jalurUntukPermintaan(t) == Jalur.PROBE_SEBELUMNYA) {
                m.catatSukses(t, probe = true)
            }
            langkah++
        }
        assertEquals(0, m.tingkatAktif)
        assertFalse(m.diCadangan)
        assertEquals(Jalur.UTAMA, m.jalurUntukPermintaan(t + 1))
    }

    // --- Simulasi interceptor: primer mati terkendali ---

    private class RantaiPalsu(
        private val permintaan: Request,
        private val tangani: (Request) -> Response,
    ) : Interceptor.Chain {
        private val klien = OkHttpClient()
        override fun request(): Request = permintaan
        override fun proceed(request: Request): Response = tangani(request)
        override fun connection(): Connection? = null
        override fun call(): Call = klien.newCall(permintaan)
        override fun connectTimeoutMillis(): Int = 0
        override fun withConnectTimeout(
            timeout: Int, unit: java.util.concurrent.TimeUnit,
        ): Interceptor.Chain = this
        override fun readTimeoutMillis(): Int = 0
        override fun withReadTimeout(
            timeout: Int, unit: java.util.concurrent.TimeUnit,
        ): Interceptor.Chain = this
        override fun writeTimeoutMillis(): Int = 0
        override fun withWriteTimeout(
            timeout: Int, unit: java.util.concurrent.TimeUnit,
        ): Interceptor.Chain = this
        // Sisa anggota Chain OkHttp 5: nilai bawaan klien asli,
        // pengubahnya tidak dipakai interceptor yang diuji.
        override val followSslRedirects: Boolean
            get() = klien.followSslRedirects
        override val followRedirects: Boolean
            get() = klien.followRedirects
        override val dns: Dns get() = klien.dns
        override fun withDns(dns: Dns): Interceptor.Chain = this
        override val socketFactory: javax.net.SocketFactory
            get() = klien.socketFactory
        override fun withSocketFactory(
            socketFactory: javax.net.SocketFactory,
        ): Interceptor.Chain = this
        override val retryOnConnectionFailure: Boolean
            get() = klien.retryOnConnectionFailure
        override fun withRetryOnConnectionFailure(
            retryOnConnectionFailure: Boolean,
        ): Interceptor.Chain = this
        override val authenticator: Authenticator
            get() = klien.authenticator
        override fun withAuthenticator(
            authenticator: Authenticator,
        ): Interceptor.Chain = this
        override val cookieJar: CookieJar get() = klien.cookieJar
        override fun withCookieJar(
            cookieJar: CookieJar,
        ): Interceptor.Chain = this
        override val cache: Cache? get() = klien.cache
        override fun withCache(cache: Cache?): Interceptor.Chain = this
        override val proxy: java.net.Proxy? get() = klien.proxy
        override fun withProxy(
            proxy: java.net.Proxy?,
        ): Interceptor.Chain = this
        override val proxySelector: java.net.ProxySelector
            get() = klien.proxySelector
        override fun withProxySelector(
            proxySelector: java.net.ProxySelector,
        ): Interceptor.Chain = this
        override val proxyAuthenticator: Authenticator
            get() = klien.proxyAuthenticator
        override fun withProxyAuthenticator(
            proxyAuthenticator: Authenticator,
        ): Interceptor.Chain = this
        override val sslSocketFactoryOrNull:
            javax.net.ssl.SSLSocketFactory? get() = klien.sslSocketFactory
        override val x509TrustManagerOrNull:
            javax.net.ssl.X509TrustManager? get() = klien.x509TrustManager
        override fun withSslSocketFactory(
            sslSocketFactory: javax.net.ssl.SSLSocketFactory?,
            x509TrustManager: javax.net.ssl.X509TrustManager?,
        ): Interceptor.Chain = this
        override val hostnameVerifier: javax.net.ssl.HostnameVerifier
            get() = klien.hostnameVerifier
        override fun withHostnameVerifier(
            hostnameVerifier: javax.net.ssl.HostnameVerifier,
        ): Interceptor.Chain = this
        override val certificatePinner: CertificatePinner
            get() = klien.certificatePinner
        override fun withCertificatePinner(
            certificatePinner: CertificatePinner,
        ): Interceptor.Chain = this
        override val connectionPool: ConnectionPool
            get() = klien.connectionPool
        override fun withConnectionPool(
            connectionPool: ConnectionPool,
        ): Interceptor.Chain = this
        override val eventListener: EventListener
            get() = object : EventListener() {}
    }

    private fun jawaban(req: Request, kode: Int, isi: String = "{}") =
        Response.Builder().request(req).protocol(Protocol.HTTP_1_1)
            .code(kode).message("uji").body(isi.toResponseBody()).build()

    @Test
    fun simulasiPrimerMatiKatalogStreamSubLewatCadanganLaluKembali() {
        var sekarang = 5_000_000L
        var utamaHidup = false
        val kunjungan = mutableListOf<String>()
        val interceptor = InterceptorJalur(
            hostUtama = "utama.contoh", hostKedua = "kedua.contoh",
            hostKetiga = "ketiga.contoh",
            jam = { sekarang })
        fun minta(jalur: String): Response {
            val req = Request.Builder()
                .url("https://utama.contoh$jalur").build()
            return interceptor.intercept(RantaiPalsu(req) { r ->
                kunjungan += r.url.host + r.url.encodedPath
                if (r.url.host == "utama.contoh" && !utamaHidup) {
                    throw IOException("primer mati (simulasi)")
                }
                jawaban(r, 200, """{"status":true}""")
            })
        }
        // Katalog: gagal utama + 2 probe status gagal = pindah,
        // permintaan yang sama dilayani layanan kedua.
        minta("/api/katalog.json?ringkas=2").use {
            assertEquals(200, it.code) }
        assertEquals(
            listOf(
                "utama.contoh/api/katalog.json",
                "utama.contoh/api/katalog-status",
                "utama.contoh/api/katalog-status",
                "kedua.contoh/api/katalog.json"),
            kunjungan)
        assertTrue(interceptor.mesin.diCadangan)
        // Stream, sub, detail, delta langsung layanan kedua.
        kunjungan.clear()
        minta("/api/stream/966-1?source=miruro").close()
        minta("/api/sub-terjemah?u=x&tl=id").close()
        minta("/api/detail/966").close()
        minta("/api/katalog-delta?dari=571").close()
        assertEquals(
            listOf(
                "kedua.contoh/api/stream/966-1",
                "kedua.contoh/api/sub-terjemah",
                "kedua.contoh/api/detail/966",
                "kedua.contoh/api/katalog-delta"),
            kunjungan)
        // Primer pulih: probe pertama lewat utama, berikut
        // masih cadangan, probe penegas mengembalikan utama.
        utamaHidup = true
        sekarang += 60_000L
        kunjungan.clear()
        minta("/api/detail/966").close()
        assertEquals(listOf("utama.contoh/api/detail/966"), kunjungan)
        assertTrue(interceptor.mesin.diCadangan)
        kunjungan.clear()
        minta("/api/detail/967").close()
        assertEquals(listOf("kedua.contoh/api/detail/967"), kunjungan)
        sekarang += 30_000L
        kunjungan.clear()
        minta("/api/katalog-status").close()
        assertEquals(listOf("utama.contoh/api/katalog-status"), kunjungan)
        assertFalse(interceptor.mesin.diCadangan)
        kunjungan.clear()
        minta("/api/stream/966-2?source=miruro").close()
        assertEquals(
            listOf("utama.contoh/api/stream/966-2"), kunjungan)
    }

    @Test
    fun simulasi404EpisodeDanGalatEndpointTidakPindah() {
        var sekarang = 6_000_000L
        val kunjungan = mutableListOf<String>()
        val interceptor = InterceptorJalur(
            hostUtama = "utama.contoh", hostKedua = "kedua.contoh",
            hostKetiga = "ketiga.contoh",
            jam = { sekarang })
        fun minta(jalur: String, kodeUtama: Int): Response {
            val req = Request.Builder()
                .url("https://utama.contoh$jalur").build()
            return interceptor.intercept(RantaiPalsu(req) { r ->
                kunjungan += r.url.host + r.url.encodedPath
                if (r.url.encodedPath == "/api/katalog-status") {
                    jawaban(r, 200)
                } else jawaban(r, kodeUtama)
            })
        }
        // 404 episode: jawaban apa adanya, tanpa probe/pindah.
        minta("/api/stream/1-99", 404).use { assertEquals(404, it.code) }
        assertEquals(listOf("utama.contoh/api/stream/1-99"), kunjungan)
        assertFalse(interceptor.mesin.diCadangan)
        // 502 khusus endpoint, status sehat: tidak pindah.
        kunjungan.clear()
        minta("/api/stream/966-1", 502).use { assertEquals(502, it.code) }
        assertEquals(
            listOf(
                "utama.contoh/api/stream/966-1",
                "utama.contoh/api/katalog-status"),
            kunjungan)
        assertFalse(interceptor.mesin.diCadangan)
        // Jeda konfirmasi: 502 berikut tidak memprobe lagi.
        kunjungan.clear()
        sekarang += 1_000L
        minta("/api/stream/966-1", 502).use { assertEquals(502, it.code) }
        assertEquals(listOf("utama.contoh/api/stream/966-1"), kunjungan)
        assertFalse(interceptor.mesin.diCadangan)
    }

    @Test
    fun simulasiPrimerDanCadanganPertamaMatiPindahKeCadanganKeduaLaluKembali() {
        var sekarang = 9_000_000L
        val hidup = mutableSetOf("ketiga.contoh")
        val kunjungan = mutableListOf<String>()
        val interceptor = InterceptorJalur(
            hostUtama = "utama.contoh", hostKedua = "kedua.contoh",
            hostKetiga = "ketiga.contoh",
            jam = { sekarang })
        fun minta(jalur: String): Response {
            val req = Request.Builder()
                .url("https://utama.contoh$jalur").build()
            return interceptor.intercept(RantaiPalsu(req) { r ->
                kunjungan += r.url.host + r.url.encodedPath
                if (r.url.host !in hidup) {
                    throw IOException("mati (simulasi)")
                }
                jawaban(r, 200, "{\"status\":true}")
            })
        }
        // Primer mati: gagal + 2 probe status primer gagal,
        // lalu cadangan pertama juga mati (gagal + 2 probe
        // statusnya), permintaan yang sama akhirnya dilayani
        // cadangan kedua. Tidak melompat, tidak menyerah.
        minta("/api/katalog.json?ringkas=2").use {
            assertEquals(200, it.code) }
        assertEquals(
            listOf(
                "utama.contoh/api/katalog.json",
                "utama.contoh/api/katalog-status",
                "utama.contoh/api/katalog-status",
                "kedua.contoh/api/katalog.json",
                "kedua.contoh/api/katalog-status",
                "kedua.contoh/api/katalog-status",
                "ketiga.contoh/api/katalog.json"),
            kunjungan)
        assertEquals(2, interceptor.mesin.tingkatAktif)
        // Stream/sub/detail/delta langsung cadangan kedua.
        kunjungan.clear()
        minta("/api/stream/966-1?source=miruro").close()
        minta("/api/sub-terjemah?u=x&tl=id").close()
        minta("/api/detail/966").close()
        minta("/api/katalog-delta?dari=571").close()
        assertEquals(
            listOf(
                "ketiga.contoh/api/stream/966-1",
                "ketiga.contoh/api/sub-terjemah",
                "ketiga.contoh/api/detail/966",
                "ketiga.contoh/api/katalog-delta"),
            kunjungan)
        // Primer + cadangan pertama pulih: naik bertahap
        // lewat probe permintaan nyata sampai kembali utama.
        hidup += "utama.contoh"
        hidup += "kedua.contoh"
        var langkah = 0
        while (interceptor.mesin.tingkatAktif > 0 && langkah < 40) {
            sekarang += 30_000L
            minta("/api/detail/966").close()
            langkah++
        }
        assertEquals(0, interceptor.mesin.tingkatAktif)
        kunjungan.clear()
        minta("/api/stream/966-2?source=miruro").close()
        assertEquals(
            listOf("utama.contoh/api/stream/966-2"), kunjungan)
    }

    @Test
    fun simulasi404DanGalatEndpointDiCadanganPertamaTidakTurunKeKedua() {
        var sekarang = 10_000_000L
        val kunjungan = mutableListOf<String>()
        val interceptor = InterceptorJalur(
            hostUtama = "utama.contoh", hostKedua = "kedua.contoh",
            hostKetiga = "ketiga.contoh",
            jam = { sekarang })
        // Primer mati total, cadangan pertama hidup.
        fun minta(jalur: String, kodeKedua: Int): Response {
            val req = Request.Builder()
                .url("https://utama.contoh$jalur").build()
            return interceptor.intercept(RantaiPalsu(req) { r ->
                kunjungan += r.url.host + r.url.encodedPath
                when {
                    r.url.host == "utama.contoh" ->
                        throw IOException("primer mati (simulasi)")
                    r.url.encodedPath == "/api/katalog-status" ->
                        jawaban(r, 200)
                    else -> jawaban(r, kodeKedua)
                }
            })
        }
        minta("/api/katalog.json", 200).close()
        assertEquals(1, interceptor.mesin.tingkatAktif)
        // 404 episode di cadangan pertama: apa adanya.
        kunjungan.clear()
        minta("/api/stream/1-99", 404).use { assertEquals(404, it.code) }
        assertEquals(listOf("kedua.contoh/api/stream/1-99"), kunjungan)
        assertEquals(1, interceptor.mesin.tingkatAktif)
        // 502 khusus endpoint, status cadangan pertama sehat:
        // tidak turun ke cadangan kedua.
        kunjungan.clear()
        minta("/api/stream/966-1", 502).use { assertEquals(502, it.code) }
        assertEquals(
            listOf(
                "kedua.contoh/api/stream/966-1",
                "kedua.contoh/api/katalog-status"),
            kunjungan)
        assertEquals(1, interceptor.mesin.tingkatAktif)
    }

    @Test
    fun sub502TigaKaliPindahWalauKatalogSehat() {
        // 86 Part 2 ep1: katalog utama sehat, sub 502 semua
        // calon. Probe katalog sehat tidak boleh menolkan
        // hitungan gagal sub; 3x 502 = pindah, permintaan
        // ketiga yang sama dilayani tingkat berikut.
        var sekarang = 11_000_000L
        val kunjungan = mutableListOf<String>()
        val interceptor = InterceptorJalur(
            hostUtama = "utama.contoh", hostKedua = "kedua.contoh",
            hostKetiga = "ketiga.contoh",
            jam = { sekarang },
            probeCepat = { true }, tidur = {})
        fun mintaSub(): Response {
            val req = Request.Builder()
                .url("https://utama.contoh/api/sub-terjemah?u=x&tl=id")
                .build()
            return interceptor.intercept(RantaiPalsu(req) { r ->
                kunjungan += r.url.host + r.url.encodedPath
                if (r.url.host == "utama.contoh") jawaban(r, 502)
                else jawaban(r, 200,
                    "WEBVTT\n\n00:00:01.000 --> 00:00:02.000\nHalo\n")
            })
        }
        mintaSub().use { assertEquals(502, it.code) }
        sekarang += 1_000L
        mintaSub().use { assertEquals(502, it.code) }
        assertFalse(interceptor.mesin.diCadangan)
        sekarang += 1_000L
        mintaSub().use {
            assertEquals(200, it.code)
            assertTrue(it.body!!.string().contains("Halo"))
        }
        assertTrue(interceptor.mesin.diCadangan)
        // Tanpa probe katalog-status sama sekali untuk sub.
        assertEquals(
            listOf(
                "utama.contoh/api/sub-terjemah",
                "utama.contoh/api/sub-terjemah",
                "utama.contoh/api/sub-terjemah",
                "kedua.contoh/api/sub-terjemah"),
            kunjungan)
    }

    @Test
    fun sub200CueKosongTigaKaliPindahTingkat() {
        // 200 NOTE saja (cue 0) adalah kegagalan sub: dihitung
        // menuju failover, bukan sukses penol hitungan. Badan
        // jawaban pertama tetap utuh untuk pemanggil.
        var sekarang = 12_000_000L
        val kunjungan = mutableListOf<String>()
        val interceptor = InterceptorJalur(
            hostUtama = "utama.contoh", hostKedua = "kedua.contoh",
            hostKetiga = "ketiga.contoh",
            jam = { sekarang },
            probeCepat = { true }, tidur = {})
        fun mintaSub(): Response {
            val req = Request.Builder()
                .url("https://utama.contoh/api/sub-terjemah?u=y&tl=id")
                .build()
            return interceptor.intercept(RantaiPalsu(req) { r ->
                kunjungan += r.url.host + r.url.encodedPath
                if (r.url.host == "utama.contoh")
                    jawaban(r, 200, "WEBVTT\n\nNOTE kosong\n")
                else jawaban(r, 200,
                    "WEBVTT\n\n00:00:01.000 --> 00:00:02.000\nHalo\n")
            })
        }
        mintaSub().use {
            assertEquals(200, it.code)
            assertTrue(it.body!!.string().contains("NOTE kosong"))
        }
        sekarang += 1_000L
        mintaSub().close()
        assertFalse(interceptor.mesin.diCadangan)
        sekarang += 1_000L
        mintaSub().use {
            assertEquals(200, it.code)
            assertTrue(it.body!!.string().contains("Halo"))
        }
        assertTrue(interceptor.mesin.diCadangan)
        assertEquals(4, kunjungan.size)
        assertEquals("kedua.contoh/api/sub-terjemah",
            kunjungan.last())
    }

    @Test
    fun simulasiEmpatTingkatMatiPindahKeCadanganKeempatLaluKembali() {
        var sekarang = 13_000_000L
        val hidup = mutableSetOf("kelima.contoh")
        val kunjungan = mutableListOf<String>()
        val interceptor = InterceptorJalur(
            hostUtama = "utama.contoh", hostKedua = "kedua.contoh",
            hostKetiga = "ketiga.contoh",
            hostKeempat = "keempat.contoh",
            hostKelima = "kelima.contoh",
            jam = { sekarang })
        fun minta(jalur: String): Response {
            val req = Request.Builder()
                .url("https://utama.contoh$jalur").build()
            return interceptor.intercept(RantaiPalsu(req) { r ->
                kunjungan += r.url.host + r.url.encodedPath
                if (r.url.host !in hidup) {
                    throw IOException("mati (simulasi)")
                }
                jawaban(r, 200, "{\"status\":true}")
            })
        }
        // Utama dan tiga cadangan pertama mati:
        // tiap tingkat gagal + 2 probe status gagal (3
        // kegagalan terkonfirmasi) sebelum turun satu
        // tingkat; permintaan yang sama akhirnya dilayani
        // cadangan keempat, tanpa melompat tingkat.
        minta("/api/katalog.json?ringkas=2").use {
            assertEquals(200, it.code) }
        assertEquals(
            listOf(
                "utama.contoh/api/katalog.json",
                "utama.contoh/api/katalog-status",
                "utama.contoh/api/katalog-status",
                "kedua.contoh/api/katalog.json",
                "kedua.contoh/api/katalog-status",
                "kedua.contoh/api/katalog-status",
                "ketiga.contoh/api/katalog.json",
                "ketiga.contoh/api/katalog-status",
                "ketiga.contoh/api/katalog-status",
                "keempat.contoh/api/katalog.json",
                "keempat.contoh/api/katalog-status",
                "keempat.contoh/api/katalog-status",
                "kelima.contoh/api/katalog.json"),
            kunjungan)
        assertEquals(4, interceptor.mesin.tingkatAktif)
        // Stream/sub/detail/delta langsung cadangan keempat.
        kunjungan.clear()
        minta("/api/stream/966-1?source=miruro").close()
        minta("/api/sub-terjemah?u=x&tl=id").close()
        minta("/api/detail/966").close()
        minta("/api/katalog-delta?dari=609").close()
        assertEquals(
            listOf(
                "kelima.contoh/api/stream/966-1",
                "kelima.contoh/api/sub-terjemah",
                "kelima.contoh/api/detail/966",
                "kelima.contoh/api/katalog-delta"),
            kunjungan)
        // Semua tingkat pulih: naik bertahap lewat probe
        // permintaan nyata sampai kembali utama.
        hidup += setOf(
            "utama.contoh", "kedua.contoh", "ketiga.contoh",
            "keempat.contoh")
        var langkah = 0
        while (interceptor.mesin.tingkatAktif > 0 && langkah < 120) {
            sekarang += 30_000L
            minta("/api/detail/966").close()
            langkah++
        }
        assertEquals(0, interceptor.mesin.tingkatAktif)
        kunjungan.clear()
        minta("/api/stream/966-2?source=miruro").close()
        assertEquals(
            listOf("utama.contoh/api/stream/966-2"), kunjungan)
    }

    @Test
    fun hostLainTidakDisentuh() {
        val interceptor = InterceptorJalur(
            hostUtama = "utama.contoh", hostKedua = "kedua.contoh",
            hostKetiga = "ketiga.contoh",
            jam = { 7_000_000L })
        val req = Request.Builder()
            .url("https://video.contoh/segmen.ts").build()
        interceptor.intercept(RantaiPalsu(req) { r ->
            assertEquals("video.contoh", r.url.host)
            jawaban(r, 503)
        }).close()
        assertFalse(interceptor.mesin.diCadangan)
    }

    @Test
    fun kegagalanParalelTingkatLamaTidakMelompatiCadangan() {
        val mesin = com.animekit.app.data.MesinJalur()
        repeat(3) { mesin.catatGagal(0L, probe = false, tingkat = 0) }
        org.junit.Assert.assertEquals(1, mesin.tingkatAktif)
        repeat(5) {
            org.junit.Assert.assertTrue(
                mesin.catatGagal(0L, probe = false, tingkat = 0))
        }
        org.junit.Assert.assertEquals(1, mesin.tingkatAktif)
    }
}

package com.animekit.app

import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.animekit.app.data.Calon
import com.animekit.app.data.ItemUnduhan
import com.animekit.app.data.JedaUnduh
import com.animekit.app.data.Katalog
import com.animekit.app.data.KontrolUnduh
import com.animekit.app.data.MesinUnduh
import com.animekit.app.data.MuxMp4
import com.animekit.app.data.StatusUnduhan
import com.animekit.app.data.SubBerkas
import com.animekit.app.data.UraiHls
import com.animekit.app.data.tambahKeAntrean
import com.animekit.app.pemutar.CueSub
import com.animekit.app.pemutar.Subtitel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.net.ServerSocket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Uji unduhan fixture kecil: urai daftar putar, antrean
 * anti-dobel, unduh segmen lokal, jeda/lanjut dari indeks,
 * sub pendamping, dan putar hasil rakitan di Media3.
 * Tidak mengunduh episode penuh.
 */
@UnstableApi
@RunWith(AndroidJUnit4::class)
class UjiUnduhanTest {

    private fun catat(pesan: String) = Log.i("UjiUnduhan", pesan)

    @Test
    fun uraiMasterDanVarian() {
        val master = UraiHls.urai(
            """
            #EXTM3U
            #EXT-X-STREAM-INF:BANDWIDTH=4500000,RESOLUTION=1920x1080
            1080.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=2000000,RESOLUTION=1280x720
            720.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=1000000,RESOLUTION=854x480
            480.m3u8
            """.trimIndent(), "https://gudang.example/master.m3u8")
        assertEquals(listOf(1080, 720, 480),
            master.varian.map { it.tinggi })
        assertEquals("https://gudang.example/720.m3u8",
            UraiHls.pilihVarian(master.varian, 720)?.url)
        // Regresi 480p terunduh HD: master 480/720/1080 urutan
        // HD dulu, tiap pilihan wajib rendition persisnya,
        // tidak naik dan tidak turun diam-diam.
        assertEquals("https://gudang.example/480.m3u8",
            UraiHls.pilihVarian(master.varian, 480)?.url)
        assertEquals("https://gudang.example/1080.m3u8",
            UraiHls.pilihVarian(master.varian, 1080)?.url)
        val acak = UraiHls.urai(
            """
            #EXTM3U
            #EXT-X-STREAM-INF:BANDWIDTH=4500000,RESOLUTION=1920x1080
            hd.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=900000,RESOLUTION=854x480
            sd480.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=2000000,RESOLUTION=1280x720
            hd720.m3u8
            """.trimIndent(), "https://gudang.example/master.m3u8")
        assertEquals("https://gudang.example/sd480.m3u8",
            UraiHls.pilihVarian(acak.varian, 480)?.url)
        assertEquals("https://gudang.example/hd720.m3u8",
            UraiHls.pilihVarian(acak.varian, 720)?.url)
        assertEquals("https://gudang.example/hd.m3u8",
            UraiHls.pilihVarian(acak.varian, 1080)?.url)
        // Kualitas tidak tersedia tidak turun diam-diam.
        val tanpa1080 = master.varian.filter { it.tinggi != 1080 }
        assertNull(UraiHls.pilihVarian(tanpa1080, 1080))
        catat("urai master lulus")
    }

    @Test
    fun uraiSegmenRentangKunciDanPeta() {
        val daftar = UraiHls.urai(
            """
            #EXTM3U
            #EXT-X-MEDIA-SEQUENCE:7
            #EXT-X-MAP:URI="init.mp4",BYTERANGE="800@0"
            #EXT-X-KEY:METHOD=AES-128,URI="kunci.bin",IV=0x00000000000000000000000000000007
            #EXTINF:6.0,
            #EXT-X-BYTERANGE:1000@0
            film.mp4
            #EXTINF:6.0,
            #EXT-X-BYTERANGE:1000
            film.mp4
            #EXT-X-ENDLIST
            """.trimIndent(), "https://gudang.example/720.m3u8")
        assertEquals("https://gudang.example/init.mp4", daftar.petaInit)
        assertEquals(0L to 800L, daftar.rentangInit)
        assertEquals(2, daftar.segmen.size)
        assertEquals(0L to 1000L, daftar.segmen[0].rentang)
        // Rentang tanpa offset meneruskan akhir rentang sebelumnya.
        assertEquals(1000L to 1000L, daftar.segmen[1].rentang)
        assertEquals(7L, daftar.segmen[0].urutanMedia)
        assertEquals(8L, daftar.segmen[1].urutanMedia)
        assertEquals("https://gudang.example/kunci.bin",
            daftar.segmen[0].kunciUrl)
        assertEquals(12.0, daftar.durasiTotal, 0.001)
        catat("urai segmen lulus")
    }

    @Test
    fun antreanAntiDobelDanJson() {
        val a = ItemUnduhan(id = 21, episode = 1, judul = "Uji",
            kualitas = 720, audio = "ja")
        val (satu, baru1) = tambahKeAntrean(emptyList(), a)
        val (dua, baru2) = tambahKeAntrean(satu, a.copy(
            status = StatusUnduhan.JALAN))
        assertTrue(baru1)
        assertFalse(baru2)
        assertEquals(1, dua.size)
        // Kualitas lain episode sama boleh antre terpisah.
        val (tiga, baru3) = tambahKeAntrean(dua, a.copy(kualitas = 1080))
        assertTrue(baru3)
        assertEquals(2, tiga.size)
        val pulih = ItemUnduhan.dariJson(a.copy(
            indeksSegmen = 40, totalSegmen = 100,
            subBahasa = listOf("id", "en")).keJson())
        assertEquals(40, pulih.indeksSegmen)
        assertEquals(listOf("id", "en"), pulih.subBahasa)
        assertEquals(0.4f, pulih.progres, 0.001f)
        catat("antrean anti-dobel lulus")
    }

    @Test
    fun bahasaSubDanVtt() {
        // Pilihan penonton dulu, lalu Indonesia dan Inggris, maks 3.
        assertEquals(listOf("es", "id", "en"),
            MesinUnduh.bahasaSubUnduhan("es",
                listOf("en", "id", "es", "ja")))
        assertEquals(listOf("id", "en"),
            MesinUnduh.bahasaSubUnduhan("off", listOf("en", "id")))
        assertEquals(listOf("en"),
            MesinUnduh.bahasaSubUnduhan("id", listOf("en")))
        val vtt = MesinUnduh.cueKeVtt(listOf(
            CueSub(1000, 2500, "Halo dunia"),
            CueSub(61000, 63000, "Baris kedua")))
        val cues = Subtitel.parse(vtt)
        assertEquals(2, cues.size)
        assertEquals(1000L, cues[0].mulaiMs)
        assertEquals("Baris kedua", cues[1].teks)
        catat("bahasa sub dan vtt lulus")
    }

    @Test
    fun dekripsiAes128() {
        val kunci = ByteArray(16) { it.toByte() }
        val iv = MesinUnduh.ivDariUrutan(7)
        val asli = "segmen rahasia uji".toByteArray()
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.ENCRYPT_MODE,
            SecretKeySpec(kunci, "AES"), IvParameterSpec(iv))
        val terenkripsi = cipher.doFinal(asli)
        assertArrayEquals(asli,
            MesinUnduh.dekripsiAes128(terenkripsi, kunci, iv))
        catat("dekripsi aes lulus")
    }

    /** Server HTTP lokal kecil untuk fixture, tanpa jaringan luar. */
    private class ServerUji(
        private val isi: Map<String, ByteArray>,
        private val galatSekali: Map<String, Int> = emptyMap(),
    ) {
        val hitung = mutableMapOf<String, Int>()
        private val sudahGalat = mutableSetOf<String>()

        /** Galat sekali berikutnya jatuh pada permintaan sesudah
         * ini, bukan pra-ambil fase sebelumnya yang waktunya
         * tidak diukur. */
        fun resetGalat(jalur: String) {
            synchronized(sudahGalat) { sudahGalat.remove(jalur) }
            synchronized(hitung) { hitung[jalur] = 0 }
        }
        private val soket = ServerSocket(0)
        val port: Int get() = soket.localPort
        @Volatile private var jalan = true
        private val utas = Thread {
            while (jalan) {
                runCatching {
                    soket.accept().use { klien ->
                        val masuk = klien.getInputStream()
                            .bufferedReader()
                        val baris = masuk.readLine() ?: return@use
                        val jalur = baris.split(" ")
                            .getOrNull(1)?.substringBefore("?") ?: "/"
                        var rentang: String? = null
                        while (true) {
                            val h = masuk.readLine()
                            if (h.isNullOrEmpty()) break
                            if (h.startsWith("Range:", true))
                                rentang = h.substringAfter(":").trim()
                        }
                        val data = isi[jalur]
                        val keluar = klien.getOutputStream()
                        synchronized(hitung) {
                            hitung[jalur] = (hitung[jalur] ?: 0) + 1
                        }
                        val kodeGalat = galatSekali[jalur]
                        if (kodeGalat != null &&
                            synchronized(sudahGalat) {
                                sudahGalat.add(jalur) }) {
                            keluar.write(("HTTP/1.1 $kodeGalat Galat\r\n" +
                                "Retry-After: 1\r\n" +
                                "Content-Length: 0\r\n\r\n").toByteArray())
                            keluar.flush()
                            return@use
                        }
                        if (data == null) {
                            keluar.write(("HTTP/1.1 404 Tidak Ada\r\n" +
                                "Content-Length: 0\r\n\r\n").toByteArray())
                        } else if (rentang != null) {
                            val cocok = Regex("""bytes=(\d+)-(\d*)""")
                                .find(rentang)
                            val mulai = cocok?.groupValues?.get(1)
                                ?.toInt() ?: 0
                            val akhir = cocok?.groupValues?.get(2)
                                ?.toIntOrNull() ?: (data.size - 1)
                            val potong = data.copyOfRange(mulai,
                                minOf(data.size, akhir + 1))
                            keluar.write(("HTTP/1.1 206 Sebagian\r\n" +
                                "Content-Length: ${potong.size}\r\n" +
                                "Content-Range: bytes $mulai-" +
                                "${mulai + potong.size - 1}/${data.size}\r\n" +
                                "\r\n").toByteArray())
                            keluar.write(potong)
                        } else {
                            keluar.write(("HTTP/1.1 200 OK\r\n" +
                                "Content-Length: ${data.size}\r\n\r\n")
                                .toByteArray())
                            keluar.write(data)
                        }
                        keluar.flush()
                    }
                }
            }
        }

        fun mulai(): ServerUji { utas.isDaemon = true; utas.start(); return this }
        fun berhenti() { jalan = false; runCatching { soket.close() } }
    }

    @Test
    fun unduhJedaLanjutDanPutarOffline() {
        val instr = InstrumentationRegistry.getInstrumentation()
        val ctx = instr.targetContext
        val tsUtuh = instr.context.assets.open("uji.ts")
            .use { it.readBytes() }
        assertTrue("fixture ts kosong", tsUtuh.size > 10_000)
        // Tiga segmen: potongan byte TS yang sama, rakitan harus
        // persis berkas aslinya.
        val batas1 = tsUtuh.size / 3
        val batas2 = tsUtuh.size * 2 / 3
        val segmen = listOf(
            tsUtuh.copyOfRange(0, batas1),
            tsUtuh.copyOfRange(batas1, batas2),
            tsUtuh.copyOfRange(batas2, tsUtuh.size))
        val master = """
            #EXTM3U
            #EXT-X-STREAM-INF:BANDWIDTH=2000000,RESOLUTION=1280x720
            720.m3u8
            """.trimIndent()
        val varian = """
            #EXTM3U
            #EXT-X-TARGETDURATION:2
            #EXTINF:1.0,
            seg0.ts
            #EXTINF:1.0,
            seg1.ts
            #EXTINF:1.0,
            seg2.ts
            #EXT-X-ENDLIST
            """.trimIndent()
        val subId = "WEBVTT\n\n00:00:00.500 --> 00:00:02.000\n" +
            "Subtitel uji offline\n"
        val server = ServerUji(mapOf(
            "/master.m3u8" to master.toByteArray(),
            "/720.m3u8" to varian.toByteArray(),
            "/seg0.ts" to segmen[0],
            "/seg1.ts" to segmen[1],
            "/seg2.ts" to segmen[2],
            "/sub-id.vtt" to subId.toByteArray(),
        )).mulai()
        try {
            val basis = "http://127.0.0.1:${server.port}"
            val calon = Calon(url = "$basis/master.m3u8", referer = "",
                label = "Sub", tinggi = 720, kualitas = listOf(720),
                subs = listOf(SubBerkas("id", "$basis/sub-id.vtt")),
                bersih = true, selaras = true)
            val folder = File(ctx.cacheDir, "uji-unduhan")
                .apply { deleteRecursively(); mkdirs() }
            val sebagian = File(folder, "video.part")
            // Jeda sesudah segmen pertama tertulis.
            val indeksTerakhir = AtomicInteger(0)
            var jeda = false
            try {
                runBlocking {
                    MesinUnduh.unduh(Katalog.http, calon, 720, sebagian,
                        mulaiIndeks = 0, totalSegmenDiketahui = 0,
                        kontrol = {
                            if (indeksTerakhir.get() >= 1)
                                KontrolUnduh.JEDA
                            else KontrolUnduh.LANJUT
                        },
                        onProgres = {
                            indeksTerakhir.set(it.indeksSelesai)
                        })
                }
                fail("unduhan seharusnya jeda")
            } catch (e: JedaUnduh) {
                jeda = true
            }
            assertTrue(jeda)
            assertEquals(1, indeksTerakhir.get())
            assertEquals(segmen[0].size.toLong(), sebagian.length())
            catat("jeda di indeks 1 lulus")
            // Lanjut dari indeks tersimpan memakai calon segar.
            val hasil = runBlocking {
                MesinUnduh.unduh(Katalog.http, calon, 720, sebagian,
                    mulaiIndeks = indeksTerakhir.get(),
                    totalSegmenDiketahui = 3,
                    kontrol = { KontrolUnduh.LANJUT },
                    onProgres = { indeksTerakhir.set(it.indeksSelesai) })
            }
            assertEquals("ts", hasil.ekstensi)
            assertEquals(3, hasil.totalSegmen)
            assertArrayEquals(tsUtuh, sebagian.readBytes())
            catat("lanjut dan rakit segmen lulus")
            // Sub pendamping.
            val berkasSub = File(folder, "sub-id.vtt")
            assertTrue(MesinUnduh.unduhSub(Katalog.http, calon, "id",
                berkasSub))
            val cues = Subtitel.parse(berkasSub.readText())
            assertEquals(1, cues.size)
            assertEquals("Subtitel uji offline", cues[0].teks)
            catat("sub pendamping lulus")
            // Hasil rakitan benar bisa diputar Media3.
            val berkasVideo = File(folder, "video.ts")
            sebagian.renameTo(berkasVideo)
            val siap = CountDownLatch(1)
            val galat = arrayOfNulls<String>(1)
            var player: ExoPlayer? = null
            instr.runOnMainSync {
                player = ExoPlayer.Builder(ctx).build().apply {
                    addListener(object : Player.Listener {
                        override fun onRenderedFirstFrame() {
                            siap.countDown()
                        }
                        override fun onPlayerError(
                            error: androidx.media3.common
                                .PlaybackException) {
                            galat[0] = error.errorCodeName
                            siap.countDown()
                        }
                    })
                    // Tanpa permukaan video, onRenderedFirstFrame
                    // tidak pernah terpanggil walau dekode jalan.
                    setVideoSurface(android.view.Surface(
                        android.graphics.SurfaceTexture(0)))
                    setMediaSource(DefaultMediaSourceFactory(
                        DefaultDataSource.Factory(ctx))
                        .createMediaSource(MediaItem.fromUri(
                            "file://" + berkasVideo.absolutePath)))
                    prepare()
                    playWhenReady = true
                }
            }
            val tampil = siap.await(20, TimeUnit.SECONDS)
            instr.runOnMainSync { player?.release() }
            assertTrue("frame pertama tidak tampil: ${galat[0]}", tampil)
            assertNull(galat[0])
            catat("putar hasil rakitan lulus")
            folder.deleteRecursively()
        } finally {
            server.berhenti()
        }
    }

    @Test
    fun unduh429RetryAfterDanLanjutPotongDobel() {
        val instr = InstrumentationRegistry.getInstrumentation()
        val ctx = instr.targetContext
        val tsUtuh = instr.context.assets.open("uji.ts")
            .use { it.readBytes() }
        val jumlah = 6
        val segmen = (0 until jumlah).map { i ->
            tsUtuh.copyOfRange(tsUtuh.size * i / jumlah,
                tsUtuh.size * (i + 1) / jumlah)
        }
        val master = "#EXTM3U\n" +
            "#EXT-X-STREAM-INF:BANDWIDTH=2000000,RESOLUTION=1280x720\n" +
            "720.m3u8\n"
        val varian = buildString {
            append("#EXTM3U\n#EXT-X-TARGETDURATION:2\n")
            for (i in 0 until jumlah)
                append("#EXTINF:1.0,\nseg$i.ts\n")
            append("#EXT-X-ENDLIST\n")
        }
        val isi = mutableMapOf("/master.m3u8" to master.toByteArray(),
            "/720.m3u8" to varian.toByteArray())
        segmen.forEachIndexed { i, s -> isi["/seg$i.ts"] = s }
        // seg4 menjawab 429 sekali dengan Retry-After: 1.
        val server = ServerUji(isi, mapOf("/seg4.ts" to 429)).mulai()
        try {
            val basis = "http://127.0.0.1:${server.port}"
            val calon = Calon(url = "$basis/master.m3u8", referer = "",
                label = "Sub", tinggi = 720, kualitas = listOf(720),
                bersih = true, selaras = true)
            val folder = File(ctx.cacheDir, "uji-unduhan-429")
                .apply { deleteRecursively(); mkdirs() }
            val sebagian = File(folder, "video.part")
            // Fase 1: jeda sesudah 2 segmen, tangkap bukti resume.
            var indeks = 0
            var byteTercatat = 0L
            var sidik = ""
            try {
                runBlocking {
                    MesinUnduh.unduh(Katalog.http, calon, 720, sebagian,
                        mulaiIndeks = 0, totalSegmenDiketahui = 0,
                        kontrol = {
                            if (indeks >= 2) KontrolUnduh.JEDA
                            else KontrolUnduh.LANJUT
                        },
                        onProgres = {
                            indeks = it.indeksVideo
                            byteTercatat = it.byteVideo
                            sidik = it.sidikVideo
                        })
                }
                fail("unduhan seharusnya jeda")
            } catch (e: JedaUnduh) {
                // diharapkan
            }
            assertEquals(2, indeks)
            assertEquals((segmen[0].size + segmen[1].size).toLong(),
                byteTercatat)
            assertTrue(sidik.isNotBlank())
            // Racuni ekor berkas: segmen dobel sesudah byte
            // tercatat, pola proses mati sebelum indeks tersimpan.
            sebagian.appendBytes(segmen[1])
            assertEquals(byteTercatat + segmen[1].size,
                sebagian.length())
            // Fase 2: lanjut dengan bukti; ekor dobel wajib
            // terpotong dan 429 seg4 wajib dihormati lalu sukses.
            // Jendela paralel fase 1 bisa sudah pra-ambil seg4
            // dan menghabiskan 429-nya di luar waktu ukur.
            server.resetGalat("/seg4.ts")
            val mulai = System.currentTimeMillis()
            val hasil = runBlocking {
                MesinUnduh.unduh(Katalog.http, calon, 720, sebagian,
                    mulaiIndeks = indeks, totalSegmenDiketahui = jumlah,
                    kontrol = { KontrolUnduh.LANJUT },
                    onProgres = {},
                    byteVideoTersimpan = byteTercatat,
                    sidikVideoTersimpan = sidik)
            }
            val lamaMs = System.currentTimeMillis() - mulai
            assertEquals(jumlah, hasil.totalSegmen)
            assertArrayEquals(tsUtuh, sebagian.readBytes())
            assertEquals(2, server.hitung["/seg4.ts"])
            assertTrue("Retry-After 1 dtk tidak dihormati: $lamaMs",
                lamaMs >= 900)
            catat("429 retry-after + potong dobel lulus ${lamaMs}ms")
            folder.deleteRecursively()
        } finally {
            server.berhenti()
        }
    }

    @Test
    fun unduhAudioTerpisahJedaLanjutDanGabungPutar() {
        // Fixture pola BLEACH: varian 480p audio grup terpisah.
        // Segmen audio memakai potongan TS yang sama (trek audio
        // di dalamnya) supaya gabungan terbukti punya trek audio.
        val instr = InstrumentationRegistry.getInstrumentation()
        val ctx = instr.targetContext
        val tsUtuh = instr.context.assets.open("uji.ts")
            .use { it.readBytes() }
        val batas = tsUtuh.size / 2
        val segmen = listOf(tsUtuh.copyOfRange(0, batas),
            tsUtuh.copyOfRange(batas, tsUtuh.size))
        val master = """
            #EXTM3U
            #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="aud",NAME="Japanese",LANGUAGE="jpn",DEFAULT=YES,URI="audio-ja.m3u8"
            #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="aud",NAME="English",LANGUAGE="en",URI="audio-en.m3u8"
            #EXT-X-STREAM-INF:BANDWIDTH=900000,RESOLUTION=854x480,AUDIO="aud"
            480.m3u8
            """.trimIndent()
        val varian = """
            #EXTM3U
            #EXTINF:1.0,
            v0.ts
            #EXTINF:1.0,
            v1.ts
            #EXT-X-ENDLIST
            """.trimIndent()
        val audio = """
            #EXTM3U
            #EXTINF:1.0,
            a0.ts
            #EXTINF:1.0,
            a1.ts
            #EXT-X-ENDLIST
            """.trimIndent()
        val server = ServerUji(mapOf(
            "/master.m3u8" to master.toByteArray(),
            "/480.m3u8" to varian.toByteArray(),
            "/audio-ja.m3u8" to audio.toByteArray(),
            "/audio-en.m3u8" to audio.toByteArray(),
            "/v0.ts" to segmen[0], "/v1.ts" to segmen[1],
            "/a0.ts" to segmen[0], "/a1.ts" to segmen[1],
        )).mulai()
        try {
            val basis = "http://127.0.0.1:${server.port}"
            val calon = Calon(url = "$basis/master.m3u8", referer = "",
                label = "Sub", tinggi = 480, kualitas = listOf(480),
                bersih = true, selaras = true)
            val folder = File(ctx.cacheDir, "uji-audio-terpisah")
                .apply { deleteRecursively(); mkdirs() }
            val videoPart = File(folder, "video.part")
            val audioPart = File(folder, "audio.part")
            // Jeda saat audio mulai: video utuh, audio indeks 1.
            val indeksAudio = AtomicInteger(0)
            var jeda = false
            try {
                runBlocking {
                    MesinUnduh.unduh(Katalog.http, calon, 480, videoPart,
                        mulaiIndeks = 0, totalSegmenDiketahui = 0,
                        kontrol = {
                            if (indeksAudio.get() >= 1)
                                KontrolUnduh.JEDA
                            else KontrolUnduh.LANJUT
                        },
                        onProgres = {
                            indeksAudio.set(it.indeksAudio)
                        },
                        berkasAudioSebagian = audioPart,
                        bahasaAudio = "ja")
                }
                fail("unduhan audio seharusnya jeda")
            } catch (e: JedaUnduh) {
                jeda = true
            }
            assertTrue(jeda)
            assertArrayEquals(tsUtuh, videoPart.readBytes())
            assertEquals(segmen[0].size.toLong(), audioPart.length())
            catat("jeda audio terpisah lulus")
            // Lanjut audio saja dari indeks tersimpan.
            val hasil = runBlocking {
                MesinUnduh.unduh(Katalog.http, calon, 480, videoPart,
                    mulaiIndeks = 2, totalSegmenDiketahui = 2,
                    kontrol = { KontrolUnduh.LANJUT },
                    onProgres = { indeksAudio.set(it.indeksAudio) },
                    berkasAudioSebagian = audioPart,
                    bahasaAudio = "ja",
                    mulaiIndeksAudio = indeksAudio.get(),
                    totalSegmenAudioDiketahui = 2)
            }
            assertTrue(hasil.adaAudioTerpisah)
            assertEquals(2, hasil.totalSegmenAudio)
            assertArrayEquals(tsUtuh, audioPart.readBytes())
            catat("lanjut audio terpisah lulus")
            // Gabung putar video+audio: frame tampil, trek audio ada.
            val berkasVideo = File(folder, "video.ts")
            val berkasAudio = File(folder, "audio.ts")
            videoPart.renameTo(berkasVideo)
            audioPart.renameTo(berkasAudio)
            val siap = CountDownLatch(1)
            val galat = arrayOfNulls<String>(1)
            val adaTrekAudio = java.util.concurrent.atomic
                .AtomicBoolean(false)
            var player: ExoPlayer? = null
            instr.runOnMainSync {
                player = ExoPlayer.Builder(ctx).build().apply {
                    addListener(object : Player.Listener {
                        override fun onRenderedFirstFrame() {
                            siap.countDown()
                        }
                        override fun onTracksChanged(
                            tracks: androidx.media3.common.Tracks) {
                            if (tracks.groups.any {
                                    it.type == androidx.media3.common
                                        .C.TRACK_TYPE_AUDIO &&
                                        it.isSelected })
                                adaTrekAudio.set(true)
                        }
                        override fun onPlayerError(
                            error: androidx.media3.common
                                .PlaybackException) {
                            galat[0] = error.errorCodeName
                            siap.countDown()
                        }
                    })
                    setVideoSurface(android.view.Surface(
                        android.graphics.SurfaceTexture(0)))
                    val pabrik = ProgressiveMediaSource.Factory(
                        DefaultDataSource.Factory(ctx))
                    setMediaSource(MergingMediaSource(
                        pabrik.createMediaSource(MediaItem.fromUri(
                            "file://" + berkasVideo.absolutePath)),
                        pabrik.createMediaSource(MediaItem.fromUri(
                            "file://" + berkasAudio.absolutePath))))
                    prepare()
                    playWhenReady = true
                }
            }
            val tampil = siap.await(20, TimeUnit.SECONDS)
            // Beri waktu trek terbaca sesudah frame pertama.
            var tunggu = 0
            while (!adaTrekAudio.get() && tunggu < 50) {
                Thread.sleep(100); tunggu++
            }
            instr.runOnMainSync { player?.release() }
            assertTrue("frame gabungan tidak tampil: ${galat[0]}",
                tampil)
            assertNull(galat[0])
            assertTrue("trek audio gabungan tidak terpilih",
                adaTrekAudio.get())
            catat("gabung putar video+audio lulus")
            folder.deleteRecursively()
        } finally {
            server.berhenti()
        }
    }

    @Test
    fun muxSatuBerkasSubIdEnSatuSubDanTanpaSub() {
        val instr = InstrumentationRegistry.getInstrumentation()
        val ctx = instr.targetContext
        val tsUtuh = instr.context.assets.open("uji.ts")
            .use { it.readBytes() }
        val folder = File(ctx.cacheDir, "uji-mux")
            .apply { deleteRecursively(); mkdirs() }
        val video = File(folder, "video.ts").apply { writeBytes(tsUtuh) }
        val audio = File(folder, "audio.ts").apply { writeBytes(tsUtuh) }
        val subId = File(folder, "sub-id.vtt").apply {
            writeText("WEBVTT\n\n00:00:00.500 --> 00:00:02.000\n" +
                "Halo dunia\n\n00:00:02.500 --> 00:00:03.500\n" +
                "Baris kedua\n")
        }
        val subEn = File(folder, "sub-en.vtt").apply {
            writeText("WEBVTT\n\n00:00:00.500 --> 00:00:02.000\n" +
                "Hello world\n")
        }
        fun trek(berkas: File): List<Pair<String, String>> {
            val ex = android.media.MediaExtractor()
            ex.setDataSource(berkas.absolutePath)
            val hasil = (0 until ex.trackCount).map { i ->
                val f = ex.getTrackFormat(i)
                (f.getString(android.media.MediaFormat.KEY_MIME) ?: "") to
                    (runCatching {
                        f.getString(
                            android.media.MediaFormat.KEY_LANGUAGE)
                    }.getOrNull() ?: "")
            }
            ex.release()
            return hasil
        }
        fun kotakAtas(berkas: File): String {
            val raf = java.io.RandomAccessFile(berkas, "r")
            val hasil = mutableListOf<String>()
            var pos = 0L
            while (pos + 8 <= raf.length()) {
                raf.seek(pos)
                val ukuran = raf.readInt().toLong() and 0xFFFFFFFFL
                val jenis = ByteArray(4); raf.readFully(jenis)
                hasil += String(jenis, Charsets.US_ASCII) +
                    "@" + pos + "+" + ukuran
                if (ukuran < 8) break
                pos += ukuran
            }
            raf.close()
            return berkas.length().toString() + "B " +
                hasil.joinToString(",")
        }
        // Tanpa sub dulu: buktikan mux video+audio polos sehat.
        val hasilPolos = File(folder, "hasil-polos.mp4")
        assertNull(MuxMp4.gabung(video, audio, emptyList(),
            hasilPolos))
        assertTrue("mux polos trek: " + trek(hasilPolos) +
            " kotak: " + kotakAtas(hasilPolos),
            trek(hasilPolos).any { it.first.startsWith("video/") })
        // ID + EN tertanam.
        val hasilDua = File(folder, "hasil-dua.mp4")
        val galatDua = MuxMp4.gabung(video, audio, listOf(
            MuxMp4.SubTanam("id", subId),
            MuxMp4.SubTanam("en", subEn)), hasilDua)
        assertNull("mux ID+EN gagal: $galatDua", galatDua)
        val trekDua = trek(hasilDua)
        catat("trek hasil ID+EN: $trekDua")
        assertTrue("trek video hilang: $trekDua kotak: " +
                kotakAtas(hasilDua),
            trekDua.any { it.first.startsWith("video/") })
        assertTrue("trek audio hilang: $trekDua",
            trekDua.any { it.first.startsWith("audio/") })
        val trekSub = trekDua.filter {
            it.first.contains("tx3g") || it.first.contains("text") }
        assertEquals("trek sub ID+EN: $trekDua", 2, trekSub.size)
        assertTrue("sub ind hilang: $trekSub",
            trekSub.any { it.second == "ind" })
        assertTrue("sub eng hilang: $trekSub",
            trekSub.any { it.second == "eng" })
        val cuesId = MuxMp4.bacaSubTertanam(ctx,
            "file://" + hasilDua.absolutePath, "id")
        assertEquals("cue ID tertanam: $cuesId", 2, cuesId.size)
        assertEquals("Halo dunia", cuesId[0].teks)
        assertEquals(500L, cuesId[0].mulaiMs)
        val cuesEn = MuxMp4.bacaSubTertanam(ctx,
            "file://" + hasilDua.absolutePath, "en")
        assertEquals("cue EN tertanam: $cuesEn", 1, cuesEn.size)
        assertEquals("Hello world", cuesEn[0].teks)
        catat("mux satu berkas ID+EN lulus")
        // Satu sub saja.
        val hasilSatu = File(folder, "hasil-satu.mp4")
        assertNull(MuxMp4.gabung(video, audio, listOf(
            MuxMp4.SubTanam("id", subId)), hasilSatu))
        assertEquals(1, trek(hasilSatu).count {
            it.first.contains("tx3g") || it.first.contains("text") })
        catat("mux satu sub lulus")
        // Tanpa sub: hanya video+audio.
        val hasilTanpa = File(folder, "hasil-tanpa.mp4")
        assertNull(MuxMp4.gabung(video, audio, emptyList(), hasilTanpa))
        val trekTanpa = trek(hasilTanpa)
        assertTrue(trekTanpa.any { it.first.startsWith("video/") })
        assertTrue(trekTanpa.any { it.first.startsWith("audio/") })
        assertEquals(0, trekTanpa.count {
            it.first.contains("tx3g") || it.first.contains("text") })
        catat("mux tanpa sub lulus")
        // Hasil satu berkas benar diputar Media3.
        val siap = CountDownLatch(1)
        val galat = arrayOfNulls<String>(1)
        var player: ExoPlayer? = null
        instr.runOnMainSync {
            player = ExoPlayer.Builder(ctx).build().apply {
                addListener(object : Player.Listener {
                    override fun onRenderedFirstFrame() {
                        siap.countDown()
                    }
                    override fun onPlayerError(
                        error: androidx.media3.common
                            .PlaybackException) {
                        galat[0] = error.errorCodeName
                        siap.countDown()
                    }
                })
                setVideoSurface(android.view.Surface(
                    android.graphics.SurfaceTexture(0)))
                setMediaSource(DefaultMediaSourceFactory(
                    DefaultDataSource.Factory(ctx))
                    .createMediaSource(MediaItem.fromUri(
                        "file://" + hasilDua.absolutePath)))
                prepare()
                playWhenReady = true
            }
        }
        val tampil = siap.await(20, TimeUnit.SECONDS)
        instr.runOnMainSync { player?.release() }
        assertTrue("frame hasil mux tidak tampil: ${galat[0]}", tampil)
        assertNull(galat[0])
        catat("putar hasil mux satu berkas lulus")
        folder.deleteRecursively()
    }

    @Test
    fun uraiRendisiSesudahVarianCropDanBahasaSalah() {
        // Penyedia menulis EXT-X-MEDIA sesudah STREAM-INF:
        // audio terpisah tetap harus terbaca.
        val master = UraiHls.urai(
            """
            #EXTM3U
            #EXT-X-STREAM-INF:BANDWIDTH=900000,RESOLUTION=854x480,AUDIO="aud"
            480.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=4500000,RESOLUTION=1920x816,AUDIO="aud"
            1080crop.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=2000000,NAME="720p",AUDIO="aud"
            720nama.m3u8
            #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="aud",NAME="English",LANGUAGE="en",URI="audio-en.m3u8"
            """.trimIndent(), "https://gudang.example/master.m3u8")
        assertEquals(3, master.varian.size)
        assertTrue(master.varian.all { it.audioTerpisah })
        assertEquals("https://gudang.example/1080crop.m3u8",
            UraiHls.pilihVarian(master.varian, 1080)?.url)
        assertEquals("https://gudang.example/720nama.m3u8",
            UraiHls.pilihVarian(master.varian, 720)?.url)
        assertEquals(480, UraiHls.kelasKualitas(854, 360))
        assertEquals(360, UraiHls.kelasKualitas(640, 360))
        // Hanya audio Inggris tersedia, minta Jepang = null
        // (gagal jelas), bukan audio bahasa salah diam-diam.
        assertNull(UraiHls.pilihRendisiAudio(
            master.varian[0].rendisiAudio, "ja"))
        assertEquals("en", UraiHls.pilihRendisiAudio(
            master.varian[0].rendisiAudio, "en")?.bahasa)
        // Regresi Black Clover 480p: master hanya 360p/240p
        // tidak boleh dipilih untuk pilihan 480p.
        val rendah = UraiHls.urai(
            """
            #EXTM3U
            #EXT-X-STREAM-INF:BANDWIDTH=600000,RESOLUTION=640x360
            360.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=300000,RESOLUTION=426x240
            240.m3u8
            """.trimIndent(), "https://gudang.example/master.m3u8")
        assertNull("480p tidak boleh jatuh ke 360p/240p",
            UraiHls.pilihVarian(rendah.varian, 480))
        assertEquals(360, rendah.varian[0].kelasKualitas)
        assertEquals(0, rendah.varian[1].kelasKualitas)
        assertEquals(360,
            UraiHls.pilihVarian(rendah.varian, 360)?.tinggi)
        // Varian berlabel NAME 480p tetapi RESOLUTION 640x360
        // juga ditolak: resolusi nyata menang atas label.
        val labelBohong = UraiHls.urai(
            """
            #EXTM3U
            #EXT-X-STREAM-INF:BANDWIDTH=600000,RESOLUTION=640x360,NAME="480p"
            bohong.m3u8
            """.trimIndent(), "https://gudang.example/master.m3u8")
        assertNull(UraiHls.pilihVarian(labelBohong.varian, 480))
        catat("rendisi sesudah varian + crop + bahasa salah lulus")
    }

    @Test
    fun muxVerifikasiResolusiAudioDanTranscode() {
        val instr = InstrumentationRegistry.getInstrumentation()
        val ctx = instr.targetContext
        val folder = File(ctx.cacheDir, "uji-verifikasi")
            .apply { deleteRecursively(); mkdirs() }
        fun salinAsset(nama: String): File {
            val tujuan = File(folder, nama)
            instr.context.assets.open(nama).use { masuk ->
                tujuan.outputStream().use { masuk.copyTo(it) }
            }
            return tujuan
        }
        // 480 AAC lulus gerbang 480, gagal gerbang 720.
        val aac = salinAsset("uji480-aac.ts")
        val hasilAac = File(folder, "hasil-aac.mp4")
        assertNull(MuxMp4.gabung(aac, null, emptyList(), hasilAac,
            kualitasMau = 480, subMau = emptyList()))
        val probeAac = MuxMp4.probe(hasilAac)
        assertEquals(854, probeAac?.lebar)
        assertEquals(480, probeAac?.tinggi)
        assertTrue(probeAac!!.mimeAudio.contains("mp4a"))
        val hasilSalah = File(folder, "hasil-salah.mp4")
        val galatSalah = MuxMp4.gabung(aac, null, emptyList(),
            hasilSalah, kualitasMau = 720, subMau = emptyList())
        assertTrue("kualitas salah harus gagal: $galatSalah",
            galatSalah != null && galatSalah.kunci in setOf(
                "galat_resolusi_sumber", "galat_resolusi_hasil"))
        assertFalse(hasilSalah.exists())
        // Video bisu tidak pernah jadi sukses.
        val bisu = salinAsset("uji480-bisu.ts")
        val hasilBisu = File(folder, "hasil-bisu.mp4")
        val galatBisu = MuxMp4.gabung(bisu, null, emptyList(),
            hasilBisu, kualitasMau = 480, subMau = emptyList())
        assertTrue("video bisu harus gagal: $galatBisu",
            galatBisu != null &&
                galatBisu.kunci.contains("audio"))
        assertFalse(hasilBisu.exists())
        catat("gerbang resolusi + bisu lulus")
        // AC3/EAC3/Opus: sukses wajib AAC terbukti probe;
        // decoder tidak ada di emulator = gagal jelas dan
        // tidak ada berkas hasil bisu tertinggal.
        for (nama in listOf("uji480-ac3.ts", "uji480-eac3.ts",
                "uji480-opus.mkv")) {
            val sumber = salinAsset(nama)
            val hasil = File(folder, "hasil-$nama.mp4")
            val galat = MuxMp4.gabung(sumber, null, emptyList(),
                hasil, kualitasMau = 480, subMau = emptyList())
            if (galat == null) {
                val probe = MuxMp4.probe(hasil)
                assertEquals("$nama lebar", 854, probe?.lebar)
                assertEquals("$nama tinggi", 480, probe?.tinggi)
                assertTrue("$nama audio harus AAC: $probe",
                    probe!!.mimeAudio.contains("mp4a"))
                catat("$nama transcode AAC lulus: ${probe.labelAudio}")
            } else {
                assertFalse("$nama gagal tetapi berkas tertinggal",
                    hasil.exists())
                assertTrue("$nama galat tidak jelas: $galat",
                    galat.kunci.contains("aac") ||
                        galat.kunci.contains("audio") ||
                        galat.kunci.contains("decoder"))
                catat("$nama gagal jelas di emulator: $galat")
            }
        }
        // Nama hasil memakai kualitas aktual terverifikasi.
        val item = ItemUnduhan(id = 1, episode = 1,
            judul = "Black Clover Season 2", kualitas = 480,
            audio = "ja", subPilihan = "id+en",
            subBahasa = listOf("id", "en"),
            kualitasAktual = 480, lebarAktual = 854,
            tinggiAktual = 480, audioAktual = "AAC 2ch")
        assertEquals(
            "Black Clover Season 2 Episode 1 480p Audio JA Sub ID+EN.mp4",
            com.animekit.app.data.PengelolaUnduhan
                .namaHasilUnduhan(item))
        val pulih = ItemUnduhan.dariJson(item.keJson())
        assertEquals(480, pulih.kualitasAktual)
        assertEquals("AAC 2ch", pulih.audioAktual)
        folder.deleteRecursively()
    }
}

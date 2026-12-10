package com.mkvplay.app.tg

import kotlinx.coroutines.runBlocking
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import kotlin.math.min

/**
 * Server HTTP kecil di dalam aplikasi (127.0.0.1, port acak) yang melayani
 * permintaan Range mpv dari unduhan rentang TDLib.
 *
 * Pola ini jembatan kita yang dipindah ke dalam HP: mpv tetap pemutar yang
 * sama, sumber byte-nya kanal gudang lewat akun penonton sendiri.
 *
 * Beberapa permintaan Range BERSAMAAN dilayani (mpv membuka beberapa
 * aliran): tiap sambungan HTTP berjalan di utasnya sendiri. Unduhan
 * TDLib-nya sendiri diserialkan satu kunci karena TDLib hanya menampung
 * satu DownloadFile tertunda per berkas — tetapi TDLib mengunduh potongan
 * berkas secara sejajar di dalamnya, dan penulisan ke soket terjadi di
 * luar kunci supaya aliran lain tidak ikut menunggu.
 */
class ServerLokal(private val klien: KlienTelegram) {

    private data class BerkasTerdaftar(
        val fileId: Int,
        val ukuran: Long,
        val namaBerkas: String,
    )

    private val terdaftar = ConcurrentHashMap<String, BerkasTerdaftar>()
    private val kunciUnduh = ReentrantLock()
    private val acak = SecureRandom()

    @Volatile
    private var serverSocket: ServerSocket? = null

    @Volatile
    var port: Int = -1
        private set

    /** Hidupkan server (sekali). Mengembalikan port yang dipakai. */
    @Synchronized
    fun mulai(): Int {
        serverSocket?.let { return port }
        val ss = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        serverSocket = ss
        port = ss.localPort
        val kolam = Executors.newCachedThreadPool { r ->
            Thread(r, "server-lokal").apply { isDaemon = true }
        }
        Thread({
            while (!ss.isClosed) {
                val soket = try {
                    ss.accept()
                } catch (e: IOException) {
                    break
                }
                kolam.execute { layani(soket) }
            }
        }, "server-lokal-terima").apply { isDaemon = true }.start()
        return port
    }

    /**
     * Daftarkan satu episode untuk diputar dan kembalikan alamat lokalnya.
     * Token acak per pendaftaran supaya alamat tidak bisa ditebak aplikasi
     * lain di HP yang sama.
     */
    fun daftarkan(episode: EpisodeGudang): String {
        mulai()
        val token = ByteArray(12).also { acak.nextBytes(it) }
            .joinToString("") { "%02x".format(it) }
        terdaftar[token] = BerkasTerdaftar(episode.fileId, episode.ukuran, episode.namaBerkas)
        return "http://127.0.0.1:$port/putar/$token"
    }

    private fun layani(soket: Socket) {
        try {
            soket.soTimeout = 120_000
            val masuk = BufferedInputStream(soket.getInputStream())
            val keluar = BufferedOutputStream(soket.getOutputStream())

            val barisPermintaan = bacaBaris(masuk) ?: return
            val bagian = barisPermintaan.split(' ')
            if (bagian.size < 2) return
            val metode = bagian[0].uppercase()
            val jalur = bagian[1]

            var range: String? = null
            while (true) {
                val baris = bacaBaris(masuk) ?: break
                if (baris.isEmpty()) break
                val titikDua = baris.indexOf(':')
                if (titikDua > 0 &&
                    baris.substring(0, titikDua).trim().equals("Range", ignoreCase = true)
                ) {
                    range = baris.substring(titikDua + 1).trim()
                }
            }

            val token = jalur.substringAfter("/putar/", "").substringBefore('?')
            val berkas = terdaftar[token]
            if (berkas == null || (metode != "GET" && metode != "HEAD")) {
                tulisKepala(keluar, 404, "Not Found", 0, null, berkas?.namaBerkas)
                keluar.flush()
                return
            }

            val ukuran = berkas.ukuran
            var awal = 0L
            var akhir = ukuran - 1
            var parsial = false
            if (range != null && range.startsWith("bytes=")) {
                val spec = range.removePrefix("bytes=").substringBefore(',')
                val pisah = spec.split('-', limit = 2)
                if (pisah.size == 2) {
                    val a = pisah[0].trim()
                    val b = pisah[1].trim()
                    when {
                        a.isNotEmpty() -> {
                            awal = a.toLongOrNull() ?: 0L
                            akhir = if (b.isNotEmpty()) {
                                min(b.toLongOrNull() ?: akhir, ukuran - 1)
                            } else {
                                ukuran - 1
                            }
                            parsial = true
                        }
                        b.isNotEmpty() -> {
                            // bytes=-N : N byte terakhir (ekor berkas/cues MKV).
                            val n = b.toLongOrNull() ?: 0L
                            awal = maxOf(0L, ukuran - n)
                            akhir = ukuran - 1
                            parsial = true
                        }
                    }
                }
            }
            if (awal > akhir || awal >= ukuran) {
                tulisKepala(keluar, 416, "Range Not Satisfiable", 0, "bytes */$ukuran", berkas.namaBerkas)
                keluar.flush()
                return
            }

            val panjang = akhir - awal + 1
            if (parsial) {
                tulisKepala(
                    keluar, 206, "Partial Content", panjang,
                    "bytes $awal-$akhir/$ukuran", berkas.namaBerkas,
                )
            } else {
                tulisKepala(keluar, 200, "OK", panjang, null, berkas.namaBerkas)
            }
            keluar.flush()
            if (metode == "HEAD") return

            // Alirkan badan: potongan pertama kecil supaya byte pertama
            // cepat sampai, lalu membesar sampai 1 MB (dulu 2 MB —
            // potongan besar sesudah geser lebih lama tibanya di
            // koneksi lambat). Unduhan diserialkan kunci; penulisan
            // soket di luar kunci.
            var pos = awal
            var potongan = 256L * 1024
            while (pos <= akhir) {
                val len = min(potongan, akhir - pos + 1)
                val byte = kunciUnduh.withLock {
                    val path = runBlocking {
                        klien.unduhRentang(berkas.fileId, pos, len)
                    }
                    if (path.isBlank()) throw IOException("path berkas lokal kosong")
                    RandomAccessFile(File(path), "r").use { raf ->
                        val buf = ByteArray(len.toInt())
                        raf.seek(pos)
                        var terbaca = 0
                        while (terbaca < buf.size) {
                            val n = raf.read(buf, terbaca, buf.size - terbaca)
                            if (n < 0) break
                            terbaca += n
                        }
                        if (terbaca == buf.size) buf else buf.copyOf(terbaca)
                    }
                }
                if (byte.isEmpty()) break
                keluar.write(byte)
                keluar.flush()
                pos += byte.size
                if (potongan < 1L * 1024 * 1024) potongan *= 2
            }
        } catch (e: Exception) {
            // mpv menutup sambungan di tengah (seek/jeda) itu normal.
        } finally {
            runCatching { soket.close() }
        }
    }

    private fun tulisKepala(
        keluar: BufferedOutputStream,
        kode: Int,
        teks: String,
        panjang: Long,
        contentRange: String?,
        namaBerkas: String?,
    ) {
        val tipe = when {
            namaBerkas?.endsWith(".mp4", true) == true -> "video/mp4"
            else -> "video/x-matroska"
        }
        val sb = StringBuilder()
        sb.append("HTTP/1.1 $kode $teks\r\n")
        sb.append("Content-Type: $tipe\r\n")
        sb.append("Content-Length: $panjang\r\n")
        sb.append("Accept-Ranges: bytes\r\n")
        if (contentRange != null) sb.append("Content-Range: $contentRange\r\n")
        sb.append("Connection: close\r\n")
        sb.append("\r\n")
        keluar.write(sb.toString().toByteArray(Charsets.US_ASCII))
    }

    private fun bacaBaris(masuk: BufferedInputStream): String? {
        val sb = StringBuilder()
        var sebelumnya = -1
        while (true) {
            val c = masuk.read()
            if (c < 0) return if (sb.isEmpty()) null else sb.toString()
            if (c == '\n'.code) {
                if (sebelumnya == '\r'.code && sb.isNotEmpty()) {
                    sb.deleteCharAt(sb.length - 1)
                }
                return sb.toString()
            }
            sb.append(c.toChar())
            sebelumnya = c
            if (sb.length > 8192) return sb.toString()
        }
    }
}

package com.animekit.app.data

import com.animekit.app.pemutar.CueSub
import com.animekit.app.pemutar.Subtitel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.util.concurrent.ConcurrentHashMap
import java.net.URI
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.coroutines.coroutineContext

/**
 * Mesin unduhan HLS pola CloudStream yang disesuaikan Animekit:
 * segmen diambil 3 sambungan paralel, ditulis urut ke satu berkas,
 * indeks segmen terakhir yang tertulis jadi titik lanjut. Tautan
 * stream TIDAK pernah disimpan: lanjut selalu memakai calon segar
 * dari server penyiap, yang disimpan hanya indeks segmennya.
 */


/** Jeda diminta penonton atau Wi-Fi hilang: berkas sebagian tetap. */
class JedaUnduh(val karenaWifi: Boolean = false) : Exception("jeda")

/** Batal diminta penonton: pengelola membersihkan berkas sebagian. */
class BatalUnduh : Exception("batal")

enum class KontrolUnduh { LANJUT, JEDA, JEDA_WIFI, BATAL }

data class RendisiAudio(
    val grup: String,
    val nama: String,
    val bahasa: String,
    val url: String,
    val bawaan: Boolean = false,
    val pilihOtomatis: Boolean = false,
)

data class VarianHls(
    val url: String,
    val tinggi: Int,
    val bandwidth: Long,
    val audioTerpisah: Boolean = false,
    val audioGrup: String? = null,
    val rendisiAudio: List<RendisiAudio> = emptyList(),
    val lebar: Int = 0,
    val nama: String = "",
    val codecs: String = "",
) {
    /** Kelas 480/720/1080 dari resolusi nyata (crop lebar ikut). */
    val kelasKualitas: Int get() =
        UraiHls.kelasKualitas(lebar, tinggi, nama)
}

data class SegmenHls(
    val url: String,
    val durasi: Double,
    // Rentang byte (offset, panjang); null = seluruh berkas segmen.
    val rentang: Pair<Long, Long>? = null,
    val kunciUrl: String? = null,
    val iv: ByteArray? = null,
    val urutanMedia: Long = 0,
)

data class DaftarPutarHls(
    val varian: List<VarianHls> = emptyList(),
    val segmen: List<SegmenHls> = emptyList(),
    val petaInit: String? = null,
    val rentangInit: Pair<Long, Long>? = null,
    val durasiTotal: Double = 0.0,
    val enkripsiTakDidukung: Boolean = false,
    val rendisiAudio: List<RendisiAudio> = emptyList(),
    // Init terenkripsi AES-128 (EXT-X-KEY sebelum EXT-X-MAP).
    val kunciInit: String? = null,
    val ivInit: ByteArray? = null,
    // Lebih dari satu init berbeda: tidak bisa digabung jadi
    // satu berkas fMP4.
    val initGanda: Boolean = false,
)

object UraiHls {
    fun gabung(basis: String, relatif: String): String {
        val r = relatif.trim()
        if (r.startsWith("http://") || r.startsWith("https://")) return r
        return runCatching { URI(basis).resolve(r).toString() }
            .getOrDefault(basis.substringBeforeLast("/") + "/" + r)
    }

    private fun atribut(baris: String, nama: String): String? {
        // Atribut HLS: NAMA=nilai atau NAMA="nilai, berkoma".
        val pola = Regex("""(?:^|[:,])""" + Regex.escape(nama) +
            """=(?:"([^"]*)"|([^,]*))""")
        val m = pola.find(baris) ?: return null
        return (m.groupValues[1].ifEmpty { m.groupValues[2] }).trim()
    }

    private fun rentangByte(nilai: String?, akhirSebelum: Long): Pair<Long, Long>? {
        if (nilai.isNullOrBlank()) return null
        val potong = nilai.split("@")
        val panjang = potong[0].trim().toLongOrNull() ?: return null
        val offset = potong.getOrNull(1)?.trim()?.toLongOrNull()
            ?: akhirSebelum
        return offset to panjang
    }

    fun urai(teks: String, basisUrl: String,
             kunciPlaylist: String = ""): DaftarPutarHls {
        val bersih = Sumber.bukaPlaylist(teks, kunciPlaylist)
        if (!bersih.contains("#EXTM3U"))
            throw GalatUnduh("galat_daftar_putar")
        val varian = mutableListOf<VarianHls>()
        val segmen = mutableListOf<SegmenHls>()
        // Rendisi audio terpisah EXT-X-MEDIA TYPE=AUDIO: grup,
        // bahasa, dan URI daftar putar audionya sendiri.
        val rendisiAudio = mutableListOf<RendisiAudio>()
        var petaInit: String? = null
        var rentangInit: Pair<Long, Long>? = null
        var kunciInit: String? = null
        var ivInit: ByteArray? = null
        var initGanda = false
        var urutanMedia = 0L
        var durasiBerikut = 0.0
        var rentangBerikut: String? = null
        var kunciUrl: String? = null
        var iv: ByteArray? = null
        var enkripsiTakDidukung = false
        var akhirRentang = 0L
        var urlRentangTerakhir = ""
        var varianMenunggu: VarianHls? = null
        for (mentah in bersih.lines()) {
            val baris = mentah.trim()
            if (baris.isEmpty()) continue
            when {
                baris.startsWith("#EXT-X-MEDIA:") -> {
                    if (atribut(baris, "TYPE") == "AUDIO") {
                        val grup = atribut(baris, "GROUP-ID") ?: ""
                        val uri = atribut(baris, "URI")
                        if (grup.isNotEmpty() && !uri.isNullOrBlank())
                            rendisiAudio += RendisiAudio(
                                grup = grup,
                                nama = atribut(baris, "NAME") ?: "",
                                bahasa = atribut(baris, "LANGUAGE") ?: "",
                                url = gabung(basisUrl, uri),
                                bawaan = atribut(baris, "DEFAULT")
                                    ?.equals("YES", true) == true,
                                pilihOtomatis = atribut(baris, "AUTOSELECT")
                                    ?.equals("YES", true) == true)
                    }
                }
                baris.startsWith("#EXT-X-STREAM-INF:") -> {
                    val resolusi = atribut(baris, "RESOLUTION") ?: ""
                    val lebar = resolusi.substringBefore("x", "")
                        .toIntOrNull() ?: 0
                    val tinggi = resolusi.substringAfter("x", "")
                        .toIntOrNull() ?: 0
                    val bandwidth = (atribut(baris, "AVERAGE-BANDWIDTH")
                        ?: atribut(baris, "BANDWIDTH"))
                        ?.toLongOrNull() ?: 0L
                    varianMenunggu = VarianHls(
                        url = "", tinggi = tinggi,
                        bandwidth = bandwidth,
                        audioGrup = atribut(baris, "AUDIO"),
                        lebar = lebar,
                        nama = atribut(baris, "NAME") ?: "",
                        codecs = atribut(baris, "CODECS") ?: "")
                }
                baris.startsWith("#EXT-X-MEDIA-SEQUENCE:") ->
                    urutanMedia = baris.substringAfter(":").trim()
                        .toLongOrNull() ?: 0L
                baris.startsWith("#EXT-X-MAP:") -> {
                    val urlInit = atribut(baris, "URI")
                        ?.let { gabung(basisUrl, it) } ?: continue
                    val rentang = rentangByte(atribut(baris, "BYTERANGE"), 0L)
                    if (segmen.isNotEmpty() &&
                        (urlInit != petaInit || rentang != rentangInit))
                        initGanda = true
                    if (petaInit == null || segmen.isEmpty()) {
                        petaInit = urlInit
                        rentangInit = rentang
                        kunciInit = kunciUrl
                        ivInit = iv ?: kunciUrl?.let {
                            MesinUnduh.ivDariUrutan(urutanMedia) }
                    }
                }
                baris.startsWith("#EXT-X-KEY:") -> {
                    when (atribut(baris, "METHOD")?.uppercase()) {
                        "NONE", null -> { kunciUrl = null; iv = null }
                        "AES-128" -> {
                            kunciUrl = atribut(baris, "URI")
                                ?.let { gabung(basisUrl, it) }
                            iv = atribut(baris, "IV")?.let { heksKeByte(it) }
                        }
                        else -> enkripsiTakDidukung = true
                    }
                }
                baris.startsWith("#EXT-X-BYTERANGE:") ->
                    rentangBerikut = baris.substringAfter(":").trim()
                baris.startsWith("#EXTINF:") ->
                    durasiBerikut = baris.substringAfter(":")
                        .substringBefore(",").trim().toDoubleOrNull() ?: 0.0
                baris.startsWith("#") -> Unit
                else -> {
                    val url = gabung(basisUrl, baris)
                    val v = varianMenunggu
                    if (v != null) {
                        // Rendisi audio diisi sesudah seluruh master
                        // terbaca: sebagian penyedia menulis
                        // EXT-X-MEDIA sesudah EXT-X-STREAM-INF, dan
                        // urutan itu dulu membuat audio terpisah
                        // tidak terbaca lalu video bisu terunduh.
                        varian += v.copy(url = url)
                        varianMenunggu = null
                    } else {
                        val akhir = if (url == urlRentangTerakhir)
                            akhirRentang else 0L
                        val rentang = rentangByte(rentangBerikut, akhir)
                        if (rentang != null) {
                            akhirRentang = rentang.first + rentang.second
                            urlRentangTerakhir = url
                        }
                        segmen += SegmenHls(url, durasiBerikut, rentang,
                            kunciUrl, iv, urutanMedia)
                        urutanMedia++
                        durasiBerikut = 0.0
                        rentangBerikut = null
                    }
                }
            }
        }
        val varianLengkap = varian.map { v ->
            val rendisiGrup = rendisiAudio.filter {
                it.grup == v.audioGrup }
            v.copy(audioTerpisah = rendisiGrup.isNotEmpty(),
                rendisiAudio = rendisiGrup)
        }
        return DaftarPutarHls(varianLengkap, segmen, petaInit,
            rentangInit, segmen.sumOf { it.durasi },
            enkripsiTakDidukung, rendisiAudio,
            kunciInit, ivInit, initGanda)
    }

    fun heksKeByte(heks: String): ByteArray? {
        var s = heks.trim().lowercase()
        if (s.startsWith("0x")) s = s.substring(2)
        if (s.length % 2 == 1) s = "0$s"
        if (s.isEmpty() || s.any { it !in '0'..'9' && it !in 'a'..'f' })
            return null
        val hasil = ByteArray(16)
        val mentah = ByteArray(s.length / 2) {
            s.substring(it * 2, it * 2 + 2).toInt(16).toByte()
        }
        // IV HLS selalu 128 bit; nilai pendek diisi nol di depan.
        mentah.copyInto(hasil, 16 - minOf(16, mentah.size),
            maxOf(0, mentah.size - 16))
        return hasil
    }

    /**
     * Kelas kualitas dari resolusi nyata. Tinggi persis menang;
     * crop lebar (1920x816, 1280x544, 854x360) dihitung dari
     * lebar 16:9 dan hanya masuk kelas bila efektifnya dekat
     * standar (toleransi +-8 persen). Tanpa RESOLUTION, NAME
     * "720p" yang eksplisit boleh dipakai. Selain itu 0 =
     * tidak diketahui, tidak pernah ditebak.
     */
    fun kelasKualitas(lebar: Int, tinggi: Int,
                      nama: String = ""): Int {
        // Efektif dari lebar menang atas tinggi persis:
        // crop 854x360 adalah kelas 480, bukan 360.
        val efektif = maxOf(tinggi, lebar * 9 / 16)
        for (standar in listOf(1080, 720, 480, 360)) {
            if (efektif in (standar * 92 / 100)..(standar * 108 / 100))
                return standar
        }
        // NAME hanya dipakai bila RESOLUTION benar tidak ada.
        // Label "480p" pada resolusi nyata 640x360 adalah label
        // bohong dan tidak boleh mengalahkan resolusi nyata.
        if (lebar > 0 || tinggi > 0) return 0
        val dariNama = Regex("(360|480|720|1080)p")
            .find(nama.lowercase())?.groupValues?.get(1)?.toIntOrNull()
        return dariNama ?: 0
    }

    /**
     * Varian persis kelas kualitas pilihan, bandwidth terbesar
     * bila ada beberapa varian sekelas. Tidak ada = null,
     * pemanggil wajib gagal jelas; tidak pernah turun diam-diam
     * dan tidak percaya label calon untuk varian tanpa
     * RESOLUTION/NAME.
     */
    fun pilihVarian(varian: List<VarianHls>, kualitas: Int,
                    tinggiCalon: Int = 0): VarianHls? =
        // H.264 dulu (paling aman di galeri/media sosial), lalu
        // codec tak disebut, baru HEVC/AV1; setara = bitrate.
        varian.filter { it.kelasKualitas == kualitas }
            .maxWithOrNull(compareBy<VarianHls> {
                when {
                    "avc" in it.codecs.lowercase() -> 2
                    it.codecs.isBlank() -> 1
                    else -> 0
                }
            }.thenBy { it.bandwidth })

    /** Samakan kode bahasa audio: ja/jpn/Japanese, en/eng/English. */
    fun normalisasiBahasaAudio(bahasa: String): String =
        when (bahasa.trim().lowercase()) {
            "ja", "jpn", "japanese", "jepang" -> "ja"
            "en", "eng", "english", "inggris" -> "en"
            else -> bahasa.trim().lowercase()
        }

    /**
     * Rendisi audio grup varian terpilih untuk bahasa penonton.
     * Bahasa persis dulu, lalu DEFAULT, AUTOSELECT, pertama.
     * Rendisi tanpa LANGUAGE dianggap bahasa bawaan grupnya.
     */
    fun pilihRendisiAudio(rendisi: List<RendisiAudio>,
                          bahasaMau: String): RendisiAudio? {
        if (rendisi.isEmpty()) return null
        val mau = normalisasiBahasaAudio(bahasaMau)
        val persis = rendisi.firstOrNull {
            normalisasiBahasaAudio(it.bahasa) == mau }
        if (persis != null) return persis
        // Rendisi tanpa LANGUAGE dianggap bawaan grupnya. Bila
        // semua rendisi menyatakan bahasa lain, jangan ambil
        // audio bahasa yang salah diam-diam: null = gagal jelas.
        return rendisi.firstOrNull { it.bahasa.isBlank() && it.bawaan }
            ?: rendisi.singleOrNull { it.bahasa.isBlank() }
    }

    /** Perkiraan ukuran dari bandwidth varian dan durasi episode. */
    fun perkiraanByte(bandwidth: Long, durasiDetik: Double,
                      kualitas: Int): Long {
        val bps = if (bandwidth > 0) bandwidth else when (kualitas) {
            360 -> 600_000L
            480 -> 1_000_000L
            1080 -> 4_500_000L
            else -> 2_000_000L
        }
        val durasi = if (durasiDetik > 0) durasiDetik else 24.0 * 60
        return (bps * durasi / 8).toLong()
    }
}

data class ProgresMesin(
    val indeksSelesai: Int,
    val totalSegmen: Int,
    val byteSelesai: Long,
    val bytePerkiraan: Long,
    val kecepatanBps: Long,
    val sisaDetik: Long,
    // Titik lanjut per berkas: video dan audio terpisah.
    val indeksVideo: Int = 0,
    val totalVideo: Int = 0,
    val indeksAudio: Int = 0,
    val totalAudio: Int = 0,
    // Byte persis per berkas + sidik daftar: pasangan
    // (indeks, byte, sidik) yang tersimpan adalah bukti resume
    // aman; byte gabungan saja tidak cukup membedakan video/audio.
    val byteVideo: Long = 0,
    val byteAudio: Long = 0,
    val sidikVideo: String = "",
    val sidikAudio: String = "",
    // Identitas MP4 langsung; progres tidak boleh
    // mengosongkannya (resume beridentitas).
    val identitasMp4: IdentitasMp4 = IdentitasMp4(),
)

data class HasilMesin(
    val ekstensi: String,
    val totalSegmen: Int,
    val byteTotal: Long,
    val durasiDetik: Double,
    val ekstensiAudio: String = "",
    val totalSegmenAudio: Int = 0,
    val byteAudio: Long = 0,
    val adaAudioTerpisah: Boolean = false,
    val sidikVideo: String = "",
    val sidikAudio: String = "",
    val identitasMp4: IdentitasMp4 = IdentitasMp4(),
)

object MesinUnduh {
    private const val UA = "Mozilla/5.0 (Linux; Android 14) " +
        "AppleWebKit/537.36 (KHTML, like Gecko) " +
        "Chrome/149.0.0.0 Mobile Safari/537.36"
    const val SAMBUNGAN_SEGMEN = 3

    private fun permintaan(calon: Calon, url: String,
                           rentang: Pair<Long, Long>? = null,
                           mulaiDari: Long = -1): Request {
        val b = Request.Builder().url(url).header("User-Agent", UA)
        calon.headers.forEach { (k, v) -> b.header(k, v) }
        if (calon.headers.keys.none { it.equals("Referer", true) } &&
            calon.referer.isNotBlank())
            b.header("Referer", calon.referer)
        if (rentang != null) b.header("Range",
            "bytes=${rentang.first}-${rentang.first + rentang.second - 1}")
        else if (mulaiDari > 0) b.header("Range", "bytes=$mulaiDari-")
        return b.build()
    }

    /** Permintaan unduhan yang sedang jalan, supaya jeda/batal
     * bisa memutusnya tanpa menunggu segmen selesai. */
    private val panggilanAktif: MutableSet<okhttp3.Call> =
        java.util.Collections.newSetFromMap(
            java.util.concurrent.ConcurrentHashMap<okhttp3.Call, Boolean>())

    fun putus() = panggilanAktif.forEach { it.cancel() }

    private fun lemparBilaDihentikan(kontrol: (() -> KontrolUnduh)?) {
        when (kontrol?.invoke()) {
            KontrolUnduh.JEDA -> throw JedaUnduh()
            KontrolUnduh.JEDA_WIFI -> throw JedaUnduh(true)
            KontrolUnduh.BATAL -> throw BatalUnduh()
            else -> Unit
        }
    }

    /**
     * Ambil byte dengan coba lagi hanya untuk galat sementara
     * (jaringan, 408/425/429/5xx). Retry-After gudang dihormati,
     * [onGalatHttp] memberi tahu pengendali sambungan supaya
     * batas paralel turun saat 429/503 tanpa menunggu segmen ini
     * selesai dicoba ulang. Isi rentang byte divalidasi panjang
     * dan Content-Range-nya sebelum dikembalikan: jawaban pendek
     * atau untuk rentang lain tidak pernah ditulis ke berkas.
     */
    private fun ambilByte(http: OkHttpClient, calon: Calon, url: String,
                          rentang: Pair<Long, Long>? = null,
                          onGalatHttp: ((Int?) -> Unit)? = null,
                          kontrol: (() -> KontrolUnduh)? = null,
                          onUrlAkhir: ((String) -> Unit)? = null): ByteArray {
        var galatTerakhir: Exception? = null
        for (percobaan in 0 until KebijakanCobaLagi.MAKS_PERCOBAAN) {
            var kode: Int? = null
            var retryAfter: Long? = null
            val panggilan = http.newCall(permintaan(calon, url, rentang))
            try {
                if (kontrol != null) {
                    panggilanAktif.add(panggilan)
                    lemparBilaDihentikan(kontrol)
                }
                panggilan.execute().use { r ->
                        kode = r.code
                        if (r.code == 403 || r.code == 404 || r.code == 410)
                            throw GalatUnduh("galat_tautan_kedaluwarsa", r.code)
                        if (!r.isSuccessful) {
                            retryAfter = KebijakanCobaLagi
                                .retryAfterDetik(r.header("Retry-After"))
                            throw IOException("HTTP ${r.code}")
                        }
                        val isi = r.body?.bytes()
                            ?: throw IOException("empty")
                        if (rentang != null) {
                            if (!contentRangeCocok(
                                    r.header("Content-Range"), rentang))
                                throw IOException("content-range-beda")
                            return potongRentangSah(isi, rentang, r.code)
                                ?: throw IOException(
                                    "panjang-rentang-tidak-sah")
                        }
                        if (isi.isEmpty()) throw IOException("empty")
                        onUrlAkhir?.invoke(r.request.url.toString())
                        return isi
                    }
            } catch (e: GalatUnduh) {
                throw e
            } catch (e: JedaUnduh) {
                throw e
            } catch (e: BatalUnduh) {
                throw e
            } catch (e: Exception) {
                // Diputus oleh jeda/batal bukan galat jaringan.
                lemparBilaDihentikan(kontrol)
                galatTerakhir = e
                onGalatHttp?.invoke(kode)
                val terakhir = percobaan ==
                    KebijakanCobaLagi.MAKS_PERCOBAAN - 1
                if (terakhir || !KebijakanCobaLagi.sementara(kode))
                    break
                // Tidur backoff dipecah supaya jeda/batal penonton
                // tidak menunggu Retry-After panjang selesai.
                var sisaTidur = KebijakanCobaLagi.jedaMs(
                    kode, percobaan, retryAfter)
                while (sisaTidur > 0) {
                    when (kontrol?.invoke()) {
                        KontrolUnduh.JEDA -> throw JedaUnduh()
                        KontrolUnduh.JEDA_WIFI -> throw JedaUnduh(true)
                        KontrolUnduh.BATAL -> throw BatalUnduh()
                        else -> Unit
                    }
                    val potong = minOf(sisaTidur, 250L)
                    Thread.sleep(potong)
                    sisaTidur -= potong
                }
            } finally {
                panggilanAktif.remove(panggilan)
            }
        }
        throw GalatUnduh("galat_segmen",
            galatTerakhir?.message ?: "network")
    }

    /** Ambil lalu urai playlist. Basis URI relatif adalah URL
     *  SESUDAH alihan, bukan URL yang diminta. */
    private fun ambilDaftar(http: OkHttpClient, calon: Calon,
                            url: String): DaftarPutarHls {
        var basis = url
        val isi = ambilByte(http, calon, url,
            onUrlAkhir = { basis = it })
        return UraiHls.urai(String(isi, Charsets.UTF_8), basis,
            calon.kunciPlaylist)
    }

    /** Daftar varian + perkiraan ukuran calon ini, untuk dialog. */
    fun probeKualitas(http: OkHttpClient, calon: Calon,
                      durasiDetik: Int): Map<Int, Long> {
        if (calon.url.contains(".mp4")) {
            // MP4 langsung hanya ditawarkan bila metadata calon
            // menyatakan kelas itu; hasil akhir tetap diprobe
            // resolusi nyatanya sebelum disimpan sebagai sukses.
            val t = calon.tinggi.takeIf {
                it in listOf(360, 480, 720, 1080) &&
                    calon.kualitas == listOf(it) }
                ?: return emptyMap()
            return mapOf(t to UraiHls.perkiraanByte(0,
                durasiDetik.toDouble(), t))
        }
        val master = ambilDaftar(http, calon, calon.url)
        if (master.varian.isEmpty()) {
            // Playlist media langsung tanpa varian: hanya kelas
            // yang dinyatakan calon DAN ada di daftar kualitas
            // tervalidasi. Label saja tidak cukup.
            val t = calon.tinggi.takeIf {
                it in listOf(360, 480, 720, 1080) &&
                    calon.kualitas == listOf(it) }
                ?: return emptyMap()
            return mapOf(t to UraiHls.perkiraanByte(0,
                master.durasiTotal.ifZero(durasiDetik.toDouble()), t))
        }
        return master.varian
            // Codec terbukti tidak bisa dimux MP4 ditolak di
            // probe awal, bukan sesudah unduh penuh.
            .filter { !codecVideoTakBisaMux(it.codecs) }
            .filter { it.kelasKualitas in listOf(360, 480, 720, 1080) }
            .groupBy { it.kelasKualitas }
            .mapValues { (kelas, daftar) ->
                val terbaik = daftar.maxByOrNull { it.bandwidth }!!
                UraiHls.perkiraanByte(terbaik.bandwidth,
                    durasiDetik.toDouble(), kelas)
            }
    }

    private fun Double.ifZero(cadangan: Double) =
        if (this > 0) this else cadangan

    /**
     * Unduh satu episode dari calon segar. Berkas sebagian yang
     * sudah ada diteruskan dari [mulaiIndeks]; jumlah segmen harus
     * sama dengan unduhan sebelumnya, kalau tidak mulai dari nol
     * supaya berkas tidak rusak campuran dua daftar putar.
     */
    /**
     * Unduh satu episode dari calon segar. Berkas sebagian yang
     * sudah ada diteruskan dari indeks tersimpan; jumlah segmen
     * harus sama dengan unduhan sebelumnya, kalau tidak mulai
     * dari nol supaya berkas tidak rusak campuran dua daftar
     * putar. Varian dengan audio HLS terpisah (EXT-X-MEDIA
     * TYPE=AUDIO, kasus BLEACH 480p) diunduh sebagai berkas
     * audio pendamping dengan jeda/lanjut sendiri, lalu diputar
     * offline digabung MergingMediaSource.
     */
    suspend fun unduh(http: OkHttpClient, calon: Calon, kualitas: Int,
                      berkasSebagian: File, mulaiIndeks: Int,
                      totalSegmenDiketahui: Int,
                      kontrol: () -> KontrolUnduh,
                      onProgres: (ProgresMesin) -> Unit,
                      berkasAudioSebagian: File? = null,
                      bahasaAudio: String = "ja",
                      mulaiIndeksAudio: Int = 0,
                      totalSegmenAudioDiketahui: Int = 0,
                      byteVideoTersimpan: Long = 0,
                      byteAudioTersimpan: Long = 0,
                      sidikVideoTersimpan: String = "",
                      sidikAudioTersimpan: String = "",
                      identitasMp4Tersimpan: IdentitasMp4 =
                          IdentitasMp4()): HasilMesin {
        if (calon.url.contains(".mp4")) {
            if (calon.tinggi != kualitas ||
                    calon.kualitas != listOf(kualitas))
                throw GalatUnduh("galat_kualitas_tidak_tersedia", kualitas)
            return unduhBerkasLangsung(http, calon, kualitas,
                berkasSebagian, kontrol, onProgres,
                identitasMp4Tersimpan)
        }
        val master = ambilDaftar(http, calon, calon.url)
        val daftar: DaftarPutarHls
        var bandwidth = 0L
        var varianLebar = 0
        var varianTinggi = 0
        var varianCodecs = ""
        var audioBandwidth = 0L
        var rendisi: RendisiAudio? = null
        if (master.varian.isNotEmpty()) {
            val varian = UraiHls.pilihVarian(master.varian, kualitas,
                calon.tinggi)
                ?: throw GalatUnduh("galat_kualitas_tidak_tersedia", kualitas)
            bandwidth = varian.bandwidth
            varianLebar = varian.lebar
            varianTinggi = varian.tinggi
            varianCodecs = varian.codecs
            if (codecVideoTakBisaMux(varian.codecs))
                throw GalatUnduh("galat_codec_video", varian.codecs)
            if (varian.audioGrup != null && !varian.audioTerpisah) {
                // Grup audio dinyatakan tetapi rendisinya tidak
                // ada URI-nya. Hanya boleh lanjut bila CODECS
                // membuktikan audio menyatu di varian; selain
                // itu berhenti sebelum mengunduh video bisu.
                val codecs = varian.codecs.lowercase()
                val audioMenyatu = listOf("mp4a", "ac-3", "ec-3",
                    "opus", "mp3").any { it in codecs }
                if (!audioMenyatu) throw GalatUnduh(
                    "galat_audio_tidak_terbaca")
            }
            if (varian.audioTerpisah) {
                rendisi = UraiHls.pilihRendisiAudio(
                    varian.rendisiAudio, bahasaAudio)
                    ?: throw GalatUnduh("galat_audio_bahasa")
                if (berkasAudioSebagian == null) throw GalatUnduh(
                    "galat_audio_terpisah")
            }
            daftar = ambilDaftar(http, calon, varian.url)
        } else {
            // Playlist media langsung: kelas harus dinyatakan
            // calon dan tervalidasi. Tinggi 0/kualitas kosong
            // dulu lolos untuk kualitas apa pun.
            // Daftar kualitas banyak berarti URL ini bisa
            // rendition HD dari master yang sama; tanpa varian
            // untuk dipilih, jangan tebak. Ini jalur 480p
            // terunduh HD yang dilaporkan pengguna.
            if (calon.tinggi != kualitas ||
                calon.kualitas != listOf(kualitas))
                throw GalatUnduh("galat_kualitas_tidak_tersedia", kualitas)
            daftar = master
        }
        if (daftar.enkripsiTakDidukung) throw GalatUnduh(
            "galat_enkripsi_video")
        if (daftar.segmen.isEmpty()) throw GalatUnduh(
            "galat_segmen_video_kosong")
        if (daftar.initGanda) throw GalatUnduh("galat_daftar_putar")
        // Daftar putar audio rendisi terpilih; master audio
        // dipilih varian bandwidth terbesarnya.
        var daftarAudio: DaftarPutarHls? = null
        if (rendisi != null) {
            var audio = ambilDaftar(http, calon, rendisi.url)
            if (audio.varian.isNotEmpty()) {
                val vAudio = audio.varian.maxByOrNull { it.bandwidth }
                    ?: audio.varian.first()
                audioBandwidth = vAudio.bandwidth
                audio = ambilDaftar(http, calon, vAudio.url)
            }
            if (audio.enkripsiTakDidukung) throw GalatUnduh(
                "galat_enkripsi_audio")
            if (audio.segmen.isEmpty()) throw GalatUnduh(
                "galat_segmen_audio_kosong")
            if (audio.initGanda) throw GalatUnduh("galat_daftar_putar")
            daftarAudio = audio
        }
        val totalVideo = daftar.segmen.size
        val totalAudio = daftarAudio?.segmen?.size ?: 0
        // Sidik susunan segmen calon segar ini: bukti resume
        // hanya sah untuk susunan yang sama persis.
        val sidikVideo = sidikDaftarPutar(daftar, bandwidth,
            lebar = varianLebar, tinggi = varianTinggi,
            codecs = varianCodecs,
            audioBahasa = rendisi?.bahasa ?: bahasaAudio,
            audioBandwidth = audioBandwidth)
        val sidikAudio = daftarAudio?.let {
            sidikDaftarPutar(it, audioBandwidth,
                audioBahasa = rendisi?.bahasa ?: bahasaAudio,
                audioBandwidth = audioBandwidth) } ?: ""
        var indeksVideo = mulaiIndeks
        var indeksAudio = mulaiIndeksAudio
        // Byte awal dari catatan resume, bukan nol: laporan
        // progres selama fase video tidak boleh menghapus
        // catatan byte audio sebagian dari sesi sebelumnya.
        var byteVideo = if (mulaiIndeks > 0) byteVideoTersimpan else 0L
        var byteAudio = if (mulaiIndeksAudio > 0)
            byteAudioTersimpan else 0L
        val mulaiWaktu = System.currentTimeMillis()
        var byteSesi = 0L
        var perkiraan = UraiHls.perkiraanByte(bandwidth,
            daftar.durasiTotal, kualitas)
        fun lapor() {
            val byteSelesai = byteVideo + byteAudio
            // Total diproyeksikan dari ukuran segmen yang nyata,
            // boleh turun dari tebakan bandwidth (bandwidth puncak
            // membuat total jauh di atas hasil akhir). Video dan
            // audio dihitung terpisah karena ukurannya jauh beda.
            if (indeksVideo > 0 && totalVideo > 0) {
                val video = byteVideo * totalVideo / indeksVideo
                val audio = if (indeksAudio > 0 && totalAudio > 0)
                    byteAudio * totalAudio / indeksAudio else byteAudio
                perkiraan = maxOf(video + audio, byteSelesai)
            }
            val detik = (System.currentTimeMillis() - mulaiWaktu)
                .coerceAtLeast(1) / 1000.0
            val kecepatan = (byteSesi / detik).toLong()
            onProgres(ProgresMesin(
                indeksVideo + indeksAudio, totalVideo + totalAudio,
                byteSelesai, perkiraan, kecepatan,
                if (kecepatan > 0)
                    (perkiraan - byteSelesai).coerceAtLeast(0) /
                        kecepatan else 0L,
                indeksVideo, totalVideo, indeksAudio, totalAudio,
                byteVideo, byteAudio, sidikVideo, sidikAudio))
        }
        val hasilVideo = unduhDaftar(http, calon, daftar,
            berkasSebagian, mulaiIndeks, totalSegmenDiketahui,
            kontrol, byteVideoTersimpan, sidikVideoTersimpan,
            sidikVideo) { indeks, _, byteBerkas, byteBaru ->
            indeksVideo = indeks; byteVideo = byteBerkas
            byteSesi += byteBaru; lapor()
        }
        indeksVideo = hasilVideo.totalSegmen
        byteVideo = hasilVideo.byteTotal
        var hasilAudio: HasilMesin? = null
        if (daftarAudio != null && berkasAudioSebagian != null) {
            hasilAudio = unduhDaftar(http, calon, daftarAudio,
                berkasAudioSebagian, mulaiIndeksAudio,
                totalSegmenAudioDiketahui, kontrol,
                byteAudioTersimpan, sidikAudioTersimpan, sidikAudio)
            { indeks, _, byteBerkas, byteBaru ->
                indeksAudio = indeks; byteAudio = byteBerkas
                byteSesi += byteBaru; lapor()
            }
            indeksAudio = hasilAudio.totalSegmen
            byteAudio = hasilAudio.byteTotal
        }
        lapor()
        return HasilMesin(hasilVideo.ekstensi, hasilVideo.totalSegmen,
            hasilVideo.byteTotal, daftar.durasiTotal,
            ekstensiAudio = hasilAudio?.ekstensi ?: "",
            totalSegmenAudio = hasilAudio?.totalSegmen ?: 0,
            byteAudio = hasilAudio?.byteTotal ?: 0L,
            adaAudioTerpisah = hasilAudio != null,
            sidikVideo = sidikVideo, sidikAudio = sidikAudio)
    }

    /**
     * Unduh satu daftar putar media (video atau audio) ke satu
     * berkas: init fMP4, segmen paralel jendela geser (maks 3,
     * turun adaptif saat 429/503/5xx beruntun, tidak pernah di
     * atas 3) ditulis tetap urut, AES-128 dan byte-range
     * ditangani. Jeda/lanjut hanya dari pasangan bukti
     * (indeks, byte tercatat, sidik daftar) yang cocok; berkas
     * yang lebih panjang dari catatan dipotong kembali supaya
     * segmen sesudah proses mati tidak dobel, bukti kurang =
     * mulai bersih, bukan sambungan campuran.
     */
    private suspend fun unduhDaftar(
        http: OkHttpClient, calon: Calon, daftar: DaftarPutarHls,
        berkasSebagian: File, mulaiIndeks: Int,
        totalSegmenDiketahui: Int,
        kontrol: () -> KontrolUnduh,
        byteTersimpan: Long = 0,
        sidikTersimpan: String = "",
        sidikBaru: String = "",
        onSegmen: (Int, Int, Long, Long) -> Unit,
    ): HasilMesin {
        val total = daftar.segmen.size
        var indeks = mulaiIndeks
        val keputusan = keputusanLanjut(mulaiIndeks,
            totalSegmenDiketahui, total,
            if (berkasSebagian.exists()) berkasSebagian.length()
            else 0L,
            byteTersimpan, sidikTersimpan, sidikBaru)
        if (keputusan == KeputusanLanjut.LANJUT) {
            // Buang ekor sesudah byte tercatat: itu segmen yang
            // tertulis tetapi indeksnya belum sempat tersimpan,
            // atau tulisan setengah jadi saat proses mati.
            if (berkasSebagian.length() > byteTersimpan)
                RandomAccessFile(berkasSebagian, "rw").use {
                    it.setLength(byteTersimpan)
                }
        } else {
            if (indeks > 0) berkasSebagian.delete()
            indeks = 0
        }
        if (indeks >= total) {
            return HasilMesin(ekstensiDari(berkasSebagian, daftar),
                total, berkasSebagian.length(), daftar.durasiTotal)
        }
        berkasSebagian.parentFile?.mkdirs()
        val pengendali = PengendaliSambungan(SAMBUNGAN_SEGMEN)
        // Kunci AES diambil 3 korutin bersamaan: peta aman utas
        // dan pengambilan kunci yang sama hanya sekali.
        val kunciCache = ConcurrentHashMap<String, ByteArray>()
        fun kunci(url: String): ByteArray =
            synchronized(kunciCache) {
                kunciCache.getOrPut(url) {
                    ambilByte(http, calon, url,
                        onGalatHttp = pengendali::catatGalat, kontrol = kontrol)
                }
            }
        fun bukaSegmen(seg: SegmenHls): ByteArray {
            // Dekripsi gagal bisa berarti isi terpotong/rusak di
            // perjalanan: ambil ulang sekali, sesudah itu gagal
            // jelas. Kunci bukan 16 byte tidak pernah ditambal.
            var galatDekripsi: Exception? = null
            repeat(2) {
                val isi = ambilByte(http, calon, seg.url, seg.rentang,
                    onGalatHttp = pengendali::catatGalat, kontrol = kontrol)
                val urlKunci = seg.kunciUrl
                if (urlKunci == null) {
                    pengendali.catatSukses()
                    return isi
                }
                val kunciByte = kunci(urlKunci)
                if (kunciByte.size != 16) throw GalatUnduh(
                    "galat_enkripsi_video")
                try {
                    val iv = seg.iv ?: ivDariUrutan(seg.urutanMedia)
                    val terbuka = dekripsiAes128(isi, kunciByte, iv)
                    pengendali.catatSukses()
                    return terbuka
                } catch (e: Exception) {
                    if (e is GalatUnduh) throw e
                    galatDekripsi = e
                }
            }
            throw GalatUnduh("galat_segmen",
                galatDekripsi?.message ?: "dekripsi")
        }
        var byteSelesai = if (indeks > 0) byteTersimpan else 0L
        var ekstensi = if (daftar.petaInit != null) "mp4" else ""
        fun cekKontrol() {
            when (kontrol()) {
                KontrolUnduh.JEDA -> throw JedaUnduh()
                KontrolUnduh.JEDA_WIFI -> throw JedaUnduh(true)
                KontrolUnduh.BATAL -> throw BatalUnduh()
                KontrolUnduh.LANJUT -> Unit
            }
        }
        FileOutputStream(berkasSebagian, indeks > 0).use { keluar ->
            if (indeks == 0 && daftar.petaInit != null) {
                var init = ambilByte(http, calon, daftar.petaInit,
                    daftar.rentangInit,
                    onGalatHttp = pengendali::catatGalat, kontrol = kontrol)
                if (daftar.kunciInit != null && daftar.ivInit != null) {
                    val kunciByte = kunci(daftar.kunciInit)
                    if (kunciByte.size != 16) throw GalatUnduh(
                        "galat_enkripsi_video")
                    init = dekripsiAes128(init, kunciByte, daftar.ivInit)
                }
                keluar.write(init)
                byteSelesai += init.size
                onSegmen(indeks, total, byteSelesai, init.size.toLong())
            }
            // Jendela geser: segmen berikut mulai begitu ada slot
            // jaringan bebas (batas adaptif), bukan menunggu satu
            // batch 3 selesai semua; kepala lambat tidak membuat
            // sambungan lain menganggur. Penyangga dibatasi
            // batas+2 segmen di memori, tulisan tetap urut indeks.
            coroutineScope {
                var berikut = indeks
                val jalan = mutableMapOf<Int, Deferred<ByteArray>>()
                try {
                    while (indeks < total) {
                        coroutineContext.ensureActive()
                        cekKontrol()
                        while (berikut < total &&
                            jalan.size < pengendali.batas + 2 &&
                            jalan.values.count { !it.isCompleted } <
                                pengendali.batas) {
                            val i = berikut++
                            jalan[i] = async(
                                kotlinx.coroutines.Dispatchers.IO) {
                                bukaSegmen(daftar.segmen[i])
                            }
                        }
                        val isi = jalan.remove(indeks)!!.await()
                        cekKontrol()
                        if (ekstensi.isEmpty())
                            ekstensi = ekstensiDariByte(isi)
                        keluar.write(isi)
                        indeks++
                        byteSelesai += isi.size
                        onSegmen(indeks, total, byteSelesai,
                            isi.size.toLong())
                        keluar.flush()
                    }
                } catch (e: Exception) {
                    jalan.values.forEach { it.cancel() }
                    throw e
                }
            }
        }
        return HasilMesin(ekstensi.ifEmpty { "ts" }, total,
            berkasSebagian.length(), daftar.durasiTotal)
    }

    private fun ekstensiDari(berkas: File, daftar: DaftarPutarHls): String {
        if (daftar.petaInit != null) return "mp4"
        if (!berkas.exists()) return "ts"
        val kepala = ByteArray(12)
        val n = berkas.inputStream().use { it.read(kepala) }
        return ekstensiDariByte(kepala.copyOf(maxOf(0, n)))
    }

    fun ekstensiDariByte(isi: ByteArray): String {
        // Kotak ftyp fMP4/MP4 di byte 4..8; TS mulai byte sinkron 0x47.
        if (isi.size >= 8 && String(isi, 4, 4, Charsets.US_ASCII) == "ftyp")
            return "mp4"
        return "ts"
    }

    fun ivDariUrutan(urutan: Long): ByteArray {
        val iv = ByteArray(16)
        var nilai = urutan
        for (i in 15 downTo 8) {
            iv[i] = (nilai and 0xFF).toByte()
            nilai = nilai ushr 8
        }
        return iv
    }

    fun dekripsiAes128(isi: ByteArray, kunci: ByteArray,
                       iv: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.DECRYPT_MODE,
            SecretKeySpec(kunci, "AES"), IvParameterSpec(iv))
        return cipher.doFinal(isi)
    }

    /**
     * Berkas MP4 langsung: resume beridentitas (total +
     * ETag/Last-Modified + sidik calon + kualitas), 206 wajib
     * Content-Range cocok, galat sementara 429/5xx/putus
     * dicoba lagi KebijakanCobaLagi dari byte terakhir.
     * Identitas berubah = buang sebagian, mulai nol sekali.
     */
    private suspend fun unduhBerkasLangsung(
        http: OkHttpClient, calon: Calon, kualitas: Int,
        berkasSebagian: File,
        kontrol: () -> KontrolUnduh,
        onProgres: (ProgresMesin) -> Unit,
        identitasTersimpan: IdentitasMp4,
    ): HasilMesin {
        berkasSebagian.parentFile?.mkdirs()
        val sidikCalon = listOf(calon.penyedia, calon.server,
            kualitas.toString(), calon.dub.toString())
            .joinToString("|")
        var identitas = identitasTersimpan.copy(
            sidikCalon = identitasTersimpan.sidikCalon
                .ifBlank { sidikCalon },
            kualitas = if (identitasTersimpan.kualitas > 0)
                identitasTersimpan.kualitas else kualitas)
        var sudahMulaiNol = false
        var galatTerakhir: Exception? = null
        for (percobaan in 0 until KebijakanCobaLagi.MAKS_PERCOBAAN) {
            var sudah = if (berkasSebagian.exists())
                berkasSebagian.length() else 0L
            // Identitas tersimpan beda calon/kualitas: sebagian
            // lama bukan berkas ini, buang sebelum meminta.
            if (sudah > 0 && !sudahMulaiNol &&
                keputusanRangeMp4(sudah, 206,
                    "bytes $sudah-${sudah + 1}/" +
                        maxOf(identitas.total, sudah + 2),
                    identitas,
                    IdentitasMp4(sidikCalon = sidikCalon,
                        kualitas = kualitas)) ==
                    KeputusanRangeMp4.MULAI_NOL &&
                (identitas.sidikCalon != sidikCalon ||
                    identitas.kualitas != kualitas)) {
                berkasSebagian.delete()
                sudah = 0
                sudahMulaiNol = true
                identitas = IdentitasMp4(sidikCalon = sidikCalon,
                    kualitas = kualitas)
            }
            var kode: Int? = null
            var retryAfter: Long? = null
            var panggilanMp4: okhttp3.Call? = null
            try {
                val req = permintaan(calon, calon.url,
                    mulaiDari = sudah)
                val mulaiWaktu = System.currentTimeMillis()
                var byteSesi = 0L
                val panggilan = http.newCall(req)
                panggilanMp4 = panggilan
                panggilanAktif.add(panggilan)
                lemparBilaDihentikan(kontrol)
                panggilan.execute().use { r ->
                    kode = r.code
                    if (r.code == 403 || r.code == 404 ||
                        r.code == 410)
                        throw GalatUnduh(
                            "galat_tautan_kedaluwarsa", r.code)
                    val totalHeader = when (r.code) {
                        206, 416 -> (r.header("Content-Range")
                            ?: "").substringAfter("/")
                            .trim().toLongOrNull() ?: 0L
                        else -> r.body?.contentLength()
                            ?.takeIf { it > 0 } ?: 0L
                    }
                    val identitasBaru = IdentitasMp4(
                        total = totalHeader,
                        etag = r.header("ETag") ?: "",
                        lastModified = r.header("Last-Modified")
                            ?: "",
                        sidikCalon = sidikCalon,
                        kualitas = kualitas)
                    if (sudah > 0) {
                        when (keputusanRangeMp4(sudah, r.code,
                            r.header("Content-Range"),
                            identitas, identitasBaru)) {
                            KeputusanRangeMp4.SELESAI ->
                                return HasilMesin("mp4", 100,
                                    sudah, 0.0,
                                    identitasMp4 = identitas
                                        .copy(total = sudah))
                            KeputusanRangeMp4.MULAI_NOL -> {
                                if (sudahMulaiNol)
                                    throw GalatUnduh(
                                        "galat_lanjut_tidak_didukung")
                                // Buang sebagian dan ulangi dari
                                // nol dalam percobaan yang sama
                                // lewat galat sementara khusus.
                                berkasSebagian.delete()
                                sudahMulaiNol = true
                                identitas = identitasBaru
                                throw IOException("mulai-nol")
                            }
                            KeputusanRangeMp4.LANJUT -> Unit
                        }
                    }
                    if (!r.isSuccessful) {
                        retryAfter = KebijakanCobaLagi
                            .retryAfterDetik(
                                r.header("Retry-After"))
                        throw IOException("HTTP ${r.code}")
                    }
                    // Identitas segar dicatat; field kosong dari
                    // gudang tidak mengosongkan yang tersimpan.
                    identitas = IdentitasMp4(
                        total = totalHeader.takeIf { it > 0 }
                            ?: identitas.total,
                        etag = identitasBaru.etag
                            .ifBlank { identitas.etag },
                        lastModified = identitasBaru.lastModified
                            .ifBlank { identitas.lastModified },
                        sidikCalon = sidikCalon,
                        kualitas = kualitas)
                    val totalByte = identitas.total
                    val sumber = r.body?.byteStream()
                        ?: throw GalatUnduh("galat_isi_video_kosong")
                    FileOutputStream(berkasSebagian,
                        sudah > 0).use { keluar ->
                        val buf = ByteArray(128 * 1024)
                        while (true) {
                            coroutineContext.ensureActive()
                            when (kontrol()) {
                                KontrolUnduh.JEDA ->
                                    throw JedaUnduh()
                                KontrolUnduh.JEDA_WIFI ->
                                    throw JedaUnduh(true)
                                KontrolUnduh.BATAL ->
                                    throw BatalUnduh()
                                KontrolUnduh.LANJUT -> Unit
                            }
                            val n = sumber.read(buf)
                            if (n == -1) break
                            keluar.write(buf, 0, n)
                            sudah += n
                            byteSesi += n
                            val detik = (System
                                .currentTimeMillis() -
                                mulaiWaktu).coerceAtLeast(1) /
                                1000.0
                            val kecepatan =
                                (byteSesi / detik).toLong()
                            onProgres(ProgresMesin(
                                if (totalByte > 0)
                                    (sudah * 100 / totalByte)
                                        .toInt() else 0,
                                100, sudah, totalByte, kecepatan,
                                if (kecepatan > 0 &&
                                    totalByte > sudah)
                                    (totalByte - sudah) /
                                        kecepatan else 0L,
                                indeksVideo =
                                    if (totalByte > 0)
                                        (sudah * 100 / totalByte)
                                            .toInt() else 0,
                                totalVideo = 100,
                                byteVideo = sudah,
                                identitasMp4 = identitas))
                        }
                    }
                    if (totalByte > 0 && sudah < totalByte)
                        throw IOException("terputus")
                    return HasilMesin("mp4", 100, sudah, 0.0,
                        identitasMp4 = identitas.copy(
                            total = if (totalByte > 0) totalByte
                                else sudah))
                }
            } catch (e: GalatUnduh) {
                throw e
            } catch (e: JedaUnduh) {
                throw e
            } catch (e: BatalUnduh) {
                throw e
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                lemparBilaDihentikan(kontrol)
                galatTerakhir = e
                val mulaiNol = e.message == "mulai-nol"
                val terakhir = percobaan ==
                    KebijakanCobaLagi.MAKS_PERCOBAAN - 1
                if (!mulaiNol && (terakhir ||
                        !KebijakanCobaLagi.sementara(kode)))
                    break
                if (!mulaiNol) {
                    var sisaTidur = KebijakanCobaLagi.jedaMs(
                        kode, percobaan, retryAfter)
                    while (sisaTidur > 0) {
                        when (kontrol()) {
                            KontrolUnduh.JEDA -> throw JedaUnduh()
                            KontrolUnduh.JEDA_WIFI ->
                                throw JedaUnduh(true)
                            KontrolUnduh.BATAL ->
                                throw BatalUnduh()
                            else -> Unit
                        }
                        val potong = minOf(sisaTidur, 250L)
                        Thread.sleep(potong)
                        sisaTidur -= potong
                    }
                }
            } finally {
                panggilanMp4?.let { panggilanAktif.remove(it) }
            }
        }
        throw GalatUnduh("galat_segmen",
            galatTerakhir?.message ?: "network")
    }

    /**
     * Bahasa sub yang ikut diunduh: pilihan penonton dulu, lalu
     * Bahasa Indonesia dan Inggris, maks 3, tanpa dobel, dan hanya
     * yang treknya benar ada di calon ini.
     */
    fun bahasaSubUnduhan(pilihan: String, tersedia: List<String>): List<String> {
        val urutan = listOf(pilihan, "id", "en")
            .filter { it.isNotBlank() && it != "off" }
            .distinct()
        return urutan.filter { it in tersedia }.take(3)
    }

    /**
     * Bahasa sub sesuai pilihan dialog unduh: "id+en" dua trek,
     * "id"/"en" satu trek, "off" tanpa sub sama sekali.
     * Hanya bahasa yang treknya benar tersedia (Indonesia
     * tersedia bila ada trek apa pun untuk diterjemahkan).
     */
    fun bahasaSubUnduhanPilihan(pilihan: String,
                                tersedia: List<String>): List<String> {
        val mau = when (pilihan) {
            "id" -> listOf("id")
            "en" -> listOf("en")
            "off" -> emptyList()
            // Kode bahasa lain (mis. "es"): ikut yang ditonton.
            else -> if (pilihan.length in 2..3) listOf(pilihan)
                else listOf("id", "en")
        }
        return mau.filter { bahasa ->
            bahasa in tersedia ||
                (bahasa == "id" && tersedia.isNotEmpty())
        }
    }

    /** Tulis cue jadi WebVTT pendamping; waktu cue tidak diubah. */
    fun cueKeVtt(cues: List<CueSub>): String {
        fun waktu(ms: Long): String {
            val jam = ms / 3600000
            val menit = (ms % 3600000) / 60000
            val detik = (ms % 60000) / 1000
            val mili = ms % 1000
            return "%02d:%02d:%02d.%03d".format(jam, menit, detik, mili)
        }
        val sb = StringBuilder("WEBVTT\n\n")
        for (cue in cues) {
            sb.append(waktu(cue.mulaiMs)).append(" --> ")
                .append(waktu(cue.selesaiMs)).append("\n")
                .append(cue.teks).append("\n\n")
        }
        return sb.toString()
    }

    /**
     * Ambil satu trek sub dan simpan sebagai .vtt pendamping.
     * Trek Indonesia server yang gagal diambil dicoba lewat
     * terjemahan trek .vtt asli satu paket, cue tetap persis,
     * sama seperti jalur pemutar streaming.
     */
    fun unduhSub(http: OkHttpClient, calon: Calon, bahasa: String,
                 tujuan: File): Boolean {
        val trek = calon.subs.filter { it.lang == bahasa }
        val alamat = mutableListOf<String>()
        trek.forEach { alamat += Subtitel.normalisasiUrl(it.url) }
        if (bahasa == "id") {
            calon.subs.sortedBy { if (it.lang == "en") 0 else 1 }
                .mapNotNull { Subtitel.urlTerjemahId(it.url) }
                .forEach { if (it !in alamat) alamat += it }
        }
        for (url in alamat.distinct().take(4)) {
            val cues = runCatching {
                val teks = String(ambilByte(http, calon, url),
                    Charsets.UTF_8)
                Subtitel.parseSemua(teks)
            }.getOrDefault(emptyList())
            if (cues.isNotEmpty()) {
                tujuan.parentFile?.mkdirs()
                tujuan.writeText(cueKeVtt(cues), Charsets.UTF_8)
                return true
            }
        }
        return false
    }
}

package com.animekit.app.data

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * ALAT DETEKSI WAKTU (DEBUG, permintaan pengguna 2026-12-18):
 * mengukur tahap ketuk Putar -> frame pertama tampil di HP ini,
 * supaya penyebab belum-1-detik terlihat angka, bukan tebakan.
 *
 * AKTIF selalu hidup di semua build sampai rilis resmi
 * (aturan pengguna): APK terkirim adalah release/perkecil,
 * jadi panel tidak boleh digerbang BuildConfig.DEBUG.
 * Cabut total saat rilis: hapus berkas ini + baris berpenanda
 * "DEBUG-WAKTU" di LayarPutar/LayarDetail/Sumber. Tidak ada URL,
 * token, alamat server, host, atau nama penyedia yang
 * ditampilkan; hanya angka dan label generik.
 */
object DebugWaktu {
    // Panel DEBUG hidup di debug DAN release sampai rilis.
    val AKTIF: Boolean = true

    // Naik tiap pencatatan supaya panel Compose menggambar ulang.
    private val versi = mutableIntStateOf(0)

    @Volatile private var ketukPada = 0L
    @Volatile private var masukPada = 0L
    @Volatile private var calonPada = 0L
    @Volatile private var preparePada = 0L
    @Volatile private var bufferingPada = 0L
    @Volatile private var framePada = 0L
    @Volatile private var siapPada = 0L
    @Volatile private var siapkanMs = -1L
    @Volatile private var siapkanCache = ""
    @Volatile private var siapkanServerMs = ""
    @Volatile private var jumlahBuffering = 0
    @Volatile private var jumlahAwal = 0
    @Volatile private var jumlahRebuffer = 0
    @Volatile private var rebufferMs = 0L
    @Volatile private var rebufferMulai = 0L
    @Volatile private var bufferDepanMs = 0L
    @Volatile private var kualitas = 0
    @Volatile private var modeKualitas = 0
    @Volatile private var penyedia = ""
    @Volatile private var selaras = false
    @Volatile private var playlistPada = 0L
    @Volatile private var segVideoPada = 0L
    @Volatile private var segVideoByte = 0L
    @Volatile private var segAudioPada = 0L
    @Volatile private var segAudioByte = 0L
    @Volatile private var judulId = 0
    @Volatile private var episode = 0
    @Volatile private var subInfo = "-"
    // Segmen awal vs terakhir + throughput berjalan: angka
    // segmen pertama saja basi sesudah host berubah di
    // tengah episode (kasus HP 2026-12-25 segV awal tetap
    // terbaca walau sesi sudah pindah kualitas).
    @Volatile private var segAwalInfo = "-"
    @Volatile private var segAkhirInfo = "-"
    @Volatile private var throughputInfo = "-"
    @Volatile private var transportInfo = "-"
    // Kena/meleset cache segmen sesi proses ini: angka untuk
    // memutuskan normalisasi kunci cache dari bukti HP,
    // bukan tebakan. Permintaan sama (kunci+posisi) sekali.
    private val penghitungCache = PenghitungCacheSegmen()

    private fun sekarang() = System.currentTimeMillis()
    private fun sentuh() { versi.intValue++ }

    /** Ketuk Putar/episode di Detail (titik nol pengukuran). */
    fun ketuk() {
        if (!AKTIF) return
        ketukPada = sekarang()
        masukPada = 0; calonPada = 0; preparePada = 0
        bufferingPada = 0; framePada = 0; siapPada = 0
        siapkanMs = -1; siapkanCache = ""; siapkanServerMs = ""
        jumlahBuffering = 0; jumlahAwal = 0; jumlahRebuffer = 0
        rebufferMs = 0; rebufferMulai = 0; bufferDepanMs = 0
        kualitas = 0; penyedia = ""
        playlistPada = 0; segVideoPada = 0; segAudioPada = 0
        segVideoByte = 0; segAudioByte = 0
        subInfo = "-"
        segAwalInfo = "-"; segAkhirInfo = "-"; throughputInfo = "-"
        sentuh()
    }

    /** Segmen media selesai: durasi unduh nyata awal dan
     *  terakhir, throughput EWMA calon kini, estimasi meter
     *  gabungan, keputusan adaptif terakhir. */
    fun segmen(awalMs: Long, awalKb: Long, akhirMs: Long,
               akhirKb: Long, ewmaKbps: Int, estimasiKbps: Long,
               keputusan: String, cepatKbps: Int = 0,
               lambatKbps: Int = 0, ttfbMs: Long = 0) {
        if (!AKTIF) return
        segAwalInfo = if (awalMs > 0) "${awalMs}ms/${awalKb}KB" else "-"
        segAkhirInfo = if (akhirMs > 0) "${akhirMs}ms/${akhirKb}KB" else "-"
        // Ringkas dan samar: hanya angka estimasi, tanpa
        // nama host/penyedia mentah.
        throughputInfo = "ewma=${ewmaKbps}kbps cepat=${cepatKbps} " +
            "lambat=${lambatKbps} ttfb=${ttfbMs}ms " +
            "meter=${estimasiKbps}kbps $keputusan"
        sentuh()
    }

    /** Transport segmen aktif: cronet-siap/okhttp-saja/dst. */
    fun transport(status: String) {
        if (!AKTIF || status == transportInfo) return
        transportInfo = status; sentuh()
    }

    /** Catat kena/meleset cache satu permintaan segmen. */
    fun cacheSegmen(kunciPermintaan: String, kena: Boolean) {
        if (!AKTIF) return
        if (penghitungCache.catat(kunciPermintaan, kena)) sentuh()
    }

    /** Hasil muat sub overlay: pilihan, jumlah cue, kode HTTP, jalur. */
    fun sub(pilihan: String, cues: Int, kodeHttp: Int, jalur: String) {
        if (!AKTIF) return
        subInfo = "$pilihan cues=$cues http=$kodeHttp $jalur"
        sentuh()
    }

    /** Layar pemutar mulai bekerja untuk episode ini. */
    fun masuk(id: Int, ep: Int) {
        if (!AKTIF) return
        // Episode berikut/ganti episode tanpa ketuk Detail:
        // titik nol = masuk pemutar.
        if (judulId != id || episode != ep ||
            sekarang() - ketukPada > 30_000) ketuk()
        judulId = id; episode = ep
        masukPada = sekarang()
        sentuh()
    }

    /** Jawaban /siapkan server tiba (durasi + cache server). */
    fun siapkanTiba(ms: Long, cache: String, serverMs: String) {
        if (!AKTIF) return
        siapkanMs = ms; siapkanCache = cache; siapkanServerMs = serverMs
        sentuh()
    }

    /** Calon bersih pertama diterima pemutar. */
    fun calonTiba(namaPenyedia: String, terbuktiSelaras: Boolean) {
        if (!AKTIF || calonPada > 0) return
        calonPada = sekarang(); penyedia = namaPenyedia
        selaras = terbuktiSelaras
        sentuh()
    }

    /** ExoPlayer prepare() dipanggil. */
    fun prepare() {
        if (!AKTIF || preparePada > 0) return
        preparePada = sekarang(); sentuh()
    }

    fun buffering() {
        if (!AKTIF) return
        jumlahBuffering++
        if (bufferingPada == 0L) bufferingPada = sekarang()
        // Pisah buffering AWAL (sebelum frame1, wajar) dari
        // REBUFFER sesudah frame1 (yang dirasakan penonton macet):
        // angka gabungan x15 tidak bisa dibedakan sebabnya.
        if (framePada == 0L) jumlahAwal++
        else { jumlahRebuffer++; rebufferMulai = sekarang() }
        sentuh()
    }

    /** Buffer media di depan posisi kini (ms), dari loop pemutar. */
    fun bufferDepan(ms: Long) {
        if (!AKTIF || ms == bufferDepanMs) return
        bufferDepanMs = ms; sentuh()
    }

    fun framePertama() {
        if (!AKTIF || framePada > 0) return
        framePada = sekarang(); sentuh()
    }

    fun siap() {
        if (!AKTIF) return
        if (rebufferMulai > 0) {
            rebufferMs += sekarang() - rebufferMulai; rebufferMulai = 0
        }
        if (siapPada == 0L) siapPada = sekarang()
        sentuh()
    }

    /** Muat pertama selesai: playlist / segmen video / audio. */
    fun muatPertama(jenis: String, byte: Long) {
        if (!AKTIF) return
        when (jenis) {
            "playlist" -> if (playlistPada == 0L) playlistPada = sekarang()
            "video" -> if (segVideoPada == 0L) {
                segVideoPada = sekarang(); segVideoByte = byte }
            "audio" -> if (segAudioPada == 0L) {
                segAudioPada = sekarang(); segAudioByte = byte }
            else -> return
        }
        sentuh()
    }

    /** Mode terpilih: 0 = Otomatis adaptif, lain = manual. */
    fun modeKualitas(mode: Int) {
        if (!AKTIF || mode == modeKualitas) return
        modeKualitas = mode; sentuh()
    }

    fun kualitasJalan(tinggi: Int) {
        if (!AKTIF || tinggi <= 0 || tinggi == kualitas) return
        kualitas = tinggi; sentuh()
    }

    private fun rel(pada: Long): String =
        if (pada <= 0 || ketukPada <= 0) "-" else "${pada - ketukPada}ms"

    fun baris(): List<String> {
        versi.intValue // baca supaya recompose saat berubah
        val total = if (framePada > 0 && ketukPada > 0)
            "${framePada - ketukPada}ms" else "..."
        return listOf(
            "DEBUG WAKTU total=$total",
            "masuk pemutar ${rel(masukPada)}",
            "siapkan server " +
                (if (siapkanMs >= 0) "${siapkanMs}ms" else "-") +
                (if (siapkanCache.isNotBlank()) " cache=$siapkanCache" else "") +
                (if (siapkanServerMs.isNotBlank()) " kerjaServer=${siapkanServerMs}ms" else ""),
            "calon tiba ${rel(calonPada)} $penyedia selaras=$selaras",
            "prepare ${rel(preparePada)}",
            "buffering1 ${rel(bufferingPada)} awal x$jumlahAwal" +
                " rebuffer x$jumlahRebuffer ${rebufferMs}ms" +
                " depan ${bufferDepanMs}ms",
            "playlist ${rel(playlistPada)} segV ${rel(segVideoPada)}" +
                " ${segVideoByte / 1024}KB segA ${rel(segAudioPada)}" +
                " ${segAudioByte / 1024}KB",
            "frame1 ${rel(framePada)} siap ${rel(siapPada)}",
            "kualitas " + (if (modeKualitas == 0) "Otomatis" else "manual") +
                " ${if (kualitas > 0) "${kualitas}p" else "-"} ep$episode",
            "segAwal $segAwalInfo segAkhir $segAkhirInfo",
            "throughput $throughputInfo",
            "transport $transportInfo",
            "cacheSeg ${penghitungCache.ringkasan()}",
            "sub $subInfo",
        )
    }
}

/** Panel debug kecil di pojok pemutar; ketuk = sembunyi/tampil. */
@Composable
fun PanelDebugWaktu(modifier: Modifier = Modifier) {
    if (!DebugWaktu.AKTIF) return
    var tampil by remember { mutableStateOf(false) }
    Box(modifier.clip(RoundedCornerShape(8.dp))
        .background(Color(0xB3000000))
        .clickable { tampil = !tampil }
        .padding(horizontal = 8.dp, vertical = 4.dp)) {
        Text(
            if (tampil) DebugWaktu.baris().joinToString("\n")
            else "DEBUG",
            color = Color(0xFFFFFFFF), fontSize = 9.sp,
            lineHeight = 12.sp, fontFamily = FontFamily.Monospace)
    }
}



/**
 * Penghitung kena/meleset cache segmen murni (diuji unit):
 * permintaan yang sama (kunci+posisi) hanya dihitung sekali
 * walau range/retry membukanya berulang; ingatan kunci
 * dibatasi supaya sesi panjang tidak membengkak.
 */
internal class PenghitungCacheSegmen(
    private val maksIngat: Int = 1024,
) {
    private val terlihat = LinkedHashSet<String>()
    var kena = 0
        private set
    var meleset = 0
        private set

    /** True bila permintaan ini baru dan terhitung. */
    @Synchronized
    fun catat(kunciPermintaan: String, kenaCache: Boolean): Boolean {
        if (!terlihat.add(kunciPermintaan)) return false
        while (terlihat.size > maksIngat) {
            val tertua = terlihat.firstOrNull() ?: break
            terlihat.remove(tertua)
        }
        if (kenaCache) kena++ else meleset++
        return true
    }

    fun ringkasan(): String {
        val total = kena + meleset
        val persen = if (total == 0) 0 else kena * 100 / total
        return "kena=$kena meleset=$meleset $persen%"
    }
}

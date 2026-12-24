package com.animekit.app.pemutar

import android.app.Activity
import android.content.Context
import android.media.AudioManager
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.animekit.app.R
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlinx.coroutines.delay

/**
 * Gestur pemutar: ketuk ganda kiri/kanan lompat 10 detik (pola
 * existing), ketuk ganda tengah ganti mode ukuran, tahan untuk
 * kecepatan sementara, geser mendatar untuk seek dengan
 * pratinjau, geser tegak kiri kecerahan jendela aplikasi, tegak
 * kanan volume media, cubit untuk zoom/pan dan pindah
 * Pas<->Zoom. Semua keputusan murni ada di [LogikaGestur]
 * supaya bisa diuji unit tanpa perangkat; lapisan Compose di
 * bawah hanya menerjemahkan kejadian sentuh menjadi keputusan
 * itu dan menggambar indikator samar singkat.
 *
 * Lapisan ini duduk DI BAWAH kontrol/panel/subtitel. Saat panel
 * terbuka, galat, atau layar episode berikut tampil, tidak ada
 * detektor yang dipasang sama sekali (tutup panel tetap lewat
 * latar panel existing). Saat terkunci hanya ketuk yang hidup,
 * untuk memunculkan tombol Buka kunci existing. Geser/tahan/
 * ketuk ganda hanya mulai dari titik aman supaya tidak menelan
 * klik tombol, seekbar, dan baris menu saat kontrol tampil.
 */

internal enum class ModeUkuranVideo { PAS, ISI, ZOOM }

internal enum class ZonaKetuk { KIRI, TENGAH, KANAN }

internal enum class ArahGeser { BELUM, MENDATAR, TEGAK_KIRI, TEGAK_KANAN }

internal object LogikaGestur {

    const val LOMPAT_MS = 10_000L
    const val KECEPATAN_TAHAN = 2f
    const val SKALA_MAKS = 3f

    /** Gestur video hidup hanya di luar kunci/panel/galat/berikut. */
    fun gesturHidup(terkunci: Boolean, panelTerbuka: Boolean,
                    gagal: Boolean, layarBerikut: Boolean): Boolean =
        !terkunci && !panelTerbuka && !gagal && !layarBerikut

    /** Zona ketuk ganda: 40% kiri, 20% tengah, 40% kanan. */
    fun zonaKetuk(x: Float, lebar: Float): ZonaKetuk = when {
        lebar <= 0f -> ZonaKetuk.TENGAH
        x < lebar * 0.4f -> ZonaKetuk.KIRI
        x > lebar * 0.6f -> ZonaKetuk.KANAN
        else -> ZonaKetuk.TENGAH
    }

    /** Delta ketuk ganda; tengah bukan seek (ganti mode ukuran). */
    fun deltaKetukGandaMs(zona: ZonaKetuk): Long = when (zona) {
        ZonaKetuk.KIRI -> -LOMPAT_MS
        ZonaKetuk.KANAN -> LOMPAT_MS
        ZonaKetuk.TENGAH -> 0L
    }

    /**
     * Titik awal yang aman untuk ketuk ganda/tahan/geser.
     * Kontrol tampil: hindari bar atas, baris tombol tengah, dan
     * area seekbar+menu bawah. Kontrol sembunyi: hampir seluruh
     * kotak, kecuali tepi atas/bawah (gestur sistem/subtitel).
     */
    fun titikAman(x: Float, y: Float, lebar: Float, tinggi: Float,
                  kontrolTampil: Boolean): Boolean {
        if (lebar <= 0f || tinggi <= 0f) return false
        val fx = x / lebar
        val fy = y / tinggi
        if (fx < 0f || fx > 1f || fy < 0f || fy > 1f) return false
        if (!kontrolTampil) return fy in 0.04f..0.94f
        if (fy < 0.22f || fy > 0.70f) return false
        if (fy in 0.36f..0.64f && fx in 0.16f..0.84f) return false
        return true
    }

    /**
     * Arah geser dari akumulasi gerak. Diagonal yang belum jelas
     * tetap BELUM sampai satu sumbu menang 1,4x, supaya geser
     * seek tidak berubah jadi kecerahan/volume di tengah jalan.
     * Sisi tegak ditentukan titik mulai, bukan posisi kini.
     */
    fun arahGeser(totalDx: Float, totalDy: Float, xMulai: Float,
                  lebar: Float, ambangPx: Float): ArahGeser {
        val adx = abs(totalDx)
        val ady = abs(totalDy)
        if (maxOf(adx, ady) < ambangPx) return ArahGeser.BELUM
        if (adx >= ady * 1.4f) return ArahGeser.MENDATAR
        if (ady >= adx * 1.4f) return if (xMulai < lebar / 2f)
            ArahGeser.TEGAK_KIRI else ArahGeser.TEGAK_KANAN
        return ArahGeser.BELUM
    }

    /** Geser selebar kotak = 90 detik, dibatasi +-120 detik. */
    fun deltaSeekMs(totalDx: Float, lebar: Float): Long {
        if (lebar <= 0f) return 0L
        return (totalDx / lebar * 90_000f).roundToLong()
            .coerceIn(-120_000L, 120_000L)
    }

    /** Target seek geser, selalu di dalam [0, durasi]. */
    fun targetSeekMs(posisiAwalMs: Long, totalDx: Float, lebar: Float,
                     durasiMs: Long): Long {
        if (durasiMs <= 0L) return posisiAwalMs.coerceAtLeast(0L)
        return (posisiAwalMs + deltaSeekMs(totalDx, lebar))
            .coerceIn(0L, durasiMs)
    }

    /**
     * Nilai tegak 0..1 dari nilai awal dan akumulasi gerak:
     * geser ke atas (dy negatif) menaikkan, setinggi kotak =
     * rentang penuh.
     */
    fun nilaiTegak(awal: Float, totalDy: Float, tinggi: Float): Float {
        if (tinggi <= 0f) return awal.coerceIn(0f, 1f)
        return (awal - totalDy / tinggi).coerceIn(0f, 1f)
    }

    /** Pecahan volume menjadi langkah AudioManager terdekat. */
    fun langkahVolume(pecahan: Float, maks: Int): Int {
        if (maks <= 0) return 0
        return (pecahan.coerceIn(0f, 1f) * maks).roundToInt()
            .coerceIn(0, maks)
    }

    /** Kecerahan jendela tidak pernah 0 persis (layar tetap terlihat). */
    fun kecerahanJendela(pecahan: Float): Float =
        pecahan.coerceIn(0.01f, 1f)

    fun persenKecerahan(kecerahan: Float): Int =
        (((kecerahanJendela(kecerahan) - 0.01f) / 0.99f) * 100f)
            .roundToInt().coerceIn(0, 100)

    fun skalaTerbatas(skala: Float): Float =
        skala.coerceIn(1f, SKALA_MAKS)

    /**
     * Pan maksimum per sumbu: tepi video hasil zoom tidak boleh
     * lepas dari tepi kotak. Skala 1 berarti pan selalu nol.
     */
    fun panTerbatas(panX: Float, panY: Float, skala: Float,
                    lebar: Float, tinggi: Float): Pair<Float, Float> {
        val s = skalaTerbatas(skala)
        if (s <= 1f || lebar <= 0f || tinggi <= 0f) return 0f to 0f
        val maksX = (s - 1f) * lebar / 2f
        val maksY = (s - 1f) * tinggi / 2f
        return panX.coerceIn(-maksX, maksX) to
            panY.coerceIn(-maksY, maksY)
    }

    /** Siklus ketuk ganda tengah / urutan pilihan panel. */
    fun modeBerikut(mode: ModeUkuranVideo): ModeUkuranVideo = when (mode) {
        ModeUkuranVideo.PAS -> ModeUkuranVideo.ISI
        ModeUkuranVideo.ISI -> ModeUkuranVideo.ZOOM
        ModeUkuranVideo.ZOOM -> ModeUkuranVideo.PAS
    }

    /**
     * Keputusan cubit: dari Pas, cubit keluar melewati 1,18x
     * masuk Zoom (penuh) skala 1 seperti pola cubit existing;
     * dari Zoom skala 1, cubit masuk sampai 0,85x kembali Pas.
     * Selain itu skala bebas 1..3 di mode yang sama (termasuk
     * Isi). [skalaMulai] adalah skala saat cubit dimulai,
     * [skalaTarget] hasil faktor kumulatif cubit ini.
     */
    fun hasilCubit(mode: ModeUkuranVideo, skalaMulai: Float,
                   skalaTarget: Float): Pair<ModeUkuranVideo, Float> = when {
        mode == ModeUkuranVideo.PAS && skalaTarget >= 1.18f ->
            ModeUkuranVideo.ZOOM to 1f
        mode == ModeUkuranVideo.ZOOM && skalaMulai <= 1.01f &&
            skalaTarget <= 0.85f -> ModeUkuranVideo.PAS to 1f
        else -> mode to skalaTerbatas(skalaTarget)
    }

    /** Tahan selalu 2x; lepas kembali kecepatan pilihan panel. */
    fun kecepatanSaatTahan(): Float = KECEPATAN_TAHAN
    fun kecepatanSesudahTahan(pilihan: Float): Float = pilihan
}

/**
 * Keadaan ukuran video satu episode: mode + zoom/pan bebas.
 * Dibuat ulang tiap episode/judul oleh key di LayarPutar,
 * jadi zoom/pan tidak terbawa. Memilih Pas mereset zoom/pan.
 */
internal class KeadaanUkuranVideo {
    var mode by mutableStateOf(ModeUkuranVideo.PAS)
    var skala by mutableStateOf(1f)
    var panX by mutableStateOf(0f)
    var panY by mutableStateOf(0f)

    fun resetZoom() {
        skala = 1f; panX = 0f; panY = 0f
    }

    fun pilihMode(baru: ModeUkuranVideo) {
        mode = baru
        if (baru == ModeUkuranVideo.PAS) resetZoom()
    }

    fun siklusMode() = pilihMode(LogikaGestur.modeBerikut(mode))
}

private class BenderaGestur {
    var tahan = false
    var geser = false
    var cubit = false
    var batalGeser = false
    var cubitSelesaiPada = 0L
}

/**
 * Detektor cubit dua jari. Compose versi ini belum punya
 * callback mulai/selesai di detectTransformGestures, padahal
 * keduanya perlu: membatalkan geser satu jari saat jari kedua
 * datang dan menutup indikator saat cubit selesai. Kejadian
 * dua jari pertama hanya menandai mulai (faktornya belum
 * bermakna), berikutnya zoom/pan dari perubahan posisi.
 * Satu jari tidak pernah dikonsumsi di sini.
 */
private suspend fun PointerInputScope.deteksiCubit(
    onMulai: () -> Unit,
    onSelesai: () -> Unit,
    onGerak: (pan: Offset, zoom: Float) -> Unit,
) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false)
        var mulai = false
        var selesai = false
        try {
            do {
                val kejadian = awaitPointerEvent()
                val ditekan = kejadian.changes.count { it.pressed }
                if (ditekan >= 2) {
                    if (!mulai) {
                        mulai = true
                        onMulai()
                    } else {
                        val zoom = kejadian.calculateZoom()
                        val pan = kejadian.calculatePan()
                        if (zoom != 1f || pan != Offset.Zero) {
                            kejadian.changes.forEach {
                                if (it.positionChanged()) it.consume()
                            }
                            onGerak(pan, zoom)
                        }
                    }
                }
                selesai = kejadian.changes.none { it.pressed }
            } while (!selesai)
        } finally {
            if (mulai) onSelesai()
        }
    }
}

private class IndikatorGestur(
    val ikon: ImageVector, val teks: String,
    val kunci: Int, val ditahan: Boolean,
)

private fun teksWaktuGestur(ms: Long): String {
    val d = (ms / 1000).coerceAtLeast(0)
    return if (d >= 3600) "%d:%02d:%02d".format(d / 3600, (d % 3600) / 60, d % 60)
    else "%02d:%02d".format(d / 60, d % 60)
}

private fun teksDeltaGestur(deltaMs: Long): String {
    val tanda = if (deltaMs < 0) "-" else "+"
    return tanda + teksWaktuGestur(abs(deltaMs))
}

@Composable
internal fun LapisanGestur(
    ukuranVideo: KeadaanUkuranVideo,
    terkunci: Boolean,
    petunjukKunci: Boolean,
    panelTerbuka: Boolean,
    gagal: Boolean,
    layarBerikut: Boolean,
    kontrolTampil: Boolean,
    bolehTahan: Boolean,
    aktivitas: Activity?,
    posisiMs: () -> Long,
    durasiMs: () -> Long,
    onKetuk: () -> Unit,
    onLompat: (Int) -> Unit,
    onSeekKe: (Long) -> Unit,
    onKecepatanSementara: (Float?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ctx = LocalContext.current
    val aktif = LogikaGestur.gesturHidup(
        terkunci, panelTerbuka, gagal, layarBerikut)
    // Terkunci: ketuk tetap hidup untuk memunculkan Buka kunci.
    val lapisanHidup = !panelTerbuka && !gagal && !layarBerikut
    val bendera = remember { BenderaGestur() }
    // Kontrol bisa auto-sembunyi di tengah geser; detektor tidak
    // boleh restart karenanya, jadi baca nilai terkini saja.
    val kontrolTampilKini by rememberUpdatedState(kontrolTampil)

    var indikator by remember { mutableStateOf<IndikatorGestur?>(null) }
    var kunciIndikator by remember { mutableStateOf(0) }
    fun tampilIndikator(ikon: ImageVector, teks: String,
                        ditahan: Boolean = false) {
        kunciIndikator++
        indikator = IndikatorGestur(ikon, teks, kunciIndikator, ditahan)
    }
    LaunchedEffect(indikator?.kunci) {
        val ind = indikator
        if (ind != null && !ind.ditahan) {
            delay(750)
            if (indikator?.kunci == ind.kunci) indikator = null
        }
    }

    val teksPas = stringResource(R.string.ukuran_pas)
    val teksIsi = stringResource(R.string.ukuran_isi)
    val teksZoom = stringResource(R.string.ukuran_zoom)
    fun labelMode(mode: ModeUkuranVideo): String = when (mode) {
        ModeUkuranVideo.PAS -> teksPas
        ModeUkuranVideo.ISI -> teksIsi
        ModeUkuranVideo.ZOOM -> teksZoom
    }

    // Kecerahan hanya jendela aplikasi ini; nilai asli dipulihkan
    // saat keluar pemutar/ganti episode (lapisan dibuat ulang).
    val jendela = aktivitas?.window
    val kecerahanAsli = remember {
        jendela?.attributes?.screenBrightness ?: -1f
    }
    DisposableEffect(Unit) {
        onDispose {
            jendela?.let {
                val a = it.attributes
                a.screenBrightness = kecerahanAsli
                it.attributes = a
            }
        }
    }
    fun kecerahanKini(): Float {
        val b = jendela?.attributes?.screenBrightness ?: -1f
        if (b >= 0f) return LogikaGestur.kecerahanJendela(b)
        val sistem = try {
            Settings.System.getInt(ctx.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS)
        } catch (e: Exception) {
            128
        }
        return LogikaGestur.kecerahanJendela(sistem / 255f)
    }
    fun setKecerahan(nilai: Float) {
        jendela?.let {
            val a = it.attributes
            a.screenBrightness = LogikaGestur.kecerahanJendela(nilai)
            it.attributes = a
        }
    }

    val audio = remember {
        ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }
    fun volumePecahan(): Float {
        val maks = audio?.getStreamMaxVolume(
            AudioManager.STREAM_MUSIC) ?: 0
        if (maks <= 0 || audio == null) return 0f
        return audio.getStreamVolume(AudioManager.STREAM_MUSIC)
            .toFloat() / maks
    }
    fun setVolumePecahan(pecahan: Float) {
        val maks = audio?.getStreamMaxVolume(
            AudioManager.STREAM_MUSIC) ?: 0
        if (maks <= 0) return
        audio?.setStreamVolume(AudioManager.STREAM_MUSIC,
            LogikaGestur.langkahVolume(pecahan, maks), 0)
    }

    // Panel/kunci/galad di tengah gestur (mis. jari kedua):
    // kecepatan sementara dipulihkan, bendera tidak macet.
    LaunchedEffect(aktif) {
        if (!aktif) {
            if (bendera.tahan) {
                bendera.tahan = false
                onKecepatanSementara(null)
            }
            bendera.geser = false
            bendera.cubit = false
            if (indikator?.ditahan == true) indikator = null
        }
    }

    var rantai = modifier.fillMaxSize()
    if (lapisanHidup) {
        rantai = rantai.pointerInput(aktif, bolehTahan, teksPas, teksIsi, teksZoom) {
            detectTapGestures(
                onTap = { onKetuk() },
                onDoubleTap = { titik ->
                    if (!aktif || bendera.tahan || bendera.cubit) {
                        return@detectTapGestures
                    }
                    if (!LogikaGestur.titikAman(titik.x, titik.y,
                            size.width.toFloat(), size.height.toFloat(),
                            kontrolTampilKini)) return@detectTapGestures
                    when (LogikaGestur.zonaKetuk(
                        titik.x, size.width.toFloat())) {
                        ZonaKetuk.KIRI -> onLompat(-1)
                        ZonaKetuk.KANAN -> onLompat(1)
                        ZonaKetuk.TENGAH -> {
                            ukuranVideo.siklusMode()
                            tampilIndikator(Icons.Filled.AspectRatio,
                                labelMode(ukuranVideo.mode))
                        }
                    }
                },
                onLongPress = { titik ->
                    if (!aktif || !bolehTahan || bendera.geser ||
                        bendera.cubit) return@detectTapGestures
                    if (!LogikaGestur.titikAman(titik.x, titik.y,
                            size.width.toFloat(), size.height.toFloat(),
                            kontrolTampilKini)) return@detectTapGestures
                    bendera.tahan = true
                    onKecepatanSementara(
                        LogikaGestur.kecepatanSaatTahan())
                    tampilIndikator(Icons.Filled.Speed, "2×",
                        ditahan = true)
                },
                onPress = {
                    tryAwaitRelease()
                    if (bendera.tahan) {
                        bendera.tahan = false
                        onKecepatanSementara(null)
                        indikator = null
                    }
                },
            )
        }
    }
    if (aktif) {
        rantai = rantai.pointerInput(teksPas, teksIsi, teksZoom) {
            var sah = false
            var modePan = false
            var arah = ArahGeser.BELUM
            var mulaiX = 0f
            var totalDx = 0f
            var totalDy = 0f
            var posisiAwal = 0L
            var target = 0L
            var nilaiAwal = 0f
            var panAwalX = 0f
            var panAwalY = 0f
            detectDragGestures(
                onDragStart = { titik ->
                    sah = !bendera.tahan && !bendera.cubit &&
                        System.currentTimeMillis() -
                            bendera.cubitSelesaiPada > 350L &&
                        LogikaGestur.titikAman(titik.x, titik.y,
                            size.width.toFloat(), size.height.toFloat(),
                            kontrolTampilKini)
                    modePan = ukuranVideo.skala > 1.02f
                    arah = ArahGeser.BELUM
                    mulaiX = titik.x
                    totalDx = 0f; totalDy = 0f
                    posisiAwal = posisiMs()
                    target = posisiAwal
                    nilaiAwal = if (titik.x < size.width / 2f)
                        kecerahanKini() else volumePecahan()
                    panAwalX = ukuranVideo.panX
                    panAwalY = ukuranVideo.panY
                    bendera.geser = sah
                    bendera.batalGeser = false
                },
                onDragEnd = {
                    if (sah && !bendera.batalGeser) {
                        when {
                            modePan -> tampilIndikator(
                                Icons.Filled.ZoomIn,
                                "%.2f×".format(ukuranVideo.skala))
                            arah == ArahGeser.MENDATAR -> {
                                if (target != posisiAwal) onSeekKe(target)
                                tampilIndikator(
                                    if (target >= posisiAwal)
                                        Icons.Filled.FastForward
                                    else Icons.Filled.FastRewind,
                                    teksDeltaGestur(target - posisiAwal) +
                                        " / " + teksWaktuGestur(target))
                            }
                            arah == ArahGeser.TEGAK_KIRI ->
                                tampilIndikator(
                                    Icons.Filled.Brightness6,
                                    "%d%%".format(
                                        LogikaGestur.persenKecerahan(
                                            kecerahanKini())))
                            arah == ArahGeser.TEGAK_KANAN -> {
                                val p = volumePecahan()
                                tampilIndikator(
                                    if (p <= 0f) Icons.Filled.VolumeOff
                                    else Icons.Filled.VolumeUp,
                                    "%d%%".format(
                                        (p * 100f).roundToInt()))
                            }
                            else -> Unit
                        }
                    }
                    bendera.geser = false
                    sah = false
                },
                onDragCancel = {
                    // Seek geser batal tanpa lompat; kecerahan/
                    // volume yang sudah diterapkan tetap berlaku.
                    if (indikator?.ditahan == true) indikator = null
                    bendera.geser = false
                    sah = false
                },
                onDrag = { perubahan, jumlah ->
                    if (!sah || bendera.batalGeser) {
                        return@detectDragGestures
                    }
                    perubahan.consume()
                    totalDx += jumlah.x
                    totalDy += jumlah.y
                    val lebar = size.width.toFloat()
                    val tinggi = size.height.toFloat()
                    if (modePan) {
                        val (px, py) = LogikaGestur.panTerbatas(
                            panAwalX + totalDx, panAwalY + totalDy,
                            ukuranVideo.skala, lebar, tinggi)
                        ukuranVideo.panX = px
                        ukuranVideo.panY = py
                        tampilIndikator(Icons.Filled.ZoomIn,
                            "%.2f×".format(ukuranVideo.skala),
                            ditahan = true)
                        return@detectDragGestures
                    }
                    if (arah == ArahGeser.BELUM) {
                        arah = LogikaGestur.arahGeser(totalDx, totalDy,
                            mulaiX, lebar, 24.dp.toPx())
                    }
                    when (arah) {
                        ArahGeser.MENDATAR -> {
                            val durasi = durasiMs()
                            if (durasi > 0L) {
                                target = LogikaGestur.targetSeekMs(
                                    posisiAwal, totalDx, lebar, durasi)
                                tampilIndikator(
                                    if (target >= posisiAwal)
                                        Icons.Filled.FastForward
                                    else Icons.Filled.FastRewind,
                                    teksDeltaGestur(target - posisiAwal) +
                                        " / " + teksWaktuGestur(target),
                                    ditahan = true)
                            }
                        }
                        ArahGeser.TEGAK_KIRI -> {
                            val nilai = LogikaGestur.nilaiTegak(
                                nilaiAwal, totalDy, tinggi)
                            setKecerahan(nilai)
                            tampilIndikator(Icons.Filled.Brightness6,
                                "%d%%".format(
                                    LogikaGestur.persenKecerahan(
                                        kecerahanKini())),
                                ditahan = true)
                        }
                        ArahGeser.TEGAK_KANAN -> {
                            val nilai = LogikaGestur.nilaiTegak(
                                nilaiAwal, totalDy, tinggi)
                            setVolumePecahan(nilai)
                            val p = volumePecahan()
                            tampilIndikator(
                                if (p <= 0f) Icons.Filled.VolumeOff
                                else Icons.Filled.VolumeUp,
                                "%d%%".format((p * 100f).roundToInt()),
                                ditahan = true)
                        }
                        ArahGeser.BELUM -> Unit
                    }
                },
            )
        }.pointerInput(teksPas, teksIsi, teksZoom) {
            var skalaMulai = 1f
            var faktorKumulatif = 1f
            deteksiCubit(
                onMulai = {
                    bendera.cubit = true
                    skalaMulai = ukuranVideo.skala
                    faktorKumulatif = 1f
                    if (bendera.geser) {
                        // Jari kedua datang: geser satu jari batal,
                        // seek pratinjau tidak diterapkan.
                        bendera.batalGeser = true
                        if (indikator?.ditahan == true) indikator = null
                    }
                },
                onSelesai = {
                    bendera.cubit = false
                    bendera.cubitSelesaiPada =
                        System.currentTimeMillis()
                    tampilIndikator(Icons.Filled.ZoomIn,
                        "%.2f×".format(ukuranVideo.skala))
                },
                onGerak = { pan, zoom ->
                    faktorKumulatif *= zoom
                    val (modeBaru, skalaBaru) = LogikaGestur.hasilCubit(
                        ukuranVideo.mode, skalaMulai,
                        skalaMulai * faktorKumulatif)
                    if (modeBaru != ukuranVideo.mode) {
                        ukuranVideo.pilihMode(modeBaru)
                        if (modeBaru != ModeUkuranVideo.PAS) {
                            ukuranVideo.skala = skalaBaru
                        }
                        // Basis cubit baru sesudah pindah mode,
                        // supaya sisa gerakan tidak memicu ulang.
                        skalaMulai = ukuranVideo.skala
                        faktorKumulatif = 1f
                        tampilIndikator(Icons.Filled.AspectRatio,
                            labelMode(modeBaru), ditahan = true)
                    } else {
                        ukuranVideo.skala = skalaBaru
                        tampilIndikator(Icons.Filled.ZoomIn,
                            "%.2f×".format(skalaBaru), ditahan = true)
                    }
                    val lebar = size.width.toFloat()
                    val tinggi = size.height.toFloat()
                    val (px, py) = LogikaGestur.panTerbatas(
                        ukuranVideo.panX + pan.x,
                        ukuranVideo.panY + pan.y,
                        ukuranVideo.skala, lebar, tinggi)
                    ukuranVideo.panX = px
                    ukuranVideo.panY = py
                },
            )
        }
    }

    Box(rantai) {
        indikator?.let { ind ->
            Row(
                Modifier.align(Alignment.Center)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0x99000000))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(ind.ikon, null, tint = Color.White,
                    modifier = Modifier.size(20.dp))
                Text(" " + ind.teks, color = Color.White,
                    fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1)
            }
        }
        // Terkunci dan tombol Buka kunci sedang sembunyi: gembok
        // samar di tempat yang sama sebagai petunjuk ketuk.
        if (petunjukKunci && indikator == null) {
            Icon(Icons.Filled.Lock, null, tint = Color.White,
                modifier = Modifier.align(Alignment.BottomCenter)
                    .padding(bottom = 12.dp).size(18.dp).alpha(0.35f))
        }
    }
}

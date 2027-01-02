package com.animekit.app.pemutar
import com.animekit.app.ui.IkonUnduh
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.outlined.Lock
import com.animekit.app.ui.KomentarEpisode
import com.animekit.app.ui.LembarDialog
import androidx.activity.compose.BackHandler
import com.animekit.app.data.AniList
import com.animekit.app.data.DebugWaktu // DEBUG-WAKTU

import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.animation.EnterTransition
import com.animekit.app.ui.keluarZoom
import com.animekit.app.ui.masukZoom
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.ui.unit.Dp
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.scale
import android.app.Activity
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.AudioAttributes
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Replay10 as IkonMundur
import androidx.compose.material.icons.rounded.Replay as IkonPanahLompat
import androidx.compose.ui.graphics.graphicsLayer as lapisanGrafis
import androidx.compose.material.icons.rounded.Forward10 as IkonMaju
import androidx.compose.material.icons.rounded.SkipNext as IkonBerikut
import androidx.compose.material.icons.rounded.SkipPrevious as IkonSebelum
import androidx.compose.material.icons.rounded.Fullscreen as IkonPenuh
import androidx.compose.material.icons.rounded.FullscreenExit as IkonKecil
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.FitScreen
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.offset
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items as itemsRow
import com.animekit.app.ui.Hitam
import com.animekit.app.ui.labelEpisode
import androidx.compose.ui.draw.rotate
import com.animekit.app.ui.Pemuatan
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.rememberSliderState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener // DEBUG-WAKTU
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.ui.PlayerView
import com.animekit.app.data.Calon
import com.animekit.app.data.ItemUnduhan
import com.animekit.app.data.PengelolaUnduhan
import com.animekit.app.data.SubBerkas
import com.animekit.app.data.Judul
import com.animekit.app.data.Katalog
import com.animekit.app.data.batalBisa
import com.animekit.app.data.cobaBatal
import com.animekit.app.data.Progres
import com.animekit.app.data.Simpanan
import com.animekit.app.data.ModeLayarVideo
import com.animekit.app.data.modeLayarBerikut
import com.animekit.app.data.tamatProgres
import com.animekit.app.data.posisiUntukCalon
import com.animekit.app.data.perluSiapkanUlang
import com.animekit.app.data.keputusanSimpanPosisi
import com.animekit.app.data.KeputusanSimpanPosisi
import com.animekit.app.data.batalBerikutSesudahSeek
import com.animekit.app.data.HematData
import com.animekit.app.data.LaporPutar
import com.animekit.app.data.Sumber
import com.animekit.app.data.namaBahasaSub
import com.animekit.app.ui.ChipApp
import com.animekit.app.ui.Gambar
import com.animekit.app.ui.UbinEpisode
import com.animekit.app.ui.Kartu
import com.animekit.app.ui.KremGelap
import com.animekit.app.ui.Kuning
import com.animekit.app.ui.Krem
import com.animekit.app.ui.Putih
import com.animekit.app.ui.Tinta
import com.animekit.app.ui.TintaLembut
import com.animekit.app.ui.Vermillion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.Request
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import coil3.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.TextUnit
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.material.icons.outlined.ErrorOutline

/**
 * Kualitas OTOMATIS adaptif (perintah pengguna 2026-12-23:
 * jangan dikunci 720p, mengikuti kekuatan jaringan). Bawaan
 * Otomatis: ABR bebas naik/turun 360..1080 mengikuti bandwidth
 * terukur dan kesehatan buffer, mulai aman dari tebakan
 * bandwidth terakhir. Memilih 1080/720/480/360 di panel mengunci
 * ember itu sampai penonton kembali memilih Otomatis; mode
 * tersimpan persisten. Tersendat di Otomatis menurunkan ember
 * dulu lewat ABR; gagal jalur tetap ganti calon bersih+selaras.
 */
private val AksenPutar = Color.White
private val AbuPutar = Color(0xFFABABAB) // REA DARKGRAY400

internal fun ukuranEmber(ember: Int): Pair<Int, Int> = when (ember) {
    1080 -> 1920 to 1080
    720 -> 1280 to 720
    480 -> 854 to 480
    360 -> 640 to 360
    else -> 1280 to 720
}

/**
 * Jeda ulang muat pemutar (pola aplikasi streaming matang):
 * 403/404/410 tidak pernah sembuh dengan mengulang URL yang sama
 * (token kedaluwarsa/header ditolak), jadi langsung fatal supaya
 * ganti calon jalan. Galat lain diulang dengan jeda menanjak
 * 0,5-1-2-4-5 detik: sinyal putus beberapa detik tertutup buffer.
 * [bawaan] adalah keputusan kebijakan Media3; TIME_UNSET darinya
 * (parser dll) tetap dihormati.
 */
internal fun jedaUlangMs(kodeHttp: Int?, jumlahGalat: Int, bawaan: Long): Long =
    when {
        kodeHttp == 403 || kodeHttp == 404 || kodeHttp == 410 -> C.TIME_UNSET
        bawaan == C.TIME_UNSET -> C.TIME_UNSET
        else -> minOf(500L shl (jumlahGalat.coerceIn(1, 5) - 1), 5_000L)
    }

/**
 * Retry satu lapis untuk banyak calon: manifest cukup 1x ulang
 * (host mati cepat ditinggalkan ke calon berikut), segmen media
 * 5x (galat sesaat lebih murah diulang di tempat daripada ganti
 * calon dan menggeser posisi/sub).
 */
@OptIn(UnstableApi::class)
internal fun kebijakanGalatPutar(): LoadErrorHandlingPolicy =
    object : DefaultLoadErrorHandlingPolicy() {
        override fun getMinimumLoadableRetryCount(dataType: Int): Int =
            if (dataType == C.DATA_TYPE_MANIFEST) 1 else 5

        override fun getRetryDelayMsFor(
            loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long {
            var sebab: Throwable? = loadErrorInfo.exception
            var kode: Int? = null
            while (sebab != null && kode == null) {
                if (sebab is HttpDataSource.InvalidResponseCodeException)
                    kode = sebab.responseCode
                sebab = sebab.cause
            }
            return jedaUlangMs(kode, loadErrorInfo.errorCount,
                super.getRetryDelayMsFor(loadErrorInfo))
        }
    }

/**
 * Buffer minimum dan maksimum (ms). Cadangan panjang menutup
 * jaringan naik-turun. Wi-Fi 120 dtk, seluler 90 dtk (kuota).
 * HP dengan heap kecil tetap 60 dtk supaya tidak kehabisan memori.
 */
internal fun batasBufferMs(wifi: Boolean, heapMb: Int): Pair<Int, Int> =
    when {
        heapMb < 256 -> 50_000 to 60_000
        wifi -> 100_000 to 120_000
        else -> 75_000 to 90_000
    }

/** Tamat: sisa <30 detik DAN >=90% durasi. */
internal fun tamat(posisi: Long, durasi: Long): Boolean =
    tamatProgres(posisi, durasi)

private fun tanpaJaringan(ctx: Context): Boolean =
    ctx.getSystemService(android.net.ConnectivityManager::class.java)
        ?.let { it.activeNetwork == null } ?: false

/** Simpan berkala di luar thread utama: mengurai dan menulis ulang
 *  sampai 100 riwayat tiap 5 detik bisa membuat gambar tersendat. */
private suspend fun simpanProgresLatar(ctx: Context, p: Progres) =
    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
        Simpanan.simpanProgres(ctx, p)
    }

internal fun Context.cariActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) { if (c is Activity) return c; c = c.baseContext }
    return null
}

@Composable
fun LayarPutar(judul: Judul, episode: Int, onKembali: () -> Unit,
               onEpisode: (Int) -> Unit,
               unduhanLokal: ItemUnduhan? = null) {
    val ctx = LocalContext.current
    // Layar penuh bertahan antar-episode; orientasi baru direset saat keluar pemutar.
    // Mulai dari halaman potret; lanskap hanya saat penonton menekan layar penuh.
    val layarPenuh = remember { mutableStateOf(false) }
    DisposableEffect(layarPenuh.value) {
        ctx.cariActivity()?.requestedOrientation = if (layarPenuh.value)
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        onDispose { }
    }
    DisposableEffect(Unit) {
        onDispose {
            ctx.cariActivity()?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
    }
    // Layar penuh menyembunyikan status bar dan navigasi; usap dari tepi
    // memunculkannya sebentar. Dikembalikan saat keluar.
    DisposableEffect(layarPenuh.value) {
        val jendela = ctx.cariActivity()?.window
        val bilah = jendela?.let { WindowCompat.getInsetsController(it, it.decorView) }
        if (layarPenuh.value) {
            bilah?.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            bilah?.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose { bilah?.show(WindowInsetsCompat.Type.systemBars()) }
    }
    // Ganti episode = pemutar dan seluruh state baru. Tanpa key, listener,
    // loop progres, dan gantiCalon tetap memegang nomor episode pertama.
    key(judul.id, episode, unduhanLokal?.kunci) {
        IsiPutar(judul, episode, layarPenuh, onKembali, onEpisode,
            unduhanLokal)
    }
}

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun IsiPutar(judul: Judul, episode: Int, layarPenuhState: MutableState<Boolean>,
                     onKembali: () -> Unit, onEpisode: (Int) -> Unit,
                     unduhanLokal: ItemUnduhan? = null) {
    // Putar offline: berkas unduhan di HP, tanpa jaringan sama
    // sekali. Panel, sub bawah, dan posisi tontonan sama persis
    // pemutar streaming; yang beda hanya sumber berkasnya.
    val offline = unduhanLokal != null
    val ctx = LocalContext.current
    var calon by remember { mutableStateOf<List<Calon>>(emptyList()) }
    var indeks by remember { mutableStateOf(0) }
    var memuat by remember { mutableStateOf(true) }
    var gagal by remember { mutableStateOf(false) }
    // Sebab gagal per tahap untuk layar galat (tanpa nama sumber):
    // kosong = server menjawab tanpa calon bersih bersub
    // Indonesia, jaringan = server tidak menjawab, semua mati =
    // calon ada tetapi semua gagal dimuat. Coba Lagi selalu
    // mengambil tautan segar (paksaSegar di cobaLagi).
    var sebabGagalRes by remember {
        mutableStateOf(com.animekit.app.R.string.video_gagal_ket) }
    fun sebabDariPencarian(): Int =
        if (Sumber.sebabKosongTerakhir == "jaringan")
            com.animekit.app.R.string.video_gagal_jaringan
        else com.animekit.app.R.string.video_gagal_kosong
    // Galat tak terduga di korutin (jaringan, sumber berubah) tidak boleh
    // mematikan aplikasi: tampilkan layar galat + Coba lagi, catat ke Logcat.
    val scope = rememberCoroutineScope {
        kotlinx.coroutines.CoroutineExceptionHandler { _, e ->
            android.util.Log.e("AnimekitPutar", "galat korutin", e)
            com.animekit.app.data.LaporanGalat.catat("pemutar: galat korutin", e)
            gagal = true; memuat = false
        }
    }
    // Jumlah ditonton (ikon mata Detail): dicatat sekali
    // per episode sesudah pemutar terbukti siap (tidak
    // memuat, tidak gagal), bukan saat episode gagal
    // dibuka. Offline tidak dicatat. Gagal kirim diam.
    var ditontonDicatat by remember { mutableStateOf(false) }
    LaunchedEffect(memuat, gagal) {
        if (!memuat && !gagal && !offline && !ditontonDicatat) {
            ditontonDicatat = true
            com.animekit.app.data.Ditonton.catat(judul.id, episode)
        }
    }
    var subId by remember { mutableStateOf<String?>(null) }
    // Pilihan bahasa persisten: sub bawaan Bahasa Indonesia,
    // audio bawaan Jepang. Diingat lintas episode dan judul.
    var pilihanSub by remember { mutableStateOf(Simpanan.bahasaSub(ctx)) }
    var pilihanDub by remember {
        mutableStateOf(Simpanan.bahasaAudio(ctx) == "en") }
    // Penonton mengganti audio manual di episode ini: pindah
    // otomatis ke dub tersimpan tidak boleh mengganggunya.
    var audioManual by remember { mutableStateOf(false) }
    // Aksi di bawah pemutar: dialog unduh dan laporkan.
    var dialogUnduh by remember { mutableStateOf(false) }
    var panel by remember { mutableStateOf(false) }
    var panelBawah by remember { mutableStateOf("") }
    var terkunci by remember { mutableStateOf(false) }
    // Miringkan HP = layar penuh, tegakkan = potret. Hanya bila rotasi
    // otomatis HP aktif, layar tidak dikunci, dan bukan jendela kecil/terbagi.
    // Bereaksi saat arah HP BERUBAH saja, supaya tombol layar penuh tidak
    // langsung dibatalkan sensor.
    DisposableEffect(ctx) {
        var arahLalu: Boolean? = null // true = lanskap
        val sensor = object : android.view.OrientationEventListener(ctx) {
            override fun onOrientationChanged(sudut: Int) {
                val lanskap = when (sudut) {
                    in 65..115, in 245..295 -> true
                    in 0..25, in 335..359 -> false
                    else -> return // posisi tanggung atau HP rebah
                }
                if (lanskap == arahLalu) return
                val pertama = arahLalu == null
                arahLalu = lanskap
                if (pertama || terkunci) return
                val rotasiAktif = android.provider.Settings.System.getInt(ctx.contentResolver,
                    android.provider.Settings.System.ACCELEROMETER_ROTATION, 0) == 1
                val aktivitas = ctx.cariActivity() ?: return
                // Sedang mengetik komentar: jangan pindah, agar draf tidak hilang.
                if (androidx.core.view.ViewCompat.getRootWindowInsets(aktivitas.window.decorView)
                        ?.isVisible(WindowInsetsCompat.Type.ime()) == true) return
                if (!rotasiAktif || aktivitas.isInMultiWindowMode ||
                    aktivitas.isInPictureInPictureMode) return
                layarPenuhState.value = lanskap
            }
        }
        if (sensor.canDetectOrientation()) sensor.enable()
        onDispose { sensor.disable() }
    }
    var kecepatan by remember { mutableStateOf(Simpanan.kecepatanPutar(ctx)) }
    var otomatisBerikut by remember {
        mutableStateOf(Simpanan.pengaturan(ctx, "otomatis")) }
    val detikGanda = remember { Simpanan.detikKetukGanda(ctx) }
    var lewatiOtomatis by remember {
        mutableStateOf(Simpanan.pengaturan(ctx, "lewati", false)) }
    var main by remember { mutableStateOf(false) }
    // Niat putar (bukan hasil buffering): ikon play/pause dan auto-sembunyi
    // tidak berkedip saat video tersendat.
    var ingin by remember { mutableStateOf(true) }
    // Iklan awal episode: Premium dan offline bebas iklan.
    // Satu episode satu iklan (state baru tiap episode).
    var iklanSelesai by remember { mutableStateOf(
        offline || com.animekit.app.data.Premium.cacheAktif(ctx)) }
    var posisi by remember { mutableStateOf(0L) }
    var durasi by remember { mutableStateOf(0L) }
    var layarPenuh by layarPenuhState
    var pembuka by remember(judul.id, episode) { mutableStateOf<LongRange?>(null) }
    var penutup by remember(judul.id, episode) { mutableStateOf<LongRange?>(null) }
    var sudahLewati by remember(judul.id, episode) { mutableStateOf(false) }
    var sudahLewatiPenutup by remember(judul.id, episode) { mutableStateOf(false) }
    LaunchedEffect(judul.id, episode, durasi > 0) {
        if (durasi > 0) {
            // Gagal jaringan dicoba lagi, tidak menyerah sekali.
            for (jeda in longArrayOf(0, 5_000, 20_000)) {
                delay(jeda)
                val (op, ed) = AniList.lewati(judul.id, episode, durasi)
                pembuka = op; penutup = ed
                if (op != null || ed != null) break
            }
        }
    }
    // Pelebaran layar: Pas -> Penuhi -> Regang, pilihan
    // diingat persisten. Cubit membesar = Penuhi, mengecil
    // = Pas. Nama mode tampil sebentar di tengah tiap ganti.
    var modeLayar by remember {
        mutableStateOf(Simpanan.modeLayarVideo(ctx)) }
    var labelModeKunci by remember { mutableStateOf(0) }
    var labelModeTampil by remember { mutableStateOf(false) }
    fun gantiModeLayar(mode: ModeLayarVideo) {
        modeLayar = mode
        Simpanan.ubahModeLayarVideo(ctx, mode)
        labelModeKunci++
        labelModeTampil = true
    }
    // Animasi seek ketuk ganda pola REA: arah + akumulasi detik.
    var seekArah by remember { mutableStateOf(0) }
    var seekTotal by remember { mutableStateOf(0) }
    var seekKunci by remember { mutableStateOf(0) }
    // Posisi terbuffer untuk bilah terbuffer seek bar pola REA.
    var terbuffer by remember { mutableStateOf(0L) }
    // Layar hitung mundur episode berikut pola REA (10 detik).
    var layarBerikut by remember { mutableStateOf(false) }
    var batalBerikut by remember { mutableStateOf(false) }
    var hitungBerikut by remember { mutableStateOf(10) }
    // Kembali saat menu pengaturan terbuka: tutup menu dulu, bukan keluar pemutar.
    BackHandler(panel || panelBawah.isNotEmpty()) { panel = false; panelBawah = "" }
    // Saat layar penuh, Kembali hanya keluar dari layar penuh.
    BackHandler(layarPenuh && !panel && panelBawah.isEmpty()) { layarPenuh = false }
    var bingkai by remember { mutableStateOf(false) }
    var cues by remember { mutableStateOf<List<CueSub>>(emptyList()) }
    // Cue yang sudah berhasil dimuat per kunci pilihan+URL utama:
    // daftar calon berubah (probe kualitas, sumber lengkap menyusul)
    // tidak boleh membatalkan/mengulang muat sub yang sudah jadi.
    val cacheCues = remember { mutableMapOf<String, List<CueSub>>() }
    var kunciCues by remember { mutableStateOf("") }
    var macetSejak by remember { mutableStateOf(0L) }
    // Posisi halus subtitle TIDAK lagi di fungsi raksasa ini:
    // crash AK-1223-133450/134605/135241 (state null saat loop
    // 100 ms menulis) bertahan sesudah ganti delegate -> holder
    // eksplisit + -dontoptimize. Dex membuktikan IsiPutar =
    // 301 register / 19.453 instruksi; tangkapan lambda loop di
    // metode sebesar itu yang null. State+loop+overlay sub kini
    // di OverlaySubJalan (composable kecil terpisah di bawah).
    var tanpaBingkai by remember { mutableStateOf(0L) }
    // Total tanpa frame per episode: TIDAK di-reset saat ganti calon/cari ulang,
    // supaya tenggat benar-benar berlaku walau calon bergilir tiap 10 dtk.
    var totalTanpaBingkai by remember { mutableStateOf(0L) }
    var hostMati by remember { mutableStateOf<Set<String>>(emptySet()) }
    var sudahCariUlang by remember { mutableStateOf(0) }
    var hostSuksesTercatat by remember { mutableStateOf<String?>(null) }
    // Panel kualitas LEBUR semua sumber: Otomatis di atas,
    // lalu ember 1080/720/480 nyata dari semua calon. Pilih
    // ember manual di luar jalur kini = pindah calon sumber
    // yang punya ember itu; Otomatis tidak pindah calon.
    var kualitasAda by remember { mutableStateOf<List<Int>>(emptyList()) }
    var kualitasJalan by remember { mutableStateOf(0) }
    // Mode tersimpan penonton: 0 = Otomatis adaptif (bawaan,
    // termasuk migrasi sekali dari kunci-720 lama), ember =
    // manual terkunci. Dibaca ulang tiap episode dibuka.
    var kualitasPilih by remember {
        mutableStateOf(Simpanan.modeKualitas(ctx)) }
    // Manual = ember dipilih; pindah calon demi ember hanya
    // untuk manual, Otomatis menyesuaikan di jalur kini.
    var kualitasManual by remember {
        mutableStateOf(kualitasPilih != Kualitas.OTOMATIS) }
    var masukMs by remember { mutableStateOf(System.currentTimeMillis()) }
    // Pindah calon demi ember terpilih cukup sekali per episode
    // (cegah bolak-balik bila trek nyata tidak sesuai data probe).
    var sudahPindahKualitas by remember { mutableStateOf(false) }
    // Kunci trek ember terpilih setara manual sejak trek terbaca:
    // batas ukuran saja (tanpa override) tidak memaksa renderer
    // mulai dan ABR bisa memilih varian lain (panel HP Death
    // Note ep1 siap tapi frame '-' layar hitam, pilih manual
    // langsung tampil). Override eksplisit yang bekerja.
    var sudahKunciAwal by remember { mutableStateOf(false) }
    // Batas maks jalur tanpa ember nyata sudah dipasang sekali
    // per prepare; terpisah dari kunci awal supaya kolam
    // Otomatis tetap dipasang bila ember terbaca belakangan.
    var sudahBatasTanpaEmber by remember { mutableStateOf(false) }
    var sudahSentakAwal by remember { mutableStateOf(false) }
    // Waktu kunci ulang kualitas terakhir dari loop 500ms (holder
    // eksplisit, bukan delegate): trek menyimpang dari ember
    // terpilih padahal ember itu ada di jalur ini = kunci ulang,
    // dibatasi 3 detik sekali supaya tidak memicu loop parameter.
    val kunciUlangTerakhir = remember { mutableStateOf(0L) }
    // Kebijakan adaptif throughput (AdaptifPutar): pengukur
    // segmen calon kini, ember maks Otomatis berjalan (cap
    // awal rendah -> naik sesudah bukti sehat; turun cepat
    // sebelum buffer habis), dan jatah ganti calon karena
    // host lambat. Manual tidak pernah diturunkan; manual
    // hanya pindah calon bersih se-ember yang sama.
    val pengukurSegmen = remember { AdaptifPutar.Pengukur() }
    val emberMaksOtomatis = remember { mutableStateOf(0) }
    val urlPengukur = remember { mutableStateOf("") }
    val gantiThroughput = remember { mutableStateOf(0) }
    val gantiTerakhirMs = remember { mutableStateOf(0L) }
    val bufferingAdaptifMs = remember { mutableStateOf(0L) }
    val capRebuffer = remember { mutableStateOf<List<Long>>(emptyList()) }
    val rebufferTerakhirMs = remember { mutableStateOf(0L) }
    // Rem anti-ayun naik cap: 15 dtk sesudah turun dan satu
    // ember per 15 dtk (AdaptifPutar.bolehNaik).
    val turunTerakhirMs = remember { mutableStateOf(0L) }
    val naikTerakhirMs = remember { mutableStateOf(0L) }
    val keputusanAdaptif = remember { mutableStateOf("-") }
    val sudahGantiAwal = remember { mutableStateOf(false) }
    val laporSuksesUrl = remember { mutableStateOf("") }
    fun batasJaringanKini(): Int = Simpanan.batasKualitasJaringan(
        ctx, HematData.kebijakan(ctx).wifi)
    fun capAwalOtomatis(ada: List<Int>): Int {
        val wifi = HematData.kebijakan(ctx).wifi
        return AdaptifPutar.capAwal(Kualitas.OTOMATIS,
            Simpanan.batasKualitasJaringan(ctx, wifi), ada,
            Simpanan.bandwidthTerakhir(ctx,
                if (wifi) "wifi" else "selular"))
    }
    val pemilih = remember {
        // ABR adaptif dengan histeresis lebar (naik sesudah
        // 15 dtk buffer sehat, tahan pilihan 30 dtk, pakai
        // 75% estimasi bandwidth) supaya tidak naik-turun
        // terlalu sering; manual mempersempit kolam override
        // jadi satu ember lewat Kualitas.pilih.
        DefaultTrackSelector(ctx,
            PabrikPilihanMulus()).apply {
            parameters = buildUponParameters()
                .setPreferredTextLanguage("id")
                .setAllowVideoMixedMimeTypeAdaptiveness(true)
                .setMaxVideoSize(1920, 1080)
                .setExceedVideoConstraintsIfNecessary(true)
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                .build()
        }
    }
    val player = remember {
        Sumber.siapkanCache(ctx)
        val (bufferMin, bufferMaks) = batasBufferMs(
            HematData.kebijakan(ctx).wifi,
            ctx.getSystemService(android.app.ActivityManager::class.java)
                ?.memoryClass ?: 0)
        ExoPlayer.Builder(ctx).setTrackSelector(pemilih)
            // Decoder cadangan: bila decoder perangkat keras
            // gagal inisialisasi untuk codec ini, Media3 boleh
            // jatuh ke decoder lain (termasuk perangkat lunak
            // c2.android.* bila ada di perangkat) daripada
            // gagal total. Hanya jalur gagal-inisialisasi;
            // sinkron audio/video tidak diubah. Tanpa
            // ekstensi ffmpeg (tidak ada di dependensi).
            .setRenderersFactory(DefaultRenderersFactory(ctx)
                .setEnableDecoderFallback(true))
            // Meter bersama: ABR membaca estimasi jaringan yang sama
            // dengan yang mengunduh segmen, bertahan antar-episode.
            .setBandwidthMeter(Sumber.meterBandwidth(ctx))
            // Buffer sesudah jalan diatur batasBufferMs. Mulai sesudah 0,5 dtk
            // buffer, lanjut sesudah macet hanya bila 5,0 dtk buffer
            // terkumpul: ambang lama 0,25/1,0 dtk membuat pemutar
            // jalan-macet berulang (panel HP Dandadan ep1
            // 2026-12-23 buffering x15, segmen pertama 3,3 MB
            // selesai 7,4 dtk) karena 1 dtk media habis sebelum
            // segmen berikut tiba. Frame pertama tetap cepat
            // (0,5 dtk media dari irisan segmen pertama), sesudah
            // macet tidak berkedip. ABR menyesuaikan ember.
            .setLoadControl(DefaultLoadControl.Builder()
                .setBufferDurationsMs(bufferMin, bufferMaks, 500, 5_000)
                // Utamakan durasi buffer daripada ukuran byte: di 4G
                // naik-turun kualitas varian berubah, target waktu
                // buffer tetap tercapai (fitur Media3 terbuka).
                .setPrioritizeTimeOverSizeThresholds(true)
                // Simpan 30 dtk ke belakang: geser mundur tidak
                // mengunduh ulang segmen yang baru diputar.
                .setBackBuffer(30_000, true).build())
            .setAudioAttributes(AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true)
            .setHandleAudioBecomingNoisy(true)
            .build().also { p -> // DEBUG-WAKTU rincian muat pertama
                p.addAnalyticsListener(object : AnalyticsListener {
                    override fun onLoadCompleted(
                        eventTime: AnalyticsListener.EventTime,
                        loadEventInfo: androidx.media3.exoplayer.source
                            .LoadEventInfo,
                        mediaLoadData: androidx.media3.exoplayer.source
                            .MediaLoadData,
                    ) {
                        val jenis = when {
                            mediaLoadData.dataType == C.DATA_TYPE_MANIFEST ->
                                "playlist"
                            mediaLoadData.trackType == C.TRACK_TYPE_VIDEO ->
                                "video"
                            mediaLoadData.trackType == C.TRACK_TYPE_AUDIO ->
                                "audio"
                            // Segmen TS muxed (video+audio satu
                            // berkas): trackType UNKNOWN, dulu tidak
                            // tercatat segV 0KB di panel HP.
                            mediaLoadData.dataType == C.DATA_TYPE_MEDIA ->
                                "video"
                            else -> ""
                        }
                        if (jenis.isNotEmpty()) DebugWaktu.muatPertama(
                            jenis, loadEventInfo.bytesLoaded)
                        // Proksi TTFB terpisah: muat playlist
                        // kecil didominasi jeda respons host.
                        // Dikeluarkan dari sampel bandwidth
                        // segmen, dimasukkan lagi saat prediksi
                        // ambil segmen berikut (AdaptifPutar).
                        if (jenis == "playlist")
                            pengukurSegmen.catatTtfb(
                                loadEventInfo.loadDurationMs)
                        // Throughput segmen nyata calon kini:
                        // hanya segmen media cukup besar, bukan
                        // playlist/sub. Durasi unduh nyata dari
                        // Media3, bukan selisih cap waktu panel.
                        if (jenis == "video" &&
                            loadEventInfo.bytesLoaded >= 32_768) {
                            pengukurSegmen.catat(
                                loadEventInfo.bytesLoaded,
                                loadEventInfo.loadDurationMs)
                        }
                    }
                })
            }
    }
    val siklus = (ctx.cariActivity() as? ComponentActivity)?.lifecycle
    LaunchedEffect(iklanSelesai) {
        if (!iklanSelesai) player.pause()
        // Iklan habis saat aplikasi di latar: jangan putar diam-diam.
        else if (siklus?.currentState?.isAtLeast(Lifecycle.State.STARTED) == false)
            ingin = false
        else if (ingin) player.play()
    }

    /**
     * Simpan posisi PERSIS kini dari player (bukan state
     * loop 500ms yang bisa basi): dipanggil saat jeda,
     * seek selesai, ON_STOP, dan dispose. Posisi 0 =
     * reset progres episode ini.
     */
    fun simpanPosisiKini(posisiOverride: Long? = null) {
        val adaMedia = player.mediaItemCount > 0
        val posKini = (posisiOverride
            ?: if (adaMedia) player.currentPosition else posisi)
            .coerceAtLeast(0)
        val durKini = if (player.duration > 0) player.duration
            else durasi
        when (keputusanSimpanPosisi(adaMedia, posKini)) {
            KeputusanSimpanPosisi.SIMPAN -> {
                posisi = posKini
                if (durKini > 0) durasi = durKini
                Simpanan.simpanProgres(ctx, Progres(
                    judul.id, episode, posKini, durKini,
                    judul.judul, judul.poster))
                unduhanLokal?.let {
                    PengelolaUnduhan.catatPosisi(
                        ctx, it.kunci, posKini) }
            }
            KeputusanSimpanPosisi.RESET -> {
                posisi = 0
                Simpanan.resetProgresEpisode(
                    ctx, judul.id, episode)
                unduhanLokal?.let {
                    PengelolaUnduhan.catatPosisi(
                        ctx, it.kunci, 0) }
            }
            KeputusanSimpanPosisi.LEWATI -> Unit
        }
    }

    fun siapkan(c: Calon, posisiAwal: Long) {
      try {
        com.animekit.app.data.LaporanGalat.jejak("siapkan penyedia=${c.penyedia} selaras=${c.selaras} " +
            "bersih=${c.bersih} mp4=${c.url.contains(".mp4")}")
        // FAIL-CLOSED bersih mutlak: calon tidak bersih,
        // sub menempel, atau selaras=false tidak pernah
        // prepare, dalam keadaan apa pun. Lompat ke calon
        // bersih+selaras berikutnya se-audio yang sama;
        // tidak ada = gagal jujur tanpa cadangan menempel.
        if (!c.bersih || c.subMenempel || !c.selaras) {
            val berikut = calon.withIndex().firstOrNull {
                it.index > indeks && it.value.dub == c.dub &&
                    it.value.bersih && !it.value.subMenempel &&
                    it.value.selaras }
            if (berikut != null) {
                indeks = berikut.index
                siapkan(berikut.value, posisiAwal)
            } else {
                gagal = true; memuat = false
                com.animekit.app.data.LaporanGalat.kejadian("Tidak ada sumber bersih selaras", "id=${judul.id} ep=$episode")
            }
            return
        }
        val subs = mutableListOf<MediaItem.SubtitleConfiguration>()
        // Sub Indonesia sudah menempel di video: tanpa konfigurasi sub
        // sampingan sama sekali, apa pun pilihan penonton (sub ganda).
        if (!c.subMenempel) {
        // Sub sampingan TIDAK dipasang ke MediaItem: yang tampil hanya
        // overlay sendiri, dan 404 pada VTT sampingan fatal bagi video.
        }
        // URL HLS tanpa akhiran .m3u8 (proxy/sumber baru) wajib
        // mime eksplisit: tanpa ini pemutar membacanya sebagai
        // berkas biasa dan gagal total di semua judul yang calon
        // teratasnya dari jalur itu (AoT/A Silent Voice 2026-12-17).
        val lokal = c.url.startsWith("file:") ||
            c.url.startsWith("content:")
        val mp4 = c.subMenempel || c.url.contains(".mp4") ||
            c.url.contains("pixeldrain.com/api/file/") ||
            c.url.contains("googlevideo.com/videoplayback")
        val item = MediaItem.Builder().setUri(c.url)
            // Berkas lokal .ts/.mp4 dibaca pengekstrak progresif
            // Media3 dari isinya; mime HLS hanya untuk streaming.
            .apply { if (!mp4 && !lokal)
                setMimeType(MimeTypes.APPLICATION_M3U8) }
            .setSubtitleConfigurations(subs).build()
        // Semua header penyedia ikut (Referer + Origin); tanpa Origin
        // sebagian host segmen menjawab 403 walau master lolos.
        // Pemutar wajib memakai tumpukan jaringan yang sama dengan
        // validasi calon (OkHttp: HTTP/2, alihan https<->http, header
        // persis). Dulu pemutar memakai HttpURLConnection bawaan:
        // calon lolos validasi OkHttp di HP tetapi gagal dimuat
        // pemutar di semua judul (laporan pengguna 2026-12-17).
        val pabrik = OkHttpDataSource.Factory(Katalog.http.newBuilder()
            .addInterceptor(PenambahResolusi)
            .addInterceptor(PlaylistLangsung).build())
            // Byte segmen ikut terukur meter bersama di atas.
            .setTransferListener(Sumber.meterBandwidth(ctx).transferListener)
            .setUserAgent("Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/149.0.0.0 Mobile Safari/537.36")
            .setDefaultRequestProperties(c.headers.ifEmpty { mapOf("Referer" to c.referer) })
        // Segmen media lewat Cronet Play Services bila siap
        // (HTTP/2, QUIC/HTTP/3), playlist tetap OkHttp persis
        // di atas (cache pra-ambil + RESOLUTION + XOR utuh).
        // Cronet tidak tersedia/gagal membuka segmen = OkHttp
        // untuk permintaan yang sama, tanpa ganti calon.
        val pabrikTransport = TransportSegmen.pabrik(
            ctx, pabrik,
            c.headers.ifEmpty { mapOf("Referer" to c.referer) },
            urlPlaylist = if (mp4) "" else c.url,
            pendengar = Sumber.meterBandwidth(ctx).transferListener)
        // Playlist ter-XOR sumber keenam dibuka lapisan DataSource;
        // calon lain kunci kosong = pabrik apa adanya.
        val pabrikPlaylist = Sumber.pabrikPlaylist(
            pabrikTransport, c.kunciPlaylist, c.url)
        // Berkas lokal wajib lewat DefaultDataSource (file://),
        // transport jaringan hanya bisa http.
        val pabrikSumber: androidx.media3.datasource.DataSource.Factory =
            if (lokal) DefaultDataSource.Factory(ctx)
            else Sumber.pabrikCache(pabrikPlaylist)
        // DefaultMediaSourceFactory menggabungkan subtitle sampingan ke HLS;
        // HlsMediaSource langsung mengabaikannya (bug sub tidak tampil 1.0.0).
        // Pilihan kualitas tampil sejak awal dari varian master calon
        // (validasi), digabung trek pemutar begitu terbaca. Pilihan
        // manual penonton dipertahankan saat ganti calon/sub.
        kualitasAda = Kualitas.lebur(calon.ifEmpty { listOf(c) }, c.dub)
        // Label kualitas sejak prepare: manual = ember terpilih
        // atau terdekat nyata calon ini; Otomatis = perkiraan
        // mulai aman 720p/terdekat sampai trek ABR terbaca.
        // Trek terpilih memperbarui label apa adanya.
        kualitasJalan = Kualitas.terdekat(
            if (kualitasPilih == Kualitas.OTOMATIS) 720 else kualitasPilih,
            Kualitas.emberCalon(c)) ?:
            if (kualitasPilih == Kualitas.OTOMATIS) 0 else kualitasPilih
        DebugWaktu.modeKualitas(kualitasPilih) // DEBUG-WAKTU
        DebugWaktu.kualitasJalan(kualitasJalan) // DEBUG-WAKTU
        pemilih.parameters = pemilih.buildUponParameters()
            // Calon audio banyak bahasa: kunci trek Jepang eksplisit,
            // bawaan pemutar bisa memilih bahasa lain. Calon lain
            // tanpa preferensi (dub tetap audio bawaannya).
            .setPreferredAudioLanguages(
                *(if (c.dub) arrayOf("eng", "en") else if (c.audioJpn) arrayOf("jpn", "ja") else emptyArray<String>()))
            .setPreferredTextLanguage("id")
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, pilihanSub == "off" || c.subMenempel)
            .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
            // Otomatis: batas hanya maks 1080p, ABR bebas memilih
            // 480..1080 mengikuti bandwidth/buffer (kolam ember
            // dipasang Kualitas.pilih begitu trek terbaca).
            // Manual: batas ukuran+bitrate persis ember pilihan
            // sejak prepare, override trek menguncinya.
            // exceed=true hanya supaya ember nyata terdekat tetap
            // bisa tampil bila jalur ini tidak punya ember itu.
            .setExceedVideoConstraintsIfNecessary(true)
            // Batas tetap untuk semua pilihan: ember diatur
            // BatasEmber sehingga ganti kualitas tidak memuat ulang.
            .setMaxVideoSize(1920, 1080)
            .setMaxVideoBitrate(4_500_000)
            .build()
        BatasEmber.kunci =
            if (kualitasPilih == Kualitas.OTOMATIS) 0 else kualitasPilih
        BatasEmber.maks =
            if (kualitasPilih != Kualitas.OTOMATIS) 0
            else emberMaksOtomatis.value.takeIf { it > 0 }
                ?: capAwalOtomatis(emptyList())
        // Timer macet wajib mulai dari nol untuk calon ini: timer
        // lama membuat calon berikutnya hanya dapat sisa waktu
        // dan semua calon habis bergiliran (audit 2026-12-17).
        macetSejak = 0; tanpaBingkai = 0
        // Cache segmen HP pola Anidesu lewat pabrikCache: hanya
        // segmen media yang di-cache (putar ulang/lanjut dari
        // lokal), playlist selalu segar dari jaringan sehingga
        // racun playlist basi 2026-12-17 tidak terulang.
        // Resume/seek ke keyframe terdekat: posisi resume di
        // tengah GOP membuat frame hitam sampai IDR berikut
        // (Death Note ep1 resume 1:33 siap 810ms frame '-',
        // segV 331KB). Snap ke awal segmen berisi posisi.
        player.setSeekParameters(SeekParameters.CLOSEST_SYNC)
        // Unduhan audio terpisah: video dan audio berkas
        // pendamping digabung satu sumber; sub tetap overlay
        // mengikuti jam video yang sama.
        val sumberPutar = if (c.urlAudioLokal.isNotBlank()) {
            val pabrikLokal = ProgressiveMediaSource.Factory(
                DefaultDataSource.Factory(ctx))
            MergingMediaSource(
                pabrikLokal.createMediaSource(item),
                pabrikLokal.createMediaSource(
                    MediaItem.fromUri(c.urlAudioLokal)))
        } else DefaultMediaSourceFactory(pabrikSumber)
            .setLoadErrorHandlingPolicy(kebijakanGalatPutar())
            .createMediaSource(item)
        // Niat putar dipasang SEBELUM prepare(): prepare langsung memicu
        // BUFFERING, dan pendengar menyalin playWhenReady ke "ingin".
        // Bila masih false (pemutar baru), video mulai dalam keadaan jeda.
        val mauMain = ingin && iklanSelesai &&
            siklus?.currentState?.isAtLeast(Lifecycle.State.STARTED) != false
        player.playWhenReady = mauMain
        // Selama iklan, niat putar disimpan untuk sesudah iklan.
        if (iklanSelesai) ingin = mauMain
        player.setPlaybackSpeed(kecepatan)
        player.setMediaSource(sumberPutar, posisiAwal)
        DebugWaktu.prepare() // DEBUG-WAKTU
        player.prepare()
        // Video yang dijeda tetap dijeda saat ganti subtitel,
        // audio, kualitas, atau calon.
        bingkai = false; sudahKunciAwal = false
        sudahBatasTanpaEmber = false; sudahSentakAwal = false
      } catch (e: Exception) {
        android.util.Log.e("AnimekitPutar", "siapkan gagal", e)
        com.animekit.app.data.LaporanGalat.catat("pemutar: siapkan() gagal", e)
        gagal = true; memuat = false
      }
    }

    // lompatKeluarga: macet/error wajib lompat ke keluarga gudang
    // lain (vidtube+megaplay satu keluarga), bukan tetangga
    // antrean berikutnya. Pilihan manual penonton tidak dilompatkan.
    // Calon audio terpilih = yang terbaik, bukan yang pertama:
    // bersih + selaras + sub tidak menempel + sub Indonesia.
    fun indeksAudioTerbaik(daftar: List<Calon>, dub: Boolean): Int =
        daftar.withIndex().filter { it.value.dub == dub &&
            it.value.bersih && it.value.selaras &&
            !it.value.subMenempel }
            .maxWithOrNull(compareBy(
                { it.value.bersih }, { it.value.selaras },
                { !it.value.subMenempel },
                { it.value.subs.any { s -> s.lang == "id" } },
                { it.value.kualitas.isNotEmpty() }))?.index ?: -1

    // Indeks mulai: pilihan audio tersimpan bila calonnya nyata
    // ada; tidak ada = calon pertama (Jepang) tanpa menghapus
    // pilihan tersimpan.
    fun indeksMulai(daftar: List<Calon>): Int {
        // Bawaan Jepang: calon bersih+selaras pertama
        // (urutSehat sudah menaruh dub paling belakang).
        // Tidak ada yang bersih: 0, siapkan gagal jujur.
        if (daftar.isEmpty()) return 0
        if (pilihanDub) {
            val i = indeksAudioTerbaik(daftar, true)
            if (i >= 0) return i
        }
        val pertama = daftar.indexOfFirst {
            it.bersih && it.selaras && !it.subMenempel }
        return if (pertama >= 0) pertama else 0
    }

    var galatJaringanLokal = false
    fun gantiCalon(berikutnya: Int, blacklist: Boolean = true,
                   lompatKeluarga: Boolean = blacklist,
                   gantiAudio: Boolean = false) {
        if (blacklist && !galatJaringanLokal) calon.getOrNull(indeks)?.let { c ->
            runCatching { java.net.URI(c.url).host }.getOrNull()
                ?.let { hostMati = hostMati + it
                    // Host gagal dicatat lokal: episode berikut host
                    // ini turun antrean, tidak dicoba pertama lagi.
                    Simpanan.catatHost(ctx, it, sukses = false) }
        }
        // Gagal jalur saat kualitas manual dipilih: lompat ke calon
        // berikutnya yang punya ember itu, jangan turun kualitas
        // diam-diam. Tidak ada = urutan biasa.
        // Ganti jalur dahulukan penyedia BERBEDA: antrean kepala bisa
        // berisi pintu cepat + penyedia utama satu keluarga gudang,
        // mengganti ke tetangga sekeluarga mengulang macet yang sama
        // (susunan sumber, perintah pengguna 2026-12-17).
        val penyediaGagal = calon.getOrNull(indeks)?.penyedia
        // Beda KELUARGA gudang, bukan sekadar beda nama penyedia:
        // vidtube macet tidak boleh pindah ke megaplay (gudang
        // sama) selama ada keluarga lain bersub selaras; megaplay
        // hanya jalan terakhir bila keluarga lain tidak ada.
        // Audio kini dipertahankan kecuali penonton sendiri
        // mengganti audio (gantiAudio).
        val dubKini = if (gantiAudio)
            calon.getOrNull(berikutnya)?.dub ?: pilihanDub
        else calon.getOrNull(indeks)?.dub ?: pilihanDub
        val bedaPenyedia = if (lompatKeluarga && berikutnya < calon.size)
            Sumber.indeksBedaKeluarga(calon, berikutnya,
                penyediaGagal, dubKini) {
                kualitasPilih == 0 || Kualitas.punya(it, kualitasPilih) }
            else null
        val tujuan = bedaPenyedia ?: if (berikutnya < calon.size &&
            calon[berikutnya].dub != dubKini)
            // Tujuan berikutnya beda audio: cari se-audio
            // sesudahnya, tidak diam-diam ganti dub/sub.
            (berikutnya until calon.size).firstOrNull {
                calon[it].dub == dubKini && calon[it].bersih &&
                    calon[it].selaras && !calon[it].subMenempel &&
                    (kualitasPilih == 0 ||
                        Kualitas.punya(calon[it], kualitasPilih)) }
                ?: berikutnya
        else if (kualitasPilih > 0 && berikutnya < calon.size &&
            !Kualitas.punya(calon[berikutnya], kualitasPilih))
            (berikutnya until calon.size).firstOrNull {
                calon[it].dub == dubKini && calon[it].bersih &&
                    calon[it].selaras && !calon[it].subMenempel &&
                    Kualitas.punya(calon[it], kualitasPilih) }
                ?: berikutnya
        else berikutnya
        if (tujuan < calon.size) {
            val berikutnya = tujuan
            // Koreksi posisi sebesar selisih geser timeline antarcalon,
            // supaya adegan dan sub tidak melompat saat ganti calon.
            val posisiTujuan = posisiUntukCalon(
                if (player.mediaItemCount > 0)
                    player.currentPosition else posisi,
                calon.getOrNull(indeks)?.geserSubMs ?: 0L,
                calon[berikutnya].geserSubMs,
                if (player.duration > 0) player.duration
                else durasi)
            indeks = berikutnya
            siapkan(calon[berikutnya], posisiTujuan)
            return
        }
        // Calon habis: cari ulang segar tanpa host yang terbukti mati,
        // jangan langsung menyerah (pola aplikasi serupa).
        // Cari ulang sampai 3 putaran, tiap putaran host mati
        // dikecualikan: satu putaran bisa habis di calon utama yang
        // mati semua sebelum cadangan sempat ikut (Your Lie in
        // April ep1 gagal total 2026-12-17).
        if (sudahCariUlang < 3) {
            sudahCariUlang += 1; memuat = true
            scope.launch {
                val mulaiLangsung = java.util.concurrent.atomic.AtomicBoolean(false)
                val baru = withTimeoutOrNull(24000) { Sumber.calon(judul.id, episode,
                    kecualiHost = hostMati, paksaSegar = true,
                    cadanganId = judul.cadanganId,
                    cadanganRute = judul.cadanganRute,
                    bersihTambahan = judul.bersihTambahan,
                    tolakPenyedia = judul.tolakPenyedia,
                    cadanganEpisode = judul.cadanganEpisode,
                    judulTeks = judul.judul, donghua = "donghua" in judul.baris,
                    onPertama = { daftar ->
                        if (daftar.isNotEmpty() && mulaiLangsung.compareAndSet(false, true))
                            scope.launch {
                                val pertama = Simpanan.urutSehat(ctx, daftar)
                                calon = pertama + calon.filter { c ->
                                    pertama.none { it.url == c.url } }
                                indeks = indeksMulai(calon)
                                memuat = false; gagal = false
                                siapkan(calon[indeks], posisiUntukCalon(posisi, 0L, calon[indeks].geserSubMs, durasi))
                            }
                    }) } ?: emptyList()
                if (mulaiLangsung.get()) {
                    if (baru.isNotEmpty())
                        calon = calon + baru.filter { c -> calon.none { it.url == c.url } }
                } else {
                    memuat = false
                    if (baru.isEmpty()) {
                        sebabGagalRes =
                            com.animekit.app.R.string.video_gagal_semua_mati
                        gagal = true
                        com.animekit.app.data.LaporanGalat.kejadian("Semua sumber video habis", "id=${judul.id} ep=$episode")
                    }
                    else { calon = Simpanan.urutSehat(ctx, baru)
                        indeks = indeksMulai(calon); siapkan(calon[indeks], posisiUntukCalon(posisi, 0L, calon[indeks].geserSubMs, durasi)) }
                }
            }
        } else {
            sebabGagalRes =
                com.animekit.app.R.string.video_gagal_semua_mati
            gagal = true; memuat = false
        }
    }

    fun cobaLagi() {
        gagal = false; memuat = true; sudahCariUlang = 0; totalTanpaBingkai = 0
        ingin = true // Coba lagi berarti ingin memutar.
        if (offline) {
            calon.getOrNull(indeks)?.let { siapkan(it, posisi) }
            memuat = false
            return
        }
        scope.launch {
            val mulaiLangsung = java.util.concurrent.atomic.AtomicBoolean(false)
            val baru = withTimeoutOrNull(24000) { Sumber.calon(judul.id, episode,
                kecualiHost = hostMati, paksaSegar = true,
                    cadanganId = judul.cadanganId,
                    cadanganRute = judul.cadanganRute,
                    bersihTambahan = judul.bersihTambahan,
                    tolakPenyedia = judul.tolakPenyedia,
                    cadanganEpisode = judul.cadanganEpisode,
                    judulTeks = judul.judul, donghua = "donghua" in judul.baris,
                    onPertama = { daftar ->
                        if (daftar.isNotEmpty() && mulaiLangsung.compareAndSet(false, true))
                            scope.launch {
                                val pertama = Simpanan.urutSehat(ctx, daftar)
                                calon = pertama + calon.filter { c ->
                                    pertama.none { it.url == c.url } }
                                indeks = indeksMulai(calon)
                                memuat = false; gagal = false
                                siapkan(calon[indeks], posisiUntukCalon(posisi, 0L, calon[indeks].geserSubMs, durasi))
                            }
                    }) } ?: emptyList()
            // Semua host sudah dikecualikan tapi tetap kosong: coba sekali
            // lagi tanpa pengecualian, host bisa pulih.
            val akhir = if (baru.isEmpty() && hostMati.isNotEmpty()) {
                hostMati = emptySet()
                withTimeoutOrNull(24000) { Sumber.calon(judul.id, episode, paksaSegar = true,
                    cadanganId = judul.cadanganId, cadanganRute = judul.cadanganRute,
                    bersihTambahan = judul.bersihTambahan,
                    tolakPenyedia = judul.tolakPenyedia,
                    cadanganEpisode = judul.cadanganEpisode,
                    judulTeks = judul.judul, donghua = "donghua" in judul.baris) } ?: emptyList()
            } else baru
            if (mulaiLangsung.get()) {
                if (akhir.isNotEmpty()) {
                    calon = calon + akhir.filter { c -> calon.none { it.url == c.url } }
                    // Dub pilihan tersimpan baru tiba di daftar
                    // penuh: pindah sekali, posisi dipertahankan.
                    if (pilihanDub && !audioManual &&
                        calon.getOrNull(indeks)?.dub != true)
                        indeksAudioTerbaik(calon, true)
                            .takeIf { it >= 0 }
                            ?.let { gantiCalon(it, blacklist = false, gantiAudio = true) }
                }
            } else {
                memuat = false
                if (akhir.isEmpty()) {
                    sebabGagalRes = sebabDariPencarian(); gagal = true
                }
                else { calon = Simpanan.urutSehat(ctx, akhir)
                    indeks = indeksMulai(calon); siapkan(calon[indeks], posisiUntukCalon(posisi, 0L, calon[indeks].geserSubMs, durasi)) }
            }
        }
    }

    LaunchedEffect(judul.id, episode) {
      try {
        DebugWaktu.masuk(judul.id, episode) // DEBUG-WAKTU
        com.animekit.app.data.LaporanGalat.jejak("pemutar mulai id=${judul.id} ep=$episode")
        memuat = true; gagal = false; indeks = 0
        // Posisi tersimpan + durasi katalog tampil seketika, bukan 0:00/0:00.
        posisi = Simpanan.progresEpisode(ctx, judul.id, episode)
            ?.takeIf { !tamat(it.posisi, it.durasi) }?.posisi ?: 0L
        durasi = judul.durasiDetik * 1000L
        hostMati = emptySet(); sudahCariUlang = 0; bingkai = false
        // Mode kualitas dari simpanan (bawaan Otomatis; manual
        // pilihan penonton dihormati lintas episode/judul).
        kualitasPilih = Simpanan.modeKualitas(ctx)
        kualitasAda = emptyList(); kualitasJalan = 0
        kualitasManual = kualitasPilih != Kualitas.OTOMATIS
        DebugWaktu.modeKualitas(kualitasPilih) // DEBUG-WAKTU
        masukMs = System.currentTimeMillis()
        sudahPindahKualitas = false
        // Sub dan calon dicari paralel: sub ditunggu dulu membuat
        // layar stuck Memuat walau calon sudah siap (Black Clover
        // ep1 2026-12-17). Pilihan bahasa dari simpanan penonton
        // (bawaan sub Bahasa Indonesia, audio Jepang).
        pilihanSub = Simpanan.bahasaSub(ctx)
        pilihanDub = Simpanan.bahasaAudio(ctx) == "en"
        audioManual = false
        if (unduhanLokal != null) {
            // Offline: tidak ada pencarian calon, tidak ada sub
            // jaringan. Audio dan kualitas persis yang diunduh;
            // sub dari berkas pendamping mengikuti jam video.
            val item = unduhanLokal
            val berkas = PengelolaUnduhan.berkasVideo(ctx, item)
            val berkasAudio = PengelolaUnduhan.berkasAudio(ctx, item)
            val urlVideoLokal = when {
                berkas.exists() && berkas.length() > 0 ->
                    "file://" + berkas.absolutePath
                item.uriVideo.isNotBlank() -> item.uriVideo
                else -> ""
            }
            val urlAudioLokal = when {
                !item.adaAudioTerpisah -> ""
                berkasAudio.exists() && berkasAudio.length() > 0 ->
                    "file://" + berkasAudio.absolutePath
                item.uriAudio.isNotBlank() -> item.uriAudio
                else -> ""
            }
            if (urlVideoLokal.isBlank() ||
                (item.adaAudioTerpisah && urlAudioLokal.isBlank())) {
                sebabGagalRes =
                    com.animekit.app.R.string.video_gagal_berkas
                gagal = true; memuat = false
                com.animekit.app.data.LaporanGalat.kejadian(
                    "Berkas unduhan tidak ditemukan",
                    "id=${judul.id} ep=$episode folderPilihan=" +
                        item.uriVideo.isNotBlank())
                return@LaunchedEffect
            }
            val petaUriSub = runCatching {
                org.json.JSONObject(item.uriSub)
            }.getOrDefault(org.json.JSONObject())
            pilihanDub = item.audio == "en"
            if (pilihanSub != "off" &&
                pilihanSub !in item.subBahasa)
                pilihanSub = item.subBahasa.firstOrNull() ?: "off"
            val calonLokal = Calon(
                url = urlVideoLokal,
                urlAudioLokal = urlAudioLokal,
                referer = "", label = "Unduhan",
                tinggi = item.kualitas,
                kualitas = listOf(item.kualitas),
                subs = item.subBahasa.map { bahasa ->
                    val subLokal = PengelolaUnduhan
                        .berkasSub(ctx, item, bahasa)
                    SubBerkas(bahasa, when {
                        subLokal.exists() ->
                            "file://" + subLokal.absolutePath
                        petaUriSub.optString(bahasa).isNotBlank() ->
                            petaUriSub.optString(bahasa)
                        // Satu berkas MP4: sub tertanam trek tx3g
                        // dibaca dari berkas videonya sendiri.
                        item.satuBerkas -> "tanam://$bahasa"
                        else -> ""
                    })
                },
                dub = item.audio == "en",
                bersih = true, selaras = true)
            calon = listOf(calonLokal)
            indeks = 0
            // Berkas offline satu kualitas: mode Otomatis
            // menampilkan kualitas unduhan apa adanya, pilihan
            // manual streaming tidak memotong berkas lokal.
            kualitasPilih = Kualitas.OTOMATIS
            kualitasManual = false
            kualitasAda = listOf(item.kualitas)
            kualitasJalan = item.kualitas
            if (durasi <= 0 && item.durasiDetik > 0)
                durasi = item.durasiDetik * 1000L
            // Progres episode ini menang; tamat = mulai 0,
            // tidak jatuh ke posisi unduhan lama. Posisi
            // unduhan hanya bila belum ada progres episode.
            val progEp = Simpanan.progresEpisode(
                ctx, judul.id, episode)
            val awalLokal = when {
                progEp == null -> item.posisiTontonan
                tamat(progEp.posisi, progEp.durasi) -> 0L
                else -> progEp.posisi
            }
            posisi = awalLokal
            memuat = false
            siapkan(calonLokal, awalLokal)
            return@LaunchedEffect
        }
        scope.launch {
            val s = withTimeoutOrNull(6000) {
                Katalog.subIndonesia(judul.id, episode) }
            if (s != null) subId = s
        }
        // Sub Indonesia gagal sekali (4G) tidak boleh menyerah seumur
        // layar (audit donghua 2026-12-16): coba lagi di latar, video
        // tidak ditahan. Pilihan manual penonton tidak ditimpa.
        if (subId == null) scope.launch {
            repeat(4) {
                delay(3000)
                val s = Katalog.subIndonesia(judul.id, episode)
                if (s != null && subId == null) {
                    subId = s
                    return@launch
                }
            }
        }
        // Alur benar (pengguna 2026-12-17 03:32): calon bersih
        // pertama langsung diputar begitu tiba, cadangan dicari
        // di belakang layar dan digabung ke antrean, sub diambil
        // paralel di atas dan tidak menahan video, macet ganti
        // jalur otomatis. Berlaku semua judul/episode.
        val awal = Simpanan.progresEpisode(ctx, judul.id, episode)
            ?.takeIf { !tamat(it.posisi, it.durasi) }?.posisi ?: 0L
        posisi = awal
        val mulaiLangsung = java.util.concurrent.atomic.AtomicBoolean(false)
        val daftarPenuh = Simpanan.urutSehat(ctx, withTimeoutOrNull(24000) {
            Sumber.calon(judul.id, episode, cadanganId = judul.cadanganId,
            cadanganRute = judul.cadanganRute,
            bersihTambahan = judul.bersihTambahan,
            tolakPenyedia = judul.tolakPenyedia,
            cadanganEpisode = judul.cadanganEpisode,
                    judulTeks = judul.judul, donghua = "donghua" in judul.baris,
                    onPertama = { daftar ->
                        if (daftar.isNotEmpty() && mulaiLangsung.compareAndSet(false, true))
                            scope.launch {
                                val pertama = Simpanan.urutSehat(ctx, daftar)
                                calon = pertama + calon.filter { c ->
                                    pertama.none { it.url == c.url } }
                                indeks = indeksMulai(calon); memuat = false
                                DebugWaktu.calonTiba("", calon[indeks].selaras) // DEBUG-WAKTU
                                android.util.Log.i("AnimekitPutar",
                                    "calonPertama langsung penyedia=${calon[indeks].penyedia} " +
                                    "bersih=${calon[indeks].bersih} selaras=${calon[indeks].selaras}")
                                siapkan(calon[indeks], awal)
                            }
                    }) } ?: emptyList())
        if (mulaiLangsung.get()) {
            // Jalur kini tidak diganggu; cadangan penuh antre di belakang.
            if (daftarPenuh.isNotEmpty()) {
                calon = calon + daftarPenuh.filter { c -> calon.none { it.url == c.url } }
                // Pengecualian satu: dub adalah pilihan tersimpan
                // penonton dan baru tiba sekarang, pindah sekali
                // dengan posisi dipertahankan.
                if (pilihanDub && !audioManual &&
                    calon.getOrNull(indeks)?.dub != true)
                    indeksAudioTerbaik(calon, true)
                        .takeIf { it >= 0 }
                        ?.let { gantiCalon(it, blacklist = false, gantiAudio = true) }
            }
        } else if (daftarPenuh.isEmpty()) {
            sebabGagalRes = sebabDariPencarian()
            gagal = true; memuat = false
            com.animekit.app.data.LaporanGalat.kejadian("Sumber video tidak ditemukan", "id=${judul.id} ep=$episode")
        }
        else {
            calon = daftarPenuh
            indeks = indeksMulai(calon)
            DebugWaktu.calonTiba("", calon[indeks].selaras) // DEBUG-WAKTU
            siapkan(calon[indeks], awal)
            memuat = false
        }
      } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        android.util.Log.e("AnimekitPutar", "muat gagal", e)
        com.animekit.app.data.LaporanGalat.catat("pemutar: muat sumber gagal", e)
        gagal = true; memuat = false
      }
    }

    // Kerja latar (probe kualitas, cari sumber lengkap, pra-ambil
    // episode berikut) berebut bandwidth dengan segmen video bila
    // jalan sejak frame pertama: di 4G lambat buffer tidak pernah
    // terbentuk dan video macet di tengah (Beerus ep1 0:29,
    // 2026-12-17). Semua kerja latar menunggu buffer di depan
    // sehat dulu; batas tunggu supaya panel/episode berikut tetap
    // akhirnya dilengkapi di jaringan yang tidak pernah sehat.
    suspend fun tungguBufferSehat(minDepanMs: Long = 20_000,
                                  maksTungguMs: Long = 90_000): Boolean {
        val mulai = System.currentTimeMillis()
        while (System.currentTimeMillis() - mulai < maksTungguMs) {
            if (bingkai &&
                player.bufferedPosition - player.currentPosition >= minDepanMs)
                return true
            delay(1_000)
        }
        return bingkai &&
            player.bufferedPosition - player.currentPosition >= minDepanMs
    }

    // Ember calon antrean ganti-jalur dilengkapi di latar (probe
    // master saja) supaya panel lebur lengkap 4 kualitas nyata;
    // frame pertama tidak ditahan. Probe gagal diulang sekali
    // lagi sesudah jeda: dulu url ditandai sudah-diprobe SEBELUM
    // probe jalan, jadi satu kegagalan 4G membuat ember 720/480
    // hilang seumur layar (Steins;Gate ep1 2026-12-17).
    var percobaanProbe by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    LaunchedEffect(calon, indeks, kualitasPilih, kualitasManual) {
        kualitasAda = Kualitas.lebur(calon, calon.getOrNull(indeks)?.dub ?: pilihanDub)
        val perlu = calon.filter { it.kualitas.isEmpty() && !it.subMenempel &&
            (percobaanProbe[it.url] ?: 0) < 2 }
        if (perlu.isNotEmpty()) {
            // Jalur kini terbukti tanpa ember bawaan (mis. hanya
            // 1080p) dan calon bersih+selaras lain kualitasnya
            // belum diketahui server: probe SEKARANG, jangan
            // tunggu buffer sehat 20 dtk. Menunggu membuat
            // jendela ambil-alih 720p keburu habis dan episode
            // jalan 1080p terus (Scissor Seven S3 ep1 HP
            // 2026-12-20: calon hanya-1080p menang, strmcx
            // kualitas kosong dari server). Probe master kecil,
            // frame pertama tidak ditahan.
            val kini = calon.getOrNull(indeks)
            val buruBawaan = kualitasManual && kini != null &&
                !kini.dub && kini.bersih && kini.selaras &&
                Kualitas.emberCalon(kini).isNotEmpty() &&
                !Kualitas.punya(kini, kualitasPilih) &&
                perlu.any { !it.dub && it.bersih && it.selaras }
            if (!buruBawaan) tungguBufferSehat()
            if (perlu.any { (percobaanProbe[it.url] ?: 0) >= 1 }) delay(3000)
            percobaanProbe = percobaanProbe +
                perlu.associate { it.url to ((percobaanProbe[it.url] ?: 0) + 1) }
            val lengkap = Sumber.lengkapiKualitas(calon)
            if (lengkap != calon) calon = lengkap
            kualitasAda = Kualitas.lebur(lengkap, calon.getOrNull(indeks)?.dub ?: pilihanDub)
        }
    }

    // Ember MANUAL tersimpan wajib menang walau calon tanpa
    // ember itu tiba duluan: pindah sekali di awal episode ke
    // calon bersih+selaras ber-ember itu. Otomatis tidak
    // pernah pindah demi kualitas (tujuanBawaan menolak 0).
    LaunchedEffect(calon, indeks, kualitasPilih, kualitasManual,
        sudahPindahKualitas) {
        val tujuan = Kualitas.tujuanBawaan(calon, indeks, kualitasPilih,
            kualitasManual, sudahPindahKualitas,
            System.currentTimeMillis() - masukMs)
        if (tujuan != null) {
            sudahPindahKualitas = true
            gantiCalon(tujuan, blacklist = false)
        }
    }

    // Balapan awal memotong sumber lambat demi frame pertama
    // cepat, jadi panel lebur bisa kehilangan ember sumber yang
    // belum terkumpul (Steins;Gate ep1 hanya 1080/360 padahal
    // jalur 720/480 ada). Sesudah putar mulai, semua sumber
    // dicari lengkap sekali di latar dan calon barunya ditambah
    // ke antrean (indeks/jalur kini tidak berubah), embernya
    // dilengkapi probe di atas. Berlaku semua judul/episode.
    var sudahLengkapiSumber by remember(judul.id, episode) {
        mutableStateOf(false) }
    LaunchedEffect(calon.isNotEmpty(), judul.id, episode) {
        if (offline || calon.isEmpty() || sudahLengkapiSumber)
            return@LaunchedEffect
        sudahLengkapiSumber = true
        // Kerja latar berat (siapkan server lagi) HANYA bila buffer
        // depan benar sehat; batas tunggu lama membuatnya jalan
        // juga saat buffer tipis dan ikut menyebabkan rebuffer.
        // Coba lagi berkala, lewati bila tidak pernah sehat.
        var sehat = false
        repeat(6) { if (!sehat) sehat = tungguBufferSehat(25_000, 60_000) }
        if (!sehat) return@LaunchedEffect
        val lengkap = runCatching { Sumber.calon(judul.id, episode,
            paksaSegar = true, tungguSemua = true,
            cadanganId = judul.cadanganId,
            cadanganRute = judul.cadanganRute,
            bersihTambahan = judul.bersihTambahan,
            tolakPenyedia = judul.tolakPenyedia,
            cadanganEpisode = judul.cadanganEpisode,
            judulTeks = judul.judul, donghua = "donghua" in judul.baris)
        }.getOrDefault(emptyList())
        if (lengkap.isNotEmpty()) {
            val perUrl = lengkap.associateBy { it.url }
            val gabung = calon.map { lama ->
                val baru = perUrl[lama.url]
                if (baru != null && baru.kualitas.size > lama.kualitas.size)
                    // Tinggi mengikuti daftar manifest baru apa
                    // adanya; max dengan tinggi lama bisa
                    // menghidupkan lagi label yang sudah gugur.
                    lama.copy(kualitas = baru.kualitas,
                        tinggi = baru.tinggi)
                else lama
            } + lengkap.filter { c -> calon.none { it.url == c.url } }
            if (gabung != calon) calon = gabung
            kualitasAda = Kualitas.lebur(gabung, calon.getOrNull(indeks)?.dub ?: pilihanDub)
        }
    }

    // Overlay subtitle: ambil sub terpilih, gambar cue mengikuti
    // posisi. Akar sub kosong berulang: antrean sekali jalan
    // habis (utama+cadangan 502 / 200 cue kosong) lalu cues
    // kosong seumur layar, pemutar utama tidak punya jalur
    // ambil langsung seperti Cuplikan, dan kunci efek seluruh
    // daftar calon membatalkan muat saat probe/sumber lengkap
    // menyusul. Sekarang: kunci stabil pilihan+URL utama saja,
    // antrean utama -> cadangan server -> langsung dari gudang
    // (header pemilik + Origin, parseSemua ASS samaran .jpeg,
    // terjemah batch ke Indonesia) -> utama ulang -> utama
    // jeda, dan seluruh antrean diulang berkala 15/30/60 dtk
    // selama layar terbuka sampai cue benar-benar ada. 200 cue
    // kosong (NOTE saja) dan 502 sama-sama kegagalan: lanjut
    // calon berikut, dan di lapisan layanan dihitung menuju
    // failover tingkat berikut.
    val calonTerbaru by rememberUpdatedState(calon)
    val indeksTerbaru by rememberUpdatedState(indeks)
    val subIdTerbaru by rememberUpdatedState(subId)
    val menempelKini = calon.getOrNull(indeks)?.subMenempel == true
    val subEfektifKini = Subtitel.subEfektif(pilihanSub,
        calon.flatMap { c -> c.subs.map { it.lang } }, offline)
    val utamaKini = (when (subEfektifKini) {
        "id" -> calon.getOrNull(indeks)?.subs
            ?.firstOrNull { it.lang == "id" }?.url ?: subId
        else -> calon.getOrNull(indeks)?.subs
            ?.firstOrNull { it.lang == subEfektifKini }?.url
    })?.let { Subtitel.normalisasiUrl(it) }
    val kunciMuatSub = Subtitel.kunciMuat(
        pilihanSub, utamaKini, menempelKini, offline)
    LaunchedEffect(kunciMuatSub) {
        // Calon sub menempel: overlay mati, cue tidak dimuat.
        if (menempelKini) {
            cues = emptyList(); return@LaunchedEffect
        }
        if (pilihanSub == "off") {
            cues = emptyList()
            DebugWaktu.sub(pilihanSub, 0, 0, "mati") // DEBUG-WAKTU
            return@LaunchedEffect
        }
        var kodeTerakhir = 0
        Subtitel.ulangiSampaiAda(Int.MAX_VALUE, coba = coba@{ putaran ->
            // Pool terbaru tiap putaran: sumber yang lengkap
            // menyusul ikut antrean tanpa membatalkan muat ini.
            val pool = calonTerbaru
            val idx = indeksTerbaru
            if (pool.getOrNull(idx)?.subMenempel == true)
                return@coba null
            // Pilihan tersimpan tanpa trek di episode ini:
            // Bahasa Indonesia untuk episode ini saja.
            val subEfektif = Subtitel.subEfektif(pilihanSub,
                pool.flatMap { c -> c.subs.map { it.lang } }, offline)
            val utama = (when (subEfektif) {
                // Sub Indonesia satu paket calon, cue ikut jam
                // video; bukan Inggris cadangan apa adanya.
                "id" -> pool.getOrNull(idx)?.subs
                    ?.firstOrNull { it.lang == "id" }?.url
                    ?: subIdTerbaru
                else -> pool.getOrNull(idx)?.subs
                    ?.firstOrNull { it.lang == subEfektif }?.url
            })?.let { Subtitel.normalisasiUrl(it) }
            // Selain Indonesia: trek bahasa lain jadi sumber
            // terjemahan di HP (Inggris didahulukan). Maks 4.
            val terjemahan = if (offline ||
                subEfektif !in Subtitel.BAHASA_TERJEMAH) emptyList()
            else pool.flatMap { pemilik ->
                pemilik.subs.map { pemilik to it } }
                .filter { (_, trek) -> trek.lang != subEfektif }
                .sortedBy { (_, trek) -> if (trek.lang == "en") 0 else 1 }
                .map { (pemilik, trek) ->
                    val dalam = Subtitel.sumberDalam(trek.url)
                    EntriAntreanSub(
                        dalam ?: Subtitel.normalisasiUrl(trek.url),
                        "terjemah",
                        Subtitel.headerLangsung(
                            pemilik.headers, pemilik.referer),
                        trek.lang)
                }.distinctBy { it.url }.take(4)
            if (utama == null && terjemahan.isEmpty()) {
                if (pool.isNotEmpty() && putaran == 0) {
                    cues = emptyList()
                    DebugWaktu.sub(pilihanSub, 0, 0, "tanpa-url") // DEBUG-WAKTU
                }
                // Calon/trek bisa lengkap menyusul: coba lagi
                // berkala, jangan menyerah kosong seumur layar.
                return@coba null
            }
            val kunci = "$pilihanSub|${utama ?: terjemahan.first().url}"
            cacheCues[kunci]?.takeIf { it.isNotEmpty() }?.let {
                kunciCues = kunci; cues = it; return@coba it
            }
            // Cache cue persisten (pra-ambil Detail/episode
            // berikut atau kunjungan sebelumnya): masuk ulang
            // episode yang sama langsung bersub, tanpa unduh
            // dan terjemah ulang. Basi/rusak = null, antrean
            // jaringan di bawah yang bekerja.
            val kunciPersisten = if (offline || utama == null)
                null else Subtitel.kunciCacheCue(
                    judul.id, episode, subEfektif, utama)
            if (kunciPersisten != null) {
                val tersimpan = withContext(Dispatchers.IO) {
                    Subtitel.bacaCacheCue(ctx, kunciPersisten) }
                if (tersimpan != null) {
                    cacheCues[kunci] = tersimpan
                    kunciCues = kunci; cues = tersimpan
                    DebugWaktu.sub(pilihanSub, tersimpan.size,
                        200, "cache-cue") // DEBUG-WAKTU
                    return@coba tersimpan
                }
            }
            if (kunciCues != kunci) {
                kunciCues = kunci; cues = emptyList()
            }
            // Cadangan server: trek .vtt asli mana pun dari
            // semua calon diterjemahkan server ke Indonesia
            // (Inggris didahulukan), bahasa lain = trek
            // sebahasa berikutnya. Maks 3.
            val cadangan = if (offline) emptyList()
            else if (subEfektif == "id") {
                pool.flatMap { it.subs }
                    .sortedBy { if (it.lang == "en") 0 else 1 }
                    .mapNotNull { Subtitel.urlTerjemahId(it.url) }
                    .distinct().filter { it != utama }.take(3)
            } else {
                pool.flatMap { it.subs }
                    .filter { it.lang == subEfektif }
                    .map { Subtitel.normalisasiUrl(it.url) }
                    .distinct().filter { it != utama }.take(3)
            }
            // Langsung dari gudang seperti Cuplikan: berkas asli
            // di dalam URL server (ASS samaran .jpeg yang server
            // gagal ambil 502) diambil HP dengan header pemilik
            // + Origin, diurai parseSemua, lalu diterjemahkan
            // batch ke Indonesia bila treknya bukan Indonesia.
            // Bahasa pilihan lain: hanya trek sebahasa, tanpa
            // terjemah. Maks 4 trek, Inggris didahulukan.
            val langsung = if (offline) emptyList()
            else pool.flatMap { pemilik ->
                pemilik.subs.map { pemilik to it } }
                .filter { (_, trek) -> subEfektif == "id" ||
                    trek.lang == subEfektif }
                .sortedBy { (_, trek) -> when (trek.lang) {
                    "en" -> 0; "id" -> 1; else -> 2 } }
                .mapNotNull { (pemilik, trek) ->
                    val dalam = Subtitel.sumberDalam(trek.url)
                        ?: trek.url.takeIf {
                            it.startsWith("http") &&
                                !it.contains("sub-terjemah") &&
                                !it.contains("altare.global") }
                        ?: return@mapNotNull null
                    Triple(pemilik, trek.lang, dalam)
                }.distinctBy { it.third }
                .filter { Subtitel.normalisasiUrl(it.third) != utama }
                .take(4)
            // Terjemahan pertama server bisa melewati batas
            // ingress tunnel +-10 dtk (502) walau pekerjaan latar
            // server lanjut dan menghangatkan cache: coba utama
            // lagi sesudah jeda 40 dtk di putaran pertama.
            val antrean = listOfNotNull(
                utama?.let { EntriAntreanSub(it, "utama") }) +
                cadangan.map { EntriAntreanSub(it, "cadangan-vtt") } +
                langsung.map { (pemilik, lang, url) ->
                    EntriAntreanSub(url, "langsung",
                        Subtitel.headerLangsung(
                            pemilik.headers, pemilik.referer), lang)
                } +
                terjemahan +
                listOfNotNull(utama?.let {
                    EntriAntreanSub(it, "utama-ulang") }) +
                listOfNotNull(utama?.takeIf { putaran == 0 }?.let {
                    EntriAntreanSub(it, "utama-jeda") })
            // Cue sebagian yang sudah tiba (bagian awal
            // progresif server): langsung tampil, tidak dibuang
            // bila sisa respons putus/terlambat.
            var sebagian = emptyList<CueSub>()
            for (entri in antrean) {
                val urlEntri = entri.url
                val (kode, mentah, utuh) =
                if (urlEntri.startsWith("http")) {
                    // Ambil-sekali bersama pra-ambil: URL yang
                    // sama tidak diunduh dua kali. Cue awal
                    // progresif tampil begitu tiba; trek yang
                    // masih perlu diterjemahkan di HP menunggu
                    // utuh. Hasil utuh bahasa tujuan langsung
                    // masuk cache cue persisten oleh pemilik
                    // unduhan, walau layar pergi.
                    Subtitel.ambilUrlSekali(urlEntri,
                        entri.headers,
                        tampilSebagian =
                            entri.langLangsung == null ||
                                entri.langLangsung == subEfektif,
                        onSebagian = { tiba ->
                            sebagian = tiba
                            cues = tiba
                        },
                        simpan = { cueUtuh ->
                            if (kunciPersisten != null &&
                                (entri.langLangsung == null ||
                                    entri.langLangsung ==
                                        subEfektif))
                                Subtitel.simpanCacheCue(
                                    ctx, kunciPersisten, cueUtuh)
                        })
                } else withContext(Dispatchers.IO) {
                    cobaBatal {
                        val url = urlEntri
                        if (url.startsWith("file:")) {
                            val teks = java.io.File(
                                url.removePrefix("file://")).readText()
                            return@cobaBatal Triple(200,
                                Subtitel.parseSemua(teks), true)
                        }
                        if (url.startsWith("tanam:")) {
                            val bahasa = url.removePrefix("tanam://")
                            val alamatVideo = pool.getOrNull(idx)
                                ?.url ?: ""
                            val hasil = com.animekit.app.data.MuxMp4
                                .bacaSubTertanam(ctx, alamatVideo, bahasa)
                            return@cobaBatal Triple(200, hasil, true)
                        }
                        if (url.startsWith("content:")) {
                            // Sub folder pilihan SAF dibaca lewat
                            // izin URI dokumennya.
                            val teks = ctx.contentResolver
                                .openInputStream(android.net.Uri.parse(url))
                                ?.use { it.readBytes()
                                    .toString(Charsets.UTF_8) } ?: ""
                            return@cobaBatal Triple(200,
                                Subtitel.parseSemua(teks), true)
                        }
                        Triple(0, emptyList<CueSub>(), false)
                    }.getOrDefault(Triple(0, emptyList(), false))
                }
                kodeTerakhir = kode
                var hasil = mentah
                if (hasil.isNotEmpty() &&
                    entri.langLangsung != null &&
                    entri.langLangsung != subEfektif) {
                    hasil = terjemahBatch(hasil, subEfektif) ?: emptyList()
                }
                if (utuh && Subtitel.hasilLayak(kode, hasil)) {
                    cacheCues[kunci] = hasil
                    if (kunciPersisten != null)
                        withContext(Dispatchers.IO) {
                            Subtitel.simpanCacheCue(
                                ctx, kunciPersisten, hasil) }
                    cues = hasil
                    DebugWaktu.sub(pilihanSub, hasil.size, kode,
                        entri.jalur) // DEBUG-WAKTU
                    return@coba hasil
                }
                // 502 / 200 cue kosong / terjemah gagal: lanjut
                // calon berikut, bukan pasang kosong.
                if (entri.jalur == "utama" && cadangan.isEmpty() &&
                    langsung.isEmpty()) delay(1500)
                if (entri.jalur == "utama-ulang" && putaran == 0 &&
                    sebagian.isEmpty())
                    delay(40000)
            }
            if (sebagian.isNotEmpty()) {
                // Awal sudah tampil; putaran berikut mengambil
                // paket utuh dari cache server yang menghangat.
                cues = sebagian
                DebugWaktu.sub(pilihanSub, sebagian.size,
                    kodeTerakhir, "sebagian") // DEBUG-WAKTU
                return@coba null
            }
            cues = emptyList()
            DebugWaktu.sub(pilihanSub, 0, kodeTerakhir, "gagal") // DEBUG-WAKTU
            null
        }, tidur = { delay(it) })
    }

    // Home / pindah aplikasi: jeda dan simpan posisi.
    // Kembali ke depan: pilihan sub dibaca ulang, bahasa
    // aplikasi bisa berganti selagi pemutar terbuka.
    DisposableEffect(player, siklus) {
        val pengamat = LifecycleEventObserver { _, kejadian ->
            if (kejadian == Lifecycle.Event.ON_RESUME) {
                val segar = Simpanan.bahasaSub(ctx)
                if (segar != pilihanSub) pilihanSub = segar
            }
            if (kejadian == Lifecycle.Event.ON_STOP) {
                simpanPosisiKini()
                player.pause()
                if (posisi > 0) Sumber.simpanBandwidth(ctx)
            }
        }
        siklus?.addObserver(pengamat)
        onDispose { siklus?.removeObserver(pengamat) }
    }

    DisposableEffect(player) {
        val pendengar = object : Player.Listener {
            override fun onIsPlayingChanged(p: Boolean) { main = p }
            override fun onPlayWhenReadyChanged(p: Boolean, alasan: Int) {
                if (iklanSelesai)
                    ingin = p && player.playbackState != Player.STATE_ENDED
            }
            override fun onRenderedFirstFrame() {
                DebugWaktu.framePertama() // DEBUG-WAKTU
                bingkai = true; gagal = false; memuat = false
                // Gambar sudah tampil: lompatan penonton harus
                // presisi. CLOSEST_SYNC hanya untuk muat awal
                // supaya resume tidak hitam menunggu keyframe.
                player.setSeekParameters(SeekParameters.EXACT)
                // Frame pertama = host terbukti sehat di jaringan HP
                // ini; catat lokal sekali per calon (QoE Media3).
                calon.getOrNull(indeks)?.let { c ->
                    if (hostSuksesTercatat != c.url) {
                        hostSuksesTercatat = c.url
                        runCatching { java.net.URI(c.url).host }.getOrNull()
                            ?.let { Simpanan.catatHost(ctx, it, sukses = true) }
                    }
                }
            }
            override fun onTracksChanged(tracks: androidx.media3.common.Tracks) {
                // Gabung varian master calon + trek pemutar: salah satu
                // kosong tidak membuat pilihan kualitas hilang.
                kualitasAda = (Kualitas.lebur(calon, calon.getOrNull(indeks)?.dub ?: pilihanDub) + Kualitas.tersedia(player))
                    .distinct().sortedDescending()
                kualitasJalan = Kualitas.terpilih(player)
                DebugWaktu.kualitasJalan(kualitasJalan) // DEBUG-WAKTU
                // Terapkan mode begitu trek terbaca. Otomatis:
                // pasang kolam ember 480..1080 sekali per prepare,
                // sesudah itu ABR bebas naik/turun sendiri dan
                // tidak dikunci ulang. Manual: kunci ember
                // pilihan; jalur kini tidak punya ember itu =
                // pindah sekali ke calon bersih+selaras yang
                // punya, tidak ada di mana pun = terdekat nyata.
                val ada = Kualitas.tersedia(player)
                if (ada.isEmpty() && !sudahBatasTanpaEmber &&
                    tracks.groups.any {
                        it.type == C.TRACK_TYPE_VIDEO &&
                            it.length > 0 }) {
                    // Trek terbaca tetapi tidak ada ember nyata
                    // (hanya 2160p/360p, atau bandwidth saja):
                    // pasang batas maks sekali supaya 2160p
                    // tidak terpilih diam-diam oleh kelonggaran
                    // prepare. Panel tetap hanya ember nyata.
                    sudahBatasTanpaEmber = true
                    Kualitas.pilih(player, pemilih, kualitasPilih)
                }
                if (ada.isNotEmpty()) {
                    if (kualitasPilih == Kualitas.OTOMATIS) {
                        if (!sudahKunciAwal) {
                            sudahKunciAwal = true
                            // Mulai lebih rendah bila throughput
                            // belum terbukti / batas jaringan
                            // penonton lebih rendah; naik hanya
                            // lewat gerbang sehat di loop 500ms.
                            if (emberMaksOtomatis.value == 0)
                                emberMaksOtomatis.value =
                                    capAwalOtomatis(ada)
                            AdaptifPutar.terapkanBatasOtomatis(
                                player, pemilih,
                                emberMaksOtomatis.value)
                        }
                    } else if (kualitasPilih !in ada && !sudahPindahKualitas) {
                        val tujuan = Kualitas.calonUntuk(calon, kualitasPilih, indeks, calon.getOrNull(indeks)?.dub ?: pilihanDub)
                        if (tujuan != null && tujuan != indeks) {
                            // Hanya konsumsi jatah pindah bila benar
                            // pindah: calon ber-720p bisa tiba
                            // belakangan di daftar penuh (Bleach
                            // TYBW ep13 HP 2026-12-20 megaplay
                            // hanya-1080p menang balapan).
                            sudahPindahKualitas = true
                            gantiCalon(tujuan, blacklist = false)
                            return
                        }
                    }
                    // Pasang kunci hanya bila belum terkunci atau
                    // trek terpilih menyimpang dari ember sasaran
                    // (ABR sempat memilih varian lain): memasang
                    // parameter yang sama berulang memicu loop
                    // onTracksChanged.
                    val sasaran = if (kualitasPilih == Kualitas.OTOMATIS)
                        null else Kualitas.terdekat(kualitasPilih, ada)
                    if (sasaran != null &&
                        (!sudahKunciAwal || kualitasJalan != sasaran)) {
                        sudahKunciAwal = true
                        Kualitas.pilih(player, pemilih, kualitasPilih)
                    }
                }
            }
            override fun onPlayerError(error: PlaybackException) {
                com.animekit.app.data.LaporanGalat.jejak("galat video ${error.errorCodeName} " +
                    "penyedia=${calon.getOrNull(indeks)?.penyedia}")
                android.util.Log.e("AnimekitPutar",
                    "gagal calon=$indeks kode=${error.errorCodeName} " +
                    "penyedia=${calon.getOrNull(indeks)?.penyedia}")
                // Gagal langsung ganti calon berikutnya, tidak mengulang tautan mati.
                // Error jaringan HP sendiri (offline/timeout) bukan salah host:
                // jangan masuk daftar hitam.
                galatJaringanLokal = error.errorCode ==
                    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                    error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT
                if (offline) { gagal = true; memuat = false; return }
                // HP kehilangan jaringan: sumbernya tidak salah. Tunggu
                // jaringan lalu lanjutkan sumber dan posisi yang sama,
                // jangan menghabiskan antrean calon.
                if (galatJaringanLokal && tanpaJaringan(ctx)) {
                    galatJaringanLokal = false
                    memuat = true
                    scope.launch {
                        val pulih = withTimeoutOrNull(60_000) {
                            while (tanpaJaringan(ctx)) delay(1_000)
                        } != null
                        // Sudah diganti/dicoba ulang dari tempat lain.
                        if (player.playbackState != Player.STATE_IDLE) return@launch
                        memuat = false
                        if (pulih) player.prepare()
                        else {
                            sebabGagalRes = com.animekit.app.R.string.video_gagal_ket
                            gagal = true
                        }
                    }
                    return
                }
                gantiCalon(indeks + 1)
                galatJaringanLokal = false
            }
            override fun onPlaybackStateChanged(state: Int) {
                // Tamat = bukan lagi "ingin main": ikon Play, layar boleh mati.
                if (state == Player.STATE_ENDED) ingin = false
                else if (iklanSelesai &&
                    (state == Player.STATE_READY || state == Player.STATE_BUFFERING))
                    ingin = player.playWhenReady
                // DEBUG-WAKTU
                if (state == Player.STATE_BUFFERING) DebugWaktu.buffering()
                if (state == Player.STATE_READY) DebugWaktu.siap()
                // Tamat: layar hitung mundur 10 detik pola REA dulu,
                // bukan langsung pindah. Pindah otomatis hanya bila
                // pengaturan Putar Otomatis nyala (di efek hitung mundur).
                if (state == Player.STATE_ENDED) {
                    // Tamat tercatat: rail lanjut ke episode
                    // sesudah, atau keluar rail bila terakhir.
                    simpanPosisiKini(
                        if (player.duration > 0)
                            player.duration else posisi)
                    if (!batalBerikut &&
                        judul.episodeSesudah(episode) != null)
                        layarBerikut = true
                }
            }
        }
        player.addListener(pendengar)
        onDispose {
            simpanPosisiKini()
            if (posisi > 0) Sumber.simpanBandwidth(ctx)
            player.removeListener(pendengar); player.release()
        }
    }

    // Frame pertama tampil: pra-ambil episode berikut di latar,
    // jadi tombol Berikutnya tidak menunggu pencarian calon lagi.
    LaunchedEffect(bingkai, episode) {
        val berikut = judul.episodeSesudah(episode)
        if (!offline && bingkai && berikut != null) {
            var sehat = false
            repeat(3) { if (!sehat) sehat = tungguBufferSehat(25_000, 60_000) }
            if (!sehat) return@LaunchedEffect
            Sumber.praAmbil(judul.id, berikut, judul.cadanganId, judul.cadanganRute,
                bersihTambahan = judul.bersihTambahan,
                tolakPenyedia = judul.tolakPenyedia,
                cadanganEpisode = judul.cadanganEpisode,
                judulTeks = judul.judul, donghua = "donghua" in judul.baris,
                ctx = ctx,
                // Potongan awal ikut disimpan supaya Episode Berikutnya
                // cepat tampil; tidak di jaringan hemat.
                segmenPertama = com.animekit.app.data.HematData
                    .kebijakan(ctx).praEpisodeBerikut)
        }
    }

    // Hitung mundur episode berikut pola REA: 10 detik, lalu pindah
    // bila Putar Otomatis nyala. Tutup = batal, kembali ke kontrol.
    val otomatisTerbaru by rememberUpdatedState(otomatisBerikut)
    LaunchedEffect(layarBerikut) {
        if (layarBerikut) {
            // Hitungan berhenti selama aplikasi di latar: kembali
            // dari Home tidak langsung terlempar episode berikut.
            // Mengubah pengaturan di tengah tidak merestart
            // hitungan (kunci efek hanya layarBerikut).
            var detik = 10
            while (detik >= 0) {
                hitungBerikut = detik
                delay(1000)
                if (siklus?.currentState
                        ?.isAtLeast(Lifecycle.State.STARTED) != false)
                    detik--
            }
            if (otomatisTerbaru) judul.episodeSesudah(episode)
                ?.let(onEpisode)
            else {
                // Otomatis mati: layar tidak menggantung,
                // kembali ke kontrol episode ini.
                layarBerikut = false; batalBerikut = true
            }
        }
    }
    LaunchedEffect(Unit) {
        var posisiTerakhir = -1L
        var tikSimpan = 0L
        var bufferingSejak = 0L
        while (true) {
            delay(500)
            // Sebelum ada media, currentPosition = 0: jangan timpa posisi simpanan.
            if (player.mediaItemCount > 0) posisi = player.currentPosition.coerceAtLeast(0)
            // Seek mundur meninggalkan akhir: batal episode
            // berikut reset, tamat lagi menawarkan lagi.
            if (batalBerikut) {
                val baru = batalBerikutSesudahSeek(
                    batalBerikut, posisi, durasi)
                if (!baru) { batalBerikut = false; layarBerikut = false }
            }
            terbuffer = player.bufferedPosition.coerceAtLeast(0)
            // Siap tapi frame tidak render 3 dtk (panel HP siap
            // 936ms frame '-'): sentak sekali setara ganti
            // manual, kunci ulang ember terpilih yang sama +
            // seek posisi kini (snap keyframe), renderer mulai
            // dari segmen utuh. Kualitas tidak diganti.
            if (!bingkai && !sudahSentakAwal &&
                calon.isNotEmpty() && totalTanpaBingkai >= 3000 &&
                player.playbackState == Player.STATE_READY) {
                sudahSentakAwal = true
                Kualitas.pilih(player, pemilih, kualitasPilih)
                player.seekTo(posisi)
            }
            kualitasJalan = Kualitas.terpilih(player)
            DebugWaktu.bufferDepan(
                (player.bufferedPosition - player.currentPosition)
                    .coerceAtLeast(0)) // DEBUG-WAKTU
            // DEBUG-WAKTU: panel ikut loop 500ms; onTracksChanged
            // bisa terbit sebelum trek terpilih sehingga label
            // kualitas macet '-' padahal video jalan (DN ep2).
            DebugWaktu.kualitasJalan(kualitasJalan)
            // --- Kebijakan adaptif throughput per calon ---
            // Reset pengukur tiap calon berganti: throughput
            // host lama tidak menghukum host baru.
            val calonKini = calon.getOrNull(indeks)
            if (calonKini != null && urlPengukur.value != calonKini.url) {
                urlPengukur.value = calonKini.url
                pengukurSegmen.reset()
                bufferingAdaptifMs.value = 0
            }
            val kiniMs = System.currentTimeMillis()
            if (bingkai && player.playbackState == Player.STATE_BUFFERING) {
                if (bufferingAdaptifMs.value == 0L) {
                    capRebuffer.value =
                        (capRebuffer.value + kiniMs)
                            .filter { kiniMs - it <= 60_000 }
                    rebufferTerakhirMs.value = kiniMs
                }
                bufferingAdaptifMs.value += 500
            } else bufferingAdaptifMs.value = 0
            DebugWaktu.segmen(
                pengukurSegmen.segmenAwalMs, pengukurSegmen.segmenAwalKb,
                pengukurSegmen.segmenTerakhirMs,
                pengukurSegmen.segmenTerakhirKb,
                pengukurSegmen.ewmaKbps,
                runCatching { Sumber.meterBandwidth(ctx)
                    .bitrateEstimate / 1000 }.getOrDefault(0L),
                keputusanAdaptif.value,
                pengukurSegmen.cepatKbps,
                pengukurSegmen.lambatKbps,
                pengukurSegmen.ttfbMs) // DEBUG-WAKTU
            if (!offline && calonKini != null && !gagal && !memuat &&
                player.playWhenReady && kualitasJalan > 0) {
                val bufferDepan = (player.bufferedPosition -
                    player.currentPosition).coerceAtLeast(0)
                val tujuanAdaptif = AdaptifPutar.tujuanGanti(
                    calon, indeks, kualitasPilih)
                val bitrateVarian = runCatching {
                    player.videoFormat?.bitrate
                        ?.takeIf { it > 0 }?.toLong() ?: 0L
                }.getOrDefault(0L)
                val hasilAdaptif = AdaptifPutar.nilai(
                    AdaptifPutar.Keadaan(
                        mode = kualitasPilih,
                        emberJalan = kualitasJalan,
                        tersedia = Kualitas.tersedia(player),
                        bitrateVarianBps = bitrateVarian,
                        // Throughput efektif konservatif:
                        // min(EWMA cepat, lambat) dengan TTFB
                        // antar-segmen termasuk, bukan EWMA
                        // mentah satu jalur.
                        throughputKbps = pengukurSegmen.efektifKbps(
                            if (bitrateVarian > 0) bitrateVarian
                            else AdaptifPutar
                                .bitratePerkiraanBps(kualitasJalan)),
                        sampelSegmen = pengukurSegmen.sampel,
                        bufferDepanMs = bufferDepan,
                        bufferingMs = bufferingAdaptifMs.value,
                        rebufferDalam60Detik = capRebuffer.value
                            .count { kiniMs - it <= 60_000 },
                        sejakGantiMs = if (gantiTerakhirMs.value == 0L)
                            Long.MAX_VALUE / 2
                            else kiniMs - gantiTerakhirMs.value,
                        jumlahGantiThroughput = gantiThroughput.value,
                        adaTujuanBersih = tujuanAdaptif != null,
                        ttfbMs = pengukurSegmen.ttfbMs,
                        estimasiKbps =
                            pengukurSegmen.estimasiKbps()))
                when (hasilAdaptif.keputusan) {
                    AdaptifPutar.Keputusan.TURUN -> {
                        // Pasang sekali per sasaran: memasang
                        // parameter sama tiap 500ms memicu loop
                        // onTracksChanged.
                        if (emberMaksOtomatis.value !=
                            hasilAdaptif.emberSasaran) {
                            emberMaksOtomatis.value =
                                hasilAdaptif.emberSasaran
                            turunTerakhirMs.value = kiniMs
                            keputusanAdaptif.value =
                                "turun${hasilAdaptif.emberSasaran}p"
                            AdaptifPutar.terapkanBatasOtomatis(
                                player, pemilih,
                                hasilAdaptif.emberSasaran)
                        }
                    }
                    AdaptifPutar.Keputusan.GANTI_CALON -> {
                        if (tujuanAdaptif != null) {
                            keputusanAdaptif.value = "gantiCalon"
                            gantiThroughput.value++
                            gantiTerakhirMs.value = kiniMs
                            // Host lambat dicatat lokal + laporan
                            // agregat server (tanpa identitas/
                            // judul): skor calon berikutnya
                            // menaruh host ini di belakang.
                            AdaptifPutar.hostDari(calonKini.url)
                                .takeIf { it.isNotBlank() }?.let {
                                    Simpanan.catatHost(ctx, it,
                                        sukses = false) }
                            val lapPenyedia = calonKini.penyedia
                            val lapHost =
                                AdaptifPutar.hostDari(calonKini.url)
                            val lapThroughput = pengukurSegmen.ewmaKbps
                            val lapRebuffer = capRebuffer.value.size
                                .toLong() * 3_000
                            scope.launch { LaporPutar.kirim(
                                lapPenyedia, lapHost, sukses = false,
                                durasiMulaiMs = 0,
                                throughputKbps = lapThroughput,
                                rebufferMs = lapRebuffer,
                                putarMs = posisi.coerceAtLeast(1),
                                tinggi = kualitasJalan,
                                audio = if (calonKini.dub) "en" else "ja",
                                subIdBersih = calonKini.bersih &&
                                    !calonKini.subMenempel) }
                            // Posisi + koreksi geser sub ditangani
                            // gantiCalon; ember manual sama di
                            // tujuan (tujuanGanti mewajibkannya).
                            gantiCalon(tujuanAdaptif,
                                blacklist = false,
                                lompatKeluarga = false)
                        }
                    }
                    AdaptifPutar.Keputusan.TETAP -> {
                        // Naik ember Otomatis bertahap hanya
                        // sesudah buffer sehat + throughput
                        // terbukti, tidak melewati batas
                        // jaringan pilihan penonton.
                        if (kualitasPilih == Kualitas.OTOMATIS &&
                            emberMaksOtomatis.value in Kualitas.EMBER) {
                            val batasMaks = AdaptifPutar.batasEfektif(
                                kualitasPilih, batasJaringanKini())
                                ?: 1080
                            val berikut = Kualitas.EMBER
                                .filter { it > emberMaksOtomatis.value &&
                                    it <= batasMaks }.minOrNull()
                            if (berikut != null &&
                                AdaptifPutar.bolehNaik(
                                    bufferDepan,
                                    pengukurSegmen.efektifKbps(
                                        AdaptifPutar
                                            .bitratePerkiraanBps(berikut)),
                                    AdaptifPutar
                                        .bitratePerkiraanBps(berikut),
                                    if (rebufferTerakhirMs.value == 0L)
                                        Long.MAX_VALUE / 2
                                        else kiniMs -
                                            rebufferTerakhirMs.value,
                                    pengukurSegmen.sampel,
                                    sejakTurunMs =
                                        if (turunTerakhirMs.value == 0L)
                                            Long.MAX_VALUE / 2
                                            else kiniMs -
                                                turunTerakhirMs.value,
                                    sejakNaikMs =
                                        if (naikTerakhirMs.value == 0L)
                                            Long.MAX_VALUE / 2
                                            else kiniMs -
                                                naikTerakhirMs.value,
                                    umurSampelMs = pengukurSegmen
                                        .umurSampelMs(kiniMs))) {
                                emberMaksOtomatis.value = berikut
                                naikTerakhirMs.value = kiniMs
                                keputusanAdaptif.value =
                                    "naik${berikut}p"
                                AdaptifPutar.terapkanBatasOtomatis(
                                    player, pemilih, berikut)
                            }
                        }
                        // Laporan sukses agregat sekali per
                        // calon sesudah terbukti sehat, supaya
                        // skor server punya bukti positif juga.
                        if (bingkai && pengukurSegmen.sampel >= 2 &&
                            bufferDepan >= 10_000 &&
                            laporSuksesUrl.value != calonKini.url) {
                            laporSuksesUrl.value = calonKini.url
                            val lapPenyedia = calonKini.penyedia
                            val lapHost =
                                AdaptifPutar.hostDari(calonKini.url)
                            val lapThroughput = pengukurSegmen.ewmaKbps
                            scope.launch { LaporPutar.kirim(
                                lapPenyedia, lapHost, sukses = true,
                                durasiMulaiMs = 0,
                                throughputKbps = lapThroughput,
                                rebufferMs = 0,
                                putarMs = posisi.coerceAtLeast(1),
                                tinggi = kualitasJalan,
                                audio = if (calonKini.dub) "en" else "ja",
                                subIdBersih = calonKini.bersih &&
                                    !calonKini.subMenempel) }
                        }
                    }
                }
            }
            val dariTrek = Kualitas.tersedia(player)
            if (dariTrek.isNotEmpty()) kualitasAda =
                (Kualitas.lebur(calon, calonKini?.dub ?: pilihanDub) + dariTrek)
                    .distinct().sortedDescending()
            // Sinkron kualitas MANUAL saja: trek jalan menyimpang
            // dari ember pilihan padahal ember itu nyata ada di
            // jalur ini = kunci ulang. Otomatis TIDAK dikunci
            // ulang: trek berpindah ember mengikuti jaringan
            // adalah perilaku yang diminta, label panel mengikuti
            // ember jalan apa adanya.
            val sasaranKunci = if (kualitasPilih == Kualitas.OTOMATIS)
                null else Kualitas.terdekat(kualitasPilih, dariTrek)
            if (sasaranKunci != null && kualitasJalan > 0 &&
                kualitasJalan != sasaranKunci &&
                System.currentTimeMillis() - kunciUlangTerakhir.value >= 3_000) {
                kunciUlangTerakhir.value = System.currentTimeMillis()
                Kualitas.pilih(player, pemilih, kualitasPilih)
            }
            // Durasi katalog tetap tampil sampai pemutar tahu durasi asli.
            if (player.duration > 0) durasi = player.duration
            tikSimpan += 500
            if (player.mediaItemCount > 0 && posisi > 3000 && tikSimpan >= 5000) { tikSimpan = 0
                simpanProgresLatar(ctx,
                    Progres(judul.id, episode, posisi, durasi, judul.judul, judul.poster))
                unduhanLokal?.let {
                    PengelolaUnduhan.catatPosisi(ctx, it.kunci, posisi) } }
            // 15 detik tanpa frame DAN buffer tidak maju: ganti host.
            // Batas 6 detik lama membuang calon sehat di 4G lambat
            // sebelum frame pertama sempat tiba, lalu semua calon
            // habis bergiliran dan layar gagal total (2026-12-17).
            // Tanpa frame 10 dtk = ganti calon berapa pun
            // bufferedPosition: buffer sempat maju sedikit
            // tanpa frame pernah tampil membuat watchdog lama
            // tidak pernah jalan dan layar 0:00 sampai tenggat
            // total 45 dtk (Solo S2 ep1, pengguna 2026-12-18).
            // Di latar layar video dilepas, frame tidak mungkin tampil:
            // penghitung macet tidak boleh jalan.
            val terlihat = siklus?.currentState
                ?.isAtLeast(Lifecycle.State.STARTED) != false
            // Frame pertama lambat: pindah calon bersih
            // audio sama sekali pada 6 detik, sebelum
            // segmen pertama yang lambat selesai.
            if (terlihat && !offline && !bingkai &&
                calon.isNotEmpty() && !gagal && !memuat) {
                val tujuanAwal = AdaptifPutar.tujuanGanti(
                    calon, indeks, kualitasPilih)
                if (AdaptifPutar.gantiAwalLambat(
                        totalTanpaBingkai, tujuanAwal != null,
                        sudahGantiAwal.value) &&
                    tujuanAwal != null) {
                    sudahGantiAwal.value = true
                    keputusanAdaptif.value = "gantiAwal"
                    gantiCalon(tujuanAwal, blacklist = false,
                        lompatKeluarga = false)
                }
            }
            if (terlihat && !offline && !bingkai && calon.isNotEmpty() &&
                !gagal && !memuat) {
                // Buffer masih maju = segmen 4G lambat sedang tiba,
                // jangan dibunuh watchdog (semua calon habis
                // bergiliran, layar gagal total 2026-12-18).
                if (player.bufferedPosition > posisi + 2000) macetSejak = 0
                else macetSejak += 500
                if (macetSejak >= 15000) { macetSejak = 0
                    // Tanpa frame 10 dtk = host terbukti tidak
                    // mengirim byte: blacklist supaya cari ulang
                    // tidak mengembalikan host yang sama (donghua
                    // Hitori gagal 0:00, 2026-12-17).
                    gantiCalon(indeks + 1, blacklist = true, lompatKeluarga = true) }
            } else macetSejak = 0
            // Macet di tengah (buffering 10 dtk, posisi tidak maju):
            // ganti jalur otomatis, penonton tidak menunggu host mati.
            if (bingkai && !gagal && !memuat && player.playWhenReady &&
                player.playbackState == Player.STATE_BUFFERING &&
                posisi == posisiTerakhir) {
                bufferingSejak += 500
                // Tersendat 10 dtk: ABR Otomatis sudah berkesempatan
                // turun ember; tetap macet = ganti calon
                // bersih+selaras lain (manual: ember yang sama).
                if (bufferingSejak >= 10_000) {
                    bufferingSejak = 0; gantiCalon(indeks + 1, blacklist = false, lompatKeluarga = true)
                }
            } else bufferingSejak = 0
            // Tenggat total 45 detik tanpa frame pertama: tampilkan
            // gagal + Coba lagi, jangan stuck Memuat ber menit-menit
            // (Black Clover ep1 2026-12-17). Pencarian latar yang
            // akhirnya berhasil tetap memulihkan layar lewat frame.
            if (terlihat && !bingkai && !gagal && calon.isNotEmpty()) {
                totalTanpaBingkai += 500
                if (totalTanpaBingkai >= 45000) {
                    totalTanpaBingkai = 0
                    sebabGagalRes =
                        com.animekit.app.R.string.video_gagal_semua_mati
                    gagal = true; memuat = false
                    com.animekit.app.data.LaporanGalat.kejadian("Video tidak tampil setelah 45 detik", "id=${judul.id} ep=$episode")
                }
            } else if (bingkai) totalTanpaBingkai = 0
            posisiTerakhir = posisi
        }
    }

    // Panel pengaturan di lapisan layar penuh, BUKAN di dalam kotak
    // video potret (tinggi +-233dp): di dalam kotak, bagian Kualitas
    // jatuh di bawah lipatan terpotong sehingga penonton melihat
    // tidak ada pilihan kualitas (laporan pengguna 2026-12-16).
    Box(Modifier.fillMaxSize()) {
    // Cincin ditunda 0,5 detik agar tidak berkedip; tanpa pesan tambahan.
    var tersendat by remember { mutableStateOf(false) }
    DisposableEffect(player) {
        val pendengar = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                tersendat = state == Player.STATE_BUFFERING
            }
        }
        player.addListener(pendengar)
        onDispose { player.removeListener(pendengar) }
    }
    val sibuk = !gagal && (memuat || tersendat || (!bingkai && calon.isNotEmpty()))
    var cincin by remember { mutableStateOf(false) }
    LaunchedEffect(sibuk) {
        cincin = false
        if (sibuk) { delay(500); cincin = true }
    }

    var tampil by remember { mutableStateOf(true) }
    var ketukan by remember { mutableStateOf(0) }
    // Terkunci: Kembali hanya memunculkan tombol buka kunci,
    // tidak keluar pemutar (ketuk tidak sengaja di saku/tas).
    BackHandler(terkunci) { tampil = true; ketukan++ }
    LaunchedEffect(tampil, ingin, ketukan, panel, terkunci) {
        if (tampil && (ingin || terkunci) && !panel) { delay(4000); tampil = false } // REA 4000
    }
    // Satu sumber ukuran: potret dan lanskap memakai susunan yang SAMA,
    // hanya skala (UkPotret / UkLanskap) yang berbeda.
    val uk = if (layarPenuh) UkLanskap else UkPotret
    val judulBar = judul.judul + "  ·  " + ctx.getString(com.animekit.app.R.string.episode_nomor, episode)
    val kontrolTampil = !gagal && (tampil || panel || !ingin || !bingkai) && !terkunci && !layarBerikut &&
        panelBawah.isEmpty()
    val aKontrol by animateFloatAsState(if (kontrolTampil) 1f else 0f,
        tween(100), label = "kontrol") // REA animasi kontrol 100
    val menuTitikTiga: @Composable (Modifier) -> Unit = { m ->
            if (panel) PanelPengaturan(
                kualitasAda = kualitasAda, kualitasJalan = kualitasJalan,
                kualitasPilih = kualitasPilih,
                onKualitas = { h ->
                    // Mode disimpan persisten. Otomatis (0): lepas
                    // kunci di jalur kini, ABR menyesuaikan, tidak
                    // pindah calon. Manual: ember dikunci; ada di
                    // jalur kini = kunci trek, tidak ada = pindah
                    // calon yang punya ember itu.
                    kualitasPilih = h
                    kualitasManual = h != Kualitas.OTOMATIS
                    panel = false
                    Simpanan.ubahModeKualitas(ctx, h)
                    DebugWaktu.modeKualitas(h) // DEBUG-WAKTU
                    sudahPindahKualitas = false; sudahKunciAwal = false
                    sudahBatasTanpaEmber = false
                    val tujuan = if (h == Kualitas.OTOMATIS) null
                        else Kualitas.calonUntuk(calon, h, indeks, calon.getOrNull(indeks)?.dub ?: pilihanDub)
                    if (h == Kualitas.OTOMATIS) {
                        if (emberMaksOtomatis.value == 0)
                            emberMaksOtomatis.value = capAwalOtomatis(
                                Kualitas.tersedia(player))
                        AdaptifPutar.terapkanBatasOtomatis(
                            player, pemilih, emberMaksOtomatis.value)
                    } else if (tujuan == null || tujuan == indeks)
                        Kualitas.pilih(player, pemilih, h)
                    else gantiCalon(tujuan, blacklist = false)
                },
                kecepatan = kecepatan,
                onKecepatan = { k -> kecepatan = k; player.setPlaybackSpeed(k); Simpanan.ubahKecepatanPutar(ctx, k) },
                otomatis = otomatisBerikut,
                onOtomatis = { v -> otomatisBerikut = v
                    Simpanan.ubahPengaturan(ctx, "otomatis", v) },
                lewati = lewatiOtomatis,
                onLewati = { v -> lewatiOtomatis = v
                    Simpanan.ubahPengaturan(ctx, "lewati", v) },
                layarPenuh = layarPenuh,
                onAudio = { panel = false; panelBawah = "audio" },
                onEpisode = { panel = false; panelBawah = "episode" },
                onKunci = { panel = false; terkunci = true; tampil = false },
                onTutup = { panel = false },
                modifier = m)
    }
    val pipAktif = remember { Simpanan.pengaturan(ctx, "pip", false) }
    // Kotak gambar 16:9 di layar, untuk animasi masuk jendela kecil.
    var kotakVideo by remember { mutableStateOf<android.graphics.Rect?>(null) }
    val pip = modePip(pipAktif && ingin && iklanSelesai && !gagal, kotakVideo)
    // Menu dan dialog tidak boleh ikut masuk jendela kecil.
    LaunchedEffect(pip) {
        if (pip) {
            panel = false; panelBawah = ""
            dialogUnduh = false
        }
    }
    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().background(if (layarPenuh || pip) Color.Black else Krem)
        .then(if (layarPenuh || pip) Modifier else Modifier.statusBarsPadding())) {
        Box(Modifier.fillMaxWidth()
            .then(if (layarPenuh || pip) Modifier.weight(1f) else Modifier.aspectRatio(16f / 9f))
            .clipToBounds()
            .background(Color.Black)
            .onGloballyPositioned { letak ->
                // Ukuran di dalam jendela kecil tidak dicatat.
                if (ctx.cariActivity()?.isInPictureInPictureMode == true)
                    return@onGloballyPositioned
                val k = letak.boundsInWindow()
                // Lanskap lebih lebar dari 16:9: ambil bagian tengah
                // tempat video benar-benar tampil.
                val lebar = minOf(k.width, k.height * 16f / 9f)
                val tinggi = lebar * 9f / 16f
                val kiri = k.center.x - lebar / 2
                val atas = k.center.y - tinggi / 2
                kotakVideo = android.graphics.Rect(kiri.toInt(), atas.toInt(),
                    (kiri + lebar).toInt(), (atas + tinggi).toInt())
            }) {
            // Gambar langsung tampil: banner/poster dari cache selagi video
            // disiapkan, hilang begitu frame pertama ter-render.
            if (!bingkai) Gambar(judul.banner.ifBlank { judul.poster }, judul.judul,
                Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
                cadangan = judul.poster)
            if (!bingkai) Box(Modifier.fillMaxSize().background(Color(0x66000000)))
            AndroidView(factory = { c ->
                PlayerView(c).apply {
                    this.player = player; useController = false
                    setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                    subtitleView?.visibility = View.GONE
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                }
            }, Modifier.fillMaxSize(),
                // Layar tetap menyala hanya selama video diputar.
                // Cubit: cover = ZOOM (penuh), contain = FIT (pas) pola REA.
                update = {
                    it.keepScreenOn = ingin && !gagal
                    it.resizeMode = when (modeLayar) {
                        ModeLayarVideo.PAS ->
                            AspectRatioFrameLayout.RESIZE_MODE_FIT
                        ModeLayarVideo.PENUHI ->
                            AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        ModeLayarVideo.REGANG ->
                            AspectRatioFrameLayout.RESIZE_MODE_FILL
                    }
                })
            if (!iklanSelesai) LapisanIklan { iklanSelesai = true }
            // Selama iklan semua kontrol episode disembunyikan,
            // dan ketukan sampai ke video iklan.
            if (iklanSelesai) {
            // Lapisan gestur pola REA (PlayerTapOverlay): ketuk sekali
            // tampil/sembunyi kontrol, ketuk ganda kiri/kanan -/+10 detik
            // berakumulasi, cubit membesar cover / mengecil contain.
            // Mati saat terkunci (ketuk hanya memunculkan buka kunci),
            // panel terbuka, galat, atau layar episode berikut.
            val gesturHidup = iklanSelesai && !terkunci && !panel && panelBawah.isEmpty() &&
                !gagal && !layarBerikut
            Box(Modifier.fillMaxSize()
                .pointerInput(gesturHidup) {
                    if (gesturHidup) detectTransformGestures { _, _, zoom, _ ->
                        if (zoom > 1.05f &&
                            modeLayar != ModeLayarVideo.PENUHI)
                            gantiModeLayar(ModeLayarVideo.PENUHI)
                        else if (zoom < 0.95f &&
                            modeLayar != ModeLayarVideo.PAS)
                            gantiModeLayar(ModeLayarVideo.PAS)
                    }
                }
                .pointerInput(gesturHidup, durasi) {
                    detectTapGestures(
                        // Sisa ketukan beruntun sesudah lompat tidak
                        // menyembunyikan kontrol.
                        onTap = { if (panel) panel = false
                            else tampil = seekArah != 0 || !tampil
                            ketukan++ },
                        onDoubleTap = { titik ->
                            if (!gesturHidup) return@detectTapGestures
                            tampil = true // kontrol tetap utuh
                            val arah = if (titik.x >= size.width / 2) 1 else -1
                            val kini = player.currentPosition
                            val d = player.duration
                            // Di tepi (0/durasi) seek tanpa animasi pola REA.
                            val tujuan = (kini + arah * detikGanda * 1000L)
                                .coerceIn(0L, if (d > 0) d else Long.MAX_VALUE)
                            player.seekTo(tujuan)
                            simpanPosisiKini(tujuan)
                            if (tujuan != kini) {
                                seekTotal = if (seekArah == arah) seekTotal + detikGanda else detikGanda
                                seekArah = arah; seekKunci++
                            }
                            ketukan++
                        })
                })
            if (!pip) {
            if (cincin && sibuk)
                Pemuatan(Modifier.align(Alignment.Center), ukuran = 36.dp)
            // Layar galat: ikon info abu-abu + dua baris teks di tengah,
            // tombol tutup + judul di kiri atas (susunan sama potret/lanskap).
            if (gagal) LayarGalat(uk, layarPenuh, judulBar,
                sebabRes = sebabGagalRes,
                onTutup = onKembali, onCoba = { cobaLagi() },
                modifier = Modifier.fillMaxSize())
            // Kontrol: muncul saat ketuk, hilang sendiri 3,5 dtk saat video
            // main; selalu tampil saat jeda/memuat.
            // Angka lompat (10, 20, 30, ...) menyatu dengan tombol. Saat
            // kontrol tersembunyi, ikon yang sama muncul di posisi yang sama.
            if (seekArah != 0) LaunchedEffect(seekKunci) {
                delay(1500)
                seekArah = 0; seekTotal = 0
            }
            if (seekArah != 0 && !kontrolTampil) Box(Modifier.fillMaxSize()
                .then(if (layarPenuh) Modifier.displayCutoutPadding() else Modifier)) {
                Row(Modifier.align(Alignment.Center),
                    horizontalArrangement = Arrangement.spacedBy(uk.jarakTengah),
                    verticalAlignment = Alignment.CenterVertically) {
                    val ikonLompat = if (layarPenuh) 48.dp else 36.dp
                    Box(Modifier.size(uk.kotakSeek10), Alignment.Center) {
                        if (seekArah < 0) IkonLompat(false, seekTotal, ikonLompat)
                    }
                    Spacer(Modifier.size(if (layarPenuh) 96.dp else 64.dp))
                    Box(Modifier.size(uk.kotakSeek10), Alignment.Center) {
                        if (seekArah > 0) IkonLompat(true, seekTotal, ikonLompat)
                    }
                }
            }
            if (aKontrol > 0.01f) KontrolPutar(
                uk = uk, layarPenuh = layarPenuh, judulBar = judulBar,
                tengah = !gagal && bingkai, sibuk = sibuk && ingin,
                main = ingin, posisi = posisi, durasi = durasi,
                terbuffer = terbuffer,
                gambarPratinjau = judul.banner.ifBlank { judul.poster },
                adaBerikut = judul.episodeSesudah(episode) != null,
                adaSebelum = judul.episodeSebelum(episode) != null,
                onTutup = onKembali,
                onMenu = { panel = true; ketukan++ },
                lompatArah = seekArah, lompatTotal = seekTotal,
                onMundur = {
                    panel = false
                    val kini = player.currentPosition
                    val t = (kini - 10000).coerceAtLeast(0)
                    player.seekTo(t); simpanPosisiKini(t); ketukan++
                    if (t != kini) {
                        seekTotal = if (seekArah == -1) seekTotal + 10 else 10
                        seekArah = -1; seekKunci++
                    } },
                onMaju = {
                    panel = false
                    val d = player.duration
                    val kini = player.currentPosition
                    val t = if (d > 0) minOf(kini + 10000, d) else kini + 10000
                    player.seekTo(t); simpanPosisiKini(t); ketukan++
                    if (t != kini) {
                        seekTotal = if (seekArah == 1) seekTotal + 10 else 10
                        seekArah = 1; seekKunci++
                    } },
                onJeda = {
                    panel = false
                    if (player.playbackState == Player.STATE_ENDED) {
                        player.seekTo(0); simpanPosisiKini(0)
                        batalBerikut = false; layarBerikut = false
                        player.play()
                    } else if (ingin) {
                        player.pause(); simpanPosisiKini()
                    } else player.play()
                    ketukan++ },
                onSeek = { pecah ->
                    val d = if (player.duration > 0) player.duration else 0L
                    if (d > 0) {
                        val t = (pecah * d).toLong()
                        player.seekTo(t); simpanPosisiKini(t)
                    } },
                onSentuh = { panel = false; ketukan++ },
                onLayarPenuh = { panel = false; layarPenuh = !layarPenuh; ketukan++ },
                onAudio = { panelBawah = "audio"; ketukan++ },
                onDaftarEpisode = { panelBawah = "episode"; ketukan++ },
                onBerikut = { judul.episodeSesudah(episode)?.let { onEpisode(it) } },
                onSebelum = { judul.episodeSebelum(episode)?.let { onEpisode(it) } },
                onKunci = { terkunci = true; tampil = false },
                modeLayar = modeLayar,
                onModeLayar = {
                    gantiModeLayar(modeLayarBerikut(modeLayar))
                    ketukan++
                },
                modifier = Modifier.fillMaxSize()
                    .alpha(aKontrol))
            }
            val padat = androidx.compose.ui.platform.LocalDensity.current
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalDensity provides if (pip)
                    androidx.compose.ui.unit.Density(padat.density * 0.6f, padat.fontScale)
                else padat) {
            // Overlay sub SESUDAH kontrol: lapisan gelap + seek
            // kontrol tidak boleh menutup cue (potret terutama).
            // Panel sesudah ini tetap di atas sub. Hanya stream
            // tidak menempel; menempel tidak ditimpa (sub ganda).
            if (calon.getOrNull(indeks)?.let { !it.subMenempel } == true)
                // Cue Indonesia digeser mengikuti timeline calon
                // terpilih; cue bahasa lain milik calon itu
                // sendiri tidak digeser.
                OverlaySubJalan(
                    player = player, cues = cues,
                    geserMs = if (pilihanSub == "id")
                        (calon.getOrNull(indeks)?.geserSubMs ?: 0L) else 0L,
                    layarPenuh = layarPenuh, kontrol = kontrolTampil && !pip,
                    latarPekat = calon.getOrNull(indeks)?.bersih == false,
                    modifier = Modifier.align(Alignment.BottomCenter))
            }
            // Nama mode pelebaran tampil sebentar di tengah,
            // tidak menutupi sub di tepi bawah.
            if (labelModeTampil) {
                LaunchedEffect(labelModeKunci) {
                    delay(1200); labelModeTampil = false
                }
                Box(Modifier.align(Alignment.Center)
                    .clip(CircleShape)
                    .background(Color(0x99000000))
                    .padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text(androidx.compose.ui.res.stringResource(
                        when (modeLayar) {
                            ModeLayarVideo.PAS ->
                                com.animekit.app.R.string.layar_pas
                            ModeLayarVideo.PENUHI ->
                                com.animekit.app.R.string.layar_penuhi
                            ModeLayarVideo.REGANG ->
                                com.animekit.app.R.string.layar_regang
                        }), color = Putih, fontSize = 14.sp,
                        fontWeight = FontWeight.Bold)
                }
            }
            val rentangLewati = when {
                pembuka != null && posisi in pembuka!!.first until pembuka!!.last ->
                    Triple(pembuka!!, "intro", sudahLewati)
                penutup != null && posisi in penutup!!.first until penutup!!.last ->
                    Triple(penutup!!, "outro", sudahLewatiPenutup)
                else -> null
            }
            // Lewati otomatis tetap jalan di jendela kecil dan
            // saat layar terkunci; hanya tombolnya yang hilang.
            if (!layarBerikut) rentangLewati?.let { (r, label, sudah) ->
                if (!sudah && Simpanan.pengaturan(ctx, "lewati", false))
                    LaunchedEffect(r, label) {
                        if (label == "intro") sudahLewati = true
                        else sudahLewatiPenutup = true
                        player.seekTo(r.last)
                    }
            }
            if (!pip) {
            // Tombol Lewati Intro/Outro pola REA: kotak bergaris kanan
            // bawah (bottom 16 right 16 saat kontrol hilang, naik di atas
            // seek bar saat kontrol tampil), hilang sendiri sesudah
            // 10 detik, tidak tampil saat terkunci.
            if (!terkunci && !layarBerikut) rentangLewati?.let { (r, label, _) ->
                var lewatiTampil by remember(r, label) { mutableStateOf(true) }
                LaunchedEffect(r, label) { delay(10_000); lewatiTampil = false }
                if (lewatiTampil || kontrolTampil) {
                    val bawahLewati by animateDpAsState(
                        if (!kontrolTampil) 16.dp
                        // Lanskap: di atas tombol Episode Berikutnya.
                        else if (layarPenuh && judul.episodeSesudah(episode) != null) 120.dp
                        else if (layarPenuh) uk.lewatiBawah
                        // Potret: di bawah tombol tengah, di atas garis waktu.
                        else 52.dp,
                        tween(220), label = "lewati")
                    Text(ctx.getString(if (label == "intro")
                        com.animekit.app.R.string.lewati_intro
                        else com.animekit.app.R.string.lewati_outro),
                        Modifier.align(Alignment.BottomEnd)
                        .then(if (layarPenuh) Modifier.displayCutoutPadding()
                            else Modifier)
                        // Tepi kanan sejajar dengan ikon layar penuh.
                        .padding(end = if (layarPenuh) 32.dp else 24.dp,
                            bottom = bawahLewati - 8.dp)
                        // Area sentuh lebih tinggi daripada pil yang terlihat.
                        .clickable { player.seekTo(r.last) }
                        .padding(vertical = 8.dp)
                        .clip(CircleShape)
                        .background(Color(0x66000000))
                        .border(1.dp, Color(0xB3FFFFFF), CircleShape)
                        .padding(horizontal = uk.padLewatiH, vertical = uk.padLewatiV),
                        color = Putih, fontSize = uk.teksLewati,
                        fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
            // Terkunci pola REA: hanya tombol Buka kunci yang tersisa,
            // tetap di baris bawah (bukan lingkaran kiri bawah).
            if (terkunci && tampil) Box(Modifier.align(Alignment.BottomCenter)
                .fillMaxWidth().padding(bottom = uk.padBawah),
                Alignment.Center) {
                MenuBawahPutar(Icons.Outlined.Lock, androidx.compose.ui.res.stringResource(com.animekit.app.R.string.buka_kunci), uk) {
                    terkunci = false; tampil = true; ketukan++
                }
            }
            // Layar episode berikut pola REA: latar gambar + dim 0,8,
            // tutup kiri atas, thumbnail 128x72 radius 4, judul,
            // sinopsis abu, hitung mundur 10 detik.
            if (layarBerikut) judul.episodeSesudah(episode)?.let { berikut ->
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    Gambar(judul.banner.ifBlank { judul.poster }, judul.judul,
                        Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
                        cadangan = judul.poster)
                    Box(Modifier.fillMaxSize().background(Color(0xCC000000)))
                    IkonDatar(Icons.Filled.Close, uk.kotakIkon, uk.ikonAtas,
                        Modifier.align(Alignment.TopStart)
                            .padding(start = uk.pad - 8.dp, top = 16.dp)) {
                        layarBerikut = false; batalBerikut = true; tampil = true
                    }
                    Row(Modifier.align(Alignment.BottomStart).fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 16.dp)
                        .clickable { onEpisode(berikut) },
                        verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(
                            if (layarPenuh) 128.dp else 96.dp,
                            if (layarPenuh) 72.dp else 54.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF121212)), Alignment.Center) {
                            UbinEpisode(judul, berikut,
                                Modifier.matchParentSize(), 20)
                            Icon(Icons.Filled.PlayArrow, androidx.compose.ui.res.stringResource(com.animekit.app.R.string.putar_episode_berikut),
                                tint = Putih,
                                modifier = Modifier.size(if (layarPenuh) 32.dp else 24.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(judul.judul + "  ·  " + ctx.getString(com.animekit.app.R.string.episode_nomor, berikut),
                                color = Putih, fontWeight = FontWeight.Bold,
                                fontSize = 14.sp, maxLines = 1,
                                overflow = TextOverflow.Ellipsis)
                            val sin = remember(judul.id,
                                judul.sinopsisDasar,
                                judul.bahasaDasar) {
                                com.animekit.app.data
                                    .sinopsisEnglish(judul)
                                    ?.let { bersihSinopsisPutar(it) }
                                    ?: "" }
                            if (sin.isNotBlank()) Text(sin, color = Color(0xFF8A8A8A),
                                fontSize = 13.sp, maxLines = 2,
                                overflow = TextOverflow.Ellipsis)
                            Text(if (otomatisBerikut)
                                androidx.compose.ui.res.stringResource(com.animekit.app.R.string.episode_berikut_dalam, hitungBerikut)
                                else androidx.compose.ui.res.stringResource(com.animekit.app.R.string.ketuk_episode_berikut),
                                color = Putih, fontSize = 14.sp,
                                fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            // Panel pengaturan, audio & subtitel, dan episode pas di
            // dalam layar media (potret maupun lanskap).
            // Menu di kanan DI DALAM media player, tombol tetap di posisi asli.
            menuTitikTiga(Modifier.align(Alignment.CenterEnd)
                .fillMaxHeight().width(if (layarPenuh) 240.dp else LebarMenuPotret))
            if (panelBawah == "audio") PanelAudioSub(
                calon = calon, indeks = indeks,
                subMenempel = calon.getOrNull(indeks)?.subMenempel == true,
                offline = offline,
                pilihanSub = Simpanan.pilihanBahasaSub(ctx)
                    .takeIf { it == "sistem" } ?: pilihanSub,
                pilihanDub = pilihanDub,
                // Indonesia tersedia bila ada trek id ATAU trek bahasa
                // lain yang bisa diterjemahkan server cue tetap.
                subAdaId = if (offline)
                    calon.any { c -> c.subs.any { it.lang == "id" } }
                else subId != null ||
                    calon.any { c -> c.subs.isNotEmpty() },
                layarPenuh = layarPenuh,
                onTerapkan = { dub, sub ->
                    panelBawah = ""
                    // Pilihan manual disimpan persisten: episode dan
                    // judul berikutnya memakai pilihan yang sama.
                    audioManual = true
                    pilihanDub = dub
                    Simpanan.ubahBahasaAudio(ctx, if (dub) "en" else "ja")
                    // Hanya bila penonton memang mengganti subtitel
                    // dari pilihan mentah tersimpan (Otomatis
                    // termasuk); state pemutar kode efektifnya.
                    val mentahLama = Simpanan.pilihanBahasaSub(ctx)
                    if (sub != mentahLama) Simpanan.ubahBahasaSub(ctx, sub)
                    val subEfektifBaru = Simpanan.bahasaSub(ctx)
                    val dubAktif = calon.getOrNull(indeks)?.dub == true
                    val i = indeksAudioTerbaik(calon, dub)
                    if (dub != dubAktif && i >= 0) {
                        pilihanSub = subEfektifBaru; gantiCalon(i, blacklist = false, gantiAudio = true)
                    } else if (subEfektifBaru != pilihanSub) {
                        // Ganti sub saja: overlay cue dimuat
                        // ulang, video tidak disiapkan ulang.
                        if (perluSiapkanUlang(dubAktif, dub, true))
                            calon.getOrNull(indeks)?.let {
                                siapkan(it, posisiUntukCalon(
                                    player.currentPosition,
                                    it.geserSubMs, it.geserSubMs,
                                    durasi)) }
                        pilihanSub = subEfektifBaru
                    }
                },
                onBatal = { panelBawah = "" },
                modifier = Modifier.matchParentSize())
            if (panelBawah == "episode") PanelEpisode(judul, episode, layarPenuh,
                onEpisode = { ep -> panelBawah = ""; onEpisode(ep) },
                onTutup = { panelBawah = "" },
                modifier = Modifier.matchParentSize())
            }
            }
        }
        if (!layarPenuh && !pip) KomentarEpisode(judul.id, episode) {
            // Tepat di bawah pemutar: pilih audio di paling kiri,
            // aksi di kanan. Sorotan mengikuti audio yang diputar.
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            PilihAudio(
                dubAktif = calon.getOrNull(indeks)?.dub ?: pilihanDub,
                adaJepang = calon.any { !it.dub },
                adaInggris = calon.any { it.dub },
                onPilih = { dub ->
                    audioManual = true
                    pilihanDub = dub
                    Simpanan.ubahBahasaAudio(ctx, if (dub) "en" else "ja")
                    val i = indeksAudioTerbaik(calon, dub)
                    if (calon.getOrNull(indeks)?.dub != dub && i >= 0)
                        gantiCalon(i, blacklist = false,
                            gantiAudio = true)
                })
            Spacer(Modifier.weight(1f))
            AksiPutar(Icons.Outlined.Share, com.animekit.app.R.string.bagikan) {
                val kirim = android.content.Intent(android.content.Intent.ACTION_SEND)
                    .setType("text/plain")
                    .putExtra(android.content.Intent.EXTRA_TEXT,
                        ctx.getString(com.animekit.app.R.string.bagikan_di_animekit, judul.judul))
                ctx.startActivity(android.content.Intent.createChooser(
                    kirim, ctx.getString(com.animekit.app.R.string.bagikan))
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NO_USER_ACTION))
            }
            AksiPutar(Icons.Outlined.Flag, com.animekit.app.R.string.laporkan) {
                // Ke kanal #laporan server Discord, pesan tersalin
                // untuk ditempel (judul/episode/ID ikut).
                val pesan = ctx.getString(com.animekit.app.R.string.pesan_lapor,
                    judul.judul, episode, judul.id)
                if (!com.animekit.app.data.DiscordKanal.buka(ctx, pesan,
                        com.animekit.app.R.string.pesan_discord_laporan,
                        com.animekit.app.data.DiscordKanal.UNDANGAN_LAPORAN))
                    android.widget.Toast.makeText(ctx,
                        com.animekit.app.data.DiscordKanal.UNDANGAN_LAPORAN,
                        android.widget.Toast.LENGTH_LONG).show()
            }
            if (!offline) AksiPutar(IkonUnduh,
                com.animekit.app.R.string.unduh) { dialogUnduh = true }
            }
            Spacer(Modifier.height(16.dp))
            // Satu bar selebar layar seperti tombol awal. Bila ada episode
            // sebelumnya, bar terbagi dua dan tetap menyatu.
            val sebelum = judul.episodeSebelum(episode)
            val sesudah = judul.episodeSesudah(episode)
            if (sebelum != null || sesudah != null) {
                Row(Modifier.fillMaxWidth().height(36.dp)
                    .clip(CircleShape).background(KremGelap)) {
                    if (sebelum != null) TombolEpisode(Icons.Filled.SkipPrevious,
                        if (sesudah == null) com.animekit.app.R.string.episode_sebelumnya
                        else com.animekit.app.R.string.sebelumnya,
                        ikonDiKiri = true, utama = false,
                        modifier = Modifier.weight(1f)) { onEpisode(sebelum) }
                    if (sesudah != null) TombolEpisode(Icons.Filled.SkipNext,
                        if (sebelum == null) com.animekit.app.R.string.episode_berikutnya
                        else com.animekit.app.R.string.berikutnya,
                        ikonDiKiri = sebelum == null, utama = true,
                        modifier = Modifier.weight(1f)) { onEpisode(sesudah) }
                }
                Spacer(Modifier.height(16.dp))
            }
            // Sama seperti halaman Detail: dasar katalog dulu, bila
            // kosong pakai sinopsis dari cache/permintaan Detail.
            val sinopsisKatalog = remember(judul.id, judul.sinopsisDasar,
                    judul.bahasaDasar) {
                com.animekit.app.data.sinopsisEnglish(judul) }
            var sinopsisDetail by remember(judul.id) {
                mutableStateOf(com.animekit.app.data.SinopsisPrefetch.cache(judul.id)
                    ?: com.animekit.app.data.Katalog.detailMemori(judul.id)
                        ?.sinopsis) }
            LaunchedEffect(judul.id) {
                if (sinopsisKatalog != null || sinopsisDetail != null || offline)
                    return@LaunchedEffect
                val d = com.animekit.app.data.Katalog.detailCache(judul.id)
                    ?.takeIf { it.sinopsis != null }
                    ?: com.animekit.app.data.Katalog.detailJudul(judul.id)
                d?.sinopsis?.let {
                    sinopsisDetail = it
                    com.animekit.app.data.SinopsisPrefetch.catat(judul.id, it)
                }
            }
            val sinopsis = bersihSinopsisPutar(sinopsisKatalog ?: sinopsisDetail ?: "")
            if (sinopsis.isNotBlank()) {
                var buka by remember { mutableStateOf(false) }
                val panjang = sinopsis.length > 90
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                    .animateContentSize()
                    .clickable(enabled = panjang) { buka = !buka }) {
                    Text(androidx.compose.ui.res.stringResource(com.animekit.app.R.string.sinopsis), color = Putih, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                    Spacer(Modifier.height(6.dp))
                    Text(sinopsis, fontSize = 14.sp, lineHeight = 22.sp, color = Color(0xFFC9C9CE),
                        maxLines = if (buka || !panjang) Int.MAX_VALUE else 3,
                        overflow = TextOverflow.Ellipsis)
                    if (panjang) Text(ctx.getString(if (buka)
                        com.animekit.app.R.string.sembunyikan
                        else com.animekit.app.R.string.selengkapnya),
                        color = Kuning, fontWeight = FontWeight.Bold, fontSize = 14.sp,
                        modifier = Modifier.padding(top = 8.dp))
                }
            }
            Box(Modifier.padding(vertical = 16.dp).fillMaxWidth().height(1.dp)
                .background(Color(0x1FFFFFFF)))
        }
    }
    if (dialogUnduh) com.animekit.app.ui.DialogUnduhEpisode(judul, listOf(episode),
        // Unduhan ikut audio dan subtitel yang sedang ditonton.
        audioTonton = if (calon.getOrNull(indeks)?.dub ?: pilihanDub) "en" else "ja",
        subTonton = pilihanSub,
        onTutup = { dialogUnduh = false },
        onSelesai = { pesan ->
            dialogUnduh = false
            android.widget.Toast.makeText(ctx, pesan, android.widget.Toast.LENGTH_LONG).show()
        })
    // Potret: lapisan bening di bawah video, sentuhan menutup menu.
    if (panel && !layarPenuh && !pip) Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Spacer(Modifier.fillMaxWidth().aspectRatio(16f / 9f))
        Box(Modifier.fillMaxWidth().weight(1f).clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null) { panel = false })
    }
    }
    }
}

/** Tombol segmen Jepang/Inggris ringkas. Audio yang tidak ada di
 *  episode ini tampil redup dan tidak bisa diketuk. */
@Composable
private fun PilihAudio(dubAktif: Boolean, adaJepang: Boolean, adaInggris: Boolean,
                       onPilih: (Boolean) -> Unit) {
    Row(Modifier.clip(CircleShape).background(KremGelap)) {
        listOf(
            Triple(false, com.animekit.app.R.string.jepang, adaJepang),
            Triple(true, com.animekit.app.R.string.inggris, adaInggris),
        ).forEach { (dub, nama, ada) ->
            val aktif = ada && dub == dubAktif
            Text(androidx.compose.ui.res.stringResource(nama),
                // Tanpa bulat per segmen: tepi tengah rata, ujung luar
                // ikut bentuk wadah (sama seperti bar pindah episode).
                Modifier.widthIn(min = 68.dp)
                    .background(if (aktif) Putih else Color.Transparent)
                    .clickable(enabled = ada && !aktif) { onPilih(dub) }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                color = when {
                    aktif -> Hitam
                    ada -> TintaLembut
                    else -> Color(0xFF5A5A5A)
                },
                fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
        }
    }
}

/** Satu bagian bar pindah episode. */
@Composable
private fun TombolEpisode(ikon: androidx.compose.ui.graphics.vector.ImageVector,
                          label: Int, ikonDiKiri: Boolean, utama: Boolean,
                          modifier: Modifier, onKlik: () -> Unit) {
    val warna = if (utama) Hitam else Putih
    Row(modifier.fillMaxHeight()
        .background(if (utama) Putih else Color.Transparent)
        .clickable(onClick = onKlik),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically) {
        if (ikonDiKiri) Icon(ikon, null, tint = warna,
            modifier = Modifier.padding(end = 6.dp).size(18.dp))
        Text(androidx.compose.ui.res.stringResource(label), color = warna,
            fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1,
            overflow = TextOverflow.Ellipsis)
        if (!ikonDiKiri) Icon(ikon, null, tint = warna,
            modifier = Modifier.padding(start = 6.dp).size(18.dp))
    }
}

/** Ikon aksi dengan label kecil di bawahnya. */
@Composable
private fun AksiPutar(ikon: androidx.compose.ui.graphics.vector.ImageVector,
                      label: Int, onKlik: () -> Unit) {
    Column(Modifier.widthIn(min = 52.dp).clip(RoundedCornerShape(8.dp))
        .clickable(onClick = onKlik).padding(horizontal = 2.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(ikon, null, tint = Putih, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(3.dp))
        Text(androidx.compose.ui.res.stringResource(label), color = TintaLembut,
            fontSize = 10.sp, lineHeight = 13.sp, maxLines = 1)
    }
}

/** Satu entri antrean coba sub pemutar utama. */
private data class EntriAntreanSub(
    val url: String, val jalur: String,
    val headers: Map<String, String> = emptyMap(),
    val langLangsung: String? = null)

/**
 * Terjemahkan seluruh cue trek langsung ke Indonesia per batch
 * (pola Cuplikan, diperluas satu episode): pintu clients5 dulu,
 * cadangan gtx dua host, cue/waktu tidak diubah. Batch yang
 * terisi di bawah separuh = gagal (null), pemanggil lanjut
 * calon berikut; tidak ada Inggris apa adanya yang dipasang
 * sebagai sub Indonesia.
 */
private suspend fun terjemahBatch(cues: List<CueSub>,
                                  bahasa: String): List<CueSub>? {
    val tl = if (bahasa == "zh") "zh-CN" else bahasa
    val keluar = mutableListOf<CueSub>()
    for (batch in Subtitel.potongBatch(cues)) {
        val hasil = withContext(Dispatchers.IO) {
            cobaBatal {
                var terjemah: List<String?>? = null
                cobaBatal {
                    val q = batch.joinToString("&") { cue ->
                        "q=" + java.net.URLEncoder.encode(
                            cue.teks.replace("\n", " "), "UTF-8") }
                    val u = "https://clients5.google.com/translate_a/t?" +
                        "client=dict-chrome-ex&sl=auto&tl=$tl&" + q
                    val teks = Katalog.http.newBuilder().callTimeout(15,
                        java.util.concurrent.TimeUnit.SECONDS).build()
                        .newCall(Request.Builder().url(u)
                            .header("User-Agent", "Mozilla/5.0")
                            .build()).batalBisa { r ->
                            if (r.isSuccessful) r.body?.string()
                            else null }
                    if (teks != null) {
                        val larik = org.json.JSONArray(teks)
                        terjemah = batch.mapIndexed { i, _ ->
                            larik.optString(i).trim()
                                .takeIf { it.isNotEmpty() } }
                    }
                }
                if (terjemah == null ||
                    terjemah!!.count { !it.isNullOrBlank() } * 2 <
                        batch.size) {
                    val gabung = batch.joinToString("\n@@@\n") {
                        it.teks.replace("\n", " ") }
                    for (basis in listOf(
                        "https://translate.googleapis.com/translate_a/single?client=gtx",
                        "https://translate.google.co.id/translate_a/single?client=gtx")) {
                        val u = basis + "&sl=auto&tl=$tl&dt=t&q=" +
                            java.net.URLEncoder.encode(gabung, "UTF-8")
                        val teks = cobaBatal {
                            Katalog.http.newBuilder().callTimeout(15,
                                java.util.concurrent.TimeUnit.SECONDS)
                                .build()
                                .newCall(Request.Builder().url(u)
                                    .header("User-Agent", "Mozilla/5.0")
                                    .build()).batalBisa { r ->
                                    if (r.isSuccessful) r.body?.string()
                                    else null }
                        }.getOrNull() ?: continue
                        val segmen = org.json.JSONArray(teks)
                            .optJSONArray(0) ?: continue
                        val gabungHasil = buildString {
                            for (i in 0 until segmen.length())
                                append(segmen.optJSONArray(i)
                                    ?.optString(0) ?: "")
                        }
                        val bagian = gabungHasil
                            .split(Regex("""\n?@@@\n?"""))
                        terjemah = batch.mapIndexed { i, _ ->
                            bagian.getOrNull(i)?.trim()
                                ?.takeIf { it.isNotEmpty() } }
                        if (terjemah!!.count {
                                !it.isNullOrBlank() } * 2 >=
                            batch.size) break
                    }
                }
                terjemah
            }.getOrNull()
        } ?: return null
        keluar += Subtitel.gabungTerjemah(batch, hasil)
            ?: return null
    }
    return keluar.takeIf { it.isNotEmpty() }
}

/**
 * Overlay sub yang jalan sendiri: state posisi + loop 100 ms +
 * gambar cue, SEMUA di composable kecil ini. Sengaja dipisah dari
 * IsiPutar (301 register di dex): tiga crash beruntun
 * AK-1223-133450/134605/135241 membuktikan tangkapan state loop
 * sub di metode raksasa itu null saat pemutar mulai, walau sudah
 * holder eksplisit dan R8 -dontoptimize. Di sini tangkapannya
 * dibuat metode kecil, bukan register ke-146 metode raksasa.
 */
@Composable
private fun OverlaySubJalan(player: ExoPlayer, cues: List<CueSub>, geserMs: Long,
                            layarPenuh: Boolean, kontrol: Boolean,
                            latarPekat: Boolean, modifier: Modifier = Modifier) {
    val posisiSub = remember { mutableStateOf(0L) }
    LaunchedEffect(player) {
        while (true) {
            posisiSub.value = player.currentPosition.coerceAtLeast(0)
            delay(100)
        }
    }
    Subtitel.cuePada(cues, posisiSub.value - geserMs)?.let { cue ->
        SubOverlay(cue.teks, layarPenuh, modifier,
            kontrol = kontrol, latarPekat = latarPekat)
    }
}

/**
 * Overlay subtitle: putih ber-outline hitam tipis, bawah tengah, maks 2 baris.
 * Digambar sesudah kontrol; posisinya tetap di tepi bawah.
 */
@Composable
fun SubOverlay(teks: String, layarPenuh: Boolean, modifier: Modifier = Modifier,
               kontrol: Boolean = true, latarPekat: Boolean = false) {
    val bawah = Subtitel.jarakBawahDp(layarPenuh).dp
    val ukuran = if (layarPenuh) 20.sp else 15.sp // sub REA 20
    val tinggiBaris = if (layarPenuh) 30.sp else 20.sp
    Box(modifier.fillMaxWidth()
        .padding(horizontal = 28.dp)
        .padding(bottom = bawah),
        contentAlignment = Alignment.Center) {
        // Calon tersangka hardsub: latar pekat menutup teks Inggris
        // menempel di bawah cue Indonesia (pola Only!), calon bersih
        // tanpa latar.
        if (latarPekat) Box(Modifier
            .background(Color(0xC7000000), RoundedCornerShape(6.dp))
            .padding(horizontal = 10.dp, vertical = 4.dp)) {
            Text(teks, maxLines = 2, overflow = TextOverflow.Ellipsis,
                style = TextStyle(color = Color.Transparent, fontSize = ukuran,
                    fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                    lineHeight = tinggiBaris))
        }
        // Lapisan outline: teks yang sama digambar stroke hitam tipis.
        Text(teks, maxLines = 2, overflow = TextOverflow.Ellipsis,
            style = TextStyle(color = Color.Black, fontSize = ukuran,
                fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                lineHeight = tinggiBaris,
                drawStyle = Stroke(width = 3f, join = StrokeJoin.Round)))
        // Lapisan isi: putih dengan bayangan halus supaya terbaca di gambar terang.
        Text(teks, maxLines = 2, overflow = TextOverflow.Ellipsis,
            style = TextStyle(color = Putih, fontSize = ukuran,
                fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                lineHeight = tinggiBaris,
                shadow = Shadow(Color(0xCC000000), Offset(0f, 2f), blurRadius = 4f)))
    }
}

private fun waktu(ms: Long): String {
    val d = (ms / 1000).coerceAtLeast(0)
    return if (d >= 3600) "%d:%02d:%02d".format(d / 3600, (d % 3600) / 60, d % 60)
    else "%02d:%02d".format(d / 60, d % 60)
}

/**
 * Ukuran pemutar. Potret dan lanskap memakai SUSUNAN yang sama
 * (bar atas, kontrol tengah, seek bar, baris menu bawah); hanya skalanya
 * yang berbeda. Semua angka ukuran ada di sini, tidak tersebar di layout.
 */
private class UkPutar(
    val pad: Dp, val padAtas: Dp, val padBawah: Dp,
    val judul: TextUnit, val teks: TextUnit,
    val kotakIkon: Dp, val ikonAtas: Dp,
    val kotakSeek10: Dp, val ikonSeek10: Dp,
    val tinggiJeda: Dp, val jarakTengah: Dp, val thumb: Dp,
    val ikonMenu: Dp, val teksMenu: TextUnit, val padMenuV: Dp, val jarakMenu: Dp,
    val gradBawah: Dp, val lewatiBawah: Dp, val teksLewati: TextUnit,
    val padLewatiH: Dp, val padLewatiV: Dp,
    val ikonGalat: Dp, val teksGalat: TextUnit, val teksGalatKecil: TextUnit,
)

private val UkPotret = UkPutar(
    pad = 16.dp, padAtas = 4.dp, padBawah = 2.dp,
    judul = 14.sp, teks = 12.sp,
    kotakIkon = 48.dp, ikonAtas = 24.dp,
    kotakSeek10 = 48.dp, ikonSeek10 = 32.dp,
    tinggiJeda = 30.dp, jarakTengah = 48.dp, thumb = 12.dp,
    ikonMenu = 16.dp, teksMenu = 11.sp, padMenuV = 6.dp, jarakMenu = 8.dp,
    gradBawah = 100.dp, lewatiBawah = 74.dp, teksLewati = 10.sp,
    padLewatiH = 10.dp, padLewatiV = 3.dp,
    ikonGalat = 36.dp, teksGalat = 15.sp, teksGalatKecil = 13.sp,
)

// Lanskap pola REA pemutar: atas top13 close24 judul14, tengah
// seek40 kotak60 play64 kotak96 jarak82, bawah teks14 jarak16,
// seek knob20 waktu13, lewati pad6x12 teks14. Potret tetap ringkas
// (pemutar mulai potret aturan pengguna, bukan lanskap paksa Laftel).
private val UkLanskap = UkPutar(
    pad = 24.dp, padAtas = 13.dp, padBawah = 16.dp,
    judul = 14.sp, teks = 13.sp,
    kotakIkon = 48.dp, ikonAtas = 24.dp,
    kotakSeek10 = 60.dp, ikonSeek10 = 40.dp,
    tinggiJeda = 42.7.dp, jarakTengah = 82.dp, thumb = 14.dp,
    ikonMenu = 18.dp, teksMenu = 12.sp, padMenuV = 6.dp, jarakMenu = 24.dp,
    gradBawah = 160.dp, lewatiBawah = 96.dp, teksLewati = 12.sp,
    padLewatiH = 10.dp, padLewatiV = 4.dp,
    ikonGalat = 48.dp, teksGalat = 18.sp, teksGalatKecil = 16.sp,
)

/** Ukuran isi panel di dalam player (potret ringkas, lanskap lega). */
private class UkPanel(
    val judul: TextUnit, val baris: TextUnit, val nilai: TextUnit,
    val padBaris: Dp, val padSisi: Dp, val lebarKartu: Dp, val teksKartu: TextUnit,
    val kotakTutup: Dp, val ikonTutup: Dp, val padTutup: Dp,
    val padAtasIsi: Dp, val padBawahIsi: Dp,
)

// Panel potret mengisi kotak video 16:9 (+-360x203dp): baris rapat.
private val PanelPotret = UkPanel(
    judul = 14.sp, baris = 13.sp, nilai = 13.sp,
    padBaris = 6.dp, padSisi = 16.dp, lebarKartu = 128.dp, teksKartu = 12.sp,
    kotakTutup = 36.dp, ikonTutup = 22.dp, padTutup = 6.dp,
    padAtasIsi = 0.dp, padBawahIsi = 0.dp)
// Panel pengaturan REA: lebar 296, baris padV12 padH24 teks14,
// kartu episode 188x106 judul14.
// Menu titik tiga potret: kolom sempit di dalam video.
private val LebarMenuPotret = 164.dp
private val PanelPotretMenu = UkPanel(
    judul = 13.sp, baris = 12.sp, nilai = 11.sp,
    padBaris = 4.dp, padSisi = 8.dp, lebarKartu = 128.dp, teksKartu = 12.sp,
    kotakTutup = 36.dp, ikonTutup = 22.dp, padTutup = 6.dp,
    padAtasIsi = 0.dp, padBawahIsi = 0.dp)
private val PanelLanskap = UkPanel(
    judul = 16.sp, baris = 14.sp, nilai = 14.sp,
    padBaris = 12.dp, padSisi = 24.dp, lebarKartu = 188.dp, teksKartu = 14.sp,
    kotakTutup = 48.dp, ikonTutup = 24.dp, padTutup = 12.dp,
    padAtasIsi = 0.dp, padBawahIsi = 0.dp)

private val AbuGaris = Color(0xFF323232) // REA DARKGRAY800

@Composable
private fun IkonDatar(ikon: androidx.compose.ui.graphics.vector.ImageVector,
                      kotak: Dp = 44.dp, glif: Dp = 26.dp,
                      modifier: Modifier = Modifier, onKlik: () -> Unit) {
    Box(modifier.size(kotak).clip(CircleShape).clickable { onKlik() }, Alignment.Center) {
        Icon(ikon, null, tint = Putih, modifier = Modifier.size(glif))
    }
}

/** Panah melingkar + angka detik; dipakai tombol dan ketuk ganda. */
@Composable
private fun IkonLompat(maju: Boolean, detik: Int, ukuran: Dp) {
    Box(Modifier.size(ukuran), Alignment.Center) {
        Icon(Icons.Rounded.IkonPanahLompat, null, tint = Putih,
            modifier = Modifier.size(ukuran)
                .lapisanGrafis { scaleX = if (maju) -1f else 1f })
        Text("$detik", color = Putih, fontWeight = FontWeight.Bold,
            fontSize = (ukuran.value * if (detik < 100) 0.28f else 0.22f).sp,
            modifier = Modifier.padding(top = ukuran * 0.1f))
    }
}

/** Tombol jeda: dua batang tebal bersudut bulat (tanpa lingkaran); putar = segitiga. */
@Composable
private fun TombolJeda(main: Boolean, tinggi: Dp, onKlik: () -> Unit,
                        kotak: Dp = tinggi * 1.8f) {
    val keterangan = androidx.compose.ui.res.stringResource(
        if (main) com.animekit.app.R.string.jeda else com.animekit.app.R.string.putar)
    Box(Modifier.size(kotak).clip(CircleShape)
        .clickable(onClickLabel = keterangan) { onKlik() },
        Alignment.Center) {
        if (main) Row(horizontalArrangement = Arrangement.spacedBy(tinggi * 0.26f)) {
            repeat(2) {
                Box(Modifier.width(tinggi * 0.31f).height(tinggi)
                    .clip(RoundedCornerShape(tinggi * 0.12f)).background(Putih))
            }
        } else Icon(Icons.Filled.PlayArrow, androidx.compose.ui.res.stringResource(com.animekit.app.R.string.putar), tint = Putih,
            modifier = Modifier.size(tinggi * 1.5f))
    }
}

@Composable
private fun MenuBawahPutar(ikon: androidx.compose.ui.graphics.vector.ImageVector,
                           teks: String, uk: UkPutar, onKlik: () -> Unit) {
    Row(Modifier.clip(RoundedCornerShape(8.dp)).clickable { onKlik() }
        .padding(horizontal = 4.dp, vertical = uk.padMenuV),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(ikon, null, tint = Putih, modifier = Modifier.size(uk.ikonMenu))
        Spacer(Modifier.width(4.dp)) // REA gap ikon-teks 4
        Text(teks, color = Putih, fontSize = uk.teksMenu, maxLines = 1, softWrap = false)
    }
}

/**
 * Kontrol pemutar, satu susunan untuk potret dan lanskap:
 *  atas   : tutup + judul di kiri, menu ⋮ di kanan
 *  tengah : mundur 10 - jeda/putar - maju 10
 *  bawah  : waktu - seek bar - durasi - layar penuh, lalu baris menu
 *           (Audio & Subtitel, Episode, Kunci) di tengah; Sebelumnya/Berikutnya hanya di lanskap
 */
@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun KontrolPutar(
    uk: UkPutar, layarPenuh: Boolean, judulBar: String, tengah: Boolean,
    sibuk: Boolean = false,
    main: Boolean, posisi: Long, durasi: Long, adaBerikut: Boolean,
    adaSebelum: Boolean = false,
    terbuffer: Long = 0L, gambarPratinjau: String = "",
    onTutup: () -> Unit, onMenu: () -> Unit,
    onMundur: () -> Unit, onMaju: () -> Unit, onJeda: () -> Unit,
    onSeek: (Float) -> Unit, onSentuh: () -> Unit, onLayarPenuh: () -> Unit,
    onAudio: () -> Unit, onDaftarEpisode: () -> Unit, onBerikut: () -> Unit,
    onSebelum: () -> Unit = {},
    onKunci: () -> Unit, modifier: Modifier = Modifier,
    modeLayar: ModeLayarVideo = ModeLayarVideo.PAS,
    onModeLayar: () -> Unit = {},
    lompatArah: Int = 0, lompatTotal: Int = 0,
) {
    // Selama digeser, thumb mengikuti jari; seek sekali saat dilepas.
    var geserSeek by remember { mutableStateOf<Float?>(null) }
    Box(modifier) {
        // Gaya Crunchyroll: lapisan gelap rata, ikon polos, tombol tengah besar.
        Box(Modifier.fillMaxSize().background(Color(0x8C000000)))
        Box(Modifier.fillMaxSize()
            .then(if (layarPenuh) Modifier.displayCutoutPadding() else Modifier)) {
            val tepi = uk.pad - 8.dp
            // Satu garis tepi: glif 24 dp di kotak 48 dp menjorok 12 dp.
            val tepiIkon = uk.pad - (uk.kotakIkon - uk.ikonAtas) / 2
            Row(Modifier.align(Alignment.TopStart).fillMaxWidth()
                .padding(start = tepi, end = tepiIkon + 6.dp, top = uk.padAtas, bottom = uk.padAtas),
                verticalAlignment = Alignment.CenterVertically) {
                // Potret dan layar penuh sama: judul seri, lalu nomor episode.
                Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                    Text(judulBar.substringBeforeLast("  ·  "), color = Putih,
                        fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1,
                        overflow = TextOverflow.Ellipsis)
                    Text(judulBar.substringAfterLast("  ·  "),
                        color = Color(0xB3FFFFFF), fontSize = 13.sp, maxLines = 1)
                }
                // Pintasan penting langsung di pemutar, tanpa menu.
                // Daftar episode hanya di lanskap.
                // Cast TV: cermin layar bawaan HP.
                val ctxCast = androidx.compose.ui.platform.LocalContext.current
                IkonDatar(Icons.Filled.Cast, 36.dp, 20.dp) {
                    bukaCastTv(ctxCast)
                }
                if (layarPenuh) IkonDatar(Icons.Outlined.VideoLibrary, 36.dp, 20.dp) { onDaftarEpisode() }
                IkonDatar(Icons.Outlined.Lock, 36.dp, 20.dp) { onKunci() }
            }
            if (tengah) Row(Modifier.align(Alignment.Center),
                horizontalArrangement = Arrangement.spacedBy(uk.jarakTengah),
                verticalAlignment = Alignment.CenterVertically) {
                val besar = if (layarPenuh) 96.dp else 64.dp
                val ikonLompat = if (layarPenuh) 48.dp else 36.dp
                Box(Modifier.size(uk.kotakSeek10).clip(CircleShape)
                    .clickable(onClickLabel = androidx.compose.ui.res.stringResource(
                        com.animekit.app.R.string.mundur_10_detik)) { onMundur() },
                    Alignment.Center) {
                    IkonLompat(false, if (lompatArah < 0) lompatTotal else 10, ikonLompat)
                }
                if (sibuk) Spacer(Modifier.size(besar))
                else TombolJeda(main, besar * 0.5f, { onJeda() }, kotak = besar)
                Box(Modifier.size(uk.kotakSeek10).clip(CircleShape)
                    .clickable(onClickLabel = androidx.compose.ui.res.stringResource(
                        com.animekit.app.R.string.maju_10_detik)) { onMaju() },
                    Alignment.Center) {
                    IkonLompat(true, if (lompatArah > 0) lompatTotal else 10, ikonLompat)
                }
            }
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .padding(bottom = uk.padBawah),
                horizontalAlignment = Alignment.End) {
                // Lanskap: Episode Sebelumnya di kiri, Episode
                // Berikutnya di kanan, sama-sama di atas seek bar.
                if (layarPenuh && (adaSebelum || adaBerikut))
                    Row(Modifier.fillMaxWidth()
                        .padding(start = uk.pad - 4.dp, end = uk.pad - 4.dp)) {
                        if (adaSebelum) MenuBawahPutar(Icons.Rounded.IkonSebelum, androidx.compose.ui.res.stringResource(com.animekit.app.R.string.episode_sebelumnya), uk) { onSebelum() }
                        Spacer(Modifier.weight(1f))
                        if (adaBerikut) MenuBawahPutar(Icons.Rounded.IkonBerikut, androidx.compose.ui.res.stringResource(com.animekit.app.R.string.episode_berikutnya), uk) { onBerikut() }
                    }
                Row(Modifier.fillMaxWidth()
                    // Kotak ikon di baris ini 48 dp; +4 dp menjaga glif
                    // paling kanan tetap di dekat posisi lama.
                    .padding(start = uk.pad - uk.thumb / 2, end = tepiIkon + 4.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    val pecahPosisi =
                        if (durasi > 0) (posisi.toFloat() / durasi).coerceIn(0f, 1f) else 0f
                    val pecah = geserSeek ?: pecahPosisi
                    val keadaanSeek = rememberSliderState(
                        value = pecahPosisi, trackRange = 0f..1f)
                    LaunchedEffect(pecahPosisi, geserSeek) {
                        if (geserSeek == null) keadaanSeek.value = pecahPosisi
                    }
                    Slider(state = keadaanSeek,
                        onValueChange = {
                            keadaanSeek.value = it; geserSeek = it; onSentuh()
                        },
                        onValueChangeFinished = {
                            geserSeek?.let { onSeek(it) }
                            geserSeek = null
                        },
                        modifier = Modifier.weight(1f).height(28.dp),
                        thumb = { Box(Modifier.size(uk.thumb).clip(CircleShape)
                            .background(AksenPutar)) },
                        track = {
                            Box(Modifier.fillMaxWidth().height(4.dp)
                                .background(Color(0x4DFFFFFF))) {
                                val pecahBuffer = if (durasi > 0)
                                    (terbuffer.toFloat() / durasi).coerceIn(0f, 1f) else 0f
                                Box(Modifier.fillMaxWidth(pecahBuffer).fillMaxHeight()
                                    .background(Color(0x80FFFFFF)))
                                Box(Modifier.fillMaxWidth(pecah).fillMaxHeight()
                                    .background(AksenPutar))
                            }
                        })
                    // Sisa waktu, mengikuti posisi jari saat digeser.
                    Text(if (durasi > 0) waktu(durasi - (pecah * durasi).toLong()) else "--:--",
                        Modifier.padding(start = 8.dp, end = 2.dp), color = Putih,
                        fontSize = uk.teks, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    // Pelebaran layar di pojok kanan bawah,
                    // sebelah layar penuh; ikon berubah tiap
                    // ketuk Pas -> Penuhi -> Regang.
                    IkonDatar(when (modeLayar) {
                        ModeLayarVideo.PAS -> Icons.Filled.FitScreen
                        ModeLayarVideo.PENUHI -> Icons.Filled.Crop
                        ModeLayarVideo.REGANG -> Icons.Filled.OpenInFull
                    }, 48.dp, 28.dp) { onModeLayar() }
                    IkonDatar(if (layarPenuh) Icons.Rounded.IkonKecil else Icons.Rounded.IkonPenuh,
                        48.dp, 28.dp) { onLayarPenuh() }
                }
            }
        }
        // Pratinjau saat seret seek pola REA: kotak lebar 154 radius 4
        // latar 121212, gradasi bawah, waktu 13 tebal padding bawah 8.
        // Sumber frame thumbnail tidak ada di calon, jadi gambarnya
        // banner judul; waktunya persis posisi seret.
        geserSeek?.let { pecahGeser ->
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val lebarKotak = if (layarPenuh) 154.dp else 120.dp
                val tinggiKotak = lebarKotak * 9f / 16f
                val kiriArea = uk.pad
                val lebarArea = maxWidth - uk.pad - 70.dp - uk.kotakIkon
                val xKotak = (kiriArea + lebarArea * pecahGeser - lebarKotak / 2)
                    .coerceIn(8.dp, maxWidth - lebarKotak - 8.dp)
                Box(Modifier.align(Alignment.BottomStart)
                    .offset(x = xKotak, y = -(uk.padBawah + 44.dp))
                    .size(lebarKotak, tinggiKotak)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF121212))) {
                    if (gambarPratinjau.isNotBlank())
                        Gambar(gambarPratinjau, null, Modifier.matchParentSize(),
                            contentScale = ContentScale.Crop)
                    Box(Modifier.matchParentSize().background(
                        Brush.verticalGradient(listOf(
                            Color.Transparent, Color(0xCC000000)))))
                    Text(waktu((pecahGeser * durasi).toLong()),
                        Modifier.align(Alignment.BottomCenter)
                            .padding(bottom = 8.dp),
                        color = Putih, fontSize = 13.sp,
                        fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/** Layar galat video, gayanya sama dengan layar gagal muat katalog:
 *  ikon 24 dp, judul tebal 14 sp, keterangan abu 12 sp, tombol pil putih.
 *  Isi dipusatkan di bawah bar judul sehingga tidak saling menimpa. */
@Composable
private fun LayarGalat(uk: UkPutar, layarPenuh: Boolean, judulBar: String,
                       sebabRes: Int =
                           com.animekit.app.R.string.video_gagal_ket,
                       onTutup: () -> Unit, onCoba: () -> Unit,
                       modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    // HP offline: jangan menyalahkan server.
    val offline = !com.animekit.app.data.PengelolaUnduhan.adaJaringan(ctx)
    Column(modifier.background(Color.Black)
        .then(if (layarPenuh) Modifier.displayCutoutPadding() else Modifier)) {
        Row(Modifier.fillMaxWidth()
            .padding(horizontal = uk.pad - 8.dp, vertical = uk.padAtas),
            verticalAlignment = Alignment.CenterVertically) {
            IkonDatar(Icons.Filled.Close, uk.kotakIkon, uk.ikonAtas) { onTutup() }
            Text(judulBar, color = Putih, fontWeight = FontWeight.Bold,
                fontSize = uk.judul, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp))
        }
        Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center) {
            Icon(Icons.Outlined.ErrorOutline, null, tint = Color(0xFFABABAB),
                modifier = Modifier.size(24.dp))
            Spacer(Modifier.height(8.dp))
            Text(androidx.compose.ui.res.stringResource(
                com.animekit.app.R.string.video_gagal_judul), color = Putih,
                fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 21.sp,
                textAlign = TextAlign.Center)
            Spacer(Modifier.height(2.dp))
            Text(androidx.compose.ui.res.stringResource(
                if (offline) com.animekit.app.R.string.katalog_gagal else sebabRes),
                color = Color(0xFFABABAB), fontSize = 12.sp, lineHeight = 18.sp,
                textAlign = TextAlign.Center)
            Spacer(Modifier.height(12.dp))
            Box(Modifier.height(36.dp).clip(CircleShape)
                .background(Putih).clickable { onCoba() }
                .padding(horizontal = 16.dp), Alignment.Center) {
                Text(androidx.compose.ui.res.stringResource(
                    com.animekit.app.R.string.coba_lagi), color = Color.Black,
                    fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
        }
    }
}

/**
 * Wadah panel pola REA (transisi seragam, lihat Transisi.kt):
 * - pengaturan: panel kanan lebar 296 latar hitam 80%, muncul dengan fade + zoom;
 *   sisa layar transparan (video samar terlihat), ketuk untuk menutup.
 * - episode/audio: latar hitam 60%, isi muncul dengan fade + zoom.
 * Potret: susunan sama, panel pengaturan selebar kotak video.
 */
@Composable
private fun WadahPanel(layarPenuh: Boolean, onTutup: () -> Unit,
                       modifier: Modifier = Modifier,
                       kanan: Boolean = false,
                       isi: @Composable BoxScope.((() -> Unit) -> Unit) -> Unit) {
    val status = remember { MutableTransitionState(false).apply { targetState = true } }
    // Tutup zip30: panel memudar keluar dulu, baru aksinya
    // dijalankan, supaya panel berikutnya tidak tumpang tindih.
    var lanjut by remember { mutableStateOf<(() -> Unit)?>(null) }
    val tutup: (() -> Unit) -> Unit = { aksi ->
        if (lanjut == null) { lanjut = aksi; status.targetState = false }
    }
    LaunchedEffect(status.isIdle, status.currentState) {
        if (status.isIdle && !status.currentState && !status.targetState)
            lanjut?.invoke()
    }
    BackHandler { tutup(onTutup) }
    // Latar gelap diam, hanya isi panel yang beranimasi.
    Box(modifier.clipToBounds().background(when {
            kanan -> Color.Transparent // REA: video samar
            else -> Color(0x99000000) // hitam 60%
        })
        .clickable(interactionSource = remember { MutableInteractionSource() },
            indication = null) { tutup(onTutup) }) {
        AnimatedVisibility(visibleState = status,
            enter = masukZoom(), exit = keluarZoom()) {
            Box(Modifier.fillMaxSize()
                .then(if (layarPenuh) Modifier.displayCutoutPadding() else Modifier)) {
                isi(tutup)
            }
        }
    }
}

/** Menelan ketukan di dalam isi panel supaya tidak ikut menutup panel. */
@Composable
private fun Modifier.telanKetuk(): Modifier = this.clickable(
    interactionSource = remember { MutableInteractionSource() },
    indication = null) { }

/** Baris menu REA: padding 12x24, teks 14 medium, nilai abu, panah 14. */
@Composable
private fun BarisPengaturan(teks: String, nilai: String, uk: UkPanel, onKlik: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onKlik() }
        .padding(horizontal = uk.padSisi, vertical = uk.padBaris),
        verticalAlignment = Alignment.CenterVertically) {
        Text(teks, Modifier.weight(1f).padding(end = 6.dp), color = Putih,
            fontSize = uk.baris, fontWeight = FontWeight.Medium, maxLines = 1,
            overflow = TextOverflow.Ellipsis)
        if (nilai.isNotEmpty()) Text(nilai, color = AbuPutar, fontSize = uk.nilai,
            fontWeight = FontWeight.Medium)
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Putih,
            modifier = Modifier.size(16.dp)) // REA arrow_right 14
    }
}

/**
 * Baris pilihan REA. Pengaturan: centang 24 di kiri, gap 16, teks 14
 * medium putih (nonaktif abu), padding 12x24. Track audio/sub:
 * teks kiri, centang kanan, padding 12 / kiri 32 / kanan 12.
 */
@Composable
private fun BarisPilihan(teks: String, aktif: Boolean, uk: UkPanel,
                         ket: String? = null, track: Boolean = false,
                         onKlik: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onKlik() }
        .padding(start = if (track) 12.dp else uk.padSisi,
            end = if (track) 8.dp else uk.padSisi,
            top = if (track) 3.dp else uk.padBaris,
            bottom = if (track) 3.dp else uk.padBaris),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (track) 0.dp else 16.dp)) {
        if (!track) {
            if (aktif) Icon(Icons.Rounded.Check, null, tint = Putih,
                modifier = Modifier.size(24.dp))
            else Spacer(Modifier.size(24.dp))
        }
        Text(teks, Modifier.weight(1f),
            color = if (track && !aktif) AbuPutar else Putih,
            fontSize = uk.baris,
            fontWeight = if (track && aktif) FontWeight.Bold else FontWeight.Medium)
        if (ket != null) Text(ket, color = AbuPutar, fontSize = uk.nilai,
            fontWeight = FontWeight.Medium)
        if (track) {
            if (aktif) Icon(Icons.Rounded.Check, null, tint = Putih,
                modifier = Modifier.size(18.dp))
            else Spacer(Modifier.size(18.dp))
        }
    }
}

/**
 * Menu pengaturan (⋮) pola REA: panel kanan 296 latar hitam 80% tinggi
 * penuh geser dari kanan, kepala tutup kanan atas (pad atas 16, sisi 16,
 * bawah 12), baris 12x24. Sub-panel mengganti isi panel yang sama.
 * Kualitas: Otomatis adaptif bawaan + ember manual nyata; tanpa Premium.
 */
@Composable
private fun PanelPengaturan(kualitasAda: List<Int>, kualitasJalan: Int,
                            kualitasPilih: Int, onKualitas: (Int) -> Unit,
                            kecepatan: Float, onKecepatan: (Float) -> Unit,
                            otomatis: Boolean, onOtomatis: (Boolean) -> Unit,
                            lewati: Boolean, onLewati: (Boolean) -> Unit,
                            layarPenuh: Boolean,
                            onAudio: () -> Unit, onEpisode: () -> Unit,
                            onKunci: () -> Unit,
                            onTutup: () -> Unit, modifier: Modifier = Modifier) {
    var halaman by remember { mutableStateOf("") }
    var masukanTerkirim by remember { mutableStateOf("") }
    val uk = if (layarPenuh) PanelLanskap else PanelPotretMenu
    // Satu kebenaran panel: MODE terpilih menentukan centang,
    // ember jalan menentukan label efektif. Otomatis: baris
    // "Otomatis • 720p" dan centang di Otomatis walau ember
    // jalan berpindah mengikuti jaringan. Manual: baris dan
    // centang ember pilihan yang sama.
    val kualitasEfektif = if (kualitasJalan > 0) kualitasJalan
        else if (kualitasPilih != Kualitas.OTOMATIS) kualitasPilih else 0
    WadahPanel(layarPenuh, onTutup, modifier, kanan = true) { tutup ->
        Column(Modifier.align(Alignment.CenterEnd).fillMaxHeight()
            .fillMaxWidth() // lebar diatur pemanggil
            .background(Color.Black) // hitam pekat seperti latar app
            .telanKetuk()) {
            Spacer(Modifier.height(8.dp))
            if (halaman.isNotEmpty()) Row(Modifier.fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp,
                    top = if (layarPenuh) 12.dp else 2.dp,
                    bottom = if (layarPenuh) 12.dp else 2.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically) {
                if (halaman.isNotEmpty()) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = Putih,
                        modifier = Modifier.size(48.dp).clickable { halaman = "" }.padding(12.dp))
                    Text(when (halaman) {
                        "kualitas" -> androidx.compose.ui.res.stringResource(
                            com.animekit.app.R.string.kualitas)
                        "kecepatan" -> androidx.compose.ui.res.stringResource(
                            com.animekit.app.R.string.kecepatan_putar)
                        "lewati" -> androidx.compose.ui.res.stringResource(
                            com.animekit.app.R.string.lewati_intro_outro)
                        "otomatis" -> androidx.compose.ui.res.stringResource(
                            com.animekit.app.R.string.putar_episode_berikut)
                        else -> androidx.compose.ui.res.stringResource(
                            com.animekit.app.R.string.kirim_masukan)
                    }, Modifier.weight(1f).padding(start = 12.dp), color = Putih,
                        fontWeight = FontWeight.Bold, fontSize = uk.judul, maxLines = 1,
                        overflow = TextOverflow.Ellipsis)
                }
            }
            androidx.compose.animation.AnimatedContent(halaman,
                transitionSpec = { com.animekit.app.ui.gantiHalaman() },
                label = "submenu") { sub ->
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                    if (sub.isEmpty()) {
                        // Menu bawah kontrol pindah ke panel (zip28);
                        // Episode ikut supaya daftar episode tetap terjangkau.
                        BarisPengaturan(androidx.compose.ui.res.stringResource(com.animekit.app.R.string.audio_subtitel), "", uk) { tutup(onAudio) }
                        BarisPengaturan(androidx.compose.ui.res.stringResource(com.animekit.app.R.string.episode), "", uk) { tutup(onEpisode) }
                        BarisPengaturan(androidx.compose.ui.res.stringResource(com.animekit.app.R.string.kunci), "", uk) { tutup(onKunci) }
                    }
                    when (sub) {
                        "kualitas" -> {
                            BarisPilihan(
                                Kualitas.labelMode(androidx.compose.ui.res.stringResource(com.animekit.app.R.string.otomatis), Kualitas.OTOMATIS, kualitasEfektif),
                                kualitasPilih == Kualitas.OTOMATIS, uk,
                                androidx.compose.ui.res.stringResource(com.animekit.app.R.string.mengikuti_jaringan)) {
                                tutup { onKualitas(Kualitas.OTOMATIS) } }
                            // Hanya varian nyata episode ini yang tampil;
                            // pilihan manual lama yang tidak ada di sini
                            // tidak dikarang jadi baris panel.
                            (kualitasAda + kualitasEfektif)
                                .filter { it in Kualitas.EMBER }.distinct()
                                .sortedDescending()
                                .forEach { h -> BarisPilihan("${h}p",
                                    kualitasPilih == h, uk,
                                    when (h) { 1080 -> "Full HD"; 720 -> "HD"
                                        else -> null }) {
                                    tutup { onKualitas(h) } } }
                        }
                        "kecepatan" -> listOf(0.5f, 1f, 1.2f, 1.5f, 2f).forEach { k ->
                            BarisPilihan(if (k == 1f) androidx.compose.ui.res.stringResource(com.animekit.app.R.string.normal) else "x $k", kecepatan == k, uk) {
                                onKecepatan(k); halaman = "" } }
                        "lewati" -> listOf(true, false).forEach { v ->
                            BarisPilihan(if (v) androidx.compose.ui.res.stringResource(com.animekit.app.R.string.nyala) else androidx.compose.ui.res.stringResource(com.animekit.app.R.string.mati), lewati == v, uk) {
                                onLewati(v); halaman = "" } }
                        "otomatis" -> listOf(true, false).forEach { v ->
                            BarisPilihan(if (v) androidx.compose.ui.res.stringResource(com.animekit.app.R.string.nyala) else androidx.compose.ui.res.stringResource(com.animekit.app.R.string.mati), otomatis == v, uk) {
                                onOtomatis(v); halaman = "" } }
                        "masukan" -> {
                            // Jenis laporan sub pola REA; dicatat ke laporan
                            // masalah aplikasi (tidak terkirim otomatis).
                            // Kode jenis stabil; label tampil resource.
                            listOf("terjemahan" to androidx.compose.ui.res.stringResource(com.animekit.app.R.string.masukan_terjemahan_salah),
                                "ketik" to androidx.compose.ui.res.stringResource(com.animekit.app.R.string.masukan_salah_ketik),
                                "sinkron" to androidx.compose.ui.res.stringResource(com.animekit.app.R.string.masukan_sub_tidak_sinkron),
                                "minta" to androidx.compose.ui.res.stringResource(com.animekit.app.R.string.masukan_minta_sub)).forEach { (jenis, labelJenis) ->
                                BarisPilihan(labelJenis, masukanTerkirim == jenis, uk) {
                                    masukanTerkirim = jenis
                                    com.animekit.app.data.LaporanGalat.kejadian(
                                        "Masukan subtitel: $jenis", "dari panel pemutar")
                                } }
                            if (masukanTerkirim.isNotEmpty()) Text(
                                androidx.compose.ui.res.stringResource(com.animekit.app.R.string.masukan_terima_kasih),
                                Modifier.padding(horizontal = uk.padSisi, vertical = 12.dp),
                                color = AbuPutar, fontSize = uk.baris)
                        }
                        else -> {
                            BarisPengaturan(androidx.compose.ui.res.stringResource(
                                com.animekit.app.R.string.kualitas),
                                Kualitas.labelMode(androidx.compose.ui.res.stringResource(com.animekit.app.R.string.otomatis), kualitasPilih, kualitasEfektif), uk) {
                                halaman = "kualitas" }
                            BarisPengaturan(androidx.compose.ui.res.stringResource(com.animekit.app.R.string.kecepatan_putar),
                                if (kecepatan == 1f) androidx.compose.ui.res.stringResource(
                                    com.animekit.app.R.string.normal)
                                else "x $kecepatan", uk) {
                                halaman = "kecepatan" }
                            BarisPengaturan(androidx.compose.ui.res.stringResource(
                                com.animekit.app.R.string.lewati_intro_outro),
                                if (lewati) androidx.compose.ui.res.stringResource(
                                    com.animekit.app.R.string.nyala)
                                else androidx.compose.ui.res.stringResource(com.animekit.app.R.string.mati),
                                uk) { halaman = "lewati" }
                            BarisPengaturan(androidx.compose.ui.res.stringResource(
                                com.animekit.app.R.string.putar_episode_berikut),
                                if (otomatis) androidx.compose.ui.res.stringResource(
                                    com.animekit.app.R.string.nyala)
                                else androidx.compose.ui.res.stringResource(com.animekit.app.R.string.mati),
                                uk) { halaman = "otomatis" }
                            BarisPengaturan(androidx.compose.ui.res.stringResource(
                                com.animekit.app.R.string.kirim_masukan),
                                "", uk) { halaman = "masukan" }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TajukKolom(teks: String, uk: UkPanel) {
    Text(teks, Modifier.fillMaxWidth().padding(bottom = 6.dp), color = Putih,
        fontWeight = FontWeight.Bold, fontSize = uk.judul, textAlign = TextAlign.Center)
}

/** Dialog Audio & Subtitel pola REA: kotak tengah maks 608x328 radius 4
 *  hitam di atas latar 60%, dua kolom, Batal/Terapkan (pilihan berlaku
 *  sesudah Terapkan). */
@Composable
private fun PanelAudioSub(calon: List<Calon>, indeks: Int, subMenempel: Boolean,
                          pilihanSub: String, pilihanDub: Boolean,
                          subAdaId: Boolean, layarPenuh: Boolean,
                          onTerapkan: (Boolean, String) -> Unit, onBatal: () -> Unit,
                          modifier: Modifier = Modifier,
                          offline: Boolean = false) {
    val ctx = LocalContext.current
    // Awal panel = pilihan tersimpan penonton, bukan sekadar
    // calon yang sedang jalan. Pilihan yang episode ini tidak
    // punya tetap tampil sebagai "belum tersedia" dan tidak
    // terhapus hanya karena panel dibuka lalu diterapkan.
    var dub by remember { mutableStateOf(pilihanDub) }
    var sub by remember { mutableStateOf(pilihanSub) }
    val uk = PanelPotretMenu // ringkas di potret maupun lanskap
    WadahPanel(layarPenuh, onBatal, modifier) { tutup ->
        // Kotak di tengah, tidak penuh: video tetap terlihat di sekelilingnya.
        Column(Modifier.align(Alignment.Center)
            .then(if (layarPenuh) Modifier.widthIn(max = 280.dp).fillMaxWidth(0.5f)
                .heightIn(max = 190.dp).fillMaxHeight(0.7f)
                else Modifier.fillMaxWidth(0.68f).fillMaxHeight(0.8f))
            .clip(RoundedCornerShape(12.dp))
            .background(Color.Black).border(1.dp, AbuGaris, RoundedCornerShape(12.dp))
            .telanKetuk()) {
            Row(Modifier.fillMaxWidth().weight(1f)) {
                Column(Modifier.weight(0.8f).verticalScroll(rememberScrollState())) {
                    Text(androidx.compose.ui.res.stringResource(com.animekit.app.R.string.audio), Modifier.fillMaxWidth()
                        .padding(start = 16.dp, end = 12.dp,
                            top = if (layarPenuh) 12.dp else 6.dp, bottom = 3.dp),
                        color = Putih, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    // Hanya audio yang benar-benar ada yang tampil:
                    // judul dub-saja tidak menampilkan Jepang palsu,
                    // judul sub-saja tidak menampilkan Inggris palsu.
                    if (calon.any { !it.dub })
                        BarisPilihan(androidx.compose.ui.res.stringResource(com.animekit.app.R.string.jepang), !dub, uk, track = true) { dub = false }
                    else if (!dub)
                        BarisPilihan(androidx.compose.ui.res.stringResource(com.animekit.app.R.string.jepang_belum_tersedia), true, uk, track = true) { }
                    if (calon.any { it.dub })
                        BarisPilihan(androidx.compose.ui.res.stringResource(com.animekit.app.R.string.inggris), dub, uk, track = true) { dub = true }
                    else if (dub)
                        BarisPilihan(androidx.compose.ui.res.stringResource(com.animekit.app.R.string.inggris_belum_tersedia), true, uk, track = true) { }
                    if (calon.isEmpty()) Text(androidx.compose.ui.res.stringResource(com.animekit.app.R.string.sumber_belum_siap),
                        Modifier.padding(start = 16.dp, top = 2.dp, bottom = 8.dp),
                        color = AbuPutar, fontSize = 12.sp)
                }
                Box(Modifier.width(1.dp).fillMaxHeight().background(AbuGaris))
                Column(Modifier.weight(1.2f).verticalScroll(rememberScrollState())) {
                    Text(androidx.compose.ui.res.stringResource(com.animekit.app.R.string.subtitel), Modifier.fillMaxWidth()
                        .padding(start = 16.dp, end = 12.dp,
                            top = if (layarPenuh) 12.dp else 6.dp, bottom = 3.dp),
                        color = Putih, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    if (subMenempel)
                        BarisPilihan(androidx.compose.ui.res.stringResource(com.animekit.app.R.string.bahasa_indonesia), true, uk, track = true) { }
                    else {
                        // Otomatis = ikut bahasa aplikasi; tanpa
                        // baris ini pilihan eksplisit dan ikut
                        // bahasa tidak bisa dibedakan penonton.
                        BarisPilihan(androidx.compose.ui.res.stringResource(com.animekit.app.R.string.otomatis), sub == "sistem", uk, track = true) { sub = "sistem" }
                        BarisPilihan(androidx.compose.ui.res.stringResource(com.animekit.app.R.string.mati), sub == "off", uk, track = true) { sub = "off" }
                        if (subAdaId)
                            BarisPilihan(androidx.compose.ui.res.stringResource(com.animekit.app.R.string.bahasa_indonesia), sub == "id", uk, track = true) { sub = "id" }
                        val bahasaAda = calon.flatMap { it.subs }.map { it.lang }
                            .distinct().filter { it != "id" }
                        bahasaAda.forEach { lang ->
                            BarisPilihan(namaBahasaSub(ctx, lang),
                                sub == lang, uk, track = true) { sub = lang }
                        }
                        // Pilihan tersimpan tanpa trek episode ini:
                        // tampil jujur, tidak terhapus diam-diam.
                        if (sub in Subtitel.BAHASA_TERJEMAH && sub !in bahasaAda &&
                            !offline)
                            BarisPilihan(namaBahasaSub(ctx, sub),
                                true, uk, track = true) { }
                        else if (sub != "off" && sub != "id" &&
                            sub != "sistem" && sub !in bahasaAda)
                            BarisPilihan(androidx.compose.ui.res.stringResource(com.animekit.app.R.string.bahasa_belum_tersedia,
                                namaBahasaSub(ctx, sub)),
                                true, uk, track = true) { }
                        if (!subAdaId) Text(androidx.compose.ui.res.stringResource(com.animekit.app.R.string.bahasa_indonesia_belum_episode),
                            Modifier.padding(start = 16.dp, top = 2.dp, bottom = 8.dp),
                            color = AbuPutar, fontSize = 12.sp)
                    }
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(AbuGaris))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically) {
                Text(androidx.compose.ui.res.stringResource(com.animekit.app.R.string.batal), Modifier.clickable { tutup(onBatal) }
                    .padding(horizontal = 20.dp,
                        vertical = if (layarPenuh) 10.dp else 6.dp),
                    color = Color(0xFF8A8A8A), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text(androidx.compose.ui.res.stringResource(com.animekit.app.R.string.terapkan), Modifier.clickable { tutup { onTerapkan(dub, sub) } }
                    .padding(horizontal = 20.dp,
                        vertical = if (layarPenuh) 10.dp else 6.dp),
                    color = Putih, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        }
    }
}

/** Daftar episode: judul di atas, deretan kartu ke samping, tombol tutup di bawah tengah. */
@Composable
private fun PanelEpisode(judul: Judul, episode: Int, layarPenuh: Boolean,
                         onEpisode: (Int) -> Unit, onTutup: () -> Unit,
                         modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val daftar = judul.episodeTampil
    val uk = if (layarPenuh) PanelLanskap else PanelPotret
    val gulir = rememberLazyListState(
        initialFirstVisibleItemIndex = daftar.indexOf(episode).coerceAtLeast(0))
    WadahPanel(layarPenuh, onTutup, modifier) { tutup ->
        Column(Modifier.align(Alignment.Center).fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = uk.padSisi),
                verticalAlignment = Alignment.CenterVertically) {
                Text(judul.judul, Modifier.weight(1f)
                    .then(if (layarPenuh) Modifier.widthIn(max = 346.dp) else Modifier),
                    color = Putih, fontWeight = FontWeight.Bold, fontSize = 16.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                IkonDatar(Icons.Filled.Close, uk.kotakTutup, uk.ikonTutup) { tutup(onTutup) }
            }
            Spacer(Modifier.height(if (layarPenuh) 16.dp else 8.dp))
            LazyRow(state = gulir,
                contentPadding = PaddingValues(horizontal = uk.padSisi),
                horizontalArrangement = Arrangement.spacedBy(
                    if (layarPenuh) 16.dp else 12.dp)) {
                itemsRow(daftar) { ep ->
                    val sedang = ep == episode
                    val bentuk = RoundedCornerShape(12.dp)
                    Column(Modifier.width(uk.lebarKartu)
                        .clickable { if (sedang) tutup(onTutup) else tutup { onEpisode(ep) } }) {
                        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                            .clip(bentuk).background(Color(0xFF1C1C1F))
                            .border(if (sedang) 2.dp else 0.dp,
                                if (sedang) AksenPutar else Color.Transparent, bentuk)) {
                            UbinEpisode(judul, ep,
                                Modifier.matchParentSize(), 24)
                            if (sedang) Box(Modifier.matchParentSize()
                                .background(Color(0x80000000)), Alignment.Center) {
                                Icon(Icons.Filled.PlayArrow, null, tint = Putih,
                                    modifier = Modifier.size(if (layarPenuh) 40.dp else 28.dp))
                            }
                        }
                        Spacer(Modifier.height(if (layarPenuh) 10.dp else 6.dp))
                        Text(labelEpisode(ctx, judul.judul, ep), color = Putih,
                            fontSize = uk.teksKartu, fontWeight = FontWeight.Medium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

// Pola bersama dikompilasi sekali di Sinopsis.kt
// (AK-1230-042543), bukan Regex baru per panggilan.
private fun bersihSinopsisPutar(s: String): String =
    com.animekit.app.data.bersihkanTeksSinopsis(s)

/**
 * Buka pemilih TV bawaan Android. Layar HP dicerminkan, jadi sumber
 * ber-header dan subtitle tetap jalan. Menu ini beda nama tiap merek,
 * karena itu ada cadangan lalu pesan bila tidak tersedia.
 */
private fun bukaCastTv(ctx: android.content.Context) {
    val berhasil = listOf(android.provider.Settings.ACTION_CAST_SETTINGS,
        "android.settings.WIFI_DISPLAY_SETTINGS").any { aksi ->
        runCatching {
            ctx.startActivity(android.content.Intent(aksi).addFlags(
                // Bukan "pengguna pergi": jangan masuk PiP.
                android.content.Intent.FLAG_ACTIVITY_NEW_TASK or
                    android.content.Intent.FLAG_ACTIVITY_NO_USER_ACTION))
        }.isSuccess
    }
    if (!berhasil) android.widget.Toast.makeText(ctx,
        com.animekit.app.R.string.cast_tidak_tersedia,
        android.widget.Toast.LENGTH_LONG).show()
}


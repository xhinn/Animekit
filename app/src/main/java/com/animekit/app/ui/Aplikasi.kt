package com.animekit.app.ui

import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.outlined.Info
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.imageLoader
import coil3.request.ImageRequest
import com.animekit.app.data.Calon
import com.animekit.app.data.Judul
import com.animekit.app.data.Katalog
import com.animekit.app.data.cobaBatal
import com.animekit.app.data.batalBisa
import com.animekit.app.data.Simpanan
import com.animekit.app.data.Sumber
import com.animekit.app.R
import com.animekit.app.data.EntriBaru
import com.animekit.app.data.labelGenre
import com.animekit.app.data.judulDasar
import com.animekit.app.data.kunciPoster
import com.animekit.app.data.tanpaKartuSama
import com.animekit.app.pemutar.CueSub
import com.animekit.app.pemutar.LayarPutar
import com.animekit.app.pemutar.PenambahResolusi
import com.animekit.app.pemutar.PlaylistLangsung
import com.animekit.app.pemutar.Subtitel
import com.animekit.app.pemutar.TransportSegmen
import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.draw.blur
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

// Dikompilasi sekali (AK-1230-042543).
private val polaPisahCue = Regex("""\n?@@@\n?""")

// Ikon Intip: kotak tegak membulat + segitiga putar + garis tegak
// kiri-kanan, tanpa titik (pola final pengguna).
private val IkonIntip: ImageVector = ImageVector.Builder(
    name = "Intip", defaultWidth = 24.dp, defaultHeight = 24.dp,
    viewportWidth = 24f, viewportHeight = 24f).apply {
    path(fill = null, stroke = androidx.compose.ui.graphics.SolidColor(Color.Black),
        strokeLineWidth = 1.7f, strokeLineCap = androidx.compose.ui.graphics.StrokeCap.Round) {
        moveTo(7f, 3.5f); horizontalLineTo(17f)
        curveTo(18.4f, 3.5f, 19.5f, 4.6f, 19.5f, 6f)
        verticalLineTo(18f)
        curveTo(19.5f, 19.4f, 18.4f, 20.5f, 17f, 20.5f)
        horizontalLineTo(7f)
        curveTo(5.6f, 20.5f, 4.5f, 19.4f, 4.5f, 18f)
        verticalLineTo(6f)
        curveTo(4.5f, 4.6f, 5.6f, 3.5f, 7f, 3.5f); close()
    }
    path(fill = androidx.compose.ui.graphics.SolidColor(Color.Black)) {
        moveTo(10f, 8.8f); lineTo(15.6f, 12f); lineTo(10f, 15.2f); close()
    }
    path(fill = null, stroke = androidx.compose.ui.graphics.SolidColor(Color.Black),
        strokeLineWidth = 1.7f, strokeLineCap = androidx.compose.ui.graphics.StrokeCap.Round) {
        moveTo(1.8f, 8f); verticalLineTo(16f)
        moveTo(22.2f, 8f); verticalLineTo(16f)
    }
}.build()

// Ikon garis tipis pola REA Laftel (stroke 1,7, ujung bulat).
private fun ikonGaris(nama: String, gambar: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit): ImageVector =
    ImageVector.Builder(name = nama, defaultWidth = 24.dp, defaultHeight = 24.dp,
        viewportWidth = 24f, viewportHeight = 24f).apply {
        path(fill = null, stroke = androidx.compose.ui.graphics.SolidColor(Color.Black),
            strokeLineWidth = 1.7f, strokeLineCap = androidx.compose.ui.graphics.StrokeCap.Round,
            strokeLineJoin = androidx.compose.ui.graphics.StrokeJoin.Round, pathBuilder = gambar)
    }.build()

private val IkonBeranda = ikonGaris("Beranda") {
    moveTo(3.5f, 11f); lineTo(12f, 3.6f); lineTo(20.5f, 11f)
    verticalLineTo(19f)
    curveTo(20.5f, 19.9f, 19.9f, 20.5f, 19f, 20.5f)
    horizontalLineTo(5f)
    curveTo(4.1f, 20.5f, 3.5f, 19.9f, 3.5f, 19f); close()
    moveTo(9.5f, 20.5f); verticalLineTo(15f)
    curveTo(9.5f, 14.4f, 9.9f, 14f, 10.5f, 14f)
    horizontalLineTo(13.5f)
    curveTo(14.1f, 14f, 14.5f, 14.4f, 14.5f, 15f); verticalLineTo(20.5f)
}

private val IkonCari = ikonGaris("Cari") {
    moveTo(17f, 10.5f)
    arcTo(6.5f, 6.5f, 0f, true, true, 4f, 10.5f)
    arcTo(6.5f, 6.5f, 0f, true, true, 17f, 10.5f); close()
    moveTo(15.3f, 15.3f); lineTo(20.5f, 20.5f)
}

private val IkonPustaka = ikonGaris("Pustaka") {
    moveTo(3.5f, 13f); lineTo(5.9f, 5.8f)
    curveTo(6.2f, 4.9f, 7f, 4.5f, 7.8f, 4.5f)
    horizontalLineTo(16.2f)
    curveTo(17f, 4.5f, 17.8f, 4.9f, 18.1f, 5.8f); lineTo(20.5f, 13f)
    verticalLineTo(18f)
    curveTo(20.5f, 18.9f, 19.9f, 19.5f, 19f, 19.5f)
    horizontalLineTo(5f)
    curveTo(4.1f, 19.5f, 3.5f, 18.9f, 3.5f, 18f); close()
    moveTo(3.5f, 13f); horizontalLineTo(8.6f)
    curveTo(9.1f, 15f, 10.3f, 15.8f, 12f, 15.8f)
    curveTo(13.7f, 15.8f, 14.9f, 15f, 15.4f, 13f)
    horizontalLineTo(20.5f)
}

// Gaya garis yang sama dengan ikon tab lain; aktif hanya berubah warna.
private val IkonAkun = ikonGaris("Akun") {
    moveTo(21f, 12f)
    arcTo(9f, 9f, 0f, true, true, 3f, 12f)
    arcTo(9f, 9f, 0f, true, true, 21f, 12f); close()
    moveTo(15f, 9.5f)
    arcTo(3f, 3f, 0f, true, true, 9f, 9.5f)
    arcTo(3f, 3f, 0f, true, true, 15f, 9.5f); close()
    moveTo(6f, 18.5f)
    curveTo(7.4f, 16.4f, 9.6f, 15.5f, 12f, 15.5f)
    curveTo(14.4f, 15.5f, 16.6f, 16.4f, 18f, 18.5f)
}

private data class TabNav(val labelRes: Int, val ikon: ImageVector, val ikonAktif: ImageVector)
private val TAB = listOf(
    TabNav(com.animekit.app.R.string.nav_beranda, IkonBeranda, IkonBeranda),
    TabNav(com.animekit.app.R.string.nav_cari, IkonCari, IkonCari),
    TabNav(com.animekit.app.R.string.nav_cuplikan, IkonIntip, IkonIntip),
    TabNav(com.animekit.app.R.string.nav_pustaka, IkonPustaka, IkonPustaka),
    TabNav(com.animekit.app.R.string.nav_akun, IkonAkun, IkonAkun),
)


// Halaman di bawah Detail tetap hidup; ini tandanya sedang
// tertutup supaya video dan geser otomatisnya berhenti.
internal val LocalTertutup =
    androidx.compose.runtime.compositionLocalOf { false }

// Pemutar hanya memudar masuk: permukaan video tidak diskalakan.
@Composable
private fun Modifier.masukPemutar(): Modifier {
    val jalan = remember { Animatable(0f) }
    LaunchedEffect(jalan) { jalan.animateTo(1f, tween(DURASI_MASUK)) }
    return graphicsLayer { alpha = jalan.value }
}

@Composable
fun Aplikasi(bukaIdAwal: Int = 0, episodeAwal: Int = 1) {
    val ctx = LocalContext.current
    var katalog by remember { mutableStateOf<List<Judul>?>(null) }
    // Daftar tampil stabil per katalog: filter baru tiap
    // recomposition membuat Beranda/Cari menyusun ulang
    // barisan/indeks padahal katalognya sama. Delta katalog
    // mengganti katalog, daftar ini ikut berganti seketika
    // tanpa restart/pindah tab.
    val daftarTampil = remember(katalog) {
        katalog?.filter { !it.sembunyi } ?: emptyList() }
    var baruMasuk by remember { mutableStateOf(Katalog.baruMasuk) }
    val lingkup = rememberCoroutineScope()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var detail by remember { mutableStateOf<Judul?>(null) }
    var putar by remember { mutableStateOf<Pair<Judul, Int>?>(null) }
    // Item unduhan yang sedang diputar offline; null = streaming.
    var putarLokal by remember {
        mutableStateOf<com.animekit.app.data.ItemUnduhan?>(null) }
    LaunchedEffect(Unit) {
        com.animekit.app.data.PengelolaUnduhan.siapkan(ctx)
    }
    var ulang by remember { mutableIntStateOf(0) }
    var subPustaka by rememberSaveable { mutableIntStateOf(0) }
    val simpan = rememberSaveableStateHolder()
    val halamanAkun = rememberSaveable { mutableStateOf("") }
    fun tutupDetail() { detail = null }
    // Lapisan Detail: judul terakhir ditahan selama animasi keluar.
    // 0 = tembus pandang, 1 = menutup penuh. Ditaruh di sini
    // supaya kembali dari Pemutar tidak mengulang animasi masuk.
    var detailLapis by remember { mutableStateOf<Judul?>(null) }
    val majuDetail = remember { Animatable(0f) }
    androidx.compose.runtime.SideEffect {
        detail?.let { detailLapis = it } }
    val fokusAktif = androidx.compose.ui.platform.LocalFocusManager.current
    LaunchedEffect(detail != null) {
        if (detail != null) {
            fokusAktif.clearFocus()
            majuDetail.animateTo(1f, tween(DURASI_MASUK))
        } else if (detailLapis != null) {
            majuDetail.animateTo(0f, tween(DURASI_KELUAR))
            // Dipanggil selagi Detail masih terpasang, supaya
            // posisinya tidak tersimpan lagi saat dilepas.
            simpan.removeState("detail")
            detailLapis = null
        }
    }
    // Permintaan dari notifikasi dipakai sekali, dan tidak menyela
    // penonton yang sudah pindah ke layar lain.
    var sudahBuka by rememberSaveable { mutableStateOf(false) }
    fun bukaNotifikasi() {
        if (sudahBuka || bukaIdAwal <= 0) return
        val j = katalog?.firstOrNull { it.id == bukaIdAwal && !it.sembunyi } ?: return
        sudahBuka = true
        if (putar == null && putarLokal == null && detail == null && tab == 0) {
            putar = j to episodeAwal
        }
    }
    // Siapkan Cuplikan sejak aplikasi dibuka: daftar, gambar, dan
    // sumber 3 video pertama (gambar saja di jaringan hemat).
    LaunchedEffect(daftarTampil.isNotEmpty()) {
        if (daftarTampil.isEmpty()) return@LaunchedEffect
        val awal = withContext(Dispatchers.Default) { susunCuplikan(ctx, daftarTampil) }
        if (intipTersimpan.isEmpty()) intipTersimpan = awal
        awal.take(3).forEach { j ->
            val url = gambarUnggulan(j.banner.ifBlank { j.poster })
            if (url.isNotBlank()) {
                val kunci = com.animekit.app.data.GambarHD
                    .kunciCache(url, j.gambarVersi, 0, 0)
                ctx.imageLoader.enqueue(ImageRequest.Builder(ctx).data(url)
                    .diskCacheKey(kunci).memoryCacheKey(kunci).size(720, 720).build())
            }
        }
        if (com.animekit.app.data.HematData.kebijakan(ctx).hemat) return@LaunchedEffect
        awal.take(3).forEach { j ->
            com.animekit.app.data.cobaBatal {
                Sumber.calon(j.id, episodeLanjut(ctx, j),
                    cadanganId = j.cadanganId, cadanganRute = j.cadanganRute,
                    bersihTambahan = j.bersihTambahan,
                    tolakPenyedia = j.tolakPenyedia,
                    cadanganEpisode = j.cadanganEpisode,
                    judulTeks = j.judul, donghua = "donghua" in j.baris,
                    dariPraAmbil = true)
            }
        }
    }
    // Sinkron katalog sampai terbukti berhasil: cache lama
    // tampil seketika sebagai penahan, hasil segar mengganti
    // state Beranda/Cari otomatis begitu tiba (tanpa pindah
    // tab/buka ulang). Ronde gagal diulang jeda pendek di
    // latar; tidak ada galat teknis yang ditampilkan.
    var sinkronJalan by remember { mutableStateOf(false) }
    suspend fun sinkronKatalog(paksa: Boolean) {
        // Pemicu awal dan ON_RESUME pertama tiba bersamaan:
        // satu ronde saja yang jalan, sisanya tidak dobel.
        if (sinkronJalan && !paksa) return
        sinkronJalan = true
        try {
            repeat(4) { ronde ->
                val suksesSebelum = Katalog.sinkronSuksesTerakhirMs
                val segar = Katalog.muat(ctx, paksa = paksa && ronde == 0)
                // Gagal pertama belum tentu galat: kerangka tetap tampil
                // selagi dicoba sekali lagi.
                val sukses = Katalog.sinkronSuksesTerakhirMs != suksesSebelum
                if (segar.isNotEmpty() || (katalog == null && (sukses || ronde >= 1)))
                    katalog = segar
                // Detail terbuka ikut segar tanpa pasang ulang:
                // status/jumlah tersedia/episode berikutnya
                // dan daftar episode mengikuti katalog terbaru
                // judul yang sama. Judul hilang dari katalog
                // segar tidak diganti judul lain.
                detail?.let { lama ->
                    segar.firstOrNull { it.id == lama.id }
                        ?.let { detail = it }
                }
                baruMasuk = Katalog.baruMasuk
                com.animekit.app.data.KotakNotif.periksa(ctx, segar)
                bukaNotifikasi()
                if (Katalog.sinkronSuksesTerakhirMs != suksesSebelum) return
                if (ronde < 3) delay(4_000L)
            }
        } finally { sinkronJalan = false }
    }
    LaunchedEffect(ulang) {
        launch { Sumber.hangatkan(ctx) }
        if (katalog == null) Katalog.dariCache(ctx)?.let { katalog = it }
        baruMasuk = Katalog.baruMasuk
        bukaNotifikasi()
        sinkronKatalog(paksa = ulang > 0)
    }
    // Kembali dari latar: sinkron sekarang juga. Throttle 60
    // dtk HANYA bila sinkron terakhir terbukti berhasil sama/
    // baru; cek pertama dan cek sesudah gagal tidak ditahan.
    // Pemutar terbuka tidak diganggu; Detail terbuka
    // diganti objek judul segar id sama di sinkronKatalog.
    DisposableEffect(ctx) {
        val pemilik = ctx as? androidx.activity.ComponentActivity
        val pengamat = androidx.lifecycle.LifecycleEventObserver { _, peristiwa ->
            if (peristiwa == androidx.lifecycle.Lifecycle.Event.ON_RESUME &&
                com.animekit.app.data.bolehCekForeground(
                    Katalog.sinkronSuksesTerakhirMs,
                    System.currentTimeMillis())) {
                lingkup.launch { sinkronKatalog(paksa = false) }
            }
        }
        pemilik?.lifecycle?.addObserver(pengamat)
        onDispose { pemilik?.lifecycle?.removeObserver(pengamat) }
    }
    BackHandler(putar != null || detail != null || tab != 0) {
        when {
            putar != null -> { putar = null; putarLokal = null }
            detail != null -> tutupDetail()
            else -> tab = 0
        }
    }
    // Di Beranda: tekan kembali dua kali dalam 2 detik untuk keluar.
    // Selama menunggu, penangan ini mati sehingga tekan kedua
    // diteruskan ke sistem.
    var siapKeluar by remember { mutableStateOf(false) }
    val pesanKeluar = androidx.compose.ui.res.stringResource(
        com.animekit.app.R.string.tekan_lagi_keluar)
    BackHandler(putar == null && detail == null && tab == 0 && !siapKeluar) {
        siapKeluar = true
        android.widget.Toast.makeText(ctx, pesanKeluar,
            android.widget.Toast.LENGTH_SHORT).show()
    }
    LaunchedEffect(siapKeluar) {
        if (siapKeluar) {
            kotlinx.coroutines.delay(2000)
            siapKeluar = false
        }
    }
    LaunchedEffect(putar, detail, tab) {
        com.animekit.app.data.LaporanGalat.jejak("layar: pemutar=${putar?.let { "id${it.first.id} ep${it.second}" }} " +
            "detail=${detail?.id} tab=$tab")
    }
    // Pengguna baru melihat layar Masuk dulu sebelum Beranda; katalog
    // tetap dimuat di latar. Setelah ditutup tidak tampil lagi.
    var sambutan by rememberSaveable {
        mutableStateOf(!Simpanan.pengaturan(ctx, "sambut_awal", false)) }
    if (sambutan) {
        LayarSambutan(katalog?.filter { !it.sembunyi }) {
            Simpanan.ubahPengaturan(ctx, "sambut_awal", true)
            sambutan = false
        }
        return
    }
    DialogLaporan()
    // Notifikasi bawaan aktif: izin diminta sekali tepat saat
    // Beranda tampil (sesudah sambutan), bukan di layar lain.
    val izinNotifBeranda = androidx.activity.compose
        .rememberLauncherForActivityResult(
            androidx.activity.result.contract.ActivityResultContracts
                .RequestPermission()) { diberikan ->
            if (diberikan) com.animekit.app.CekEpisode.atur(ctx, true)
        }
    LaunchedEffect(tab, putar, detail) {
        if (tab == 0 && putar == null && detail == null &&
            Simpanan.pengaturan(ctx, "notif", true)) {
            com.animekit.app.CekEpisode.atur(ctx, true)
            val diizinkan = ctx.getSystemService(
                android.app.NotificationManager::class.java)
                .areNotificationsEnabled()
            val sudah = Simpanan.pengaturan(ctx, "izin_notif_diminta", false)
            if (com.animekit.app.perluMintaIzinNotif(
                    android.os.Build.VERSION.SDK_INT, diizinkan, sudah, true)) {
                Simpanan.ubahPengaturan(ctx, "izin_notif_diminta", true)
                izinNotifBeranda.launch(
                    android.Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
    // Selain pemutar, semua halaman tegak. Diminta ulang tiap pemutar
    // ditutup dan tiap kembali ke aplikasi.
    val pemilikLayar = ctx as? androidx.activity.ComponentActivity
    DisposableEffect(pemilikLayar, putar == null) {
        fun tegakkan() {
            if (putar == null) pemilikLayar?.requestedOrientation =
                android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
        val pengamat = androidx.lifecycle.LifecycleEventObserver { _, peristiwa ->
            if (peristiwa == androidx.lifecycle.Lifecycle.Event.ON_RESUME) tegakkan()
        }
        tegakkan()
        pemilikLayar?.lifecycle?.addObserver(pengamat)
        onDispose { pemilikLayar?.lifecycle?.removeObserver(pengamat) }
    }
    val daftar = katalog
    // Ikon notifikasi Beranda hanya untuk yang sudah masuk; sesi
    // diamati supaya masuk/keluar langsung terasa.
    var profil by remember {
        mutableStateOf(com.animekit.app.data.MasukGoogle.profil(ctx)) }
    DisposableEffect(Unit) {
        val lepas = com.animekit.app.data.MasukGoogle.amati(ctx) { profil = it }
        onDispose { lepas() }
    }
    // Pembaruan aplikasi: diperiksa saat dibuka, pil kecil
    // tengah atas Beranda saja, tidak mengganggu pemutar.
    var infoPembaruan by remember {
        mutableStateOf<com.animekit.app.data.InfoPembaruan?>(null) }
    var unduhPembaruan by remember { mutableStateOf(false) }
    var gagalPembaruan by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        infoPembaruan = com.animekit.app.data.Pembaruan.periksa(ctx)
    }
    var bukaNotif by rememberSaveable { mutableStateOf(false) }
    var intipPernah by remember { mutableStateOf(false) }
    // Pemutar penuh/kotak notifikasi membongkar tab. Sepulangnya,
    // Cuplikan tidak dibuat ulang diam-diam selagi tab lain tampil.
    androidx.compose.runtime.SideEffect {
        if (tab != 2 && (putar != null || bukaNotif)) intipPernah = false }
    // Menandai pemutar pernah tampil, agar halaman di bawahnya
    // memudar masuk saat pemutar ditutup (bukan saat app dibuka).
    val pernahPutar = remember { booleanArrayOf(false) }
    if (putar != null) pernahPutar[0] = true
    when {
        putar != null -> Box(Modifier.fillMaxSize().background(Hitam)
            .masukPemutar()) {
            LayarPutar(putar!!.first, putar!!.second,
                onKembali = { putar = null; putarLokal = null },
                onEpisode = { ep ->
                    // Panggilan yang telat sesudah pemutar ditutup
                    // diabaikan, bukan crash.
                    putar?.let { kini ->
                        // Episode berikut yang sudah diunduh tetap
                        // offline; yang belum kembali streaming.
                        putarLokal = com.animekit.app.data.PengelolaUnduhan
                            .selesaiEpisode(kini.first.id, ep,
                                Simpanan.bahasaAudio(ctx))
                        putar = kini.first to ep
                    }
                },
                unduhanLokal = putarLokal)
        }
        else -> Box(Modifier.fillMaxSize().background(Hitam)
            .then(if (pernahPutar[0]) Modifier.masukPemutar() else Modifier)) {
            val tertutup = detail != null
            val lapis = detail ?: detailLapis
            // Layar Masuk dari Akun/Pustaka: lapisan di atas tab,
            // bar navigasi tetap di bawahnya (tinggi tidak melompat).
            val diMasuk = (profil == null || tahanMasuk) &&
                ((tab == 4 && halamanAkun.value == "masuk") ||
                    (tab == 3 && masukDiPustaka))
            // Kembali dari layar Masuk: halaman dasar muncul dengan
            // transisi yang sama seperti kembali dari submenu.
            val majuDasar = remember { Animatable(1f) }
            var masukPernahTampil by remember { mutableStateOf(false) }
            LaunchedEffect(diMasuk) {
                if (diMasuk) masukPernahTampil = true
                else if (masukPernahTampil) {
                    masukPernahTampil = false
                    majuDasar.snapTo(0f)
                    majuDasar.animateTo(1f,
                        tween(DURASI_MASUK, delayMillis = DURASI_KELUAR))
                }
            }
            // Halaman dasar: tetap terpasang, tidak digambar selagi
            // tertutup penuh, tidak dibaca pembaca layar.
            Box(Modifier.fillMaxSize()
                .graphicsLayer {
                    alpha = majuDasar.value
                    val skala = SKALA_AWAL + (1f - SKALA_AWAL) * majuDasar.value
                    scaleX = skala
                    scaleY = skala
                }
                .drawWithContent {
                    if (lapis == null || majuDetail.value < 1f) drawContent() }
                .then(if (tertutup || diMasuk) Modifier.clearAndSetSemantics { }
                    else Modifier)) {
                androidx.compose.runtime.CompositionLocalProvider(
                    LocalTertutup provides tertutup) {
                AnimatedContent(bukaNotif && profil != null && tab == 0,
                    transitionSpec = { gantiHalaman() },
                    label = "notifikasi") { diNotif ->
                if (diNotif) {
                    BackHandler(bukaNotif) { bukaNotif = false }
                    Box(Modifier.fillMaxSize()) {
                        LayarKotakNotifikasi(daftar.orEmpty(),
                            onPutar = { j, ep -> putarLokal = null; putar = j to ep })
                    }
                }
                else Scaffold(containerColor = Hitam,
                    bottomBar = {
                        NavigasiBawah(tab) {
                            if (it == 4 && tab == 4) halamanAkun.value = ""
                            // Layar Masuk tidak ikut terbawa ke tab lain.
                            if (it != tab) {
                                masukDiPustaka = false
                                if (halamanAkun.value == "masuk") halamanAkun.value = ""
                            }
                            tab = it } }) { pad ->
                    Box(Modifier.fillMaxSize().padding(bottom = pad.calculateBottomPadding())) {
                        // Cuplikan tetap terpasang sesudah pertama dibuka,
                        // supaya pindah tab tidak membuang pemutar dan
                        // memuat video dari awal. Selagi tab lain tampil
                        // ia digeser ke luar layar dan videonya dijeda.
                        val intipHidup = (intipPernah || tab == 2) &&
                            !daftar.isNullOrEmpty()
                        androidx.compose.runtime.SideEffect {
                            if (tab == 2) intipPernah = true }
                        if (intipHidup) {
                            val tampak = tab == 2
                            Box(Modifier.fillMaxSize()
                                .layout { isi, batas ->
                                    val p = isi.measure(batas)
                                    layout(p.width, p.height) {
                                        p.place(if (tampak) 0 else p.width * 2, 0) }
                                }
                                .then(if (tampak) Modifier
                                    else Modifier.clearAndSetSemantics { })) {
                                androidx.compose.runtime.CompositionLocalProvider(
                                    LocalTertutup provides (tertutup || !tampak)) {
                                    simpan.SaveableStateProvider("tab2") {
                                        LayarIntip(daftarTampil, tampak = tampak,
                                            onDetail = { detail = it },
                                            onPutar = { j, ep ->
                                                putarLokal = null; putar = j to ep })
                                    }
                                }
                            }
                        }
                        // Pindah tab bawah langsung, tanpa transisi.
                        if (!(tab == 2 && intipHidup)) key(tab) { Box(Modifier.fillMaxSize()) {
                        simpan.SaveableStateProvider("tab$tab") { when {
                            daftar == null -> KerangkaBeranda()
                            daftar.isEmpty() && tab < 3 -> LayarGagalMuat(
                                onUlang = { katalog = null; ulang++ })
                            tab == 0 -> LayarBeranda(
                                daftarTampil, baruMasuk, onDetail = { detail = it },
                                onPutar = { j, ep -> putarLokal = null; putar = j to ep },
                                onNotifikasi = if (profil != null) {
                                    { bukaNotif = true } } else null)
                            tab == 1 -> LayarJelajah(daftarTampil, false) { detail = it }
                            tab == 2 -> Unit // ditangani di atas
                            tab == 3 -> LayarDaftarSaya(daftar, subPustaka, { subPustaka = it },
                                onDetail = { detail = it },
                                onPutar = { j, ep -> putarLokal = null; putar = j to ep },
                                onPutarOffline = { j, item ->
                                    putarLokal = item; putar = j to item.episode
                                })
                            else -> LayarAkun(halamanAkun) {
                                // Buang posisi tab lama supaya tab yang diminta terbuka.
                                simpan.removeState("tab3"); subPustaka = it; tab = 3 }
                        } } } }
                    }
                }
                }
                }
            }
            LapisanMasuk(diMasuk) {
                if (tab == 4) halamanAkun.value = ""
                else masukDiPustaka = false
            }
            if (lapis != null) {
                // Dipasang sesudah halaman dasar: menang atas penangan
                // kembali di bawahnya.
                BackHandler(tertutup) { tutupDetail() }
                Box(Modifier.fillMaxSize()
                    .graphicsLayer {
                        alpha = majuDetail.value
                        val skala = SKALA_AWAL + (1f - SKALA_AWAL) * majuDetail.value
                        scaleX = skala
                        scaleY = skala
                    }
                    .background(Hitam)
                    // Sentuhan tidak tembus ke halaman di bawah.
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) awaitPointerEvent() } }) {
                    simpan.SaveableStateProvider("detail") {
                        // key: pindah musim memulai layar Detail baru.
                        AnimatedContent(
                            targetState = lapis,
                            contentKey = { it.id },
                            transitionSpec = { gantiHalaman() },
                            label = "musim"
                        ) { j ->
                            LayarDetail(j,
                                onKembali = { tutupDetail() },
                                onPutar = { ep ->
                                    detail?.let {
                                        putarLokal = null; putar = it to ep }
                                },
                                semua = daftarTampil,
                                onPindah = { detail = it })
                        }
                    }
                }
            }
            if (infoPembaruan != null && tab == 0 && lapis == null &&
                !diMasuk && !bukaNotif) {
                val info = infoPembaruan!!
                Row(
                    Modifier.align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = 64.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color(0xF21C1C1E))
                        .border(1.dp, Color(0xFF3A3A3C),
                            RoundedCornerShape(50))
                        .padding(start = 8.dp, end = 4.dp,
                            top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Image(
                        painterResource(R.drawable.ic_launcher_foreground),
                        contentDescription = null,
                        modifier = Modifier.size(22.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Hitam),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(
                            if (gagalPembaruan) R.string.pembaruan_gagal
                            else if (unduhPembaruan)
                                R.string.mengunduh_pembaruan
                            else R.string.pembaruan_tersedia),
                        color = Putih, fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold, maxLines = 1,
                    )
                    Spacer(Modifier.width(10.dp))
                    Box(
                        Modifier.clip(RoundedCornerShape(50))
                            .background(Putih)
                            .clickable(enabled = !unduhPembaruan) {
                                gagalPembaruan = false
                                unduhPembaruan = true
                                lingkup.launch {
                                    val ok = com.animekit.app.data
                                        .Pembaruan.unduhDanPasang(ctx, info)
                                    unduhPembaruan = false
                                    if (!ok) gagalPembaruan = true
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                    ) {
                        Text(stringResource(R.string.perbarui),
                            color = Hitam, fontSize = 13.sp,
                            fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                    Icon(
                        androidx.compose.material.icons.Icons.Rounded.Close,
                        contentDescription = null, tint = Color(0xFFABABAB),
                        modifier = Modifier.size(28.dp)
                            .clip(CircleShape)
                            .clickable {
                                com.animekit.app.data.Pembaruan.tunda(ctx)
                                infoPembaruan = null
                            }
                            .padding(6.dp),
                    )
                }
            }
        }
    }
}

// Navbar pola REA Laftel: bar 52 dp + inset, latar #121212,
// garis atas 1 dp #323232, ikon 24 dp stroke 1,7, label 10 sp
// regular, jarak ikon-label 0, tanpa titik Intip. Warna tetap
// Animekit: aktif putih, tidak aktif abu.
@Composable
private fun NavigasiBawah(aktif: Int, onPilih: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth().background(Hitam)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF1F1F1F)))
        Row(Modifier.fillMaxWidth().navigationBarsPadding().height(52.dp)) {
            TAB.forEachIndexed { i, t ->
                val dipilih = i == aktif
                val warna = if (dipilih) Kuning else Color(0xFFABABAB)
                Column(Modifier.weight(1f).fillMaxSize().clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null) { onPilih(i) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center) {
                    val labelTab = androidx.compose.ui.res
                        .stringResource(t.labelRes)
                    Icon(if (dipilih) t.ikonAktif else t.ikon, labelTab, tint = warna,
                        modifier = Modifier.size(24.dp))
                    Text(labelTab, color = warna, fontSize = 10.sp,
                        lineHeight = 15.sp, fontWeight = FontWeight.Normal)
                }
            }
        }
    }
}

internal class DataBeranda(
    val unggulan: List<Judul>,
    val lencanaBaru: Map<Int, Int>, val tren: List<Judul>,
    val rilisan: List<Judul>,
    val episodeTerbaru: List<Judul>, val nomorEpisodeTerbaru: Map<Int, Int>,
    val donghua: List<Judul>, val tema: List<Pair<Int, List<Judul>>>,
)

/** Simpanan baris Beranda di HP: waktu ambil, episode, donghua. */
private fun bacaBarisSimpanan(
    berkas: File,
): Pair<Long, Pair<List<Pair<Int, Int>>, List<Int>>> = runCatching {
    val o = JSONObject(berkas.readText())
    val e = o.optJSONArray("episode") ?: JSONArray()
    val episode = List(e.length()) {
        val a = e.getJSONArray(it); a.getInt(0) to a.getInt(1)
    }
    val d = o.optJSONArray("donghua") ?: JSONArray()
    o.optLong("waktu") to (episode to List(d.length()) { d.getInt(it) })
}.getOrDefault(0L to (emptyList<Pair<Int, Int>>() to emptyList<Int>()))

/** Baris Beranda yang datanya tidak ada di katalog: Episode Terbaru
 *  (urutan episode paling baru diperbarui di sumber, sama dengan
 *  yang dipakai katalog otomatis Altare) dan Donghua (animasi
 *  asal Tiongkok menurut AniList, negara asal CN). Katalog sendiri
 *  hanya punya tren/populer/terbaru(=rilisan tahun ini), tanpa
 *  tanggal episode dan tanpa negara asal, jadi dua baris ini
 *  TIDAK boleh dikarang dari genre/skor. Hasilnya hanya daftar id
 *  (+ nomor episode terbaru); kartunya tetap dari katalog, jadi
 *  judul tanpa sumber terbukti tidak pernah tampil. Disimpan di
 *  disk HP 6 jam supaya Beranda tidak memanggil jaringan tiap
 *  dibuka; gagal jaringan = pakai simpanan lama, belum pernah
 *  berhasil = barisnya sembunyi, bukan diisi judul lain. */
private suspend fun ambilBarisBeranda(
    ctx: Context, daftar: List<Judul>,
): Pair<List<Pair<Int, Int>>, List<Int>> = withContext(Dispatchers.IO) {
    val berkas = File(ctx.filesDir, "baris-beranda.json")
    val (waktuLama, lama) = bacaBarisSimpanan(berkas)
    val (episodeLama, donghuaLama) = lama
    // Tiap bagian punya waktu sendiri: yang gagal dicoba lagi,
    // yang berhasil tidak ikut diambil ulang.
    val waktuDonghuaLama = runCatching {
        JSONObject(berkas.readText()).optLong("waktuDonghua") }.getOrDefault(0L)
    fun segar(waktu: Long) =
        System.currentTimeMillis() - waktu < 6 * 60 * 60 * 1000L
    val episodeSegar = episodeLama.isNotEmpty() && segar(waktuLama)
    val donghuaSegar = donghuaLama.isNotEmpty() && segar(waktuDonghuaLama)
    if (episodeSegar && donghuaSegar) {
        return@withContext episodeLama to donghuaLama
    }
    val idKatalog = daftar.filter { !it.sembunyi }.map { it.id }.toSet()
    val http = Katalog.http.newBuilder()
        .callTimeout(15, TimeUnit.SECONDS).build()
    suspend fun ambilTeks(req: Request): String? = cobaBatal {
        http.newCall(req).batalBisa { r ->
            if (r.isSuccessful) r.body?.string() else null
        }
    }.getOrNull()
    val (episodeBaru, donghuaBaru) = coroutineScope {
        val tugasEpisode = async {
            if (episodeSegar) return@async emptyList<Pair<Int, Int>>()
            // Urutan jawaban = episode paling baru diperbarui dulu.
            val teks = ambilTeks(Request.Builder()
                .url("https://anikotoapi.site/recent-anime?page=1&per_page=100")
                .header("User-Agent", "animekit/1.0").build())
                ?: return@async emptyList<Pair<Int, Int>>()
            runCatching {
                val data = JSONObject(teks).optJSONArray("data") ?: JSONArray()
                val hasil = mutableListOf<Pair<Int, Int>>()
                for (i in 0 until data.length()) {
                    val o = data.getJSONObject(i)
                    val id = o.optString("ani_id").toIntOrNull() ?: o.optInt("ani_id")
                    val ep = maxOf(o.optInt("is_sub"), o.optInt("is_dub"))
                    if (id in idKatalog && ep >= 1 && hasil.none { it.first == id }) {
                        hasil += id to ep
                    }
                }
                hasil
            }.getOrDefault(emptyList())
        }
        val tugasDonghua = async {
            if (donghuaSegar) return@async emptyList<Int>()
            // Donghua = negara asal CN di AniList, populer dulu;
            // halaman diambil sampai cukup yang ada di katalog.
            val hasil = mutableListOf<Int>()
            var halaman = 1
            while (hasil.size < 36 && halaman <= 6) {
                val q = "query(\$p:Int){Page(page:\$p,perPage:50){" +
                    "pageInfo{hasNextPage} media(type:ANIME," +
                    "countryOfOrigin:\"CN\",isAdult:false," +
                    "sort:POPULARITY_DESC){id}}}"
                val badan = JSONObject().put("query", q)
                    .put("variables", JSONObject().put("p", halaman)).toString()
                    .toRequestBody("application/json".toMediaType())
                val teks = ambilTeks(Request.Builder()
                    .url("https://graphql.anilist.co").post(badan).build())
                    ?: break
                val page = runCatching {
                    JSONObject(teks).getJSONObject("data").getJSONObject("Page")
                }.getOrNull() ?: break
                val media = page.optJSONArray("media") ?: JSONArray()
                for (i in 0 until media.length()) {
                    val id = media.getJSONObject(i).optInt("id")
                    if (id in idKatalog && id !in hasil) hasil += id
                }
                val lagi = page.optJSONObject("pageInfo")
                    ?.optBoolean("hasNextPage", false) ?: false
                if (!lagi) break
                halaman++
            }
            hasil
        }
        tugasEpisode.await() to tugasDonghua.await()
    }
    val episode = episodeBaru.ifEmpty { episodeLama }
    val donghua = donghuaBaru.ifEmpty { donghuaLama }
    if (episodeBaru.isNotEmpty() || donghuaBaru.isNotEmpty()) runCatching {
        val sekarang = System.currentTimeMillis()
        berkas.writeText(JSONObject()
            .put("waktu", if (episodeBaru.isNotEmpty()) sekarang else waktuLama)
            .put("waktuDonghua",
                if (donghuaBaru.isNotEmpty()) sekarang else waktuDonghuaLama)
            .put("episode", JSONArray(episode.map { JSONArray(listOf(it.first, it.second)) }))
            .put("donghua", JSONArray(donghua)).toString())
    }
    episode to donghua
}

/** Id judul urut episode paling baru diperbarui, untuk urutan Cari.
 *  Sampai 10 halaman @100 dari sumber yang sama dengan Episode
 *  Terbaru; berhenti bila halaman kosong/gagal/tanpa id baru.
 *  Disimpan 30 menit. [onSementara] menerima simpanan lama atau
 *  simpanan Beranda selagi jaringan berjalan / saat gagal. */
internal suspend fun ambilUrutanDiperbarui(
    ctx: Context, onSementara: (List<Int>) -> Unit,
): List<Int> = withContext(Dispatchers.IO) {
    val berkas = File(ctx.filesDir, "urutan-diperbarui.json")
    val (waktu, lama) = runCatching {
        val o = JSONObject(berkas.readText())
        val a = o.getJSONArray("id")
        o.getLong("waktu") to List(a.length()) { a.getInt(it) }
    }.getOrDefault(0L to emptyList<Int>())
    if (lama.isNotEmpty() &&
        System.currentTimeMillis() - waktu < 30 * 60 * 1000L) {
        return@withContext lama
    }
    val cadangan = lama.ifEmpty {
        bacaBarisSimpanan(File(ctx.filesDir, "baris-beranda.json"))
            .second.first.map { it.first }
    }
    onSementara(cadangan)
    val http = Katalog.http.newBuilder()
        .callTimeout(15, TimeUnit.SECONDS).build()
    val hasil = LinkedHashSet<Int>()
    for (halaman in 1..10) {
        val req = Request.Builder()
            .url("https://anikotoapi.site/recent-anime?page=$halaman&per_page=100")
            .header("User-Agent", "animekit/1.0").build()
        val id = cobaBatal {
            http.newCall(req).batalBisa { r ->
                val teks = if (r.isSuccessful) r.body?.string() else null
                val data = teks?.let { JSONObject(it).optJSONArray("data") }
                    ?: JSONArray()
                List(data.length()) { data.getJSONObject(it).optInt("ani_id") }
                    .filter { it > 0 }
            }
        }.getOrNull().orEmpty()
        if (!hasil.addAll(id)) break
    }
    if (hasil.isEmpty()) return@withContext cadangan
    // Sisa simpanan lama tetap di belakang hasil segar.
    val gabung = (hasil + cadangan).distinct().take(2000)
    runCatching {
        berkas.writeText(JSONObject()
            .put("waktu", System.currentTimeMillis())
            .put("id", JSONArray(gabung)).toString())
    }
    gabung
}

/** URL gambar unggulan resolusi tinggi.
 *  Hero potret memotong gambar lanskap: yang menentukan tajam adalah
 *  tinggi piksel sumber, jadi pakai versi original, bukan w1280.
 *  Kitsu "large" adalah potongan ultra-lebar 3360x800 hasil perbesaran:
 *  crop potret hanya mengambil tengahnya (logo raksasa, buram), jadi
 *  pakai "original" 16:9 yang fokusnya utuh. Bila original tidak ada
 *  (404), Gambar otomatis jatuh ke URL katalog lewat parameter cadangan. */
private fun gambarUnggulan(url: String): String =
    com.animekit.app.data.GambarHD.kandidat(url, penuh = true)
        .firstOrNull() ?: url

/** Disusun sekali per katalog (bukan tiap recomposition).
 *  Satu judul satu kartu di seluruh Beranda: tiap bagian mengambil
 *  judulnya lalu menandainya terpakai, urutan ambil sama dengan
 *  urutan tampil. Isi tiap bagian wajib sesuai judul bagiannya:
 *  Trending dari baris "tren" katalog, Rilisan hanya tahun berjalan,
 *  Episode Terbaru urutan episode paling baru diperbarui di sumber,
 *  Donghua hanya animasi asal Tiongkok (CN), tema hanya genre
 *  temanya. Tidak ada Film/Semua Judul di Beranda; film tetap bisa
 *  disaring di Cari. Judul di [lanjutId] tidak diulang. */
internal fun susunBeranda(
    daftar: List<Judul>, lanjutId: Set<Int>,
    episodeIds: List<Pair<Int, Int>>, donghuaIds: List<Int>,
    entriBaru: List<EntriBaru> = emptyList(),
): DataBeranda {
    // Gerbang tampil terakhir: sembunyi=true server tidak masuk
    // barisan Beranda mana pun, termasuk hero/tema/donghua.
    val daftar = daftar.filter { !it.sembunyi }
    val tren = daftar.filter { "tren" in it.baris }
    val populer = daftar.filter { "populer" in it.baris }
    val dipakai = lanjutId.toMutableSet()
    // Satu kartu per waralaba/poster di seluruh Beranda: musim
    // berbeda berposter seri sama (mis. Attack on Titan Final
    // Season dan Part 2) tidak tampil dua kartu berdampingan.
    val dipakaiPoster = HashSet<String>()
    val dipakaiDasar = HashSet<String>()
    // Kunci poster/judul dasar dihitung sekali per judul;
    // ambil() menyaring katalog penuh berkali-kali dan tidak
    // boleh menghitung ulang tiap saringan (ANR AK-1227-035202).
    val posterPerId = HashMap<Int, String>(daftar.size)
    val dasarPerId = HashMap<Int, String>(daftar.size)
    for (j in daftar) {
        posterPerId[j.id] = j.kunciPoster()
        dasarPerId[j.id] = judulDasar(j.judul)
    }
    daftar.filter { it.id in lanjutId }.forEach {
        val p = posterPerId[it.id].orEmpty()
        if (p.isNotEmpty()) dipakaiPoster += p
        dipakaiDasar += dasarPerId[it.id].orEmpty()
    }
    fun ambil(sumber: List<Judul>, maks: Int): List<Judul> {
        val isi = sumber.filter {
            val p = posterPerId[it.id] ?: it.kunciPoster()
            val d = dasarPerId[it.id] ?: judulDasar(it.judul)
            it.id !in dipakai &&
                (p.isEmpty() || p !in dipakaiPoster) &&
                d !in dipakaiDasar
        }.tanpaKartuSama().take(maks)
        isi.forEach {
            dipakai += it.id
            val p = posterPerId[it.id] ?: it.kunciPoster()
            if (p.isNotEmpty()) dipakaiPoster += p
            dipakaiDasar += dasarPerId[it.id] ?: judulDasar(it.judul)
        }
        return isi
    }
    // Unggulan hanya banner resolusi tinggi; poster kecil tidak dipaksa
    // jadi hero buram. Cadangan poster hanya bila tak ada banner sama sekali.
    // Hero hanya judul terbukti bisa ditonton.
    val calonUnggulan = tren.filter { it.bisaDitonton }
        .ifEmpty { populer.filter { it.bisaDitonton } }
        .ifEmpty { daftar.filter { it.bisaDitonton } }
    // Banner katalog yang isinya poster cadangan ("/img/poster/")
    // tidak boleh jadi hero: poster 372px dipaksa selebar layar
    // pasti buram. Hanya banner asli; poster hanya bila tak ada.
    val unggulan = ambil(calonUnggulan.filter { "/img/banner/" in it.banner }
        .ifEmpty { calonUnggulan.filter { it.banner.isNotBlank() } }
        .ifEmpty { calonUnggulan.filter { it.poster.isNotBlank() } }, 10)
    // TIDAK ada rail "Baru Masuk" (pengguna 2026-12-24: "Knp buat
    // barisan baru?"). Entri diff katalog diintegrasikan ke
    // barisan yang sudah ada: judul/episode baru yang belum
    // terpakai barisan di atasnya masuk Episode Terbaru di urutan
    // depan (di bawah), lencana BARU/EP n ikut di barisan mana pun
    // judul itu tampil. Satu judul satu kartu tetap.
    val perIdAwal = daftar.associateBy { it.id }
    val lencanaBaru = entriBaru.filter { e -> e.id in perIdAwal }
        .associate { it.id to it.episodeBaru }
    val barisTren = ambil(tren, 10)
    // Rilisan tahun berjalan dulu, skor tertinggi dulu; bila belum
    // cukup (awal tahun) dilengkapi rilisan tahun sebelumnya.
    val tahunIni = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)
    val rilisan = ambil(
        daftar.filter { it.tahun == tahunIni || it.tahun == tahunIni - 1 }
            .sortedWith(compareByDescending<Judul> { it.tahun }
                .thenByDescending { it.skor }), 12)
    val perId = perIdAwal
    // Episode Terbaru: entri diff katalog (judul baru masuk /
    // episode naik, terbukti dari diff cache) di urutan depan,
    // lalu urutan sumber dipertahankan (paling baru dulu).
    // Hanya format berepisode; film/musik bukan episode.
    // Judul lama yang baru masuk katalog TIDAK masuk Rilisan
    // Terbaru Tahun Ini (saringan tahun di atas tetap murni);
    // tempatnya di sini dengan lencana BARU.
    fun berepisode(j: Judul) =
        j.episode >= 1 && j.format != "MOVIE" && j.format != "MUSIC"
    // Urutan diff memakai metadata resmi server dari katalog
    // segar bila ada (urutanMasuk terbesar / masukPada terbaru
    // dulu); tanpa metadata urutan entri asal dipertahankan.
    val entriUrut = com.animekit.app.data.urutResmiMasuk(
        entriBaru.map { e ->
            val j = perId[e.id]
            if (j == null) e else e.copy(
                urutanMasuk = maxOf(e.urutanMasuk, j.urutanMasuk),
                masukPadaMs = maxOf(e.masukPadaMs, j.masukPadaMs))
        })
    val diffDepan = entriUrut.mapNotNull { perId[it.id] }
        .filter { berepisode(it) }
    val maksEpisode = if (diffDepan.isEmpty()) 12
        else minOf(36, maxOf(12, diffDepan.size + 12))
    val episodeSumber = episodeIds.mapNotNull { perId[it.first] }
        .filter { berepisode(it) }
    // Calon sumber tetap urutan sumber (episode paling baru
    // dulu); urutan masuk katalog hanya untuk entri diff.
    val episodeTerbaru = ambil(
        diffDepan + episodeSumber, maksEpisode)
    // Nomor lencana: episode naik dari diff menang atas nomor
    // sumber; judul baru (episodeBaru=0) lencananya BARU.
    val nomorEpisodeTerbaru = episodeIds.toMap() +
        entriBaru.filter { it.episodeBaru > 0 }
            .associate { it.id to it.episodeBaru }
    // Donghua: daftar CN AniList; penanda "donghua" katalog (bila
    // suatu saat katalog memilikinya) ikut sebagai cadangan.
    val barisDonghua = ambil(
        (donghuaIds.mapNotNull { perId[it] } +
            daftar.filter { "donghua" in it.baris }).distinctBy { it.id }, 12)
    fun genre(vararg g: String) = daftar.filter { j -> j.genre.any { it in g } }
        .sortedByDescending { it.skor }
    val daftarTema = listOf(
        R.string.tema_imajinasi to ambil(genre("Sci-Fi", "Supernatural"), 12),
        R.string.tema_sihir to ambil(
            genre("Fantasy").filter { "Sci-Fi" !in it.genre && "Sports" !in it.genre }, 12),
        // Maraton = episode terbanyak, bukan skor tertinggi.
        R.string.tema_maraton to ambil(daftar.filter { it.episode >= 24 }
            .sortedByDescending { it.episode }, 12),
        R.string.tema_romantis to ambil(genre("Romance"), 12),
        R.string.tema_sekolah to ambil(genre("Slice of Life"), 12),
        R.string.tema_olahraga to ambil(genre("Sports"), 12),
    ).filter { it.second.size >= 4 }
    return DataBeranda(unggulan, lencanaBaru, barisTren,
        rilisan, episodeTerbaru, nomorEpisodeTerbaru, barisDonghua,
        daftarTema)
}

/**
 * Pasangkan rail tema dengan judulnya dari snapshot yang
 * sama. Judul tema yang belum ada (daftar judul lebih pendek
 * dari daftar tema, mis. data async baru tiba) membuat rail
 * itu dilewati, bukan crash indeks 0 (AK-1227-040639).
 */
internal fun pasangTemaBeranda(
    tema: List<Pair<Int, List<Judul>>>, judulTema: List<String>,
): List<Pair<String, List<Judul>>> =
    tema.mapIndexedNotNull { i, (_, isi) ->
        judulTema.getOrNull(i)?.let { it to isi }
    }

// Disimpan di luar layar: Beranda dibongkar saat pindah halaman. Tanpa
// ini baris tambahan dan banner HD kosong sesaat ketika kembali, daftar
// memendek dan posisi gulir loncat ke bagian lain.
private var barisTersimpan: Pair<List<Pair<Int, Int>>, List<Int>> =
    emptyList<Pair<Int, Int>>() to emptyList<Int>()
// Susunan Beranda terakhir: kembali dari tab lain langsung
// lengkap, tidak mulai dari kosong lalu loncat.
private var dataTersimpan: DataBeranda? = null
private var intipTersimpan: List<Judul> = emptyList()

// Acakan tetap selama aplikasi terbuka (posisi tidak loncat),
// berganti saat aplikasi dibuka lagi.
private val benihCuplikan = System.nanoTime()
// Judul yang sudah dilihat pada pembukaan sebelumnya. Dibaca sekali
// per proses supaya urutan tidak berubah selagi dipakai.
private var dilihatLama: Set<Int>? = null

private fun simpananCuplikan(ctx: Context) =
    ctx.getSharedPreferences("cuplikan", Context.MODE_PRIVATE)

private fun bacaDilihat(ctx: Context): List<Int> =
    simpananCuplikan(ctx).getString("dilihat", "").orEmpty()
        .split(",").mapNotNull { it.toIntOrNull() }

private fun tandaiDilihat(ctx: Context, id: Int) {
    val baru = (bacaDilihat(ctx) - id + id).takeLast(200)
    simpananCuplikan(ctx).edit()
        .putString("dilihat", baru.joinToString(",")).apply()
}

private fun susunCuplikan(ctx: Context, daftarMentah: List<Judul>): List<Judul> {
    val dilihat = dilihatLama
        ?: bacaDilihat(ctx).toSet().also { dilihatLama = it }
    val daftar = daftarMentah.filter { !it.sembunyi && it.bisaDitonton }
    // Belum dilihat di depan, masing-masing bagian diacak.
    // Kunci acak per id: katalog yang tersinkron di tengah sesi
    // tidak mengacak ulang judul yang sudah ada.
    fun acak(isi: List<Judul>) = isi
        .sortedBy { kotlin.random.Random(benihCuplikan xor it.id.toLong()).nextLong() }
        .sortedBy { it.id in dilihat }
    val kelompok = listOf("tren", "donghua", "populer")
        .map { baris -> acak(daftar.filter { baris in it.baris }) }
    // Selang-seling Tren, Donghua, Populer.
    val campur = (0 until (kelompok.maxOfOrNull { it.size } ?: 0))
        .flatMap { i -> kelompok.mapNotNull { it.getOrNull(i) } }
        .sortedBy { it.id in dilihat }
    return (campur + acak(daftar))
        .tanpaKartuSama().distinctBy { it.id }.take(24)
}

@Composable
private fun LayarBeranda(daftar: List<Judul>, entriBaru: List<EntriBaru>,
                         onDetail: (Judul) -> Unit,
                         onPutar: (Judul, Int) -> Unit,
                         onNotifikasi: (() -> Unit)? = null) {
    val ctx = LocalContext.current
    val lanjut = remember(Simpanan.versiProgres) { Simpanan.progres(ctx) }
    // Episode Terbaru + Donghua diambil sekali (simpanan 6 jam);
    // Beranda tampil dulu tanpa dua baris itu, lalu barisnya masuk
    // begitu datanya tiba dan tema tersusun ulang tanpa ganda.
    // Sesudah aplikasi ditutup, simpanan HP dibaca langsung (berkas
    // kecil) supaya barisnya sudah ada sejak tampilan pertama.
    var barisTambahan by remember {
        mutableStateOf(barisTersimpan.takeIf { it.first.isNotEmpty() }
            ?: bacaBarisSimpanan(File(ctx.filesDir, "baris-beranda.json")).second)
    }
    LaunchedEffect(daftar) {
        barisTambahan = ambilBarisBeranda(ctx, daftar).also { barisTersimpan = it }
    }
    // Susun Beranda menyaring katalog ±10 ribu judul berkali-kali:
    // wajib di latar, bukan remember{} thread utama (ANR
    // AK-1227-035202, regex replaceAll >4 detik). Data lama
    // tetap tampil selama susunan baru dihitung.
    var data by remember {
        mutableStateOf(dataTersimpan ?: DataBeranda(emptyList(), emptyMap(),
            emptyList(), emptyList(), emptyList(), emptyMap(),
            emptyList(), emptyList()))
    }
    var dataSiap by remember { mutableStateOf(dataTersimpan != null) }
    LaunchedEffect(daftar, barisTambahan, entriBaru) {
        data = withContext(Dispatchers.Default) {
            // Riwayat tontonan tidak mengubah susunan poster: judul
            // di Lanjut Menonton boleh tampil juga di baris lain.
            susunBeranda(daftar, emptySet(),
                barisTambahan.first, barisTambahan.second, entriBaru)
        }
        dataTersimpan = data
        dataSiap = true
    }
    // Judul bagian diselesaikan di konteks composable; lambda
    // LazyColumn bukan composable.
    val tLanjut = stringResource(R.string.lanjut_menonton)
    val tTren = stringResource(R.string.sedang_tren)
    val tRilisan = stringResource(R.string.rilisan_terbaru_tahun_ini)
    val tEpisodeTerbaru = stringResource(R.string.episode_terbaru)
    val tDonghua = stringResource(R.string.donghua)
    val tLencanaBaru = stringResource(R.string.lencana_baru)
    val tPutar = stringResource(R.string.putar)
    val tDetail = stringResource(R.string.detail)
    val tTema = data.tema.map { stringResource(it.first) }
    // Snapshot satu komposisi: lambda LazyColumn bisa jalan
    // sesudah state data berganti (data async tiba), jadi isi
    // lambda wajib membaca snapshot yang sama dengan tTema.
    // Membaca data.tema segar di dalam lambda memasangkan
    // tema baru dengan tTema lama kosong -> tTema[0] crash
    // Index 0 length 0 (AK-1227-040639).
    val dataBeranda = data
    val unggulan = dataBeranda.unggulan
    // Banner Unggulan masuk cache disk HP duluan (10 judul, WebP ringan)
    // supaya putaran hero tidak menunggu jaringan; pra-ambil video
    // ditunda 2 detik supaya tidak merebut bandwidth banner pertama.
    LaunchedEffect(dataSiap) {
        if (!dataSiap) return@LaunchedEffect
        // Pra-ambil poster rail yang akan terlihat (pola REA:
        // tetangga siap sebelum digeser/digulir). Jaringan
        // hemat: lebih sedikit dan lebih kecil, sisanya dimuat
        // Coil saat kartu benar-benar terlihat.
        val kebijakan = com.animekit.app.data.HematData.kebijakan(ctx)
        // Ukuran sama persis dengan hitungan KartuPoster.
        val lebarKartu = (UkuranPoster.lebarRailDp(
            ctx.resources.configuration.screenWidthDp) *
            ctx.resources.displayMetrics.density).toInt()
            .coerceAtLeast(1)
        val tinggiKartu = lebarKartu * UkuranPoster.TINGGI_RAIL /
            UkuranPoster.LEBAR_RAIL
        (data.tren + data.rilisan + data.episodeTerbaru + data.donghua)
            .distinctBy { it.id }.take(kebijakan.maksPraPoster)
            .forEach { j ->
                // Alamat + kunci cache persis permintaan kartu:
                // pra-ambil beda kunci tidak pernah kepakai.
                val url = com.animekit.app.data.GambarHD
                    .kandidatUkuran(j.poster, false, lebarKartu).firstOrNull()
                if (!url.isNullOrBlank()) {
                    val kunci = com.animekit.app.data.GambarHD.kunciCache(
                        url, j.gambarVersi, lebarKartu, tinggiKartu)
                    ctx.imageLoader.enqueue(
                        ImageRequest.Builder(ctx).data(url)
                            .diskCacheKey(kunci).memoryCacheKey(kunci)
                            .size(lebarKartu, tinggiKartu).build())
                }
            }
        unggulan.take(kebijakan.maksPraBanner).forEach { j ->
            val url = urlHeroStabil(j)
            if (url.isNotBlank()) {
                val kunci = com.animekit.app.data.GambarHD
                    .kunciCache(url, j.gambarVersi, 0, 0)
                ctx.imageLoader.enqueue(
                    ImageRequest.Builder(ctx).data(url)
                        .diskCacheKey(kunci).memoryCacheKey(kunci)
                        .size(kebijakan.ukuranPraBanner,
                            kebijakan.ukuranPraBanner).build())
            }
        }
    }
    DisposableEffect(Unit) { onDispose { Sumber.batalPraAntre() } }
    // Pra-ambil tetap: Lanjut teratas + hero, maks 5, di latar.
    // Detail terbuka: antrean dibatalkan, bandwidth untuk Detail.
    val tertutup = LocalTertutup.current
    LaunchedEffect(dataSiap, tertutup) {
        if (tertutup) Sumber.batalPraAntre()
        if (!dataSiap || tertutup) return@LaunchedEffect
        delay(2000)
        val sasaran = mutableListOf<Sumber.PraSiap>()
        fun tambah(j: Judul, ep: Int) {
            if (sasaran.none { it.id == j.id }) sasaran += Sumber.PraSiap(
                j.id, ep, j.cadanganId, j.cadanganRute,
                bersihTambahan = j.bersihTambahan,
                tolakPenyedia = j.tolakPenyedia,
                cadanganEpisode = j.cadanganEpisode, judulTeks = j.judul,
                donghua = "donghua" in j.baris)
        }
        // Jaringan hemat: hanya Lanjut teratas yang disiapkan,
        // unggulan tidak merebut kuota sebelum dipilih penonton.
        val maksPra = com.animekit.app.data.HematData
            .kebijakan(ctx).maksPraVideo
        lanjut.take(2).forEach { p ->
            daftar.firstOrNull { it.id == p.id }?.let { j ->
                com.animekit.app.data.targetLanjut(j, p)
                    ?.let { tambah(j, it.episode) }
            }
        }
        if (maksPra > 2) unggulan.take(3)
            .filter { it.bisaDitonton }
            .forEach { j ->
                val p = lanjut.firstOrNull { it.id == j.id }
                com.animekit.app.data.targetLanjut(j, p)
                    ?.let { tambah(j, it.episode) }
            }
        Sumber.praAmbilAntre(ctx, sasaran.take(maksPra))
    }
    // Susunan pertama belum jadi: kerangka, bukan "Lanjut
    // Menonton" di atas yang lalu terdorong banner.
    if (!dataSiap) { KerangkaBeranda(); return }
    LazyColumn(Modifier.fillMaxSize().background(Hitam),
        contentPadding = PaddingValues(bottom = ruangBawah())) {
        item(key = "hero") { HeroAnimekit(unggulan, lanjut, onDetail, onPutar, onNotifikasi) }
        // Rail hanya target lanjut sah: tamat terakhir dan
        // daftar episode kosong keluar rail (tetap Riwayat).
        val dicari = lanjut.mapTo(HashSet()) { it.id }
        val perIdLanjut = daftar.filter { it.id in dicari }.associateBy { it.id }
        val lanjutTampil = lanjut.mapNotNull { p ->
            val j = perIdLanjut[p.id]
                ?: return@mapNotNull null
            val target = com.animekit.app.data
                .targetLanjut(j, p) ?: return@mapNotNull null
            Triple(p, j, target)
        }
        if (lanjutTampil.isNotEmpty()) {
            item(key = "lanjut-judul") { Spacer(Modifier.height(12.dp)); JudulBagian(tLanjut)
                Spacer(Modifier.height(12.dp)) }
            item(key = "lanjut") {
                LazyRow(contentPadding = PaddingValues(start = 16.dp, end = 32.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(lanjutTampil, key = { it.first.id }) { (p, j, target) ->
                        Column(Modifier.width(UkuranPoster.LEBAR_LANJUT.dp)) {
                            Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                                .clip(RoundedCornerShape(12.dp)).background(KremGelap)
                                .clickable { onPutar(j, target.episode) }) {
                                UbinEpisode(j, target.episode,
                                    Modifier.matchParentSize(), 28)
                                Box(Modifier.align(Alignment.Center).size(40.dp)
                                    .clip(CircleShape).background(Color(0x99000000)),
                                    Alignment.Center) {
                                    Icon(Icons.Filled.PlayArrow, tPutar, tint = Putih,
                                        modifier = Modifier.size(24.dp))
                                }
                                val fraksi = if (target.episode == p.episode &&
                                    p.durasi > 0)
                                    (target.posisi.toFloat() / p.durasi).coerceIn(0f, 1f) else 0f
                                Box(Modifier.align(Alignment.BottomStart)
                                    .padding(start = 8.dp, end = 8.dp, bottom = 8.dp)
                                    .fillMaxWidth().height(4.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color(0x66FFFFFF))) {
                                    Box(Modifier.fillMaxWidth(fraksi).height(4.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(Kuning))
                                }
                            }
                            androidx.compose.runtime.LaunchedEffect(j.id) {
                                com.animekit.app.data.SinopsisPrefetch.antre(j)
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(verticalAlignment = Alignment.Top) {
                                Column(Modifier.weight(1f)
                                    .clickable { onPutar(j, target.episode) }) {
                                    Text(j.judul, color = Putih, fontSize = 13.sp,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(labelEpisode(ctx, j.judul, target.episode), color = Putih,
                                        fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                }
                                Icon(Icons.Outlined.Info, tDetail, tint = Putih,
                                    modifier = Modifier.size(48.dp)
                                        .clickable { onDetail(j) }.padding(12.dp))
                            }
                        }
                    }
                }
            }
        }
        fun baris(judul: String, isi: List<Judul>, peringkat: Boolean = false,
                  lencana: String? = null,
                  lebar: Int = UkuranPoster.LEBAR_RAIL,
                  lencanaPer: ((Judul) -> String?)? = null) {
            if (isi.isEmpty()) return
            item(key = "judul:$judul") { Spacer(Modifier.height(32.dp)); JudulBagian(judul) // bawah rail REA 32,5
                Spacer(Modifier.height(12.dp)) }
            item(key = "baris:$judul") {
                // Katalog segar mengubah urutan: tahan posisi baris,
                // jangan ikut kartu lama yang pindah (poster mental).
                val keadaan = rememberLazyListState()
                remember(isi) {
                    Snapshot.withoutReadObservation {
                        if (!keadaan.isScrollInProgress)
                            keadaan.requestScrollToItem(
                                keadaan.firstVisibleItemIndex,
                                keadaan.firstVisibleItemScrollOffset)
                    }
                    isi
                }
                LazyRow(state = keadaan,
                    contentPadding = PaddingValues(start = 16.dp, end = 32.dp),
                    horizontalArrangement = Arrangement.spacedBy(
                        if (peringkat) 16.dp else 8.dp)) {
                    itemsIndexed(isi, key = { _, j -> j.id }) { i, j ->
                        KartuPoster(j, peringkat = if (peringkat) i + 1 else 0,
                            lebar = lebar,
                            lencana = lencanaPer?.invoke(j) ?: lencana) { onDetail(j) }
                    }
                }
            }
        }
        // Lencana diff di barisan mana pun judul itu tampil:
        // EP n bila episodenya naik, BARU bila judul baru masuk.
        fun lencanaDiff(j: Judul): String? {
            val ep = dataBeranda.lencanaBaru[j.id] ?: return null
            return if (ep > 0) ctx.getString(R.string.ep_nomor, ep)
                else tLencanaBaru
        }
        baris(tTren, dataBeranda.tren, peringkat = true)
        baris(tRilisan, dataBeranda.rilisan,
            lencanaPer = { j -> lencanaDiff(j) ?: tLencanaBaru.takeIf {
                j.tahun == java.util.Calendar.getInstance()
                    .get(java.util.Calendar.YEAR) } })
        baris(tEpisodeTerbaru, dataBeranda.episodeTerbaru,
            lencanaPer = { j -> dataBeranda.nomorEpisodeTerbaru[j.id]
                ?.let { ctx.getString(R.string.ep_nomor, it) }
                ?: lencanaDiff(j) })
        baris(tDonghua, dataBeranda.donghua,
            lencanaPer = { lencanaDiff(it) })
        pasangTemaBeranda(dataBeranda.tema, tTema).forEach { (judul, isi) ->
            baris(judul, isi, lencanaPer = { lencanaDiff(it) }) }
    }
}

/**
 * URL hero stabil: poster original katalog sejak awal.
 * Hero potret 530dp memang berakhir di poster untuk banner
 * ultra-lebar; memutuskannya sebelum muat menghapus kedip
 * ganti gambar di awal masuk. Banner hanya bila poster kosong.
 */
internal fun urlHeroStabil(j: Judul): String =
    gambarUnggulan(j.poster.ifBlank { j.banner })

/**
 * URL header Detail stabil: keputusan sama hero. Zona 360dp
 * hampir kotak; banner layak (fanart 1280+) menang poster
 * 550 px yang dibesarkan 1,96x, banner ultra-lebar AniList/
 * Kitsu tetap kalah poster sejak awal tanpa kedip ganti.
 */
internal fun urlDetailStabil(j: Judul): String =
    gambarUnggulan(
        com.animekit.app.data.GambarHD.pilihHeader(j.poster, j.banner))

/** Geser otomatis hanya sesudah gambar halaman aktif termuat. */
internal fun bolehGeserOtomatisHero(
    jumlah: Int, ditarik: Boolean, gambarTermuat: Boolean,
): Boolean = jumlah >= 2 && !ditarik && gambarTermuat

// Akhir kalimat: . ! ? (boleh diikuti tanda kutip), kecuali
// singkatan umum dan inisial seperti "Dr." atau "D.".
private val polaAkhirKalimat =
    Regex("(?<!\\b(?:Mr|Mrs|Ms|Dr|St|Jr|[A-Z]))[.!?][\"”']?(?=\\s)")

/** Kalimat pertama sinopsis, utuh beserta tanda bacanya. */
internal fun kalimatPertama(teks: String): String {
    val bersih = teks.trim()
    val akhir = polaAkhirKalimat.find(bersih) ?: return bersih
    return bersih.substring(0, akhir.range.last + 1)
}

@Composable
private fun HeroAnimekit(unggulan: List<Judul>,
                         lanjut: List<com.animekit.app.data.Progres>,
                         onDetail: (Judul) -> Unit,
                         onPutar: (Judul, Int) -> Unit,
                         onNotifikasi: (() -> Unit)?) {
    val konteksNotif = LocalContext.current
    fun belumDibaca() =
        com.animekit.app.data.KotakNotif.daftar(konteksNotif).any { !it.dilihat }
    var adaBaru by remember { mutableStateOf(belumDibaca()) }
    DisposableEffect(Unit) {
        val lepas = com.animekit.app.data.KotakNotif.amati(konteksNotif) {
            adaBaru = belumDibaca() }
        adaBaru = belumDibaca()
        onDispose { lepas() }
    }
    if (unggulan.isEmpty()) return
    val status = rememberPagerState(pageCount = { unggulan.size })
    val ditarik by status.interactionSource.collectIsDraggedAsState()
    val tertutup = LocalTertutup.current
    // Halaman yang gambarnya benar sudah termuat; timer geser
    // otomatis hanya jalan sesudah itu (bukan sejak komposisi).
    var termuat by remember { mutableStateOf(emptySet<Int>()) }
    val idAktif = unggulan[status.settledPage
        .coerceIn(0, unggulan.lastIndex)].id
    LaunchedEffect(status.settledPage, ditarik, unggulan.map { it.id },
        idAktif in termuat, tertutup) {
        if (tertutup) return@LaunchedEffect
        if (!bolehGeserOtomatisHero(unggulan.size, ditarik,
                idAktif in termuat)) return@LaunchedEffect
        delay(7000)
        status.animateScrollToPage((status.settledPage + 1) % unggulan.size,
            animationSpec = tween(500))
    }
    // Gambar gagal termuat tidak mengunci hero selamanya:
    // sesudah batas wajar halaman tetap bergeser dengan slide.
    LaunchedEffect(status.settledPage, ditarik, unggulan.map { it.id },
        tertutup) {
        if (unggulan.size < 2 || ditarik || tertutup) return@LaunchedEffect
        delay(15000)
        if (idAktif !in termuat)
            status.animateScrollToPage(
                (status.settledPage + 1) % unggulan.size,
                animationSpec = tween(500))
    }
    // Tinggi hero REA 530; crop potret fokus tengah tetap utuh.
    Box(Modifier.fillMaxWidth().height(530.dp).background(Hitam)) {
        HorizontalPager(status, Modifier.fillMaxSize(),
            beyondViewportPageCount = 1,
            key = { unggulan.getOrNull(it)?.id ?: -1 - it }) { i ->
            // Daftar bisa menyusut saat pager masih meminta
            // halaman lama: halaman di luar daftar dikosongkan.
            val j = unggulan.getOrNull(i) ?: return@HorizontalPager
            // URL hero diputuskan sekali dari katalog sebelum
            // muat dan tidak pernah diganti sesudah tampil:
            // jalur lama mengganti banner katalog -> banner HD
            // async -> poster sesudah rasio terbaca, sehingga
            // unggulan pertama berkedip/berganti tanpa slide.
            androidx.compose.runtime.LaunchedEffect(j.id) {
                com.animekit.app.data.SinopsisPrefetch.antre(j)
            }
            val urlHero = urlHeroStabil(j)
            Box(Modifier.fillMaxSize().clickable { onDetail(j) }) {
                Gambar(urlHero, j.judul, Modifier.matchParentSize(),
                    contentScale = ContentScale.Crop,
                    cadangan = j.posterCadangan.ifBlank {
                        j.bannerCadangan.ifBlank { j.banner } },
                    idJudul = j.id, gambarVersi = j.gambarVersi,
                    warnaPlaceholder = j.warna, jenisBanner = false,
                    onUkuran = { _, _ ->
                        if (j.id !in termuat) termuat = termuat + j.id
                    })
                Box(Modifier.matchParentSize().background(Brush.verticalGradient(
                    0f to Color(0x99000000), 0.2f to Color.Transparent,
                    0.45f to Color.Transparent,
                    0.78f to Color(0xCC0A0A0A), 1f to Hitam)))
            }
        }
        TulisanLogo(26.sp,
            Modifier.align(Alignment.TopStart).statusBarsPadding()
                .padding(start = 16.dp, top = 14.dp))
        // Pojok kanan atas, sejajar logo. Area sentuh 48 dp; ujung
        // ikon berjarak 16 dp dari tepi, sama dengan logo di kiri.
        if (onNotifikasi != null) Box(
            Modifier.align(Alignment.TopEnd).statusBarsPadding()
                .padding(end = 4.dp, top = 6.dp).size(48.dp)
                .clip(CircleShape).clickable { onNotifikasi() },
            Alignment.Center) {
            Icon(Icons.Rounded.NotificationsNone,
                stringResource(R.string.notifikasi), tint = Putih,
                modifier = Modifier.size(24.dp))
            // Titik biru langit di kanan atas lonceng bila ada yang belum dibaca.
            if (adaBaru) Box(Modifier.align(Alignment.TopEnd)
                .padding(top = 11.dp, end = 11.dp).size(10.dp)
                .clip(CircleShape).background(BiruLangit)
                .border(1.5.dp, Hitam, CircleShape))
        }
        val sekarang = unggulan[status.currentPage.coerceIn(0, unggulan.lastIndex)]
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
            .padding(start = 24.dp, end = 24.dp, top = 22.dp, bottom = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Text(sekarang.judul, color = Putih, textAlign = TextAlign.Center,
                fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 30.sp,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            // Satu baris pendek di bawah judul, seperti tagline di Laftel.
            LaunchedEffect(sekarang.id) {
                com.animekit.app.data.SinopsisPrefetch.antre(sekarang)
            }
            // remember: sinopsisEnglish menyaring teks; tanpa
            // ini tiap recomposisi hero mengulang saringan di
            // main thread (AK-1230-042543).
            val siapHero = com.animekit.app.data
                .SinopsisPrefetch.siap[sekarang.id]
            val kutip = remember(sekarang.id,
                sekarang.sinopsisDasar, sekarang.bahasaDasar,
                siapHero) {
                (com.animekit.app.data.sinopsisEnglish(sekarang)
                    ?: siapHero ?: "")
                    .let(::kalimatPertama) }
            if (kutip.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(kutip, color = Color(0xFFE2E2E2), textAlign = TextAlign.Center,
                    fontSize = 13.sp, lineHeight = 19.5.sp, maxLines = 2,
                    overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(16.dp))
            val prog = lanjut.firstOrNull { it.id == sekarang.id }
            val targetHero = com.animekit.app.data
                .targetLanjut(sekarang, prog)
            Row(Modifier.width(116.dp).height(36.dp).clip(CircleShape) // tombol hero REA 116x40
                .background(Putih).clickable {
                    if (targetHero != null)
                        onPutar(sekarang, targetHero.episode)
                    else onDetail(sekarang) },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.PlayArrow, null, tint = Hitam,
                    modifier = Modifier.size(18.dp))
                Text(" " + stringResource(R.string.putar), color = Hitam, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                repeat(unggulan.size) { i ->
                    Box(Modifier.size(6.dp) // titik hero REA 6x6 jarak 5
                        .clip(CircleShape)
                        .background(if (i == status.currentPage) Kuning
                            else Color(0x66FFFFFF)))
                }
            }
        }
    }
}

/** Server/jaringan gagal dan belum ada cache katalog. */
@Composable
private fun LayarGagalMuat(onUlang: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center) {
        Icon(Icons.Outlined.CloudOff, null, tint = Color(0xFFABABAB),
            modifier = Modifier.size(24.dp))
        Spacer(Modifier.height(12.dp))
        Text(stringResource(R.string.katalog_gagal_judul), color = Putih,
            fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 21.sp,
            textAlign = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        Text(stringResource(R.string.katalog_gagal),
            color = Color(0xFFABABAB), fontSize = 12.sp, lineHeight = 18.sp,
            textAlign = TextAlign.Center)
        Spacer(Modifier.height(16.dp))
        Box(Modifier.height(36.dp).clip(CircleShape)
            .background(Putih).clickable { onUlang() }
            .padding(horizontal = 16.dp), Alignment.Center) {
            Text(stringResource(R.string.coba_lagi), color = Hitam,
                fontWeight = FontWeight.Bold, fontSize = 12.sp)
        }
    }
}

private fun episodeLanjut(ctx: Context, j: Judul): Int =
    com.animekit.app.data.targetLanjut(
        j, Simpanan.progresJudul(ctx, j.id))?.episode
        ?: j.episodeLayak(
            Simpanan.progresJudul(ctx, j.id)?.episode
                ?: j.episodePertama)

// Cuplikan ukuran REA Laftel 1.30.0 (bedah-laftel/cuplikan-CATATAN.md):
// latar poster buram 10, judul 20 di atas video kotak 1:1 di tengah,
// area bawah maks 432 gradasi hitam, lencana 10, sinopsis 11,
// Daftar Saya 24/10, Tonton Sekarang 40, poster kecil 40x40.
// Warna aktif tetap kuning Animekit, tanpa titik navbar.
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LayarIntip(daftarMentah: List<Judul>, tampak: Boolean,
                       onDetail: (Judul) -> Unit,
                       onPutar: (Judul, Int) -> Unit) {
    val ctx = LocalContext.current
    // Saringan katalog penuh + dedupe di latar, bukan thread
    // utama (kelas ANR yang sama AK-1227-035202).
    // Mulai dari susunan terakhir: daftar kosong sesaat setelah
    // kembali dari Detail membuat pager lompat ke poster pertama.
    var isi by remember { mutableStateOf(intipTersimpan) }
    LaunchedEffect(daftarMentah) {
        isi = withContext(Dispatchers.Default) {
            susunCuplikan(ctx, daftarMentah)
        }
        intipTersimpan = isi
    }
    var favoritSet by remember { mutableStateOf(Simpanan.favorit(ctx)) }
    // Halaman ini tidak disusun ulang sepulang dari Detail: baca
    // lagi Daftar Saya di sana, dan hentikan video selagi tertutup.
    val tertutup = LocalTertutup.current
    LaunchedEffect(tertutup) {
        if (!tertutup) favoritSet = Simpanan.favorit(ctx) }
    // Snapshot satu komposisi untuk pager: isi async bisa
    // berganti di tengah jalan, halaman pager dan jumlah
    // halaman wajib dari daftar yang sama.
    val isiTampil = isi
    val status = rememberPagerState(pageCount = { isiTampil.size })
    // Jendela pra-ambil 7 pola REA: sebelum, aktif, 5 sesudah;
    // poster+banner masuk cache sebelum digeser.
    LaunchedEffect(status.currentPage, isi) {
        val i = status.currentPage
        // Data 7 judul pola REA: i-1/i/i+1 halaman terpasang,
        // i+2..i+5 datanya disiapkan duluan (calon+sub masuk
        // cache Sumber) sesudah halaman aktif jalan, supaya
        // geser cepat tidak menunggu sub dari nol tiap judul.
        launch {
            delay(4_000)
            for (n in (i + 2)..(i + 5)) {
                val j = isi.getOrNull(n) ?: continue
                runCatching {
                    Sumber.calon(j.id, episodeLanjut(ctx, j),
                        cadanganId = j.cadanganId,
                        cadanganRute = j.cadanganRute,
                        bersihTambahan = j.bersihTambahan,
                        tolakPenyedia = j.tolakPenyedia,
                        cadanganEpisode = j.cadanganEpisode,
                        judulTeks = j.judul,
                        donghua = "donghua" in j.baris,
                        dariPraAmbil = true)
                }
            }
        }
        ((i - 1)..(i + 5)).forEach { n ->
            isi.getOrNull(n)?.let { j ->
                // Alamat + kunci persis latar dan poster kecil
                // Cuplikan yang benar-benar ditampilkan.
                listOf(
                    com.animekit.app.data.GambarHD
                        .kandidat(j.poster, penuh = false).firstOrNull(),
                    gambarUnggulan(j.banner.ifBlank { j.poster }))
                    .filterNotNull().filter { it.isNotBlank() }
                    .distinct().forEach { url ->
                        val kunci = com.animekit.app.data.GambarHD
                            .kunciCache(url, j.gambarVersi, 0, 0)
                        ctx.imageLoader.enqueue(
                            ImageRequest.Builder(ctx).data(url)
                                .diskCacheKey(kunci).memoryCacheKey(kunci)
                                .size(720, 720).build())
                    }
            }
        }
    }
    // Geser REA: pindah bila >25% tinggi halaman, maks 1 judul,
    // pegas redaman 30 kekakuan 250 massa 1. Di Compose redaman
    // dinyatakan rasio: 30 / (2 x akar(250 x 1)) = 0,949.
    VerticalPager(status, Modifier.fillMaxSize().background(Hitam),
        // Tab lain tampil: cukup simpan pemutar halaman aktif.
        beyondViewportPageCount = if (tampak) 1 else 0,
        key = { isiTampil.getOrNull(it)?.id ?: (-it - 1) },
        flingBehavior = PagerDefaults.flingBehavior(
            state = status,
            pagerSnapDistance = PagerSnapDistance.atMost(1),
            snapAnimationSpec = spring(dampingRatio = 0.949f, stiffness = 250f),
            snapPositionalThreshold = 0.25f)) { i ->
        val j = isiTampil.getOrNull(i) ?: return@VerticalPager
        val aktif = status.currentPage == i && !tertutup
        val siap = kotlin.math.abs(status.currentPage - i) <= 1
        var sinopsisTerbuka by remember(j.id) { mutableStateOf(false) }
        val warnaTonton by animateColorAsState(
            if (sinopsisTerbuka) Putih else Color(0x59FFFFFF),
            animationSpec = tween(300), label = "tonton")
        val warnaTulisanTonton by animateColorAsState(
            if (sinopsisTerbuka) Color(0xFF000000) else Putih,
            animationSpec = tween(300), label = "tulisanTonton")
        BoxWithConstraints(Modifier.fillMaxSize()) {
            // Latar: poster layar penuh diburamkan 10 (REA).
            Gambar(gambarUnggulan(j.banner.ifBlank { j.poster }), j.judul,
                Modifier.matchParentSize().blur(10.dp),
                contentScale = ContentScale.Crop,
                cadangan = j.poster)
            // Video kotak 100% lebar, tepat di tengah tegak.
            Box(Modifier.align(Alignment.Center).fillMaxWidth()) {
                // Episode berganti = video, sumber, dan sub dibuat ulang.
                val epCuplikan = remember(j.id, Simpanan.versiProgres) {
                    episodeLanjut(ctx, j) }
                key(j.id, epCuplikan) {
                    VideoIntip(j, aktif, siap) { onPutar(j, epCuplikan) }
                }
                LaunchedEffect(aktif, j.id) {
                    if (aktif) { delay(2_000); tandaiDilihat(ctx, j.id) }
                }
            }
            // Judul 20 tebal rata tengah, margin 24, wadah min 60,
            // dasar judul 16 di atas tepi atas video:
            // geser = -(lebar/2 + 30 + 16) dari tengah.
            Box(Modifier.align(Alignment.Center)
                .offset(y = -(maxWidth / 2 + 46.dp))
                .fillMaxWidth().padding(horizontal = 24.dp)
                .heightIn(min = 60.dp),
                contentAlignment = Alignment.BottomCenter) {
                Text(j.judul, color = Putih, textAlign = TextAlign.Center,
                    fontWeight = FontWeight.Bold, fontSize = 20.sp,
                    lineHeight = 30.sp, maxLines = 2,
                    overflow = TextOverflow.Ellipsis)
            }
            // Area bawah maks 432, gradasi hitam tembus pandang
            // ke hitam pekat, margin 16/16, jarak baris 12.
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .heightIn(max = 432.dp)
                .background(Brush.verticalGradient(
                    0f to Color.Transparent, 1f to Color.Black))
                .animateContentSize(animationSpec = tween(300))
                .padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (j.skor > 0) LencanaCuplikan(
                                "%.1f".format(j.skor), bintang = true)
                            j.genre.take(2).forEach { g ->
                                LencanaCuplikan(labelGenre(ctx, g))
                            }
                            Text(stringResource(R.string.ep_nomor, episodeLanjut(ctx, j)), color = Putih,
                                fontSize = 10.sp, lineHeight = 15.sp)
                        }
                        LaunchedEffect(j.id) {
                            com.animekit.app.data.SinopsisPrefetch.antre(j)
                        }
                        val siapCuplikan = com.animekit.app.data
                            .SinopsisPrefetch.siap[j.id]
                        val sinopsis = remember(j.id,
                            j.sinopsisDasar, j.bahasaDasar,
                            siapCuplikan) {
                            com.animekit.app.data
                                .bersihkanTeksSinopsis(
                                    com.animekit.app.data
                                        .sinopsisEnglish(j)
                                        ?: siapCuplikan ?: "") }
                        if (sinopsis.isNotBlank()) {
                            Text(sinopsis, color = Color(0xFFABABAB),
                                fontSize = 11.sp, lineHeight = 16.5.sp,
                                maxLines = if (sinopsisTerbuka) 17 else 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .heightIn(max = if (sinopsisTerbuka) 293.dp else 33.dp)
                                    .animateContentSize(animationSpec = tween(250))
                                    .clickable(
                                        interactionSource = remember {
                                            MutableInteractionSource() },
                                        indication = null) {
                                        sinopsisTerbuka = !sinopsisTerbuka
                                    }) // tekan REA redup 0,4 lewat warna teks di bawah
                        }
                    }
                    // Daftar Saya: ikon 24, label 10, wadah min 40.
                    val disimpan = j.id in favoritSet
                    Column(Modifier.widthIn(min = 40.dp).clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null) {
                        Simpanan.ubahFavorit(ctx, j.id)
                        favoritSet = Simpanan.favorit(ctx)
                    }, horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(if (disimpan) Icons.Rounded.Check else Icons.Rounded.Add,
                            stringResource(R.string.daftar_saya), tint = Putih,
                            modifier = Modifier.size(24.dp))
                        Text(stringResource(R.string.daftar_saya), color = Putih, fontSize = 10.sp,
                            lineHeight = 15.sp)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    // Tonton Sekarang: tinggi 40, sudut 4, ikon 18,
                    // huruf 14 tebal, jarak 4, bantalan mendatar 12.
                    Row(Modifier.weight(1f).height(36.dp)
                        .clip(CircleShape)
                        .background(warnaTonton)
                        .clickable { onPutar(j, episodeLanjut(ctx, j)) }
                        .padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.PlayArrow, null,
                            tint = warnaTulisanTonton,
                            modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.tonton_sekarang), color = warnaTulisanTonton,
                            fontWeight = FontWeight.Bold, fontSize = 12.sp,
                            lineHeight = 18.sp, maxLines = 1)
                    }
                    // Poster kecil 40x40 sudut 4 garis 1, ketuk detail.
                    Gambar(j.poster, j.judul,
                        Modifier.size(36.dp).clip(CircleShape)
                            .border(1.dp, Color(0x66FFFFFF), CircleShape)
                            .clickable { onDetail(j) },
                        contentScale = ContentScale.Crop, cadangan = j.banner)
                }
            }
        }
    }
}

/** Lencana Cuplikan REA: bantalan 1/4, sudut 4, putih 30%,
 *  bintang 12, huruf 10. */
@Composable
private fun LencanaCuplikan(teks: String, bintang: Boolean = false) {
    Row(Modifier.clip(CircleShape)
        .background(Color(0x4DFFFFFF))
        .padding(horizontal = 4.dp, vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (bintang) {
            Icon(Icons.Filled.Star, null, tint = Putih,
                modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(2.dp))
        }
        Text(teks, color = Putih, fontSize = 10.sp, lineHeight = 15.sp,
            maxLines = 1)
    }
}


/**
 * Video Cuplikan kotak 1:1 di tengah, ukuran REA Laftel:
 * bersuara, sub Indonesia 14 jarak bawah 16, poster sampai
 * bingkai siap, ketuk sekali jeda/putar (tombol 56 sudut 28
 * ikon 29,65), ketuk dua kali membuka pemutar penuh.
 * Halaman aktif + tetangga disiapkan duluan, hanya aktif jalan.
 * Pratinjau maks 480p/1,6 Mbps, klip 90-150 detik berulang.
 * Gagal = poster tetap tampil, tanpa layar hitam.
 */
@Composable
private fun VideoIntip(j: Judul, aktif: Boolean, siap: Boolean, onKetuk: () -> Unit) {
    val ctx = LocalContext.current
    var calon by remember(j.id) { mutableStateOf<Calon?>(null) }
    var semuaCalon by remember(j.id) { mutableStateOf<List<Calon>>(emptyList()) }
    // Sub mengikuti bahasa aplikasi; sub "Mati" di pemutar tidak
    // mematikan teks cuplikan.
    val bahasaCuplikan = Simpanan.bahasaSub(ctx).let {
        if (it == "off") Simpanan.bahasaAplikasi(ctx).substringBefore('-')
        else it
    }

    // Sumber video berganti = sub dicari ulang.
    var cues by remember(j.id, bahasaCuplikan, calon?.url) { mutableStateOf<List<CueSub>>(emptyList()) }
    var mulaiKlip by remember(j.id) { mutableStateOf(90_000L) }
    var posisi by remember(j.id) { mutableStateOf(0L) }
    var bingkai by remember(j.id) { mutableStateOf(false) }
    var jedaManual by remember(j.id) { mutableStateOf(false) }
    var tampilTombol by remember(j.id) { mutableStateOf(0) }
    var gagal by remember(j.id) { mutableStateOf(false) }
    var ditolak by remember(j.id) { mutableStateOf(setOf<String>()) }
    // Daftar sumber penuh sudah diterima; ulang = ketuk saat gagal.
    var lengkap by remember(j.id) { mutableStateOf(false) }
    var ulang by remember(j.id) { mutableStateOf(0) }

    // Calon bersih+selaras pertama yang belum terbukti gagal.
    fun pilih(daftar: List<Calon>): Calon? {
        val sisa = daftar.filter { it.url !in ditolak }
        return sisa.firstOrNull { it.bersih && it.selaras && !it.dub }
            ?: sisa.firstOrNull { it.bersih && it.selaras }
    }
    // Calon sekarang macet atau galat: pindah ke calon berikutnya.
    fun gantiCalon() {
        val c = calon ?: return
        ditolak = ditolak + c.url
        val lain = pilih(semuaCalon)
        if (lain == null) { gagal = true; return }
        bingkai = false
        calon = lain
    }

    val player = remember(j.id) {
        val pemilih = DefaultTrackSelector(ctx).apply {
            parameters = buildUponParameters()
                .setMaxVideoSize(854, 480)
                .setMaxVideoBitrate(1_600_000)
                .setExceedVideoConstraintsIfNecessary(true)
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .build()
        }
        Sumber.siapkanCache(ctx)
        ExoPlayer.Builder(ctx).setTrackSelector(pemilih)
            .setBandwidthMeter(Sumber.meterBandwidth(ctx))
            .setLoadControl(DefaultLoadControl.Builder()
                .setBufferDurationsMs(12_000, 24_000, 400, 1_200)
                .setBackBuffer(15_000, true)
                .setPrioritizeTimeOverSizeThresholds(true).build())
            // Fokus audio: tidak bertumpuk dengan musik aplikasi lain.
            .setAudioAttributes(androidx.media3.common.AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true)
            .build().apply {
                volume = 1f
                repeatMode = Player.REPEAT_MODE_ONE
            }
    }
    // Jeda saat aplikasi ke latar, lanjut saat kembali.
    val pemilik = ctx as androidx.lifecycle.LifecycleOwner
    var diDepan by remember(j.id) { mutableStateOf(
        pemilik.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) }
    val aktifKini by rememberUpdatedState(aktif)
    DisposableEffect(j.id) {
        val pengamat = androidx.lifecycle.LifecycleEventObserver { _, kejadian ->
            if (kejadian == androidx.lifecycle.Lifecycle.Event.ON_PAUSE) {
                diDepan = false; player.pause()
            } else if (kejadian == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                diDepan = true
                if (aktifKini && !jedaManual) player.play()
            }
        }
        pemilik.lifecycle.addObserver(pengamat)
        onDispose {
            pemilik.lifecycle.removeObserver(pengamat)
            player.release()
        }
    }

    // Cari calon bersih+selaras pertama, sama seperti pemutar
    // utama. Semua calon disimpan: sub dicari dari semua calon,
    // bukan hanya calon terpilih (calon terpilih bisa STRM.CX
    // yang sub servernya 502, calon lain punya .vtt sehat).
    // Judul hanya dub bersih tetap diputar + sub Indonesia,
    // bukan kosong (sub belum merata 2026-12-23).
    LaunchedEffect(j.id, aktif, siap, ulang) {
        if (!siap || (calon != null && lengkap)) return@LaunchedEffect
        if (!aktif) delay(1_500)
        val ep = episodeLanjut(ctx, j)
        if (calon == null) gagal = false
        // cobaBatal: pencarian yang dibatalkan (geser halaman) tidak
        // boleh lanjut ke bawah lalu dianggap gagal.
        com.animekit.app.data.cobaBatal {
            Sumber.calon(j.id, ep, cadanganId = j.cadanganId,
                cadanganRute = j.cadanganRute,
                bersihTambahan = j.bersihTambahan,
                tolakPenyedia = j.tolakPenyedia,
                cadanganEpisode = j.cadanganEpisode,
                judulTeks = j.judul, donghua = "donghua" in j.baris,
                paksaSegar = ulang > 0,
                onPertama = { pertama ->
                    if (semuaCalon.isEmpty()) semuaCalon = pertama
                    // Dub ditahan sampai daftar lengkap tiba,
                    // supaya audio asli tidak terlewat.
                    if (calon == null) calon = pilih(pertama)?.takeIf { !it.dub }
                })
        }.getOrNull()?.let { semua ->
            lengkap = true
            semuaCalon = semua
            if (calon == null) calon = pilih(semua)
        }
        // Tidak ada calon sama sekali: hentikan putaran memuat.
        // Pencarian lengkap gagal: pakai yang sudah diterima.
        if (calon == null) calon = pilih(semuaCalon)
        if (calon == null) gagal = true
    }

    DisposableEffect(player) {
        val pendengar = object : Player.Listener {
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                bingkai = false
                gantiCalon()
            }
        }
        player.addListener(pendengar)
        onDispose { player.removeListener(pendengar) }
    }
    // Daftar calon lengkap datang sesudah calon pertama gagal.
    LaunchedEffect(semuaCalon) {
        if (gagal) pilih(semuaCalon)?.let { gagal = false; bingkai = false; calon = it }
    }
    // 20 detik tanpa gambar = sumber macet.
    LaunchedEffect(calon, aktif, diDepan, jedaManual, bingkai) {
        if (calon == null || !aktif || !diDepan || jedaManual || bingkai) return@LaunchedEffect
        delay(20_000)
        gantiCalon()
    }

    // Sub satu paket, pola REA Laftel: klip highlight
    // disiapkan beserta subnya, huruf 14 jarak bawah 16.
    // Animekit tidak punya klip server, jadi sub wajib merata
    // dari semua jalan: (1) trek Indonesia server dari SEMUA
    // calon, (2) cadangan .vtt asli semua calon diterjemahkan
    // server, (3) berkas asli diambil HP langsung dengan
    // Origin (ASS .jpeg STRM.CX yang server gagal ambil 502)
    // lalu cue jendela klip diterjemahkan ke Indonesia, waktu
    // cue tidak diubah. Jendela klip 60 detik dipilih yang
    // paling banyak dialognya bila 90-150 detik sepi cue,
    // meniru klip highlight REA yang memang adegan dialog.
    LaunchedEffect(j.id, calon, semuaCalon, bahasaCuplikan) {
        val c = calon ?: return@LaunchedEffect
        if (c.subMenempel || cues.isNotEmpty()) return@LaunchedEffect
        val pool = (listOf(c) + semuaCalon).distinctBy { it.url }
            .filter { it.bersih && !it.subMenempel }
        fun jendela(daftar: List<CueSub>): Long {
            fun hitung(mulai: Long) = daftar.count {
                it.selesaiMs > mulai && it.mulaiMs < mulai + 60_000L }
            if (hitung(90_000L) >= 3) return 90_000L
            val calonMulai = daftar.filter { it.mulaiMs >= 45_000L }
                .map { maxOf(0L, it.mulaiMs - 2_000L) }
                .ifEmpty { listOf(90_000L) }
            return calonMulai.maxByOrNull { hitung(it) } ?: 90_000L
        }
        suspend fun ambil(url: String, headers: Map<String, String>):
                List<CueSub> = withContext(Dispatchers.IO) {
            cobaBatal {
                val req = Request.Builder().url(url).header("User-Agent",
                    "Mozilla/5.0 (Linux; Android 14) " +
                    "AppleWebKit/537.36 (KHTML, like Gecko) " +
                    "Chrome/149.0.0.0 Mobile Safari/537.36")
                headers.forEach { (k, v) -> req.header(k, v) }
                Katalog.http.newBuilder()
                    .callTimeout(20, java.util.concurrent.TimeUnit.SECONDS)
                    .build().newCall(req.build()).batalBisa { r ->
                        if (r.isSuccessful)
                            Subtitel.parseSemua(r.body?.string() ?: "")
                        else emptyList()
                    }
            }.getOrDefault(emptyList())
        }
        fun pasang(daftar: List<CueSub>) {
            val mulai = jendela(daftar)
            mulaiKlip = mulai
            cues = daftar
            if (aktif && player.currentPosition !in
                    mulai until mulai + 60_000L)
                player.seekTo(mulai + 500L)
        }
        // 1+2: server, dari semua calon.
        val utama = pool.flatMap { it.subs }
            .filter { it.lang == bahasaCuplikan }
            .map { Subtitel.normalisasiUrl(it.url) }.distinct()
        // Terjemahan server hanya menghasilkan Indonesia.
        val cadangan = if (bahasaCuplikan != "id") emptyList()
        else pool.flatMap { it.subs }
            .sortedBy { if (it.lang == "en") 0 else 1 }
            .mapNotNull { Subtitel.urlTerjemahId(it.url) }
            .distinct().filter { it !in utama }.take(3)
        for (url in utama.take(3) + cadangan + utama.take(1)) {
            val hasil = ambil(url, emptyMap())
            if (hasil.isNotEmpty()) { pasang(hasil); return@LaunchedEffect }
        }
        // 3: langsung dari gudang dengan Origin calon pemilik
        // trek, terjemahkan cue jendela klip saja (cepat).
        val trekLangsung = pool.flatMap { pemilik ->
            pemilik.subs.map { pemilik to it } }
            .sortedBy { when (it.second.lang) {
                bahasaCuplikan -> 0; "en" -> 1; else -> 2 } }
            .mapNotNull { (pemilik, trek) ->
                val dalam = Subtitel.sumberDalam(trek.url)
                    ?: trek.url.takeIf { !it.contains("altare.global") }
                    ?: return@mapNotNull null
                Triple(pemilik, trek.lang, dalam)
            }.distinctBy { it.third }.take(4)
        for ((pemilik, lang, url) in trekLangsung) {
            val headers = pemilik.headers.ifEmpty {
                mapOf("Referer" to pemilik.referer) }.toMutableMap()
            if ("Origin" !in headers)
                headers["Origin"] = pemilik.referer.trimEnd('/')
            val mentah = ambil(url, headers)
            if (mentah.isEmpty()) continue
            val mulai = jendela(mentah)
            val jendelaCue = mentah.filter {
                it.selesaiMs > mulai && it.mulaiMs < mulai + 60_000L }
            if (jendelaCue.isEmpty()) continue
            if (lang == bahasaCuplikan) { pasang(mentah); return@LaunchedEffect }
            val tl = if (bahasaCuplikan == "zh") "zh-CN"
                else bahasaCuplikan
            val terjemah = withContext(Dispatchers.IO) {
                cobaBatal {
                    val gabung = jendelaCue.joinToString("\n@@@\n") {
                        it.teks.replace("\n", " ") }
                    var hasil: List<String>? = null
                    // Pintu clients5 dulu: gtx bisa 429 dari
                    // sebagian jaringan (terbukti 2026-12-23).
                    cobaBatal {
                        val q = jendelaCue.joinToString("&") { cue ->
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
                            val larik = JSONArray(teks)
                            if (larik.length() >=
                                    (jendelaCue.size + 1) / 2)
                                hasil = jendelaCue.mapIndexed { i, cue ->
                                    larik.optString(i).trim()
                                        .takeIf { it.isNotEmpty() }
                                        ?: cue.teks }
                        }
                    }
                    for (basis in if (hasil != null) emptyList() else listOf(
                        "https://translate.googleapis.com/translate_a/single?client=gtx",
                        "https://translate.google.co.id/translate_a/single?client=gtx")) {
                        val u = basis + "&sl=auto&tl=$tl&dt=t&q=" +
                            java.net.URLEncoder.encode(gabung, "UTF-8")
                        val teks = cobaBatal {
                            Katalog.http.newBuilder().callTimeout(15,
                                java.util.concurrent.TimeUnit.SECONDS).build()
                                .newCall(Request.Builder().url(u)
                                    .header("User-Agent", "Mozilla/5.0")
                                    .build()).batalBisa { r ->
                                    if (r.isSuccessful) r.body?.string()
                                    else null }
                        }.getOrNull() ?: continue
                        val segmen = JSONArray(teks).optJSONArray(0)
                            ?: continue
                        val keluar = buildString {
                            for (i in 0 until segmen.length())
                                append(segmen.optJSONArray(i)
                                    ?.optString(0) ?: "")
                        }
                        val bagian = keluar.split(polaPisahCue)
                        if (bagian.size >=
                                (jendelaCue.size + 1) / 2) {
                            hasil = jendelaCue.mapIndexed { i, cue ->
                                bagian.getOrNull(i)?.trim()
                                    ?.takeIf { it.isNotEmpty() }
                                    ?: cue.teks }
                            break
                        }
                    }
                    hasil
                }.getOrNull()
            } ?: continue
            mulaiKlip = mulai
            cues = jendelaCue.mapIndexed { i, cue ->
                cue.copy(teks = terjemah.getOrNull(i) ?: cue.teks) }
            if (aktif && player.currentPosition !in
                    mulai until mulai + 60_000L)
                player.seekTo(mulai + 500L)
            return@LaunchedEffect
        }
    }

    // Pasang calon ke pemutar; mulai sesudah pembuka supaya langsung
    // adegan dialog seperti pratinjau Laftel.
    LaunchedEffect(calon, aktif, siap) {
        val c = calon ?: return@LaunchedEffect
        if (!siap) { player.pause(); return@LaunchedEffect }
        if (player.currentMediaItem?.localConfiguration?.uri?.toString() == c.url) {
            player.playWhenReady = aktif && !jedaManual && diDepan
            return@LaunchedEffect
        }
        if (!aktif) delay(4_000)
        val mp4 = c.subMenempel || c.url.contains(".mp4") ||
            c.url.contains("pixeldrain.com/api/file/") ||
            c.url.contains("googlevideo.com/videoplayback")
        val item = MediaItem.Builder().setUri(c.url)
            .apply { if (!mp4) setMimeType(MimeTypes.APPLICATION_M3U8) }
            .build()
        val pabrik = OkHttpDataSource.Factory(Katalog.http.newBuilder()
            .addInterceptor(PenambahResolusi)
            .addInterceptor(PlaylistLangsung).build())
            .setUserAgent("Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/149.0.0.0 Mobile Safari/537.36")
            .setDefaultRequestProperties(
                c.headers.ifEmpty { mapOf("Referer" to c.referer) })
        // Cuplikan sama dengan pemutar utama: segmen Cronet
        // bila siap, playlist OkHttp, gagal = OkHttp.
        val pabrikTransport = TransportSegmen.pabrik(
            ctx, pabrik,
            c.headers.ifEmpty { mapOf("Referer" to c.referer) },
            urlPlaylist = if (mp4) "" else c.url)
        player.setMediaSource(
            DefaultMediaSourceFactory(Sumber.pabrikCache(
                Sumber.pabrikPlaylist(
                    pabrikTransport, c.kunciPlaylist, c.url)))
                .createMediaSource(item), mulaiKlip)
        player.prepare()
        player.playWhenReady = aktif && !jedaManual && diDepan
    }

    // Posisi untuk cue sub; berhenti memantau saat halaman tidak aktif.
    LaunchedEffect(aktif, calon, mulaiKlip) {
        if (!aktif) { player.pause(); return@LaunchedEffect }
        while (true) {
            posisi = player.currentPosition
            if (posisi > mulaiKlip + 60_000L) player.seekTo(mulaiKlip)
            else if (bingkai && posisi in 1 until mulaiKlip - 1_000L)
                player.seekTo(mulaiKlip)
            if (!bingkai && player.playbackState == Player.STATE_READY &&
                player.currentPosition > 0) bingkai = true
            delay(250)
        }
    }

    LaunchedEffect(tampilTombol) {
        if (tampilTombol > 0) { delay(900); tampilTombol = 0 }
    }

    Box(Modifier.fillMaxWidth().aspectRatio(1f).background(Hitam)
        .pointerInput(j.id, aktif) {
            detectTapGestures(
                onTap = {
                    if (aktif && gagal) {
                        player.clearMediaItems()
                        ditolak = emptySet()
                        semuaCalon = emptyList()
                        calon = null
                        lengkap = false
                        bingkai = false
                        jedaManual = false
                        gagal = false
                        ulang++
                    } else if (aktif) {
                        // Ikut keadaan pemutar: fokus audio yang
                        // hilang juga menjeda, satu ketuk melanjutkan.
                        jedaManual = player.playWhenReady
                        if (jedaManual) player.pause() else player.play()
                        tampilTombol++
                    }
                },
                onDoubleTap = { onKetuk() })
        }) {
        AndroidView(factory = { c ->
            PlayerView(c).also { pv ->
                pv.useController = false
                pv.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                pv.setShutterBackgroundColor(android.graphics.Color.BLACK)
                pv.player = player
            }
        }, update = { it.player = player },
            modifier = Modifier.matchParentSize())
        if (!bingkai) {
            // Memuat REA: gambar 1:1 + gelap hitam 30% + putaran
            // kecil di tengah. Poster tampil sampai bingkai siap.
            Gambar(gambarUnggulan(j.banner.ifBlank { j.poster }), j.judul,
                Modifier.matchParentSize(), contentScale = ContentScale.Crop,
                cadangan = j.poster)
            Box(Modifier.matchParentSize().background(Color(0x4D000000)))
        }
        if (aktif && !bingkai && !gagal) {
            Pemuatan(Modifier.align(Alignment.Center))
        }
        if (!bingkai && gagal) {
            Text(stringResource(R.string.cuplikan_gagal), color = Putih, fontSize = 13.sp,
                modifier = Modifier.align(Alignment.Center))
        }
        if (tampilTombol > 0) {
            // Tombol jeda/putar REA: 56x56 sudut 28, ikon 29,65.
            Box(Modifier.align(Alignment.Center).size(56.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(Color(0x4D000000)), Alignment.Center) {
                Icon(if (jedaManual) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                    stringResource(if (jedaManual) R.string.putar
                        else R.string.jeda), tint = Putih,
                    modifier = Modifier.size(29.65.dp))
            }
        }
        val c = calon
        // Sub hanya tampil bila videonya sudah tampil.
        if (bingkai && c != null && c.bersih && !c.subMenempel) {
            // Geseran hanya untuk sub Indonesia, sama seperti pemutar.
            Subtitel.cuePada(cues, posisi -
                    if (bahasaCuplikan == "id") c.geserSubMs else 0L)?.let { cue ->
                // Subtitle REA: huruf 14, jarak bawah 16.
                Text(cue.teks.replace("\n", " "), color = Putih,
                    fontSize = 14.sp, lineHeight = 21.sp, maxLines = 2,
                    textAlign = TextAlign.Center,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(shadow = Shadow(
                        color = Color.Black, offset = Offset(1f, 1f),
                        blurRadius = 4f)),
                    modifier = Modifier.align(Alignment.BottomCenter)
                        .padding(horizontal = 24.dp)
                        .padding(bottom = 16.dp))
            }
        }
    }
}


















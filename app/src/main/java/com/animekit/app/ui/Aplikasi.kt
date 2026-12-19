package com.animekit.app.ui

import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Home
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
import androidx.compose.runtime.SideEffect
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import com.animekit.app.data.Calon
import com.animekit.app.data.Judul
import com.animekit.app.data.Katalog
import com.animekit.app.data.Simpanan
import com.animekit.app.data.Sumber
import com.animekit.app.data.labelGenre
import com.animekit.app.pemutar.CueSub
import com.animekit.app.pemutar.LayarPutar
import com.animekit.app.pemutar.PenambahResolusi
import com.animekit.app.pemutar.PlaylistLangsung
import com.animekit.app.pemutar.Subtitel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.DisposableEffect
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

// Ikon Intip: kotak tegak membulat + segitiga putar + garis tegak
// kiri-kanan, tanpa titik (pola final pengguna).
private val IkonIntip: ImageVector = ImageVector.Builder(
    name = "Intip", defaultWidth = 24.dp, defaultHeight = 24.dp,
    viewportWidth = 24f, viewportHeight = 24f).apply {
    path(fill = null, stroke = androidx.compose.ui.graphics.SolidColor(Color.Black),
        strokeLineWidth = 1.8f, strokeLineCap = androidx.compose.ui.graphics.StrokeCap.Round) {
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
        strokeLineWidth = 1.8f, strokeLineCap = androidx.compose.ui.graphics.StrokeCap.Round) {
        moveTo(1.8f, 8f); verticalLineTo(16f)
        moveTo(22.2f, 8f); verticalLineTo(16f)
    }
}.build()

private data class TabNav(val label: String, val ikon: ImageVector, val ikonAktif: ImageVector)
private val TAB = listOf(
    TabNav("Beranda", Icons.Outlined.Home, Icons.Filled.Home),
    TabNav("Cari", Icons.Outlined.Search, Icons.Filled.Search),
    TabNav("Intip", IkonIntip, IkonIntip),
    TabNav("Pustaka", Icons.Outlined.VideoLibrary, Icons.Filled.VideoLibrary),
    TabNav("Akun", Icons.Outlined.AccountCircle, Icons.Filled.AccountCircle),
)


@Composable
fun Aplikasi(bukaIdAwal: Int = 0, episodeAwal: Int = 1) {
    val ctx = LocalContext.current
    var katalog by remember { mutableStateOf<List<Judul>?>(null) }
    var tab by remember { mutableIntStateOf(0) }
    var detail by remember { mutableStateOf<Judul?>(null) }
    var putar by remember { mutableStateOf<Pair<Judul, Int>?>(null) }
    var ulang by remember { mutableIntStateOf(0) }
    var subPustaka by rememberSaveable { mutableIntStateOf(0) }
    val simpan = rememberSaveableStateHolder()
    fun tutupDetail() { detail = null; simpan.removeState("detail") }
    LaunchedEffect(ulang) {
        katalog = null
        launch { Sumber.hangatkan(ctx) }
        Katalog.dariCache(ctx)?.let { katalog = it }
        katalog = Katalog.muat(ctx)
        if (bukaIdAwal > 0) katalog?.firstOrNull { it.id == bukaIdAwal }?.let {
            putar = it to episodeAwal
        }
    }
    BackHandler(putar != null || detail != null || tab != 0) {
        when {
            putar != null -> putar = null
            detail != null -> tutupDetail()
            else -> tab = 0
        }
    }
    LaunchedEffect(putar, detail, tab) {
        com.animekit.app.data.LaporanGalat.jejak("layar: pemutar=${putar?.let { "id${it.first.id} ep${it.second}" }} " +
            "detail=${detail?.id} tab=$tab")
    }
    // Tab tetap tersusun di bawah Detail, jadi fokus kolom cari dilepas
    // supaya keyboard tidak tertinggal di atas halaman Detail.
    val fokus = androidx.compose.ui.platform.LocalFocusManager.current
    LaunchedEffect(detail) { if (detail != null) fokus.clearFocus() }
    DialogLaporan()
    val daftar = katalog
    // Judul detail terakhir disimpan supaya animasi tutup masih punya isi.
    val detailTerakhir = remember { arrayOfNulls<Judul>(1) }
    SideEffect { if (detail != null) detailTerakhir[0] = detail }
    if (putar != null) {
        LayarPutar(putar!!.first, putar!!.second,
            onKembali = { putar = null },
            onEpisode = { ep -> putar = putar!!.first to ep })
    } else Box(Modifier.fillMaxSize()) {
        // Tab tetap tersusun di bawah Detail: menutup Detail seketika,
        // tanpa menyusun ulang Beranda/Cari dari nol.
        Scaffold(containerColor = Hitam,
            bottomBar = { NavigasiBawah(tab) { tab = it } }) { pad ->
            Box(Modifier.fillMaxSize().padding(bottom = pad.calculateBottomPadding())) {
                simpan.SaveableStateProvider("tab$tab") { when {
                    daftar == null -> KerangkaBeranda()
                    daftar.isEmpty() -> Box(Modifier.fillMaxSize().padding(32.dp), Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Katalog belum bisa dimuat. Periksa sambunganmu.",
                                style = MaterialTheme.typography.bodyMedium, color = Putih)
                            Spacer(Modifier.height(16.dp))
                            Button(onClick = { ulang++ },
                                colors = ButtonDefaults.buttonColors(containerColor = Kuning)) {
                                Text("Coba Lagi", color = Hitam, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    tab == 0 -> LayarBeranda(daftar, onDetail = { detail = it },
                        onPutar = { j, ep -> putar = j to ep }, terlihat = detail == null)
                    tab == 1 -> LayarJelajah(daftar, false) { detail = it }
                    tab == 2 -> LayarIntip(daftar, onDetail = { detail = it },
                        onPutar = { j, ep -> putar = j to ep }, terlihat = detail == null)
                    tab == 3 -> LayarDaftarSaya(daftar, subPustaka, { subPustaka = it },
                        onDetail = { detail = it }, onPutar = { j, ep -> putar = j to ep })
                    else -> LayarAkun { subPustaka = it; tab = 3 }
                } }
            }
        }
        AnimatedVisibility(visible = detail != null,
            enter = fadeIn(tween(160)) + slideInVertically(tween(200)) { it / 14 },
            exit = fadeOut(tween(110)),
            modifier = Modifier.fillMaxSize()) {
            val j = detail ?: detailTerakhir[0]
            if (j != null) Box(Modifier.fillMaxSize().background(Hitam)
                // Lapisan Detail menelan ketukan supaya tidak tembus ke tab.
                .clickable(interactionSource = remember { MutableInteractionSource() },
                    indication = null) { }) {
                simpan.SaveableStateProvider("detail") {
                    LayarDetail(j,
                        onKembali = { tutupDetail() },
                        onPutar = { ep -> putar = j to ep })
                }
            }
        }
    }
}

@Composable
private fun NavigasiBawah(aktif: Int, onPilih: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth().background(Hitam)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(Garis))
        Row(Modifier.fillMaxWidth().navigationBarsPadding()
            .padding(top = 8.dp, bottom = 6.dp)) {
            TAB.forEachIndexed { i, t ->
                val dipilih = i == aktif
                val warna = if (dipilih) Kuning else Color(0xFFC9C9CE)
                Column(Modifier.weight(1f).clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null) { onPilih(i) }.padding(vertical = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(if (dipilih) t.ikonAktif else t.ikon, t.label, tint = warna, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.height(3.dp))
                    Text(t.label, color = warna, fontSize = 11.sp,
                        fontWeight = if (dipilih) FontWeight.Bold else FontWeight.Normal)
                }
            }
        }
    }
}

private class DataBeranda(
    val unggulan: List<Judul>, val tren: List<Judul>, val donghua: List<Judul>,
    val tema: List<Pair<String, List<Judul>>>, val episodeBaru: List<Judul>,
    val rilisan: List<Judul>, val dicari: List<Judul>,
)

/** URL gambar unggulan resolusi tinggi.
 *  Hero potret memotong gambar lanskap: yang menentukan tajam adalah
 *  tinggi piksel sumber, jadi pakai versi original, bukan w1280.
 *  Kitsu "large" adalah potongan ultra-lebar 3360x800 hasil perbesaran:
 *  crop potret hanya mengambil tengahnya (logo raksasa, buram), jadi
 *  pakai "original" 16:9 yang fokusnya utuh. Bila original tidak ada
 *  (404), Gambar otomatis jatuh ke URL katalog lewat parameter cadangan. */
private fun gambarUnggulan(url: String): String = when {
    "image.tmdb.org/t/p/" in url ->
        url.replace(Regex("""/t/p/(original|w\d+)/"""), "/t/p/original/")
    "media.kitsu.app/anime/cover_images/" in url && url.endsWith("/large.jpg") ->
        url.removeSuffix("/large.jpg") + "/original.jpg"
    "cdn.myanimelist.net" in url && url.endsWith(".jpg") ->
        url.removeSuffix(".jpg") + "l.jpg"
    "s4.anilist.co" in url -> url.replace("/medium/", "/extraLarge/")
    else -> url
}

/** Disusun sekali per katalog (bukan tiap recomposition). */
private fun susunBeranda(daftar: List<Judul>): DataBeranda {
    val tren = daftar.filter { "tren" in it.baris }
    val donghua = daftar.filter { "donghua" in it.baris }
    val terbaru = daftar.filter { "terbaru" in it.baris }
    val populer = daftar.filter { "populer" in it.baris }
    // Unggulan hanya banner resolusi tinggi; poster kecil tidak dipaksa
    // jadi hero buram. Cadangan poster hanya bila tak ada banner sama sekali.
    val calonUnggulan = tren.ifEmpty { populer }.ifEmpty { daftar }
    val unggulan = calonUnggulan.filter { it.banner.isNotBlank() }
        .ifEmpty { calonUnggulan.filter { it.poster.isNotBlank() } }
        .distinctBy { it.id }.take(10)
    // Hero, Trending, dan Donghua dipakai sekali; baris tema tidak saling
    // menyedot, jadi satu judul boleh muncul di beberapa tema.
    val dipakai = mutableSetOf<Int>()
    unggulan.forEach { dipakai += it.id }
    fun tandai(sumber: List<Judul>, maks: Int): List<Judul> {
        val isi = sumber.filter { it.id !in dipakai }.distinctBy { it.id }.take(maks)
        isi.forEach { dipakai += it.id }
        return isi
    }
    fun tema(sumber: List<Judul>, maks: Int = 12) =
        sumber.filter { it.id !in dipakai }.distinctBy { it.id }
            .sortedByDescending { it.skor }.take(maks)
    fun genre(vararg g: String) = daftar.filter { j -> j.genre.any { it in g } }
    val barisTren = tandai(tren, 10)
    val barisDonghua = tandai(donghua, 12)
    val daftarTema = listOf(
        "Melampaui Imajinasi" to tema(genre("Sci-Fi", "Supernatural")),
        "Dunia Sihir yang Tak Tertahankan" to tema(
            genre("Fantasy").filter { "Sci-Fi" !in it.genre && "Sports" !in it.genre }),
        "Populer di Animekit" to tema(populer),
        "Saatnya Maraton" to tema(daftar.filter { it.episode >= 24 }
            .sortedByDescending { it.episode }.take(40)),
        "Tak Bisa Menyembunyikan Perasaanku Padamu!" to tema(genre("Romance")),
        "Masa Sekolah, Kenangan Berharga" to tema(genre("Slice of Life")),
        "Persaingan Sengit dalam Pertandingan" to tema(genre("Sports")),
    ).filter { it.second.size >= 4 }
    val episodeBaru = tema(terbaru)
    // Rilisan tahun berjalan, yang terbaru dulu lalu skor tertinggi.
    val tahunIni = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)
    val rilisan = daftar.filter { it.tahun == tahunIni && it.id !in dipakai }
        .distinctBy { it.id }
        .sortedWith(compareByDescending<Judul> { it.tahun }.thenByDescending { it.skor })
        .take(12)
    // Paling Banyak Dicari: pakai baris "dicari" dari katalog bila ada; kalau
    // belum ada, urutan popularitas yang sama dengan menu Cari. Tidak mengulang
    // judul yang sudah tampil di "Populer" dan "Rilisan".
    val sudahTampil = (rilisan + tema(populer)).map { it.id }.toSet()
    val dicari = (daftar.filter { "dicari" in it.baris } +
        daftar.sortedByDescending { it.skor * 1000 + it.episode })
        .filter { it.id !in dipakai && it.id !in sudahTampil }
        .distinctBy { it.id }.take(12)
    return DataBeranda(unggulan, barisTren, barisDonghua, daftarTema, episodeBaru,
        rilisan, dicari)
}

// Susunan Beranda dihitung sekali per katalog, bukan tiap tab dibuka lagi.
private var memoBeranda: Pair<List<Judul>, DataBeranda>? = null
private fun dataBeranda(daftar: List<Judul>): DataBeranda {
    memoBeranda?.let { if (it.first === daftar) return it.second }
    return susunBeranda(daftar).also { memoBeranda = daftar to it }
}

@Composable
private fun LayarBeranda(daftar: List<Judul>, onDetail: (Judul) -> Unit,
                         onPutar: (Judul, Int) -> Unit, terlihat: Boolean = true) {
    val ctx = LocalContext.current
    val lanjut = remember { Simpanan.progres(ctx) }
    val data = remember(daftar) { dataBeranda(daftar) }
    val unggulan = data.unggulan
    // Banner Unggulan masuk cache disk HP duluan (10 judul, WebP ringan)
    // supaya putaran hero tidak menunggu jaringan; pra-ambil video
    // ditunda 2 detik supaya tidak merebut bandwidth banner pertama.
    LaunchedEffect(Unit) {
        unggulan.forEach { j ->
            val url = gambarUnggulan(j.banner.ifBlank { j.poster })
            if (url.isNotBlank()) ctx.imageLoader.enqueue(
                ImageRequest.Builder(ctx).data(url).size(1080, 1080).build())
        }
    }
    // Pra-ambil tetap: Lanjut teratas + hero, maks 5, di latar.
    LaunchedEffect(Unit) {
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
        lanjut.take(2).forEach { p ->
            daftar.firstOrNull { it.id == p.id }?.let { tambah(it, p.episode) }
        }
        unggulan.take(3).forEach { tambah(it, it.episodePertama) }
        Sumber.praAmbilAntre(ctx, sasaran)
    }
    LazyColumn(Modifier.fillMaxSize().background(Hitam),
        contentPadding = PaddingValues(bottom = ruangBawah())) {
        item { HeroAnimekit(unggulan, lanjut, onDetail, onPutar, terlihat) }
        if (lanjut.isNotEmpty()) {
            item { Spacer(Modifier.height(22.dp)); JudulBagian("Lanjut Menonton")
                Spacer(Modifier.height(12.dp)) }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(lanjut, key = { it.id }) { p ->
                        val j = daftar.firstOrNull { it.id == p.id }
                        if (j != null) Column(Modifier.width(248.dp)) {
                            Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                                .clip(RoundedCornerShape(8.dp)).background(KremGelap)
                                .clickable { onPutar(j, p.episode) }) {
                                Gambar(j.banner.ifBlank { j.poster }, j.judul,
                                    Modifier.matchParentSize(), contentScale = ContentScale.Crop,
                                    cadangan = j.poster)
                                Box(Modifier.align(Alignment.Center).size(52.dp)
                                    .clip(CircleShape).background(Color(0x99000000)),
                                    Alignment.Center) {
                                    Icon(Icons.Filled.PlayArrow, "Putar", tint = Putih,
                                        modifier = Modifier.size(30.dp))
                                }
                                val fraksi = if (p.durasi > 0)
                                    (p.posisi.toFloat() / p.durasi).coerceIn(0f, 1f) else 0f
                                Box(Modifier.align(Alignment.BottomStart).fillMaxWidth()
                                    .height(3.dp).background(Color(0x66FFFFFF))) {
                                    Box(Modifier.fillMaxWidth(fraksi).height(3.dp)
                                        .background(Kuning))
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(verticalAlignment = Alignment.Top) {
                                Column(Modifier.weight(1f)
                                    .clickable { onPutar(j, p.episode) }) {
                                    Text(j.judul, color = Putih, fontSize = 15.sp,
                                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Text(labelEpisode(j.judul, p.episode), color = Putih,
                                        fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                }
                                Icon(Icons.Filled.Info, "Detail", tint = Putih,
                                    modifier = Modifier.size(22.dp)
                                        .clickable { onDetail(j) })
                            }
                        }
                    }
                }
            }
        }
        fun baris(judul: String, isi: List<Judul>, peringkat: Boolean = false,
                  lencana: String? = null, lebar: Int = 132) {
            if (isi.isEmpty()) return
            item { Spacer(Modifier.height(26.dp)); JudulBagian(judul)
                Spacer(Modifier.height(12.dp)) }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    itemsIndexed(isi, key = { _, j -> j.id }) { i, j ->
                        KartuPoster(j, peringkat = if (peringkat) i + 1 else 0,
                            lebar = lebar, lencana = lencana) { onDetail(j) }
                    }
                }
            }
        }
        baris("Sedang Trending", data.tren, peringkat = true, lebar = 150)
        baris("Donghua", data.donghua)
        data.tema.forEach { (nama, isi) -> baris(nama, isi) }
        baris("Episode Terbaru", data.episodeBaru, lencana = "EP BARU")
        baris("Rilisan Terbaru Tahun Ini", data.rilisan, lencana = "BARU")
        baris("Paling Banyak Dicari", data.dicari)
    }
}

@Composable
private fun HeroAnimekit(unggulan: List<Judul>,
                         lanjut: List<com.animekit.app.data.Progres>,
                         onDetail: (Judul) -> Unit,
                         onPutar: (Judul, Int) -> Unit,
                         terlihat: Boolean = true) {
    if (unggulan.isEmpty()) return
    val status = rememberPagerState(pageCount = { unggulan.size })
    val ditarik by status.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(status.settledPage, ditarik, unggulan.size, terlihat) {
        // Putaran hero berhenti saat Detail menutupi Beranda.
        if (unggulan.size < 2 || ditarik || !terlihat) return@LaunchedEffect
        delay(6000)
        status.animateScrollToPage((status.settledPage + 1) % unggulan.size)
    }
    // Rasio 0,78 (bukan 0,68): crop potret tidak memperbesar gambar
    // lanskap berlebihan, fokus tengah tetap utuh dan lebih tajam.
    Box(Modifier.fillMaxWidth().aspectRatio(0.78f).background(Hitam)) {
        HorizontalPager(status, Modifier.fillMaxSize(),
            beyondViewportPageCount = 1) { i ->
            val j = unggulan[i]
            Box(Modifier.fillMaxSize().clickable { onDetail(j) }) {
                Gambar(gambarUnggulan(j.banner.ifBlank { j.poster }), j.judul,
                    Modifier.matchParentSize(), contentScale = ContentScale.Crop,
                    cadangan = j.poster)
                Box(Modifier.matchParentSize().background(Brush.verticalGradient(
                    0f to Color(0x59000000), 0.45f to Color.Transparent,
                    0.78f to Color(0xCC0A0A0A), 1f to Hitam)))
            }
        }
        Text("ANIMEKIT", color = Putih, fontWeight = FontWeight.ExtraBold,
            fontSize = 22.sp, letterSpacing = 1.sp,
            modifier = Modifier.align(Alignment.TopStart).statusBarsPadding()
                .padding(start = 16.dp, top = 10.dp))
        val sekarang = unggulan[status.currentPage.coerceIn(0, unggulan.lastIndex)]
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Text(sekarang.judul, color = Putih, textAlign = TextAlign.Center,
                fontWeight = FontWeight.ExtraBold, fontSize = 30.sp, lineHeight = 34.sp,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            val kutip = sekarang.sinopsis.replace(Regex("<[^>]*>"), "").trim()
            if (kutip.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(kutip, color = Color(0xFFE8E8EA), textAlign = TextAlign.Center,
                    fontSize = 14.sp, lineHeight = 19.sp, maxLines = 3,
                    overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(18.dp))
            val prog = lanjut.firstOrNull { it.id == sekarang.id }
            Row(Modifier.width(190.dp).height(50.dp).clip(RoundedCornerShape(50))
                .background(Putih).clickable {
                    onPutar(sekarang, prog?.episode ?: sekarang.episodePertama) },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.PlayArrow, null, tint = Hitam,
                    modifier = Modifier.size(26.dp))
                Text(" Putar", color = Hitam, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(unggulan.size) { i ->
                    Box(Modifier.size(if (i == status.currentPage) 7.dp else 5.dp)
                        .clip(CircleShape)
                        .background(if (i == status.currentPage) Kuning
                            else Color(0x80FFFFFF)))
                }
            }
        }
    }
}

@Composable
private fun LayarIntip(daftar: List<Judul>, onDetail: (Judul) -> Unit,
                       onPutar: (Judul, Int) -> Unit, terlihat: Boolean = true) {
    val ctx = LocalContext.current
    val isi = remember(daftar) {
        (daftar.filter { "tren" in it.baris } + daftar.filter { "donghua" in it.baris } +
            daftar.filter { "populer" in it.baris } + daftar)
            .distinctBy { it.id }.take(24)
    }
    var favoritSet by remember { mutableStateOf(Simpanan.favorit(ctx)) }
    val status = rememberPagerState(pageCount = { isi.size })
    // beyondViewportPageCount = 1: halaman tetangga sudah tersusun, jadi
    // videonya disiapkan (calon dicari + buffer awal) sebelum digeser.
    VerticalPager(status, Modifier.fillMaxSize().background(Hitam),
        beyondViewportPageCount = 1) { i ->
        val j = isi[i]
        // Video hanya jalan di halaman aktif DAN saat Intip tidak tertutup Detail.
        val aktif = terlihat && status.currentPage == i
        // Halaman aktif + video BERIKUTNYA (bawah) siap-putar di latar.
        // Halaman di atas tidak dipramuat (hemat kuota).
        val siap = terlihat && (i - status.currentPage) in 0..1
        Box(Modifier.fillMaxSize()) {
            // Latar: banner yang sama, tampak buram dan digelapkan, seperti
            // tangkapan Laftel pengguna. Buramnya dari bitmap mungil yang
            // diperbesar GPU (murah), bukan blur() layar penuh (berat).
            Gambar(gambarUnggulan(j.banner.ifBlank { j.poster }), j.judul,
                Modifier.matchParentSize(),
                contentScale = ContentScale.Crop,
                cadangan = j.poster, pudar = 0, ukuranKecil = 64)
            Box(Modifier.matchParentSize().background(Color(0xC7000000)))
            Column(Modifier.fillMaxSize()) {
                // Judul tengah di atas video.
                Box(Modifier.fillMaxWidth().weight(0.62f).statusBarsPadding()
                    .padding(horizontal = 32.dp),
                    contentAlignment = Alignment.BottomCenter) {
                    Text(j.judul, color = Putih, textAlign = TextAlign.Center,
                        fontWeight = FontWeight.ExtraBold, fontSize = 24.sp,
                        lineHeight = 29.sp, maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(bottom = 18.dp))
                }
                // Video jalan di tengah, senyap, sub Indonesia di bawahnya.
                VideoIntip(j, aktif, siap) { onPutar(j, j.episodePertama) }
                // Info di bawah video: chip, sinopsis, Daftar Saya,
                // Tonton Sekarang, poster kecil.
                Column(Modifier.fillMaxWidth().weight(1f)
                    .padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 18.dp),
                    verticalArrangement = Arrangement.Bottom) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Column(Modifier.weight(1f)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                if (j.skor > 0) ChipApp("%.1f".format(j.skor),
                                    ukuran = 12, padV = 4, bintang = true)
                                j.genre.take(2).forEach { g ->
                                    ChipApp(labelGenre(g), ukuran = 12, padV = 4)
                                }
                                Text("Ep ${j.episodePertama}", color = Putih,
                                    fontSize = 12.sp)
                            }
                            val sinopsis = j.sinopsis
                                .replace(Regex("<[^>]*>"), "").trim()
                            if (sinopsis.isNotBlank()) {
                                Spacer(Modifier.height(8.dp))
                                Text(sinopsis, color = Color(0xFFE8E8EA),
                                    fontSize = 14.sp, lineHeight = 19.sp,
                                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            val disimpan = j.id in favoritSet
                            Icon(if (disimpan) Icons.Filled.Check else Icons.Filled.Add,
                                "Daftar Saya", tint = Putih,
                                modifier = Modifier.size(34.dp).clickable {
                                    Simpanan.ubahFavorit(ctx, j.id)
                                    favoritSet = Simpanan.favorit(ctx) })
                            Text("Daftar Saya", color = Putih, fontSize = 11.sp)
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Row(Modifier.weight(1f).height(52.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0x59FFFFFF))
                            .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(8.dp))
                            .clickable { onPutar(j, j.episodePertama) },
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.PlayArrow, null, tint = Putih)
                            Text(" Tonton Sekarang", color = Putih,
                                fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        }
                        Spacer(Modifier.width(12.dp))
                        Gambar(j.poster, j.judul,
                            Modifier.width(52.dp).aspectRatio(2f / 3f)
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { onDetail(j) },
                            contentScale = ContentScale.Crop, cadangan = j.banner)
                    }
                }
            }
        }
    }
}

/**
 * Pita video Intip di tengah layar, pola tangkapan Laftel pengguna:
 * video jalan senyap, sub Indonesia satu baris di bawah video.
 * Hanya halaman aktif yang mencari calon dan memutar; halaman lain
 * diam supaya kuota dan baterai tidak boros. Pratinjau dibatasi
 * 480p dan buffer pendek. Gagal = poster tetap tampil, tanpa teks galat.
 */
@Composable
private fun VideoIntip(j: Judul, aktif: Boolean, siap: Boolean, onKetuk: () -> Unit) {
    val ctx = LocalContext.current
    var calon by remember(j.id) { mutableStateOf<Calon?>(null) }
    var cues by remember(j.id) { mutableStateOf<List<CueSub>>(emptyList()) }
    var posisi by remember(j.id) { mutableStateOf(0L) }
    var bingkai by remember(j.id) { mutableStateOf(false) }

    // ExoPlayer dibuat untuk halaman aktif + tetangganya (maks 3), bukan
    // semua halaman; yang jauh dilepas. Tetangga disiapkan dalam keadaan
    // jeda, jadi saat digeser tinggal diputar tanpa loading.
    val player = remember(j.id, siap) { if (!siap) null else run {
        // Data seluler: buffer kecil (3-6 dtk) supaya pramuat hemat kuota;
        // Wi-Fi/Ethernet: buffer penuh (8-16 dtk).
        val seluler = Sumber.jenisJaringan(ctx) == "selular"
        val pemilih = DefaultTrackSelector(ctx).apply {
            parameters = buildUponParameters()
                .setMaxVideoSize(854, 480)
                .setExceedVideoConstraintsIfNecessary(true)
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .build()
        }
        ExoPlayer.Builder(ctx).setTrackSelector(pemilih)
            .setLoadControl(DefaultLoadControl.Builder()
                .setBufferDurationsMs(if (seluler) 3_000 else 8_000,
                    if (seluler) 6_000 else 16_000, 600, 1_500)
                .setPrioritizeTimeOverSizeThresholds(true).build())
            .build().apply {
                volume = 1f
                repeatMode = Player.REPEAT_MODE_ONE
            }
    } }
    DisposableEffect(player) {
        onDispose { player?.release() }
    }
    LaunchedEffect(player) { if (player == null) bingkai = false }

    // Cari calon bersih+selaras pertama, sama seperti pemutar utama.
    LaunchedEffect(j.id, siap) {
        if (!siap || calon != null) return@LaunchedEffect
        // Tetangga menunggu 800 ms supaya jaringan dipakai halaman aktif dulu.
        if (!aktif) kotlinx.coroutines.delay(800)
        val ep = j.episodePertama
        runCatching {
            Sumber.calon(j.id, ep, cadanganId = j.cadanganId,
                cadanganRute = j.cadanganRute,
                bersihTambahan = j.bersihTambahan,
                tolakPenyedia = j.tolakPenyedia,
                cadanganEpisode = j.cadanganEpisode,
                judulTeks = j.judul, donghua = "donghua" in j.baris,
                onPertama = { pertama ->
                    if (calon == null) calon = pertama.firstOrNull {
                        it.bersih && it.selaras && !it.dub }
                })
        }.getOrNull()?.let { semua ->
            if (calon == null) calon = semua.firstOrNull {
                it.bersih && it.selaras && !it.dub }
        }
    }

    // Sub Indonesia katalog untuk overlay di bawah video.
    LaunchedEffect(j.id, siap) {
        if (!siap || cues.isNotEmpty()) return@LaunchedEffect
        val ep = j.episodePertama
        Katalog.subIndonesia(j.id, ep)
        Katalog.isiSubIndonesia(j.id, ep)?.let { cues = Subtitel.parse(it) }
    }

    // Pasang calon ke pemutar; mulai sesudah pembuka supaya langsung
    // adegan dialog seperti pratinjau Laftel.
    LaunchedEffect(calon, aktif, player) {
        val c = calon ?: return@LaunchedEffect
        val pm = player ?: return@LaunchedEffect
        if (pm.currentMediaItem?.localConfiguration?.uri?.toString() == c.url) {
            pm.playWhenReady = aktif
            return@LaunchedEffect
        }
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
        pm.setMediaSource(
            DefaultMediaSourceFactory(Sumber.pabrikPlaylist(pabrik, c.kunciPlaylist))
                .createMediaSource(item), 90_000L)
        pm.prepare()
        pm.playWhenReady = aktif
    }

    // Posisi untuk cue sub; berhenti memantau saat halaman tidak aktif.
    LaunchedEffect(aktif, calon, player) {
        val pm = player ?: return@LaunchedEffect
        if (!aktif) pm.playWhenReady = false
        while (true) {
            posisi = pm.currentPosition
            if (!bingkai && pm.playbackState == Player.STATE_READY &&
                pm.currentPosition > 0) bingkai = true
            delay(250)
        }
    }

    Box(Modifier.fillMaxWidth().aspectRatio(0.95f).background(Hitam)
        .clickable { onKetuk() }) {
        if (!bingkai) {
            Gambar(gambarUnggulan(j.banner.ifBlank { j.poster }), j.judul,
                Modifier.matchParentSize(), contentScale = ContentScale.Crop,
                cadangan = j.poster)
        }
        // PlayerView ada untuk halaman yang punya pemain (aktif + tetangga),
        // jadi bingkai pertama tetangga sudah tergambar sebelum digeser.
        if (player != null) AndroidView(factory = { c ->
            PlayerView(c).also { pv ->
                pv.useController = false
                pv.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                pv.setShutterBackgroundColor(android.graphics.Color.BLACK)
                pv.player = player
            }
        }, update = { it.player = player },
            modifier = Modifier.matchParentSize())
        if (aktif && calon == null) {
            CircularProgressIndicator(Modifier.align(Alignment.Center).size(30.dp),
                color = Putih, strokeWidth = 2.dp)
        }
        val c = calon
        if (c != null && c.bersih && !c.subMenempel) {
            Subtitel.cuePada(cues, posisi - c.geserSubMs)?.let { cue ->
                Box(Modifier.align(Alignment.BottomCenter)
                    .padding(horizontal = 24.dp, vertical = 10.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0x8C000000))
                    .padding(horizontal = 10.dp, vertical = 4.dp)) {
                    Text(cue.teks.replace("\n", " "), color = Putih,
                        fontSize = 14.sp, lineHeight = 18.sp, maxLines = 2,
                        textAlign = TextAlign.Center,
                        overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}




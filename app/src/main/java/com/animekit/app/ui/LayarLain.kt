package com.animekit.app.ui

import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.material.icons.outlined.Email
import androidx.compose.runtime.saveable.rememberSaveable
import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.DpOffset
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.launch
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.HeadsetMic
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.withStyle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.animekit.app.CekEpisode
import com.animekit.app.data.Judul
import com.animekit.app.data.Simpanan
import com.animekit.app.data.GalatMasukGoogle
import com.animekit.app.data.MasukGoogle
import com.animekit.app.data.MasukGoogleException
import com.animekit.app.data.ProfilAkun
import com.animekit.app.data.labelGenre
import com.animekit.app.data.namaBahasaSub
import androidx.compose.foundation.border
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Star
import com.animekit.app.data.labelFormat
import android.net.Uri as UriAndroid
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.animekit.app.R
import androidx.compose.ui.res.stringResource

// ---------- Cari ----------
@Composable
fun LayarJelajah(daftarMentah: List<Judul>, fokusCari: Boolean, onDetail: (Judul) -> Unit) {
    // Cari tidak pernah menampilkan judul sembunyi server.
    // Daftar stabil per katalog: filter tidak dibuat ulang
    // tiap recomposition/keystroke.
    val daftar = remember(daftarMentah) {
        daftarMentah.filter { !it.sembunyi } }
    val ctx = LocalContext.current
    var cari by rememberSaveable { mutableStateOf("") }
    // State filter = kode stabil, bukan teks bahasa: ganti Bahasa
    // Aplikasi tidak mengacaukan filter yang sedang aktif.
    var genre by rememberSaveable { mutableStateOf("") }
    var urut by rememberSaveable { mutableStateOf("populer") }
    var format by rememberSaveable { mutableStateOf("") }
    // Nilai lama berbahasa Indonesia dari versi sebelumnya dinormalkan.
    LaunchedEffect(Unit) {
        if (genre == "Semua") genre = ""
        if (format == "Semua format") format = ""
        urut = when (urut) {
            "Popularitas" -> "populer"; "Skor Tertinggi" -> "skor"
            "Terbaru" -> "terbaru"; "Judul A-Z" -> "az"; else -> urut
        }
    }
    val kodeFormat = format
    val tabGenre = listOf("" to R.string.semua, "Action" to R.string.genre_aksi,
        "Romance" to R.string.genre_romantis, "Comedy" to R.string.genre_komedi,
        "Fantasy" to R.string.genre_fantasi,
        "Adventure" to R.string.genre_petualangan,
        "Isekai" to R.string.genre_isekai, "Drama" to R.string.genre_drama,
        "Slice of Life" to R.string.genre_kehidupan, "BL/GL" to 0)
    fun cocokGenre(j: Judul): Boolean = when (genre) {
        "" -> true
        "Isekai" -> j.genre.any { it.contains("Isekai", true) } ||
            j.judul.contains("Reincarnat", true) || j.judul.contains("Another World", true)
        "BL/GL" -> j.genre.any { it in listOf("Boys Love", "Girls Love", "BL", "GL") }
        else -> genre in j.genre
    }
    // Indeks cari lokal: teks ternormalisasi (judul+romaji+
    // genre+label genre bahasa aplikasi) disusun SEKALI per
    // katalog, bukan labelGenre+contains per judul per
    // keystroke. Urutan juga disusun sekali per pilihan urut;
    // menyaring daftar terurut menjaga urutan hasil yang sama
    // persis dengan mengurutkan hasil saringan (sort stabil).
    val bahasaIndeks = java.util.Locale.getDefault().toLanguageTag()
    // Pemegang indeks hidup selama layar Cari: delta katalog
    // hanya mengindeks ulang judul baru/berubah, bukan 10 ribu.
    val pemegangIndeks = remember {
        com.animekit.app.data.IndeksCari() }
    val teksIndeks = remember(daftar, bahasaIndeks) {
        pemegangIndeks.perbarui(daftar, bahasaIndeks) { g ->
            labelGenre(ctx, g) }
    }
    val terurut = remember(daftar, urut) {
        when (urut) {
            "skor" -> daftar.sortedByDescending { it.skor }
            "terbaru" -> daftar.sortedByDescending { it.tahun }
            "az" -> daftar.sortedBy { it.judul.lowercase() }
            // Katalog tidak punya angka popularitas: pakai penanda populer/tren.
            else -> daftar.sortedWith(compareByDescending<Judul> { "populer" in it.baris }
                .thenByDescending { "tren" in it.baris }.thenByDescending { it.skor })
        }
    }
    val kueri = cari.trim().lowercase()
    val hasil = remember(terurut, teksIndeks, kueri, genre, kodeFormat) {
        terurut.filter {
            cocokGenre(it) &&
                (kodeFormat.isEmpty() || it.format.equals(kodeFormat, true)) &&
                (kueri.isBlank() || teksIndeks[it.id]?.contains(kueri) == true)
        }
    }
    val filterAktif = genre.isNotEmpty() || format.isNotEmpty() || urut != "populer"
    val labelUrut = mapOf("populer" to R.string.label_populer,
        "skor" to R.string.label_skor, "terbaru" to R.string.urut_terbaru,
        "az" to 0)
    Column(Modifier.fillMaxSize().background(Hitam).statusBarsPadding()) {
        // Kolom cari: sudut lembut, garis tipis, tombol hapus berupa ikon.
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)
            .height(32.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFF1F1F1F))
            .padding(start = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Search, null, tint = Color(0xFFF7F7F7),
                modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(3.dp))
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (cari.isEmpty()) Text(stringResource(R.string.cari_placeholder), color = Color(0xFFABABAB),
                    fontSize = 14.sp, fontWeight = FontWeight.Bold)
                androidx.compose.foundation.text.BasicTextField(
                    cari, { cari = it }, singleLine = true,
                    textStyle = androidx.compose.ui.text.TextStyle(
                        color = Color(0xFFF7F7F7), fontSize = 14.sp,
                        fontWeight = FontWeight.Bold),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(Kuning),
                    modifier = Modifier.fillMaxWidth())
            }
            if (cari.isNotEmpty()) Box(Modifier.padding(end = 8.dp)
                .clickable { cari = "" }, contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Close, stringResource(R.string.hapus), tint = Color(0xFFF7F7F7),
                    modifier = Modifier.size(24.dp))
            }
        }
        // Tab genre pola REA Laftel: teks polos, garis bawah aktif 2dp.
        Box(Modifier.fillMaxWidth()) {
            LazyRow(Modifier.fillMaxWidth().height(44.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 9.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                items(tabGenre) { (g, labelRes) ->
                    val aktif = g == genre
                    Column(Modifier.fillMaxHeight().clickable(
                        interactionSource = null, indication = null) { genre = g }) {
                        Text(if (labelRes != 0) stringResource(labelRes) else g,
                            color = if (aktif) Color(0xFFF7F7F7) else Color(0xFFABABAB),
                            fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                            modifier = Modifier.padding(bottom = 6.dp))
                        Spacer(Modifier.weight(1f))
                        Box(Modifier.fillMaxWidth().height(2.dp)
                            .background(if (aktif) Kuning else Color.Transparent))
                    }
                }
            }
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(1.dp)
                .background(Color(0xFF1F1F1F)))
        }
        // Baris hasil sembunyi saat daftar digulir turun, dan langsung
        // muncul lagi begitu digulir balik (quick return).
        var tinggiKepala by remember { mutableIntStateOf(0) }
        var geser by remember { mutableFloatStateOf(0f) }
        val kisi = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
        // Disimpan supaya kembali dari Detail tidak melompat ke atas.
        var tandaFilter by rememberSaveable { mutableStateOf("$genre|$format|$urut|$cari") }
        LaunchedEffect(genre, format, urut, cari) {
            geser = 0f
            val tanda = "$genre|$format|$urut|$cari"
            if (tanda != tandaFilter) { tandaFilter = tanda; kisi.scrollToItem(0) }
        }
        val gulir = remember {
            object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
                override fun onPostScroll(
                    consumed: androidx.compose.ui.geometry.Offset,
                    available: androidx.compose.ui.geometry.Offset,
                    source: androidx.compose.ui.input.nestedscroll.NestedScrollSource
                ): androidx.compose.ui.geometry.Offset {
                    geser = (geser + consumed.y).coerceIn(-tinggiKepala.toFloat(), 0f)
                    return androidx.compose.ui.geometry.Offset.Zero
                }
            }
        }
        val tinggiDp = with(androidx.compose.ui.platform.LocalDensity.current) { tinggiKepala.toDp() }
        // clipToBounds: baris hilang tepat di garis bawah tab genre.
        Box(Modifier.fillMaxSize().clipToBounds().nestedScroll(gulir)) {
            LazyVerticalGrid(GridCells.Fixed(3), Modifier.fillMaxSize(), state = kisi,
                contentPadding = PaddingValues(16.dp, tinggiDp, 16.dp, 32.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                if (hasil.isEmpty()) item(key = "kosong", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                    Kosong(stringResource(R.string.tidak_ada_judul_cocok))
                }
                items(hasil, key = { it.id }) { j -> KartuCari(j) { onDetail(j) } }
            }
            Box(Modifier.fillMaxWidth().onSizeChanged { tinggiKepala = it.height }
                .graphicsLayer { translationY = geser }.background(Hitam)) {
            // Baris hasil + urutan teks polos pola REA Laftel, tanpa kapsul.
            // Format tidak ada di pola Laftel, jadi tidak ditampilkan di baris ini.
            Row(Modifier.fillMaxWidth()
                .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.hasil_jumlah, hasil.size), color = Color(0xFFABABAB), fontSize = 13.sp,
                    maxLines = 1, softWrap = false)
                Spacer(Modifier.weight(1f))
                if (filterAktif) {
                    Box(Modifier.clickable {
                        genre = ""; format = ""; urut = "populer" },
                        contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.Close, stringResource(R.string.reset_filter), tint = Color(0xFFABABAB),
                            modifier = Modifier.size(24.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                }
                PilMenu(
                    labelUrut[urut]?.takeIf { it != 0 }
                        ?.let { stringResource(it) } ?: "A-Z",
                    urut != "populer",
                    listOf("populer", "skor", "terbaru", "az"), urut,
                    { kode -> labelUrut[kode]?.takeIf { it != 0 }
                        ?.let { ctx.getString(it) } ?: "A-Z" }) { urut = it }
            }
            }
        }
    }
}

private val LEBAR_PIL = 104.dp

/** Pil filter ringkas: label + panah (berputar saat menu terbuka), kuning bila aktif. */
@Composable
private fun PilFilter(teks: String, aktif: Boolean, buka: Boolean, onKlik: () -> Unit) {
    val putar by androidx.compose.animation.core.animateFloatAsState(
        if (buka) 180f else 0f, androidx.compose.animation.core.tween(220), label = "panah")
    Row(Modifier.clickable { onKlik() }, verticalAlignment = Alignment.CenterVertically) {
        Text(teks, color = Color(0xFFABABAB), fontSize = 13.sp, maxLines = 1)
        Spacer(Modifier.width(7.dp))
        Icon(Icons.Filled.KeyboardArrowDown, null, tint = Color(0xFFABABAB),
            modifier = Modifier.size(16.dp).graphicsLayer { rotationZ = putar })
    }
}

/**
 * Pil + menu turun: menu selebar pil (104dp, sama untuk Format dan Populer), tepat di
 * bawah pil dan rata kiri-kanan dengannya; membesar halus (skala + pudar).
 */
@Composable
private fun PilMenu(teks: String, aktif: Boolean, pilihan: List<String>,
                    terpilih: String, label: (String) -> String, onPilih: (String) -> Unit) {
    var buka by remember { mutableStateOf(false) }
    val latar = Color(0xFF1C1C1F)
    Box {
        PilFilter(teks, aktif, buka) { buka = !buka }
        DropdownMenu(expanded = buka, onDismissRequest = { buka = false },
            offset = DpOffset(0.dp, 8.dp),
            modifier = Modifier.width(LEBAR_PIL),
            shape = RoundedCornerShape(16.dp), containerColor = latar,
            tonalElevation = 0.dp, shadowElevation = 16.dp,
            border = BorderStroke(1.dp, Garis)) {
            pilihan.forEachIndexed { i, p ->
                val on = p == terpilih
                DropdownMenuItem(
                    text = { Text(label(p), color = Putih, fontSize = 14.sp, maxLines = 1,
                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal) },
                    trailingIcon = if (on) ({ Icon(Icons.Filled.Check,
                        null, tint = Kuning, modifier = Modifier.size(16.dp)) }) else null,
                    modifier = Modifier.height(44.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    onClick = { onPilih(p); buka = false })
                if (i < pilihan.lastIndex)
                    Box(Modifier.fillMaxWidth().padding(horizontal = 10.dp)
                        .height(1.dp).background(Garis))
            }
        }
    }
}

/** Kartu hasil Cari: poster 2:3, lencana skor, judul 2 baris, tahun + format. */
@Composable
private fun KartuCari(j: Judul, onKlik: () -> Unit) {
    val lebarLayar = androidx.compose.ui.platform.LocalConfiguration
        .current.screenWidthDp
    val kerapatan = androidx.compose.ui.platform.LocalDensity.current.density
    // Grid 3 kolom bantalan 16+16 jarak 8+8: lebar kartu tepat,
    // decode tepat piksel tampil (cara lama dua pertiga dibuang).
    val lebarPx = ((lebarLayar - 48) / 3f * kerapatan)
        .toInt().coerceAtLeast(1)
    Column(Modifier.fillMaxWidth().clickable { onKlik() }) {
        Box(Modifier.fillMaxWidth().aspectRatio(124f / 176f)
            .clip(RoundedCornerShape(4.dp)).background(KremGelap)) {
            Gambar(j.poster, j.judul, Modifier.matchParentSize(),
                contentScale = ContentScale.Crop, cadangan = j.banner,
                lebarPx = lebarPx, tinggiPx = lebarPx * 176 / 124)
        }
        Spacer(Modifier.height(4.dp))
        Text(j.judul, color = Color(0xFFF7F7F7), fontSize = 14.sp,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

// ---------- Pustaka ----------
@Composable
fun LayarDaftarSaya(daftar: List<Judul>, tab: Int, onTab: (Int) -> Unit,
                    onDetail: (Judul) -> Unit,
                    onPutar: (Judul, Int) -> Unit,
                    onPutarOffline: (Judul,
                        com.animekit.app.data.ItemUnduhan) -> Unit =
                        { j, item -> onPutar(j, item.episode) }) {
    val ctx = LocalContext.current
    val favorit = remember { Simpanan.favorit(ctx) }
    val progres = remember(Simpanan.versiProgres) { Simpanan.progres(ctx) }
    val nilai = remember { Simpanan.semuaNilai(ctx) }
    val tabNama = listOf(R.string.terakhir_ditonton, R.string.daftar_saya,
        R.string.unduhan, R.string.dinilai)
    // Pager REA: geser antar tab + ketuk tab, garis aktif mengikuti.
    val pagerPustaka = rememberPagerState(initialPage = tab) { tabNama.size }
    val lingkupPustaka = rememberCoroutineScope()
    LaunchedEffect(pagerPustaka) {
        snapshotFlow { pagerPustaka.currentPage }.collect { onTab(it) }
    }
    Column(Modifier.fillMaxSize().background(Hitam).statusBarsPadding()) {
        // Pola REA Laftel Library: judul 16 bold tengah, padding 12.
        Text(stringResource(R.string.nav_pustaka), color = Putih, fontWeight = FontWeight.Bold, fontSize = 16.sp,
            textAlign = TextAlign.Center, maxLines = 1,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(Garis))
        // Tab REA: bar 44, teks 14 bold, jarak 24, garis aktif 2 selebar teks.
        LazyRow(Modifier.height(44.dp),
            contentPadding = PaddingValues(horizontal = 16.dp)) {
            items(tabNama.indices.toList()) { i ->
                val aktif = i == pagerPustaka.currentPage
                if (i > 0) Spacer(Modifier.width(24.dp))
                Column(Modifier.fillMaxHeight().width(IntrinsicSize.Max)
                    .clickable(interactionSource = null, indication = null) {
                        lingkupPustaka.launch { pagerPustaka.animateScrollToPage(i) } }
                    .padding(top = 9.dp),
                    verticalArrangement = Arrangement.SpaceBetween) {
                    Text(stringResource(tabNama[i]), color = if (aktif) Putih else Color(0xFFABABAB),
                        fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1,
                        modifier = Modifier.padding(bottom = 6.dp))
                    Box(Modifier.fillMaxWidth().height(2.dp)
                        .background(if (aktif) Kuning else Color.Transparent))
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Garis))
        HorizontalPager(pagerPustaka, Modifier.fillMaxSize()) { halamanTab ->
        Column(Modifier.fillMaxSize()) {
        when (halamanTab) {
            0 -> {
                // Judul yang sudah hilang dari katalog tidak dihitung dan
                // tidak meninggalkan sel kosong di kisi.
                val riwayat = progres.mapNotNull { p ->
                    daftar.firstOrNull { it.id == p.id }?.let { p to it } }
                Text(stringResource(R.string.seri_jumlah, riwayat.size), color = Color(0xFFABABAB), fontSize = 13.sp,
                    modifier = Modifier.padding(16.dp, 16.dp, 16.dp, 16.dp))
                if (riwayat.isEmpty())
                    Kosong(stringResource(R.string.belum_ada_tontonan))
                LazyVerticalGrid(GridCells.Fixed(2), Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, ruangBawah()),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    items(riwayat, key = { it.first.id }) { (p, j) ->
                        KartuMendatar(j, j.episodeLayak(p.episode),
                            if (p.durasi > 0) (p.posisi.toFloat() / p.durasi)
                                .coerceIn(0f, 1f) else 0f,
                            onPutar = { onPutar(j, j.episodeLayak(p.episode)) },
                            onDetail = { onDetail(j) })
                    }
                }
            }
            1 -> {
                val isi = daftar.filter { it.id in favorit }
                Text(stringResource(R.string.seri_jumlah, isi.size), color = Color(0xFFABABAB), fontSize = 13.sp,
                    modifier = Modifier.padding(16.dp, 16.dp, 16.dp, 16.dp))
                if (isi.isEmpty())
                    Kosong(stringResource(R.string.daftar_saya_kosong))
                LazyVerticalGrid(GridCells.Fixed(3), Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, ruangBawah()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    items(isi, key = { it.id }) { j ->
                        KartuPustaka(j) { onDetail(j) }
                    }
                }
            }
            2 -> LayarUnduhan(daftar, onPutarOffline, onDetail)
            else -> {
                val isi = daftar.filter { it.id in nilai }
                Text(stringResource(R.string.seri_jumlah, isi.size), color = Color(0xFFABABAB), fontSize = 13.sp,
                    modifier = Modifier.padding(16.dp, 16.dp, 16.dp, 16.dp))
                if (isi.isEmpty())
                    Kosong(stringResource(R.string.belum_ada_dinilai))
                // Dinilai REA: kisi 3 sama Daftar Saya + bintang 12 + angka 12 bold.
                LazyVerticalGrid(GridCells.Fixed(3), Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, ruangBawah()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    items(isi, key = { it.id }) { j ->
                        KartuPustaka(j, nilai = nilai[j.id] ?: 0) { onDetail(j) }
                    }
                }
            }
        }
        }
        }
    }
}

@Composable
private fun KartuMendatar(j: Judul, episode: Int, fraksi: Float,
                          onPutar: () -> Unit, onDetail: () -> Unit) {
    Column {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(4.dp)).background(KremGelap)
            .clickable { onPutar() }) {
            Gambar(j.banner.ifBlank { j.poster }, j.judul,
                Modifier.matchParentSize(), contentScale = ContentScale.Crop,
                cadangan = j.poster)
            Box(Modifier.align(Alignment.Center).size(40.dp).clip(CircleShape)
                .background(Color(0x99000000)), Alignment.Center) {
                Icon(Icons.Filled.PlayArrow, stringResource(R.string.putar), tint = Putih,
                    modifier = Modifier.size(24.dp))
            }
            // Kemajuan REA: inset 8 semua sisi bawah, tinggi 4, radius 16.
            Box(Modifier.align(Alignment.BottomStart)
                .padding(start = 8.dp, end = 8.dp, bottom = 8.dp)
                .fillMaxWidth().height(4.dp).clip(RoundedCornerShape(16.dp))
                .background(Color(0x66FFFFFF))) {
                Box(Modifier.fillMaxWidth(fraksi).height(4.dp)
                    .clip(RoundedCornerShape(16.dp)).background(Kuning))
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f).clickable { onPutar() }) {
                Text(j.judul, color = Putih, fontSize = 13.sp, maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(bottom = 2.dp))
                Text(labelEpisode(LocalContext.current, j.judul, episode), color = Putih,
                    fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
            Icon(Icons.Filled.Info, stringResource(R.string.detail), tint = Putih,
                modifier = Modifier.size(48.dp)
                    .clickable { onDetail() }.padding(12.dp))
        }
    }
}

@Composable
private fun Kosong(teks: String, unduhan: Boolean = false) {
    // Kosong REA: ikon 32 + teks 13 di tengah layar.
    Column(Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center) {
        Icon(if (unduhan) Icons.Filled.Download else Icons.Outlined.Inbox, null, tint = Color(0xFFABABAB),
            modifier = Modifier.size(32.dp))
        Spacer(Modifier.height(8.dp))
        Text(teks, color = Color(0xFFABABAB), fontSize = 13.sp, lineHeight = 19.5.sp,
            textAlign = TextAlign.Center)
    }
}

/** Kartu poster Pustaka REA: poster selebar kolom (112x159 di 384), radius 4, judul 14. */
@Composable
private fun KartuPustaka(j: Judul, nilai: Int? = null, onKlik: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable { onKlik() }) {
        Box(Modifier.fillMaxWidth().aspectRatio(112f / 159f)
            .clip(RoundedCornerShape(4.dp)).background(KremGelap)) {
            Gambar(j.poster, j.judul, Modifier.matchParentSize(),
                contentScale = ContentScale.Crop, cadangan = j.banner)
        }
        Spacer(Modifier.height(4.dp))
        Text(j.judul, color = Color(0xFFF7F7F7), fontSize = 14.sp,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (nilai != null) Row(Modifier.padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Star, null, tint = Kuning,
                modifier = Modifier.size(16.dp))
            Text(nilai.toString(), color = Kuning, fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 4.dp))
        }
    }
}

// ---------- Akun ----------

/**
 * Satu jalur tombol Google untuk Akun dan layar sambutan:
 * satu ketuk dulu, pemilih akun resmi sebagai cadangan di
 * lapisan data. Batal/gagal tampil jelas, tidak crash.
 */
@Composable
private fun aksiMasukGoogle(
    onBerhasil: (ProfilAkun) -> Unit,
): Pair<Boolean, () -> Unit> {
    val ctx = LocalContext.current
    val lingkup = rememberCoroutineScope()
    var sibuk by remember { mutableStateOf(false) }
    var galatRes by remember { mutableStateOf(0) }
    if (galatRes != 0) AlertDialog(
        onDismissRequest = { galatRes = 0 },
        title = { Text(stringResource(R.string.lanjut_google)) },
        text = { Text(stringResource(galatRes)) },
        confirmButton = {
            TextButton({ galatRes = 0 }) {
                Text(stringResource(R.string.tutup))
            }
        })
    val aksi: () -> Unit = {
        if (!sibuk) lingkup.launch {
            sibuk = true
            try {
                onBerhasil(MasukGoogle.masuk(ctx))
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: MasukGoogleException) {
                galatRes = when (e.galat) {
                    GalatMasukGoogle.BATAL -> R.string.masuk_google_batal
                    GalatMasukGoogle.TIDAK_ADA_AKUN ->
                        R.string.masuk_google_tidak_ada
                    GalatMasukGoogle.JARINGAN ->
                        R.string.masuk_google_jaringan
                    GalatMasukGoogle.KONFIGURASI ->
                        R.string.masuk_google_konfigurasi
                    GalatMasukGoogle.UMUM -> R.string.masuk_google_gagal
                }
            } catch (e: Exception) {
                galatRes = R.string.masuk_google_gagal
            } finally {
                sibuk = false
            }
        }
    }
    return sibuk to aksi
}

@Composable
fun LayarAkun(halamanState: androidx.compose.runtime.MutableState<String>,
              onDaftar: (Int) -> Unit) {
    val ctx = LocalContext.current
    var halaman by halamanState
    var tentang by remember { mutableStateOf(false) }
    var segera by remember { mutableStateOf(false) }
    var profil by remember { mutableStateOf(MasukGoogle.profil(ctx)) }
    var konfirmasiKeluar by remember { mutableStateOf(false) }
    val lingkupAkun = rememberCoroutineScope()
    DisposableEffect(Unit) {
        val lepas = MasukGoogle.amati(ctx) { profil = it }
        onDispose { lepas() }
    }
    val (sibukGoogle, masukGoogle) = aksiMasukGoogle {
        profil = it
        halaman = ""
    }
    if (konfirmasiKeluar) AlertDialog(
        onDismissRequest = { konfirmasiKeluar = false },
        title = { Text(stringResource(R.string.keluar_akun_judul)) },
        text = { Text(stringResource(R.string.keluar_akun_ket)) },
        confirmButton = {
            TextButton({
                konfirmasiKeluar = false
                lingkupAkun.launch {
                    MasukGoogle.keluar(ctx)
                    profil = null
                }
            }) { Text(stringResource(R.string.keluar_akun)) }
        },
        dismissButton = {
            TextButton({ konfirmasiKeluar = false }) {
                Text(stringResource(R.string.tutup))
            }
        })
    BackHandler(halaman.isNotEmpty()) { halaman = "" }
    if (tentang) AlertDialog(
        onDismissRequest = { tentang = false },
        title = { Text("Animekit 1.0.0") },
        text = { Text(stringResource(R.string.tentang_isi)) },
        confirmButton = { TextButton({ tentang = false }) { Text(stringResource(R.string.tutup)) } })
    if (segera) AlertDialog(
        onDismissRequest = { segera = false },
        title = { Text(stringResource(R.string.segera_hadir)) },
        text = { Text(stringResource(R.string.fitur_disiapkan)) },
        confirmButton = { TextButton({ segera = false }) { Text(stringResource(R.string.tutup)) } })
    if (halaman == "notifikasi") { LayarNotifikasi { halaman = "" }; return }
    if (halaman == "putar") { LayarPutarAkun { halaman = "" }; return }
    if (halaman == "unduhan") {
        LayarUnduhanAkun(onKembali = { halaman = "" },
            onBukaDaftar = { halaman = ""; onDaftar(2) }); return }
    if (halaman == "bahasa") { LayarBahasaAkun { halaman = "" }; return }
    if (halaman == "masuk") {
        LayarMasuk(
            onTutup = { halaman = "" },
            onSegera = { segera = true },
            onGoogle = masukGoogle,
            sibukGoogle = sibukGoogle,
        )
        return
    }
    LazyColumn(Modifier.fillMaxSize().background(Hitam).statusBarsPadding(),
        contentPadding = PaddingValues(top = 32.dp, bottom = ruangBawah())) { // +inset status = 56 REA
        item {
            val akun = profil
            if (akun == null) {
                Row(Modifier.fillMaxWidth().clickable { halaman = "masuk" }
                    .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(52.dp).clip(CircleShape).background(Color(0xFF505050)),
                        contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.Person, null, tint = TintaLembut,
                            modifier = Modifier.size(32.dp))
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(stringResource(R.string.masuk), color = Putih,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp, modifier = Modifier.weight(1f))
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Putih,
                        modifier = Modifier.size(16.dp))
                }
            } else {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(52.dp).clip(CircleShape).background(Color(0xFF505050)),
                        contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.Person, null, tint = TintaLembut,
                            modifier = Modifier.size(32.dp))
                        if (akun.avatar.isNotBlank()) AsyncImage(
                            model = akun.avatar,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.matchParentSize(),
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            akun.nama.ifBlank {
                                stringResource(R.string.akun_google)
                            },
                            color = Putih, fontWeight = FontWeight.Bold,
                            fontSize = 18.sp, maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (akun.email.isNotBlank()) Text(
                            akun.email, color = TintaLembut,
                            fontSize = 13.sp, maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
            Text(stringResource(R.string.pengaturan), color = Color(0xFF8A8A8A), fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 16.dp))
            Spacer(Modifier.height(8.dp))
        }
        item {
            if (profil != null) {
                BarisAkun(Icons.Filled.Logout,
                    stringResource(R.string.keluar_akun)) {
                    konfirmasiKeluar = true
                }
                Spacer(Modifier.height(12.dp))
                Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                    .height(1.dp).background(Garis))
                Spacer(Modifier.height(12.dp))
            }
            BarisAkun(Icons.Filled.Notifications, stringResource(R.string.notifikasi)) { halaman = "notifikasi" }
            BarisAkun(Icons.Filled.Download, stringResource(R.string.unduhan),
                com.animekit.app.data.formatUkuran(
                    com.animekit.app.data.PengelolaUnduhan
                        .totalTerpakai(ctx))) { halaman = "unduhan" }
            BarisAkun(Icons.Outlined.PlayCircleOutline, stringResource(R.string.putar)) { halaman = "putar" }
            BarisAkun(Icons.Filled.Language, stringResource(R.string.bahasa),
                namaBahasaSub(ctx, Simpanan.bahasaSub(ctx))) { halaman = "bahasa" }
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(1.dp)
                .background(Garis))
            Spacer(Modifier.height(12.dp))
            BarisAkun(Icons.Outlined.HelpOutline, stringResource(R.string.pusat_bantuan)) { tentang = true }
            BarisAkun(Icons.Outlined.HeadsetMic, stringResource(R.string.hubungi_kami)) { tentang = true }
            BarisAkun(Icons.Outlined.Description, stringResource(R.string.lisensi)) { tentang = true }
            BarisAkun(Icons.Outlined.PhoneAndroid, stringResource(R.string.versi), "1.0.0") { tentang = true }
        }
    }
}

@Composable
private fun LayarPutarAkun(onKembali: () -> Unit) {
    val ctx = LocalContext.current
    var otomatis by remember { mutableStateOf(Simpanan.pengaturan(ctx, "otomatis")) }
    var lewati by remember { mutableStateOf(Simpanan.pengaturan(ctx, "lewati", false)) }
    Column(Modifier.fillMaxSize().background(Hitam).statusBarsPadding()) {
        Box(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.kembali), tint = Putih,
                modifier = Modifier.align(Alignment.CenterStart)
                    .padding(start = 4.dp).size(48.dp).clickable { onKembali() }.padding(12.dp))
            Text(stringResource(R.string.putar), color = Putih, fontWeight = FontWeight.Bold,
                fontSize = 16.sp, lineHeight = 24.sp,
                modifier = Modifier.align(Alignment.Center))
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Garis))
        Spacer(Modifier.height(8.dp))
        BarisSaklarAkun(Icons.Filled.PlayArrow, stringResource(R.string.putar_otomatis_berikut),
            otomatis) { otomatis = it; Simpanan.ubahPengaturan(ctx, "otomatis", it) }
        BarisSaklarAkun(Icons.Filled.PlayArrow, stringResource(R.string.lewati_pembuka_otomatis), lewati) {
            lewati = it; Simpanan.ubahPengaturan(ctx, "lewati", it) }
    }
}

/**
 * Pengaturan bahasa global, tiga saklar terpisah:
 * Bahasa Aplikasi (jujur satu bahasa: Bahasa Indonesia),
 * Subtitel bawaan, dan Audio bawaan. Sekali atur berlaku
 * seterusnya dan sama dengan pilihan yang diingat pemutar.
 */
@Composable
private fun LayarBahasaAkun(onKembali: () -> Unit) {
    val ctx = LocalContext.current
    var aplikasi by remember {
        mutableStateOf(Simpanan.bahasaAplikasi(ctx)) }
    var sub by remember {
        mutableStateOf(Simpanan.pilihanBahasaSub(ctx)) }
    var audio by remember { mutableStateOf(Simpanan.bahasaAudio(ctx)) }
    Column(Modifier.fillMaxSize().background(Hitam).statusBarsPadding()
        .verticalScroll(rememberScrollState())) {
        Box(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack,
                androidx.compose.ui.res.stringResource(R.string.kembali),
                tint = Putih,
                modifier = Modifier.align(Alignment.CenterStart)
                    .padding(start = 4.dp).size(48.dp).clickable { onKembali() }.padding(12.dp))
            Text(androidx.compose.ui.res.stringResource(R.string.bahasa),
                color = Putih, fontWeight = FontWeight.Bold,
                fontSize = 16.sp, lineHeight = 24.sp,
                modifier = Modifier.align(Alignment.Center))
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Garis))
        Spacer(Modifier.height(16.dp))
        TajukBahasaAkun(androidx.compose.ui.res
            .stringResource(R.string.bahasa_aplikasi))
        // Set standar global ringkas, nama bahasa dalam
        // bahasanya sendiri. Bukan 63 bahasa CloudStream.
        listOf(
            "sistem" to null,
            "en" to "English",
            "id" to "Bahasa Indonesia",
            "es" to "Español",
            "pt" to "Português",
            "fr" to "Français",
            "de" to "Deutsch",
            "ja" to "日本語",
            "ko" to "한국어",
            "zh-Hans" to "中文（简体）",
            "hi" to "हिन्दी",
            "ar" to "العربية",
        ).forEach { (kode, namaSendiri) ->
            BarisPilihanBahasaAkun(
                namaSendiri ?: androidx.compose.ui.res
                    .stringResource(R.string.ikuti_sistem),
                aplikasi == kode) {
                if (aplikasi != kode) {
                    aplikasi = kode
                    Simpanan.ubahBahasaAplikasi(ctx, kode)
                    // Muat ulang layar dengan bahasa baru.
                    (ctx as? android.app.Activity)?.recreate()
                }
            }
        }
        Text(androidx.compose.ui.res
            .stringResource(R.string.bahasa_aplikasi_ket),
            color = Color(0xFFABABAB), fontSize = 13.sp,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        Spacer(Modifier.height(20.dp))
        TajukBahasaAkun(androidx.compose.ui.res
            .stringResource(R.string.subtitel_bawaan))
        BarisPilihanBahasaAkun(androidx.compose.ui.res
            .stringResource(R.string.ikuti_sistem), sub == "sistem") {
            sub = "sistem"; Simpanan.ubahBahasaSub(ctx, "sistem")
        }
        listOf("id", "en", "off").forEach { kode ->
            BarisPilihanBahasaAkun(
                when (kode) {
                    "id" -> androidx.compose.ui.res
                        .stringResource(R.string.bahasa_indonesia)
                    "en" -> androidx.compose.ui.res
                        .stringResource(R.string.inggris)
                    else -> androidx.compose.ui.res
                        .stringResource(R.string.mati)
                }, sub == kode) {
                sub = kode; Simpanan.ubahBahasaSub(ctx, kode)
            }
        }
        if (sub !in listOf("sistem", "id", "en", "off"))
            BarisPilihanBahasaAkun(namaBahasaSub(ctx, sub), true) { }
        Text(androidx.compose.ui.res
            .stringResource(R.string.subtitel_bawaan_ket),
            color = Color(0xFFABABAB), fontSize = 13.sp,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        Spacer(Modifier.height(20.dp))
        TajukBahasaAkun(androidx.compose.ui.res
            .stringResource(R.string.audio_bawaan))
        BarisPilihanBahasaAkun(androidx.compose.ui.res
            .stringResource(R.string.jepang), audio == "ja") {
            audio = "ja"; Simpanan.ubahBahasaAudio(ctx, "ja")
        }
        BarisPilihanBahasaAkun(androidx.compose.ui.res
            .stringResource(R.string.inggris), audio == "en") {
            audio = "en"; Simpanan.ubahBahasaAudio(ctx, "en")
        }
        Text(androidx.compose.ui.res
            .stringResource(R.string.audio_bawaan_ket),
            color = Color(0xFFABABAB), fontSize = 13.sp,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        Spacer(Modifier.height(24.dp))
    }
}

/**
 * Pengaturan unduhan: Wi-Fi saja, kualitas bawaan pilihan
 * penonton (tidak dikunci 720p), dan pemakaian ruang.
 */
@Composable
private fun LayarUnduhanAkun(onKembali: () -> Unit,
                             onBukaDaftar: () -> Unit) {
    val ctx = LocalContext.current
    var wifiSaja by remember {
        mutableStateOf(Simpanan.wifiSajaUnduhan(ctx)) }
    var kualitas by remember {
        mutableIntStateOf(Simpanan.kualitasUnduhan(ctx)) }
    var batasWifi by remember {
        mutableIntStateOf(Simpanan.batasKualitasJaringan(ctx, true)) }
    var batasSeluler by remember {
        mutableIntStateOf(Simpanan.batasKualitasJaringan(ctx, false)) }
    Column(Modifier.fillMaxSize().background(Hitam).statusBarsPadding()
        .verticalScroll(rememberScrollState())) {
        Box(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.kembali),
                tint = Putih,
                modifier = Modifier.align(Alignment.CenterStart)
                    .padding(start = 16.dp).size(24.dp)
                    .clickable { onKembali() })
            Text(stringResource(R.string.unduhan), color = Putih, fontWeight = FontWeight.Bold,
                fontSize = 16.sp, lineHeight = 24.sp,
                modifier = Modifier.align(Alignment.Center))
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Garis))
        Spacer(Modifier.height(8.dp))
        BarisSaklarAkun(Icons.Filled.Download,
            stringResource(R.string.unduh_wifi_saja_judul), wifiSaja) { v ->
            wifiSaja = v
            Simpanan.ubahWifiSajaUnduhan(ctx, v)
            if (!v) com.animekit.app.data.PengelolaUnduhan.daftar.value
                .filter { it.status ==
                    com.animekit.app.data.StatusUnduhan.TUNGGU_WIFI }
                .forEach {
                    com.animekit.app.data.PengelolaUnduhan
                        .lanjut(ctx, it.kunci)
                }
        }
        Text(stringResource(R.string.wifi_jeda_ket),
            color = Color(0xFFABABAB), fontSize = 13.sp,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        Spacer(Modifier.height(20.dp))
        TajukBahasaAkun(stringResource(R.string.kualitas_unduhan_bawaan))
        listOf(1080, 720, 480).forEach { k ->
            BarisPilihanBahasaAkun("${k}p", kualitas == k) {
                kualitas = k
                Simpanan.ubahKualitasUnduhan(ctx, k)
            }
        }
        Text(stringResource(R.string.kualitas_unduhan_ket),
            color = Color(0xFFABABAB), fontSize = 13.sp,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        Spacer(Modifier.height(20.dp))
        // Batas kualitas Otomatis per jaringan: manual di
        // pemutar tetap persis, batas ini hanya plafon
        // adaptif. Bawaan tanpa batas.
        TajukBahasaAkun(stringResource(R.string.batas_kualitas_otomatis))
        Text(stringResource(R.string.batas_wifi),
            color = Color(0xFFABABAB), fontSize = 13.sp,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        listOf(0, 1080, 720, 480).forEach { k ->
            BarisPilihanBahasaAkun(
                if (k == 0) stringResource(R.string.tanpa_batas)
                else "${k}p", batasWifi == k) {
                batasWifi = k
                Simpanan.ubahBatasKualitasJaringan(ctx, true, k)
            }
        }
        Text(stringResource(R.string.batas_seluler),
            color = Color(0xFFABABAB), fontSize = 13.sp,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        listOf(0, 1080, 720, 480).forEach { k ->
            BarisPilihanBahasaAkun(
                if (k == 0) stringResource(R.string.tanpa_batas)
                else "${k}p", batasSeluler == k) {
                batasSeluler = k
                Simpanan.ubahBatasKualitasJaringan(ctx, false, k)
            }
        }
        Text(stringResource(R.string.batas_kualitas_ket),
            color = Color(0xFFABABAB), fontSize = 13.sp,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        Spacer(Modifier.height(20.dp))
        TajukBahasaAkun(stringResource(R.string.penyimpanan))
        Text(stringResource(R.string.terpakai_ruang,
                com.animekit.app.data.formatUkuran(
                    com.animekit.app.data.PengelolaUnduhan.totalTerpakai(ctx)),
                com.animekit.app.data.formatUkuran(
                    com.animekit.app.data.PengelolaUnduhan.ruangKosong(ctx))),
            color = Putih, fontSize = 13.sp,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        Text(stringResource(R.string.tanpa_folder_ket),
            color = Color(0xFFABABAB), fontSize = 13.sp,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        Spacer(Modifier.height(8.dp))
        Column(Modifier.padding(horizontal = 16.dp)) {
            BarisFolderUnduhan()
        }
        Spacer(Modifier.height(16.dp))
        BarisAkun(Icons.Filled.Download, stringResource(R.string.lihat_daftar_unduhan)) {
            onBukaDaftar()
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun TajukBahasaAkun(teks: String) {
    Text(teks, color = Color(0xFF8A8A8A), fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
}

@Composable
private fun BarisPilihanBahasaAkun(teks: String, terpilih: Boolean,
                                   onKlik: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onKlik() }
        .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(teks, color = Putih, fontWeight = FontWeight.Bold,
            fontSize = 15.sp, modifier = Modifier.weight(1f))
        if (terpilih) Icon(Icons.Filled.Check, stringResource(R.string.terpilih), tint = Putih,
            modifier = Modifier.size(24.dp))
    }
}

// Logo Google (4 warna) dan Apple untuk tombol masuk.
private fun ikonMerek(nama: String, ukuran: Float,
                      bagian: List<Pair<String, Color>>): ImageVector =
    ImageVector.Builder(name = nama, defaultWidth = 24.dp, defaultHeight = 24.dp,
        viewportWidth = ukuran, viewportHeight = ukuran).apply {
        bagian.forEach { (data, warna) ->
            addPath(pathData = androidx.compose.ui.graphics.vector.addPathNodes(data),
                fill = androidx.compose.ui.graphics.SolidColor(warna))
        }
    }.build()

private val IkonGoogle = ikonMerek("Google", 48f, listOf(
    "M45.12 24.5c0-1.56-.14-3.06-.4-4.5H24v8.51h11.84c-.51 2.75-2.06 5.08-4.39 6.64v5.52h7.11c4.16-3.83 6.56-9.47 6.56-16.17z" to Color(0xFF4285F4),
    "M24 46c5.94 0 10.92-1.97 14.56-5.33l-7.11-5.52c-1.97 1.32-4.49 2.1-7.45 2.1-5.73 0-10.58-3.87-12.31-9.07H4.34v5.7C7.96 41.07 15.4 46 24 46z" to Color(0xFF34A853),
    "M11.69 28.18C11.25 26.86 11 25.45 11 24s.25-2.86.69-4.18v-5.7H4.34C2.85 17.09 2 20.45 2 24c0 3.55.85 6.91 2.34 9.88l7.35-5.7z" to Color(0xFFFBBC05),
    "M24 10.75c3.23 0 6.13 1.11 8.41 3.29l6.31-6.31C34.91 4.18 29.93 2 24 2 15.4 2 7.96 6.93 4.34 14.12l7.35 5.7c1.73-5.2 6.58-9.07 12.31-9.07z" to Color(0xFFEA4335)))

private val IkonApple = ikonMerek("Apple", 24f, listOf(
    "M12.152 6.896c-.948 0-2.415-1.078-3.96-1.04-2.04.027-3.91 1.183-4.961 3.014-2.117 3.675-.546 9.103 1.519 12.09 1.013 1.454 2.208 3.09 3.792 3.039 1.52-.065 2.09-.987 3.935-.987 1.831 0 2.35.987 3.96.948 1.637-.026 2.676-1.48 3.676-2.948 1.156-1.688 1.636-3.325 1.662-3.415-.039-.013-3.182-1.221-3.22-4.857-.026-3.04 2.48-4.494 2.597-4.559-1.429-2.09-3.623-2.324-4.39-2.376-2-.156-3.675 1.09-4.61 1.09zM15.53 3.83c.843-1.012 1.4-2.427 1.245-3.83-1.207.052-2.662.805-3.532 1.818-.78.896-1.454 2.338-1.273 3.714 1.338.104 2.715-.688 3.559-1.701" to Color.White))

/**
 * Video latar layar Masuk: campuran adegan fight tertanam di aplikasi,
 * bisu, berulang tanpa jeda, langsung bergerak sejak layar dibuka.
 * Decoder disiapkan sejak komposisi pertama; permukaan video tampil
 * seketika sesudah frame pertama tergambar. Penahan di bawahnya adalah
 * frame pertama video itu sendiri, jadi pertukarannya tidak terlihat:
 * tanpa poster diam yang disadari, tanpa kedip hitam. Berhenti saat
 * aplikasi ke latar dan dilepas saat layar ditutup.
 */
@Composable
private fun VideoLatarMasuk() {
    val ctx = LocalContext.current
    var bingkai by remember { mutableStateOf(false) }
    val player = remember {
        ExoPlayer.Builder(ctx).build().apply {
            volume = 0f
            repeatMode = Player.REPEAT_MODE_ONE
            setMediaItem(MediaItem.fromUri(UriAndroid.parse(
                "android.resource://" + ctx.packageName + "/" + R.raw.video)))
            addListener(object : Player.Listener {
                override fun onRenderedFirstFrame() { bingkai = true }
            })
            prepare()
            playWhenReady = true
        }
    }
    val pemilik = ctx as LifecycleOwner
    DisposableEffect(pemilik, player) {
        val pengamat = LifecycleEventObserver { _, peristiwa ->
            when (peristiwa) {
                Lifecycle.Event.ON_PAUSE -> player.pause()
                Lifecycle.Event.ON_RESUME -> player.play()
                else -> {}
            }
        }
        pemilik.lifecycle.addObserver(pengamat)
        onDispose {
            pemilik.lifecycle.removeObserver(pengamat)
            player.release()
        }
    }
    Box(Modifier.fillMaxSize().background(Hitam)) {
        androidx.compose.foundation.Image(
            painterResource(R.drawable.poster_masuk), null,
            Modifier.matchParentSize(), contentScale = ContentScale.Crop)
        AndroidView(factory = { c ->
            PlayerView(c).also { pv ->
                pv.useController = false
                pv.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                pv.setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                pv.player = player
            }
        }, update = { it.player = player },
            modifier = Modifier.matchParentSize()
                .graphicsLayer { alpha = if (bingkai) 1f else 0f })
    }
}

@Composable
private fun LayarMasuk(
    onTutup: () -> Unit,
    onSegera: () -> Unit,
    onGoogle: () -> Unit,
    sibukGoogle: Boolean = false,
    penuh: Boolean = false,
    latar: List<Judul>? = null,
) {
    // Latar: video campuran adegan memenuhi layar, makin gelap ke bawah
    // sampai hitam (pola etalase hidup); logo dan tombol diam di depan.
    Box(Modifier.fillMaxSize().background(Hitam)) {
        VideoLatarMasuk()
        Box(Modifier.matchParentSize().background(
            androidx.compose.ui.graphics.Brush.verticalGradient(
                0f to Color.Transparent, 0.42f to Color(0x33000000),
                0.58f to Color(0xB3000000), 0.72f to Hitam, 1f to Hitam)))
        Box(Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(8.dp)
            .size(48.dp).clip(CircleShape).clickable { onTutup() }, Alignment.Center) {
            Icon(Icons.Filled.Close, stringResource(R.string.tutup), tint = Putih, modifier = Modifier.size(24.dp))
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
            .then(if (penuh) Modifier.navigationBarsPadding() else Modifier)
            .padding(horizontal = 16.dp).padding(bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            TombolMasuk(stringResource(R.string.lanjut_email), Kuning, Hitam, onSegera,
                ikon = { Icon(Icons.Outlined.Email, null, tint = Hitam, modifier = Modifier.size(24.dp)) })
            Spacer(Modifier.height(15.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f).height(1.dp).background(Color(0xFF3A3A3E)))
                Text(stringResource(R.string.atau), color = Color(0xFFB4B4B9), fontSize = 15.sp,
                    modifier = Modifier.padding(horizontal = 14.dp))
                Box(Modifier.weight(1f).height(1.dp).background(Color(0xFF3A3A3E)))
            }
            Spacer(Modifier.height(15.dp))
            TombolMasuk(
                stringResource(
                    if (sibukGoogle) R.string.masuk_google_sibuk
                    else R.string.lanjut_google,
                ),
                Color(0xFF2E2E2E), Putih, onGoogle,
                ikon = {
                    androidx.compose.foundation.Image(
                        IkonGoogle, null, Modifier.size(22.dp))
                },
                aktif = !sibukGoogle,
            )
            Spacer(Modifier.height(15.dp))
            TombolMasuk(stringResource(R.string.lanjut_apple), Color(0xFF2E2E2E), Putih, onSegera,
                ikon = { androidx.compose.foundation.Image(IkonApple, null, Modifier.size(24.dp)) })
            Spacer(Modifier.height(20.dp))
            val garis = androidx.compose.ui.text.SpanStyle(
                textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline)
            val tSyaratAwal = stringResource(R.string.syarat_awal)
            val tKetentuan = stringResource(R.string.ketentuan)
            val tKebijakan = stringResource(R.string.kebijakan_privasi)
            Text(androidx.compose.ui.text.buildAnnotatedString {
                append(tSyaratAwal + "\n")
                withStyle(garis) { append(tKetentuan) }
                append(" & ")
                withStyle(garis) { append(tKebijakan) }
            }, color = TintaLembut, fontSize = 13.sp, lineHeight = 19.sp,
                textAlign = TextAlign.Center)
        }
    }
}

/** Layar Masuk yang tampil pertama kali sebelum Beranda (gaya Laftel). */
@Composable
fun LayarSambutan(katalog: List<Judul>?, onTutup: () -> Unit) {
    var segera by remember { mutableStateOf(false) }
    if (segera) AlertDialog(
        onDismissRequest = { segera = false },
        title = { Text(stringResource(R.string.segera_hadir)) },
        text = { Text(stringResource(R.string.fitur_disiapkan)) },
        confirmButton = { TextButton({ segera = false }) { Text(stringResource(R.string.tutup)) } })
    val (sibukGoogle, masukGoogle) = aksiMasukGoogle { onTutup() }
    LayarMasuk(
        onTutup = onTutup,
        onSegera = { segera = true },
        onGoogle = masukGoogle,
        sibukGoogle = sibukGoogle,
        penuh = true,
        latar = katalog,
    )
}

@Composable
private fun TombolMasuk(
    teks: String,
    latar: Color,
    tulisan: Color,
    onKlik: () -> Unit,
    ikon: @Composable () -> Unit = {},
    aktif: Boolean = true,
) {
    Box(Modifier.fillMaxWidth().height(45.dp).clip(RoundedCornerShape(8.dp))
        .background(latar)
        .clickable(enabled = aktif) { onKlik() }) {
        Box(Modifier.align(Alignment.CenterStart).padding(start = 20.dp)) { ikon() }
        Text(teks, color = tulisan, fontWeight = FontWeight.Bold, fontSize = 16.sp,
            modifier = Modifier.align(Alignment.Center))
    }
}

@Composable
private fun BarisAkun(ikon: ImageVector, teks: String, kanan: String? = null,
                      onKlik: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onKlik() }
        .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(ikon, null, tint = Putih, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(8.dp))
        Text(teks, color = Putih, fontWeight = FontWeight.Bold, fontSize = 14.sp,
            modifier = Modifier.weight(1f))
        if (kanan != null) Text(kanan, color = Color(0xFFABABAB), fontSize = 14.sp)
        Spacer(Modifier.width(4.dp))
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Putih,
            modifier = Modifier.size(16.dp))
    }
}

@Composable
private fun BarisSaklarAkun(ikon: ImageVector, teks: String, nilai: Boolean,
                            onUbah: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(ikon, null, tint = Putih, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(16.dp))
        Text(teks, color = Putih, fontWeight = FontWeight.Bold, fontSize = 15.sp,
            modifier = Modifier.weight(1f))
        Switch(nilai, onUbah, colors = SwitchDefaults.colors(
            checkedThumbColor = Hitam, checkedTrackColor = Putih,
            uncheckedThumbColor = TintaLembut, uncheckedTrackColor = KremGelap,
            uncheckedBorderColor = Garis))
    }
}

@Composable
private fun LayarNotifikasi(onKembali: () -> Unit) {
    val ctx = LocalContext.current
    var notif by remember { mutableStateOf(Simpanan.pengaturan(ctx, "notif", false)) }
    var acara by remember { mutableStateOf(Simpanan.pengaturan(ctx, "notifAcara", true)) }
    fun aturNotif(nilai: Boolean) {
        notif = nilai; Simpanan.ubahPengaturan(ctx, "notif", nilai)
        CekEpisode.atur(ctx, nilai)
    }
    fun bukaPengaturan() {
        runCatching {
            ctx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName))
        }
    }
    // Izin ditolak (termasuk permanen): arahkan ke pengaturan sistem.
    val izin = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()) { aturNotif(it); if (!it) bukaPengaturan() }
    Column(Modifier.fillMaxSize().background(Hitam).statusBarsPadding()) {
        Box(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.kembali), tint = Putih,
                modifier = Modifier.align(Alignment.CenterStart)
                    .padding(start = 4.dp).size(48.dp).clickable { onKembali() }.padding(12.dp))
            Text(stringResource(R.string.pengaturan_notifikasi), color = Putih, fontWeight = FontWeight.Bold,
                fontSize = 16.sp, lineHeight = 24.sp,
                modifier = Modifier.align(Alignment.Center))
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Garis))
        Column(Modifier.padding(horizontal = 16.dp)) {
            Spacer(Modifier.height(26.dp))
            Text(stringResource(R.string.izinkan_notifikasi_judul),
                color = Putih, fontWeight = FontWeight.ExtraBold, fontSize = 21.sp)
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.izinkan_notifikasi_ket),
                color = Color(0xFFC9C9CE), fontSize = 15.sp)
            Spacer(Modifier.height(18.dp))
            Box(Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(8.dp))
                .background(Kuning).clickable {
                    if (Build.VERSION.SDK_INT >= 33 && !notif)
                        izin.launch(Manifest.permission.POST_NOTIFICATIONS)
                    else bukaPengaturan()
                }, Alignment.Center) {
                Text(stringResource(R.string.ke_pengaturan), color = Hitam, fontWeight = FontWeight.Bold,
                    fontSize = 17.sp)
            }
            Spacer(Modifier.height(30.dp))
            BarisNotif(stringResource(R.string.pembaruan_konten),
                stringResource(R.string.pembaruan_konten_ket), notif) {
                if (it && Build.VERSION.SDK_INT >= 33)
                    izin.launch(Manifest.permission.POST_NOTIFICATIONS)
                else aturNotif(it)
            }
            Spacer(Modifier.height(26.dp))
            BarisNotif(stringResource(R.string.acara_manfaat),
                stringResource(R.string.acara_manfaat_ket), acara) {
                acara = it; Simpanan.ubahPengaturan(ctx, "notifAcara", it)
            }
        }
    }
}

@Composable
private fun BarisNotif(judul: String, ket: String, nilai: Boolean,
                       onUbah: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(judul, color = Color(0xFFC9C9CE), fontWeight = FontWeight.Bold,
                fontSize = 17.sp)
            Spacer(Modifier.height(5.dp))
            Text(ket, color = Color(0xFF9A9AA1), fontSize = 14.sp, lineHeight = 19.sp)
        }
        Spacer(Modifier.width(16.dp))
        Switch(nilai, onUbah, colors = SwitchDefaults.colors(
            checkedThumbColor = Hitam, checkedTrackColor = Putih,
            uncheckedThumbColor = TintaLembut, uncheckedTrackColor = KremGelap,
            uncheckedBorderColor = Garis))
    }
}




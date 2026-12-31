package com.animekit.app.ui

import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.Role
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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.compose.ui.graphics.asImageBitmap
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
import com.animekit.app.data.rapikanCari
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.LibraryAdd
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.HeadsetMic
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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

private val indeksCari = com.animekit.app.data.IndeksCari()
private var cariTersimpan: Pair<List<Any>, List<Judul>>? = null

// ---------- Cari ----------
@Composable
fun LayarJelajah(daftarMentah: List<Judul>, fokusCari: Boolean, onDetail: (Judul) -> Unit) {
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
        // Pilihan yang sudah dihapus kembali ke Populer.
        if (urut != "diperbarui") urut = "populer"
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
    val bahasaIndeks = java.util.Locale.getDefault().toLanguageTag()
    // Urutan "Baru diperbarui": diambil saat pilihan ini dipakai.
    val idDiperbarui by androidx.compose.runtime.produceState(
        emptyList<Int>(), urut) {
        if (urut == "diperbarui")
            value = ambilUrutanDiperbarui(ctx.applicationContext) { value = it }
    }
    val kueri = rapikanCari(cari)
    val riwayatSimpan = remember {
        ctx.getSharedPreferences("riwayat_cari", android.content.Context.MODE_PRIVATE) }
    var riwayat by remember { mutableStateOf(
        riwayatSimpan.getString("daftar", "").orEmpty().split("\n").filter { it.isNotBlank() }) }
    fun aturRiwayat(baru: List<String>) {
        riwayat = baru
        riwayatSimpan.edit().putString("daftar", baru.joinToString("\n")).apply()
    }
    fun catat() {
        val t = cari.trim()
        if (t.isNotEmpty()) aturRiwayat(
            (listOf(t) + riwayat.filter { !it.equals(t, true) }).take(8))
    }
    val fokus = androidx.compose.ui.platform.LocalFocusManager.current
    // Hasil terakhir disimpan di luar layar: pindah tab atau kembali
    // dari Detail langsung tampil tanpa dihitung ulang.
    val kunci = listOf(daftarMentah, bahasaIndeks, urut, idDiperbarui,
        kueri, genre, kodeFormat)
    var hasilHitung by remember { mutableStateOf(cariTersimpan?.second) }
    val hasil = hasilHitung.orEmpty()
    val filterAktif = genre.isNotEmpty() || format.isNotEmpty() || urut != "populer"
    val labelUrut = mapOf("populer" to R.string.label_populer,
        "diperbarui" to R.string.urut_diperbarui)
    Column(Modifier.fillMaxSize().background(Hitam).statusBarsPadding()) {
        // Kolom cari: sudut lembut, garis tipis, tombol hapus berupa ikon.
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)
            .height(36.dp).clip(CircleShape).background(Color(0xFF1F1F1F))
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
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        imeAction = androidx.compose.ui.text.input.ImeAction.Search),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                        onSearch = { catat(); fokus.clearFocus() }),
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
        if (kueri.isEmpty()) Box(Modifier.fillMaxWidth()) {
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
        var geser by rememberSaveable { mutableStateOf(0f) }
        val kisi = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
        // Disimpan supaya kembali dari Detail tidak melompat ke atas.
        var tandaFilter by rememberSaveable { mutableStateOf("$genre|$format|$urut|$cari") }
        // Indeks, urut, dan saring ±10 ribu judul di latar supaya
        // perpindahan halaman tidak tertahan.
        LaunchedEffect(kunci) {
            val simpanan = cariTersimpan
            val baru = if (simpanan?.first == kunci) simpanan.second
            else {
                // Urutan "diperbarui" belum tiba: tahan hasil lama.
                // Hanya bila bagian lain kunci sama: saringan/pencarian
                // yang berubah tetap dihitung walau id tidak pernah tiba.
                if (urut == "diperbarui" && idDiperbarui.isEmpty() &&
                    simpanan != null &&
                    simpanan.first.filterIndexed { i, _ -> i != 3 } ==
                        kunci.filterIndexed { i, _ -> i != 3 }) return@LaunchedEffect
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                    val daftar = daftarMentah.filter { !it.sembunyi }
                    val terurut = when (urut) {
                        // Di luar daftar itu: menurut urutan masuk katalog.
                        "diperbarui" -> {
                            val posisi = idDiperbarui.withIndex()
                                .associate { it.value to it.index }
                            daftar.sortedWith(compareBy<Judul> { posisi[it.id] ?: Int.MAX_VALUE }
                                .thenByDescending { it.urutanMasuk }
                                .thenByDescending { it.masukPadaMs })
                        }
                        // Katalog tidak punya angka popularitas: pakai penanda populer/tren.
                        else -> daftar.sortedWith(compareByDescending<Judul> { "populer" in it.baris }
                            .thenByDescending { "tren" in it.baris }.thenByDescending { it.skor })
                    }
                    // Indeks hanya dibuat saat benar-benar mencari.
                    val cocok = if (kueri.isEmpty()) terurut.filter {
                        cocokGenre(it) &&
                            (kodeFormat.isEmpty() || it.format.equals(kodeFormat, true))
                    } else {
                        val teks = indeksCari.perbarui(daftar, bahasaIndeks) { g ->
                            labelGenre(ctx, g) }
                        terurut.mapNotNull { j -> teks[j.id]?.skor(kueri)?.let { j to it } }
                            .sortedBy { it.second }.map { it.first }
                            .ifEmpty { terurut.filter { teks[it.id]?.mirip(kueri) == true } }
                    }
                    cocok.distinctBy { it.id }
                        // Entri katalog ganda persis (judul+tahun+format sama)
                        // tampil satu; musim berbeda tetap tampil semua.
                        .distinctBy { it.judul.lowercase() + "|" + it.tahun + "|" + it.format }
                }
            }
            cariTersimpan = kunci to baru
            val tanda = "$genre|$format|$urut|$cari"
            if (tanda != tandaFilter) {
                geser = 0f; tandaFilter = tanda; kisi.requestScrollToItem(0)
            }
            hasilHitung = baru
        }
        LaunchedEffect(kisi.isScrollInProgress) {
            if (kisi.isScrollInProgress) fokus.clearFocus()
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
        // clipToBounds: baris hilang tepat di garis bawah tab genre.
        // Kepala diukur dulu dalam frame yang sama, jadi poster
        // tidak tergambar di atas lalu loncat turun.
        androidx.compose.ui.layout.SubcomposeLayout(
            Modifier.fillMaxSize().clipToBounds().nestedScroll(gulir)) { batas ->
            val kepala = subcompose("kepala") {
            Box(Modifier.fillMaxWidth()
                .graphicsLayer { translationY = geser }.background(Hitam)) {
            Column {
            if (kueri.isEmpty() && riwayat.isNotEmpty()) {
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp)) {
                    Text(stringResource(R.string.cari_riwayat), color = Color(0xFFF7F7F7),
                        fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.weight(1f))
                    Text(stringResource(R.string.hapus), color = Color(0xFFABABAB), fontSize = 13.sp,
                        modifier = Modifier.clickable { aturRiwayat(emptyList()) })
                }
                LazyRow(Modifier.fillMaxWidth().padding(top = 8.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(riwayat) { t ->
                        Text(t, color = Color(0xFFF7F7F7), fontSize = 13.sp, maxLines = 1,
                            modifier = Modifier.clip(CircleShape).background(Color(0xFF1F1F1F))
                                .clickable { cari = t }
                                .padding(horizontal = 12.dp, vertical = 6.dp))
                    }
                }
            }
            // Baris hasil + urutan teks polos pola REA Laftel, tanpa kapsul.
            // Format tidak ada di pola Laftel, jadi tidak ditampilkan di baris ini.
            Row(Modifier.fillMaxWidth()
                .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(if (hasilHitung == null) ""
                    else stringResource(R.string.hasil_jumlah, hasil.size), color = Color(0xFFABABAB), fontSize = 13.sp,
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
                    stringResource(labelUrut[urut] ?: R.string.label_populer),
                    urut != "populer",
                    listOf("populer", "diperbarui"), urut,
                    { kode -> ctx.getString(
                        labelUrut[kode] ?: R.string.label_populer) }) { urut = it }
            }
            }
            }
            }.map { it.measure(batas.copy(minHeight = 0)) }
            val tinggi = kepala.maxOfOrNull { it.height } ?: 0
            tinggiKepala = tinggi
            val tinggiDp = tinggi.toDp()
            val isi = subcompose("isi") {
            LazyVerticalGrid(GridCells.Fixed(3), Modifier.fillMaxSize(), state = kisi,
                contentPadding = PaddingValues(16.dp, tinggiDp, 16.dp, 32.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                if (hasilHitung?.isEmpty() == true) item(key = "kosong", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                    Kosong(stringResource(R.string.tidak_ada_judul_cocok))
                }
                items(hasil, key = { it.id }) { j -> KartuCari(j, kueri) { catat(); onDetail(j) } }
            }
            }.map { it.measure(batas) }
            layout(batas.maxWidth, batas.maxHeight) {
                isi.forEach { it.place(0, 0) }
                kepala.forEach { it.place(0, 0) }
            }
        }
    }
}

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

/** Pil + lembar pilihan yang muncul dari bawah. */
@Composable
private fun PilMenu(teks: String, aktif: Boolean, pilihan: List<String>,
                    terpilih: String, label: (String) -> String, onPilih: (String) -> Unit) {
    var buka by remember { mutableStateOf(false) }
    PilFilter(teks, aktif, buka) { buka = true }
    if (buka) {
        val nama = pilihan.map(label)
        LembarPilihan(nama, label(terpilih),
            onPilih = { n -> onPilih(pilihan[nama.indexOf(n)]) },
            onTutup = { buka = false })
    }
}

/** Kartu hasil Cari: poster 2:3, lencana skor, judul 2 baris, tahun + format. */
@Composable
private fun KartuCari(j: Judul, kueri: String, onKlik: () -> Unit) {
    LaunchedEffect(j.id) {
        com.animekit.app.data.SinopsisPrefetch.antre(j)
    }
    val lebarLayar = androidx.compose.ui.platform.LocalConfiguration
        .current.screenWidthDp
    val kerapatan = androidx.compose.ui.platform.LocalDensity.current.density
    // Grid 3 kolom bantalan 16+16 jarak 8+8: lebar kartu tepat,
    // decode tepat piksel tampil (cara lama dua pertiga dibuang).
    val lebarPx = ((lebarLayar - 48) / 3f * kerapatan)
        .toInt().coerceAtLeast(1)
    Column(Modifier.fillMaxWidth().clickable { onKlik() }) {
        Box(Modifier.fillMaxWidth().aspectRatio(124f / 176f)
            .clip(RoundedCornerShape(12.dp)).background(KremGelap)) {
            Gambar(j.poster, j.judul, Modifier.matchParentSize(),
                contentScale = ContentScale.Crop, cadangan = j.banner,
                lebarPx = lebarPx, tinggiPx = lebarPx * 176 / 124)
        }
        Spacer(Modifier.height(4.dp))
        Text(sorot(j.judul, kueri), color = Color(0xFFF7F7F7), fontSize = 14.sp,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** Warnai bagian judul yang cocok dengan kata kunci. */
private fun sorot(judul: String, kueri: String) =
    androidx.compose.ui.text.buildAnnotatedString {
        append(judul)
        for (k in kueri.split(" ").filter { it.isNotEmpty() }) {
            var i = judul.indexOf(k, ignoreCase = true)
            while (i >= 0) {
                addStyle(androidx.compose.ui.text.SpanStyle(color = Color(0xFFFFC107)), i, i + k.length)
                i = judul.indexOf(k, i + k.length, ignoreCase = true)
            }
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
    // Dibaca ulang sepulang dari Detail (halaman ini tetap hidup).
    val tertutup = LocalTertutup.current
    val favorit = remember(tertutup) { Simpanan.favorit(ctx) }
    val progres = remember(Simpanan.versiProgres) { Simpanan.progres(ctx) }
    val nilai = remember(tertutup) { Simpanan.semuaNilai(ctx) }
    // Sekali lintasan katalog, bukan sekali per baris riwayat.
    val perId = remember(daftar, progres) {
        val dicari = progres.mapTo(HashSet()) { it.id }
        daftar.filter { it.id in dicari }.associateBy { it.id }
    }
    // Riwayat, Daftar Saya, dan Dinilai hanya tampil sesudah masuk.
    // Unduhan tetap terbuka supaya bisa ditonton tanpa akun.
    var profil by remember { mutableStateOf(MasukGoogle.profil(ctx)) }
    DisposableEffect(Unit) {
        val lepas = MasukGoogle.amati(ctx) { profil = it }
        onDispose { lepas() }
    }
    val (sibukGoogle, _) = aksiMasukGoogle { profil = it }
    // Sesudah berhasil masuk, tandanya dikosongkan supaya keluar akun
    // tidak membuka layar Masuk lagi.
    androidx.compose.runtime.LaunchedEffect(profil) {
        if (profil != null) masukDiPustaka = false }
    var segeraPustaka by remember { mutableStateOf(false) }
    if (segeraPustaka) LembarDialog(
        onDismissRequest = { segeraPustaka = false },
        title = { Text(stringResource(R.string.segera_hadir)) },
        text = { Text(stringResource(R.string.fitur_disiapkan)) },
        confirmButton = {
            TextButton({ segeraPustaka = false }) {
                Text(stringResource(R.string.tutup)) } })
    val tabNama = listOf(R.string.terakhir_ditonton, R.string.daftar_saya,
        R.string.unduhan, R.string.dinilai)
    // Pager REA: geser antar tab + ketuk tab, garis aktif mengikuti.
    val pagerPustaka = rememberPagerState(initialPage = tab) { tabNama.size }
    val lingkupPustaka = rememberCoroutineScope()
    LaunchedEffect(pagerPustaka) {
        snapshotFlow { pagerPustaka.currentPage }.collect { onTab(it) }
    }
    Column(Modifier.fillMaxSize().background(Hitam).statusBarsPadding()) {
        KepalaHalaman(stringResource(R.string.nav_pustaka))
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
        if (profil == null && halamanTab != 2)
            AjakanMasuk(sibukGoogle) { masukDiPustaka = true }
        else when (halamanTab) {
            0 -> {
                // Judul yang sudah hilang dari katalog tidak dihitung dan
                // tidak meninggalkan sel kosong di kisi.
                val riwayat = progres.mapNotNull { p ->
                    perId[p.id]?.let { p to it } }
                Text(stringResource(R.string.seri_jumlah, riwayat.size), color = Color(0xFFABABAB), fontSize = 13.sp,
                    modifier = Modifier.padding(16.dp, 16.dp, 16.dp, 16.dp))
                if (riwayat.isEmpty())
                    Kosong(stringResource(R.string.belum_ada_tontonan))
                LazyVerticalGrid(GridCells.Fixed(2), Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, ruangBawah()),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    items(riwayat, key = { it.first.id }) { (p, j) ->
                        // Riwayat tetap memuat tamat terakhir;
                        // klik lanjut ke target, atau putar
                        // ulang episode terakhir bila tamat.
                        val epRiwayat = com.animekit.app.data
                            .targetLanjut(j, p)?.episode
                            ?: j.episodeLayakAtauNull(p.episode)
                            ?: p.episode
                        KartuMendatar(j, epRiwayat,
                            if (p.durasi > 0) (p.posisi.toFloat() / p.durasi)
                                .coerceIn(0f, 1f) else 0f,
                            onPutar = { onPutar(j, epRiwayat) },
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
    androidx.compose.runtime.LaunchedEffect(j.id) {
        com.animekit.app.data.SinopsisPrefetch.antre(j)
    }
    Column {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(12.dp)).background(KremGelap)
            .clickable { onPutar() }) {
            UbinEpisode(j, episode, Modifier.matchParentSize(), 28)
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

/** Tampilan Pustaka saat belum masuk: ikon, ajakan, tombol. */
@Composable
private fun AjakanMasuk(sibuk: Boolean, onMasuk: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center) {
        Icon(Icons.Outlined.LibraryAdd, null, tint = Color(0xFFABABAB),
            modifier = Modifier.size(32.dp))
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.pustaka_ajakan_masuk),
            color = Color(0xFFABABAB), fontSize = 14.sp,
            textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        Box(Modifier.height(36.dp).clip(CircleShape)
            .background(Putih).clickable(enabled = !sibuk) { onMasuk() }
            .padding(horizontal = 24.dp), Alignment.Center) {
            if (sibuk) Pemuatan(warna = Hitam)
            else Text(stringResource(R.string.masuk_sekarang),
                color = Hitam, fontWeight = FontWeight.Bold,
                fontSize = 12.sp)
        }
    }
}

/** Kartu poster Pustaka REA: poster selebar kolom (112x159 di 384), radius 4, judul 14. */
@Composable
private fun KartuPustaka(j: Judul, nilai: Int? = null, onKlik: () -> Unit) {
    androidx.compose.runtime.LaunchedEffect(j.id) {
        com.animekit.app.data.SinopsisPrefetch.antre(j)
    }
    Column(Modifier.fillMaxWidth().clickable { onKlik() }) {
        Box(Modifier.fillMaxWidth().aspectRatio(112f / 159f)
            .clip(RoundedCornerShape(12.dp)).background(KremGelap)) {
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
    discord: Boolean = false,
    onBerhasil: (ProfilAkun) -> Unit,
): Pair<Boolean, () -> Unit> {
    val ctx = LocalContext.current
    val lingkup = rememberCoroutineScope()
    var sibuk by remember { mutableStateOf(false) }
    var galatRes by remember { mutableStateOf(0) }
    if (galatRes != 0) LembarDialog(
        onDismissRequest = { galatRes = 0 },
        title = { Text(stringResource(if (discord) R.string.lanjut_discord else R.string.lanjut_google)) },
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
                onBerhasil(if (discord) MasukGoogle.masukDiscord(ctx) else MasukGoogle.masuk(ctx))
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

/** Konfirmasi keluar akun. */
@Composable
private fun LembarKeluar(nama: String, email: String, foto: String,
                         onTutup: () -> Unit, onKeluar: () -> Unit) {
    val judul = stringResource(R.string.keluar_akun_judul)
    LembarDialog(
        onDismissRequest = onTutup,
        title = { Text(judul) },
        text = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).clip(CircleShape).background(Color(0xFF505050)),
                    contentAlignment = Alignment.Center) {
                    Text(nama.take(1).uppercase(), color = Putih, fontWeight = FontWeight.Bold)
                    if (foto.isNotBlank()) AsyncImage(model = foto, contentDescription = null,
                        contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(nama.ifBlank { stringResource(R.string.nama_pengguna) }, color = Putih,
                        fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1,
                        overflow = TextOverflow.Ellipsis)
                    if (email.isNotBlank()) Text(email, color = TintaLembut, fontSize = 12.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        },
        confirmButton = {
            TextButton(onKeluar) { Text(judul.trimEnd('?', '？', '؟')) }
        },
        dismissButton = {
            TextButton(onTutup) { Text(stringResource(R.string.batal)) }
        },
        bahaya = true)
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
    var dokumen by remember { mutableStateOf("") }
    var konfirmasiHapus by remember { mutableStateOf(false) }
    var sedangHapus by remember { mutableStateOf(false) }
    var pesanAkun by remember { mutableStateOf(0) }
    val lingkupAkun = rememberCoroutineScope()
    DisposableEffect(Unit) {
        val lepas = MasukGoogle.amati(ctx) { profil = it }
        onDispose { lepas() }
    }
    // Semua akun yang masuk masuk riwayat, sebelum sempat Keluar.
    LaunchedEffect(profil) {
        profil?.let { com.animekit.app.data.RiwayatAkun.catat(ctx, it) }
    }
    // Segarkan keadaan verifikasi saat tab Akun dibuka.
    LaunchedEffect(Unit) {
        com.animekit.app.data.MasukEmail.segarkan(ctx)
        profil = MasukGoogle.profil(ctx)
    }
    if (konfirmasiKeluar) LembarKeluar(
        nama = profil?.nama.orEmpty(), email = profil?.email.orEmpty(),
        foto = profil?.avatar.orEmpty(),
        onTutup = { konfirmasiKeluar = false },
        onKeluar = {
            konfirmasiKeluar = false
            lingkupAkun.launch {
                MasukGoogle.keluar(ctx)
                profil = null
            }
        })
    if (konfirmasiHapus) LembarHapusAkun(
        perluSandi = profil?.penyedia == "password",
        onTutup = { konfirmasiHapus = false },
        onHapus = { sandi ->
            konfirmasiHapus = false
            if (!sedangHapus) lingkupAkun.launch {
                sedangHapus = true
                try {
                    MasukGoogle.hapusAkun(ctx, sandi)
                    profil = null
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Batal memilih akun bukan galat: akun tetap utuh.
                    if ((e as? MasukGoogleException)?.galat != GalatMasukGoogle.BATAL)
                        pesanAkun = R.string.hapus_akun_gagal
                } finally {
                    sedangHapus = false
                }
            }
        })
    if (pesanAkun != 0) LembarDialog(
        onDismissRequest = { pesanAkun = 0 },
        title = { Text(stringResource(
            if (pesanAkun == R.string.hapus_akun_gagal) R.string.hapus_akun
            else R.string.masuk)) },
        text = { Text(stringResource(pesanAkun)) },
        confirmButton = {
            TextButton({ pesanAkun = 0 }) {
                Text(stringResource(R.string.tutup)) } })
    if (dokumen.isNotEmpty()) {
        LayarDokumen(dokumen) { dokumen = "" }
        return
    }
    BackHandler(halaman.isNotEmpty()) { halaman = "" }
    // Sesudah keluar/hapus akun, halaman kelola tidak relevan lagi.
    LaunchedEffect(profil == null, halaman) {
        if (profil == null && halaman == "kelola") halaman = ""
    }
    if (tentang) LembarDialog(
        onDismissRequest = { tentang = false },
        title = { Text(stringResource(R.string.hubungi_kami)) },
        // Hanya muncul bila tautan gagal dibuka: bisa disalin manual.
        text = { androidx.compose.foundation.text.selection.SelectionContainer {
            Text(com.animekit.app.data.DiscordKanal.UNDANGAN_BANTUAN) } },
        confirmButton = { TextButton({ tentang = false }) { Text(stringResource(R.string.tutup)) } })
    if (segera) LembarDialog(
        onDismissRequest = { segera = false },
        title = { Text(stringResource(R.string.segera_hadir)) },
        text = { Text(stringResource(R.string.fitur_disiapkan)) },
        confirmButton = { TextButton({ segera = false }) { Text(stringResource(R.string.tutup)) } })
    // Layar Masuk berupa lapisan di atas daftar ini, jadi isinya tetap.
    androidx.compose.animation.AnimatedContent(
        if (halaman == "masuk") "" else halaman,
        transitionSpec = { gantiHalaman() }, label = "akun") { sub ->
    when (sub) {
    "notifikasi" -> LayarNotifikasi { halaman = "" }
    "putar" -> LayarPutarAkun { halaman = "" }
    "unduhan" -> LayarUnduhanAkun(onKembali = { halaman = "" })
    "bahasa" -> LayarBahasaAkun { halaman = "" }
    "kelola" -> LayarKelolaAkun(
        profil = profil,
        onKembali = { halaman = "" },
        onKeluar = { konfirmasiKeluar = true },
        onHapus = { konfirmasiHapus = true })
    "premium" -> LayarPremium(onKembali = { halaman = "" },
        onMasuk = { halaman = "masuk" })
    else -> LazyColumn(Modifier.fillMaxSize().background(Hitam).statusBarsPadding(),
        contentPadding = PaddingValues(top = 32.dp, bottom = ruangBawah())) { // +inset status = 56 REA
        item {
            // Belum ada pembayaran: semua akun Gratis, Upgrade memberi tahu "segera".
            var premiumAktif by remember { mutableStateOf(
                com.animekit.app.data.Premium.cacheAktif(ctx)) }
            LaunchedEffect(profil?.email) {
                premiumAktif = com.animekit.app.data.SaweriaPremium
                    .muat(ctx).aktif }
            val akun = profil
            if (akun == null) {
                Row(Modifier.fillMaxWidth().clickable { halaman = "masuk" }
                    .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Image(painterResource(R.drawable.avatar_bawaan), null,
                        Modifier.size(52.dp).clip(CircleShape))
                    Spacer(Modifier.width(10.dp))
                    Text(stringResource(R.string.masuk), color = Putih,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp, modifier = Modifier.weight(1f))
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Putih,
                        modifier = Modifier.size(16.dp))
                }
            } else {
                Row(Modifier.fillMaxWidth().clickable { halaman = "kelola" }
                    .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    // Bingkai premium mengelilingi foto akun asli;
                    // tanpa foto memakai avatar bawaan.
                    AvatarBingkai(
                        if (premiumAktif) bingkaiTerpilih(ctx) else -1,
                        akun.avatar)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            akun.nama.ifBlank {
                                stringResource(R.string.nama_pengguna)
                            },
                            color = Putih, fontWeight = FontWeight.Bold,
                            fontSize = 18.sp, maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (tampilkanEmail(ctx) && akun.email.isNotBlank()) Text(
                            akun.email, color = TintaLembut, fontSize = 13.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        stringResource(R.string.kelola_akun), tint = Putih,
                        modifier = Modifier.size(16.dp))
                }
            }
            Spacer(Modifier.height(16.dp))
            KartuLangganan(vip = premiumAktif) { halaman = "premium" }
            Spacer(Modifier.height(24.dp))
            Text(stringResource(R.string.pengaturan), color = Color(0xFF8A8A8A), fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 16.dp))
            Spacer(Modifier.height(8.dp))
        }
        item {
            BarisAkun(stringResource(R.string.notifikasi)) { halaman = "notifikasi" }
            BarisAkun(stringResource(R.string.pemutaran)) { halaman = "putar" }
            val terpakai = com.animekit.app.data.PengelolaUnduhan.totalTerpakai(ctx)
            // Ukuran hanya tampil kalau sudah ada unduhan (tanpa "0 B").
            BarisAkun(stringResource(R.string.unduhan),
                if (terpakai > 0) com.animekit.app.data.formatUkuran(terpakai)
                else null) { halaman = "unduhan" }
            BarisAkun(stringResource(R.string.bahasa)) { halaman = "bahasa" }
            if (profil != null) {
                if (profil?.emailTerverifikasi == false) {
                    BarisAkun(
                        stringResource(R.string.email_belum_terverifikasi),
                        stringResource(R.string.kirim_ulang_verifikasi)) {
                        lingkupAkun.launch {
                            pesanAkun = try {
                                com.animekit.app.data.MasukEmail
                                    .kirimVerifikasi(ctx)
                                R.string.verifikasi_terkirim
                            } catch (e: Exception) {
                                com.animekit.app.data.MasukEmail
                                    .pesanGalat(e)
                            }
                        }
                    }
                }
            }
            // Tanpa garis: jarak antarbagian sama dengan di atas "Pengaturan".
            Spacer(Modifier.height(12.dp))
            // Judul bagian, gaya sama dengan "Pengaturan"; bukan tombol.
            Text(stringResource(R.string.pusat_bantuan), color = Color(0xFF8A8A8A), fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 16.dp))
            Spacer(Modifier.height(8.dp))
            BarisAkun(stringResource(R.string.hubungi_kami)) {
                // Chat admin di kanal #bantuan server Discord.
                val pesan = ctx.getString(R.string.pesan_bantuan)
                if (!com.animekit.app.data.DiscordKanal.buka(
                        ctx, pesan, R.string.pesan_discord_bantuan,
                        com.animekit.app.data.DiscordKanal.UNDANGAN_BANTUAN))
                    tentang = true
            }
            BarisAkun(stringResource(R.string.versi), com.animekit.app.BuildConfig.VERSION_NAME)
        }
    }
    }
    }
}

/** Kelola akun: email sesi, Keluar, dan Hapus akun di dasar layar. */
@Composable
private fun LayarKelolaAkun(profil: ProfilAkun?, onKembali: () -> Unit,
                            onKeluar: () -> Unit, onHapus: () -> Unit) {
    Column(Modifier.fillMaxSize().background(Hitam).statusBarsPadding()
        .padding(bottom = ruangBawah())) {
        // Ukuran kepala sama dengan KepalaHalaman, ditambah tombol kembali.
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).height(48.dp)
            .padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clip(CircleShape).clickable { onKembali() },
                Alignment.Center) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.kembali),
                    tint = Putih, modifier = Modifier.size(24.dp))
            }
            Spacer(Modifier.width(4.dp))
            Text(stringResource(R.string.kelola_akun), color = Putih,
                fontWeight = FontWeight.Bold, fontSize = 20.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Garis))
        val ctx = LocalContext.current
        val lain = remember(profil) {
            com.animekit.app.data.RiwayatAkun.daftar(ctx).filter { it.uid != profil?.uid }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(profil?.nama.orEmpty().ifBlank { stringResource(R.string.nama_pengguna) },
                color = Putih, fontWeight = FontWeight.Bold, fontSize = 18.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Column(Modifier.padding(horizontal = 16.dp, vertical = 20.dp)) {
            val discord = profil?.penyedia == "discord"
            Row(verticalAlignment = Alignment.CenterVertically) {
                IkonPenyedia(profil?.penyedia.orEmpty(), 28)
                Spacer(Modifier.width(8.dp))
                Text("Email", color = TintaLembut, fontSize = 13.sp)
            }
            Spacer(Modifier.height(6.dp))
            // Akun Discord bisa tanpa email: tampilkan nama.
            Text(profil?.email.orEmpty().ifBlank { if (discord) profil?.nama.orEmpty() else "-" },
                color = Putih, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(1.dp).background(Garis))
        Spacer(Modifier.height(8.dp))
        BarisAkun(stringResource(R.string.keluar_akun), onKlik = onKeluar)
        Spacer(Modifier.height(12.dp))
        Text(stringResource(R.string.riwayat_akun), color = Color(0xFF8A8A8A), fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 16.dp))
        Spacer(Modifier.height(8.dp))
        if (lain.isEmpty()) Text(stringResource(R.string.riwayat_akun_kosong),
            color = TintaLembut, fontSize = 13.sp,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        lain.forEach { akun ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                IkonPenyedia(akun.penyedia, 28)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(akun.nama.ifBlank { stringResource(R.string.nama_pengguna) },
                        color = Putih, fontWeight = FontWeight.Bold, fontSize = 14.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (akun.penyedia != "discord" && akun.email.isNotBlank()) Text(akun.email, color = TintaLembut,
                        fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        }
        Box(Modifier.align(Alignment.CenterHorizontally).clickable { onHapus() }
            .heightIn(min = 48.dp).padding(horizontal = 16.dp), Alignment.Center) {
            Text(stringResource(R.string.hapus_akun), color = Color(0xFFD93A3F), fontSize = 14.sp,
                textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline)
        }
        Spacer(Modifier.height(16.dp))
    }
}

/** Ikon cara masuk (Google, Discord, atau email) dalam lingkaran. */
@Composable
private fun IkonPenyedia(penyedia: String, ukuran: Int) {
    Box(Modifier.size(ukuran.dp).clip(CircleShape).background(Color(0xFF1F1F1F)),
        Alignment.Center) {
        val isi = Modifier.size((ukuran / 2).dp)
        when (penyedia) {
            "google.com" -> Image(IkonGoogle, "Google", isi)
            "discord" -> Image(painterResource(R.drawable.logo_discord), "Discord", isi)
            else -> Icon(Icons.Outlined.Email, "Email", tint = Putih, modifier = isi)
        }
    }
}

/** Konfirmasi hapus akun; akun email wajib mengisi kata sandi. */
@Composable
private fun LembarHapusAkun(perluSandi: Boolean, onTutup: () -> Unit,
                            onHapus: (String?) -> Unit) {
    var sandi by remember { mutableStateOf("") }
    LembarDialog(
        onDismissRequest = onTutup,
        title = { Text(stringResource(R.string.hapus_akun_judul)) },
        text = {
            Column {
                Text(stringResource(R.string.hapus_akun_ket))
                if (perluSandi) {
                    Spacer(Modifier.height(12.dp))
                    Text(stringResource(R.string.hapus_akun_sandi))
                    Spacer(Modifier.height(8.dp))
                    androidx.compose.foundation.text.BasicTextField(
                        sandi, { sandi = it }, singleLine = true,
                        textStyle = androidx.compose.ui.text.TextStyle(
                            color = Putih, fontSize = 14.sp),
                        cursorBrush = androidx.compose.ui.graphics.SolidColor(Putih),
                        visualTransformation =
                            androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                            .border(1.dp, TintaLembut, RoundedCornerShape(8.dp))
                            .padding(12.dp))
                }
            }
        },
        confirmButton = {
            TextButton({
                if (!perluSandi) onHapus(null)
                else if (sandi.isNotEmpty()) onHapus(sandi)
            }) { Text(stringResource(R.string.hapus_akun)) }
        },
        dismissButton = {
            TextButton(onTutup) { Text(stringResource(R.string.batal)) }
        },
        bahaya = true)
}

@Composable
private fun LayarPutarAkun(onKembali: () -> Unit) {
    val ctx = LocalContext.current
    var pip by remember { mutableStateOf(Simpanan.pengaturan(ctx, "pip", false)) }
    var otomatis by remember { mutableStateOf(Simpanan.pengaturan(ctx, "otomatis")) }
    var lewati by remember { mutableStateOf(Simpanan.pengaturan(ctx, "lewati", false)) }
    var batasWifi by remember {
        mutableIntStateOf(Simpanan.batasKualitasJaringan(ctx, true)) }
    var batasSeluler by remember {
        mutableIntStateOf(Simpanan.batasKualitasJaringan(ctx, false)) }
    var buka by remember { mutableStateOf("") }
    val otomatisTeks = stringResource(R.string.otomatis)
    fun namaKualitas(k: Int) = if (k == 0) otomatisTeks else "${k}p"
    val opsiBatas = listOf(0, 1080, 720, 480, 360).map { it to namaKualitas(it) }
    val tutup = { buka = "" }
    var lompat by remember { mutableIntStateOf(Simpanan.detikKetukGanda(ctx)) }
    val opsiLompat = listOf(5, 10, 15, 30).map { it to stringResource(R.string.nilai_detik, it) }
    when (buka) {
        "lompat" -> {
            LayarPilihan(stringResource(R.string.ketuk_ganda),
                opsiLompat, lompat, tutup) {
                lompat = it
                Simpanan.ubahDetikKetukGanda(ctx, it)
            }
            return
        }
        "wifi" -> {
            LayarPilihan(stringResource(R.string.kualitas_di_wifi),
                opsiBatas, batasWifi, tutup) {
                batasWifi = it
                Simpanan.ubahBatasKualitasJaringan(ctx, true, it)
            }
            return
        }
        "seluler" -> {
            LayarPilihan(stringResource(R.string.kualitas_di_seluler),
                opsiBatas, batasSeluler, tutup) {
                batasSeluler = it
                Simpanan.ubahBatasKualitasJaringan(ctx, false, it)
            }
            return
        }
    }
    Column(Modifier.fillMaxSize().background(Hitam).statusBarsPadding()
        .verticalScroll(rememberScrollState())) {
        KepalaHalaman(stringResource(R.string.pemutaran))
        Spacer(Modifier.height(8.dp))
        TajukBahasaAkun(stringResource(R.string.kualitas_streaming))
        BarisRingkas(stringResource(R.string.kualitas_di_seluler),
            namaKualitas(batasSeluler)) { buka = "seluler" }
        BarisRingkas(stringResource(R.string.kualitas_di_wifi),
            namaKualitas(batasWifi)) { buka = "wifi" }
        PemisahPutar()
        TajukBahasaAkun(stringResource(R.string.otomatisasi))
        BarisSaklarAkun(stringResource(R.string.putar_berikut_otomatis), otomatis) {
            otomatis = it; Simpanan.ubahPengaturan(ctx, "otomatis", it) }
        BarisSaklarAkun(stringResource(R.string.lewati_op_ed), lewati) {
            lewati = it; Simpanan.ubahPengaturan(ctx, "lewati", it) }
        PemisahPutar()
        TajukBahasaAkun(stringResource(R.string.kontrol_pemutar))
        BarisRingkas(stringResource(R.string.ketuk_ganda),
            stringResource(R.string.nilai_detik, lompat)) { buka = "lompat" }
        BarisSaklarAkun(stringResource(R.string.mode_pip), pip) {
            pip = it; Simpanan.ubahPengaturan(ctx, "pip", it) }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun PemisahPutar() {
    Spacer(Modifier.height(12.dp))
    Box(Modifier.fillMaxWidth().height(1.dp).background(Garis))
    Spacer(Modifier.height(12.dp))
}

/**
 * Pengaturan bahasa global: Aplikasi dan Terjemahkan
 * (subtitel). Sekali atur berlaku seterusnya. Audio dipilih
 * di pemutar.
 */
@Composable
private fun LayarBahasaAkun(onKembali: () -> Unit) {
    val ctx = LocalContext.current
    var aplikasi by remember {
        mutableStateOf(Simpanan.pilihanBahasaAplikasi(ctx)) }
    val gulir = rememberScrollState()
    // Nama bahasa dalam bahasanya sendiri.
    val bahasaTersedia = listOf(
        "sistem" to stringResource(R.string.otomatis),
        "en" to "English",
        "id" to "Indonesia",
        "es" to "Español",
        "pt" to "Português",
        "fr" to "Français",
        "de" to "Deutsch",
        "ja" to "日本語",
        "ko" to "한국어",
        "zh-Hans" to "中文（简体）",
        "hi" to "हिन्दी",
        "ar" to "العربية",
    )
    Column(Modifier.fillMaxSize().background(Hitam).statusBarsPadding()
        .verticalScroll(gulir)) {
        KepalaHalaman(stringResource(R.string.bahasa))
        Spacer(Modifier.height(8.dp))
        bahasaTersedia.forEach { (kode, nama) ->
            BarisPilihanBahasaAkun(nama, kode == aplikasi) {
                if (aplikasi != kode) {
                    aplikasi = kode
                    Simpanan.ubahBahasaAplikasi(ctx, kode)
                    // Subtitel otomatis mengikuti bahasa pilihan.
                    Simpanan.ubahBahasaSub(ctx, "sistem")
                    // Teks berganti di tempat, layar tidak dimuat ulang.
                    (ctx as? com.animekit.app.MainActivity)?.terapkanBahasa()
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

/** Kepala halaman seragam: judul di kiri atas, tanpa tombol
 *  panah. Kembali lewat tombol/geser kembali HP (BackHandler). */
@Composable
internal fun KepalaHalaman(judul: String) {
    Box(Modifier.fillMaxWidth().padding(vertical = 4.dp).height(48.dp)
        .padding(horizontal = 16.dp), Alignment.CenterStart) {
        Text(judul, color = Putih, fontWeight = FontWeight.Bold,
            fontSize = 20.sp, lineHeight = 30.sp, maxLines = 1,
            overflow = TextOverflow.Ellipsis)
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(Garis))
}

/** Satu baris pengaturan: judul, nilai terpilih, panah. */
@Composable
private fun BarisRingkas(judul: String, nilai: String, onKlik: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onKlik() }
        .heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(judul, color = Putih, fontWeight = FontWeight.Bold,
            fontSize = 14.sp, modifier = Modifier.weight(1f))
        Text(nilai, color = Color(0xFFABABAB), fontSize = 14.sp,
            modifier = Modifier.padding(start = 12.dp))
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null,
            tint = Color(0xFFABABAB),
            modifier = Modifier.padding(start = 4.dp).size(16.dp))
    }
}

/** Daftar pilihan penuh; memilih satu langsung kembali. */
@Composable
private fun <T> LayarPilihan(judul: String, opsi: List<Pair<T, String>>,
                             terpilih: T, onKembali: () -> Unit,
                             onPilih: (T) -> Unit) {
    BackHandler { onKembali() }
    Column(Modifier.fillMaxSize().background(Hitam).statusBarsPadding()
        .verticalScroll(rememberScrollState())) {
        KepalaHalaman(judul)
        Spacer(Modifier.height(8.dp))
        opsi.forEach { (kode, nama) ->
            BarisPilihanBahasaAkun(nama, kode == terpilih) {
                onKembali(); onPilih(kode)
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

/**
 * Pengaturan unduhan: Wi-Fi saja, kualitas bawaan pilihan
 * penonton (tidak dikunci 720p), dan pemakaian ruang.
 */
@Composable
private fun LayarUnduhanAkun(onKembali: () -> Unit) {
    val ctx = LocalContext.current
    var kualitas by remember {
        mutableIntStateOf(Simpanan.kualitasUnduhan(ctx)) }
    var buka by remember { mutableStateOf("") }
    val gulir = rememberScrollState()
    val tutup = { buka = "" }
    when (buka) {
        "kualitas" -> {
            LayarPilihan(stringResource(R.string.kualitas_unduhan_bawaan),
                listOf(1080, 720, 480, 360).map { it to "${it}p" },
                kualitas, tutup) {
                kualitas = it; Simpanan.ubahKualitasUnduhan(ctx, it)
            }
            return
        }
    }
    Column(Modifier.fillMaxSize().background(Hitam).statusBarsPadding()
        .verticalScroll(gulir)) {
        KepalaHalaman(stringResource(R.string.unduhan))
        Spacer(Modifier.height(8.dp))
        BarisRingkas(stringResource(R.string.kualitas_unduhan_bawaan),
            "${kualitas}p") { buka = "kualitas" }
        Column(Modifier.padding(horizontal = 16.dp)) {
            BarisFolderUnduhan()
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
        .heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(teks, color = Putih, fontWeight = FontWeight.Bold,
            fontSize = 14.sp, modifier = Modifier.weight(1f))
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
private fun VideoLatarMasuk(aktif: Boolean) {
    // Pemutar video disiapkan sesudah halaman selesai memudar masuk,
    // dan dilepas saat mulai keluar. Poster tampil sementara itu.
    var siap by remember { mutableStateOf(false) }
    LaunchedEffect(aktif) {
        siap = false
        if (aktif) {
            kotlinx.coroutines.delay(170)
            siap = true
        }
    }
    Box(Modifier.fillMaxSize().background(Hitam)) {
        androidx.compose.foundation.Image(
            painterResource(R.drawable.poster_masuk), null,
            Modifier.matchParentSize(), contentScale = ContentScale.Crop)
        if (siap) IsiVideoMasuk()
    }
}

@Composable
private fun IsiVideoMasuk() {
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
    Box(Modifier.fillMaxSize()) {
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

/** Layar Masuk di Pustaka sedang terbuka. Dibaca Aplikasi.kt untuk
 *  menyembunyikan bar navigasi pada bingkai yang sama. */
internal var masukDiPustaka by mutableStateOf(false)

/** Layar Masuk sebagai lapisan pudar 150 ms; dipasang Aplikasi.kt. */
@Composable
internal fun LapisanMasuk(tampil: Boolean, onTutup: () -> Unit) {
    var segera by remember { mutableStateOf(false) }
    val (sibukGoogle, masukGoogle) = aksiMasukGoogle { onTutup() }
    val (sibukDiscord, masukDiscord) = aksiMasukGoogle(discord = true) { onTutup() }
    if (segera) LembarDialog(
        onDismissRequest = { segera = false },
        title = { Text(stringResource(R.string.segera_hadir)) },
        text = { Text(stringResource(R.string.fitur_disiapkan)) },
        confirmButton = {
            TextButton({ segera = false }) {
                Text(stringResource(R.string.tutup)) } })
    androidx.compose.animation.AnimatedVisibility(tampil,
        enter = masukZoom(), exit = keluarZoom()) {
        // Dipasang sebelum isi: penangan kembali milik isi menang.
        BackHandler(tampil) { onTutup() }
        Box(Modifier.fillMaxSize()
            // Sentuhan tidak tembus ke halaman di bawah.
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) awaitPointerEvent() } }) {
            LayarMasuk(
                onTutup = onTutup,
                onSegera = { segera = true },
                onGoogle = masukGoogle,
                sibukGoogle = sibukGoogle,
                onDiscord = masukDiscord,
                sibukDiscord = sibukDiscord,
                penuh = true,
                videoAktif = tampil,
            )
        }
    }
}

@Composable
private fun LayarMasuk(
    onTutup: () -> Unit,
    onSegera: () -> Unit,
    onGoogle: () -> Unit,
    sibukGoogle: Boolean = false,
    onDiscord: () -> Unit = {},
    sibukDiscord: Boolean = false,
    penuh: Boolean = false,
    latar: List<Judul>? = null,
    videoAktif: Boolean = true,
) {
    var lewatEmail by androidx.compose.runtime.saveable.rememberSaveable {
        mutableStateOf(false) }
    var dokumen by remember { mutableStateOf("") }
    if (dokumen.isNotEmpty()) {
        LayarDokumen(dokumen) { dokumen = "" }
        return
    }
    if (lewatEmail) {
        LayarMasukEmail(onKembali = { lewatEmail = false }, onBerhasil = onTutup)
        return
    }
    // Latar: video campuran adegan memenuhi layar, makin gelap ke bawah
    // sampai hitam (pola etalase hidup); logo dan tombol diam di depan.
    Box(Modifier.fillMaxSize().background(Hitam)) {
        VideoLatarMasuk(videoAktif)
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
            TombolMasuk(stringResource(R.string.lanjut_email), Kuning, Hitam, { lewatEmail = true },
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
                stringResource(R.string.lanjut_google),
                Color(0xFF2E2E2E), Putih, onGoogle,
                ikon = {
                    androidx.compose.foundation.Image(
                        IkonGoogle, null, Modifier.size(22.dp))
                },
                sibuk = sibukGoogle,
            )
            Spacer(Modifier.height(15.dp))
            TombolMasuk(stringResource(R.string.lanjut_discord), Color(0xFF2E2E2E), Putih, onDiscord, sibuk = sibukDiscord,
                ikon = { androidx.compose.foundation.Image(
                    painterResource(R.drawable.logo_discord), null, Modifier.size(24.dp)) })
            Spacer(Modifier.height(20.dp))
            val garis = androidx.compose.ui.text.SpanStyle(
                textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline)
            val tSyaratAwal = stringResource(R.string.syarat_awal)
            val tKetentuan = stringResource(R.string.ketentuan)
            val tKebijakan = stringResource(R.string.kebijakan_privasi)
            val teksSyarat = androidx.compose.ui.text.buildAnnotatedString {
                append(tSyaratAwal + "\n")
                pushStringAnnotation("dokumen", "ketentuan")
                withStyle(garis) { append(tKetentuan) }
                pop()
                append(" & ")
                pushStringAnnotation("dokumen", "privasi")
                withStyle(garis) { append(tKebijakan) }
                pop()
            }
            androidx.compose.foundation.text.ClickableText(
                teksSyarat,
                style = androidx.compose.ui.text.TextStyle(
                    color = TintaLembut, fontSize = 13.sp,
                    lineHeight = 19.sp, textAlign = TextAlign.Center),
            ) { posisi ->
                teksSyarat.getStringAnnotations("dokumen", posisi, posisi)
                    .firstOrNull()?.let { dokumen = it.item }
            }
        }
    }
}

/** Layar Masuk yang tampil pertama kali sebelum Beranda (gaya Laftel). */
@Composable
fun LayarSambutan(katalog: List<Judul>?, onTutup: () -> Unit) {
    var segera by remember { mutableStateOf(false) }
    if (segera) LembarDialog(
        onDismissRequest = { segera = false },
        title = { Text(stringResource(R.string.segera_hadir)) },
        text = { Text(stringResource(R.string.fitur_disiapkan)) },
        confirmButton = { TextButton({ segera = false }) { Text(stringResource(R.string.tutup)) } })
    val (sibukGoogle, masukGoogle) = aksiMasukGoogle { onTutup() }
    val (sibukDiscord, masukDiscord) = aksiMasukGoogle(discord = true) { onTutup() }
    LayarMasuk(
        onTutup = onTutup,
        onSegera = { segera = true },
        onGoogle = masukGoogle,
        sibukGoogle = sibukGoogle,
        onDiscord = masukDiscord,
        sibukDiscord = sibukDiscord,
        penuh = true,
        latar = katalog,
    )
}

@Composable
internal fun TombolMasuk(
    teks: String,
    latar: Color,
    tulisan: Color,
    onKlik: () -> Unit,
    ikon: @Composable () -> Unit = {},
    aktif: Boolean = true,
    sibuk: Boolean = false,
) {
    Box(Modifier.fillMaxWidth().height(36.dp).clip(CircleShape)
        .background(latar)
        .clickable(enabled = aktif && !sibuk) { onKlik() }) {
        Box(Modifier.align(Alignment.CenterStart).padding(start = 20.dp)) { ikon() }
        if (sibuk) Pemuatan(Modifier.align(Alignment.Center), warna = tulisan)
        else Text(teks, color = tulisan, fontWeight = FontWeight.Bold, fontSize = 12.sp,
            modifier = Modifier.align(Alignment.Center))
    }
}

/** Banner status akun bergradasi biru ikon; akun Gratis bisa diketuk untuk upgrade. */
@Composable
private fun KartuLangganan(vip: Boolean, onUpgrade: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).heightIn(min = 56.dp)
        .clip(RoundedCornerShape(8.dp))
        .background(Brush.horizontalGradient(
            listOf(Color(0xFF2A6FB0), BiruTua, Color(0xFF45AEE0))))
        .clickable(enabled = !vip, role = Role.Button) { onUpgrade() }
        .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(if (vip) R.string.status_vip else R.string.status_gratis),
            color = Putih, fontSize = if (vip) 14.sp else 12.sp,
            fontWeight = if (vip) FontWeight.Bold else FontWeight.Medium,
            modifier = Modifier.weight(1f).padding(end = 12.dp))
        if (vip) {
            Icon(Icons.Filled.CheckCircle, null, tint = Putih,
                modifier = Modifier.size(20.dp))
        } else {
            Text(stringResource(R.string.upgrade), color = Putih,
                fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
    }
}

@Composable
private fun BarisAkun(teks: String, kanan: String? = null,
                      onKlik: (() -> Unit)? = null) {
    // Tanpa onKlik baris hanya informasi: tidak bisa diklik, tanpa panah.
    Row(Modifier.fillMaxWidth()
        .then(if (onKlik != null) Modifier.clickable { onKlik() } else Modifier)
        .heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(teks, color = Putih, fontWeight = FontWeight.Bold, fontSize = 14.sp,
            modifier = Modifier.weight(1f))
        if (kanan != null) Text(kanan, color = Color(0xFFABABAB), fontSize = 14.sp)
        if (onKlik != null) {
            Spacer(Modifier.width(4.dp))
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Color(0xFFABABAB),
                modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun BarisSaklarAkun(teks: String, nilai: Boolean,
                            onUbah: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(teks, color = Putih, fontWeight = FontWeight.Bold, fontSize = 14.sp,
            modifier = Modifier.weight(1f).padding(end = 12.dp))
        SaklarApp(nilai, onUbah)
    }
}

@Composable
internal fun LayarNotifikasi(onKembali: () -> Unit) {
    val ctx = LocalContext.current
    var notif by remember { mutableStateOf(Simpanan.pengaturan(ctx, "notif", true)) }
    fun atur(nilai: Boolean) {
        notif = nilai; Simpanan.ubahPengaturan(ctx, "notif", nilai)
        // Pengingat tetap dicek walau "Episode baru" mati.
        CekEpisode.atur(ctx, nilai || Simpanan.pengingat(ctx).isNotEmpty())
    }
    // Izin HP dibaca ulang tiap kembali ke layar: saklar tidak boleh
    // tampak menyala bila notifikasi diblokir sistem.
    fun cekIzin() = ctx.getSystemService(
        android.app.NotificationManager::class.java).areNotificationsEnabled()
    var diizinkan by remember { mutableStateOf(cekIzin()) }
    val pemilik = ctx as LifecycleOwner
    DisposableEffect(pemilik) {
        val pengamat = LifecycleEventObserver { _, peristiwa ->
            if (peristiwa == Lifecycle.Event.ON_RESUME) diizinkan = cekIzin()
        }
        pemilik.lifecycle.addObserver(pengamat)
        onDispose { pemilik.lifecycle.removeObserver(pengamat) }
    }
    fun bukaPengaturan() {
        runCatching {
            ctx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName))
        }
    }
    // Izin ditolak (termasuk permanen): arahkan ke pengaturan sistem.
    val izin = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()) {
            atur(it); diizinkan = cekIzin()
            if (!diizinkan) bukaPengaturan()
        }
    Column(Modifier.fillMaxSize().background(Hitam).statusBarsPadding()) {
        KepalaHalaman(stringResource(R.string.pengaturan_notifikasi))
        Column {
            Spacer(Modifier.height(8.dp))
            BarisNotif(stringResource(R.string.notif_episode),
                notif && diizinkan) {
                if (it && Build.VERSION.SDK_INT >= 33)
                    izin.launch(Manifest.permission.POST_NOTIFICATIONS)
                else {
                    atur(it)
                    if (it && !cekIzin()) bukaPengaturan()
                }
            }
        }
    }
}

@Composable
private fun BarisNotif(judul: String, nilai: Boolean,
                       onUbah: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
        .padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(judul, color = Putih, fontWeight = FontWeight.Bold,
                fontSize = 14.sp)
        }
        Spacer(Modifier.width(16.dp))
        SaklarApp(nilai, onUbah)
    }
}




/** Dokumen Ketentuan/Privasi di dalam aplikasi, 11 bahasa. */
@Composable
private fun LayarDokumen(jenis: String, onTutup: () -> Unit) {
    BackHandler { onTutup() }
    Column(Modifier.fillMaxSize().background(Hitam).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().height(48.dp)
            .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clip(CircleShape)
                .clickable { onTutup() }, Alignment.Center) {
                Icon(Icons.Filled.Close,
                    stringResource(R.string.tutup), tint = Putih,
                    modifier = Modifier.size(24.dp))
            }
            Text(stringResource(
                if (jenis == "ketentuan") R.string.ketentuan
                else R.string.kebijakan_privasi),
                color = Putih, fontWeight = FontWeight.Bold,
                fontSize = 16.sp)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Garis))
        Text(stringResource(
            if (jenis == "ketentuan") R.string.ketentuan_isi
            else R.string.privasi_isi),
            color = Color(0xFFD6D6D6), fontSize = 14.sp,
            lineHeight = 21.sp,
            modifier = Modifier.fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
                .navigationBarsPadding())
    }
}

private val qrTergambar = java.util.Collections.synchronizedMap(
    object : LinkedHashMap<String,
        androidx.compose.ui.graphics.ImageBitmap>(8, 0.75f, true) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<String,
                androidx.compose.ui.graphics.ImageBitmap>?) = size > 8
    })

/** Bitmap QR; tiga paket disimpan supaya tampil seketika. */
internal fun gambarQr(isi: String): androidx.compose.ui.graphics.ImageBitmap? {
    if (isi.isEmpty()) return null
    qrTergambar[isi]?.let { return it }
    return runCatching {
        val sisi = 720
        val matriks = com.google.zxing.qrcode.QRCodeWriter()
            .encode(isi, com.google.zxing.BarcodeFormat.QR_CODE, sisi, sisi)
        val piksel = IntArray(sisi * sisi) {
            if (matriks[it % sisi, it / sisi]) android.graphics.Color.BLACK
            else android.graphics.Color.WHITE
        }
        android.graphics.Bitmap.createBitmap(piksel, sisi, sisi,
            android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap()
    }.getOrNull()?.also { qrTergambar[isi] = it }
}

/** Halaman Premium Saweria: pilih paket, lalu pindai QR. */
@Composable
private fun LayarPremium(onKembali: () -> Unit, onMasuk: () -> Unit) {
    val ctx = LocalContext.current
    val lingkup = rememberCoroutineScope()
    var keadaan by remember {
        mutableStateOf(com.animekit.app.data.KeadaanPremium()) }
    var konfigurasi by remember {
        mutableStateOf<com.animekit.app.data.KonfigurasiSaweria?>(null) }
    var pilihan by remember {
        mutableStateOf<com.animekit.app.data.PaketPremium?>(null) }
    var kode by remember { mutableStateOf("") }
    var qr by remember { mutableStateOf("") }
    var sibuk by remember { mutableStateOf(false) }
    var pesan by remember { mutableIntStateOf(0) }
    val masuk = remember { MasukGoogle.profil(ctx) != null }
    var pernah by remember {
        mutableStateOf(com.animekit.app.data.Premium.pernahBeli(ctx)) }
    LaunchedEffect(Unit) {
        // Riwayat dulu, baru konfigurasi: paket belum bisa dipesan
        // sebelum status promo diketahui.
        keadaan = com.animekit.app.data.SaweriaPremium.muat(ctx)
        pernah = keadaan.aktifSampai > 0L ||
            com.animekit.app.data.Premium.pernahBeli(ctx)
        konfigurasi = com.animekit.app.data.SaweriaPremium.konfigurasi()
        // Lengkapi QR tiga paket selagi daftar paket dilihat,
        // supaya ketukan mana pun langsung tampil tanpa loading.
        if (masuk && !keadaan.aktif) lingkup.launch {
            runCatching {
                com.animekit.app.data.SaweriaPremium.praAmbilSemua(ctx)
                    .forEach { gambarQr(it.qr) }
            }
        }
    }
    val izinBayar = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts
            .RequestPermission()) {}
    // Status diperiksa sendiri tiap 10 detik selama QR tampil.
    LaunchedEffect(kode) {
        if (kode.isNotEmpty()) {
            com.animekit.app.CekBayar.mulai(ctx, kode)
            if (android.os.Build.VERSION.SDK_INT >= 33)
                izinBayar.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
        while (kode.isNotEmpty()) {
            kotlinx.coroutines.delay(10_000)
            val hasil = com.animekit.app.data.SaweriaPremium
                .cekStatus(ctx, kode) ?: continue
            keadaan = hasil
            if (hasil.aktif) {
                pernah = true
                // Kabar lewat panel notifikasi; dialog hanya bila izin mati.
                if (!com.animekit.app.CekBayar.kabari(ctx, kode))
                    pesan = R.string.premium_cek_aktif
                kode = ""; qr = ""; pilihan = null
            }
        }
    }
    fun tutupQr() { pilihan = null; kode = ""; qr = "" }
    BackHandler(enabled = pilihan != null) { tutupQr() }
    fun pilih(paket: com.animekit.app.data.PaketPremium) {
        val konfig = konfigurasi
        // QR tiga paket sudah disiapkan: tampil langsung,
        // tanpa menunggu jaringan.
        val siap = com.animekit.app.data.SaweriaPremium
            .pesananTersimpan(ctx, paket)
        if (siap != null && masuk && !sibuk && !keadaan.aktif &&
            konfig?.aktif != false &&
            !com.animekit.app.data.Premium.cacheAktif(ctx)) {
            pilihan = paket; kode = siap.kode; qr = siap.qr
            return
        }
        when {
            !masuk -> onMasuk()
            konfig == null || sibuk || keadaan.aktif -> Unit
            !konfig.aktif -> pesan = R.string.premium_saweria_belum
            else -> {
                pilihan = paket
                sibuk = true
                lingkup.launch {
                    // Mutex per paket: menunggu pra-ambil yang sama,
                    // tidak membuat pesanan dobel.
                    val pesanan = com.animekit.app.data
                        .SaweriaPremium.pesananPaket(ctx, paket)
                    sibuk = false
                    // Pengguna bisa sudah menekan kembali.
                    if (pilihan != paket) return@launch
                    if (pesanan == null) {
                        pilihan = null
                        pesan = R.string.premium_gagal
                    } else {
                        kode = pesanan.kode
                        qr = pesanan.qr
                    }
                }
            }
        }
    }
    Column(Modifier.fillMaxSize().background(Hitam)
        .statusBarsPadding()
        .verticalScroll(rememberScrollState())
        .padding(bottom = ruangBawah())) {
        KepalaHalaman(stringResource(R.string.premium_judul))
        val terpilih = pilihan
        if (terpilih == null) Column(Modifier.padding(horizontal = 16.dp)) {
            Spacer(Modifier.height(8.dp))
            if (keadaan.aktif) Text(
                stringResource(R.string.premium_status_aktif,
                    java.text.DateFormat.getDateInstance(
                        java.text.DateFormat.MEDIUM,
                        java.util.Locale.getDefault())
                        .format(java.util.Date(keadaan.aktifSampai))),
                color = Putih, fontWeight = FontWeight.Bold, fontSize = 14.sp,
                modifier = Modifier.padding(vertical = 8.dp))
            // Satu baris 30 hari: Promo untuk pembelian pertama,
            // Reguler untuk yang sudah pernah beli.
            com.animekit.app.data.PaketPremium.values().filter {
                it != if (pernah)
                    com.animekit.app.data.PaketPremium.PROMO_30
                else com.animekit.app.data.PaketPremium.REGULER_30
            }.forEach { paket ->
                Column(Modifier.fillMaxWidth().clickable { pilih(paket) }
                    .padding(vertical = 8.dp)) {
                    Text(judulPaket(paket), color = Putih,
                        fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(hargaPaket(paket), color = Putih,
                            fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        if (paket ==
                            com.animekit.app.data.PaketPremium.PROMO_30) {
                            Spacer(Modifier.width(10.dp))
                            Text("Rp15.000", color = TintaLembut,
                                fontSize = 14.sp,
                                textDecoration = androidx.compose.ui.text
                                    .style.TextDecoration.LineThrough)
                            Spacer(Modifier.width(10.dp))
                            Text(stringResource(R.string.premium_promo),
                                color = Putih, fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Color(0xFF2A6FB0))
                                    .padding(horizontal = 8.dp,
                                        vertical = 4.dp))
                        }
                    }
                }
            }
        } else Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(32.dp))
            Text(judulPaket(terpilih), color = Putih,
                fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text(hargaPaket(terpilih), color = Putih,
                fontWeight = FontWeight.Bold, fontSize = 24.sp)
            Spacer(Modifier.height(24.dp))
            val bitmapQr = remember(qr) { gambarQr(qr) }
            if (bitmapQr != null) {
                androidx.compose.foundation.Image(
                    bitmap = bitmapQr,
                    contentDescription = "QR",
                    modifier = Modifier.fillMaxWidth(0.8f)
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Putih)
                        .padding(16.dp))
                Spacer(Modifier.height(24.dp))
                Text(stringResource(R.string.premium_pindai_qr),
                    color = Putih, fontWeight = FontWeight.Bold,
                    fontSize = 15.sp, textAlign = TextAlign.Center)
                Spacer(Modifier.height(16.dp))
                androidx.compose.material3.CircularProgressIndicator(
                    Modifier.size(24.dp), color = Putih, strokeWidth = 2.dp)
            } else if (sibuk) {
                Pemuatan()
            } else if (kode.isNotEmpty()) {
                // QR gagal dibuat: bayar lewat halaman Saweria.
                Text(stringResource(R.string.premium_saweria_kode),
                    color = TintaLembut, fontSize = 13.sp)
                Text(kode, color = Putih, fontWeight = FontWeight.Bold,
                    fontSize = 28.sp)
                Spacer(Modifier.height(16.dp))
                TombolPremium(stringResource(R.string.coba_lagi), true) {
                    pilih(terpilih) }
                Spacer(Modifier.height(12.dp))
                TombolPremium(stringResource(R.string.premium_saweria_buka),
                    true) {
                    runCatching {
                        ctx.startActivity(Intent(Intent.ACTION_VIEW,
                            Uri.parse("https://saweria.co/" +
                                konfigurasi?.username.orEmpty())))
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
    if (pesan != 0) LembarDialog(
        onDismissRequest = { pesan = 0 },
        title = { Text(stringResource(R.string.premium_judul)) },
        text = { Text(stringResource(pesan)) },
        confirmButton = {
            TextButton({ pesan = 0 }) {
                Text(stringResource(R.string.tutup)) } })
}

@Composable
private fun judulPaket(paket: com.animekit.app.data.PaketPremium): String =
    stringResource(
        if (paket == com.animekit.app.data.PaketPremium.DUA_BULAN)
            R.string.premium_bebas_iklan_2_bulan
        else R.string.premium_bebas_iklan)

private fun hargaPaket(paket: com.animekit.app.data.PaketPremium): String =
    "Rp" + "%,d".format(java.util.Locale.US, paket.harga).replace(',', '.')

@Composable
private fun TombolPremium(teks: String, bisa: Boolean, sibuk: Boolean = false,
                          onKlik: () -> Unit) {
    // Gaya sama dengan tombol di layar Masuk.
    TombolMasuk(teks, if (bisa || sibuk) Kuning else Color(0xFF505050),
        if (bisa || sibuk) Hitam else TintaLembut, onKlik, aktif = bisa, sibuk = sibuk)
}

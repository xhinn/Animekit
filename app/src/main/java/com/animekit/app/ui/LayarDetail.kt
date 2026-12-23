package com.animekit.app.ui

import com.animekit.app.R
import androidx.compose.ui.res.stringResource

import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.animekit.app.data.DebugWaktu // DEBUG-WAKTU
import com.animekit.app.data.Judul
import com.animekit.app.data.Simpanan
import com.animekit.app.data.Sumber
import com.animekit.app.data.labelGenre
import com.animekit.app.data.labelFormat
import com.animekit.app.data.labelStatus

private const val PER_RENTANG = 30

@Composable
fun LayarDetail(judul: Judul, onKembali: () -> Unit, onPutar: (Int) -> Unit) {
    val ctx = LocalContext.current
    // Pra-ambil calon + segmen pertama selagi penonton membaca detail.
    LaunchedEffect(judul.id) {
        val ep = Simpanan.progresJudul(ctx, judul.id)?.episode ?: judul.episodePertama
        Sumber.hangatkanServer(judul.id, ep)
        Sumber.praAmbil(judul.id, ep, judul.cadanganId, judul.cadanganRute,
            bersihTambahan = judul.bersihTambahan,
            tolakPenyedia = judul.tolakPenyedia,
            cadanganEpisode = judul.cadanganEpisode,
            judulTeks = judul.judul, donghua = "donghua" in judul.baris,
            ctx = ctx, segmenPertama = true)
        // Mirror episode berikut disiapkan metadata-nya saja
        // (calon+playlist+sub, tanpa unduh episode penuh) selagi
        // penonton di Detail, berurutan sesudah episode aktif
        // supaya tidak berebut kuota/bandwidth.
        judul.episodeSesudah(ep)?.let { berikut ->
            Sumber.praAmbil(judul.id, berikut, judul.cadanganId,
                judul.cadanganRute,
                bersihTambahan = judul.bersihTambahan,
                tolakPenyedia = judul.tolakPenyedia,
                cadanganEpisode = judul.cadanganEpisode,
                judulTeks = judul.judul,
                donghua = "donghua" in judul.baris, ctx = ctx)
        }
    }
    // Banner katalog 960px (kadang 960x202) buram di zona 360dp;
    // ambil banner asli AniList, katalog tetap cadangan.
    var bannerHD by remember(judul.id) {
        mutableStateOf(com.animekit.app.data.AniList.GambarHD()) }
    // Banner ultra-lebar (rasio >2) di-crop zona kotak 360dp
    // pasti buram; beralih ke poster besar begitu terbaca.
    var pakaiPoster by remember(judul.id) { mutableStateOf(false) }
    LaunchedEffect(judul.id) {
        bannerHD = com.animekit.app.data.AniList.gambarHD(listOf(judul.id))[judul.id]
            ?: com.animekit.app.data.AniList.GambarHD()
    }
    var favorit by remember { mutableStateOf(judul.id in Simpanan.favorit(ctx)) }
    var nilai by remember { mutableIntStateOf(Simpanan.nilai(ctx, judul.id)) }
    var unduhEpisode by remember { mutableStateOf<List<Int>?>(null) }
    var pesanUnduh by remember { mutableStateOf("") }
    var lembarNilai by remember { mutableStateOf(false) }
    val progres = remember(Simpanan.versiProgres) {
        Simpanan.progresJudul(ctx, judul.id) }
    val epAktif = progres?.episode ?: judul.episodePertama
    unduhEpisode?.let { daftarEp ->
        DialogUnduhEpisode(judul, daftarEp,
            onTutup = { unduhEpisode = null },
            onSelesai = { pesan ->
                unduhEpisode = null
                pesanUnduh = pesan
            })
    }
    if (pesanUnduh.isNotEmpty()) AlertDialog(
        onDismissRequest = { pesanUnduh = "" },
        title = { Text(stringResource(R.string.unduhan)) },
        text = { Text(pesanUnduh) },
        confirmButton = { TextButton({ pesanUnduh = "" }) { Text(stringResource(R.string.mengerti)) } })
    if (lembarNilai) AlertDialog(
        onDismissRequest = { lembarNilai = false },
        title = { Text(stringResource(R.string.nilai)) },
        text = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                (1..5).forEach { b ->
                    Icon(if (b <= nilai) Icons.Filled.Star
                        else Icons.Outlined.StarBorder,
                        stringResource(R.string.nilai_nomor, b), tint = if (b <= nilai) Kuning else Putih,
                        modifier = Modifier.size(32.dp).clickable {
                            nilai = if (nilai == b) 0 else b
                            Simpanan.ubahNilai(ctx, judul.id, nilai)
                            lembarNilai = false
                        })
                }
            }
        },
        confirmButton = { TextButton({ lembarNilai = false }) { Text(stringResource(R.string.tutup)) } })

    Box(Modifier.fillMaxSize().background(Hitam)) {
        val gulirDetail = rememberScrollState()
        // Banner tetap 360; gradasi bawah 171, gradasi atas 71 opacity 0,5.
        Column(Modifier.fillMaxSize().verticalScroll(gulirDetail)) {
            Box(Modifier.fillMaxWidth().height(360.dp).background(KremGelap)) {
                Gambar(if (pakaiPoster)
                        bannerHD.poster.ifBlank { judul.poster }
                    else bannerHD.banner.ifBlank { judul.banner.ifBlank { judul.poster } },
                    judul.judul, Modifier.matchParentSize(),
                    contentScale = ContentScale.Crop,
                    cadangan = if (pakaiPoster) judul.poster
                        else judul.banner.ifBlank { judul.poster },
                    onUkuran = { w, h ->
                        if (!pakaiPoster && h > 0 && w > h * 2) pakaiPoster = true
                    })
                Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(71.dp)
                    .background(Brush.verticalGradient(
                        0f to Color(0x80000000), 1f to Color.Transparent)))
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(171.dp)
                    .background(Brush.verticalGradient(
                        0f to Color.Transparent, 1f to Hitam)))
            }
            Column(Modifier.padding(horizontal = 16.dp)) {
                // Lencana REA di atas judul: tinggi 16 radius 4 jarak 4.
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(bottom = 4.dp)) {
                    if (judul.skor > 0) LencanaDetail("★ %.1f".format(judul.skor))
                    if (judul.format.isNotBlank())
                        LencanaDetail(labelFormat(ctx, judul.format))
                    if (judul.status.isNotBlank())
                        LencanaDetail(labelStatus(ctx, judul.status))
                }
                Text(judul.judul, color = Putih, fontWeight = FontWeight.Bold,
                    fontSize = 24.sp, lineHeight = 36.sp, maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(bottom = 8.dp))
                if (judul.tahun > 0) Text(judul.tahun.toString(),
                    color = Color(0xFFABABAB), fontSize = 13.sp, lineHeight = 19.5.sp)
                if (judul.genre.isNotEmpty()) {
                    Text(judul.genre.take(2).joinToString(" · ") { labelGenre(ctx, it) },
                        color = Putih, fontSize = 13.sp, lineHeight = 19.5.sp,
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(bottom = 20.dp))
                } else Spacer(Modifier.height(20.dp))
                Row(Modifier.fillMaxWidth().height(52.dp)
                    .clip(RoundedCornerShape(4.dp)).background(Putih)
                    .clickable { DebugWaktu.ketuk(); onPutar(epAktif) }, // DEBUG-WAKTU
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.PlayArrow, null, tint = Hitam,
                        modifier = Modifier.size(28.dp))
                    Text(if (progres != null)
                        androidx.compose.ui.res.stringResource(R.string.lanjut_episode, progres.episode)
                    else androidx.compose.ui.res.stringResource(R.string.tonton_sekarang),
                        color = Hitam, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    AksiDetail(if (favorit) Icons.Filled.Check else Icons.Filled.Add,
                        androidx.compose.ui.res.stringResource(R.string.daftar_saya)) { favorit = Simpanan.ubahFavorit(ctx, judul.id) }
                    AksiDetail(if (nilai > 0) Icons.Filled.Star
                        else Icons.Outlined.StarBorder, androidx.compose.ui.res.stringResource(R.string.nilai)) { lembarNilai = true }
                    AksiDetail(Icons.Filled.Share, androidx.compose.ui.res.stringResource(R.string.bagikan)) {
                        val kirim = android.content.Intent(
                            android.content.Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(android.content.Intent.EXTRA_TEXT,
                                ctx.getString(R.string.bagikan_di_animekit, judul.judul))
                        }
                        ctx.startActivity(android.content.Intent.createChooser(
                            kirim, ctx.getString(R.string.bagikan)))
                    }
                }
                // Sinopsis mengikuti Bahasa Aplikasi persis.
                // Bahasa dibaca dari konfigurasi aktif (bukan
                // remember tanpa kunci): ganti bahasa aplikasi
                // langsung mengganti sinopsis tanpa restart,
                // UI dan sinopsis satu bahasa. English dari
                // sinopsisEn katalog atau endpoint server;
                // bahasa lain endpoint + cache per judul+bahasa.
                // Fallback Indonesia/English hanya selama
                // memuat/gagal, ada jalur Coba Lagi, tidak
                // terkunci dan tidak dicache sebagai terjemahan.
                val konfigurasi =
                    androidx.compose.ui.platform.LocalConfiguration.current
                val bahasaSinopsis = remember(konfigurasi) {
                    val tag = konfigurasi.locales[0]
                        ?.toLanguageTag() ?: "en"
                    val dasar = tag.substringBefore('-')
                    when {
                        tag.startsWith("zh") -> "zh-Hans"
                        dasar == "in" -> "id"
                        dasar in com.animekit.app.data.Simpanan
                            .BAHASA_GLOBAL -> dasar
                        else -> com.animekit.app.data.Simpanan
                            .kodeLocaleAplikasi(
                                com.animekit.app.data.Simpanan
                                    .bahasaAplikasi(ctx), dasar)
                    }
                }
                val sinopsisDasar = remember(judul.id, bahasaSinopsis) {
                    com.animekit.app.data.sinopsisDasarUntuk(
                        bahasaSinopsis, judul.sinopsis,
                        judul.sinopsisEn) }
                var percobaanSinopsis by remember(
                    judul.id, bahasaSinopsis) { mutableIntStateOf(0) }
                var gagalSinopsis by remember(
                    judul.id, bahasaSinopsis) { mutableStateOf(false) }
                var menyiapkanSinopsis by remember(
                    judul.id, bahasaSinopsis) { mutableStateOf(false) }
                val hashSinopsis = remember(judul.id) {
                    com.animekit.app.data.Simpanan
                        .hashSinopsis(judul.sinopsis) }
                fun cacheSinopsisLayak(): String? =
                    listOf(
                        com.animekit.app.data.Simpanan
                            .sinopsisCacheHash(ctx, judul.id,
                                bahasaSinopsis, hashSinopsis),
                        com.animekit.app.data.Simpanan
                            .sinopsisCache(ctx, judul.id,
                                bahasaSinopsis))
                        .firstOrNull {
                            com.animekit.app.data
                                .sinopsisLayakCache(
                                    bahasaSinopsis, it,
                                    judul.sinopsis) }
                        ?.let { com.animekit.app.data
                            .bersihkanTeksSinopsis(it) }
                var sinopsis by remember(judul.id, bahasaSinopsis) {
                    mutableStateOf(cacheSinopsisLayak()
                        ?: sinopsisDasar) }
                LaunchedEffect(judul.id, bahasaSinopsis,
                    percobaanSinopsis) {
                    val perlu = bahasaSinopsis != "id" &&
                        cacheSinopsisLayak() == null &&
                        !(bahasaSinopsis == "en" &&
                            judul.sinopsisEn.isNotBlank())
                    if (!perlu) {
                        gagalSinopsis = false
                        menyiapkanSinopsis = false
                        return@LaunchedEffect
                    }
                    // Balapan dua jalur sinkron: endpoint server
                    // (kualitas, bila siap) dan terjemahan ML Kit
                    // di HP (mandiri, offline sesudah model ada).
                    // Yang layak tiba dulu menang dan dicache
                    // per judul+bahasa+hash; sinopsis asli tetap
                    // tampil selama menyiapkan, Detail tidak
                    // dikosongkan. Gagal dua-duanya = fallback
                    // jujur + Coba Lagi, tidak terkunci.
                    menyiapkanSinopsis = true
                    val hasil = kotlinx.coroutines.coroutineScope {
                        val server = kotlinx.coroutines.async(
                            kotlinx.coroutines.Dispatchers.IO) {
                            runCatching {
                                val url = java.net.URL(
                                    com.animekit.app.data.Katalog
                                        .SERVER +
                                    "/api/sinopsis?id=" + judul.id +
                                    "&bahasa=" + bahasaSinopsis)
                                val sambung = url.openConnection()
                                    as java.net.HttpURLConnection
                                sambung.connectTimeout = 6000
                                sambung.readTimeout = 6000
                                sambung.setRequestProperty(
                                    "User-Agent", "animekit/1.0")
                                if (sambung.responseCode != 200)
                                    return@runCatching ""
                                com.animekit.app.data
                                    .uraiSinopsisServer(
                                        sambung.inputStream
                                            .bufferedReader()
                                            .readText())
                            }.getOrDefault("")
                        }
                        // Sumber terjemahan: English katalog bila
                        // ada (kualitas), selain itu Indonesia.
                        val dariEn = bahasaSinopsis != "en" &&
                            judul.sinopsisEn.isNotBlank()
                        val aplikasi = kotlinx.coroutines.async {
                            com.animekit.app.data
                                .terjemahkanSinopsis(
                                    com.animekit.app.data
                                        .bersihkanTeksSinopsis(
                                            if (dariEn)
                                                judul.sinopsisEn
                                            else judul.sinopsis),
                                    if (dariEn) "en" else "id",
                                    bahasaSinopsis) ?: ""
                        }
                        var menang = ""
                        val sisa = mutableListOf(server, aplikasi)
                        while (sisa.isNotEmpty() &&
                            menang.isBlank()) {
                            val (tugas, teks) =
                                kotlinx.coroutines.selects.select<
                                    Pair<kotlinx.coroutines
                                        .Deferred<String>, String>> {
                                    sisa.forEach { d ->
                                        d.onAwait { d to it }
                                    }
                                }
                            sisa.remove(tugas)
                            if (com.animekit.app.data
                                    .sinopsisLayakCache(
                                        bahasaSinopsis, teks,
                                        judul.sinopsis))
                                menang = teks
                        }
                        sisa.forEach { it.cancel() }
                        menang
                    }
                    menyiapkanSinopsis = false
                    if (hasil.isNotBlank()) {
                        val bersih = com.animekit.app.data
                            .bersihkanTeksSinopsis(hasil)
                        com.animekit.app.data.Simpanan
                            .simpanSinopsisCacheHash(ctx, judul.id,
                                bahasaSinopsis, hashSinopsis, bersih)
                        sinopsis = bersih
                        gagalSinopsis = false
                    } else gagalSinopsis = true
                }
                if (sinopsis.isNotBlank()) {
                    var buka by remember(sinopsis) {
                        mutableStateOf(false) }
                    var terpotong by remember(sinopsis) {
                        mutableStateOf(false) }
                    Spacer(Modifier.height(8.dp))
                    Column(Modifier.padding(bottom = 13.dp)) {
                        Column(Modifier.clickable { buka = !buka }) {
                            Text(sinopsis,
                                color = Color(0xFFE2E2E2),
                                fontSize = 12.sp, lineHeight = 18.sp,
                                maxLines = if (buka) Int.MAX_VALUE
                                    else 2,
                                overflow = TextOverflow.Ellipsis,
                                onTextLayout = {
                                    if (!buka)
                                        terpotong = it.hasVisualOverflow })
                            if (terpotong) Text(
                                stringResource(
                                    if (buka) R.string.sembunyikan
                                    else R.string.selengkapnya),
                                color = Putih,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp, lineHeight = 18.sp)
                        }
                        if (menyiapkanSinopsis) Text(
                            stringResource(
                                R.string.sinopsis_menyiapkan),
                            color = Color(0xFFABABAB),
                            fontSize = 12.sp, lineHeight = 18.sp,
                            modifier = Modifier.padding(top = 6.dp))
                        if (gagalSinopsis) Text(
                            stringResource(
                                R.string.sinopsis_coba_lagi),
                            color = Putih, fontSize = 12.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .padding(top = 6.dp)
                                .clickable {
                                    gagalSinopsis = false
                                    percobaanSinopsis++
                                })
                    }
                } else Spacer(Modifier.height(13.dp))
                DaftarEpisode(judul, epAktif, { unduhEpisode = it },
                    { DebugWaktu.ketuk(); onPutar(it) }) // DEBUG-WAKTU
                Spacer(Modifier.navigationBarsPadding().height(32.dp))
            }
        }
        Box(Modifier.statusBarsPadding().padding(14.dp).size(42.dp)
            .clickable { onKembali() }, Alignment.Center) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.kembali), tint = Putih,
                modifier = Modifier.size(24.dp))
        }
    }
}

@Composable
internal fun LencanaDetail(teks: String) {
    Box(Modifier.height(16.dp).clip(RoundedCornerShape(4.dp))
        .background(Color(0xFF1F1F1F)).padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center) {
        Text(teks, color = Putih, fontSize = 10.sp, lineHeight = 15.sp, maxLines = 1)
    }
}

@Composable
private fun AksiDetail(ikon: androidx.compose.ui.graphics.vector.ImageVector,
                       label: String, onKlik: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable { onKlik() }.padding(vertical = 4.dp)) {
        Icon(ikon, label, tint = Putih, modifier = Modifier.size(24.dp))
        Text(label, color = Putih, fontSize = 10.sp, lineHeight = 15.sp)
    }
}

@Composable
private fun DaftarEpisode(judul: Judul, aktif: Int,
                          onUnduh: (List<Int>) -> Unit,
                          onPutar: (Int) -> Unit) {
    val ctx = LocalContext.current
    LaunchedEffect(Unit) {
        com.animekit.app.data.PengelolaUnduhan.siapkan(ctx)
    }
    val unduhan by com.animekit.app.data.PengelolaUnduhan.daftar
        .collectAsState()
    val eps = judul.episodeTampil
    val rentang = remember(eps) { eps.chunked(PER_RENTANG) }
    var pilih by rememberSaveable(judul.id) {
        mutableIntStateOf(rentang.indexOfFirst { aktif in it }.coerceAtLeast(0))
    }
    var terbalik by rememberSaveable { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.episode_jumlah, eps.size), color = Putih, fontSize = 13.sp,
            lineHeight = 19.5.sp, modifier = Modifier.weight(1f))
        // Ikon urut + unduh REA 14 jarak 4 di kepala episode.
        Icon(Icons.AutoMirrored.Filled.Sort, stringResource(R.string.urut_episode), tint = Putih,
            modifier = Modifier.size(14.dp).clickable { terbalik = !terbalik })
        Spacer(Modifier.width(4.dp))
        Icon(Icons.Filled.Download, stringResource(R.string.unduh_semua), tint = Putih,
            modifier = Modifier.size(14.dp).clickable { onUnduh(eps) })
    }
    if (rentang.size > 1) {
        Spacer(Modifier.height(12.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(0.dp)) {
            items(rentang.indices.toList()) { i ->
                val on = i == pilih
                ChipApp("${rentang[i].first()}–${rentang[i].last()}", aktif = on,
                    ukuran = 12, sudut = 4, padH = 10, padV = 6) { pilih = i }
            }
        }
    }
    Spacer(Modifier.height(16.dp))
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        (rentang[pilih.coerceIn(0, rentang.lastIndex)]
                .let { if (terbalik) it.reversed() else it }).forEach { ep ->
            Row(Modifier.fillMaxWidth().clickable { onPutar(ep) },
                verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(120.dp).height(68.dp)
                    .clip(RoundedCornerShape(4.dp)).background(KremGelap)) {
                    Gambar(judul.banner.ifBlank { judul.poster }, judul.judul,
                        Modifier.matchParentSize(), contentScale = ContentScale.Crop,
                        cadangan = judul.poster)
                    if (ep == aktif) Lencana(stringResource(R.string.terakhir),
                        Modifier.align(Alignment.BottomEnd).padding(5.dp))
                }
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(labelEpisode(ctx, judul.judul, ep), color = Putih,
                        fontWeight = FontWeight.Bold, fontSize = 14.sp,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (judul.durasiDetik > 0) Text(
                        stringResource(R.string.menit_jumlah, judul.durasiDetik / 60),
                        color = TintaLembut, fontSize = 12.sp)
                }
                val itemEp = unduhan.filter {
                    it.id == judul.id && it.episode == ep }
                val selesaiEp = itemEp.any {
                    it.status ==
                        com.animekit.app.data.StatusUnduhan.SELESAI }
                val jalanEp = itemEp.firstOrNull {
                    it.status == com.animekit.app.data.StatusUnduhan.JALAN ||
                        it.status == com.animekit.app.data.StatusUnduhan.ANTRE ||
                        it.status ==
                            com.animekit.app.data.StatusUnduhan.TUNGGU_WIFI }
                Column(horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clickable { onUnduh(listOf(ep)) }
                        .padding(4.dp)) {
                    Icon(if (selesaiEp) Icons.Filled.Check
                        else Icons.Filled.Download,
                        stringResource(if (selesaiEp) R.string.sudah_diunduh
                        else R.string.unduh_episode_label),
                        tint = Putih, modifier = Modifier.size(20.dp))
                    if (jalanEp != null) Text(
                        "${(jalanEp.progres * 100).toInt()}%",
                        color = TintaLembut, fontSize = 10.sp)
                }
            }
        }
    }
}

private fun bersihkanSinopsis(s: String): String =
    s.replace(Regex("<[^>]*>"), "")
        .replace(Regex("""\s*\[Written by [^\]]*]"""), "")
        .replace(Regex("""\s*\((Source|Sumber):[^)]*\)"""), "")
        .trim()






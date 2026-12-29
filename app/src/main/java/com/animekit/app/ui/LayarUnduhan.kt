package com.animekit.app.ui

import androidx.compose.foundation.border
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import com.animekit.app.R

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.animekit.app.data.ItemUnduhan
import com.animekit.app.data.Judul
import com.animekit.app.data.Katalog
import com.animekit.app.data.MesinUnduh
import com.animekit.app.data.PengelolaUnduhan
import com.animekit.app.data.Simpanan
import com.animekit.app.data.StatusUnduhan
import com.animekit.app.data.Sumber
import com.animekit.app.data.formatSisaWaktu
import com.animekit.app.data.formatUkuran
import com.animekit.app.data.namaBahasaSub
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Tab Unduhan nyata: antre, jalan, jeda, menunggu Wi-Fi, gagal,
 * selesai. Putar offline lewat pemutar Animekit yang sama.
 */
@Composable
fun LayarUnduhan(daftar: List<Judul>,
                 onPutarOffline: (Judul, ItemUnduhan) -> Unit,
                 onDetail: (Judul) -> Unit) {
    val ctx = LocalContext.current
    LaunchedEffect(Unit) { PengelolaUnduhan.siapkan(ctx) }
    val items by PengelolaUnduhan.daftar.collectAsState()
    var hapusItem by remember { mutableStateOf<ItemUnduhan?>(null) }

    hapusItem?.let { item ->
        LembarDialog(
            onDismissRequest = { hapusItem = null },
            title = { Text(androidx.compose.ui.res.stringResource(R.string.hapus_unduhan_judul)) },
            text = { Text(androidx.compose.ui.res.stringResource(
                R.string.hapus_unduhan_isi, item.judul, item.episode,
                item.kualitas,
                formatUkuran(maxOf(item.byteSelesai,
                    item.bytePerkiraan)))) },
            confirmButton = {
                TextButton({
                    PengelolaUnduhan.hapus(ctx, item.kunci)
                    hapusItem = null
                }) { Text(androidx.compose.ui.res.stringResource(R.string.hapus)) }
            },
            bahaya = true,
            dismissButton = {
                TextButton({ hapusItem = null }) { Text(androidx.compose.ui.res.stringResource(R.string.batal)) }
            })
    }

    Column(Modifier.fillMaxSize().background(Hitam)) {
        // Ringkasan penyimpanan satu baris.
        Text(androidx.compose.ui.res.stringResource(
            R.string.penyimpanan_ringkas,
            formatUkuran(PengelolaUnduhan.totalTerpakai(ctx)),
            formatUkuran(PengelolaUnduhan.ruangKosong(ctx))),
            color = TintaLembut, fontSize = 12.sp, lineHeight = 18.sp,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
        if (items.isEmpty()) {
            Column(Modifier.fillMaxSize().padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center) {
                Icon(Icons.Filled.Download, null, tint = TintaLembut,
                    modifier = Modifier.size(24.dp))
                Spacer(Modifier.height(12.dp))
                Text(androidx.compose.ui.res.stringResource(
                    R.string.belum_ada_unduhan),
                    color = TintaLembut, fontSize = 12.sp,
                    lineHeight = 18.sp)
            }
            return@Column
        }
        LazyColumn(Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp, 4.dp, 16.dp,
                ruangBawah()),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            items(items.sortedBy { it.dibuatPada },
                key = { it.kunci }) { item ->
                BarisUnduhan(item,
                    judulKatalog = daftar.firstOrNull { it.id == item.id },
                    onPutar = { j -> onPutarOffline(j, item) },
                    onDetail = onDetail,
                    onJeda = { PengelolaUnduhan.jeda(ctx, item.kunci) },
                    onLanjut = { PengelolaUnduhan.lanjut(ctx, item.kunci) },
                    onBatal = { PengelolaUnduhan.batal(ctx, item.kunci) },
                    onHapus = { hapusItem = item })
            }
        }
    }
}

@Composable
private fun BarisUnduhan(item: ItemUnduhan, judulKatalog: Judul?,
                         onPutar: (Judul) -> Unit,
                         onDetail: (Judul) -> Unit,
                         onJeda: () -> Unit, onLanjut: () -> Unit,
                         onBatal: () -> Unit, onHapus: () -> Unit) {
    val ctx = LocalContext.current
    val posterBerkas = remember(item.kunci, item.status) {
        PengelolaUnduhan.berkasPoster(ctx, item)
            .takeIf { it.exists() && it.length() > 0 }
    }
    val judulPutar = judulKatalog ?: Judul(
        id = item.id, judul = item.judul, poster = item.poster,
        banner = item.banner, episode = item.episode,
        subEpisode = listOf(item.episode),
        durasiDetik = item.durasiDetik)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Box(Modifier.width(84.dp).height(118.dp)
            .clip(RoundedCornerShape(12.dp)).background(KremGelap)
            .clickable {
                if (item.status == StatusUnduhan.SELESAI)
                    onPutar(judulPutar)
                else judulKatalog?.let(onDetail)
            }) {
            Gambar(posterBerkas?.let { "file://${it.absolutePath}" }
                    ?: item.poster.ifBlank { item.banner },
                item.judul, Modifier.matchParentSize(),
                contentScale = ContentScale.Crop, cadangan = item.banner)
            if (item.status == StatusUnduhan.SELESAI) Box(
                Modifier.align(Alignment.Center).size(36.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0x99000000)),
                Alignment.Center) {
                Icon(Icons.Filled.PlayArrow, androidx.compose.ui.res.stringResource(R.string.putar_offline),
                    tint = Putih, modifier = Modifier.size(24.dp))
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(item.judul, color = Putih, fontWeight = FontWeight.Bold,
                fontSize = 14.sp, maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clickable {
                    judulKatalog?.let(onDetail)
                })
            val labelAudio = if (item.audio == "en")
                androidx.compose.ui.res.stringResource(R.string.dub_inggris)
            else androidx.compose.ui.res.stringResource(R.string.jepang)
            val labelAktual = if (item.kualitasAktual > 0 &&
                    item.lebarAktual > 0)
                androidx.compose.ui.res.stringResource(
                    R.string.aktual_resolusi,
                    "${item.lebarAktual}x${item.tinggiAktual}") +
                    if (item.audioAktual.isNotBlank())
                        " · " + item.audioAktual else ""
            else androidx.compose.ui.res.stringResource(
                R.string.belum_terverifikasi)
            Text(androidx.compose.ui.res.stringResource(
                    R.string.episode) + " ${item.episode} · " +
                androidx.compose.ui.res.stringResource(
                    R.string.pilihan_kualitas, item.kualitas) +
                " · " + labelAktual + " · " + labelAudio,
                color = TintaLembut, fontSize = 12.sp,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (item.subBahasa.isNotEmpty())
                Text(androidx.compose.ui.res.stringResource(
                    R.string.subtitel_daftar,
                    item.subBahasa.joinToString(", ") {
                        namaBahasaSub(ctx, it) }),
                    color = TintaLembut, fontSize = 12.sp, maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(4.dp))
            Text(teksStatusUnduhan(item), color = Putih, fontSize = 12.sp,
                maxLines = 3, overflow = TextOverflow.Ellipsis)
            if (item.status == StatusUnduhan.JALAN ||
                item.status == StatusUnduhan.ANTRE ||
                item.status == StatusUnduhan.JEDA ||
                item.status == StatusUnduhan.TUNGGU_WIFI) {
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { item.progres },
                    modifier = Modifier.fillMaxWidth().height(4.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = Putih, trackColor = KremGelap)
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically) {
                when (item.status) {
                    StatusUnduhan.SELESAI -> {
                        AksiUnduhan(Icons.Filled.PlayArrow, androidx.compose.ui.res.stringResource(R.string.putar)) {
                            onPutar(judulPutar)
                        }
                        if (!item.satuBerkas ||
                                item.kualitasAktual == 0 ||
                                item.audioAktual.isBlank())
                            AksiUnduhan(Icons.Filled.Refresh,
                                androidx.compose.ui.res.stringResource(R.string.ulang),
                                onLanjut)
                        AksiUnduhan(Icons.Filled.Delete, androidx.compose.ui.res.stringResource(R.string.hapus), onHapus)
                    }
                    StatusUnduhan.JALAN, StatusUnduhan.ANTRE,
                    StatusUnduhan.TUNGGU_WIFI -> {
                        AksiUnduhan(Icons.Filled.Pause, androidx.compose.ui.res.stringResource(R.string.jeda), onJeda)
                        AksiUnduhan(Icons.Filled.Close, androidx.compose.ui.res.stringResource(R.string.batal), onBatal)
                    }
                    StatusUnduhan.JEDA -> {
                        AksiUnduhan(Icons.Filled.PlayArrow, androidx.compose.ui.res.stringResource(R.string.lanjut),
                            onLanjut)
                        AksiUnduhan(Icons.Filled.Close, androidx.compose.ui.res.stringResource(R.string.batal), onBatal)
                    }
                    StatusUnduhan.GAGAL -> {
                        AksiUnduhan(Icons.Filled.Refresh, androidx.compose.ui.res.stringResource(R.string.ulang), onLanjut)
                        AksiUnduhan(Icons.Filled.Delete, androidx.compose.ui.res.stringResource(R.string.hapus), onHapus)
                    }
                }
            }
        }
    }
}

@Composable
private fun AksiUnduhan(
    ikon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String, onKlik: () -> Unit,
) {
    Row(Modifier.clickable { onKlik() }.padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(ikon, label, tint = Putih, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(4.dp))
        Text(label, color = Putih, fontSize = 12.sp,
            fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun teksStatusUnduhan(item: ItemUnduhan): String {
    val persen = (item.progres * 100).toInt()
    val ukuran = formatUkuran(
        maxOf(item.byteSelesai, item.bytePerkiraan))
    return when (item.status) {
        StatusUnduhan.SELESAI ->
            // Klaim selesai hanya dari probe hasil akhir.
            // Pesan lama "audio tertanam" tidak ditampilkan
            // lagi untuk item yang belum terverifikasi.
            if (item.satuBerkas && item.kualitasAktual > 0 &&
                    item.audioAktual.isNotBlank())
                androidx.compose.ui.res.stringResource(
                    R.string.selesai_terverifikasi, ukuran,
                    "${item.lebarAktual}x${item.tinggiAktual}",
                    item.audioAktual) +
                    if (item.namaBerkasAkhir.isNotBlank())
                        " · " + item.namaBerkasAkhir else ""
            else androidx.compose.ui.res.stringResource(
                R.string.selesai_belum_terverifikasi, ukuran)
        StatusUnduhan.JALAN -> buildString {
            append(androidx.compose.ui.res.stringResource(
                R.string.mengunduh_status, persen,
                formatUkuran(item.byteSelesai), ukuran))
            if (item.kecepatanBps > 0)
                append(" · ${formatUkuran(item.kecepatanBps)}/s")
            val sisa = formatSisaWaktu(LocalContext.current, item.sisaDetik)
            if (sisa.isNotEmpty()) append(" · $sisa")
        }
        StatusUnduhan.ANTRE -> androidx.compose.ui.res.stringResource(
            R.string.antre_status, ukuran)
        StatusUnduhan.JEDA -> androidx.compose.ui.res.stringResource(
            R.string.jeda_status, persen,
            formatUkuran(item.byteSelesai), ukuran)
        StatusUnduhan.TUNGGU_WIFI ->
            androidx.compose.ui.res.stringResource(
                R.string.menunggu_wifi) + " · $persen%"
        StatusUnduhan.GAGAL ->
            // Pesan galat tersimpan berkunci stabil; tampil dalam
            // Bahasa Aplikasi kini. Pesan lama polos apa adanya.
            item.pesan.ifBlank {
                androidx.compose.ui.res.stringResource(
                    R.string.unduhan_gagal) }
                .let { com.animekit.app.data.Pesan.tampil(
                    LocalContext.current, it) }
    }
}

/** Simpan folder pilihan beserta izin URI persisten. */
private fun simpanFolderPilihan(ctx: android.content.Context, uri: Uri) {
    runCatching {
        ctx.contentResolver.takePersistableUriPermission(uri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION or
                Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
    }
    val namaBaru = runCatching {
        val dokumen = DocumentsContract.buildDocumentUriUsingTree(uri,
            DocumentsContract.getTreeDocumentId(uri))
        ctx.contentResolver.query(dokumen, arrayOf(OpenableColumns.DISPLAY_NAME),
            null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
    }.getOrNull()?.takeIf { it.isNotBlank() }
        ?: uri.lastPathSegment?.substringAfterLast(":")
        ?: ctx.getString(R.string.folder_pilihan)
    Simpanan.ubahFolderUnduhan(ctx, uri.toString(), namaBaru)
}

/**
 * Baris folder tujuan unduhan: tampil di dialog unduh dan
 * Akun > Unduhan. Pilih folder memakai Storage Access
 * Framework (pemilih folder Android), izin URI diingat
 * persisten, tanpa izin penyimpanan luas. Batal memilih
 * tidak mengubah apa pun; unduhan tetap bisa jalan ke folder
 * lama/default. Segmen diunduh di folder aplikasi supaya
 * jeda/lanjut aman, hasil akhir disalin ke folder pilihan.
 */
@Composable
fun BarisFolderUnduhan() {
    val ctx = LocalContext.current
    var nama by remember {
        mutableStateOf(PengelolaUnduhan.namaFolderTujuan(ctx)) }
    val pemilih = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri != null) {
            simpanFolderPilihan(ctx, uri)
            nama = PengelolaUnduhan.namaFolderTujuan(ctx)
        }
        // Batal memilih: folder lama/default tetap berlaku.
    }
    Row(Modifier.fillMaxWidth().clickable { pemilih.launch(null) }
        .heightIn(min = 48.dp).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(androidx.compose.ui.res.stringResource(R.string.folder_tujuan),
                color = Putih, fontSize = 14.sp,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
            // Folder bawaan tidak ditulis; hanya folder pilihan pengguna.
            if (nama != androidx.compose.ui.res.stringResource(R.string.folder_khusus_aplikasi))
                Text(nama, color = TintaLembut, fontSize = 12.sp,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Text(androidx.compose.ui.res.stringResource(R.string.pilih),
            color = Putih, fontSize = 14.sp,
            modifier = Modifier.padding(start = 12.dp))
    }
}

/**
 * Dialog unduh satu atau banyak episode: kualitas nyata yang
 * tersedia beserta perkiraan ukuran, audio Jepang/Inggris hanya
 * bila dub nyata, sub yang akan ikut, dan saklar Wi-Fi saja.
 * Kualitas tidak tersedia ditampilkan apa adanya, tidak pernah
 * diganti turun diam-diam.
 */
@Composable
fun DialogUnduhEpisode(judul: Judul, episodeList: List<Int>,
                       onTutup: () -> Unit,
                       onSelesai: (String) -> Unit,
                       audioTonton: String? = null,
                       subTonton: String? = null,
                       kualitasTonton: Int? = null) {
    val ctx = LocalContext.current
    // Tombol Unduh langsung membuka pemilih lokasi; batal = tidak jadi unduh.
    var folderDipilih by rememberSaveable { mutableStateOf(false) }
    var pemilihDibuka by rememberSaveable { mutableStateOf(false) }
    val pemilihAwal = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri == null) onTutup() else {
            simpanFolderPilihan(ctx, uri)
            folderDipilih = true
        }
    }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        if (!pemilihDibuka) {
            pemilihDibuka = true
            // Folder sudah dipilih dan izin hidup: dialog
            // tidak membuka pemilih lagi. Izin hilang:
            // pilihan kembali folder aplikasi, tanpa pemilih.
            PengelolaUnduhan.bersihkanFolderHilang(ctx)
            if (PengelolaUnduhan.folderPilihan(ctx) != null ||
                Simpanan.folderUnduhanUri(ctx).isNotBlank()) {
                folderDipilih = true
            } else {
                // Belum pernah memilih: pemilih sekali.
                // HP tanpa pemilih: folder bawaan aplikasi.
                runCatching {
                    pemilihAwal.launch(null)
                }.onFailure { folderDipilih = true }
            }
        }
    }
    if (!folderDipilih) return
    var memuat by remember { mutableStateOf(true) }
    var galat by remember { mutableStateOf("") }
    var ulang by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    // kualitas tersedia per audio: "ja"/"en" -> kualitas -> byte.
    var tersedia by remember {
        mutableStateOf<Map<String, Map<Int, Long>>>(emptyMap()) }
    var subTersedia by remember { mutableStateOf<List<String>>(emptyList()) }
    // 0 = Otomatis (bawaan).
    // Pilihan awal ikut kualitas/mode yang sedang ditonton
    // dari pemutar; simpanan global tidak ditimpa.
    val kualitasAwal = remember {
        kualitasTonton?.takeIf { it in listOf(360, 480, 720, 1080) }
            ?: Simpanan.kualitasUnduhan(ctx) }
    var pilihanKualitas by remember {
        mutableIntStateOf(kualitasAwal) }
    var kualitasDiketuk by remember { mutableStateOf(false) }
    val audioDiminta = remember { audioTonton ?: Simpanan.bahasaAudio(ctx) }
    var audio by remember { mutableStateOf(audioDiminta) }
    var wifiSaja by remember {
        mutableStateOf(Simpanan.wifiSajaUnduhan(ctx)) }
    val subDiminta = remember { subTonton ?: Simpanan.bahasaSub(ctx) }
    // Dub Inggris diunduh tanpa subtitel; selain itu ikut yang ditonton.
    val pilihanSub = if (audio == "en") "off" else subDiminta
    val izinNotif = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()) { }

    LaunchedEffect(judul.id, episodeList, ulang) {
        memuat = true; galat = ""
        val ep = episodeList.firstOrNull() ?: judul.episodePertama
        val calon = withTimeoutOrNull(60_000) {
            Sumber.calon(judul.id, ep, paksaSegar = true,
                cadanganId = judul.cadanganId,
                cadanganRute = judul.cadanganRute,
                bersihTambahan = judul.bersihTambahan,
                tolakPenyedia = judul.tolakPenyedia,
                cadanganEpisode = judul.cadanganEpisode,
                judulTeks = judul.judul,
                donghua = "donghua" in judul.baris,
                tungguSemua = true)
        } ?: emptyList()
        val bersih = calon.filter { it.bersih && it.selaras }
        if (bersih.isEmpty()) {
            galat = ctx.getString(R.string.sumber_belum_ditemukan)
            memuat = false
            return@LaunchedEffect
        }
        subTersedia = bersih.flatMap { it.subs }.map { it.lang }
            .distinct()
        val hasil = mutableMapOf<String, Map<Int, Long>>()
        for ((kodeAudio, dub) in listOf("ja" to false, "en" to true)) {
            val gabung = mutableMapOf<Int, Long>()
            for (c in bersih.filter { it.dub == dub }.take(4)) {
                val probe = withContext(Dispatchers.IO) {
                    runCatching {
                        MesinUnduh.probeKualitas(Katalog.http, c,
                            judul.durasiDetik)
                    }.getOrDefault(emptyMap())
                }
                probe.forEach { (k, v) ->
                    if (k !in gabung || v < (gabung[k] ?: Long.MAX_VALUE))
                        gabung[k] = v
                }
            }
            if (gabung.isNotEmpty()) hasil[kodeAudio] = gabung
        }
        tersedia = hasil
        // Audio tersimpan tidak tersedia di judul ini: tampilkan
        // Jepang apa adanya di dialog, pilihan global tidak dihapus
        // sampai penonton benar menekan unduh.
        if (audio !in hasil && "ja" in hasil) audio = "ja"
        if (pilihanKualitas !in (hasil[audio] ?: emptyMap()))
            pilihanKualitas = 0
        memuat = false
    }

    val kualitasAudio = tersedia[audio] ?: emptyMap()
    val wifiDipakai = wifiSaja || PengelolaUnduhan.adaWifi(ctx)
    val kualitasOtomatis = Simpanan.kualitasUnduhOtomatis(
        kualitasAudio.keys, wifiDipakai,
        Simpanan.batasKualitasJaringan(ctx, wifiDipakai))
    val kualitas = if (pilihanKualitas == 0) kualitasOtomatis
        else pilihanKualitas
    val perkiraanSatu = kualitasAudio[kualitas] ?: 0L
    val perkiraanTotal = perkiraanSatu * episodeList.size
    val ruang = PengelolaUnduhan.ruangKosong(ctx)
    val ruangCukup = perkiraanTotal <= 0 ||
        ruang > perkiraanTotal + 50L * 1024 * 1024
    val subHilang = com.animekit.app.data.subWajibHilang(
        pilihanSub, subTersedia)
    val bisaUnduh = !memuat && galat.isEmpty() &&
        kualitas in kualitasAudio && ruangCukup &&
        subHilang.isEmpty()
    val subIkut = MesinUnduh.bahasaSubUnduhanPilihan(
        pilihanSub, subTersedia)
    val subIdAda = "id" in subTersedia || subTersedia.isNotEmpty()
    val subEnAda = "en" in subTersedia

    val teksSubHilang = if (subHilang.isEmpty()) ""
        else androidx.compose.ui.res.stringResource(
            R.string.galat_sub_tidak_tersedia,
            subHilang.joinToString("+").uppercase())
    // Tanpa pilihan: langsung antre memakai bawaan di Pengaturan.
    val masalah = when {
        memuat -> ""
        galat.isNotEmpty() -> galat
        subHilang.isNotEmpty() -> teksSubHilang
        kualitas !in kualitasAudio -> ctx.getString(R.string.sumber_belum_ditemukan)
        !ruangCukup -> ctx.getString(R.string.ruang_tidak_cukup)
        else -> ""
    }
    androidx.compose.runtime.LaunchedEffect(memuat) {
        if (!bisaUnduh) return@LaunchedEffect
        if (Build.VERSION.SDK_INT >= 33) runCatching {
            izinNotif.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        // Kualitas bawaan tidak ada di judul ini: beri tahu penggantinya.
        val bawaan = kualitasAwal
        val catatan = if (bawaan != 0 && bawaan != kualitas)
            "${bawaan}p → ${kualitas}p. " else ""
        val catatanAudio = if (audio != audioDiminta)
            ctx.getString(R.string.inggris_diganti) + " " else ""
        var baru = 0
        var sudahAda = 0
        for (ep in episodeList) {
            val (_, dibuat) = PengelolaUnduhan.antrekan(ctx,
                ItemUnduhan(
                    id = judul.id, episode = ep,
                    judul = judul.judul, poster = judul.poster,
                    banner = judul.banner, kualitas = kualitas,
                    audio = audio, subBahasa = subIkut,
                    subPilihan = pilihanSub,
                    bytePerkiraan = perkiraanSatu,
                    durasiDetik = judul.durasiDetik,
                    cadanganId = judul.cadanganId,
                    cadanganRute = judul.cadanganRute,
                    bersihTambahan = judul.bersihTambahan,
                    tolakPenyedia = judul.tolakPenyedia,
                    cadanganEpisode = judul.cadanganEpisode,
                    donghua = "donghua" in judul.baris))
            if (dibuat) baru++ else sudahAda++
        }
        onSelesai(catatan + catatanAudio + when {
            baru > 0 && sudahAda > 0 ->
                ctx.getString(R.string.antre_campur, baru, sudahAda)
            baru == 1 -> ctx.getString(R.string.antre_satu)
            baru > 0 -> ctx.getString(R.string.antre_banyak, baru)
            else -> ctx.getString(R.string.sudah_di_unduhan)
        })
    }

    if (!bisaUnduh) LembarDialog(
        onDismissRequest = onTutup,
        title = { Text(androidx.compose.ui.res.stringResource(R.string.unduhan)) },
        text = {
            if (memuat) Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp), color = Putih)
                Spacer(Modifier.width(12.dp))
                Text(androidx.compose.ui.res.stringResource(R.string.memeriksa_kualitas),
                    color = Putih, fontSize = 13.sp)
            } else Text(masalah, color = Putih, fontSize = 13.sp)
        },
        confirmButton = {
            // Gagal: aksi utama mengulang pemeriksaan, Batal di sebelahnya.
            if (memuat) TextButton(onTutup) {
                Text(androidx.compose.ui.res.stringResource(R.string.batal)) }
            else TextButton({ memuat = true; ulang++ }) {
                Text(androidx.compose.ui.res.stringResource(R.string.coba_lagi)) }
        },
        dismissButton = if (memuat) null else { {
            TextButton(onTutup) { Text(androidx.compose.ui.res.stringResource(R.string.batal)) }
        } })
}

@Composable
private fun BarisPilihUnduh(label: String, dipilih: Boolean,
                            aktif: Boolean, onKlik: () -> Unit) {
    Row(Modifier.fillMaxWidth()
        .clickable(enabled = aktif) { onKlik() }
        .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(20.dp), Alignment.Center) {
            if (dipilih) Icon(Icons.Filled.Check, null, tint = Putih,
                modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.width(8.dp))
        Text(label, color = if (aktif) Putih else TintaLembut,
            fontSize = 14.sp,
            fontWeight = if (dipilih) FontWeight.Bold
            else FontWeight.Normal)
    }
}

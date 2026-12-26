package com.animekit.app.ui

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
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
    var wifiSaja by remember {
        mutableStateOf(Simpanan.wifiSajaUnduhan(ctx)) }
    var hapusItem by remember { mutableStateOf<ItemUnduhan?>(null) }

    hapusItem?.let { item ->
        AlertDialog(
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
                }) { Text(androidx.compose.ui.res.stringResource(R.string.hapus), color = Putih) }
            },
            dismissButton = {
                TextButton({ hapusItem = null }) { Text(androidx.compose.ui.res.stringResource(R.string.batal)) }
            })
    }

    Column(Modifier.fillMaxSize().background(Hitam)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp,
            vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(androidx.compose.ui.res.stringResource(
                    R.string.unduhan_jumlah, items.size,
                    formatUkuran(PengelolaUnduhan.totalTerpakai(ctx))),
                    color = Putih, fontWeight = FontWeight.Bold,
                    fontSize = 13.sp)
                Text(androidx.compose.ui.res.stringResource(
                    R.string.ruang_kosong_tersimpan,
                    formatUkuran(PengelolaUnduhan.ruangKosong(ctx))),
                    color = TintaLembut, fontSize = 12.sp)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(androidx.compose.ui.res.stringResource(R.string.wifi_saja), color = Putih, fontSize = 12.sp)
                Switch(checked = wifiSaja, onCheckedChange = { v ->
                    wifiSaja = v
                    Simpanan.ubahWifiSajaUnduhan(ctx, v)
                    if (!v) items.filter {
                        it.status == StatusUnduhan.TUNGGU_WIFI
                    }.forEach { PengelolaUnduhan.lanjut(ctx, it.kunci) }
                }, colors = SwitchDefaults.colors(
                    checkedThumbColor = Hitam,
                    checkedTrackColor = Putih,
                    uncheckedThumbColor = TintaLembut,
                    uncheckedTrackColor = KremGelap))
            }
        }
        if (items.isEmpty()) {
            Column(Modifier.fillMaxSize().padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center) {
                Icon(Icons.Filled.Download, null, tint = TintaLembut,
                    modifier = Modifier.size(32.dp))
                Spacer(Modifier.height(8.dp))
                Text(androidx.compose.ui.res.stringResource(
                    R.string.belum_ada_unduhan),
                    color = TintaLembut, fontSize = 13.sp,
                    lineHeight = 19.5.sp)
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
            .clip(RoundedCornerShape(4.dp)).background(KremGelap)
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
            runCatching {
                ctx.contentResolver.takePersistableUriPermission(uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            }
            val namaBaru = runCatching {
                val dokumen = DocumentsContract
                    .buildDocumentUriUsingTree(uri,
                        DocumentsContract.getTreeDocumentId(uri))
                ctx.contentResolver.query(dokumen,
                    arrayOf(OpenableColumns.DISPLAY_NAME),
                    null, null, null)?.use { kursor ->
                    if (kursor.moveToFirst()) kursor.getString(0)
                    else null
                }
            }.getOrNull()?.takeIf { it.isNotBlank() }
                ?: uri.lastPathSegment?.substringAfterLast(":")
                ?: ctx.getString(R.string.folder_pilihan)
            Simpanan.ubahFolderUnduhan(ctx, uri.toString(), namaBaru)
            nama = PengelolaUnduhan.namaFolderTujuan(ctx)
        }
        // Batal memilih: folder lama/default tetap berlaku.
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(androidx.compose.ui.res.stringResource(R.string.folder_tujuan), color = Putih, fontSize = 13.sp)
            Text(nama, color = TintaLembut, fontSize = 12.sp,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        TextButton(onClick = { pemilih.launch(null) }) {
            Text(if (Simpanan.folderUnduhanUri(ctx).isBlank())
                androidx.compose.ui.res.stringResource(R.string.pilih_folder)
            else androidx.compose.ui.res.stringResource(R.string.ganti), color = Putih)
        }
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
                       onSelesai: (String) -> Unit) {
    val ctx = LocalContext.current
    var memuat by remember { mutableStateOf(true) }
    var galat by remember { mutableStateOf("") }
    // kualitas tersedia per audio: "ja"/"en" -> kualitas -> byte.
    var tersedia by remember {
        mutableStateOf<Map<String, Map<Int, Long>>>(emptyMap()) }
    var subTersedia by remember { mutableStateOf<List<String>>(emptyList()) }
    // 0 = Otomatis (bawaan).
    var pilihanKualitas by remember {
        mutableIntStateOf(Simpanan.kualitasUnduhan(ctx)) }
    var kualitasDiketuk by remember { mutableStateOf(false) }
    var audio by remember { mutableStateOf(Simpanan.bahasaAudio(ctx)) }
    var wifiSaja by remember {
        mutableStateOf(Simpanan.wifiSajaUnduhan(ctx)) }
    var pilihanSub by remember {
        mutableStateOf(Simpanan.pilihanSubUnduhan(ctx)) }
    val izinNotif = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()) { }

    LaunchedEffect(judul.id, episodeList) {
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
    val bisaUnduh = !memuat && galat.isEmpty() &&
        kualitas in kualitasAudio && ruangCukup
    val subIkut = MesinUnduh.bahasaSubUnduhanPilihan(
        pilihanSub, subTersedia)
    val subIdAda = "id" in subTersedia || subTersedia.isNotEmpty()
    val subEnAda = "en" in subTersedia

    AlertDialog(
        onDismissRequest = onTutup,
        title = {
            Text(if (episodeList.size == 1)
                androidx.compose.ui.res.stringResource(R.string.unduh_episode, episodeList.first())
            else androidx.compose.ui.res.stringResource(R.string.unduh_banyak_episode,
                episodeList.size))
        },
        text = {
            Column {
                if (memuat) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp), color = Putih)
                        Spacer(Modifier.width(12.dp))
                        Text(androidx.compose.ui.res.stringResource(R.string.memeriksa_kualitas),
                            color = Putih, fontSize = 13.sp)
                    }
                } else if (galat.isNotEmpty()) {
                    Text(galat, color = Putih, fontSize = 13.sp)
                } else {
                    Text(androidx.compose.ui.res.stringResource(R.string.kualitas), color = TintaLembut, fontSize = 12.sp)
                    BarisPilihUnduh(
                        label = androidx.compose.ui.res.stringResource(
                            R.string.otomatis_kualitas, kualitasOtomatis),
                        dipilih = pilihanKualitas == 0,
                        aktif = true) {
                        pilihanKualitas = 0; kualitasDiketuk = true }
                    listOf(480, 720, 1080).forEach { k ->
                        val ada = k in kualitasAudio
                        BarisPilihUnduh(
                            label = "${k}p" + if (ada)
                                " · " + androidx.compose.ui.res.stringResource(R.string.perkiraan,
                                    formatUkuran(kualitasAudio[k] ?: 0)) +
                                    if (episodeList.size > 1)
                                        " " + androidx.compose.ui.res.stringResource(R.string.per_episode)
                                    else ""
                            else " · " + androidx.compose.ui.res.stringResource(R.string.tidak_tersedia),
                            dipilih = pilihanKualitas == k,
                            aktif = ada) {
                            pilihanKualitas = k; kualitasDiketuk = true }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(androidx.compose.ui.res.stringResource(R.string.audio), color = TintaLembut, fontSize = 12.sp)
                    BarisPilihUnduh(androidx.compose.ui.res.stringResource(R.string.jepang), audio == "ja",
                        aktif = "ja" in tersedia) { audio = "ja" }
                    BarisPilihUnduh(
                        if ("en" in tersedia) androidx.compose.ui.res.stringResource(R.string.dub_inggris)
                        else androidx.compose.ui.res.stringResource(R.string.dub_inggris) + " · " +
                            androidx.compose.ui.res.stringResource(R.string.tidak_tersedia),
                        audio == "en", aktif = "en" in tersedia) {
                        audio = "en"
                        if (pilihanKualitas !in (tersedia["en"] ?: emptyMap()))
                            pilihanKualitas = 0
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(androidx.compose.ui.res.stringResource(R.string.subtitel_tertanam), color = TintaLembut,
                        fontSize = 12.sp)
                    BarisPilihUnduh(
                        androidx.compose.ui.res.stringResource(R.string.sub_id_en) +
                            if (subIdAda && subEnAda) ""
                            else " · " + androidx.compose.ui.res.stringResource(
                                R.string.tidak_lengkap_tersedia),
                        pilihanSub == "id+en",
                        aktif = subIdAda && subEnAda) {
                        pilihanSub = "id+en" }
                    BarisPilihUnduh(
                        androidx.compose.ui.res.stringResource(R.string.sub_id_saja) +
                            if (subIdAda) "" else " · " +
                                androidx.compose.ui.res.stringResource(R.string.tidak_tersedia),
                        pilihanSub == "id", aktif = subIdAda) {
                        pilihanSub = "id" }
                    BarisPilihUnduh(
                        androidx.compose.ui.res.stringResource(R.string.sub_en_saja) +
                            if (subEnAda) "" else " · " +
                                androidx.compose.ui.res.stringResource(R.string.tidak_tersedia),
                        pilihanSub == "en", aktif = subEnAda) {
                        pilihanSub = "en" }
                    BarisPilihUnduh(androidx.compose.ui.res.stringResource(R.string.tanpa_sub),
                        pilihanSub == "off", aktif = true) {
                        pilihanSub = "off" }
                    Text(if (pilihanSub == "off")
                        androidx.compose.ui.res.stringResource(R.string.hasil_tanpa_sub)
                    else androidx.compose.ui.res.stringResource(R.string.hasil_dengan_sub),
                        color = TintaLembut, fontSize = 12.sp)
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(androidx.compose.ui.res.stringResource(R.string.wifi_saja), color = Putih,
                                fontSize = 13.sp)
                            Text(if (wifiSaja &&
                                    !PengelolaUnduhan.adaWifi(ctx))
                                androidx.compose.ui.res.stringResource(R.string.wifi_bukan_sekarang)
                            else androidx.compose.ui.res.stringResource(R.string.hemat_kuota),
                                color = TintaLembut, fontSize = 12.sp)
                        }
                        Switch(checked = wifiSaja, onCheckedChange = {
                            wifiSaja = it
                        }, colors = SwitchDefaults.colors(
                            checkedThumbColor = Hitam,
                            checkedTrackColor = Putih,
                            uncheckedThumbColor = TintaLembut,
                            uncheckedTrackColor = KremGelap))
                    }
                    Spacer(Modifier.height(8.dp))
                    BarisFolderUnduhan()
                    Spacer(Modifier.height(8.dp))
                    Text(androidx.compose.ui.res.stringResource(R.string.perkiraan_total,
                        formatUkuran(perkiraanTotal),
                        formatUkuran(ruang)),
                        color = if (ruangCukup) TintaLembut
                        else Color(0xFFFF8A80), fontSize = 12.sp)
                    if (!ruangCukup) Text(
                        androidx.compose.ui.res.stringResource(R.string.ruang_tidak_cukup),
                        color = Color(0xFFFF8A80), fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = bisaUnduh, onClick = {
                if (Build.VERSION.SDK_INT >= 33) runCatching {
                    izinNotif.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                if (kualitasDiketuk)
                    Simpanan.ubahKualitasUnduhan(ctx, pilihanKualitas)
                Simpanan.ubahBahasaAudio(ctx, audio)
                Simpanan.ubahWifiSajaUnduhan(ctx, wifiSaja)
                Simpanan.ubahPilihanSubUnduhan(ctx, pilihanSub)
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
                onSelesai(when {
                    baru > 0 && sudahAda > 0 ->
                        ctx.getString(R.string.antre_campur, baru, sudahAda)
                    baru == 1 -> ctx.getString(R.string.antre_satu)
                    baru > 0 -> ctx.getString(R.string.antre_banyak, baru)
                    else -> ctx.getString(R.string.sudah_di_unduhan)
                })
            }) { Text(androidx.compose.ui.res.stringResource(R.string.unduh), color = if (bisaUnduh) Putih
                else TintaLembut) }
        },
        dismissButton = {
            TextButton(onTutup) { Text(androidx.compose.ui.res.stringResource(R.string.batal)) }
        })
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

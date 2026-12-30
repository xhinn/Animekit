package com.animekit.app.ui

import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.animekit.app.data.AniList
import com.animekit.app.data.Judul
import com.animekit.app.R
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.animekit.app.data.Tayang
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun LayarJadwal(daftarMentah: List<Judul>, onDetail: (Judul) -> Unit) {
    val daftar = daftarMentah.filter { !it.sembunyi }
    // Tujuh hari mulai hari ini, mengikuti zona waktu HP.
    val batas = remember {
        val c = Calendar.getInstance()
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0)
        List(8) { (c.timeInMillis / 1000).also { c.add(Calendar.DAY_OF_MONTH, 1) } }
    }
    var semua by remember { mutableStateOf<List<Tayang>?>(null) }
    var memuat by remember { mutableStateOf(true) }
    var ulang by remember { mutableIntStateOf(0) }
    var dipilih by rememberSaveable { mutableIntStateOf(0) }
    val gulir = rememberLazyListState()
    LaunchedEffect(ulang) {
        memuat = true
        semua = AniList.jadwal(daftar.map { it.id }, batas.first() - 1, batas.last())
        memuat = false
    }
    // Nama hari/jam mengikuti locale Bahasa Aplikasi, bukan
    // dipaksa Indonesia.
    val lokal = LocalContext.current.resources.configuration.locales
        .let { if (it.isEmpty) null else it[0] }
        ?: Locale.getDefault()
    val hari = SimpleDateFormat("EEE d", lokal)
    val jam = SimpleDateFormat("HH.mm", lokal)
    Column(Modifier.fillMaxSize()) {
        Text(stringResource(R.string.jadwal), Modifier.statusBarsPadding().padding(20.dp, 14.dp),
            style = MaterialTheme.typography.displaySmall)
        LazyRow(contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items((0..6).toList()) { i ->
                val aktif = i == dipilih
                ChipApp(if (i == 0) stringResource(R.string.hari_ini) else hari.format(Date(batas[i] * 1000)),
                    aktif = aktif, ukuran = 14, sudut = 20, padH = 16, padV = 9) { dipilih = i }
            }
        }
        val hariDipilih = dipilih.coerceIn(0, 6)
        val isi = semua?.filter { it.waktu >= batas[hariDipilih] &&
            it.waktu < batas[hariDipilih + 1] }
        val pesan = when {
            memuat -> null
            isi == null -> stringResource(R.string.jadwal_gagal)
            isi.isEmpty() -> stringResource(R.string.jadwal_kosong)
            else -> null
        }
        if (memuat) KerangkaJadwal()
        else if (pesan != null) Text(pesan,
            Modifier.fillMaxWidth().clickable(enabled = !memuat) { ulang++ }.padding(32.dp),
            color = TintaLembut)
        else LazyColumn(state = gulir, contentPadding = PaddingValues(20.dp, 16.dp, 20.dp, ruangBawah()),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(isi.orEmpty()) { t ->
                val j = daftar.firstOrNull { it.id == t.id } ?: return@items
                androidx.compose.runtime.LaunchedEffect(j.id) {
                    com.animekit.app.data.SinopsisPrefetch.antre(j)
                }
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Kartu)
                    .clickable { onDetail(j) }.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Gambar(j.poster, j.judul, Modifier.size(52.dp, 74.dp)
                        .clip(RoundedCornerShape(10.dp)), contentScale = ContentScale.Crop)
                    Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                        Text(j.judul, style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.episode_nomor, t.episode), color = TintaLembut)
                    }
                    Text(jam.format(Date(t.waktu * 1000)), color = Vermillion)
                }
            }
        }
    }
}


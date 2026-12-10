package com.mkvplay.app.ui

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mkvplay.app.data.EpisodeKelompok
import com.mkvplay.app.data.JudulKelompok
import com.mkvplay.app.data.PilihanKualitas
import com.mkvplay.app.tg.PosterGudang
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

fun fmtUkuran(byte: Long): String = when {
    byte >= 1_000_000_000 -> "%.2f GB".format(byte / 1e9)
    byte >= 1_000_000 -> "%.0f MB".format(byte / 1e6)
    else -> "$byte byte"
}

private fun fmtDurasi(detik: Int): String {
    if (detik <= 0) return ""
    val m = detik / 60
    val s = detik % 60
    return if (m >= 60) "%d:%02d:%02d".format(m / 60, m % 60, s)
    else "%d:%02d".format(m, s)
}

/**
 * Gambar poster judul: diunduh dari kanal lewat [muatPoster] (sudah
 * di-cache di aplikasi), ditampilkan memenuhi bingkai. Judul tanpa
 * poster tampil sebagai kartu polos berisi huruf awal judulnya.
 */
@Composable
private fun GambarPoster(
    judul: String,
    poster: PosterGudang?,
    muatPoster: suspend (PosterGudang) -> String?,
    modifier: Modifier = Modifier,
) {
    val bitmap by produceState<ImageBitmap?>(null, poster?.pesanId) {
        value = null
        val p = poster ?: return@produceState
        // Coba beberapa kali: unduhan poster kadang gagal di awal
        // saat TDLib masih sibuk (beranda menampilkan huruf awal
        // padahal poster ada di kanal; halaman judul yang dibuka
        // belakangan berhasil karena TDLib sudah siap).
        for (coba in 0 until 3) {
            if (coba > 0) delay(1000)
            val path = runCatching { muatPoster(p) }.getOrNull() ?: continue
            val bmp = withContext(Dispatchers.IO) {
                runCatching {
                    val batas = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(path, batas)
                    var sampel = 1
                    while (batas.outWidth / (sampel * 2) >= 600) sampel *= 2
                    BitmapFactory.decodeFile(
                        path,
                        BitmapFactory.Options().apply { inSampleSize = sampel },
                    )?.asImageBitmap()
                }.getOrNull()
            }
            if (bmp != null) {
                value = bmp
                return@produceState
            }
        }
    }

    Box(
        modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp,
                contentDescription = "Poster $judul",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            Text(
                text = judul.trim().firstOrNull()?.uppercase() ?: "?",
                style = MaterialTheme.typography.displayMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Beranda Animekit — tampilan independen penuh: kisi kartu judul
 * bergambar poster; ketuk judul membuka daftar episodenya dengan
 * poster sebagai kepala. Ketuk episode langsung memutar dengan
 * kualitas terakhir (bawaan 720p); ganti kualitas dari dalam pemutar.
 */
@Composable
fun LayarDaftar(
    daftar: List<JudulKelompok>?,
    galat: String?,
    kualitasTerakhir: String,
    muatPoster: suspend (PosterGudang) -> String?,
    onPutar: (EpisodeKelompok, PilihanKualitas) -> Unit,
    onKeluar: () -> Unit,
    onMuatUlang: () -> Unit,
) {
    var judulDipilih by remember { mutableStateOf<JudulKelompok?>(null) }

    // Judul terpilih mengikuti data terbaru (mis. sesudah muat ulang).
    val judulAktif = judulDipilih?.let { dipilih ->
        daftar?.firstOrNull { it.judul.equals(dipilih.judul, ignoreCase = true) }
    }

    BackHandler(enabled = judulAktif != null) { judulDipilih = null }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (judulAktif != null) {
                IconButton(onClick = { judulDipilih = null }) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Kembali ke beranda",
                    )
                }
            }
            Text(
                text = judulAktif?.judul ?: "Animekit",
                style = MaterialTheme.typography.headlineMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onKeluar) {
                Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = "Keluar")
            }
        }

        when {
            galat != null -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = galat,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = onMuatUlang) { Text("Coba lagi") }
                }
            }

            daftar == null -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(12.dp))
                        Text("Menyiapkan daftar tontonan…")
                    }
                }
            }

            daftar.isEmpty() -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Belum ada tontonan.")
                }
            }

            judulAktif != null -> {
                // Halaman judul: poster sebagai kepala + daftar episode.
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    item(key = "kepala|${judulAktif.judul.lowercase()}") {
                        GambarPoster(
                            judul = judulAktif.judul,
                            poster = judulAktif.poster,
                            muatPoster = muatPoster,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f),
                        )
                    }
                    items(
                        judulAktif.episode,
                        key = { "ep|${it.kunciPosisi}" },
                    ) { episode ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    // Langsung putar dengan kualitas
                                    // terakhir (bawaan 720p); ganti
                                    // kualitas dari dalam pemutar.
                                    val pilihan = episode.pilihan
                                        .firstOrNull { it.label == kualitasTerakhir }
                                        ?: episode.pilihan.firstOrNull()
                                    pilihan?.let { onPutar(episode, it) }
                                }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Filled.PlayArrow,
                                contentDescription = "Putar",
                                modifier = Modifier.padding(end = 12.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = episode.namaEpisode,
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                val rincian = fmtDurasi(episode.durasiDetik)
                                if (rincian.isNotBlank()) {
                                    Text(
                                        text = rincian,
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            else -> {
                // Beranda: kisi kartu judul bergambar poster.
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 150.dp),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(
                        daftar,
                        key = { "judul|${it.judul.lowercase()}" },
                    ) { judul ->
                        Card(
                            onClick = { judulDipilih = judul },
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Column {
                                GambarPoster(
                                    judul = judul.judul,
                                    poster = judul.poster,
                                    muatPoster = muatPoster,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(2f / 3f),
                                )
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        text = judul.judul,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${judul.episode.size} episode",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.Gray,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

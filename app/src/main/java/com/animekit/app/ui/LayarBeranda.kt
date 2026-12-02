package com.animekit.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.animekit.app.config.CatatanRiwayat
import com.animekit.app.sumber.Judul
import com.animekit.app.sumber.Sumber

@Composable
fun LayarBeranda(
    sumber: Sumber,
    riwayat: List<CatatanRiwayat>,
    onBukaJudul: (Judul) -> Unit,
    onLanjut: (CatatanRiwayat) -> Unit
) {
    var daftar by remember { mutableStateOf<List<Judul>?>(null) }
    var galat by remember { mutableStateOf<String?>(null) }
    var kunciMuat by remember { mutableStateOf(0) }

    LaunchedEffect(sumber, kunciMuat) {
        galat = null
        try {
            daftar = sumber.beranda()
        } catch (e: Exception) {
            galat = "Daftar anime tidak bisa diambil dari ${sumber.nama}. " +
                "Periksa sambungan internet, lalu coba lagi."
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (riwayat.isNotEmpty()) {
            Text(
                text = "Lanjut Menonton",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp)
            )
            LazyRow(modifier = Modifier.padding(horizontal = 8.dp)) {
                items(riwayat, key = { it.episode.alamat }) { catatan ->
                    KartuRiwayat(catatan = catatan, onKlik = { onLanjut(catatan) })
                }
            }
        }

        Text(
            text = "Sedang Tayang & Terbaru · ${sumber.nama}",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp)
        )

        when {
            galat != null -> KotakPesan(
                pesan = galat!!,
                aksiLabel = "Coba lagi",
                onAksi = { kunciMuat++ }
            )
            daftar == null -> CircularProgressIndicator(
                modifier = Modifier.padding(24.dp)
            )
            daftar!!.isEmpty() -> KotakPesan("Belum ada judul yang terbaca dari sumber.")
            else -> LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp)
            ) {
                items(daftar!!, key = { it.id }) { judul ->
                    KartuPoster(judul = judul, onKlik = { onBukaJudul(judul) })
                }
            }
        }
    }
}

@Composable
private fun KartuRiwayat(catatan: CatatanRiwayat, onKlik: () -> Unit) {
    Column(
        modifier = Modifier
            .width(150.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onKlik)
            .padding(4.dp)
    ) {
        AsyncImage(
            model = catatan.judul.poster,
            contentDescription = catatan.judul.judul,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .height(84.dp)
                .clip(RoundedCornerShape(10.dp))
        )
        Text(
            text = catatan.judul.judul,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp)
        )
        Text(
            text = catatan.episode.judul,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

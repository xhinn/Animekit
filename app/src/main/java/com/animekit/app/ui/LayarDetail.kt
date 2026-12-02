package com.animekit.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.animekit.app.sumber.Episode
import com.animekit.app.sumber.Judul
import com.animekit.app.sumber.JudulDetail
import com.animekit.app.sumber.Sumber

@Composable
fun LayarDetail(
    sumber: Sumber,
    judul: Judul,
    favoritAwal: Boolean,
    onAlihFavorit: (Judul) -> Boolean,
    onPutar: (Judul, Episode) -> Unit
) {
    var detail by remember { mutableStateOf<JudulDetail?>(null) }
    var galat by remember { mutableStateOf<String?>(null) }
    var kunciMuat by remember { mutableStateOf(0) }
    var favorit by remember { mutableStateOf(favoritAwal) }

    LaunchedEffect(judul.alamat, kunciMuat) {
        galat = null
        try {
            detail = sumber.detail(judul)
        } catch (e: Exception) {
            galat = "Detail judul tidak bisa diambil. Periksa sambungan, lalu coba lagi."
        }
    }

    val tampil = detail?.judul ?: judul

    LazyColumn(modifier = Modifier.fillMaxSize()) {
        item {
            Column(modifier = Modifier.padding(16.dp)) {
                if (tampil.poster != null) {
                    AsyncImage(
                        model = tampil.poster,
                        contentDescription = tampil.judul,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = 12.dp)
                ) {
                    Text(
                        text = tampil.judul,
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { favorit = onAlihFavorit(tampil) }) {
                        Icon(
                            imageVector = if (favorit) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            contentDescription = if (favorit) "Hapus dari favorit" else "Tambah ke favorit",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                val sinopsis = detail?.sinopsis
                if (!sinopsis.isNullOrBlank()) {
                    Text(
                        text = sinopsis,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
                Text(
                    text = "Daftar Episode",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 20.dp, bottom = 4.dp)
                )
            }
        }

        when {
            galat != null -> item {
                KotakPesan(pesan = galat!!, aksiLabel = "Coba lagi", onAksi = { kunciMuat++ })
            }
            detail == null -> item {
                CircularProgressIndicator(modifier = Modifier.padding(24.dp))
            }
            detail!!.episode.isEmpty() -> item {
                KotakPesan("Belum ada episode yang terbaca untuk judul ini.")
            }
            else -> items(detail!!.episode, key = { it.alamat }) { ep ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPutar(tampil, ep) }
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = ep.judul,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(start = 12.dp)
                    )
                }
                HorizontalDivider()
            }
        }
    }
}

package com.animekit.app.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.animekit.app.sumber.Judul

@Composable
fun LayarFavorit(
    favorit: List<Judul>,
    onBukaJudul: (Judul) -> Unit
) {
    if (favorit.isEmpty()) {
        KotakPesan("Belum ada favorit. Buka satu judul, lalu ketuk hati di halamannya.")
        return
    }
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 8.dp, vertical = 8.dp)
    ) {
        items(favorit, key = { it.id }) { judul ->
            KartuPoster(judul = judul, onKlik = { onBukaJudul(judul) })
        }
    }
}

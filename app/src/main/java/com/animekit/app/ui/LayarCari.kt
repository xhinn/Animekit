package com.animekit.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.animekit.app.sumber.Judul
import com.animekit.app.sumber.Sumber

@Composable
fun LayarCari(
    sumber: Sumber,
    onBukaJudul: (Judul) -> Unit
) {
    var kata by remember { mutableStateOf("") }
    var kataJalan by remember { mutableStateOf("") }
    var hasil by remember { mutableStateOf<List<Judul>?>(null) }
    var galat by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(kataJalan) {
        if (kataJalan.isBlank()) {
            hasil = null
            galat = null
            return@LaunchedEffect
        }
        galat = null
        hasil = null
        try {
            hasil = sumber.cari(kataJalan)
        } catch (e: Exception) {
            galat = "Pencarian gagal. Periksa sambungan internet, lalu coba lagi."
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = kata,
            onValueChange = { kata = it },
            label = { Text("Cari anime") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { kataJalan = kata.trim() }),
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        )

        when {
            kataJalan.isBlank() ->
                KotakPesan("Ketik judul anime, lalu tekan cari di papan ketik.")
            galat != null -> KotakPesan(galat!!)
            hasil == null -> CircularProgressIndicator(modifier = Modifier.padding(24.dp))
            hasil!!.isEmpty() -> KotakPesan("Tidak ada hasil untuk \"$kataJalan\".")
            else -> LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp)
            ) {
                items(hasil!!, key = { it.id }) { judul ->
                    KartuPoster(judul = judul, onKlik = { onBukaJudul(judul) })
                }
            }
        }
    }
}

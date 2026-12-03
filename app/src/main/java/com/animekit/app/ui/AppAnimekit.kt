package com.animekit.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.media3.common.util.UnstableApi
import com.animekit.app.config.KonfigurasiPintu
import com.animekit.app.config.Pintu
import com.animekit.app.config.TokoLokal
import com.animekit.app.putar.LayarPutar
import com.animekit.app.sumber.Episode
import com.animekit.app.sumber.Judul
import com.animekit.app.sumber.Sumber
import com.animekit.app.sumber.buatSemuaSumber
import com.animekit.app.sumber.buatSumber

/** Tujuan layar dalam navigasi tumpukan sederhana. */
sealed interface Tujuan {
    data object Beranda : Tujuan
    data object Cari : Tujuan
    data object Favorit : Tujuan
    data class Detail(val judul: Judul) : Tujuan
    data class Putar(val judul: Judul, val episode: Episode) : Tujuan
    data class Web(val alamat: String) : Tujuan
}

@OptIn(ExperimentalMaterial3Api::class)
@UnstableApi
@Composable
fun AnimekitApp() {
    val konteks = LocalContext.current
    val toko = remember { TokoLokal(konteks) }

    var pintu by remember { mutableStateOf<Pintu?>(null) }
    var galatKonfig by remember { mutableStateOf<String?>(null) }
    var kunciKonfig by remember { mutableStateOf(0) }

    LaunchedEffect(kunciKonfig) {
        galatKonfig = null
        try {
            pintu = KonfigurasiPintu.muat(konteks)
        } catch (e: Exception) {
            galatKonfig = "Konfigurasi tidak bisa diambil. Periksa sambungan internet, lalu coba lagi."
        }
    }

    // Sumber bawaan: "semua" (gabungan semua sumber, tanpa duplikat judul).
    // Pilihan lama pengguna tetap dihormati (tersimpan di HP).
    var idSumber by remember { mutableStateOf(toko.bacaSumber() ?: "semua") }

    val sumber: Sumber? = remember(pintu, idSumber) {
        val p = pintu ?: return@remember null
        if (idSumber == "semua") {
            buatSemuaSumber(p)
                ?: p.sumber.firstNotNullOfOrNull { buatSumber(it, p) }
                ?: return@remember null
        } else {
            val cfgTerpilih = p.sumber.firstOrNull { it.id == idSumber }
            val cfg = cfgTerpilih?.takeIf { buatSumber(it, p) != null }
                ?: p.sumber.firstOrNull { buatSumber(it, p) != null }
                ?: return@remember null
            buatSumber(cfg, p)
        }
    }

    var menuSumber by remember { mutableStateOf(false) }

    var tumpukan by remember { mutableStateOf<List<Tujuan>>(listOf(Tujuan.Beranda)) }
    val tujuan = tumpukan.last()
    var segar by remember { mutableStateOf(0) }

    fun dorong(t: Tujuan) {
        tumpukan = tumpukan + t
        segar++
    }

    fun kembali() {
        if (tumpukan.size > 1) {
            tumpukan = tumpukan.dropLast(1)
            segar++
        }
    }

    BackHandler(enabled = tumpukan.size > 1) { kembali() }

    val judulBilah = when (tujuan) {
        is Tujuan.Beranda -> "Animekit"
        is Tujuan.Cari -> "Cari Anime"
        is Tujuan.Favorit -> "Favorit"
        is Tujuan.Detail -> tujuan.judul.judul
        is Tujuan.Putar -> tujuan.episode.judul
        is Tujuan.Web -> "Halaman Episode"
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(judulBilah, maxLines = 1) },
                navigationIcon = {
                    if (tumpukan.size > 1) {
                        IconButton(onClick = { kembali() }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Kembali"
                            )
                        }
                    }
                },
                actions = {
                    if (tujuan is Tujuan.Beranda) {
                        IconButton(onClick = { menuSumber = true }) {
                            Icon(
                                imageVector = Icons.Filled.MoreVert,
                                contentDescription = "Ganti sumber"
                            )
                        }
                        DropdownMenu(
                            expanded = menuSumber,
                            onDismissRequest = { menuSumber = false }
                        ) {
                            val p = pintu
                            if (p != null) {
                                DropdownMenuItem(
                                    text = { Text("Semua Sumber") },
                                    onClick = {
                                        menuSumber = false
                                        if (idSumber != "semua") {
                                            idSumber = "semua"
                                            toko.simpanSumber("semua")
                                            tumpukan = listOf(Tujuan.Beranda)
                                            segar++
                                        }
                                    },
                                    leadingIcon = if (idSumber == "semua") {
                                        {
                                            Icon(
                                                imageVector = Icons.Filled.Check,
                                                contentDescription = null
                                            )
                                        }
                                    } else {
                                        null
                                    }
                                )
                                for (cfg in p.sumber) {
                                    if (buatSumber(cfg, p) == null) continue
                                    DropdownMenuItem(
                                        text = { Text(cfg.nama) },
                                        onClick = {
                                            menuSumber = false
                                            if (cfg.id != idSumber) {
                                                idSumber = cfg.id
                                                toko.simpanSumber(cfg.id)
                                                tumpukan = listOf(Tujuan.Beranda)
                                                segar++
                                            }
                                        },
                                        leadingIcon = if (cfg.id == idSumber) {
                                            {
                                                Icon(
                                                    imageVector = Icons.Filled.Check,
                                                    contentDescription = null
                                                )
                                            }
                                        } else {
                                            null
                                        }
                                    )
                                }
                            }
                        }
                        IconButton(onClick = { dorong(Tujuan.Cari) }) {
                            Icon(
                                imageVector = Icons.Filled.Search,
                                contentDescription = "Cari"
                            )
                        }
                        IconButton(onClick = { dorong(Tujuan.Favorit) }) {
                            Icon(
                                imageVector = Icons.Filled.Favorite,
                                contentDescription = "Favorit"
                            )
                        }
                    }
                }
            )
        }
    ) { bantalan ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bantalan)
        ) {
            when {
                galatKonfig != null -> KotakPesan(
                    pesan = galatKonfig!!,
                    aksiLabel = "Coba lagi",
                    onAksi = { kunciKonfig++ }
                )
                pintu == null || sumber == null -> CircularProgressIndicator(
                    modifier = Modifier.padding(24.dp)
                )
                else -> when (tujuan) {
                    is Tujuan.Beranda -> LayarBeranda(
                        sumber = sumber,
                        riwayat = toko.daftarRiwayat(),
                        onBukaJudul = { dorong(Tujuan.Detail(it)) },
                        onLanjut = { catatan ->
                            dorong(Tujuan.Putar(catatan.judul, catatan.episode))
                        }
                    )
                    is Tujuan.Cari -> LayarCari(
                        sumber = sumber,
                        onBukaJudul = { dorong(Tujuan.Detail(it)) }
                    )
                    is Tujuan.Favorit -> LayarFavorit(
                        favorit = toko.daftarFavorit(),
                        onBukaJudul = { dorong(Tujuan.Detail(it)) }
                    )
                    is Tujuan.Detail -> LayarDetail(
                        sumber = sumber,
                        judul = tujuan.judul,
                        favoritAwal = toko.adalahFavorit(tujuan.judul.id),
                        onAlihFavorit = { j -> toko.alihFavorit(j) },
                        onPutar = { j, ep -> dorong(Tujuan.Putar(j, ep)) }
                    )
                    is Tujuan.Putar -> LayarPutar(
                        judul = tujuan.judul,
                        episode = tujuan.episode,
                        sumber = sumber,
                        toko = toko,
                        onBukaWeb = { alamat -> dorong(Tujuan.Web(alamat)) }
                    )
                    is Tujuan.Web -> LayarWeb(alamat = tujuan.alamat)
                }
            }
        }
    }
}

package com.mkvplay.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.mkvplay.app.data.EpisodeKelompok
import com.mkvplay.app.data.JudulKelompok
import com.mkvplay.app.data.KualitasStore
import com.mkvplay.app.data.PilihanKualitas
import com.mkvplay.app.data.kelompokkan
import com.mkvplay.app.tg.GalatTelegram
import com.mkvplay.app.tg.KeadaanMasuk
import com.mkvplay.app.tg.KlienTelegram
import com.mkvplay.app.tg.ServerLokal
import com.mkvplay.app.ui.LayarDaftar
import com.mkvplay.app.ui.LayarMasuk
import com.mkvplay.app.ui.LayarPemutar
import kotlinx.coroutines.launch

/**
 * Animekit (uji klien Telegram): penonton masuk akun Telegram-nya sendiri,
 * aplikasi bergabung otomatis ke kanal gudang privat, episode diambil dari
 * kanal dan diputar mpv lewat server lokal dalam aplikasi.
 * Tampilan independen penuh; kata "Telegram" hanya di layar masuk.
 * Episode berkelompok per judul dengan pilihan kualitas 1080p/720p/480p
 * yang dipilih penonton; pilihan terakhir diingat.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    AplikasiAnimekit()
                }
            }
        }
    }
}

/** Episode + kualitas yang sedang diputar. */
private data class PutarPilihan(
    val episode: EpisodeKelompok,
    val kualitas: PilihanKualitas,
)

@Composable
private fun AplikasiAnimekit() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val klien = remember { KlienTelegram(context.applicationContext) }
    val server = remember { ServerLokal(klien) }
    val kualitasStore = remember { KualitasStore(context.applicationContext) }
    val keadaan by klien.keadaan.collectAsState()

    var daftar by remember { mutableStateOf<List<JudulKelompok>?>(null) }
    var galatDaftar by remember { mutableStateOf<String?>(null) }
    var putar by remember { mutableStateOf<PutarPilihan?>(null) }
    var kualitasTerakhir by remember { mutableStateOf(kualitasStore.ambil()) }
    var pemicuMuat by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) { klien.mulai() }

    // Muat ulang otomatis tiap aplikasi kembali ke depan: episode/poster
    // baru yang masuk kanal langsung tampil tanpa tutup-buka aplikasi.
    // Resume pertama dilewati supaya tidak muat ganda saat pertama buka.
    val pemilikSiklus = LocalLifecycleOwner.current
    var lewatiResumePertama by remember { mutableStateOf(true) }
    DisposableEffect(pemilikSiklus) {
        val pengamat = LifecycleEventObserver { _, peristiwa ->
            if (peristiwa == Lifecycle.Event.ON_RESUME) {
                if (lewatiResumePertama) {
                    lewatiResumePertama = false
                } else {
                    pemicuMuat++
                }
            }
        }
        pemilikSiklus.lifecycle.addObserver(pengamat)
        onDispose { pemilikSiklus.lifecycle.removeObserver(pengamat) }
    }

    // Sesudah masuk: gabung kanal gudang (tak terlihat penonton) lalu
    // ambil daftar episode dan kelompokkan per judul/kualitas.
    LaunchedEffect(keadaan, pemicuMuat) {
        if (keadaan !is KeadaanMasuk.Siap) {
            daftar = null
            putar = null
            return@LaunchedEffect
        }
        galatDaftar = null
        try {
            val chatId = klien.gabungGudang()
            // Poster bersifat pelengkap: gagal ambil poster tidak boleh
            // menggagalkan daftar tontonan.
            val poster = runCatching { klien.daftarPoster(chatId) }
                .getOrDefault(emptyList())
            daftar = kelompokkan(klien.daftarEpisode(chatId), poster)
        } catch (e: GalatTelegram) {
            galatDaftar = e.pesanRamah()
        } catch (e: Exception) {
            galatDaftar = "Gagal menyiapkan daftar tontonan: ${e.message}"
        }
    }

    val episodePutar = putar
    when {
        keadaan !is KeadaanMasuk.Siap -> {
            LayarMasuk(klien = klien, keadaan = keadaan)
        }

        episodePutar != null -> {
            BackHandler { putar = null }
            LayarPemutar(
                judulTeks = episodePutar.episode.judul,
                subJudul = episodePutar.episode.namaEpisode,
                pilihanKualitas = episodePutar.episode.pilihan,
                kualitasAwal = episodePutar.kualitas,
                urlUntuk = { berkas -> server.daftarkan(berkas) },
                kunciPosisi = episodePutar.episode.kunciPosisi,
                onPilihKualitas = { label ->
                    kualitasStore.simpan(label)
                    kualitasTerakhir = label
                },
                onBack = { putar = null },
            )
        }

        else -> {
            LayarDaftar(
                daftar = daftar,
                galat = galatDaftar,
                kualitasTerakhir = kualitasTerakhir,
                muatPoster = { poster -> klien.pathPoster(poster) },
                onPutar = { episode, kualitas ->
                    kualitas.label?.let { label ->
                        kualitasStore.simpan(label)
                        kualitasTerakhir = label
                    }
                    putar = PutarPilihan(episode, kualitas)
                },
                onKeluar = {
                    scope.launch {
                        runCatching { klien.keluar() }
                    }
                },
                onMuatUlang = { pemicuMuat++ },
            )
        }
    }
}

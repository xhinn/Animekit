package com.animekit.app.putar

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import com.animekit.app.config.TokoLokal
import com.animekit.app.sumber.Episode
import com.animekit.app.sumber.HttpKlien
import com.animekit.app.sumber.Judul
import com.animekit.app.sumber.Sumber
import com.animekit.app.sumber.VideoSumber
import kotlinx.coroutines.delay

/**
 * Layar putar: selesaikan halaman episode menjadi daftar aliran, putar dengan
 * ExoPlayer (Media3). Galat putar -> pindah ke aliran berikutnya (pintu
 * berlapis). Semua pintu gagal -> tawarkan WebView halaman episode.
 * Posisi terakhir disimpan per episode dan dilanjutkan saat dibuka lagi.
 */
@OptIn(ExperimentalLayoutApi::class)
@UnstableApi
@Composable
fun LayarPutar(
    judul: Judul,
    episode: Episode,
    sumber: Sumber,
    toko: TokoLokal,
    onBukaWeb: (String) -> Unit
) {
    val konteks = LocalContext.current
    var daftar by remember { mutableStateOf<List<VideoSumber>?>(null) }
    var indeks by remember { mutableStateOf(0) }
    var galat by remember { mutableStateOf<String?>(null) }
    var kunciMuat by remember { mutableStateOf(0) }

    // Pabrik HTTP pemutar: UA browser (sebagian CDN menolak UA ExoPlayer)
    // + header per aliran (mis. Referer) yang dibawa VideoSumber.
    val httpFactory = remember {
        DefaultHttpDataSource.Factory().setUserAgent(HttpKlien.AGEN_PENGGUNA)
    }
    val player = remember {
        ExoPlayer.Builder(konteks)
            .setMediaSourceFactory(
                DefaultMediaSourceFactory(konteks).setDataSourceFactory(httpFactory)
            )
            .build()
    }

    // Selesaikan aliran dari halaman episode lewat API.
    LaunchedEffect(episode.alamat, kunciMuat) {
        galat = null
        daftar = null
        indeks = 0
        try {
            val hasil = sumber.selesaikanVideo(episode)
            daftar = hasil
            toko.catatRiwayat(judul, episode)
        } catch (e: Exception) {
            galat = "Aliran video tidak bisa diambil dari ${sumber.nama}. " +
                "Bisa dicoba lagi, atau buka halamannya lewat WebView."
        }
    }

    val aktif = daftar?.getOrNull(indeks)

    // Pasang media setiap aliran aktif berganti; lanjutkan posisi tersimpan.
    LaunchedEffect(player, aktif) {
        val sumberAktif = aktif ?: return@LaunchedEffect
        httpFactory.setDefaultRequestProperties(sumberAktif.header)
        // Alamat /api/putar tidak berakhiran .m3u8, jadi pemutar harus
        // diberi tahu langsung bahwa ini playlist HLS — kalau tidak,
        // ia menebak jenisnya dari alamat dan bisa salah tebak.
        val itemMedia = if (sumberAktif.url.contains("/api/putar")) {
            MediaItem.Builder()
                .setUri(sumberAktif.url)
                .setMimeType(MimeTypes.APPLICATION_M3U8)
                .build()
        } else {
            MediaItem.fromUri(sumberAktif.url)
        }
        player.setMediaItem(itemMedia)
        val posisi = toko.bacaPosisi(episode.alamat)
        if (posisi > 0) player.seekTo(posisi)
        player.prepare()
        player.playWhenReady = true
    }

    // Simpan posisi berkala selama layar hidup.
    LaunchedEffect(player, episode.alamat) {
        while (true) {
            delay(5_000)
            try {
                if (player.duration > 0) {
                    toko.simpanPosisi(episode.alamat, player.currentPosition)
                }
            } catch (e: Exception) {
                // Pemutar sedang berganti keadaan; abaikan putaran ini.
            }
        }
    }

    val indeksKini by rememberUpdatedState(indeks)
    val daftarKini by rememberUpdatedState(daftar)
    DisposableEffect(player) {
        val pendengar = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                val d = daftarKini
                if (d != null && indeksKini < d.size - 1) {
                    indeks = indeksKini + 1
                } else {
                    // Tampilkan kode + pesan galat asli supaya penyebab
                    // gagalnya bisa dibaca dari tangkapan layar.
                    galat = "Pemutaran gagal di semua pintu. " +
                        "Bisa dicoba lagi, atau buka halamannya lewat WebView." +
                        "\nGalat: ${error.errorCode} ${error.message ?: "-"}"
                }
            }
        }
        player.addListener(pendengar)
        onDispose {
            try {
                toko.simpanPosisi(episode.alamat, player.currentPosition)
            } catch (e: Exception) {
                // Abaikan: pemutar mungkin sudah dilepas.
            }
            player.removeListener(pendengar)
            player.release()
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(Color.Black)
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        this.player = player
                        useController = true
                    }
                },
                update = { view ->
                    if (view.player !== player) view.player = player
                }
            )
        }

        Column(modifier = Modifier.padding(16.dp)) {
            Text(text = judul.judul, style = MaterialTheme.typography.titleLarge)
            Text(
                text = episode.judul,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp)
            )

            when {
                galat != null -> {
                    Text(
                        text = galat!!,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(top = 16.dp)
                    )
                    Button(
                        onClick = { kunciMuat++ },
                        modifier = Modifier.padding(top = 12.dp)
                    ) { Text("Coba lagi") }
                    OutlinedButton(
                        onClick = { onBukaWeb(episode.alamat) },
                        modifier = Modifier.padding(top = 8.dp)
                    ) { Text("Buka lewat WebView") }
                }
                daftar == null -> CircularProgressIndicator(
                    modifier = Modifier.padding(top = 24.dp)
                )
                else -> {
                    Text(
                        text = "Kualitas & Server",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(top = 20.dp, bottom = 8.dp)
                    )
                    FlowRow {
                        daftar!!.forEachIndexed { i, vs ->
                            FilterChip(
                                selected = i == indeks,
                                onClick = { indeks = i },
                                label = { Text("${vs.label} · ${vs.server}") },
                                modifier = Modifier.padding(end = 8.dp, bottom = 8.dp)
                            )
                        }
                    }
                    OutlinedButton(onClick = { onBukaWeb(episode.alamat) }) {
                        Text("Buka halaman episode (WebView)")
                    }
                }
            }
        }
    }
}

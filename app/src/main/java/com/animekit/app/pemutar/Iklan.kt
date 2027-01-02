package com.animekit.app.pemutar

import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.activity.ComponentActivity
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.animekit.app.R
import com.animekit.app.ui.Pemuatan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

private const val URL_IKLAN = "https://s.magsrv.com/v1/vast.php?idz=6157854"
private const val TAG_IKLAN = "IklanAK"

internal data class IklanVideo(
    val media: String, val kesan: List<String>,
    val lacak: List<Pair<Long, String>>, val klik: String?,
)

// Spasi/baris baru di sekitar CDATA harus diterima: tanpa \s*
// alamatnya terbaca rusak dan iklan hilang diam-diam.
private fun isiTag(xml: String, tag: String): List<String> =
    Regex("<$tag(?=[\\s>])[^>]*>\\s*(?:<!\\[CDATA\\[)?\\s*(.*?)\\s*(?:\\]\\]>)?\\s*</$tag>",
        RegexOption.DOT_MATCHES_ALL).findAll(xml)
        .map { it.groupValues[1] }.filter { it.startsWith("http") }
        .toList()

private fun bacaLacak(xml: String): List<Pair<Long, String>> =
    Regex("<Tracking(?=[\\s>])[^>]*offset=\"00:00:(\\d+)\\.(\\d+)\"[^>]*>" +
        "\\s*(?:<!\\[CDATA\\[)?\\s*(.*?)\\s*(?:\\]\\]>)?\\s*</Tracking>",
        RegexOption.DOT_MATCHES_ALL).findAll(xml).map {
        (it.groupValues[1].toLong() * 1000 +
            it.groupValues[2].padEnd(3, '0').take(3).toLong()) to
            it.groupValues[3]
    }.filter { it.second.startsWith("http") }.toList()

// MP4 didahulukan; berkas skrip (VPAID) tidak bisa diputar ExoPlayer.
private fun pilihMedia(xml: String): String? {
    val semua = Regex("<MediaFile(?=[\\s>])[^>]*>.*?</MediaFile>",
        RegexOption.DOT_MATCHES_ALL).findAll(xml).map { it.value }
        .filterNot { it.substringBefore('>').contains("javascript") }
        .toList()
    val pilihan = semua.firstOrNull {
        it.substringBefore('>').contains("video/mp4")
    } ?: semua.firstOrNull() ?: return null
    return isiTag(pilihan, "MediaFile").firstOrNull()
}

internal fun parseIklan(xml: String): IklanVideo? {
    val media = pilihMedia(xml) ?: return null
    return IklanVideo(media, isiTag(xml, "Impression"), bacaLacak(xml),
        isiTag(xml, "ClickThrough").firstOrNull())
}

/** Ikuti respons Wrapper (VASTAdTagURI) sampai ketemu video. */
internal fun rangkaiIklan(alamat: String, unduh: (String) -> String): IklanVideo? {
    var url = alamat
    val kesan = mutableListOf<String>()
    val lacak = mutableListOf<Pair<Long, String>>()
    repeat(4) {
        val xml = unduh(url)
        parseIklan(xml)?.let {
            return it.copy(kesan = kesan + it.kesan, lacak = lacak + it.lacak)
        }
        url = isiTag(xml, "VASTAdTagURI").firstOrNull() ?: return null
        kesan += isiTag(xml, "Impression")
        lacak += bacaLacak(xml)
    }
    return null
}

private fun unduhTeks(alamat: String): String {
    val k = URL(alamat).openConnection() as HttpURLConnection
    k.connectTimeout = 4000; k.readTimeout = 4000
    k.setRequestProperty("User-Agent",
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 " +
            "Chrome/149.0.0.0 Mobile Safari/537.36")
    val teks = k.inputStream.bufferedReader().readText()
    k.disconnect()
    return teks
}

private suspend fun ambilIklan(): IklanVideo? = withContext(Dispatchers.IO) {
    // Rantai Wrapper tidak boleh menahan episode terlalu lama.
    val batas = System.currentTimeMillis() + 8000
    runCatching {
        rangkaiIklan(URL_IKLAN) {
            check(System.currentTimeMillis() < batas)
            unduhTeks(it)
        }
    }
        .onSuccess { if (it == null) Log.w(TAG_IKLAN, "respons tanpa video (stok kosong?)") }
        .onFailure { Log.w(TAG_IKLAN, "gagal mengambil iklan", it) }
        .getOrNull()
}

private fun kirimLacak(url: String) {
    Thread { runCatching {
        val k = URL(url).openConnection() as HttpURLConnection
        k.connectTimeout = 4000; k.readTimeout = 4000
        k.inputStream.readBytes(); k.disconnect()
    } }.start()
}

/** Iklan video di kotak pemutar sebelum episode: satu kali,
 *  ditonton sampai habis, tanpa tombol Lewati.
 *  Gagal/kosong = langsung
 *  selesai, episode tidak pernah terhalang. */
@Composable
internal fun LapisanIklan(onSelesai: () -> Unit) {
    val ctx = LocalContext.current
    var iklan by remember { mutableStateOf<IklanVideo?>(null) }
    var selesai by remember { mutableStateOf(false) }
    // Label baru tampil setelah video iklan benar-benar muncul.
    var tayang by remember { mutableStateOf(false) }
    fun tutup() { if (!selesai) { selesai = true; onSelesai() } }
    val player = remember { ExoPlayer.Builder(ctx).build() }
    DisposableEffect(Unit) { onDispose { player.release() } }
    // Aplikasi di latar: iklan dijeda, dilanjutkan saat kembali.
    val siklus = (ctx.cariActivity() as? ComponentActivity)?.lifecycle
    var diDepan by remember { mutableStateOf(
        siklus?.currentState?.isAtLeast(Lifecycle.State.STARTED) != false) }
    DisposableEffect(siklus) {
        val pengamat = LifecycleEventObserver { _, kejadian ->
            if (kejadian == Lifecycle.Event.ON_STOP) {
                diDepan = false; player.pause()
            } else if (kejadian == Lifecycle.Event.ON_START) {
                diDepan = true; player.play()
            }
        }
        siklus?.addObserver(pengamat)
        onDispose { siklus?.removeObserver(pengamat) }
    }
    LaunchedEffect(Unit) {
        val hasil = ambilIklan()
        if (hasil == null) tutup() else {
            iklan = hasil
            player.setMediaItem(MediaItem.fromUri(hasil.media))
            player.playWhenReady = diDepan; player.prepare()
        }
    }
    // Tanpa Lewati, selesai saat video habis. Macet 8 detik atau total
    // 35 detik = dilewati; waktu di latar tidak dihitung.
    LaunchedEffect(iklan) {
        val i = iklan ?: return@LaunchedEffect
        val terkirim = mutableSetOf<String>()
        var kesanTerkirim = false
        var posLama = 0L
        var diam = 0
        var n = 0
        while (n < 70 && diam < 16 && !selesai) {  // hitungan per 500ms
            delay(500)
            if (!diDepan) continue
            n++
            val pos = player.currentPosition
            if (pos > posLama) { posLama = pos; diam = 0 } else diam++
            // Kesan dilaporkan hanya bila video benar-benar tampil.
            if (tayang && !kesanTerkirim) {
                kesanTerkirim = true; i.kesan.forEach(::kirimLacak)
            }
            i.lacak.filter { pos >= it.first && it.second !in terkirim }
                .forEach { terkirim += it.second; kirimLacak(it.second) }
            if (player.playbackState == Player.STATE_ENDED) tutup()
        }
        tutup()
    }
    DisposableEffect(player) {
        val l = object : Player.Listener {
            override fun onRenderedFirstFrame() { tayang = true }
            override fun onPlayerError(
                e: androidx.media3.common.PlaybackException) {
                Log.w(TAG_IKLAN, "video iklan gagal diputar", e)
                tutup()
            }
        }
        player.addListener(l); onDispose { player.removeListener(l) }
    }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(factory = { c -> PlayerView(c).apply {
            this.player = player; useController = false
        } }, Modifier.fillMaxSize().clickable {
            iklan?.klik?.let { runCatching {
                ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(it)))
            } }
        })
        if (!tayang) Pemuatan(Modifier.align(Alignment.Center), ukuran = 36.dp)
        if (tayang) Text(stringResource(R.string.iklan_label),
            color = Color.White, fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.TopStart)
                .padding(12.dp).clip(RoundedCornerShape(4.dp))
                .background(Color(0x99000000))
                .padding(horizontal = 8.dp, vertical = 3.dp))
    }
}

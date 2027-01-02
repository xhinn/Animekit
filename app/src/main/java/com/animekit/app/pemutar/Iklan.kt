package com.animekit.app.pemutar

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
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
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.animekit.app.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

private const val URL_IKLAN = "https://s.magsrv.com/v1/vast.php?idz=6157854"

internal data class IklanVideo(
    val media: String, val kesan: List<String>,
    val lacak: List<Pair<Long, String>>, val klik: String?,
)

internal fun parseIklan(xml: String): IklanVideo? {
    // Nama tag dibatasi persis (?=[\s>]): tanpa itu tag pembungkus
    // seperti <MediaFiles> ikut tertangkap sebagai <MediaFile dan
    // isinya (tag di dalamnya) tersaring, media jadi kosong.
    fun isi(tag: String): List<String> =
        Regex("<$tag(?=[\\s>])[^>]*>(?:<!\\[CDATA\\[)?(.*?)(?:\\]\\]>)?</$tag>",
            RegexOption.DOT_MATCHES_ALL).findAll(xml)
            .map { it.groupValues[1].trim() }.filter { it.startsWith("http") }
            .toList()
    val media = isi("MediaFile").firstOrNull() ?: return null
    val lacak = Regex(
        "<Tracking(?=[\\s>])[^>]*offset=\"00:00:(\\d+)\\.(\\d+)\"[^>]*>" +
            "(?:<!\\[CDATA\\[)?(.*?)(?:\\]\\]>)?</Tracking>",
        RegexOption.DOT_MATCHES_ALL).findAll(xml).map {
        (it.groupValues[1].toLong() * 1000 +
            it.groupValues[2].padEnd(3, '0').take(3).toLong()) to
            it.groupValues[3].trim()
    }.filter { it.second.startsWith("http") }.toList()
    return IklanVideo(media, isi("Impression"), lacak,
        isi("ClickThrough").firstOrNull())
}

private suspend fun ambilIklan(): IklanVideo? = withContext(Dispatchers.IO) {
    runCatching {
        val k = URL(URL_IKLAN).openConnection() as HttpURLConnection
        k.connectTimeout = 4000; k.readTimeout = 4000
        k.setRequestProperty("User-Agent",
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 " +
                "Chrome/149.0.0.0 Mobile Safari/537.36")
        val xml = k.inputStream.bufferedReader().readText()
        k.disconnect(); parseIklan(xml)
    }.getOrNull()
}

private fun kirimLacak(url: String) {
    Thread { runCatching {
        val k = URL(url).openConnection() as HttpURLConnection
        k.connectTimeout = 4000; k.readTimeout = 4000
        k.inputStream.readBytes(); k.disconnect()
    } }.start()
}

/** Iklan video di kotak pemutar sebelum episode: satu kali,
 *  bisa dilewati sesudah 5 detik. Gagal/kosong = langsung
 *  selesai, episode tidak pernah terhalang. */
@Composable
internal fun LapisanIklan(onSelesai: () -> Unit) {
    val ctx = LocalContext.current
    var iklan by remember { mutableStateOf<IklanVideo?>(null) }
    var detik by remember { mutableStateOf(0) }
    var selesai by remember { mutableStateOf(false) }
    fun tutup() { if (!selesai) { selesai = true; onSelesai() } }
    val player = remember { ExoPlayer.Builder(ctx).build() }
    DisposableEffect(Unit) { onDispose { player.release() } }
    LaunchedEffect(Unit) {
        val hasil = ambilIklan()
        if (hasil == null) tutup() else {
            iklan = hasil
            player.setMediaItem(MediaItem.fromUri(hasil.media))
            player.playWhenReady = true; player.prepare()
        }
    }
    // Batas keras 35 detik + hitung detik untuk tombol Lewati.
    LaunchedEffect(iklan) {
        val i = iklan ?: return@LaunchedEffect
        i.kesan.forEach(::kirimLacak)
        val terkirim = mutableSetOf<String>()
        var n = 0
        while (n < 35 && !selesai) {
            delay(500); n++
            val pos = player.currentPosition
            detik = (pos / 1000).toInt()
            i.lacak.filter { pos >= it.first && it.second !in terkirim }
                .forEach { terkirim += it.second; kirimLacak(it.second) }
            if (player.playbackState == Player.STATE_ENDED) tutup()
        }
        tutup()
    }
    DisposableEffect(player) {
        val l = object : Player.Listener {
            override fun onPlayerError(
                e: androidx.media3.common.PlaybackException) = tutup()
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
        Text(stringResource(R.string.iklan_label),
            color = Color.White, fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.TopStart)
                .padding(12.dp).clip(RoundedCornerShape(4.dp))
                .background(Color(0x99000000))
                .padding(horizontal = 8.dp, vertical = 3.dp))
        if (detik >= 5) Text(stringResource(R.string.iklan_lewati),
            color = Color.White, fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.BottomEnd)
                .padding(end = 12.dp, bottom = 56.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color(0xCC000000))
                .clickable { tutup() }
                .padding(horizontal = 16.dp, vertical = 10.dp))
        else Text(stringResource(R.string.iklan_lewati_dalam, 5 - detik),
            color = Color.White, fontSize = 12.sp,
            modifier = Modifier.align(Alignment.BottomEnd)
                .padding(end = 12.dp, bottom = 56.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color(0x99000000))
                .padding(horizontal = 12.dp, vertical = 8.dp))
    }
}

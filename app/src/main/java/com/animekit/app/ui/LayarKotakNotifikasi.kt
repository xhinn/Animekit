package com.animekit.app.ui

import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.animekit.app.R
import com.animekit.app.data.Judul
import com.animekit.app.data.KotakNotif

private val Redup = Color(0xFFABABAB)

@Composable
internal fun LayarKotakNotifikasi(
    katalog: List<Judul>, onKembali: () -> Unit,
    onPengaturan: () -> Unit, onPutar: (Judul, Int) -> Unit,
) {
    val ctx = LocalContext.current
    var isi by remember { mutableStateOf(KotakNotif.daftar(ctx)) }
    DisposableEffect(Unit) {
        val lepas = KotakNotif.amati(ctx) { isi = KotakNotif.daftar(ctx) }
        KotakNotif.tandaiDilihat(ctx)
        isi = KotakNotif.daftar(ctx)
        onDispose { lepas() }
    }
    // Episode yang tiba saat halaman terbuka juga langsung terlihat.
    LaunchedEffect(isi) {
        if (isi.any { !it.dilihat }) KotakNotif.tandaiDilihat(ctx)
    }
    val judul = remember(katalog) { katalog.associateBy { it.id } }
    val tampil = isi.mapNotNull { n -> judul[n.id]?.let { n to it } }

    Column(Modifier.fillMaxSize().background(Hitam).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onKembali) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack,
                    stringResource(R.string.kembali), tint = Putih)
            }
            Text(stringResource(R.string.notifikasi), color = Putih,
                fontWeight = FontWeight.Bold, fontSize = 18.sp,
                modifier = Modifier.weight(1f).padding(start = 8.dp))
            IconButton(onClick = onPengaturan) {
                Icon(Icons.Rounded.Settings,
                    stringResource(R.string.pengaturan_notifikasi), tint = Putih)
            }
        }
        if (tampil.isEmpty()) {
            Column(Modifier.fillMaxSize().padding(32.dp),
                Arrangement.Center, Alignment.CenterHorizontally) {
                Icon(Icons.Rounded.NotificationsNone, null, tint = Redup,
                    modifier = Modifier.size(56.dp))
                Spacer(Modifier.height(16.dp))
                Text(stringResource(R.string.belum_ada_notifikasi), color = Putih,
                    fontWeight = FontWeight.Bold, fontSize = 16.sp,
                    textAlign = TextAlign.Center)
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.belum_ada_notifikasi_ket), color = Redup,
                    fontSize = 14.sp, textAlign = TextAlign.Center)
            }
        } else LazyColumn(Modifier.fillMaxSize()) {
            items(tampil, key = { "${it.first.id}-${it.first.episode}" }) { (n, j) ->
                Row(Modifier.fillMaxWidth().clickable {
                    KotakNotif.tandaiDibaca(ctx, n.id, n.episode)
                    onPutar(j, n.episode)
                }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Gambar(j.poster, null,
                        Modifier.size(56.dp, 80.dp).clip(RoundedCornerShape(8.dp)),
                        contentScale = ContentScale.Crop,
                        cadangan = j.posterCadangan, idJudul = j.id,
                        gambarVersi = j.gambarVersi, warnaPlaceholder = j.warna)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(j.judul, color = Putih, fontWeight = FontWeight.Bold,
                            fontSize = 14.sp, maxLines = 2,
                            overflow = TextOverflow.Ellipsis)
                        Text(stringResource(R.string.episode_sudah_tersedia, n.episode),
                            color = Putih, fontSize = 13.sp)
                        Text(DateUtils.getRelativeTimeSpanString(n.waktu,
                            System.currentTimeMillis(),
                            DateUtils.MINUTE_IN_MILLIS).toString(),
                            color = Redup, fontSize = 12.sp)
                    }
                    Box(Modifier.size(8.dp).clip(CircleShape)
                        .background(if (n.baru) BiruLangit else Color.Transparent))
                }
            }
        }
    }
}

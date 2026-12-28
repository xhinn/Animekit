package com.animekit.app.ui

import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.animekit.app.R
import com.animekit.app.data.Judul
import com.animekit.app.data.KotakNotif

@Composable
internal fun LayarKotakNotifikasi(
    katalog: List<Judul>, onPengaturan: () -> Unit, onPutar: (Judul, Int) -> Unit,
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
        Row(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.notifikasi), color = Putih,
                fontWeight = FontWeight.Bold, fontSize = 16.sp,
                modifier = Modifier.weight(1f))
            Box(Modifier.size(48.dp).clip(CircleShape).clickable { onPengaturan() },
                Alignment.Center) {
                Icon(Icons.Filled.Settings,
                    stringResource(R.string.pengaturan_notifikasi), tint = Putih,
                    modifier = Modifier.size(24.dp))
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Garis))
        if (tampil.isEmpty()) {
            Box(Modifier.fillMaxSize(), Alignment.Center) {
                Text(stringResource(R.string.notifikasi_kosong),
                    color = Color(0xFFABABAB), fontSize = 14.sp)
            }
        } else LazyColumn(Modifier.fillMaxSize()) {
            items(tampil, key = { "${it.first.id}-${it.first.episode}" }) { (n, j) ->
                Row(Modifier.fillMaxWidth().clickable {
                    KotakNotif.tandaiDibaca(ctx, n.id, n.episode)
                    onPutar(j, n.episode)
                }.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Gambar(j.poster, null,
                        Modifier.width(54.dp).height(76.dp)
                            .clip(RoundedCornerShape(8.dp)),
                        contentScale = ContentScale.Crop,
                        cadangan = j.posterCadangan, idJudul = j.id,
                        gambarVersi = j.gambarVersi, warnaPlaceholder = j.warna)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(j.judul, color = Putih, fontWeight = FontWeight.Bold,
                            fontSize = 14.sp, maxLines = 2,
                            overflow = TextOverflow.Ellipsis)
                        Text(stringResource(R.string.episode_sudah_tersedia, n.episode),
                            color = Color(0xFFABABAB), fontSize = 13.sp)
                        Text(DateUtils.getRelativeTimeSpanString(n.waktu).toString(),
                            color = Color(0xFFABABAB), fontSize = 12.sp)
                    }
                    if (n.baru) Box(Modifier.size(8.dp).clip(CircleShape)
                        .background(BiruLangit))
                }
            }
        }
    }
}

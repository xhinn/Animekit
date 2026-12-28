package com.animekit.app.pemutar

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import com.animekit.app.data.MasukGoogle
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.animekit.app.ui.Tinta
import com.animekit.app.ui.TintaLembut

@Composable
fun KolomKomentar(draf: MutableState<String>, onKirim: (String) -> Unit,
                  modifier: Modifier = Modifier,
                  spoiler: Boolean = false, onSpoiler: (() -> Unit)? = null) {
    val bisaKirim = draf.value.isNotBlank()
    // Kedua ujung radius 24; kiri sepusat dengan foto 40 dp, kanan dengan tombol kirim.
    Row(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
        .heightIn(min = 48.dp)
        .clip(RoundedCornerShape(24.dp))
        .background(Color(0xFF1F1F1F))
        .padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        FotoProfilKomentar()
        Spacer(Modifier.width(12.dp))
        BasicTextField(value = draf.value,
            onValueChange = { draf.value = it.take(500) },
            modifier = Modifier.weight(1f).padding(vertical = 10.dp),
            textStyle = TextStyle(color = Tinta, fontSize = 13.sp),
            cursorBrush = SolidColor(Tinta), maxLines = 4,
            decorationBox = { isian ->
                if (draf.value.isEmpty())
                    Text(androidx.compose.ui.res.stringResource(
                        if (spoiler) com.animekit.app.R.string.tulis_spoiler
                        else com.animekit.app.R.string.tulis_komentar), color = TintaLembut, fontSize = 13.sp)
                isian()
            })
        // Penanda spoiler: ikon mata, bulat putih saat aktif.
        if (onSpoiler != null) {
            val nama = androidx.compose.ui.res.stringResource(com.animekit.app.R.string.komentar_spoiler)
            androidx.compose.material3.IconToggleButton(checked = spoiler,
                onCheckedChange = { onSpoiler() }) {
                Box(Modifier.size(36.dp).clip(CircleShape)
                    .background(if (spoiler) Color.White else Color.Transparent),
                    contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.VisibilityOff, nama,
                        tint = if (spoiler) Color.Black else TintaLembut,
                        modifier = Modifier.size(20.dp))
                }
            }
        }
        IconButton(enabled = bisaKirim, onClick = {
            onKirim(draf.value.trim())
        }) {
            Icon(Icons.AutoMirrored.Filled.Send, androidx.compose.ui.res.stringResource(com.animekit.app.R.string.kirim),
                tint = if (bisaKirim) Tinta else TintaLembut,
                modifier = Modifier.size(24.dp))
        }
    }
}

/** Foto akun Google yang sedang masuk; ikon orang bila belum masuk atau tanpa foto. */
@Composable
private fun FotoProfilKomentar() {
    val ctx = LocalContext.current
    var profil by remember { mutableStateOf(MasukGoogle.profil(ctx)) }
    DisposableEffect(Unit) {
        val lepas = MasukGoogle.amati(ctx) { profil = it }
        onDispose { lepas() }
    }
    Box(Modifier.size(40.dp).clip(CircleShape).background(Color(0xFF505050)),
        contentAlignment = Alignment.Center) {
        Icon(Icons.Filled.Person, null, tint = TintaLembut, modifier = Modifier.size(24.dp))
        val foto = profil?.avatar.orEmpty()
        if (foto.isNotBlank()) AsyncImage(model = foto, contentDescription = null,
            contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
    }
}

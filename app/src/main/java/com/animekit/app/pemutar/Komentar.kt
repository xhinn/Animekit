package com.animekit.app.pemutar

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.Person
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import com.animekit.app.data.MasukGoogle
import android.content.Context
import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.animekit.app.ui.Tinta
import com.animekit.app.ui.TintaLembut
import org.json.JSONArray
import org.json.JSONObject

data class Komentar(val teks: String, val waktu: Long)

/** Disimpan di perangkat ini saja, terpisah per judul dan episode. */
private object SimpananKomentar {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("komentar", Context.MODE_PRIVATE)

    fun muat(ctx: Context, kunci: String): List<Komentar> {
        val a = JSONArray(prefs(ctx).getString(kunci, "[]") ?: "[]")
        return List(a.length()) { a.getJSONObject(it) }
            .map { Komentar(it.getString("teks"), it.getLong("waktu")) }
    }

    fun simpan(ctx: Context, kunci: String, daftar: List<Komentar>) {
        val a = JSONArray()
        daftar.forEach { a.put(JSONObject().put("teks", it.teks).put("waktu", it.waktu)) }
        prefs(ctx).edit().putString(kunci, a.toString()).apply()
    }
}

/** Daftar komentar satu episode; dipakai bersama daftar dan kolom tulis. */
class StatusKomentar(private val ctx: Context, private val kunci: String) {
    var daftar by mutableStateOf(SimpananKomentar.muat(ctx, kunci))
        private set

    private fun ubah(baru: List<Komentar>) {
        daftar = baru
        SimpananKomentar.simpan(ctx, kunci, baru)
    }

    fun kirim(teks: String) = ubah(daftar + Komentar(teks, System.currentTimeMillis()))
    fun hapus(k: Komentar) = ubah(daftar - k)
}

@Composable
fun ingatKomentar(judulId: Int, episode: Int): StatusKomentar {
    val ctx = LocalContext.current
    return remember(judulId, episode) { StatusKomentar(ctx, "$judulId:$episode") }
}

@Composable
fun BagianKomentar(status: StatusKomentar) {
    Column(Modifier.fillMaxWidth()) {
        Text(androidx.compose.ui.res.stringResource(com.animekit.app.R.string.komentar_jumlah, status.daftar.size), color = Tinta, fontSize = 14.sp,
            lineHeight = 21.sp, fontWeight = FontWeight.Bold)
        Text(androidx.compose.ui.res.stringResource(com.animekit.app.R.string.komentar_perangkat), color = TintaLembut,
            fontSize = 12.sp, lineHeight = 18.sp)
        if (status.daftar.isEmpty()) Text(androidx.compose.ui.res.stringResource(com.animekit.app.R.string.belum_ada_komentar), color = TintaLembut,
            fontSize = 12.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 16.dp))
        status.daftar.forEach { k ->
            Column(Modifier.fillMaxWidth().padding(top = 16.dp)) {
                Text(k.teks, color = Tinta, fontSize = 13.sp, lineHeight = 19.5.sp)
                Row(Modifier.fillMaxWidth().padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(DateUtils.getRelativeTimeSpanString(k.waktu).toString(),
                        Modifier.weight(1f), color = TintaLembut, fontSize = 10.sp,
                        lineHeight = 15.sp)
                    Text(androidx.compose.ui.res.stringResource(com.animekit.app.R.string.hapus), color = TintaLembut, fontSize = 10.sp,
                        lineHeight = 15.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable { status.hapus(k) }
                            .padding(start = 16.dp, top = 4.dp, bottom = 4.dp))
                }
            }
        }
    }
}

@Composable
fun KolomKomentar(draf: MutableState<String>, onKirim: (String) -> Unit,
                  modifier: Modifier = Modifier) {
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
                    Text(androidx.compose.ui.res.stringResource(com.animekit.app.R.string.tulis_komentar), color = TintaLembut, fontSize = 13.sp)
                isian()
            })
        IconButton(enabled = bisaKirim, onClick = {
            onKirim(draf.value.trim()); draf.value = ""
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

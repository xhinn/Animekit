package com.animekit.app.ui

import android.content.Context
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import com.animekit.app.R
import kotlin.math.*

private val namaBingkai = listOf(R.string.bingkai_emas, R.string.bingkai_api,
    R.string.bingkai_orbit, R.string.bingkai_kristal, R.string.bingkai_galaksi)
private fun simpanan(c: Context) = c.getSharedPreferences("tampilan", Context.MODE_PRIVATE)
fun bingkaiTerpilih(c: Context) = simpanan(c).getInt("bingkai", 0)

fun tampilkanEmail(c: Context) = simpanan(c).getBoolean("email", false)

@Composable
fun AvatarSaya(ukuran: Int, foto: String = "") {
    // Foto akun asli (Discord/Google) tetap tampil; bawaan hanya
    // bila akun tidak punya foto.
    Box(Modifier.size(ukuran.dp).clip(CircleShape)) {
        Image(painterResource(R.drawable.avatar_bawaan), null,
            Modifier.matchParentSize())
        if (foto.isNotBlank()) AsyncImage(
            model = foto, contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize())
    }
}

/** bingkai -1 berarti polos. */
@Composable
fun AvatarBingkai(bingkai: Int, foto: String = "") {
    val ctx = LocalContext.current
    Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
        AvatarSaya(52, foto)
        if (bingkai >= 0) {
            val gerak by rememberInfiniteTransition(label = "bingkai").animateFloat(0f, 1f,
                infiniteRepeatable(tween(3000, easing = LinearEasing)), label = "putar")
            val diam = !simpanan(ctx).getBoolean("animasi", true)
            Canvas(Modifier.fillMaxSize()) { gambar(bingkai, if (diam) 0.12f else gerak) }
        }
    }
}

private fun DrawScope.gambar(jenis: Int, t: Float) {
    val r = 28.5.dp.toPx()
    val dua = 2 * PI.toFloat()
    fun titik(p: Float, j: Float = r) = Offset(center.x + j * cos(p * dua), center.y + j * sin(p * dua))
    fun cincin(warna: List<Long>, putar: Float, tebal: Float) = rotate(putar * 360f) {
        val kuas = Brush.sweepGradient(warna.map { Color(it) }, center)
        drawCircle(kuas, r, style = Stroke(tebal.dp.toPx() * 2.2f), alpha = 0.22f)
        drawCircle(kuas, r, style = Stroke(tebal.dp.toPx()))
    }
    when (jenis) {
        0 -> cincin(listOf(0xFF8A5A0A, 0xFFFFC53D, 0xFFFFF8D2, 0xFFFFC53D, 0xFF8A5A0A), t, 3.5f)
        1 -> {
            val jalur = Path()
            for (i in 0..120) {
                val p = i / 120f
                val j = r + 1.2.dp.toPx() * sin(dua * (7 * p - 2 * t)) + 0.7.dp.toPx() * sin(dua * (11 * p + 3 * t))
                val o = titik(p, j)
                if (i == 0) jalur.moveTo(o.x, o.y) else jalur.lineTo(o.x, o.y)
            }
            val kuas = Brush.sweepGradient(listOf(Color(0xFFFF283C), Color(0xFFFF7814), Color(0xFFFFD750),
                Color(0xFFFF3282), Color(0xFFFF283C)), center)
            drawPath(jalur, kuas, alpha = 0.3f, style = Stroke(6.dp.toPx()))
            drawPath(jalur, kuas, style = Stroke(2.5.dp.toPx()))
        }
        2 -> {
            drawCircle(Color(0xFF8E8CFF), r, alpha = 0.6f, style = Stroke(1.dp.toPx()))
            repeat(3) { i ->
                val o = titik((if (i == 1) -t else t) + i / 3f)
                drawCircle(Color(0xFF7FC8FF), 4.5.dp.toPx(), o, alpha = 0.35f)
                drawCircle(Color.White, 2.dp.toPx(), o)
            }
        }
        3 -> repeat(24) { i ->
            val kilau = 0.5f + 0.5f * sin(i * 2.4f + dua * t)
            drawArc(lerp(Color(0xFF3C82DC), Color(0xFFFAFDFF), kilau), i * 15f + t * 60f, 13f, false,
                center - Offset(r, r), androidx.compose.ui.geometry.Size(r * 2, r * 2),
                style = Stroke(4.dp.toPx()))
        }
        else -> {
            cincin(listOf(0xFF281E8C, 0xFF963CE6, 0xFFFF5ABE, 0xFF3C78FF, 0xFF281E8C), -t, 4f)
            repeat(10) { i ->
                val nyala = maxOf(0f, sin(dua * (2 * t + i * 0.37f)))
                drawCircle(Color.White, 1.3.dp.toPx(), titik(i * 0.618f + t, r + (i % 3 - 1) * 2.dp.toPx()), alpha = nyala)
            }
        }
    }
}

@Composable
internal fun LayarTampilan(onKembali: () -> Unit, onPremium: () -> Unit) {
    val ctx = LocalContext.current
    val premium = remember { com.animekit.app.data.Premium.cacheAktif(ctx) }
    var pilihan by remember { mutableIntStateOf(bingkaiTerpilih(ctx)) }
    Column(Modifier.fillMaxSize().background(Hitam).statusBarsPadding()
        .verticalScroll(rememberScrollState())) {
        Text("‹ " + stringResource(R.string.kembali), color = TintaLembut, fontSize = 14.sp,
            modifier = Modifier.clickable(onClick = onKembali).padding(16.dp))
        KepalaHalaman(stringResource(R.string.tampilan_judul))
        var animasi by remember { mutableStateOf(simpanan(ctx).getBoolean("animasi", true)) }
        var email by remember { mutableStateOf(tampilkanEmail(ctx)) }
        Box(Modifier.fillMaxWidth().padding(8.dp), contentAlignment = Alignment.Center) {
            val fotoSaya = remember {
                com.animekit.app.data.MasukGoogle.profil(ctx)?.avatar.orEmpty() }
            key(pilihan, animasi) {
                AvatarBingkai(if (premium) pilihan else -1, fotoSaya) }
        }
        Judul(stringResource(R.string.bingkai_premium))
        (listOf(R.string.tanpa_bingkai) + namaBingkai).forEachIndexed { n, namaRes ->
            val nama = stringResource(namaRes)
            val i = n - 1
            Pilihan(nama, if (!premium && i >= 0) stringResource(R.string.premium_judul)
                else if (premium && pilihan == i) stringResource(R.string.bingkai_dipakai) else "",
                { AvatarBingkai(i) }) {
                if (premium) { pilihan = i; simpanan(ctx).edit().putInt("bingkai", i).apply() }
                else if (i >= 0) onPremium()
            }
        }
        Judul(stringResource(R.string.genre_lainnya))
        Pilihan(stringResource(R.string.bingkai_animasi),
            if (animasi) stringResource(R.string.status_aktif)
            else stringResource(R.string.mati), {}) {
            animasi = !animasi; simpanan(ctx).edit().putBoolean("animasi", animasi).apply()
        }
        Pilihan(stringResource(R.string.tampilkan_email),
            if (email) stringResource(R.string.status_aktif)
            else stringResource(R.string.mati), {}) {
            email = !email; simpanan(ctx).edit().putBoolean("email", email).apply()
        }
        Spacer(Modifier.height(96.dp))
    }
}

@Composable
private fun Judul(teks: String) =
    Text(teks, color = TintaLembut, fontSize = 12.sp, modifier = Modifier.padding(16.dp, 16.dp, 16.dp, 4.dp))

@Composable
private fun Pilihan(nama: String, status: String, ikon: @Composable () -> Unit, onKlik: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)
        .clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
        .background(if (status == stringResource(R.string.bingkai_dipakai))
                Color(0xFF1C1C1E) else Color.Transparent)
        .clickable(onClick = onKlik).padding(8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        ikon()
        Text(nama, Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 8.dp), color = Putih,
            fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Text(status, color = TintaLembut, fontSize = 12.sp)
    }
}

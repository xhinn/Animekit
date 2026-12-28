package com.animekit.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.animekit.app.R
import androidx.compose.ui.res.stringResource
import com.animekit.app.data.LaporanGalat

private fun warnaTingkat(tingkat: String): Color = when (tingkat) {
    "KRITIS" -> Color(0xFFFFFFFF)
    "TINGGI" -> Color(0xFFABABAB)
    "SEDANG" -> Kuning
    else -> TintaLembut
}

/** Dialog laporan masalah: ringkasan per kejadian, detail teknis bisa dibuka. Salin / Bagikan. */
@Composable
fun DialogLaporan() {
    val ctx = LocalContext.current
    val naik = LaporanGalat.versi.intValue
    var tampil by remember(naik) { mutableStateOf(true) }
    val daftar = remember(naik, tampil) { LaporanGalat.daftar(ctx) }
    if (!tampil || daftar.isEmpty()) return
    val teksPenuh = LaporanGalat.baca(ctx).orEmpty()
    AlertDialog(onDismissRequest = {},
        containerColor = Color(0xFF1C1C1F), titleContentColor = Putih, textContentColor = Putih,
        title = {
            Column {
                Text(stringResource(R.string.laporan_masalah), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Text(stringResource(R.string.masalah_jumlah, daftar.size), fontSize = 12.sp, color = TintaLembut)
            }
        },
        text = {
            Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.laporan_ket),
                    fontSize = 12.sp, lineHeight = 17.sp, color = TintaLembut)
                Spacer(Modifier.height(12.dp))
                daftar.take(5).forEach { KartuLaporan(it); Spacer(Modifier.height(8.dp)) }
                if (daftar.size > 5) Text(stringResource(R.string.laporan_lainnya, daftar.size - 5),
                    fontSize = 11.sp, color = TintaLembut)
            }
        },
        confirmButton = {
            Row {
                TextButton(onClick = { salin(ctx, teksPenuh) }) {
                    Text(stringResource(R.string.salin), color = Kuning, fontWeight = FontWeight.SemiBold) }
                TextButton(onClick = { bagikan(ctx, teksPenuh) }) {
                    Text(stringResource(R.string.bagikan), color = Kuning, fontWeight = FontWeight.SemiBold) }
            }
        },
        dismissButton = {
            TextButton(onClick = { LaporanGalat.hapus(ctx); tampil = false }) {
                Text(stringResource(R.string.tutup), color = Putih) }
        })
}

@Composable
private fun KartuLaporan(e: LaporanGalat.Entri) {
    var terbuka by remember(e.id, e.waktu) { mutableStateOf(false) }
    val warna = warnaTingkat(e.tingkat)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
        .background(Color(0xFF26262A)).padding(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            Box(Modifier.clip(RoundedCornerShape(6.dp)).background(warna.copy(alpha = 0.18f))
                .padding(horizontal = 8.dp, vertical = 2.dp)) {
                // Tingkat tersimpan kode Indonesia lama; label
                // tampil mengikuti Bahasa Aplikasi.
                Text(stringResource(when (e.tingkat) {
                    "KRITIS" -> R.string.tingkat_kritis
                    "TINGGI" -> R.string.tingkat_tinggi
                    "SEDANG" -> R.string.tingkat_sedang
                    else -> R.string.tingkat_sedang
                }), color = warna, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
            Text(e.waktu, fontSize = 11.sp, color = TintaLembut)
        }
        Spacer(Modifier.height(8.dp))
        Text(when (e.judul) {
            "Aplikasi berhenti" -> stringResource(R.string.galat_berhenti)
            "Layar macet" -> stringResource(R.string.galat_macet)
            "Dihentikan sistem" -> stringResource(R.string.galat_sistem)
            "Fungsi gagal" -> stringResource(R.string.galat_fungsi)
            "Galat ringan" -> stringResource(R.string.galat_ringan)
            "Catatan galat" -> stringResource(R.string.galat_catatan)
            else -> e.judul
        }, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Putih)
        Spacer(Modifier.height(2.dp))
        Text(e.ringkas, fontSize = 12.sp, lineHeight = 16.sp, color = TintaLembut, maxLines = 3)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            Text("ID ${e.id}", fontSize = 10.sp, color = TintaLembut, fontFamily = FontFamily.Monospace)
            TextButton(onClick = { terbuka = !terbuka }) {
                Text(stringResource(if (terbuka) R.string.tutup_detail else R.string.detail), color = Kuning, fontSize = 12.sp)
            }
        }
        if (terbuka) {
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF111113)).padding(8.dp)) {
                Text(e.isi.take(3000), fontFamily = FontFamily.Monospace, fontSize = 10.sp,
                    lineHeight = 13.sp, color = Putih)
            }
        }
    }
}

private fun salin(ctx: Context, teks: String) {
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText(ctx.getString(R.string.laporan_masalah) + " Animekit", teks.take(12000)))
    Toast.makeText(ctx, R.string.laporan_disalin, Toast.LENGTH_SHORT).show()
}

private fun bagikan(ctx: Context, teks: String) {
    val kirim = Intent(Intent.ACTION_SEND).setType("text/plain")
        .putExtra(Intent.EXTRA_SUBJECT, ctx.getString(R.string.laporan_masalah) + " Animekit")
        .putExtra(Intent.EXTRA_TEXT, teks.take(12000))
    ctx.startActivity(Intent.createChooser(kirim, ctx.getString(R.string.bagikan_laporan))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

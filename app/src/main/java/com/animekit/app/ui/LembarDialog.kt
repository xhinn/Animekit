package com.animekit.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

internal val KartuLembar = Color(0xFF121212)
internal val TepiLembar = Color(0xFF262626)
private val TombolKedua = Color(0xFF262626)
private val TombolBahaya = Color(0xFFD93A3F)

/** Pengganti AlertDialog: satu kartu di tengah, teks rata kiri,
 *  tombol sejajar. Aksi utama putih, aksi menghapus merah. */
@Composable
fun LembarDialog(
    onDismissRequest: () -> Unit,
    title: @Composable () -> Unit,
    text: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null,
    bahaya: Boolean = false,
) {
    Dialog(onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.padding(horizontal = 32.dp, vertical = 16.dp)
            .widthIn(max = 360.dp).fillMaxWidth()
            .clip(RoundedCornerShape(16.dp)).background(KartuLembar)
            .border(1.dp, TepiLembar, RoundedCornerShape(16.dp))
            .padding(16.dp)) {
            val dasar = LocalTextStyle.current
            CompositionLocalProvider(
                LocalContentColor provides Color.White,
                LocalTextStyle provides dasar.copy(fontSize = 16.sp,
                    lineHeight = 24.sp, fontWeight = FontWeight.Bold)) {
                title()
            }
            Spacer(Modifier.height(8.dp))
            CompositionLocalProvider(
                LocalContentColor provides Color(0xFFABABAB),
                LocalTextStyle provides dasar.copy(fontSize = 14.sp,
                    lineHeight = 21.sp)) {
                Box(Modifier.weight(1f, fill = false).fillMaxWidth()) { text() }
            }
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (dismissButton != null) TombolLembar(
                    TombolKedua, Color.White, Modifier.weight(1f), dismissButton)
                TombolLembar(if (bahaya) TombolBahaya else Color.White,
                    if (bahaya) Color.White else Color.Black,
                    Modifier.weight(1f), confirmButton)
            }
        }
    }
}

/** Latar tombol; warna teks TextButton mengikuti [isi]. */
@Composable
private fun TombolLembar(latar: Color, isi: Color, modifier: Modifier,
                         tombol: @Composable () -> Unit) {
    MaterialTheme(colorScheme = MaterialTheme.colorScheme.copy(primary = isi),
        typography = MaterialTheme.typography.copy(
            labelLarge = MaterialTheme.typography.labelLarge.copy(
                fontSize = 12.sp, fontWeight = FontWeight.Bold))) {
        Box(modifier.height(36.dp)
            .clip(CircleShape).background(latar),
            propagateMinConstraints = true) { tombol() }
    }
}

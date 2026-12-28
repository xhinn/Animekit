package com.animekit.app.ui

import android.view.Gravity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider

private val KartuLembar = Color(0xFF1C1C1E)

/** Pengganti AlertDialog, gaya sama dengan lembar keluar akun:
 *  kartu melayang di bawah, tombol batal di kartu terpisah. */
@Composable
fun LembarDialog(
    onDismissRequest: () -> Unit,
    title: @Composable () -> Unit,
    text: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null,
) {
    Dialog(onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val jendela = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect { jendela?.setGravity(Gravity.BOTTOM) }
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            Column(Modifier.weight(1f, fill = false).fillMaxWidth()
                .clip(RoundedCornerShape(20.dp)).background(KartuLembar),
                horizontalAlignment = Alignment.CenterHorizontally) {
                CompositionLocalProvider(LocalContentColor provides Color.White) {
                    val dasar = LocalTextStyle.current.copy(textAlign = TextAlign.Center)
                    CompositionLocalProvider(LocalTextStyle provides
                        dasar.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold)) {
                        Box(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 18.dp),
                            contentAlignment = Alignment.Center) { title() }
                    }
                    CompositionLocalProvider(LocalTextStyle provides
                        dasar.copy(fontSize = 13.sp)) {
                        Box(Modifier.weight(1f, fill = false).fillMaxWidth().padding(16.dp),
                            contentAlignment = Alignment.Center) { text() }
                    }
                }
                // Dengan tombol batal, aksi utama menyatu di kartu isi.
                if (dismissButton != null) {
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF333333)))
                    Box(Modifier.fillMaxWidth().heightIn(min = 52.dp),
                        propagateMinConstraints = true) { confirmButton() }
                }
            }
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth().heightIn(min = 52.dp)
                .clip(RoundedCornerShape(20.dp)).background(KartuLembar),
                propagateMinConstraints = true) {
                (dismissButton ?: confirmButton)()
            }
        }
    }
}

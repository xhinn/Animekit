package com.animekit.app.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

// Skeleton pola REA Laftel: seukuran kartu asli supaya tata letak
// tidak melompat saat data datang. Poster 124x176 radius 4,
// Lanjut Menonton 196x110 radius 4, margin 16, jarak 8.
@Composable
private fun Modifier.denyut(sudut: Int = 4): Modifier {
    val alfa by rememberInfiniteTransition(label = "denyut").animateFloat(
        1f, 0.45f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "alfa")
    return graphicsLayer { alpha = alfa }.clip(RoundedCornerShape(sudut.dp)).background(KremGelap)
}

@Composable
fun KerangkaBeranda() {
    Column(Modifier.fillMaxSize().background(Hitam)) {
        // Hero Unggulan rasio sama layar asli.
        Box(Modifier.fillMaxWidth().aspectRatio(0.72f).denyut(0))
        Spacer(Modifier.height(12.dp))
        Box(Modifier.padding(start = 16.dp).width(150.dp).height(20.dp).denyut())
        Spacer(Modifier.height(12.dp))
        Row(Modifier.padding(start = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(2) { Box(Modifier.size(196.dp, 110.dp).denyut()) }
        }
        repeat(2) {
            Spacer(Modifier.height(26.dp))
            Box(Modifier.padding(start = 16.dp).width(170.dp).height(20.dp).denyut())
            Spacer(Modifier.height(12.dp))
            Row(Modifier.padding(start = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(3) {
                    Column {
                        Box(Modifier.size(124.dp, 176.dp).denyut())
                        Spacer(Modifier.height(8.dp))
                        Box(Modifier.width(100.dp).height(15.dp).denyut())
                    }
                }
            }
        }
    }
}

@Composable
fun KerangkaJadwal() {
    Column(Modifier.padding(16.dp, 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        repeat(5) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(52.dp, 74.dp).denyut())
                Column(Modifier.weight(1f).padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.fillMaxWidth(0.8f).height(14.dp).denyut())
                    Box(Modifier.width(80.dp).height(12.dp).denyut())
                }
            }
        }
    }
}

package com.animekit.app.ui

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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.animekit.app.data.Simpanan
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.Alignment
import androidx.compose.runtime.remember

// Skeleton pola REA Laftel: seukuran kartu asli supaya tata letak
// tidak melompat saat data datang. Poster 124x176 radius 4,
// Lanjut Menonton 196x110 radius 4, margin 16, jarak 8.
// Skeleton REA diam tanpa shimmer: background3 #323232 radius 4.
private fun Modifier.denyut(sudut: Int = 12): Modifier =
    clip(RoundedCornerShape(sudut.dp)).background(Color(0xFF1F1F1F))

@Composable
fun KerangkaBeranda() {
    val ctx = LocalContext.current
    // Baris Lanjut Menonton hanya bila memang ada riwayat tonton.
    val adaLanjut = remember { Simpanan.progres(ctx).isNotEmpty() }
    // Ukuran poster sama dengan KartuPoster (dasar layar 360).
    val lebar = (124 * LocalConfiguration.current.screenWidthDp / 360f).dp
    val tinggi = lebar * (176f / 124f)

    // Tinggi judul bagian sama dengan JudulBagian (baris 30sp).
    val tinggiJudul = with(LocalDensity.current) { 30.sp.toDp() }
    @Composable
    fun Judul(panjang: Int) {
        Box(Modifier.padding(start = 16.dp).height(tinggiJudul),
            contentAlignment = Alignment.CenterStart) {
            Box(Modifier.width(panjang.dp).height(20.dp).denyut())
        }
        Spacer(Modifier.height(12.dp))
    }

    Column(Modifier.fillMaxSize().background(Hitam)) {
        Box(Modifier.fillMaxWidth().height(530.dp).denyut(0))
        if (adaLanjut) {
            Spacer(Modifier.height(12.dp))
            Judul(170)
            Row(Modifier.padding(start = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(2) { Box(Modifier.size(196.dp, 110.dp).denyut()) }
            }
        }
        // Sedang Tren: ruang angka peringkat di kiri tiap poster.
        Spacer(Modifier.height(32.dp))
        Judul(130)
        Row(Modifier.padding(start = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            listOf(34, 47).forEach { ruangAngka ->
                Box(Modifier.padding(start = ruangAngka.dp)
                    .size(lebar, tinggi).denyut())
            }
        }
    }
}

@Composable
fun KerangkaJadwal() {
    // Sama dengan kartu jadwal asli: tepi 20, kartu sudut 16, isi 12.
    Column(Modifier.padding(20.dp, 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        repeat(5) {
            Row(Modifier.fillMaxWidth().denyut(16).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(52.dp, 74.dp)
                    .clip(RoundedCornerShape(10.dp)).background(Color(0xFF2E2E2E)))
                Column(Modifier.weight(1f).padding(horizontal = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.fillMaxWidth(0.8f).height(14.dp)
                        .clip(RoundedCornerShape(12.dp)).background(Color(0xFF2E2E2E)))
                    Box(Modifier.width(80.dp).height(12.dp)
                        .clip(RoundedCornerShape(12.dp)).background(Color(0xFF2E2E2E)))
                }
            }
        }
    }
}

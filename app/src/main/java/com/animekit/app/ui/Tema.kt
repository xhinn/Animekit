package com.animekit.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.material3.Typography
import androidx.compose.material3.Shapes
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.animekit.app.R
import androidx.compose.ui.unit.sp

// Mode dipertahankan untuk kompatibilitas simpanan lama; Animekit
// selalu hitam pekat (pola final pengguna 2026-12-18).
object Mode {
    const val SISTEM = 0
    const val TERANG = 1
    const val GELAP = 2
    var pilihan by mutableIntStateOf(GELAP)
    var gelap by mutableStateOf(true)
}

// Hitam, kuning, putih. Nama lama dipertahankan supaya layar yang
// tidak dirombak tetap kompilasi; Vermillion kini aksen kuning.
val Hitam = Color(0xFF121212)
val Kuning = Color(0xFFFFD400)

/** Font logo Animekit: Outfit Bold (lisensi OFL, ada di assets/licenses). */
val FontLogo = FontFamily(Font(R.font.outfit_bold, FontWeight.Bold))
val Krem: Color get() = Hitam
val KremGelap: Color get() = Color(0xFF232326)
val Kartu: Color get() = Color(0xFF161618)
val Tinta: Color get() = Color(0xFFFFFFFF)
val TintaLembut: Color get() = Color(0xFFA7A7AD)
val Vermillion: Color get() = Kuning
val Garis: Color get() = Color(0xFF2A2A2E)
val Putih = Color(0xFFFFFFFF)

private val tipografi = Typography(
    displaySmall = TextStyle(fontWeight = FontWeight.ExtraBold, fontSize = 32.sp, lineHeight = 36.sp, letterSpacing = (-0.8).sp),
    headlineMedium = TextStyle(fontWeight = FontWeight.ExtraBold, fontSize = 26.sp, lineHeight = 30.sp, letterSpacing = (-0.5).sp),
    titleLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 21.sp, lineHeight = 25.sp, letterSpacing = (-0.3).sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 20.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 12.sp),
)

private val bentuk = Shapes(
    extraSmall = RoundedCornerShape(8.dp), small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp), large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun TemaAnimekit(isi: @Composable () -> Unit) {
    Mode.gelap = true
    val skema = darkColorScheme().copy(
        primary = Kuning, onPrimary = Hitam,
        background = Hitam, onBackground = Putih,
        surface = Kartu, onSurface = Putih,
        surfaceVariant = KremGelap, onSurfaceVariant = TintaLembut,
        outline = Garis,
    )
    MaterialTheme(colorScheme = skema, typography = tipografi, shapes = bentuk) {
        Surface(color = Hitam, contentColor = Putih, content = isi)
    }
}


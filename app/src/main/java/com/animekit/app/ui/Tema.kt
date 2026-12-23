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
val KremGelap: Color get() = Color(0xFF323232) // background3 REA
val Kartu: Color get() = Color(0xFF121212) // background1 REA
val Tinta: Color get() = Color(0xFFF7F7F7) // foreground1 REA
val TintaLembut: Color get() = Color(0xFFABABAB) // foreground3 REA
val Vermillion: Color get() = Kuning
val Garis: Color get() = Color(0xFF323232) // border1 REA
val Putih = Color(0xFFFFFFFF)

// Skala font REA Laftel: judul 24/20/18/16, teks 14/13/12/11/10,
// tinggi baris 1,5x ukuran. Keluarga tetap bawaan + Outfit logo.
private val tipografi = Typography(
    displaySmall = TextStyle(fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 36.sp),
    headlineMedium = TextStyle(fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 30.sp),
    titleLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 18.sp, lineHeight = 27.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 24.sp),
    bodyLarge = TextStyle(fontSize = 14.sp, lineHeight = 21.sp),
    bodyMedium = TextStyle(fontSize = 13.sp, lineHeight = 19.5.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 18.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 16.5.sp),
    labelSmall = TextStyle(fontSize = 10.sp, lineHeight = 15.sp),
)

// Sudut REA Laftel hampir semua 4 dp.
private val bentuk = Shapes(
    extraSmall = RoundedCornerShape(4.dp), small = RoundedCornerShape(4.dp),
    medium = RoundedCornerShape(4.dp), large = RoundedCornerShape(8.dp),
    extraLarge = RoundedCornerShape(8.dp),
)

@Composable
fun TemaAnimekit(isi: @Composable () -> Unit) {
    Mode.gelap = true
    // Semua peran diisi token gelap REA + kuning Animekit supaya
    // warna bawaan Material (ungu-abu) tidak bocor ke chip/menu/dialog.
    val skema = darkColorScheme(
        primary = Kuning, onPrimary = Hitam,
        primaryContainer = Color(0xFF323232), onPrimaryContainer = Color(0xFFF7F7F7),
        secondary = Color(0xFFF7F7F7), onSecondary = Hitam,
        secondaryContainer = Color(0xFF323232), onSecondaryContainer = Color(0xFFF7F7F7),
        tertiary = Kuning, onTertiary = Hitam,
        tertiaryContainer = Color(0xFF323232), onTertiaryContainer = Color(0xFFF7F7F7),
        error = Color(0xFFF16361), onError = Hitam,
        errorContainer = Color(0xFF323232), onErrorContainer = Color(0xFFF7F7F7),
        background = Hitam, onBackground = Color(0xFFF7F7F7),
        surface = Hitam, onSurface = Color(0xFFF7F7F7),
        surfaceVariant = Color(0xFF323232), onSurfaceVariant = Color(0xFFABABAB),
        surfaceTint = Color.Transparent,
        inverseSurface = Color(0xFFF7F7F7), inverseOnSurface = Hitam,
        inversePrimary = Hitam,
        outline = Color(0xFF323232), outlineVariant = Color(0xFF505050),
        scrim = Color.Black,
        surfaceBright = Color(0xFF505050), surfaceDim = Hitam,
        surfaceContainerLowest = Color.Black, surfaceContainerLow = Hitam,
        surfaceContainer = Color(0xFF121212), surfaceContainerHigh = Color(0xFF323232),
        surfaceContainerHighest = Color(0xFF505050),
    )
    MaterialTheme(colorScheme = skema, typography = tipografi, shapes = bentuk) {
        Surface(color = Hitam, contentColor = Putih, content = isi)
    }
}


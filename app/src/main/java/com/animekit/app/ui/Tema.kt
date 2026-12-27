package com.animekit.app.ui

import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.invalidateDraw
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.launch
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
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

// Hitam, putih. Nama lama dipertahankan supaya layar yang
// tidak dirombak tetap kompilasi; Vermillion kini aksen putih.
val Hitam = Color(0xFF000000)
val Kuning = Color(0xFFFFFFFF)

/** Font logo Animekit: Outfit Bold (lisensi OFL, ada di assets/licenses). */
val FontLogo = FontFamily(Font(R.font.outfit_bold, FontWeight.Bold))
val Krem: Color get() = Hitam
val KremGelap: Color get() = Color(0xFF1F1F1F) // background3 REA
val Kartu: Color get() = Color(0xFF000000) // background1 REA
val Tinta: Color get() = Color(0xFFF7F7F7) // foreground1 REA
val TintaLembut: Color get() = Color(0xFFABABAB) // foreground3 REA
val Vermillion: Color get() = Kuning
val Garis: Color get() = Color(0xFF1F1F1F) // border1 REA
val Putih = Color(0xFFFFFFFF)
// Biru langit ikon aplikasi (gradasi ic_launcher_background).
val BiruLangit = Color(0xFF57C5F7)
val BiruTua = Color(0xFF4292D1)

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

// Sudut konsisten: tombol pil, gambar/kartu 12 dp, dialog 16 dp.
private val bentuk = Shapes(
    extraSmall = RoundedCornerShape(8.dp), small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp), large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(16.dp),
)

// Saat ditekan isi sedikit meredup. Lapisan hitam tidak terlihat di latar
// hitam, jadi tidak muncul kotak abu-abu.
private object RedupSaatTekan : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode =
        NodeRedup(interactionSource)
    override fun equals(other: Any?) = other === this
    override fun hashCode() = -1
}

private class NodeRedup(private val sumber: InteractionSource) :
    Modifier.Node(), DrawModifierNode {
    private var ditekan = false

    override fun onAttach() {
        coroutineScope.launch {
            sumber.interactions.filterIsInstance<PressInteraction>().collectLatest {
                // Tahan sebentar supaya ketukan cepat tetap terlihat.
                if (it !is PressInteraction.Press) delay(100)
                ditekan = it is PressInteraction.Press
                invalidateDraw()
            }
        }
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        if (ditekan) drawRect(Color.Black.copy(alpha = 0.3f))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TemaAnimekit(isi: @Composable () -> Unit) {
    // Semua peran diisi token gelap REA hitam-putih supaya
    // warna bawaan Material (ungu-abu) tidak bocor ke chip/menu/dialog.
    val skema = darkColorScheme(
        primary = Kuning, onPrimary = Hitam,
        primaryContainer = Color(0xFF1F1F1F), onPrimaryContainer = Color(0xFFF7F7F7),
        secondary = Color(0xFFF7F7F7), onSecondary = Hitam,
        secondaryContainer = Color(0xFF1F1F1F), onSecondaryContainer = Color(0xFFF7F7F7),
        tertiary = Kuning, onTertiary = Hitam,
        tertiaryContainer = Color(0xFF1F1F1F), onTertiaryContainer = Color(0xFFF7F7F7),
        error = Color(0xFFFFFFFF), onError = Hitam,
        errorContainer = Color(0xFF1F1F1F), onErrorContainer = Color(0xFFF7F7F7),
        background = Hitam, onBackground = Color(0xFFF7F7F7),
        surface = Hitam, onSurface = Color(0xFFF7F7F7),
        surfaceVariant = Color(0xFF1F1F1F), onSurfaceVariant = Color(0xFFABABAB),
        surfaceTint = Color.Transparent,
        inverseSurface = Color(0xFFF7F7F7), inverseOnSurface = Hitam,
        inversePrimary = Hitam,
        outline = Color(0xFF1F1F1F), outlineVariant = Color(0xFF505050),
        scrim = Color.Black,
        surfaceBright = Color(0xFF505050), surfaceDim = Hitam,
        surfaceContainerLowest = Color.Black, surfaceContainerLow = Hitam,
        surfaceContainer = Color(0xFF000000), surfaceContainerHigh = Color(0xFF1F1F1F),
        surfaceContainerHighest = Color(0xFF505050),
    )
    MaterialTheme(colorScheme = skema, typography = tipografi, shapes = bentuk) {
        // Dipasang di dalam MaterialTheme supaya tidak tertimpa bawaannya.
        // LocalIndication untuk clickable, LocalRippleConfiguration untuk komponen Material.
        CompositionLocalProvider(
            LocalIndication provides RedupSaatTekan,
            LocalRippleConfiguration provides null,
        ) {
            Surface(color = Hitam, contentColor = Putih, content = isi)
        }
    }
}


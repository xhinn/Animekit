package com.animekit.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val SkemaGelap = darkColorScheme(
    primary = Color(0xFFFF8A3D),
    onPrimary = Color(0xFF1A1206),
    secondary = Color(0xFFFFB37E),
    background = Color(0xFF101014),
    onBackground = Color(0xFFF2F2F5),
    surface = Color(0xFF1A1A21),
    onSurface = Color(0xFFF2F2F5),
    surfaceVariant = Color(0xFF26262F),
    onSurfaceVariant = Color(0xFFB9B9C4),
    error = Color(0xFFFF6B5E)
)

@Composable
fun TemaAnimekit(konten: @Composable () -> Unit) {
    MaterialTheme(colorScheme = SkemaGelap) {
        konten()
    }
}

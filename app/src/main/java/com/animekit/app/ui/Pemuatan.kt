package com.animekit.app.ui

import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.animekit.app.R

/** Satu-satunya putaran loading aplikasi: tebal 2 dp, putih di latar gelap. */
@Composable
internal fun Pemuatan(
    modifier: Modifier = Modifier,
    ukuran: Dp = 20.dp,
    warna: Color = Putih,
) {
    val label = stringResource(R.string.komentar_memuat)
    CircularProgressIndicator(
        modifier.size(ukuran).semantics { contentDescription = label },
        color = warna, strokeWidth = 2.dp)
}

package com.animekit.app.ui

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith

// Satu transisi untuk seluruh aplikasi: fade + zoom halus, dua arah,
// tanpa geser. Halaman lama memudar dulu, lalu yang baru masuk.
internal const val DURASI_KELUAR = 90
internal const val DURASI_MASUK = 210
internal const val SKALA_AWAL = 0.92f

internal fun masukZoom(): EnterTransition =
    fadeIn(tween(DURASI_MASUK, delayMillis = DURASI_KELUAR)) +
        scaleIn(tween(DURASI_MASUK, delayMillis = DURASI_KELUAR),
            initialScale = SKALA_AWAL)

internal fun keluarZoom(): ExitTransition =
    fadeOut(tween(DURASI_KELUAR)) +
        scaleOut(tween(DURASI_KELUAR), targetScale = SKALA_AWAL)

/** Pergantian isi halaman (tab, sub-halaman, kotak notifikasi). */
internal fun gantiHalaman(): ContentTransform =
    masukZoom() togetherWith fadeOut(tween(DURASI_KELUAR))

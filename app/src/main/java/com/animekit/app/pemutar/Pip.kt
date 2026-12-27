package com.animekit.app.pemutar

import android.app.PictureInPictureParams
import android.content.pm.PackageManager
import android.os.Build
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.core.app.PictureInPictureModeChangedInfo
import androidx.core.util.Consumer

private fun parameter(otomatis: Boolean): PictureInPictureParams {
    val p = PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9))
    if (Build.VERSION.SDK_INT >= 31) p.setAutoEnterEnabled(otomatis)
    return p.build()
}

/** Masuk jendela kecil saat penonton meninggalkan app; true selagi kecil. */
@Composable
fun modePip(boleh: Boolean): Boolean {
    val aktivitas = LocalActivity.current as? ComponentActivity
    var kecil by remember {
        mutableStateOf(aktivitas?.isInPictureInPictureMode == true) }
    val bolehKini by rememberUpdatedState(boleh &&
        aktivitas?.packageManager?.hasSystemFeature(
            PackageManager.FEATURE_PICTURE_IN_PICTURE) == true)
    DisposableEffect(aktivitas) {
        val ubah = Consumer<PictureInPictureModeChangedInfo> {
            kecil = it.isInPictureInPictureMode }
        // Android 12+ memakai auto enter; di bawahnya masuk manual.
        val pergi = Runnable {
            if (Build.VERSION.SDK_INT < 31 && bolehKini) runCatching {
                aktivitas?.enterPictureInPictureMode(parameter(false)) }
        }
        aktivitas?.addOnPictureInPictureModeChangedListener(ubah)
        aktivitas?.addOnUserLeaveHintListener(pergi)
        onDispose {
            aktivitas?.removeOnPictureInPictureModeChangedListener(ubah)
            aktivitas?.removeOnUserLeaveHintListener(pergi)
            runCatching { aktivitas?.setPictureInPictureParams(parameter(false)) }
        }
    }
    DisposableEffect(aktivitas, bolehKini) {
        runCatching { aktivitas?.setPictureInPictureParams(parameter(bolehKini)) }
        onDispose { }
    }
    return kecil
}

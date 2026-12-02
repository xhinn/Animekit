package com.animekit.app.ui

import android.annotation.SuppressLint
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

/**
 * Pintu terakhir sesuai rancangan: bila aliran langsung tidak bisa diselesaikan,
 * halaman episode dibuka apa adanya di WebView.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LayarWeb(alamat: String) {
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { konteks ->
            WebView(konteks).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                webViewClient = WebViewClient()
                loadUrl(alamat)
            }
        },
        update = { web ->
            if (web.url != alamat) web.loadUrl(alamat)
        }
    )
}

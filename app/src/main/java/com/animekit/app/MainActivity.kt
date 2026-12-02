package com.animekit.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.media3.common.util.UnstableApi
import com.animekit.app.ui.AnimekitApp
import com.animekit.app.ui.TemaAnimekit

class MainActivity : ComponentActivity() {
    @UnstableApi
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            TemaAnimekit {
                AnimekitApp()
            }
        }
    }
}

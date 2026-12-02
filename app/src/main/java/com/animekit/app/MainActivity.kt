package com.animekit.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.animekit.app.ui.AnimekitApp
import com.animekit.app.ui.TemaAnimekit

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            TemaAnimekit {
                AnimekitApp()
            }
        }
    }
}

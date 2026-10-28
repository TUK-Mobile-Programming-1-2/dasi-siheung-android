package com.dasisiheung.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.dasisiheung.android.core.ui.DasiTheme
import com.dasisiheung.android.feature.provider.ProviderRoute

/** Debug-only fixture preview; this is not a successful login or a production auth bypass. */
class ProviderPreviewActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { DasiTheme { ProviderRoute(onExit = { finish() }) } }
    }
}

package com.dasisiheung.android

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import com.dasisiheung.android.core.ui.DasiTheme
import com.dasisiheung.android.feature.explore.SpaceDetailActions
import com.dasisiheung.android.feature.explore.SpaceDetailScreen
import dagger.hilt.android.AndroidEntryPoint

/**
 * Debug-only: opens the real USR-03 SpaceDetailScreen against BuildConfig.API_BASE_URL without logging in, so the
 * loaded / not-found (COM-404) / retryable-failure states can be checked on a device.
 * `adb shell am start -n com.dasisiheung.android/.SpaceDetailCheckActivity --es id 1`
 */
@AndroidEntryPoint
class SpaceDetailCheckActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val pending = { what: String -> Toast.makeText(this, "$what 은(는) 이 확인 화면에 없어요", Toast.LENGTH_SHORT).show() }
        setContent {
            DasiTheme(darkTheme = isSystemInDarkTheme()) {
                // The view model reads ExploreRoutes.ARG_ID ("id") from the intent extras via SavedStateHandle.
                SpaceDetailScreen(
                    SpaceDetailActions(
                        onBack = ::finish,
                        onReviews = { pending("후기") },
                        onMap = { pending("지도") },
                        onChat = { pending("대화") },
                        onApply = { pending("신청") },
                    ),
                )
            }
        }
    }
}

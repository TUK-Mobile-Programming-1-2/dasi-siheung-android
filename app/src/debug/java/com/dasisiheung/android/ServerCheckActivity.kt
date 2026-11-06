package com.dasisiheung.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.dasisiheung.android.core.data.SystemRepository
import com.dasisiheung.android.core.ui.DasiTheme
import com.dasisiheung.android.core.ui.Ds
import com.dasisiheung.android.core.ui.DsPrimaryButton
import com.dasisiheung.android.core.ui.DsType
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Debug-only: calls the real GET /api/v1/system/ping at BuildConfig.API_BASE_URL and shows the result. */
@AndroidEntryPoint
class ServerCheckActivity : ComponentActivity() {
    @Inject lateinit var system: SystemRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            DasiTheme {
                val scope = rememberCoroutineScope()
                var loading by remember { mutableStateOf(true) }
                var result by remember { mutableStateOf("") }
                suspend fun check() {
                    loading = true
                    result = system.ping().fold({ "서버 연결 정상: ${it.status} · ${it.serverTime}" }, { "서버 연결 실패: ${it.message ?: it::class.simpleName}" })
                    loading = false
                }
                LaunchedEffect(Unit) { check() }
                Column(
                    Modifier.fillMaxSize().background(Ds.colors.bg).safeDrawingPadding().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text("서버 연결 확인 (개발용)", style = DsType.heading, color = Ds.colors.text)
                    Text(if (loading) "확인 중…" else result, style = DsType.body, color = Ds.colors.text)
                    DsPrimaryButton("다시 확인", { scope.launch { check() } }, loading = loading)
                }
            }
        }
    }
}

package com.dasisiheung.android

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.dasisiheung.android.core.data.explore.FakeSpaceRepository
import com.dasisiheung.android.core.ui.CreatorNavItem
import com.dasisiheung.android.core.ui.DasiTheme
import com.dasisiheung.android.core.ui.Ds
import com.dasisiheung.android.core.ui.DsBottomNavigation
import com.dasisiheung.android.feature.explore.FilterScreen
import com.dasisiheung.android.feature.explore.FilterViewModel
import com.dasisiheung.android.feature.explore.MapActions
import com.dasisiheung.android.feature.explore.MapScreen
import com.dasisiheung.android.feature.explore.MapViewModel
import com.dasisiheung.android.feature.explore.SearchConditions
import com.kakao.vectormap.KakaoMapSdk

/** Debug-only: launches the real USR-02 MapScreen with Siheung fixture spaces on KakaoMap. */
class MapCheckActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (BuildConfig.KAKAO_NATIVE_APP_KEY.isNotEmpty() && !runCatching { KakaoMapSdk.isInitialized() }.getOrDefault(false)) {
            runCatching { KakaoMapSdk.init(applicationContext, BuildConfig.KAKAO_NATIVE_APP_KEY) }
        }
        setContent {
            DasiTheme(darkTheme = isSystemInDarkTheme()) {
                val context = LocalContext.current
                val spaces = remember { FakeSpaceRepository() }
                val conditions = remember { SearchConditions() }
                val mapVm = remember { MapViewModel(spaces, conditions) }
                var filterOpen by remember { mutableStateOf(false) }

                Scaffold(
                    containerColor = Ds.colors.bg,
                    contentWindowInsets = WindowInsets(0),
                    bottomBar = {
                        if (!filterOpen) {
                            DsBottomNavigation(
                                items = CreatorNavItem.entries,
                                selected = CreatorNavItem.Home,
                                onSelected = { item ->
                                    if (item != CreatorNavItem.Home) {
                                        Toast.makeText(context, "${item.label} 탭은 전체 앱 로그인 후 열 수 있어요", Toast.LENGTH_SHORT).show()
                                    }
                                },
                            )
                        }
                    },
                ) { padding ->
                    Box(Modifier.fillMaxSize().padding(padding)) {
                        if (filterOpen) {
                            val filterVm = remember { FilterViewModel(spaces, conditions) }
                            FilterScreen(
                                onBack = { filterOpen = false },
                                onApplied = { filterOpen = false },
                                viewModel = filterVm,
                            )
                        } else {
                            MapScreen(
                                actions = MapActions(
                                    onBack = { finish() },
                                    onList = { Toast.makeText(context, "목록 보기는 전체 앱에서 연결돼요", Toast.LENGTH_SHORT).show() },
                                    onSearch = { Toast.makeText(context, "검색은 전체 앱에서 연결돼요", Toast.LENGTH_SHORT).show() },
                                    onSpace = { id -> Toast.makeText(context, "공간 상세($id) 열기", Toast.LENGTH_SHORT).show() },
                                    onFilter = { filterOpen = true },
                                    onPermissionGuide = { Toast.makeText(context, "설정에서 위치 권한을 허용해 주세요", Toast.LENGTH_SHORT).show() },
                                ),
                                viewModel = mapVm,
                            )
                        }
                    }
                }
            }
        }
    }
}

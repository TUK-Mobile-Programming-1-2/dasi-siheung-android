package com.dasisiheung.android

import android.os.Bundle
import android.util.Log
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import com.kakao.vectormap.KakaoMap
import com.kakao.vectormap.KakaoMapReadyCallback
import com.kakao.vectormap.KakaoMapSdk
import com.kakao.vectormap.LatLng
import com.kakao.vectormap.MapLifeCycleCallback
import com.kakao.vectormap.MapView

/** Debug-only: shows a Kakao MapView at Baegot, Siheung to verify SDK setup and the native app key. */
class MapCheckActivity : ComponentActivity() {
    private var mapView: MapView? = null
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = FrameLayout(this)
        status = TextView(this).apply { textSize = 16f; setPadding(48, 160, 48, 48); gravity = Gravity.TOP }
        setContentView(root)
        if (BuildConfig.KAKAO_NATIVE_APP_KEY.isEmpty()) {
            status.text = "카카오 지도 키 없음: 프로젝트 루트 .env에 KAKAO_NATIVE_APP_KEY를 넣고 다시 빌드하세요."
            root.addView(status)
            return
        }
        try {
            // Process-wide; MainActivity may not have run when this screen is launched directly.
            KakaoMapSdk.init(applicationContext, BuildConfig.KAKAO_NATIVE_APP_KEY)
            val map = MapView(this).also { mapView = it }
            root.addView(map)
            root.addView(status)
            status.text = "지도 불러오는 중…"
            map.start(object : MapLifeCycleCallback() {
                override fun onMapDestroy() {}
                // Generic UI text only: no SDK error payload or key diagnostics on screen. For 401/403 causes see logcat "k3f".
                override fun onMapError(error: Exception) { status.text = "지도를 불러오지 못했어요. 키·키 해시·카카오맵 사용 설정을 확인해 주세요." }
            }, object : KakaoMapReadyCallback() {
                override fun onMapReady(kakaoMap: KakaoMap) { status.text = "" }
                override fun getPosition(): LatLng = LatLng.from(37.3786, 126.7307)
            })
        } catch (t: Throwable) { // debug screen: show a generic message instead of crashing (includes native-lib load errors)
            Log.w("MapCheck", "map init failed", t)
            mapView = null // never started: skip resume/pause/finish
            status.text = "지도 초기화에 실패했어요. logcat 'MapCheck'를 확인해 주세요."
            if (status.parent == null) root.addView(status)
        }
    }

    override fun onResume() { super.onResume(); mapView?.resume() }
    override fun onPause() { super.onPause(); mapView?.pause() }
    // Kakao Map v2 lifecycle: finish() releases the map engine when the screen is destroyed.
    override fun onDestroy() { mapView?.finish(); mapView = null; super.onDestroy() }
}

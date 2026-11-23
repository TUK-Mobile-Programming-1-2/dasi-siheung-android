package com.dasisiheung.android.feature.explore

import android.content.Context
import android.util.Log
import com.kakao.vectormap.KakaoMapSdk

/** Why the Kakao map is or is not available, decided once at app start. */
enum class KakaoMapStatus { NotConfigured, Ready, UnsupportedDevice, InitFailed }

/**
 * Starts the Kakao map SDK without letting it take the whole app down.
 *
 * The SDK ships its native library (libK3fAndroid.so) for ARM only, so on an x86/x86_64 device (most emulators)
 * `KakaoMapSdk.init` throws [UnsatisfiedLinkError] from Application.onCreate. The map is one screen; the app must
 * still start and the map screen shows its fallback instead.
 */
object KakaoMapStartup {
    @Volatile
    var status: KakaoMapStatus = KakaoMapStatus.NotConfigured
        private set

    fun init(context: Context, appKey: String) {
        status = startStatus(appKey) { KakaoMapSdk.init(context, appKey) }
        if (status != KakaoMapStatus.Ready && status != KakaoMapStatus.NotConfigured) {
            Log.w("KakaoMapStartup", "Kakao map disabled: $status")
        }
    }
}

/** Pure decision used by [KakaoMapStartup.init]; [start] runs the SDK init. */
internal fun startStatus(appKey: String, start: () -> Unit): KakaoMapStatus {
    if (appKey.isEmpty()) return KakaoMapStatus.NotConfigured
    return try {
        start()
        KakaoMapStatus.Ready
    } catch (e: LinkageError) { // UnsatisfiedLinkError: no native library for this CPU
        KakaoMapStatus.UnsupportedDevice
    } catch (e: RuntimeException) {
        KakaoMapStatus.InitFailed
    }
}

/** Fallback copy for the map screen when the map cannot be shown. */
internal fun mapFallbackMessage(status: KakaoMapStatus): String = when (status) {
    KakaoMapStatus.NotConfigured -> "카카오맵 앱 키 설정이 필요해요.\n목록 보기에서 공간을 살펴보실 수 있어요."
    KakaoMapStatus.UnsupportedDevice -> "이 기기에서는 카카오맵을 지원하지 않아요.\n목록 보기에서 공간을 살펴보실 수 있어요."
    KakaoMapStatus.Ready, KakaoMapStatus.InitFailed -> "카카오맵을 불러오지 못했어요.\n목록 보기에서 공간을 살펴보실 수 있어요."
}

package com.dasisiheung.android.feature.explore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class KakaoMapStartupTest {
    @Test
    fun `no key means not configured and the SDK is never started`() {
        var started = false
        assertEquals(KakaoMapStatus.NotConfigured, startStatus("") { started = true })
        assertFalse(started)
    }

    @Test
    fun `a successful init is ready`() {
        assertEquals(KakaoMapStatus.Ready, startStatus("key") {})
    }

    @Test
    fun `a missing native library on this CPU does not crash and is reported as unsupported`() {
        // Kakao ships libK3fAndroid.so for ARM only; x86_64 emulators throw this from Application.onCreate.
        val status = startStatus("key") { throw UnsatisfiedLinkError("dlopen failed: library \"libK3fAndroid.so\" not found") }
        assertEquals(KakaoMapStatus.UnsupportedDevice, status)
    }

    @Test
    fun `any other init failure does not crash and is reported as failed`() {
        assertEquals(KakaoMapStatus.InitFailed, startStatus("key") { throw IllegalStateException("bad key") })
    }

    @Test
    fun `each status gets copy that matches its cause`() {
        assertEquals("카카오맵 앱 키 설정이 필요해요.\n목록 보기에서 공간을 살펴보실 수 있어요.", mapFallbackMessage(KakaoMapStatus.NotConfigured))
        assertEquals("이 기기에서는 카카오맵을 지원하지 않아요.\n목록 보기에서 공간을 살펴보실 수 있어요.", mapFallbackMessage(KakaoMapStatus.UnsupportedDevice))
        assertEquals("카카오맵을 불러오지 못했어요.\n목록 보기에서 공간을 살펴보실 수 있어요.", mapFallbackMessage(KakaoMapStatus.InitFailed))
    }
}

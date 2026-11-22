package com.dasisiheung.android.feature.common

import androidx.activity.compose.BackHandler
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.dasisiheung.android.core.ui.Ds
import com.dasisiheung.android.core.ui.DsSpace
import com.dasisiheung.android.core.ui.DsType

//** 제출 중일 때만 쓰는 스피너(로딩 정책: 사용자가 누른 동작의 결과를 기다릴 때). */
@Composable
internal fun SubmittingOverlay(visible: Boolean) {
    if (!visible) return
    BackHandler {} // leaving now would hide the request's result
    Box(
        Modifier.fillMaxSize().background(Ds.colors.scrim.copy(alpha = 0.2f))
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } },
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator(color = Ds.colors.point)
    }
}

// ── Preview ─────────────────────────────────────────────────
// 여러 화면이 함께 쓰는 틀. 함수마다 Light·Dark 두 장이 나온다.

/** SubmittingOverlay - 제출 중 스피너 */
@LightDarkPreview
@Composable
private fun SubmittingOverlayPreview() = PreviewTheme {
    Box(Modifier.fillMaxSize().background(Ds.colors.bg)) {
        Text("뒤 화면", style = DsType.body, color = Ds.colors.text, modifier = Modifier.padding(DsSpace.gutter))
        SubmittingOverlay(visible = true)
    }
}

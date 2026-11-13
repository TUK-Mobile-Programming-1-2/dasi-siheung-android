package com.dasisiheung.android.core.ui

import android.content.res.Configuration
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview

/*
 * Compose @Preview 도구. 모든 기능 모듈이 같은 크기·테마로 Preview를 그리게 core-ui에 둔다.
 */

/**
 * 화면 하나를 라이트·다크 두 장으로 그린다. 크기는 피그마 프레임(360×780)과 같다.
 * 피그마의 모든 v3 화면이 Light/Dark 한 쌍이라 Preview도 항상 둘 다 본다.
 */
@Preview(name = "Light", group = "Light", showBackground = true, widthDp = 360, heightDp = 780)
@Preview(
    name = "Dark", group = "Dark", showBackground = true, widthDp = 360, heightDp = 780,
    uiMode = Configuration.UI_MODE_NIGHT_YES or Configuration.UI_MODE_TYPE_NORMAL,
)
annotation class LightDarkPreview

/** Preview를 앱과 같은 테마(색·글꼴)로 감싼다. 라이트·다크는 [LightDarkPreview]의 uiMode를 따른다. */
@Composable
fun PreviewTheme(content: @Composable () -> Unit) {
    DasiTheme(darkTheme = isSystemInDarkTheme(), content = content)
}
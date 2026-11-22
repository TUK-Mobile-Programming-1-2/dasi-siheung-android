package com.dasisiheung.android.core.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/*
 * 여러 기능 모듈(02 공통, 03 탐색·신청 …)이 함께 쓰는 화면 틀.
 * 처음에는 feature-common 안에 있었는데, 정의서의 「공통 부품은 공통 모듈에 한 번만」 규칙에 따라 core-ui로 옮겼다.
 */

/**
 * 탭바 없는 하위 화면 틀: v3/TopBar(뒤로) + 세로 스크롤 본문 + 하단 고정 CTA.
 * 피그마의 780 고정 높이는 시안용이라 본문은 항상 스크롤된다(글꼴 200%에서도 잘리지 않게).
 * [overlay]는 화면 맨 위에 겹쳐 그릴 것(제출 중 스피너 등)이다.
 */
@Composable
fun DsSubScreen(
    title: String,
    onBack: () -> Unit,
    toast: DsToastState? = null,
    scroll: Boolean = true,
    actions: @Composable RowScope.() -> Unit = {},
    bottomBar: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(Modifier.fillMaxSize().background(Ds.colors.bg)) {
        Column(Modifier.fillMaxSize().imePadding()) {
            DsTopBar(title = title, onBack = onBack, actions = actions)
            Column(
                Modifier.weight(1f).fillMaxWidth()
                    .then(if (scroll) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                    .padding(horizontal = DsSpace.gutter)
                    .then(if (bottomBar == null) Modifier.navigationBarsPadding() else Modifier),
                content = content,
            )
            if (bottomBar != null) DsBottomCta { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { bottomBar() } }
        }
        if (toast != null) DsToastHost(toast, bottomPadding = if (bottomBar != null) 100.dp else 24.dp)
    }
}

/** 상태 아이콘 종류. 성공·안내는 주황, 실패·경고는 color/danger. */
enum class DsStatusTone { Positive, Negative, Neutral }

/**
 * 결과·안내 화면(저장 완료, 실패, 로그인 만료 등): 가운데 아이콘 + 제목 + 설명, 하단 버튼 1~2개.
 */
@Composable
fun DsStatusScreen(
    topTitle: String,
    @DrawableRes icon: Int,
    tone: DsStatusTone,
    title: String,
    message: String,
    primaryLabel: String?,
    onPrimary: () -> Unit,
    onBack: () -> Unit,
    secondaryLabel: String? = null,
    onSecondary: () -> Unit = {},
) {
    val c = Ds.colors
    val (tint, bg) = when (tone) {
        DsStatusTone.Positive -> c.point to c.pointTint
        DsStatusTone.Negative -> c.danger to c.surface
        DsStatusTone.Neutral -> c.textSub to c.surface
    }
    DsSubScreen(
        title = topTitle,
        onBack = onBack,
        scroll = false,
        bottomBar = if (primaryLabel == null) null else {
            {
                DsButton(primaryLabel, onPrimary)
                if (secondaryLabel != null) DsButton(secondaryLabel, onSecondary, style = DsButtonStyle.Ghost)
            }
        },
    ) {
        DsStatusBody(icon, tint, bg, title, message, Modifier.weight(1f))
    }
}

/**
 * COM-404 없는 페이지. 삭제·비공개됐거나 링크가 잘못돼 대상이 없을 때 쓴다.
 * 다시 불러와도 결과가 같으므로 '다시 시도' 없이 돌아가는 길만 둔다(일시 장애는 DsStatusScreen + 다시 시도).
 */
@Composable
fun DsNotFoundScreen(
    topTitle: String,
    onBack: () -> Unit,
    title: String = "페이지를 찾을 수 없어요",
    message: String = "삭제되었거나 더 이상 볼 수 없는 페이지예요.",
    backLabel: String = "이전 화면으로",
) = DsStatusScreen(
    topTitle = topTitle, icon = R.drawable.ic_info, tone = DsStatusTone.Neutral,
    title = title, message = message,
    primaryLabel = backLabel, onPrimary = onBack, onBack = onBack,
)

/** 가운데 정렬 상태 본문. 남는 높이에서 가운데, 글자가 커지면 스크롤된다. */
@Composable
fun DsStatusBody(
    @DrawableRes icon: Int,
    tint: Color,
    background: Color,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight)
                .padding(horizontal = 8.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            DsHeroIcon(icon, tint = tint, background = background)
            Spacer(Modifier.height(16.dp))
            Text(title, style = DsType.title, color = Ds.colors.text, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Text(message, style = DsType.body, color = Ds.colors.textSub, textAlign = TextAlign.Center)
            if (action != null) {
                Spacer(Modifier.height(16.dp))
                action()
            }
        }
    }
}

/** 제출 중일 때만 쓰는 스피너(로딩 정책: 사용자가 누른 동작의 결과를 기다릴 때). */
@Composable
fun DsSubmittingOverlay(visible: Boolean) {
    if (!visible) return
    Box(Modifier.fillMaxSize().background(Ds.colors.scrim.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = Ds.colors.point)
    }
}
// ── Preview ─────────────────────────────────────────────────
// 여러 화면이 함께 쓰는 틀. 함수마다 Light·Dark 두 장이 나온다.

/** DsSubScreen: 상단 바 + 본문 + 하단 고정 버튼 */
@LightDarkPreview
@Composable
private fun DsSubScreenPreview() = PreviewTheme {
    DsSubScreen(title = "화면 제목", onBack = {}, bottomBar = { DsButton("하단 버튼", {}) }) {
        Spacer(Modifier.height(16.dp))
        Text("본문 영역이에요. 내용이 길면 세로로 스크롤돼요.", style = DsType.body, color = Ds.colors.text)
    }
}

/** DsStatusScreen - 성공·안내 (주황 아이콘) */
@LightDarkPreview
@Composable
private fun DsStatusScreenPositivePreview() = PreviewTheme {
    DsStatusScreen(
        topTitle = "제목", icon = R.drawable.ic_check, tone = DsStatusTone.Positive,
        title = "저장했어요", message = "결과를 알려 주는 설명이 들어가요.",
        primaryLabel = "확인", onPrimary = {}, onBack = {},
        secondaryLabel = "다른 동작", onSecondary = {},
    )
}

/** DsStatusScreen - 실패·경고 (빨간 아이콘) */
@LightDarkPreview
@Composable
private fun DsStatusScreenNegativePreview() = PreviewTheme {
    DsStatusScreen(
        topTitle = "제목", icon = R.drawable.ic_close, tone = DsStatusTone.Negative,
        title = "보내지 못했어요", message = "연결 상태를 확인하고 다시 시도해 주세요.",
        primaryLabel = "다시 시도", onPrimary = {}, onBack = {},
    )
}

/** DsNotFoundScreen - COM-404 없는 페이지 */
@LightDarkPreview
@Composable
private fun DsNotFoundScreenPreview() = PreviewTheme {
    DsNotFoundScreen(topTitle = "제목", onBack = {})
}

/** DsSubmittingOverlay - 제출 중 스피너 */
@LightDarkPreview
@Composable
private fun DsSubmittingOverlayPreview() = PreviewTheme {
    Box(Modifier.fillMaxSize().background(Ds.colors.bg)) {
        Text("뒤 화면", style = DsType.body, color = Ds.colors.text, modifier = Modifier.padding(DsSpace.gutter))
        DsSubmittingOverlay(visible = true)
    }
}

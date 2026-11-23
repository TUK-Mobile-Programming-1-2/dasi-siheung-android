package com.dasisiheung.android.core.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import kotlinx.coroutines.delay

/**
 * 가운데 확인창. 뒤 스크림은 color/scrim(라이트 45%·다크 55%), 스크림을 누르면 닫힌다.
 * [destructive]이면 확인 버튼이 color/danger 바탕이다(탈퇴·차단).
 */
@Composable
fun DsDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    dismissLabel: String? = "취소",
    destructive: Boolean = false,
    confirmEnabled: Boolean = true,
    content: (@Composable () -> Unit)? = null,
) {
    val scrimAlpha = Ds.colors.scrim.alpha
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        (LocalView.current.parent as? DialogWindowProvider)?.window?.setDimAmount(scrimAlpha)
        Column(
            Modifier.padding(horizontal = 24.dp).fillMaxWidth()
                .clip(RoundedCornerShape(DsRadius.card)).background(Ds.colors.surfaceRaised)
                .padding(24.dp),
        ) {
            Text(title, style = DsType.titleL, color = Ds.colors.text)
            Spacer(Modifier.height(8.dp))
            Text(message, style = DsType.body, color = Ds.colors.textSub)
            if (content != null) {
                Spacer(Modifier.height(16.dp))
                content()
            }
            Spacer(Modifier.height(24.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (dismissLabel != null) {
                    DsButton(dismissLabel, onDismiss, Modifier.weight(1f), style = DsButtonStyle.Secondary)
                }
                DsButton(confirmLabel, onConfirm, Modifier.weight(1f), enabled = confirmEnabled, destructive = destructive)
            }
        }
    }
}

/** 하단 시트(시간 선택 등). 바탕 color/surface-raised, 모서리 radius/card, 스크림 color/scrim. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DsBottomSheet(onDismiss: () -> Unit, title: String?, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Ds.colors.surfaceRaised,
        scrimColor = Ds.colors.scrim,
        shape = RoundedCornerShape(topStart = DsRadius.card, topEnd = DsRadius.card),
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = DsSpace.gutter).padding(bottom = 24.dp)) {
            // 제목이 없는 시트(CHAT 대화 메뉴)는 바로 내용부터 그린다.
            if (title != null) {
                Text(title, style = DsType.titleL, color = Ds.colors.text)
                Spacer(Modifier.height(16.dp))
            }
            content()
        }
    }
}

/** 토스트 톤. [Success]는 주황 체크, [Error]는 경고 아이콘(color/danger)을 붙인다. */
enum class DsToastTone { Success, Error }

/** 토스트 상태. show() 하면 1.5초 뒤 저절로 닫힌다. */
@Stable
class DsToastState {
    var message by mutableStateOf<String?>(null)
        private set
    var tone by mutableStateOf(DsToastTone.Success)
        private set
    private var serial by mutableIntStateOf(0)

    fun show(text: String, tone: DsToastTone = DsToastTone.Success) {
        message = text
        this.tone = tone
        serial++
    }

    internal val key get() = serial
    internal fun clear() { message = null }
}

/** 토스트 상태. [initialMessage]가 있으면 처음부터 띄운다(Preview에서 토스트가 뜬 화면을 보기 위함). */
@Composable
fun rememberDsToastState(initialMessage: String? = null) = remember { DsToastState().apply { initialMessage?.let(::show) } }

/**
 * 화면 아래 토스트 카드. 배경 color/toast-bg, 테두리 color/toast-line, 그림자 검정 12%(y 6, blur 20).
 * 화면 Box 맨 위에 두고 [bottomPadding]으로 하단 CTA 위에 띄운다.
 */
@Composable
fun BoxScope.DsToastHost(state: DsToastState, bottomPadding: androidx.compose.ui.unit.Dp = 16.dp) {
    val message = state.message
    LaunchedEffect(state.key) {
        if (message != null) {
            delay(1500)
            state.clear()
        }
    }
    AnimatedVisibility(
        visible = message != null,
        modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = DsSpace.gutter).padding(bottom = bottomPadding),
        enter = fadeIn() + slideInVertically { it / 2 },
        exit = fadeOut() + slideOutVertically { it / 2 },
    ) {
        val c = Ds.colors
        val shape = RoundedCornerShape(DsRadius.sm)
        Row(
            Modifier.fillMaxWidth()
                .shadow(20.dp, shape, ambientColor = Color.Black.copy(alpha = 0.12f), spotColor = Color.Black.copy(alpha = 0.12f))
                .clip(shape).background(c.toastBg).border(1.dp, c.toastLine, shape)
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (state.tone == DsToastTone.Error) DsIcon(R.drawable.ic_info_18, tint = c.danger, size = 18.dp)
            else DsIcon(R.drawable.ic_check, tint = c.point, size = 18.dp)
            Text(message.orEmpty(), style = DsType.bodyStrong, color = c.toastText)
        }
    }
}

/** 하단 시트 안 하나만 고르는 행(선택하면 point-tint 바탕 + point-text 글자 + 체크). */
@Composable
fun DsSheetOption(label: String, selected: Boolean, onClick: () -> Unit) {
    val c = Ds.colors
    Row(
        Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(DsRadius.sm))
            .background(if (selected) c.pointTint else Color.Transparent)
            .dsClickable(role = androidx.compose.ui.semantics.Role.RadioButton, onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = if (selected) DsType.heading else DsType.body, color = if (selected) c.pointText else c.text, modifier = Modifier.weight(1f))
        if (selected) Box(Modifier.size(20.dp)) { DsIcon(R.drawable.ic_check, tint = c.pointText, size = 20.dp) }
    }
}

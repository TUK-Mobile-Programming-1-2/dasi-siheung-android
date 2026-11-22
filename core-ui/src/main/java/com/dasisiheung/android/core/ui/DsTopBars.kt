package com.dasisiheung.android.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * v3/TopBar Type=Back. 높이 56, 직각, 배경 color/bg. 상태바 인셋을 스스로 처리한다.
 * [onBack] 이 null 이면(뒤로 화살표가 없는 탭 루트) 제목이 왼쪽 여백에서 시작한다.
 * [headingTitle] 을 켜면 제목이 TalkBack 화면 제목(heading)으로 읽힌다. 제목을 heading 으로 두던 화면을 옮길 때 켠다.
 */
@Composable
fun DsTopBar(
    title: String,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    headingTitle: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Box(modifier.fillMaxWidth().background(Ds.colors.bg).statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().height(56.dp).padding(start = if (onBack == null) DsSpace.gutter else 4.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (onBack != null) DsIconButton(R.drawable.ic_back, contentDescription = "뒤로", onClick = onBack)
            Text(
                title, style = DsType.heading, color = Ds.colors.text, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).then(if (headingTitle) Modifier.semantics { heading() } else Modifier),
            )
            actions()
        }
    }
}

/**
 * v3/TopBar Type=Home(제목 + 알림). 높이 56, 직각, 제목 v3/Title. 내 활동처럼 탭 루트 화면 위에 쓴다.
 * 상태바 인셋을 스스로 처리한다.
 */
@Composable
fun DsTopBarHome(
    title: String,
    onNotifications: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxWidth().background(Ds.colors.bg).statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().height(56.dp).padding(start = DsSpace.gutter, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(title, style = DsType.title, color = Ds.colors.text, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            DsIconButton(R.drawable.ic_bell, contentDescription = "알림", onClick = onNotifications)
        }
    }
}

/** 탭 루트 화면 머리(마이·채팅). 제목 v3/Display + 오른쪽 아이콘 버튼. */
@Composable
fun DsTabHeader(
    title: String,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Box(modifier.fillMaxWidth().background(Ds.colors.bg).statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 54.dp).padding(start = DsSpace.gutter, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, style = DsType.display, color = Ds.colors.text, modifier = Modifier.weight(1f))
            actions()
        }
    }
}

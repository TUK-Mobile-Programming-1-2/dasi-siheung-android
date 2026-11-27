package com.dasisiheung.android.core.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.ShortNavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign

/** 하단 탭 하나. 창작자·제공자 탭 목록만 바꿔 같은 탭바를 쓴다. */
interface DsNavItem {
    val label: String
    @get:DrawableRes val icon: Int
}

/** 창작자 5탭: 홈 | 동네생활 | 채팅 | 내 활동 | 마이. */
enum class CreatorNavItem(override val label: String, override val icon: Int) : DsNavItem {
    Home("홈", R.drawable.ic_nav_home),
    Community("동네생활", R.drawable.ic_nav_community),
    Chat("채팅", R.drawable.ic_nav_chat),
    Activity("내 활동", R.drawable.ic_nav_activity),
    My("마이", R.drawable.ic_nav_my),
}

/** 제공자 4탭: 내 공간 | 받은 신청 | 채팅 | 마이. */
enum class ProviderTabItem(override val label: String, override val icon: Int) : DsNavItem {
    MySpace("내 공간", R.drawable.ic_nav_space),
    Requests("받은 신청", R.drawable.ic_nav_activity),
    Chat("채팅", R.drawable.ic_nav_chat),
    My("마이", R.drawable.ic_nav_my),
}

/**
 * 하단 탭바. 배경 color/bg, 위 구분선 color/line, 높이 64, 균등 배치.
 * 선택 탭은 color/point-tint 알약(56×32) + color/text Bold 12, 비선택은 color/text-sub Medium 12.
 * 정의서는 NavigationBar지만 Figma 수치(64, 56×32)와 맞는 M3 컴포넌트는 ShortNavigationBar다.
 * 내비게이션 바 인셋은 이 안에서 처리하므로 호스트가 다시 붙이지 않는다.
 */
@Composable
fun <T : DsNavItem> DsBottomNavigation(
    items: List<T>,
    selected: T?,
    onSelected: (T) -> Unit,
    modifier: Modifier = Modifier,
    /** 탭 아이콘 오른쪽 위에 붙는 숫자 배지(예: 채팅의 안읽은 메시지 수). 0이면 보이지 않고, 99를 넘으면 '99+'. */
    badges: Map<T, Int> = emptyMap(),
) {
    val c = Ds.colors
    Column(modifier) {
        DsDivider()
        ShortNavigationBar(containerColor = c.bg, contentColor = c.textSub) {
            items.forEach { item ->
                val isSelected = item == selected
                ShortNavigationBarItem(
                    selected = isSelected,
                    onClick = { onSelected(item) },
                    icon = {
                        val count = badges[item] ?: 0
                        if (count > 0) {
                            val text = if (count > 99) "99+" else count.toString()
                            BadgedBox(
                                badge = {
                                    Badge(
                                        containerColor = c.point,
                                        contentColor = c.onPoint,
                                        modifier = Modifier.semantics { contentDescription = "안읽은 메시지 ${text}개" },
                                    ) { Text(text, style = DsType.captionBold) }
                                },
                            ) { DsIcon(item.icon, tint = if (isSelected) c.text else c.textSub) }
                        } else {
                            DsIcon(item.icon, tint = if (isSelected) c.text else c.textSub)
                        }
                    },
                    label = {
                        Text(
                            item.label,
                            style = (if (isSelected) DsType.captionBold else DsType.captionStrong.copy(fontWeight = FontWeight.Medium))
                                .copy(lineBreak = LineBreak.Heading.copy(wordBreak = LineBreak.WordBreak.Phrase)),
                            textAlign = TextAlign.Center,
                        )
                    },
                    colors = ShortNavigationBarItemDefaults.colors(
                        selectedIconColor = c.text,
                        selectedTextColor = c.text,
                        selectedIndicatorColor = c.pointTint,
                        unselectedIconColor = c.textSub,
                        unselectedTextColor = c.textSub,
                    ),
                )
            }
        }
    }
}

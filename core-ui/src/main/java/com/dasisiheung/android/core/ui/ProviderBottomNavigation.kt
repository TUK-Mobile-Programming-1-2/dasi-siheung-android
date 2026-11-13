package com.dasisiheung.android.core.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.ShortNavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight

/** Provider tabs in Figma order (HST-00 bottom-nav 839:9984). Routing stays with the host. */
enum class ProviderNavItem(val label: String, @get:DrawableRes val icon: Int) {
    MySpace("내 공간", R.drawable.ds_nav_my_space),
    Requests("받은 신청", R.drawable.ds_nav_requests),
    Chat("채팅", R.drawable.ds_nav_chat),
    My("마이", R.drawable.ds_nav_my),
}

/**
 * v3 bottom-nav (839:9984): opaque color/bg bar, color/line top divider, 64dp tabs, point-tint 56×32 indicator.
 * Pads itself for the navigation bar inset; put it in Scaffold.bottomBar and don't add navigationBarsPadding again.
 * Every tap calls [onSelected], including the selected tab; [disabled] tabs stay visible but untappable.
 */
@Composable
fun ProviderBottomNavigation(
    selected: ProviderNavItem,
    onSelected: (ProviderNavItem) -> Unit,
    modifier: Modifier = Modifier,
    disabled: Set<ProviderNavItem> = emptySet(),
) {
    val c = Ds.colors
    val colors = ShortNavigationBarItemDefaults.colors(
        selectedIconColor = c.text, selectedTextColor = c.text, selectedIndicatorColor = c.pointTint,
        unselectedIconColor = c.textSub, unselectedTextColor = c.textSub,
        disabledIconColor = c.textSub.copy(alpha = 0.38f), disabledTextColor = c.textSub.copy(alpha = 0.38f),
    )
    Column(modifier) {
        HorizontalDivider(color = c.line)
        ShortNavigationBar(containerColor = c.bg, contentColor = c.textSub) {
            ProviderNavItem.entries.forEach { item ->
                val on = item == selected
                ShortNavigationBarItem(
                    selected = on,
                    onClick = { onSelected(item) },
                    enabled = item !in disabled,
                    colors = colors,
                    // Label already names the tab; a description here would be read twice.
                    icon = { Icon(painterResource(item.icon), contentDescription = null) },
                    label = {
                        Text(item.label, style = if (on) DsType.captionMedium.copy(fontWeight = FontWeight.Bold) else DsType.captionMedium)
                    },
                )
            }
        }
    }
}

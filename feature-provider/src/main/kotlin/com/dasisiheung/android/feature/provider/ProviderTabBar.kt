package com.dasisiheung.android.feature.provider

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.ShortNavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import com.dasisiheung.android.core.ui.Ds
import com.dasisiheung.android.core.ui.DsType

@DrawableRes
private fun ProviderTab.icon() = when (this) {
    ProviderTab.MySpace -> R.drawable.provider_ic_nav_my_space
    ProviderTab.Requests -> R.drawable.provider_ic_nav_requests
    ProviderTab.Chat -> R.drawable.provider_ic_nav_chat
    ProviderTab.My -> R.drawable.provider_ic_nav_my
}

/**
 * Bar used when the host passes no `bottomBar` to [ProviderRoute]; a host with the shared core-ui bar passes that instead.
 * Figma HST-00 bottom-nav 839:9984: opaque color/bg, color/line top divider, point-tint indicator, Bold selected label.
 * ShortNavigationBar pads itself for the navigation-bar inset, which is why the route consumes that inset above it.
 */
@Composable
fun ProviderTabBar(active: ProviderTab, onSelect: (ProviderTab) -> Unit) {
    val c = Ds.colors
    val colors = ShortNavigationBarItemDefaults.colors(
        selectedIconColor = c.text, selectedTextColor = c.text, selectedIndicatorColor = c.pointTint,
        unselectedIconColor = c.textSub, unselectedTextColor = c.textSub,
    )
    Column {
        HorizontalDivider(color = c.line)
        ShortNavigationBar(containerColor = c.bg, contentColor = c.textSub) {
            ProviderTab.entries.forEach { tab ->
                val on = tab == active
                ShortNavigationBarItem(
                    selected = on,
                    onClick = { onSelect(tab) },
                    colors = colors,
                    // The label already names the tab; a description would make TalkBack read it twice.
                    icon = { Icon(painterResource(tab.icon()), contentDescription = null) },
                    label = { Text(tab.label, style = if (on) DsType.captionMedium.copy(fontWeight = FontWeight.Bold) else DsType.captionMedium) },
                )
            }
        }
    }
}

internal val DefaultProviderBottomBar: ProviderBottomBar = { active, onSelect -> ProviderTabBar(active, onSelect) }

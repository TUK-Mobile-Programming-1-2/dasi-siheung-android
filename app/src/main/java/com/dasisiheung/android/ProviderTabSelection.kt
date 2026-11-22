package com.dasisiheung.android

import com.dasisiheung.android.core.ui.ProviderTabItem
import com.dasisiheung.android.feature.common.CommonRoutes
import com.dasisiheung.android.feature.provider.ProviderTab

/** The common tab a route belongs to. */
internal fun providerCommonTab(route: String?): ProviderTabItem? = when (route) {
    CommonRoutes.MY -> ProviderTabItem.My
    CommonRoutes.CHAT_LIST -> ProviderTabItem.Chat
    else -> null
}

/** Resolves which bottom navigation tab should be highlighted, or null if the bar should be hidden. */
internal fun providerActiveTab(
    route: String?,
    providerRoot: String,
    providerTab: ProviderTab?,
    showsProviderBar: Boolean,
): ProviderTabItem? = providerCommonTab(route) ?: if (route == providerRoot && showsProviderBar) {
    if (providerTab == ProviderTab.Requests) ProviderTabItem.Requests else ProviderTabItem.MySpace
} else {
    null
}

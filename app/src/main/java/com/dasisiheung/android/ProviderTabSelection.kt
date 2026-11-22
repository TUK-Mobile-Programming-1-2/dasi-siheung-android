package com.dasisiheung.android

import com.dasisiheung.android.feature.common.CommonRoutes
import com.dasisiheung.android.feature.provider.ProviderTab
import com.dasisiheung.android.core.ui.ProviderTabItem

internal fun providerCommonTab(route: String?): ProviderTabItem? = when (route) {
    CommonRoutes.MY -> ProviderTabItem.My
    CommonRoutes.CHAT_LIST -> ProviderTabItem.Chat
    else -> null
}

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

package com.dasisiheung.android

import com.dasisiheung.android.core.ui.ProviderTabItem
import com.dasisiheung.android.feature.common.CommonRoutes
import com.dasisiheung.android.feature.provider.ProviderTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProviderSignedInHostTest {
    @Test
    fun commonTabOfMapsOnlyMyAndChat() {
        assertEquals(ProviderTabItem.My, commonTabOf(CommonRoutes.MY))
        assertEquals(ProviderTabItem.Chat, commonTabOf(CommonRoutes.CHAT_LIST))
        assertNull(commonTabOf(CommonRoutes.SETTINGS))
        assertNull(commonTabOf("provider"))
        assertNull(commonTabOf(null))
    }

    @Test
    fun activeTabOfMapsProviderRootsWhenShown() {
        assertEquals(ProviderTabItem.MySpace, activeTabOf("provider", ProviderTab.MySpace, showsProviderBar = true))
        assertEquals(ProviderTabItem.Requests, activeTabOf("provider", ProviderTab.Requests, showsProviderBar = true))
        assertEquals(ProviderTabItem.MySpace, activeTabOf("provider", null, showsProviderBar = true))
    }

    @Test
    fun activeTabOfHidesBarOnOffRootProviderScreens() {
        assertNull(activeTabOf("provider", ProviderTab.MySpace, showsProviderBar = false))
        assertNull(activeTabOf("provider", ProviderTab.Requests, showsProviderBar = false))
    }

    @Test
    fun activeTabOfMapsCommonTabsRegardlessOfProviderBarState() {
        assertEquals(ProviderTabItem.Chat, activeTabOf(CommonRoutes.CHAT_LIST, ProviderTab.MySpace, showsProviderBar = false))
        assertEquals(ProviderTabItem.My, activeTabOf(CommonRoutes.MY, ProviderTab.Requests, showsProviderBar = false))
    }

    @Test
    fun activeTabOfHidesBarOnNestedCommonScreens() {
        assertNull(activeTabOf(CommonRoutes.SETTINGS, ProviderTab.MySpace, showsProviderBar = true))
        assertNull(activeTabOf(CommonRoutes.PROFILE, ProviderTab.MySpace, showsProviderBar = true))
        assertNull(activeTabOf(CommonRoutes.NOTICES, ProviderTab.MySpace, showsProviderBar = true))
        assertNull(activeTabOf(CommonRoutes.CONVERSATION, ProviderTab.MySpace, showsProviderBar = true))
    }
}

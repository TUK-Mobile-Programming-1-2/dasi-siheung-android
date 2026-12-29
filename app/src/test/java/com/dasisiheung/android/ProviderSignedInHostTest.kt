package com.dasisiheung.android

import com.dasisiheung.android.core.data.explore.InboxItem
import com.dasisiheung.android.core.data.explore.InboxKind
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

    @Test
    fun providerInboxActionSkipsBlankTargetsAndRoutesMessagesToConversation() {
        val chatWithId = InboxItem("n1", InboxKind.MESSAGE, "새 메시지", "안녕", "방금", unread = true, targetId = "77")
        val chatWithoutId = InboxItem("n2", InboxKind.MESSAGE, "새 메시지", "안녕", "방금", unread = true, targetId = "")
        val chatBlankId = InboxItem("n3", InboxKind.MESSAGE, "새 메시지", "안녕", "방금", unread = true, targetId = "  ")
        val appWithId = InboxItem("n4", InboxKind.PRICE_OFFER, "가격 제안", "제안", "방금", unread = true, targetId = "9")
        val appWithoutId = InboxItem("n5", InboxKind.CONFIRMED, "확정", "확정", "방금", unread = true, targetId = "")

        assertEquals(ProviderInboxAction.OpenConversation("77"), providerInboxActionOf(chatWithId))
        assertNull(providerInboxActionOf(chatWithoutId))
        assertNull(providerInboxActionOf(chatBlankId))
        assertEquals(ProviderInboxAction.OpenApplication("9"), providerInboxActionOf(appWithId))
        assertNull(providerInboxActionOf(appWithoutId))
    }
}

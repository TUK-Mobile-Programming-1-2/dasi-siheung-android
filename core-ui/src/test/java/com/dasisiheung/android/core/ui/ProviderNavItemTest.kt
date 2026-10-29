package com.dasisiheung.android.core.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class ProviderNavItemTest {
    @Test
    fun tabsFollowFigmaOrderAndLabels() {
        assertEquals(listOf("내 공간", "받은 신청", "채팅", "마이"), ProviderNavItem.entries.map { it.label })
    }

    @Test
    fun everyTabHasItsOwnIcon() {
        assertEquals(ProviderNavItem.entries.size, ProviderNavItem.entries.map { it.icon }.toSet().size)
    }
}

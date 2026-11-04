package com.dasisiheung.android.core.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeModeTest {
    @Test fun systemFollowsTheDeviceAndExplicitModesIgnoreIt() {
        assertTrue(ThemeMode.SYSTEM.isDark(systemDark = true))
        assertFalse(ThemeMode.SYSTEM.isDark(systemDark = false))
        assertFalse(ThemeMode.LIGHT.isDark(systemDark = true))
        assertTrue(ThemeMode.DARK.isDark(systemDark = false))
    }

    @Test fun storedNamesParseAndUnknownValuesFallBackToSystem() {
        assertEquals(ThemeMode.DARK, ThemeMode.fromStored("DARK"))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromStored("NEON"))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromStored(null))
    }
}

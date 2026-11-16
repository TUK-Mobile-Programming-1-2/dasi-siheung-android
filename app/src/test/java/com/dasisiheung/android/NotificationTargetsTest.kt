package com.dasisiheung.android

import org.junit.Assert.*
import org.junit.Test

class NotificationTargetsTest {
    private fun take(extras: MutableMap<String, String>) = takeNotificationTargets(extras::get) { extras.remove(it) }

    @Test fun consumedColdAndWarmIntentsCannotReplayAfterRecreation() {
        val cold = mutableMapOf("conversationId" to "11")
        assertEquals("11", take(cold).conversation)
        assertNull(take(cold).conversation) // original intent after navigation/rotation
        val warm = mutableMapOf("conversationId" to "22", "applicationId" to "33")
        assertEquals(NotificationTargets("22", "33"), take(warm))
        assertEquals(NotificationTargets(), take(warm)) // stored new intent is drained too
        assertEquals(NotificationTargets(), take(cold)) // never reopens the cold target
    }

    @Test fun malformedOrNonpositiveTargetsAreRemovedWithoutNavigation() {
        for (id in listOf("0", "-1", "abc", "1/path", "99999999999999999999999")) {
            val extras = mutableMapOf("conversationId" to id, "applicationId" to id)
            assertEquals(NotificationTargets(), take(extras))
            assertTrue(extras.isEmpty())
        }
    }
}

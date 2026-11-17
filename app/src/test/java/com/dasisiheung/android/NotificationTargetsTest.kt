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
    @Test fun savedGraphIdentitySurvivesNewProcessScopeButSeparatesAccountsAndRoles() {
        val original = com.dasisiheung.android.core.data.common.SessionSnapshot(com.dasisiheung.android.core.data.common.AccountRole.PROVIDER, 9, memberId = 7)
        assertEquals(signedInGraphKey(original), signedInGraphKey(original.copy(scope = 1)))
        assertNotEquals(signedInGraphKey(original), signedInGraphKey(original.copy(memberId = 8)))
        assertNotEquals(signedInGraphKey(original), signedInGraphKey(original.copy(role = com.dasisiheung.android.core.data.common.AccountRole.CREATOR)))
    }

    @Test fun providerApplicationWaitsForRootThenHandsOverBeforeConsumption() {
        val calls = mutableListOf<String>()
        var target: String? = "12"
        deliverProviderApplication(target, null) { calls += "consumed"; target = null }
        assertEquals("12", target); assertTrue(calls.isEmpty())
        deliverProviderApplication(target, { calls += "open:$it"; true }) { calls += "consumed"; target = null }
        deliverProviderApplication(target, { calls += "replayed:$it"; true }) { calls += "consumed" }
        assertEquals(listOf("open:12", "consumed"), calls)
    }

    @Test fun refusedNavigationRetainsTargetForLaterSuccessfulRetry() {
        var target: String? = "12"
        var attempts = 0
        deliverProviderApplication(target, { attempts++; false }) { target = null }
        assertEquals("12", target)
        deliverProviderApplication(target, { attempts++; true }) { target = null }
        assertNull(target); assertEquals(2, attempts)
    }

}

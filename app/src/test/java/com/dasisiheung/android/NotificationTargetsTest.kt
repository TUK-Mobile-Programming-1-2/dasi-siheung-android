package com.dasisiheung.android

import com.dasisiheung.android.core.data.common.AccountRole
import com.dasisiheung.android.core.data.common.SessionSnapshot
import org.junit.Assert.*
import org.junit.Test

class NotificationTargetsTest {
    private val provider = SessionSnapshot(AccountRole.PROVIDER, 3, memberId = 7)

    @Test fun typedDestinationsNeverShareAnIntentIdentityAndRoundTrip() {
        val chat = NotificationTap.of(NotificationDestination.CHAT, "12", provider)!!
        val application = NotificationTap.of(NotificationDestination.APPLICATION, "12", provider)!!
        assertNotEquals(chat.uri(), application.uri()) // the old shared request code collided exactly here
        assertNotEquals(chat.uri(), NotificationTap.of(NotificationDestination.CHAT, "12", provider.copy(memberId = 8))!!.uri())
        assertEquals(chat, NotificationTap.parse(chat.uri()))
        assertEquals(application, NotificationTap.parse(application.uri()))
    }

    @Test fun tapsWithoutPostingIdentityOrValidTargetAreNotCreated() {
        assertNull(NotificationTap.of(NotificationDestination.CHAT, "12", SessionSnapshot(null, 1)))
        assertNull(NotificationTap.of(NotificationDestination.CHAT, "12", provider.copy(memberId = null)))
        for (id in listOf("0", "-1", "abc", "1/path", "99999999999999999999999")) assertNull(NotificationTap.of(NotificationDestination.CHAT, id, provider))
    }

    @Test fun malformedOrForeignTapDataIsRejected() {
        val valid = "dasi-notification://chat/12?member=7&role=PROVIDER"
        assertNotNull(NotificationTap.parse(valid))
        for (uri in listOf(
            null, "", "https://chat/12?member=7&role=PROVIDER", "dasi-notification://inbox/12?member=7&role=PROVIDER",
            "dasi-notification://chat/0?member=7&role=PROVIDER", "dasi-notification://chat/12/x?member=7&role=PROVIDER",
            "dasi-notification://chat/9999999999999999999?member=7&role=PROVIDER", "dasi-notification://chat/12?role=PROVIDER",
            "dasi-notification://chat/12?member=7&role=ADMIN", "$valid&member=8", "dasi-notification://chat/12?member=0&role=PROVIDER",
        )) assertNull(uri, NotificationTap.parse(uri))
    }

    @Test fun onlyThePostingAccountOwnsATap() {
        val tap = NotificationTap.of(NotificationDestination.APPLICATION, "5", provider)!!
        assertTrue(tap.ownedBy(provider.copy(scope = 99))) // a new process restores the same account under a new scope
        assertFalse(tap.ownedBy(provider.copy(memberId = 8)))
        assertFalse(tap.ownedBy(provider.copy(role = AccountRole.CREATOR)))
        assertFalse(tap.ownedBy(SessionSnapshot(null, 4))) // signed out: dropped, never replayed after the next login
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

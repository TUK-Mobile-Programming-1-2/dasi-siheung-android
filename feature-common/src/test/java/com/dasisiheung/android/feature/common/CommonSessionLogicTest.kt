package com.dasisiheung.android.feature.common

import com.dasisiheung.android.core.data.common.AccountRepository
import com.dasisiheung.android.core.data.common.AccountRole
import com.dasisiheung.android.core.data.common.FakeAccountRepository
import com.dasisiheung.android.core.data.common.FixtureAuthenticatedSession
import com.dasisiheung.android.core.data.common.PendingAccountRepository
import com.dasisiheung.android.core.data.common.PendingAuthenticatedSession
import com.dasisiheung.android.core.data.common.SignOutOutcome
import com.dasisiheung.android.core.data.common.WithdrawResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Navigation/state/role adapter rules of the integrated common screens (no fake login, no claimed logout). */
class CommonSessionLogicTest {
    @Test fun switchTargetIsTheOtherRoleAndNullWhenUnknown() {
        assertEquals(AccountRole.PROVIDER, switchTarget(AccountRole.CREATOR))
        assertEquals(AccountRole.CREATOR, switchTarget(AccountRole.PROVIDER))
        assertNull(switchTarget(null)) // an unknown role never offers a switch
    }

    @Test fun signOutThenNavigatesOnlyAfterTheCredentialsWereCleared() = runTest {
        var navigated = 0
        val repo = FakeAccountRepository(FixtureAuthenticatedSession(AccountRole.PROVIDER))
        assertEquals(SignOutOutcome.Done, signOutThen(repo) { navigated++ })
        assertEquals(1, navigated)
    }

    @Test fun unavailableBridgeNeverNavigatesToLogin() = runTest {
        var navigated = 0
        val repo = PendingAccountRepository(PendingAuthenticatedSession())
        assertTrue(signOutThen(repo) { navigated++ } is SignOutOutcome.Unavailable)
        assertEquals(0, navigated)
    }

    @Test fun aThrowingBridgeIsUnavailableNotLoggedOut() = runTest {
        var navigated = 0
        val failing = object : AccountRepository by PendingAccountRepository(PendingAuthenticatedSession()) {
            override suspend fun logout(): SignOutOutcome = throw IllegalStateException("store failure")
        }
        assertTrue(signOutThen(failing) { navigated++ } is SignOutOutcome.Unavailable)
        assertEquals(0, navigated)
    }

    @Test fun aStaleSignOutNeverNavigatesToLogin() = runTest {
        var navigated = 0
        val stale = object : AccountRepository by PendingAccountRepository(PendingAuthenticatedSession()) {
            override suspend fun logout(): SignOutOutcome = SignOutOutcome.Stale
        }
        assertEquals(SignOutOutcome.Stale, signOutThen(stale) { navigated++ })
        assertEquals(0, navigated)
    }

    @Test fun cancellationIsNotSwallowedBySignOut() = runTest {
        val cancelling = object : AccountRepository by PendingAccountRepository(PendingAuthenticatedSession()) {
            override suspend fun logout(): SignOutOutcome = throw CancellationException("cancelled")
        }
        try { signOutThen(cancelling) { fail("must not navigate") }; fail("expected cancellation") } catch (_: CancellationException) { }
    }

    @Test fun withdrawEventsKeepUnavailableDistinctFromAccepted() {
        assertEquals(AccountUiEvent.Withdrawn, withdrawEvent(WithdrawResult.Accepted))
        assertEquals(AccountUiEvent.WithdrawBlocked, withdrawEvent(WithdrawResult.BlockedByReservation))
        assertEquals(AccountUiEvent.WithdrawUnavailable, withdrawEvent(WithdrawResult.Unavailable))
        assertEquals(AccountUiEvent.WithdrawUnavailable, withdrawEvent(null)) // a failed call is never "withdrawn"
        assertFalse(withdrawEvent(WithdrawResult.Unavailable) == AccountUiEvent.Withdrawn)
    }

    @Test fun routesKeepTheDocumentedTabRootsAndEscapeIds() {
        assertEquals("common/my", CommonRoutes.MY)
        assertEquals("common/chats", CommonRoutes.CHAT_LIST)
        assertEquals("common/notices/12", CommonRoutes.notice("12"))
        assertEquals("common/account?withdraw=true", CommonRoutes.account(withdraw = true))
    }
}

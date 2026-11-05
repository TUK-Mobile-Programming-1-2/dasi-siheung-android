package com.dasisiheung.android.core.data.common

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Codex F5 round 1: role and scope are one snapshot, and a stale sign-out can never clear a newer identity. */
@OptIn(ExperimentalCoroutinesApi::class)
class SessionSnapshotTest {
    @Test fun delayedLogoutOfProviderAMustNotSignOutProviderB() = runTest {
        val session = FixtureAuthenticatedSession(AccountRole.PROVIDER)
        val repo = FakeAccountRepository(session)
        val logout = async { repo.logout() }
        runCurrent() // A's logout is suspended in the fixture latency
        session.setRole(AccountRole.PROVIDER) // identity B, same role
        val b = session.snapshot.value
        advanceTimeBy(1_000); runCurrent()
        assertEquals(SignOutOutcome.Stale, logout.await()) // not Done: the caller must not navigate
        assertEquals(b, session.snapshot.value); assertEquals(AccountRole.PROVIDER, session.snapshot.value.role)
        assertEquals(AccountRole.PROVIDER, repo.profile.value.role) // B is still signed in
    }

    @Test fun delayedLogoutAcrossADifferentRoleIsStaleToo() = runTest {
        val session = FixtureAuthenticatedSession(AccountRole.CREATOR)
        val repo = FakeAccountRepository(session)
        val logout = async { repo.logout() }
        runCurrent()
        session.setRole(AccountRole.PROVIDER)
        advanceTimeBy(1_000); runCurrent()
        assertEquals(SignOutOutcome.Stale, logout.await())
        assertEquals(AccountRole.PROVIDER, session.snapshot.value.role)
    }

    @Test fun aCancelledLogoutLeavesTheSessionUntouched() = runTest {
        val session = FixtureAuthenticatedSession(AccountRole.PROVIDER)
        val repo = FakeAccountRepository(session)
        val before = session.snapshot.value
        val logout = async { repo.logout() }
        runCurrent()
        logout.cancel(); runCurrent()
        assertEquals(before, session.snapshot.value)
        assertEquals(AccountRole.PROVIDER, repo.profile.value.role)
    }

    @Test fun logoutWhileSignedOutDoesNothingAndNeverReportsDone() = runTest {
        val session = FixtureAuthenticatedSession(null)
        val repo = FakeAccountRepository(session)
        val before = session.snapshot.value
        assertEquals(SignOutOutcome.Stale, repo.logout())
        assertEquals(before, session.snapshot.value) // no scope bump either
    }

    @Test fun signOutIsAnAtomicCompareAndClear() = runTest {
        val session = FixtureAuthenticatedSession(AccountRole.CREATOR)
        val stale = session.snapshot.value
        session.setRole(AccountRole.CREATOR)
        assertEquals(SignOutOutcome.Stale, session.signOut(stale))
        assertEquals(AccountRole.CREATOR, session.snapshot.value.role)
        assertEquals(SignOutOutcome.Done, session.signOut(session.snapshot.value))
        assertNull(session.snapshot.value.role)
    }

    @Test fun delayedWithdrawOfAnOldIdentityDoesNotTouchTheNewOne() = runTest {
        val session = FixtureAuthenticatedSession(AccountRole.PROVIDER)
        val repo = FakeAccountRepository(session)
        val withdraw = async { runCatching { repo.withdraw("fixture") } }
        runCurrent()
        session.setRole(AccountRole.PROVIDER)
        advanceTimeBy(1_000); runCurrent()
        assertTrue(withdraw.await().exceptionOrNull() is StaleSessionException) // never "Accepted" for the wrong identity
        assertEquals(AccountRole.PROVIDER, session.snapshot.value.role)
    }

    @Test fun withdrawThenSignedOutProfileIsBlank() = runTest {
        val session = FixtureAuthenticatedSession(AccountRole.PROVIDER)
        val repo = FakeAccountRepository(session)
        assertEquals(WithdrawResult.Accepted, repo.withdraw("fixture"))
        assertNull(session.snapshot.value.role); assertEquals(blankProfile(null), repo.profile.value)
    }

    @Test fun aLateEditAcrossASameRoleIdentityChangeIsDropped() = runTest {
        val session = FixtureAuthenticatedSession(AccountRole.CREATOR)
        val repo = FakeAccountRepository(session)
        val late = async { runCatching { repo.updateProfile("옛 계정 수정", "옛 소개") } }
        runCurrent()
        session.setRole(AccountRole.CREATOR)
        advanceTimeBy(1_000); runCurrent()
        assertTrue(late.await().exceptionOrNull() is StaleSessionException)
        assertFalse(repo.profile.value.nickname == "옛 계정 수정")
    }

    @Test fun collectedProfilesNeverPairANewRoleWithAnOldIdentitysEdits() = runTest {
        val session = FixtureAuthenticatedSession(AccountRole.PROVIDER)
        val repo = FakeAccountRepository(session)
        val seen = mutableListOf<MyProfile>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { repo.profile.collect { seen += it } }
        repo.updateProfile("A의 닉네임", "A의 소개")
        session.signOut(session.snapshot.value)
        session.setRole(AccountRole.CREATOR)
        session.setRole(AccountRole.PROVIDER) // identity B
        runCurrent()
        val afterA = seen.dropWhile { it.nickname != "A의 닉네임" }.drop(1) // everything emitted after A's edit became visible
        assertTrue(afterA.isNotEmpty())
        for (p in afterA) {
            assertFalse("leak: $p", p.nickname == "A의 닉네임" || p.intro == "A의 소개")
            if (p.role == null) assertEquals(blankProfile(null), p) // signed-out emissions are blank
            if (p.role == AccountRole.CREATOR) assertTrue(p.nickname.contains("창작자"))
            if (p.role == AccountRole.PROVIDER) assertFalse(p.nickname.contains("창작자"))
        }
    }

    @Test fun snapshotEmissionsAreCoherentRoleScopePairs() = runTest {
        val session = FixtureAuthenticatedSession(AccountRole.PROVIDER)
        val seen = mutableListOf<SessionSnapshot>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { session.snapshot.collect { seen += it } }
        session.setRole(AccountRole.CREATOR); session.signOut(); session.setRole(AccountRole.PROVIDER)
        runCurrent()
        assertEquals(listOf(AccountRole.PROVIDER, AccountRole.CREATOR, null, AccountRole.PROVIDER), seen.map { it.role })
        assertEquals(seen.map { it.scope }, seen.map { it.scope }.sorted()) // strictly advancing, one scope per identity
        assertEquals(seen.size, seen.map { it.scope }.toSet().size)
    }

    @Test fun pendingSnapshotIsConstantAndRefusesSignOut() = runTest {
        val session = PendingAuthenticatedSession()
        val before = session.snapshot.value
        assertTrue(session.signOut(before) is SignOutOutcome.Unavailable)
        assertEquals(before, session.snapshot.value); assertNull(before.role)
    }
}

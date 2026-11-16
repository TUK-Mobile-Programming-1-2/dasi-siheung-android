package com.dasisiheung.android.core.data.common

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Integration of the user-branch common screens: no fake login, no fixed creator account, explicit "unavailable". */
class CommonSessionTest {
    @Test fun pendingSessionHasNoRoleAndCannotSignOut() = runTest {
        val session = PendingAuthenticatedSession()
        assertNull(session.role.value)
        assertTrue(session.signOut() is SignOutOutcome.Unavailable)
        assertNull(session.role.value) // a refused sign-out must not change anything
    }

    @Test fun pendingAccountNeverClaimsLogoutWithdrawOrAnIdentity() = runTest {
        val repo = PendingAccountRepository(PendingAuthenticatedSession())
        assertNull(repo.profile.value.role)
        assertEquals("", repo.profile.value.name); assertEquals("", repo.profile.value.loginId)
        assertTrue(repo.logout() is SignOutOutcome.Unavailable)
        assertEquals(WithdrawResult.Unavailable, repo.withdraw("fixture"))
        assertThrows(PendingBackendException::class.java) { runBlocking { repo.updateProfile("a", "b") } }
        assertThrows(PendingBackendException::class.java) { runBlocking { repo.changePassword("a", "b") } }
        assertThrows(PendingBackendException::class.java) { runBlocking { repo.changePhone("01012345678", "123456") } }
    }

    @Test fun pendingProfileFollowsTheInjectedSessionRole() = runTest {
        val session = FixtureAuthenticatedSession(AccountRole.PROVIDER)
        val repo = PendingAccountRepository(session)
        assertEquals(AccountRole.PROVIDER, repo.profile.value.role)
        assertEquals(AccountRole.PROVIDER, repo.profile.first().role)
        session.setRole(null)
        assertNull(repo.profile.value.role)
    }

    @Test fun fixtureProfileNeverShowsCreatorInAProviderSession() = runTest {
        val provider = FakeAccountRepository(FixtureAuthenticatedSession(AccountRole.PROVIDER))
        assertEquals(AccountRole.PROVIDER, provider.profile.value.role)
        assertFalse(provider.profile.value.nickname.contains("창작자"))
        val creator = FakeAccountRepository(FixtureAuthenticatedSession(AccountRole.CREATOR))
        assertEquals(AccountRole.CREATOR, creator.profile.value.role)
        assertNull(FakeAccountRepository(FixtureAuthenticatedSession(null)).profile.value.role)
    }

    @Test fun fixtureSignOutClearsTheRoleAndReportsDone() = runTest {
        val session = FixtureAuthenticatedSession(AccountRole.PROVIDER)
        val repo = FakeAccountRepository(session)
        assertEquals(SignOutOutcome.Done, repo.logout())
        assertNull(session.role.value); assertNull(repo.profile.value.role)
    }

    @Test fun pendingSupportingRepositoriesDoNotInventData() = runTest {
        assertEquals(emptyList<Conversation>(), PendingChatRepository().conversations())
        val support = PendingSupportRepository()
        assertEquals(emptyList<Notice>(), support.notices()); assertEquals(emptyList<Faq>(), support.faqs())
        assertEquals(emptyList<MyReport>(), support.myReports()); assertEquals(emptyList<BlockedUser>(), support.blockedUsers())
        assertThrows(PendingBackendException::class.java) { runBlocking { support.createInquiry("계정", "x", emptyList()) } }
        assertThrows(PendingBackendException::class.java) { runBlocking { support.report(ReportTarget("space", "1", "t"), "r", "d") } }
        assertThrows(PendingBackendException::class.java) { runBlocking { PendingPhotoRecordRepository().upload("1", com.dasisiheung.android.core.data.remote.ActivityPhotoPhase.BEFORE, emptyList()) } }
        val notifications = PendingNotificationSettingsRepository()
        assertThrows(PendingBackendException::class.java) { runBlocking { notifications.update(NotificationSettings(push = false)) } }
        assertEquals(NotificationSettings(), notifications.settings.value) // nothing pretends to be saved
    }
}

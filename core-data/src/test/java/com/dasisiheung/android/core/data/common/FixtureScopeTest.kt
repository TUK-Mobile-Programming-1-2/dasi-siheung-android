package com.dasisiheung.android.core.data.common

import kotlinx.coroutines.async
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Codex F5: the debug fixture must not carry one preview account's edits into another identity. */
class FixtureScopeTest {
    @Test fun editsDoNotSurviveProviderToSignedOutToCreator() = runTest {
        val session = FixtureAuthenticatedSession(AccountRole.PROVIDER)
        val repo = FakeAccountRepository(session)
        repo.updateProfile("내 닉네임", "내 소개")
        repo.changePhone("01099998888", "123456")
        assertEquals("내 닉네임", repo.profile.value.nickname)
        assertTrue(repo.profile.value.maskedPhone.endsWith("8888"))

        repo.logout()
        assertEquals(blankProfile(null), repo.profile.value) // signed out: blank, nothing of the old account

        session.setRole(AccountRole.CREATOR)
        val creator = repo.profile.value
        assertEquals(AccountRole.CREATOR, creator.role)
        assertFalse(creator.intro == "내 소개"); assertFalse(creator.maskedPhone.endsWith("8888"))
        assertFalse(creator.nickname == "내 닉네임")
    }

    @Test fun choosingAnotherPreviewIdentityResetsTheScope() = runTest {
        val session = FixtureAuthenticatedSession(AccountRole.CREATOR)
        val repo = FakeAccountRepository(session)
        repo.updateProfile("첫 계정", "소개")
        session.setRole(AccountRole.CREATOR) // the chooser picked an account again: a new preview identity
        assertFalse(repo.profile.value.nickname == "첫 계정")
    }

    @Test fun withdrawEndsTheFixtureSessionAndLeavesNothingBehind() = runTest {
        val session = FixtureAuthenticatedSession(AccountRole.PROVIDER)
        val repo = FakeAccountRepository(session)
        repo.updateProfile("탈퇴할 계정", "소개")
        assertEquals(WithdrawResult.Accepted, repo.withdraw("fixture"))
        assertNull(session.role.value); assertEquals(blankProfile(null), repo.profile.value)
        session.setRole(AccountRole.PROVIDER)
        assertFalse(repo.profile.value.nickname == "탈퇴할 계정")
    }

    @Test fun aDelayedEditFromAnOldScopeNeverLandsInTheNewOne() = runTest {
        val session = FixtureAuthenticatedSession(AccountRole.PROVIDER)
        val repo = FakeAccountRepository(session)
        val late = async { runCatching { repo.updateProfile("늦은 수정", "늦은 소개") } }
        runCurrent() // the edit is in flight
        session.signOut(); session.setRole(AccountRole.CREATOR)
        advanceTimeBy(1_000); runCurrent()
        assertTrue(late.await().exceptionOrNull() is StaleSessionException) // reported, not silently "saved"
        assertFalse(repo.profile.value.nickname == "늦은 수정"); assertFalse(repo.profile.value.intro == "늦은 소개")
    }

    @Test fun editsWhileSignedOutAreRefused() = runTest {
        val repo = FakeAccountRepository(FixtureAuthenticatedSession(null))
        assertThrows(StaleSessionException::class.java) { kotlinx.coroutines.runBlocking { repo.updateProfile("x", "y") } }
    }

    @Test fun aLegitimateNicknameEditIsKeptWithinTheSameScope() = runTest {
        val repo = FakeAccountRepository(FixtureAuthenticatedSession(AccountRole.CREATOR))
        repo.updateProfile("바꾼 닉네임", "바꾼 소개")
        assertEquals("바꾼 닉네임", repo.profile.value.nickname); assertEquals("바꾼 소개", repo.profile.value.intro)
        repo.updateProfile("또 바꿈", "바꾼 소개")
        assertEquals("또 바꿈", repo.profile.value.nickname)
    }

    @Test fun pendingSessionHasAConstantScope() = runTest {
        val session = PendingAuthenticatedSession()
        val before = session.snapshot.value.scope
        session.signOut()
        assertEquals(before, session.snapshot.value.scope)
    }
}

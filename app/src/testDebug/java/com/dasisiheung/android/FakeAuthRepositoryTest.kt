package com.dasisiheung.android

import com.dasisiheung.android.core.data.AuthResult
import com.dasisiheung.android.core.data.UserRole
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FakeAuthRepositoryTest {
    @Test fun fakeCannotAuthenticateOrCreateAnAccount() = runBlocking {
        val fake = FakeAuthRepository()
        assertTrue(fake.isDemo)
        assertEquals(AuthResult.Unavailable, fake.login("x@example.com", "hello123"))
        assertEquals(AuthResult.Unavailable, fake.signup(UserRole.CREATOR, "x@example.com", "hello123", "name", "01012345678", "tok"))
    }
}

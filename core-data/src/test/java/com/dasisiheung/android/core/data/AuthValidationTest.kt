package com.dasisiheung.android.core.data

import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class AuthValidationTest {
    @Test fun phoneMatchesBackendPatternBeforeNormalization() {
        for (phone in listOf("01012345678", "011-123-4567", "01612345678", "017-1234-5678", "0181234567", "01912345678")) assertNotNull(phone, AuthValidation.normalizePhone(phone))
        for (phone in listOf("01212345678", "010 1234 5678", "x01012345678", "010--1234-5678", "010123456", "010123456789")) assertNull(phone, AuthValidation.normalizePhone(phone))
        assertEquals("0111234567", AuthValidation.normalizePhone("011-123-4567"))
        assertEquals("011-123-4567", AuthValidation.formatPhone("0111234567"))
        assertEquals("010-1234-5678", AuthValidation.formatPhone("01012345678"))
    }
    @Test fun passwordUsesEightToSixtyFourAsciiLettersAndDigitsWithoutSymbolOrIdRule() {
        for (pw in listOf("hello123", "a1" + "x".repeat(62), "abc 1234", "same1234")) assertTrue(pw, AuthValidation.checkPassword(pw).ok)
        for (pw in listOf("short12", "a1" + "x".repeat(63), "abcdefgh", "12345678", "abc1234\n", "한글１２３４５６")) assertFalse(pw, AuthValidation.checkPassword(pw).ok)
    }
    @Test fun emailAndNameRules() {
        for (email in listOf("member@example.com", "user+tag@example.co.kr", "a.b+c@sub.example.co.kr", "first_last-1@example.io", "이름@예시.한국", "x@localhost", "x@bad_domain")) assertTrue(email, AuthValidation.isEmail(email))
        for (email in listOf("", " ", "x", "x@", "@example.com", "a@b@example.com", "x@.example.com", "x@example..com", "x@example.com.", "x y@example.com", " x@example.com", "x".repeat(255))) assertFalse(email, AuthValidation.isEmail(email))
        val maxEmail = "a".repeat(64) + "@" + "b".repeat(63) + "." + "c".repeat(63) + "." + "d".repeat(61)
        assertEquals(254, maxEmail.length); assertTrue(AuthValidation.isEmail(maxEmail)); assertFalse(AuthValidation.isEmail(maxEmail + "d"))
        assertTrue(AuthValidation.isName("이우진")); assertTrue(AuthValidation.isName(" 이름 ")); assertTrue(AuthValidation.isName("x".repeat(30)))
        assertFalse(AuthValidation.isName(" ")); assertFalse(AuthValidation.isName("x".repeat(31)))
    }
    @Test fun roleMappingIsExplicitAtApiBoundary() {
        assertEquals(SignupRole.USER, UserRole.CREATOR.toSignupRole()); assertEquals(SignupRole.PROVIDER, UserRole.PROVIDER.toSignupRole())
    }
    @Test fun fakeCannotAuthenticateOrCreateAnAccount() = runTest {
        val fake = FakeAuthRepository()
        assertEquals(AuthResult.Unavailable, fake.login("x@example.com", "hello123"))
        assertEquals(AuthResult.Unavailable, fake.signup(UserRole.CREATOR, "x@example.com", "hello123", "name", "01012345678"))
    }
}

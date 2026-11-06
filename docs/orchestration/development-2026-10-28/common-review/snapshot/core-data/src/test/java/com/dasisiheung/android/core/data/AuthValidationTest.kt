package com.dasisiheung.android.core.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthValidationTest {
    @Test fun phone() {
        assertEquals("01012345678", AuthValidation.normalizePhone("010-1234-5678"))
        assertNull(AuthValidation.normalizePhone("011-1234-5678"))
        assertNull(AuthValidation.normalizePhone("010-123-456"))
        assertEquals("010-1234-5678", AuthValidation.formatPhone("01012345678"))
        assertEquals("010-12", AuthValidation.formatPhone("01012"))
    }

    @Test fun otp() {
        assertTrue(AuthValidation.isOtp("123456"))
        assertFalse(AuthValidation.isOtp("12345"))
        assertFalse(AuthValidation.isOtp("12345a"))
    }

    @Test fun passwordRule() {
        val ok = AuthValidation.checkPassword("siheung2026!", "creator_siheung")
        assertTrue(ok.ok)
        assertFalse(AuthValidation.checkPassword("short1!", "x").lengthAndMix) // 7 chars
        assertFalse(AuthValidation.checkPassword("a".repeat(19) + "1!", "x").lengthAndMix) // 21 chars
        assertFalse(AuthValidation.checkPassword("onlyletters!", "x").lengthAndMix) // no digit
        assertFalse(AuthValidation.checkPassword("12345678!", "x").lengthAndMix) // no letter
        assertFalse(AuthValidation.checkPassword("siheung2026", "x").lengthAndMix) // no symbol
        val same = AuthValidation.checkPassword("creator_1!", "creator_1!")
        assertTrue(same.lengthAndMix); assertFalse(same.differsFromId); assertFalse(same.ok)
        assertFalse(AuthValidation.checkPassword("", "").differsFromId)
    }
}

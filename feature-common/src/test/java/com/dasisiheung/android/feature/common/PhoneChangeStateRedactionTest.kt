package com.dasisiheung.android.feature.common

import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneChangeStateRedactionTest {
    @Test fun diagnosticOutputExcludesPhoneCodeAndErrorAcrossRequestStates() {
        for (codeSent in listOf(false, true)) {
            for (busy in listOf(false, true)) {
                val state = PhoneChangeState(
                    phone = "01012345678",
                    code = "654321",
                    codeSent = codeSent,
                    busy = busy,
                    error = "Private server response with phone and OTP",
                )
                assertEquals("PhoneChangeState(codeSent=$codeSent, busy=$busy)", state.toString())
                assertEquals(state.toString(), state.copy(phone = "01098765432", code = "123456", error = null).toString())
            }
        }
    }
}

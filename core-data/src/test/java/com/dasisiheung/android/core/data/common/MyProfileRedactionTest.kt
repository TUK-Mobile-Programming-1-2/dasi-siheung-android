package com.dasisiheung.android.core.data.common

import org.junit.Assert.assertEquals
import org.junit.Test

class MyProfileRedactionTest {
    @Test fun diagnosticOutputExcludesProfileDataForEveryRole() {
        for (role in listOf(null) + AccountRole.entries) {
            val profile = MyProfile(
                name = "Private Name",
                nickname = "Private Nickname",
                intro = "Private Introduction",
                role = role,
                loginId = "private-login",
                region = "Private Region",
                joinedAt = "2026-11-04",
                maskedPhone = "010-****-5678",
                hasConfirmedReservation = true,
            )
            assertEquals("MyProfile(role=$role, redacted=true)", profile.toString())
            assertEquals(profile.toString(), profile.copy(name = "Another Name", hasConfirmedReservation = false).toString())
        }
    }
}

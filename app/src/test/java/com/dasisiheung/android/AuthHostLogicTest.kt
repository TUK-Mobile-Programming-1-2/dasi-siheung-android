package com.dasisiheung.android

import com.dasisiheung.android.core.data.UserRole
import com.dasisiheung.android.core.data.common.AccountRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Host-side adapters between the auth module and the imported common documents / role types. */
class AuthHostLogicTest {
    @Test fun commonRolesMapToTheAuthRolesWithoutInventingOne() {
        assertEquals(UserRole.CREATOR, authRole(AccountRole.CREATOR))
        assertEquals(UserRole.PROVIDER, authRole(AccountRole.PROVIDER))
        assertNull(authRole(null)) // account switch to "unknown" goes to the role chooser, never a default role
    }

    @Test fun authEntryRoutes() {
        assertEquals(Routes.EMAIL, authEntryRoute(UserRole.PROVIDER))
        assertEquals(Routes.EMAIL, authEntryRoute(null))
        assertEquals(Routes.EMAIL, authEntryRoute(UserRole.CREATOR))
    }
}

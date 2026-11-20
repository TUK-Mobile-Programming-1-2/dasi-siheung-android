package com.dasisiheung.android

import com.dasisiheung.android.core.data.UserRole
import com.dasisiheung.android.core.data.common.AccountRole
import com.dasisiheung.android.feature.auth.Term
import com.dasisiheung.android.feature.common.CommonDoc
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

    @Test fun signupTermsMapToSharedCommonDocsOrNull() {
        assertEquals(CommonDoc.Terms, termToCommonDoc(Term.Service))
        assertEquals(CommonDoc.Privacy, termToCommonDoc(Term.Privacy))
        assertEquals(CommonDoc.Location, termToCommonDoc(Term.Location))
        assertNull(termToCommonDoc(Term.Age14))
        assertNull(termToCommonDoc(Term.Marketing))
    }
}

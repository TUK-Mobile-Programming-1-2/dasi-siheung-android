package com.dasisiheung.android

import com.dasisiheung.android.core.data.UserRole
import com.dasisiheung.android.core.data.common.AccountRole
import com.dasisiheung.android.feature.auth.Term
import com.dasisiheung.android.feature.common.CommonDoc

// Signup/login legal links open the shared DocumentScreen, which routes to the approved HTTPS URL once configured
// or displays DOCUMENT_UNAVAILABLE_NOTICE without fabricating unapproved policy clauses (Codex F1).

/** Common-screen account type -> auth role. Unknown stays unknown (no default role is ever chosen). */
internal fun authRole(role: AccountRole?): UserRole? = when (role) {
    AccountRole.CREATOR -> UserRole.CREATOR
    AccountRole.PROVIDER -> UserRole.PROVIDER
    null -> null
}

internal fun termToCommonDoc(term: Term): CommonDoc? = when (term) {
    Term.Service -> CommonDoc.Terms
    Term.Privacy -> CommonDoc.Privacy
    Term.Location -> CommonDoc.Location
    Term.Age14, Term.Marketing -> null
}

/** Login remains the entry even when no previous signup role exists. */
@Suppress("UNUSED_PARAMETER")
internal fun authEntryRoute(role: UserRole?): String = Routes.EMAIL

package com.dasisiheung.android

import com.dasisiheung.android.core.data.UserRole
import com.dasisiheung.android.core.data.common.AccountRole

// Signup 보기 links stay on the auth module's "document not available" dialog: no policy text may be shown as
// operative consent text until approved documents with a version are supplied (Codex F1).

/** Common-screen account type -> auth role. Unknown stays unknown (no default role is ever chosen). */
internal fun authRole(role: AccountRole?): UserRole? = when (role) {
    AccountRole.CREATOR -> UserRole.CREATOR
    AccountRole.PROVIDER -> UserRole.PROVIDER
    null -> null
}

/** Login remains the entry even when no previous signup role exists. */
@Suppress("UNUSED_PARAMETER")
internal fun authEntryRoute(role: UserRole?): String = Routes.EMAIL

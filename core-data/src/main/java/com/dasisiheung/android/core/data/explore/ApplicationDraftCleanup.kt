package com.dasisiheung.android.core.data.explore

interface ApplicationDraftCleanup {
    suspend fun forgetStoredDrafts(memberId: Long)
    suspend fun sweepStoredDrafts(signedInMember: Long)
}

package com.dasisiheung.android

import org.junit.Assert.assertEquals
import org.junit.Test

class ChatReplyFailureTest {
    @Test fun inMemoryThreadForSameAccountRestoresOriginalNotification() {
        assertEquals(
            ReplyFailureAction.RESTORE_THREAD,
            decideReplyFailureAction(
                hasInMemoryThreadForCurrentSession = true,
                hasPostableLines = true,
                tapOwnedByCurrentSession = true,
                canPost = true,
            ),
        )
    }

    @Test fun emptyThreadsAfterProcessDeathPostsFallbackRetryNotificationForSameAccount() {
        assertEquals(
            ReplyFailureAction.POST_RETRY_NOTIFICATION,
            decideReplyFailureAction(
                hasInMemoryThreadForCurrentSession = false,
                hasPostableLines = false,
                tapOwnedByCurrentSession = true,
                canPost = true,
            ),
        )
    }

    @Test fun signedOutOrSwitchedAccountCancelsStaleSpinnerOnlyWhenNoActiveThreadExists() {
        assertEquals(
            ReplyFailureAction.CANCEL_STALE_NOTIFICATION,
            decideReplyFailureAction(
                hasInMemoryThreadForCurrentSession = false,
                hasPostableLines = false,
                tapOwnedByCurrentSession = false,
                canPost = true,
            ),
        )
    }

    @Test fun switchedAccountWithOwnActiveThreadNeverCancelsNewAccountNotification() {
        assertEquals(
            ReplyFailureAction.NO_OP,
            decideReplyFailureAction(
                hasInMemoryThreadForCurrentSession = true,
                hasPostableLines = true,
                tapOwnedByCurrentSession = false,
                canPost = true,
            ),
        )
    }

    @Test fun missingPostPermissionOrBlankReplyAfterProcessDeathCancelsSpinnerInsteadOfPosting() {
        assertEquals(
            ReplyFailureAction.CANCEL_STALE_NOTIFICATION,
            decideReplyFailureAction(
                hasInMemoryThreadForCurrentSession = false,
                hasPostableLines = false,
                tapOwnedByCurrentSession = true,
                canPost = false,
            ),
        )
        assertEquals(
            ReplyFailureAction.CANCEL_STALE_NOTIFICATION,
            decideReplyFailureAction(
                hasInMemoryThreadForCurrentSession = false,
                hasPostableLines = false,
                tapOwnedByCurrentSession = true,
                canPost = true,
                postRetryOnEmpty = false,
            ),
        )
    }
}

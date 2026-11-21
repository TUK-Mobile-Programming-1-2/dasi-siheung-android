package com.dasisiheung.android

import com.dasisiheung.android.core.data.ApiResult
import com.dasisiheung.android.core.data.common.AccountRole
import com.dasisiheung.android.core.data.common.ChatRepository
import com.dasisiheung.android.core.data.common.PendingChatRepository
import com.dasisiheung.android.core.data.common.RemoteCallException
import com.dasisiheung.android.core.data.common.SessionSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ChatNotificationReplyReadTest {
    private val origin = SessionSnapshot(AccountRole.CREATOR, scope = 7, memberId = 3)
    private val expectedRead = ReadAttempt("12", 42, origin)
    private val networkError = RemoteCallException(ApiResult.Failure(ApiResult.Kind.NETWORK))

    @Test fun successfulReadNeedsOnlyOneAttempt() = runTest {
        val chat = RecordingChat {}

        markNotificationReplyRead(chat, "12", 42, origin) { origin }

        assertEquals(listOf(expectedRead), chat.reads)
        assertEquals(0, chat.sends)
    }

    @Test fun transientFailureRetriesOnlyTheOriginalWatermarkOnce() = runTest {
        val chat = RecordingChat { throw networkError }

        markNotificationReplyRead(chat, "12", 42, origin) { origin }

        assertEquals(listOf(expectedRead, expectedRead), chat.reads)
        assertEquals(0, chat.sends)
    }

    @Test fun forbiddenReadStopsAfterOneAttempt() = runTest {
        val chat = RecordingChat { throw RemoteCallException(ApiResult.Failure(ApiResult.Kind.HTTP, 403)) }

        markNotificationReplyRead(chat, "12", 42, origin) { origin }

        assertEquals(listOf(expectedRead), chat.reads)
    }

    @Test fun unauthorizedReadCanRetryAfterSameSessionRenewsCredentials() = runTest {
        val chat = RecordingChat { attempt ->
            if (attempt == 1) throw RemoteCallException(ApiResult.Failure(ApiResult.Kind.HTTP, 401))
        }

        markNotificationReplyRead(chat, "12", 42, origin) { origin }

        assertEquals(listOf(expectedRead, expectedRead), chat.reads)
    }

    @Test fun replacedSessionStopsRetryEvenIfTheSameMemberSignsBackIn() = runTest {
        var current = origin
        val chat = RecordingChat { throw networkError }

        val replyRead = launch { markNotificationReplyRead(chat, "12", 42, origin) { current } }
        runCurrent()
        current = origin.copy(scope = origin.scope + 2)
        replyRead.join()

        assertEquals(listOf(expectedRead), chat.reads)
    }

    @Test fun readTimeoutAllowsOneMoreAttempt() = runTest {
        val chat = RecordingChat { attempt -> if (attempt == 1) awaitCancellation() }

        markNotificationReplyRead(chat, "12", 42, origin) { origin }

        assertEquals(listOf(expectedRead, expectedRead), chat.reads)
    }

    @Test fun readCancellationPropagatesWithoutRetrying() = runTest {
        val cancelled = CancellationException("read cancelled")
        val chat = RecordingChat { throw cancelled }

        try {
            markNotificationReplyRead(chat, "12", 42, origin) { origin }
            fail("Expected read cancellation")
        } catch (e: CancellationException) {
            assertEquals(cancelled.message, e.message)
        }

        assertEquals(listOf(expectedRead), chat.reads)
    }

    private data class ReadAttempt(val conversationId: String, val messageId: Long, val origin: SessionSnapshot)

    private class RecordingChat(private val respond: suspend (Int) -> Unit) : ChatRepository by PendingChatRepository() {
        val reads = mutableListOf<ReadAttempt>()
        var sends = 0
            private set

        override suspend fun markRead(conversationId: String, lastMessageId: Long, origin: SessionSnapshot) {
            reads += ReadAttempt(conversationId, lastMessageId, origin)
            respond(reads.size)
        }

        override suspend fun sendMessage(conversationId: String, content: String): Nothing {
            sends++
            error("The reply has already been sent")
        }
    }
}

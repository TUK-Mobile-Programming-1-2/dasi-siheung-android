package com.dasisiheung.android

import com.dasisiheung.android.core.data.ApiResult
import com.dasisiheung.android.core.data.common.ChatRepository
import com.dasisiheung.android.core.data.common.RemoteCallException
import com.dasisiheung.android.core.data.common.SessionSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeoutOrNull

// Keep the read update and its retry within a short window while the broadcast is pending.
private const val READ_ATTEMPT_TIMEOUT_MS = 2_000L
private const val READ_RETRY_DELAY_MS = 250L

/** The server's read watermark never moves backward, so the same position can be submitted again. */
internal suspend fun markNotificationReplyRead(
    chat: ChatRepository,
    conversationId: String,
    lastMessageId: Long,
    origin: SessionSnapshot,
    currentSession: () -> SessionSnapshot,
) {
    repeat(2) { attempt ->
        currentCoroutineContext().ensureActive()
        if (currentSession() != origin) return
        val retryable = try {
            withTimeoutOrNull(READ_ATTEMPT_TIMEOUT_MS) {
                chat.markRead(conversationId, lastMessageId, origin)
                false
            } ?: true
        } catch (e: CancellationException) {
            throw e
        } catch (e: RemoteCallException) {
            // A 401 may have renewed the token. The next attempt still checks and uses the original session.
            val failure = e.failure
            failure.kind == ApiResult.Kind.NETWORK || failure.status in setOf(401, 408, 500, 502, 503, 504)
        } catch (_: Exception) {
            false
        }
        if (!retryable || attempt == 1) return
        delay(READ_RETRY_DELAY_MS)
    }
}

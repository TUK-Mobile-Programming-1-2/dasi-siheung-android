package com.dasisiheung.android

import com.dasisiheung.android.core.data.common.AccountRole
import com.dasisiheung.android.core.data.common.AuthenticatedSession
import com.dasisiheung.android.core.data.common.ChatMessage
import com.dasisiheung.android.core.data.common.ChatRepository
import com.dasisiheung.android.core.data.common.PendingChatRepository
import com.dasisiheung.android.core.data.common.SessionSnapshot
import com.dasisiheung.android.core.data.common.SignOutOutcome
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/** ChatActionReceiver goAsync() 8초 타임아웃 방어 및 PendingResult.finish() 호출 보장 검증. */
@OptIn(ExperimentalCoroutinesApi::class)
class ChatActionReceiverTest {
    private val origin = SessionSnapshot(AccountRole.CREATOR, scope = 3L, memberId = 42L)
    private val tap = NotificationTap(NotificationDestination.CHAT, id = "101", memberId = 42L, role = AccountRole.CREATOR)

    private class FakeSession(
        initial: SessionSnapshot,
        private val onRestore: suspend () -> Unit = {},
    ) : AuthenticatedSession {
        private val flow = MutableStateFlow(initial)
        override val snapshot: StateFlow<SessionSnapshot> = flow
        override suspend fun restore() = onRestore()
        override suspend fun signOut(expected: SessionSnapshot): SignOutOutcome = SignOutOutcome.Done
    }

    private class RecordingNotifications(
        private val cachedLastMessageId: Long? = null,
    ) : ChatNotificationActions {
        val cleared = mutableListOf<String>()
        val appended = mutableListOf<Pair<String, ChatNotificationCenter.Line>>()
        val refreshed = mutableListOf<String>()
        val replyFailed = mutableListOf<String>()
        val spinnerCleared = mutableListOf<String>()

        override fun lastMessageId(conversationId: String): Long? = cachedLastMessageId
        override fun clear(conversationId: String) { cleared += conversationId }
        override fun append(
            conversationId: String,
            title: String,
            subText: String?,
            line: ChatNotificationCenter.Line,
            expected: SessionSnapshot,
        ) { appended += conversationId to line }
        override fun refresh(conversationId: String) { refreshed += conversationId }
        override fun notifyReplyFailed(conversationId: String, tap: NotificationTap) { replyFailed += conversationId }
        override fun clearReplySpinner(conversationId: String, tap: NotificationTap) { spinnerCleared += conversationId }
    }

    @Test fun `답장 네트워크 호출이 8초를 넘기면 타임아웃 후 실패 알림과 finish를 보장한다`() = runTest {
        assertEquals(8_000L, CHAT_ACTION_TIMEOUT_MS)
        val notifications = RecordingNotifications()
        val hangingChat = object : ChatRepository by PendingChatRepository() {
            override suspend fun sendMessage(conversationId: String, content: String): ChatMessage = awaitCancellation()
        }
        var finishCalls = 0

        val job = launch {
            executeChatAction(
                action = ChatActionReceiver.ACTION_REPLY,
                tap = tap,
                reply = "안녕하세요",
                chat = hangingChat,
                notifications = notifications,
                session = FakeSession(origin),
                onFinish = { finishCalls++ },
            )
        }

        advanceTimeBy(CHAT_ACTION_TIMEOUT_MS - 1L)
        runCurrent()
        assertEquals(0, finishCalls)
        assertTrue(notifications.replyFailed.isEmpty())

        advanceTimeBy(1L)
        runCurrent()
        assertTrue(job.isCompleted)
        assertEquals(1, finishCalls)
        assertEquals(listOf("101"), notifications.replyFailed)
        assertTrue(notifications.spinnerCleared.isEmpty())
    }

    @Test fun `읽음 처리 네트워크 호출이 8초를 넘기면 타임아웃 후 알림 복구와 finish를 보장한다`() = runTest {
        val notifications = RecordingNotifications(cachedLastMessageId = 77L)
        val hangingChat = object : ChatRepository by PendingChatRepository() {
            override suspend fun markRead(conversationId: String, lastMessageId: Long, origin: SessionSnapshot) {
                awaitCancellation()
            }
        }
        var finishCalls = 0

        val job = launch {
            executeChatAction(
                action = ChatActionReceiver.ACTION_READ,
                tap = tap,
                reply = null,
                chat = hangingChat,
                notifications = notifications,
                session = FakeSession(origin),
                onFinish = { finishCalls++ },
            )
        }

        advanceTimeBy(CHAT_ACTION_TIMEOUT_MS)
        runCurrent()
        assertTrue(job.isCompleted)
        assertEquals(1, finishCalls)
        assertEquals(listOf("101"), notifications.refreshed)
        assertTrue(notifications.cleared.isEmpty())
    }

    @Test fun `답장 전송 성공 뒤 후속 읽음 처리가 8초 상한에 걸리면 실패 알림 대신 스피너만 정리한다`() = runTest {
        val notifications = RecordingNotifications(cachedLastMessageId = 88L)
        val slowRestoreSession = FakeSession(origin) { delay(7_500L) }
        val chat = object : ChatRepository by PendingChatRepository() {
            override suspend fun sendMessage(conversationId: String, content: String): ChatMessage =
                ChatMessage("99", conversationId, 42L, "나", true, content, "10:00")
            override suspend fun markRead(conversationId: String, lastMessageId: Long, origin: SessionSnapshot) {
                awaitCancellation()
            }
        }
        var finishCalls = 0

        val job = launch {
            executeChatAction(
                action = ChatActionReceiver.ACTION_REPLY,
                tap = tap,
                reply = "곧 갈게요",
                chat = chat,
                notifications = notifications,
                session = slowRestoreSession,
                onFinish = { finishCalls++ },
            )
        }

        advanceTimeBy(CHAT_ACTION_TIMEOUT_MS)
        runCurrent()
        assertTrue(job.isCompleted)
        assertEquals(1, finishCalls)
        assertEquals(1, notifications.appended.size)
        assertTrue(notifications.replyFailed.isEmpty())
        assertEquals(listOf("101"), notifications.spinnerCleared)
    }

    @Test fun `정상 완료와 예외와 외부 취소 모든 경로에서 finish가 정확히 한 번 호출된다`() = runTest {
        // 1) 정상 완료 (ACTION_READ)
        val okNotifications = RecordingNotifications(cachedLastMessageId = 55L)
        val readIds = mutableListOf<Long>()
        val okChat = object : ChatRepository by PendingChatRepository() {
            override suspend fun markRead(conversationId: String, lastMessageId: Long, origin: SessionSnapshot) {
                readIds += lastMessageId
            }
        }
        var okFinish = 0
        executeChatAction(
            action = ChatActionReceiver.ACTION_READ,
            tap = tap,
            reply = null,
            chat = okChat,
            notifications = okNotifications,
            session = FakeSession(origin),
            onFinish = { okFinish++ },
        )
        assertEquals(1, okFinish)
        assertEquals(listOf(55L), readIds)
        assertEquals(listOf("101"), okNotifications.cleared)

        // 2) 일반 예외 (ACTION_REPLY)
        val failNotifications = RecordingNotifications()
        val failingChat = object : ChatRepository by PendingChatRepository() {
            override suspend fun sendMessage(conversationId: String, content: String): ChatMessage =
                throw IOException("network error")
        }
        var failFinish = 0
        executeChatAction(
            action = ChatActionReceiver.ACTION_REPLY,
            tap = tap,
            reply = "테스트",
            chat = failingChat,
            notifications = failNotifications,
            session = FakeSession(origin),
            onFinish = { failFinish++ },
        )
        assertEquals(1, failFinish)
        assertEquals(listOf("101"), failNotifications.replyFailed)

        // 3) 외부 코루틴 취소
        val cancelNotifications = RecordingNotifications()
        val hangingChat = object : ChatRepository by PendingChatRepository() {
            override suspend fun sendMessage(conversationId: String, content: String): ChatMessage = awaitCancellation()
        }
        var cancelFinish = 0
        val job = launch {
            executeChatAction(
                action = ChatActionReceiver.ACTION_REPLY,
                tap = tap,
                reply = "취소 테스트",
                chat = hangingChat,
                notifications = cancelNotifications,
                session = FakeSession(origin),
                onFinish = { cancelFinish++ },
            )
        }
        runCurrent()
        job.cancel(CancellationException("external cancel"))
        advanceUntilIdle()
        assertEquals(1, cancelFinish)
    }
}

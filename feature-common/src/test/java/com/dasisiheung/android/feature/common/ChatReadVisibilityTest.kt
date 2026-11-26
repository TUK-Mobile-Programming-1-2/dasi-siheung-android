package com.dasisiheung.android.feature.common

import com.dasisiheung.android.core.data.LoadState
import androidx.lifecycle.SavedStateHandle
import com.dasisiheung.android.core.data.common.*
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ChatReadVisibilityTest {
    private val dispatcher = StandardTestDispatcher()
    @Before fun before() = Dispatchers.setMain(dispatcher)
    @After fun after() = Dispatchers.resetMain()
    private fun message(id: Long, mine: Boolean = false) = ChatMessage("$id", "7", 1, "", mine, "text")
    private fun vm(chat: ChatRepository) = ChatRoomViewModel(SavedStateHandle(mapOf(CommonRoutes.ARG_ID to "7")), chat, FixtureAuthenticatedSession(AccountRole.PROVIDER))
    private fun conversation(watermark: Long = 0) = Conversation("7", "", "", "", 0, AccountRole.CREATOR, "", "", 0L to 0L, counterpartLastReadMessageId = watermark)

    @Test fun delayedFetchAndOffscreenPollNeverMarkFetchedMessagesRead() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val marked = mutableListOf<Long>()
        val chat = object : ChatRepository by PendingChatRepository() {
            override suspend fun conversation(id: String) = conversation()
            override suspend fun messages(conversationId: String, after: Long?, before: Long?, size: Int?): List<ChatMessage> {
                gate.await(); return if (after == null) listOf(message(1), message(2)) else listOf(message(3))
            }
            override suspend fun markRead(conversationId: String, lastMessageId: Long) { marked += lastMessageId }
        }
        val model = vm(chat); runCurrent()
        model.visibleMessagesChanged(null) // leave RESUMED before initial GET completes
        gate.complete(Unit); advanceUntilIdle()
        assertTrue(marked.isEmpty())
        model.visibleMessagesChanged(1) // only this older row is in the viewport
        assertEquals(listOf(1L), marked)
        model.visibleMessagesChanged(null)
        model.pollNewMessages()
        assertEquals(listOf(1L), marked)
        model.visibleMessagesChanged(3)
        assertEquals(listOf(1L, 3L), marked)
    }

    @Test fun failedReadRetriesOnEmptyPollAndStopsAfterAcknowledgement() = runTest(dispatcher) {
        val marked = mutableListOf<Long>()
        var metadataReads = 0
        val chat = object : ChatRepository by PendingChatRepository() {
            override suspend fun conversation(id: String): Conversation {
                metadataReads++
                if (metadataReads == 2) throw IllegalStateException("metadata offline")
                return conversation(3)
            }
            override suspend fun messages(conversationId: String, after: Long?, before: Long?, size: Int?) = if (after == null) listOf(message(2), message(3, true)) else emptyList()
            override suspend fun markRead(conversationId: String, lastMessageId: Long) {
                marked += lastMessageId
                if (marked.size == 1) throw IllegalStateException("read offline")
            }
        }
        val model = vm(chat); advanceUntilIdle()
        model.visibleMessagesChanged(3)
        assertTrue(marked.isEmpty())
        model.visibleMessagesChanged(2)
        model.pollNewMessages(); model.pollNewMessages()
        assertEquals(listOf(2L, 2L), marked)
        assertTrue((model.messages.value as LoadState.Loaded).data.last().readBy(model.conversation.value!!.counterpartLastReadMessageId))
    }

    @Test fun hidingRoomCancelsReadWithoutDetachedRetry() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        var calls = 0
        val chat = object : ChatRepository by PendingChatRepository() {
            override suspend fun conversation(id: String) = conversation()
            override suspend fun messages(conversationId: String, after: Long?, before: Long?, size: Int?) = if (after == null) listOf(message(1)) else emptyList()
            override suspend fun markRead(conversationId: String, lastMessageId: Long) { calls++; gate.await() }
        }
        val model = vm(chat); advanceUntilIdle()
        val read = launch { model.visibleMessagesChanged(1) }; runCurrent()
        read.cancelAndJoin(); model.visibleMessagesChanged(null)
        model.pollNewMessages(); assertEquals(1, calls)
        gate.complete(Unit)
        model.visibleMessagesChanged(1); assertEquals(2, calls)
    }

    @Test fun receiptsRespectThresholdZeroOwnershipAndInvalidIds() {
        assertFalse(message(1, true).readBy(0))
        assertTrue(message(2, true).readBy(2))
        assertFalse(message(3, true).readBy(2))
        assertFalse(message(1).readBy(2))
        assertFalse(message(1, true).copy(id = "invalid").readBy(2))
    }
    @Test fun metadataReadStartedBeforeLocalBlockCannotOverwriteCompletedBlock() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        var delayMetadata = false
        val chat = object : ChatRepository by PendingChatRepository() {
            override suspend fun conversation(id: String): Conversation { if (delayMetadata) gate.await(); return conversation() }
            override suspend fun messages(conversationId: String, after: Long?, before: Long?, size: Int?) = emptyList<ChatMessage>()
            override suspend fun block(conversation: Conversation) = Unit
        }
        val model = vm(chat); advanceUntilIdle()
        delayMetadata = true
        val poll = launch { model.pollNewMessages() }; runCurrent()
        model.block {}; runCurrent()
        assertTrue(model.conversation.value!!.blocked)
        gate.complete(Unit); poll.join()
        assertTrue(model.conversation.value!!.blocked)
    }

}

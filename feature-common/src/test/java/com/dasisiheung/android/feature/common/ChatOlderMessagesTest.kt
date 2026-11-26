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
class ChatOlderMessagesTest {
    private val dispatcher = StandardTestDispatcher()
    @Before fun before() = Dispatchers.setMain(dispatcher)
    @After fun after() = Dispatchers.resetMain()

    private fun message(id: Long) = ChatMessage("$id", "7", 1, "", false, "text")
    private fun vm(chat: ChatRepository) = ChatRoomViewModel(SavedStateHandle(mapOf(CommonRoutes.ARG_ID to "7")), chat, FixtureAuthenticatedSession(AccountRole.PROVIDER))
    private fun conversation() = Conversation("7", "", "", "", 0, AccountRole.CREATOR, "", "", 0L to 0L)
    private fun ids(state: LoadState<List<ChatMessage>>) = (state as LoadState.Loaded).data.map { it.id.toLong() }

    /** 서버처럼 동작: 기본은 최근 50건, before는 그 앞의 마지막 50건, after는 그 뒤의 새 메시지. 모두 오래된 순. */
    private fun serverFor(all: MutableList<Long>, gate: CompletableDeferred<Unit>? = null, olderCalls: IntArray? = null, fail: BooleanArray? = null) =
        object : ChatRepository by PendingChatRepository() {
            override suspend fun conversation(id: String) = conversation()
            override suspend fun messages(conversationId: String, after: Long?, before: Long?, size: Int?): List<ChatMessage> {
                if (before != null) {
                    olderCalls?.let { it[0]++ }
                    gate?.await()
                    if (fail?.get(0) == true) throw IllegalStateException("network")
                    return all.filter { it < before }.takeLast(size ?: 50).map(::message)
                }
                if (after != null) return all.filter { it > after }.map(::message)
                return all.takeLast(size ?: 50).map(::message)
            }
            override suspend fun markRead(conversationId: String, lastMessageId: Long) = Unit
        }

    @Test fun pollingAfterOwnSendDoesNotSkipIncomingMessage() = runTest(dispatcher) {
        val all = mutableListOf(11L)
        val server = serverFor(all)
        val chat = object : ChatRepository by server {
            override suspend fun sendMessage(conversationId: String, content: String): ChatMessage {
                all.addAll(listOf(12L, 13L))
                return message(13L).copy(mine = true)
            }
        }
        val model = vm(chat)
        advanceUntilIdle()
        model.onInput("reply")
        model.send()
        advanceUntilIdle()
        model.pollNewMessages()
        model.pollNewMessages()
        assertEquals(listOf(11L, 12L, 13L), ids(model.messages.value))
    }

    @Test fun olderPagesPrependInOrderAndStopAtShortPage() = runTest(dispatcher) {
        val all = (1L..120L).toMutableList()
        val calls = IntArray(1)
        val model = vm(serverFor(all, olderCalls = calls)); advanceUntilIdle()
        assertEquals((71L..120L).toList(), ids(model.messages.value))
        assertTrue(model.hasOlder.value)

        model.loadOlder(); advanceUntilIdle()
        assertEquals((21L..120L).toList(), ids(model.messages.value))
        assertTrue(model.hasOlder.value) // a full page of 50 may have more behind it

        model.loadOlder(); advanceUntilIdle()
        assertEquals((1L..120L).toList(), ids(model.messages.value))
        assertFalse(model.hasOlder.value) // 20 < 50: the start of the room
        assertEquals(2, calls[0])

        model.loadOlder(); advanceUntilIdle()
        assertEquals(2, calls[0]) // no request once the start is known
    }

    @Test fun failedOlderPageKeepsMessagesShowsErrorAndRetriesSamePage() = runTest(dispatcher) {
        val all = (1L..120L).toMutableList()
        val fail = booleanArrayOf(true)
        val model = vm(serverFor(all, fail = fail)); advanceUntilIdle()
        val before = ids(model.messages.value)

        model.loadOlder(); advanceUntilIdle()
        assertEquals(before, ids(model.messages.value))
        assertNotNull(model.error.value)
        assertTrue(model.hasOlder.value)
        assertFalse(model.loadingOlder.value)

        fail[0] = false
        model.loadOlder(); advanceUntilIdle()
        assertEquals((21L..120L).toList(), ids(model.messages.value))
    }

    @Test fun afterAFailureScrollingDoesNotRetryOnItsOwnButATapDoes() = runTest(dispatcher) {
        val all = (1L..120L).toMutableList()
        val fail = booleanArrayOf(true)
        val calls = IntArray(1)
        val model = vm(serverFor(all, olderCalls = calls, fail = fail)); advanceUntilIdle()

        model.loadOlder(auto = true); advanceUntilIdle()
        assertTrue(model.olderFailed.value)
        repeat(3) { model.loadOlder(auto = true); advanceUntilIdle() } // offline: no request loop
        assertEquals(1, calls[0])

        fail[0] = false
        model.loadOlder(); advanceUntilIdle() // the user taps "다시 시도"
        assertEquals(2, calls[0])
        assertFalse(model.olderFailed.value)
        assertEquals((21L..120L).toList(), ids(model.messages.value))
    }

    @Test fun roomOpensWhenTheRepositoryAnswersWithoutSuspending() {
        // Main.immediate처럼 init 안에서 바로 받기가 끝나도 아직 만들어지지 않은 상태에 쓰지 않는다.
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val chat = object : ChatRepository by PendingChatRepository() {
            override suspend fun messages(conversationId: String, after: Long?, before: Long?, size: Int?) = (1L..50L).map(::message)
        }
        val model = vm(chat)
        assertEquals((1L..50L).toList(), ids(model.messages.value))
        assertTrue(model.hasOlder.value)
    }

    @Test fun emptyRoomStillReceivesTheFirstIncomingMessage() = runTest(dispatcher) {
        val all = mutableListOf<Long>()
        val model = vm(serverFor(all)); advanceUntilIdle()
        assertEquals(emptyList<Long>(), ids(model.messages.value))

        all.add(1L) // the counterpart writes first
        model.pollNewMessages()
        assertEquals(listOf(1L), ids(model.messages.value))
    }

    @Test fun olderPagingStopsWhenTheServerKeepsReturningKnownMessages() = runTest(dispatcher) {
        val calls = IntArray(1)
        // 'before'를 무시하고 항상 최근 50건을 주는 서버.
        val chat = object : ChatRepository by PendingChatRepository() {
            override suspend fun conversation(id: String) = conversation()
            override suspend fun messages(conversationId: String, after: Long?, before: Long?, size: Int?): List<ChatMessage> {
                if (before != null) calls[0]++
                return if (after != null) emptyList() else (51L..100L).map(::message)
            }
            override suspend fun markRead(conversationId: String, lastMessageId: Long) = Unit
        }
        val model = vm(chat); advanceUntilIdle()
        assertTrue(model.hasOlder.value)
        model.loadOlder(); advanceUntilIdle()
        assertFalse(model.hasOlder.value)
        model.loadOlder(); advanceUntilIdle()
        assertEquals(1, calls[0])
        assertEquals((51L..100L).toList(), ids(model.messages.value))
    }

    @Test fun firstLoadAsksForAFullPageExplicitly() = runTest(dispatcher) {
        var firstSize: Int? = -1
        val chat = object : ChatRepository by PendingChatRepository() {
            override suspend fun conversation(id: String) = conversation()
            override suspend fun messages(conversationId: String, after: Long?, before: Long?, size: Int?): List<ChatMessage> {
                if (after == null && before == null) firstSize = size
                return emptyList()
            }
        }
        vm(chat); advanceUntilIdle()
        assertEquals(CHAT_PAGE, firstSize)
    }

    @Test fun pollDuringOlderRequestNeitherLosesOlderPageNorDuplicates() = runTest(dispatcher) {
        val all = (1L..120L).toMutableList()
        val gate = CompletableDeferred<Unit>()
        val calls = IntArray(1)
        val model = vm(serverFor(all, gate = gate, olderCalls = calls)); advanceUntilIdle()

        model.loadOlder(); runCurrent()
        model.loadOlder(); runCurrent() // a second tap while the first is in flight does nothing
        assertTrue(model.loadingOlder.value)

        all.add(121L)
        model.pollNewMessages() // a new message arrives while the older page is still in flight
        gate.complete(Unit); advanceUntilIdle()

        assertEquals((21L..121L).toList(), ids(model.messages.value))
        assertEquals(1, calls[0])
        assertFalse(model.loadingOlder.value)
    }

    @Test fun reloadMessagesClearsOlderFailureFlagSoAutoLoadResumes() = runTest(dispatcher) {
        val all = (1L..120L).toMutableList()
        val fail = booleanArrayOf(true)
        val calls = IntArray(1)
        val model = vm(serverFor(all, olderCalls = calls, fail = fail)); advanceUntilIdle()

        model.loadOlder(auto = true); advanceUntilIdle()
        assertTrue(model.olderFailed.value)
        assertEquals(1, calls[0])

        fail[0] = false
        model.loadMessages(); advanceUntilIdle()
        assertFalse(model.olderFailed.value)

        model.loadOlder(auto = true); advanceUntilIdle()
        assertEquals(2, calls[0])
        assertEquals((21L..120L).toList(), ids(model.messages.value))
    }
}

package com.dasisiheung.android.feature.explore

import androidx.lifecycle.SavedStateHandle
import com.dasisiheung.android.core.data.LoadState
import com.dasisiheung.android.core.data.explore.ChatMessage
import com.dasisiheung.android.core.data.explore.ChatRoom
import com.dasisiheung.android.core.data.explore.ChatRoomRepository
import com.dasisiheung.android.core.data.explore.FakeApplicationRepository
import com.dasisiheung.android.core.data.explore.FakeChatRoomRepository
import com.dasisiheung.android.core.data.explore.InboxItem
import com.dasisiheung.android.core.data.explore.InboxKind
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class ChatRoomViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private fun message(id: Long, mine: Boolean = false) =
        ChatMessage(id = id.toString(), mine = mine, text = "msg-$id", time = "10:00", date = "2026.12.01")

    private fun chatRoom(messages: List<ChatMessage>, readWatermark: Long? = null) = ChatRoom(
        id = "150",
        title = "제공자",
        date = "2026.12.01",
        applicationId = null,
        agreement = null,
        messages = messages,
        counterpartLastReadMessageId = readWatermark,
    )

    private fun vm(rooms: ChatRoomRepository) = ChatRoomViewModel(
        SavedStateHandle(mapOf(ExploreRoutes.ARG_ID to "150")),
        rooms,
        FakeApplicationRepository(),
    )

    @Test
    fun `비활성 상태 로드 및 폴링과 본인 메시지뿐인 방에서는 markRead를 호출하지 않는다`() = runTest(dispatcher) {
        val marked = mutableListOf<Long>()
        val rooms = object : ChatRoomRepository by FakeChatRoomRepository() {
            override suspend fun room(id: String) = chatRoom(listOf(message(1, mine = true), message(2, mine = true)))
            override suspend fun newMessages(roomId: String, afterMessageId: String?) = listOf(message(3, mine = true))
            override suspend fun markRead(roomId: String, lastMessageId: Long) { marked += lastMessageId }
        }
        val model = vm(rooms)
        advanceUntilIdle()

        // 화면 가시성 보고 전·본인 메시지 ID 전달·폴링 모두 markRead를 호출하지 않는다.
        assertTrue(marked.isEmpty())
        model.visibleMessagesChanged(2L)
        model.pollNewMessages()
        model.visibleMessagesChanged(3L)
        assertTrue(marked.isEmpty())
    }

    @Test
    fun `RESUMED에서 화면에 보이는 상대 메시지만 markRead하고 백그라운드 폴링은 읽음 처리하지 않는다`() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val marked = mutableListOf<Long>()
        val rooms = object : ChatRoomRepository by FakeChatRoomRepository() {
            override suspend fun room(id: String): ChatRoom {
                gate.await()
                return chatRoom(listOf(message(10, mine = false), message(11, mine = false)))
            }
            override suspend fun newMessages(roomId: String, afterMessageId: String?) = listOf(message(12, mine = false))
            override suspend fun markRead(roomId: String, lastMessageId: Long) { marked += lastMessageId }
        }
        val model = vm(rooms)
        runCurrent()

        // 초기 로드가 끝나기 전 비활성 상태면 읽음 처리하지 않는다.
        model.visibleMessagesChanged(null)
        gate.complete(Unit)
        advanceUntilIdle()
        assertTrue(marked.isEmpty())

        // 화면에 보인 상대 메시지 10까지만 읽음 처리한다.
        model.visibleMessagesChanged(10L)
        assertEquals(listOf(10L), marked)

        // 백그라운드로 내려간 뒤 폴링으로 12를 받아도 화면에 보이지 않으므로 읽음 처리하지 않는다.
        model.visibleMessagesChanged(null)
        model.pollNewMessages()
        assertEquals(listOf(10L), marked)
        assertEquals(listOf("10", "11", "12"), (model.room.value as LoadState.Loaded).data.messages.map { it.id })

        // 다시 RESUMED가 되어 12가 보이면 12까지 읽음 처리한다.
        model.visibleMessagesChanged(12L)
        assertEquals(listOf(10L, 12L), marked)
    }

    @Test
    fun `실패한 markRead는 다음 RESUMED 폴링에서 재시도하고 성공하면 중복 호출하지 않는다`() = runTest(dispatcher) {
        val marked = mutableListOf<Long>()
        val rooms = object : ChatRoomRepository by FakeChatRoomRepository() {
            override suspend fun room(id: String) = chatRoom(listOf(message(20, mine = false), message(21, mine = true)))
            override suspend fun newMessages(roomId: String, afterMessageId: String?) = emptyList<ChatMessage>()
            override suspend fun counterpartLastRead(roomId: String) = 21L
            override suspend fun markRead(roomId: String, lastMessageId: Long) {
                marked += lastMessageId
                if (marked.size == 1) throw IOException("offline")
            }
        }
        val model = vm(rooms)
        advanceUntilIdle()

        model.visibleMessagesChanged(21L) // 본인 메시지는 무시한다
        assertTrue(marked.isEmpty())

        model.visibleMessagesChanged(20L) // 첫 시도는 실패
        model.pollNewMessages()           // 다음 폴링에서 재시도 성공
        model.pollNewMessages()           // 이미 승인된 워터마크는 중복 호출하지 않는다
        assertEquals(listOf(20L, 20L), marked)
        assertEquals(21L, (model.room.value as LoadState.Loaded).data.counterpartLastReadMessageId)
    }

    @Test
    fun `화면을 벗어나면 진행 중인 markRead가 취소되고 백그라운드 재시도를 남기지 않는다`() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        var calls = 0
        val rooms = object : ChatRoomRepository by FakeChatRoomRepository() {
            override suspend fun room(id: String) = chatRoom(listOf(message(30, mine = false)))
            override suspend fun newMessages(roomId: String, afterMessageId: String?) = emptyList<ChatMessage>()
            override suspend fun markRead(roomId: String, lastMessageId: Long) {
                calls++
                gate.await()
            }
        }
        val model = vm(rooms)
        advanceUntilIdle()

        val read = launch { model.visibleMessagesChanged(30L) }
        runCurrent()
        read.cancelAndJoin()
        model.visibleMessagesChanged(null)
        model.pollNewMessages()
        assertEquals(1, calls)

        gate.complete(Unit)
        model.visibleMessagesChanged(30L)
        assertEquals(2, calls)
    }

    @Test
    fun `ProposalSheet 안내 문구는 창작자 화면 관점으로 제공자 동의를 안내한다`() {
        assertTrue(PROPOSAL_SHEET_GUIDE.contains("제공자가"))
        assertFalse(PROPOSAL_SHEET_GUIDE.contains("창작자가"))
    }

    @Test
    fun `알림함 라우팅은 CHAT_MESSAGE targetId가 비어 있으면 이동하지 않는다`() {
        val validChat = InboxItem("n1", InboxKind.MESSAGE, "새 메시지", "안녕", "방금", unread = true, targetId = "77")
        val missingChat = InboxItem("n2", InboxKind.MESSAGE, "새 메시지", "안녕", "방금", unread = true, targetId = "")
        val blankChat = InboxItem("n3", InboxKind.MESSAGE, "새 메시지", "안녕", "방금", unread = true, targetId = "   ")
        val priceChanged = InboxItem("n4", InboxKind.PRICE_CHANGED, "가격 변경", "변경", "방금", unread = true, targetId = "5")
        val confirmed = InboxItem("n5", InboxKind.CONFIRMED, "예약 확정", "확정", "방금", unread = true, targetId = "9")
        val missingConfirmed = InboxItem("n6", InboxKind.CONFIRMED, "예약 확정", "확정", "방금", unread = true, targetId = "")

        assertEquals(InboxDestination.Chat("77"), inboxDestinationOf(validChat))
        assertNull(inboxDestinationOf(missingChat))
        assertNull(inboxDestinationOf(blankChat))
        assertEquals(InboxDestination.Space("5"), inboxDestinationOf(priceChanged))
        assertEquals(InboxDestination.Application("9"), inboxDestinationOf(confirmed))
        assertNull(inboxDestinationOf(missingConfirmed))
    }
}

package com.dasisiheung.android.feature.explore

import com.dasisiheung.android.core.data.LoadState
import com.dasisiheung.android.core.data.explore.InboxItem
import com.dasisiheung.android.core.data.explore.InboxKind
import com.dasisiheung.android.core.data.explore.InboxRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class InboxReadFailureTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    /** 목록은 주지만 읽음 처리는 항상 실패하는 알림함. */
    private class ReadFailingInbox : InboxRepository {
        private val list = listOf(
            InboxItem("n1", InboxKind.MESSAGE, "새 메시지", "안녕하세요", "방금", unread = true, targetId = "c1"),
            InboxItem("n2", InboxKind.CONFIRMED, "예약 확정", "확정됐어요", "어제", unread = true, targetId = "a1"),
        )
        override suspend fun items(): List<InboxItem> = list
        override suspend fun markRead(id: String) = error("offline")
        override suspend fun markAllRead() = error("offline")
    }

    private fun loaded(vm: InboxViewModel): List<InboxItem> = (vm.items.value as LoadState.Loaded).data

    @Test
    fun aFailedMarkReadPutsTheItemBackToUnreadAndSaysSo() = runTest(dispatcher) {
        val vm = InboxViewModel(ReadFailingInbox())
        advanceUntilIdle()
        vm.markRead(loaded(vm).first { it.id == "n1" })
        advanceUntilIdle()

        // 읽음으로 남지 않고 원래(안 읽음) 상태로 돌아간다.
        assertTrue(loaded(vm).first { it.id == "n1" }.unread)
        assertEquals("알림을 읽음으로 바꾸지 못했어요. 다시 시도해 주세요.", vm.notice.value)

        vm.noticeShown()
        assertNull(vm.notice.value)
    }

    @Test
    fun aFailedMarkAllReadRestoresTheListAsItWasBeforeTheTap() = runTest(dispatcher) {
        val vm = InboxViewModel(ReadFailingInbox())
        advanceUntilIdle()
        val before = loaded(vm)
        vm.markAllRead()
        advanceUntilIdle()

        assertEquals(before, loaded(vm))
        assertTrue(loaded(vm).all { it.unread })
        assertFalse(vm.notice.value.isNullOrBlank())
    }

    @Test
    fun aFailedMarkAllReadKeepsAnItemTheServerConfirmedReadInTheMeantime() = runTest(dispatcher) {
        val allGate = kotlinx.coroutines.CompletableDeferred<Unit>()
        val inbox = object : InboxRepository {
            override suspend fun items() = listOf(
                InboxItem("n1", InboxKind.MESSAGE, "새 메시지", "안녕하세요", "방금", unread = true, targetId = "c1"),
                InboxItem("n2", InboxKind.CONFIRMED, "예약 확정", "확정됐어요", "어제", unread = true, targetId = "a1"),
            )
            override suspend fun markRead(id: String) = Unit // succeeds
            override suspend fun markAllRead() { allGate.await(); error("offline") }
        }
        val vm = InboxViewModel(inbox)
        advanceUntilIdle()
        val n1 = loaded(vm).first { it.id == "n1" }
        vm.markRead(n1) // confirmed read by the server first
        advanceUntilIdle()
        vm.markAllRead()
        allGate.complete(Unit)
        advanceUntilIdle()

        // n1은 서버가 이미 읽음으로 받았으니 그대로 읽음, n2만 안 읽음으로 돌아간다.
        assertFalse(loaded(vm).first { it.id == "n1" }.unread)
        assertTrue(loaded(vm).first { it.id == "n2" }.unread)
    }

    @Test
    fun aLateMarkReadFailureDoesNotUndoAnItemAlreadyConfirmedByMarkAllRead() = runTest(dispatcher) {
        val singleGate = kotlinx.coroutines.CompletableDeferred<Unit>()
        val inbox = object : InboxRepository {
            override suspend fun items() = listOf(
                InboxItem("n1", InboxKind.MESSAGE, "새 메시지", "안녕하세요", "방금", unread = true, targetId = "c1"),
                InboxItem("n2", InboxKind.CONFIRMED, "예약 확정", "확정됐어요", "어제", unread = true, targetId = "a1"),
            )
            override suspend fun markRead(id: String) { singleGate.await(); error("timeout") }
            override suspend fun markAllRead() = Unit // succeeds
        }
        val vm = InboxViewModel(inbox)
        advanceUntilIdle()
        val n1 = loaded(vm).first { it.id == "n1" }
        vm.markRead(n1) // in-flight, n1 is already optimistically unread=false
        vm.markAllRead() // succeeds on server while markRead(n1) is still in flight
        singleGate.complete(Unit)
        advanceUntilIdle()

        // 모두 읽음이 서버에 반영됐으므로 뒤늦게 실패한 개별 읽기가 n1을 안 읽음으로 되돌리지 않는다.
        assertFalse(loaded(vm).first { it.id == "n1" }.unread)
        assertFalse(loaded(vm).first { it.id == "n2" }.unread)
    }
}

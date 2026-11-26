package com.dasisiheung.android.feature.explore

import androidx.lifecycle.SavedStateHandle
import com.dasisiheung.android.core.data.LoadState
import com.dasisiheung.android.core.data.explore.ApplicationRepository
import com.dasisiheung.android.core.data.explore.ApplicationStatus
import com.dasisiheung.android.core.data.explore.CancelResult
import com.dasisiheung.android.core.data.explore.ChatRoom
import com.dasisiheung.android.core.data.explore.ChatRoomRepository
import com.dasisiheung.android.core.data.explore.FakeApplicationRepository
import com.dasisiheung.android.core.data.explore.FakeApplications
import com.dasisiheung.android.core.data.explore.FakeChatRoomRepository
import com.dasisiheung.android.core.data.explore.FakeInboxRepository
import com.dasisiheung.android.core.data.explore.NegotiationStatus
import com.dasisiheung.android.core.data.remote.ApiException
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
import java.io.IOException
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class ApplicationStatusAndChatTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private fun statusVm(id: String, repo: FakeApplicationRepository) =
        ApplicationStatusViewModel(SavedStateHandle(mapOf(ExploreRoutes.ARG_ID to id)), repo)

    @Test fun `신청 취소는 확인 뒤 취소되고 결과 화면으로 간다`() = runTest(dispatcher) {
        val repo = FakeApplicationRepository()
        val vm = statusVm("a1", repo)
        advanceUntilIdle()
        vm.showDialog(StatusDialog.CancelApplication)
        var done = false
        vm.cancelApplication { done = true }
        advanceUntilIdle()
        assertTrue(done)
        assertNull(vm.dialog.value)
        assertEquals(ApplicationStatus.CANCELED, repo.application("a1")?.status)
    }

    @Test fun `이용 3일 전이 지나면 예약 취소 대신 협의 안내`() = runTest(dispatcher) {
        // a2 이용일 2026.10.25 → 하루 전에 취소하려는 상황.
        val repo = FakeApplicationRepository(today = { LocalDate.of(2026, 10, 24) })
        val vm = statusVm("a2", repo)
        advanceUntilIdle()
        var done = false
        vm.cancelReservation { done = true }
        advanceUntilIdle()
        assertFalse(done)
        assertEquals(StatusDialog.NeedsNegotiation, vm.dialog.value)
    }

    @Test fun `이용 3일 전까지는 예약을 바로 취소한다`() = runTest(dispatcher) {
        val repo = FakeApplicationRepository(today = { LocalDate.of(2026, 10, 1) })
        val vm = statusVm("a2", repo)
        advanceUntilIdle()
        var done = false
        vm.cancelReservation { done = true }
        advanceUntilIdle()
        assertTrue(done)
        assertEquals(ApplicationStatus.CANCELED, repo.application("a2")?.status)
    }

    @Test fun `제안 수락은 합의 상태로 바뀌고 안내 문구를 남긴다`() = runTest(dispatcher) {
        val repo = FakeApplicationRepository()
        val vm = statusVm("a1", repo)
        advanceUntilIdle()
        vm.acceptOffer()
        advanceUntilIdle()
        assertEquals(NegotiationStatus.AGREED, repo.application("a1")?.negotiation)
        assertEquals(NegotiationStatus.AGREED, (vm.app.value as LoadState.Loaded).data.negotiation)
        assertTrue(vm.message.value!!.contains("수락"))
        assertFalse(vm.busy.value)
    }

    @Test fun `다시 제안하면 제공자 답변 대기가 된다`() = runTest(dispatcher) {
        val repo = FakeApplicationRepository()
        val vm = statusVm("a1", repo)
        advanceUntilIdle()
        vm.counterOffer(70_000, "조금만 낮춰 주세요")
        advanceUntilIdle()
        val app = (vm.app.value as LoadState.Loaded).data
        assertEquals(NegotiationStatus.WAITING_PROVIDER, app.negotiation)
        assertEquals(70_000, app.proposedPrice)
    }

    @Test fun `자동 마감 겹친 기간은 남은 날짜를 뺀 날`() {
        assertEquals("11.02 ~ 11.03", overlapRange(FakeApplications[4]))
    }

    @Test fun `합의 결과 문구`() {
        assertEquals("85,000원 · 빔 프로젝터 포함 조건", agreementSummary(85_000, "빔 프로젝터 포함"))
        assertEquals("85,000원", agreementSummary(85_000, ""))
    }

    @Test fun `대화방은 신청을 불러오고 합의안을 신청서에 반영한다`() = runTest(dispatcher) {
        val apps = FakeApplicationRepository()
        val vm = ChatRoomViewModel(SavedStateHandle(mapOf(ExploreRoutes.ARG_ID to "c1")), FakeChatRoomRepository(), apps)
        advanceUntilIdle()
        assertTrue(vm.room.value is LoadState.Loaded)
        assertEquals("a1", vm.application.value?.id)
        var applied: String? = null
        vm.acceptAgreement { id, _ -> applied = id }
        advanceUntilIdle()
        assertEquals("a1", applied)
        assertEquals(85_000, apps.application("a1")?.proposedPrice)
    }

    @Test fun `대화방 다시 시도는 같은 대화의 로딩 실패를 복구한다`() = runTest(dispatcher) {
        val fake = FakeChatRoomRepository()
        val requests = mutableListOf<String>()
        val rooms = object : ChatRoomRepository by fake {
            override suspend fun room(id: String): ChatRoom {
                requests += id
                if (requests.size == 1) throw IOException("offline")
                return fake.room(id)
            }
        }
        val vm = ChatRoomViewModel(SavedStateHandle(mapOf(ExploreRoutes.ARG_ID to "c1")), rooms, FakeApplicationRepository())
        advanceUntilIdle()
        assertEquals(LoadState.Failed, vm.room.value)

        vm.retry()
        vm.retry()
        advanceUntilIdle()

        assertEquals(listOf("c1", "c1"), requests)
        assertTrue(vm.room.value is LoadState.Loaded)
    }

    @Test fun `보내기는 입력을 비우고 메시지를 붙인다 차단 뒤에는 못 보낸다`() = runTest(dispatcher) {
        val vm = ChatRoomViewModel(SavedStateHandle(mapOf(ExploreRoutes.ARG_ID to "c1")), FakeChatRoomRepository(), FakeApplicationRepository())
        advanceUntilIdle()
        val before = (vm.room.value as LoadState.Loaded).data.messages.size
        vm.onInput("  좋아요  ")
        vm.send()
        advanceUntilIdle()
        assertEquals("", vm.input.value)
        val after = (vm.room.value as LoadState.Loaded).data.messages
        assertEquals(before + 1, after.size)
        assertEquals("좋아요", after.last().text)

        vm.block {}
        advanceUntilIdle()
        vm.onInput("또 보내기")
        vm.send()
        advanceUntilIdle()
        assertEquals(before + 1, (vm.room.value as LoadState.Loaded).data.messages.size)
    }

    @Test fun `가격 제안 거절은 신청을 유지하고 재제안 가능 상태가 된다`() = runTest(dispatcher) {
        val repo = FakeApplicationRepository()
        val vm = statusVm("a1", repo)
        advanceUntilIdle()
        vm.rejectOffer("예산 범위와 달라요")
        advanceUntilIdle()
        val app = (vm.app.value as LoadState.Loaded).data
        assertEquals(ApplicationStatus.REVIEWING, app.status)
        assertEquals(NegotiationStatus.OFFER_REJECTED, app.negotiation)
        assertTrue(app.canCounterOffer)
        assertFalse(app.awaitingMyAnswer)
        assertTrue(vm.message.value!!.contains("거절"))
    }

    @Test fun `알림함 읽음과 모두 읽음은 서버 상태와 화면을 함께 갱신한다`() = runTest(dispatcher) {
        val repo = FakeInboxRepository()
        val vm = InboxViewModel(repo)
        advanceUntilIdle()
        val loaded = (vm.items.value as LoadState.Loaded).data
        val firstUnread = loaded.first { it.unread }
        vm.markRead(firstUnread)
        advanceUntilIdle()
        val afterOne = (vm.items.value as LoadState.Loaded).data
        assertFalse(afterOne.first { it.id == firstUnread.id }.unread)
        assertFalse(repo.items().first { it.id == firstUnread.id }.unread)

        vm.markAllRead()
        advanceUntilIdle()
        val afterAll = (vm.items.value as LoadState.Loaded).data
        assertTrue(afterAll.none { it.unread })
        assertEquals(0, repo.unreadCount())
    }

    @Test fun `신청 취소 실패 시 완료 콜백을 부르지 않고 오류 메시지를 띄운다`() = runTest(dispatcher) {
        val base = FakeApplicationRepository()
        var error: Throwable = ApiException(409, "CANNOT_CANCEL", "이미 처리된 신청은 취소할 수 없어요.")
        val repo = object : ApplicationRepository by base {
            override suspend fun cancelApplication(id: String) = throw error
        }
        val vm = ApplicationStatusViewModel(SavedStateHandle(mapOf(ExploreRoutes.ARG_ID to "a1")), repo)
        advanceUntilIdle()
        vm.showDialog(StatusDialog.CancelApplication)
        var done = false
        vm.cancelApplication { done = true }
        advanceUntilIdle()
        assertFalse(done)
        assertFalse(vm.busy.value)
        assertNull(vm.dialog.value)
        assertTrue(vm.messageIsError.value)
        assertEquals("이미 처리된 신청은 취소할 수 없어요.", vm.message.value)
        vm.consumeMessage()

        error = IOException("offline")
        vm.cancelApplication { done = true }
        advanceUntilIdle()
        assertFalse(done)
        assertFalse(vm.busy.value)
        assertTrue(vm.messageIsError.value)
        assertTrue(vm.message.value!!.contains("취소"))
    }

    @Test fun `예약 취소 실패 시 완료 콜백을 부르지 않고 오류 메시지를 띄운다`() = runTest(dispatcher) {
        val base = FakeApplicationRepository(today = { LocalDate.of(2026, 10, 1) })
        var error: Throwable = ApiException(500, "SERVER_ERROR", "예약 취소 요청이 실패했어요.")
        val repo = object : ApplicationRepository by base {
            override suspend fun cancelReservation(id: String): CancelResult = throw error
        }
        val vm = ApplicationStatusViewModel(SavedStateHandle(mapOf(ExploreRoutes.ARG_ID to "a2")), repo)
        advanceUntilIdle()
        vm.showDialog(StatusDialog.CancelReservation)
        var done = false
        vm.cancelReservation { done = true }
        advanceUntilIdle()
        assertFalse(done)
        assertFalse(vm.busy.value)
        assertNull(vm.dialog.value)
        assertTrue(vm.messageIsError.value)
        assertEquals("예약 취소 요청이 실패했어요.", vm.message.value)
        vm.consumeMessage()

        error = IOException("offline")
        vm.cancelReservation { done = true }
        advanceUntilIdle()
        assertFalse(done)
        assertFalse(vm.busy.value)
        assertNull(vm.dialog.value)
        assertTrue(vm.messageIsError.value)
        assertTrue(vm.message.value!!.contains("취소"))
    }
}

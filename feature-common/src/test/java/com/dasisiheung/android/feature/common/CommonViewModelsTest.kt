package com.dasisiheung.android.feature.common

import com.dasisiheung.android.core.data.LoadState
import com.dasisiheung.android.core.data.SKELETON_DELAY_MS
import com.dasisiheung.android.core.data.loadInto
import androidx.lifecycle.SavedStateHandle
import com.dasisiheung.android.core.data.common.AccountRole
import com.dasisiheung.android.core.data.common.ChatRepository
import com.dasisiheung.android.core.data.common.Conversation
import com.dasisiheung.android.core.data.common.FakeAccountRepository
import com.dasisiheung.android.core.data.common.FakePhotoRecordRepository
import com.dasisiheung.android.core.data.common.FakeSupportRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CommonViewModelsTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun `빠른 응답은 스켈레톤 없이 바로 그린다`() = runTest(dispatcher) {
        val target = MutableStateFlow<LoadState<Int>>(LoadState.Pending)
        backgroundScope.loadInto(target) { kotlinx.coroutines.delay(100); 1 }
        advanceTimeBy(150)
        assertEquals(LoadState.Loaded(1), target.value)
    }

    @Test fun `300ms가 넘으면 스켈레톤을 보인다`() = runTest(dispatcher) {
        val target = MutableStateFlow<LoadState<Int>>(LoadState.Pending)
        loadInto(target) { kotlinx.coroutines.delay(1000); 1 }
        advanceTimeBy(SKELETON_DELAY_MS + 1)
        assertEquals(LoadState.Skeleton, target.value)
        advanceUntilIdle()
        assertEquals(LoadState.Loaded(1), target.value)
    }

    @Test fun `실패하면 Failed`() = runTest(dispatcher) {
        val target = MutableStateFlow<LoadState<Int>>(LoadState.Pending)
        loadInto(target) { error("network") }
        advanceUntilIdle()
        assertEquals(LoadState.Failed, target.value)
    }

    @Test fun `안읽음 배지는 99 초과 시 99+`() {
        assertEquals("99", unreadLabel(99))
        assertEquals("99+", unreadLabel(100))
    }

    /** 서버가 돌려주는 대화 목록을 테스트에서 바꿀 수 있는 가짜 저장소. */
    private class MutableChats(var list: List<Conversation>) : ChatRepository {
        override suspend fun conversations() = list
    }

    private fun conv(id: String, last: String, unread: Int) =
        Conversation(id, "제공자", last, "10:00", unread, AccountRole.PROVIDER, "공간", "", 0L to 0L)

    @Test fun `채팅 목록은 새로고침하면 마지막 메시지와 안읽음 숫자가 바뀐다`() = runTest(dispatcher) {
        val chats = MutableChats(listOf(conv("1", "예전 메시지", 2)))
        val vm = ChatListViewModel(chats)
        advanceUntilIdle()
        assertEquals(LoadState.Loaded(listOf(conv("1", "예전 메시지", 2))), vm.state.value)

        chats.list = listOf(conv("1", "방금 보낸 메시지", 0))
        vm.refresh()
        advanceUntilIdle()
        assertEquals(LoadState.Loaded(listOf(conv("1", "방금 보낸 메시지", 0))), vm.state.value)
    }

    @Test fun `새로고침이 실패해도 지금 목록은 그대로 둔다`() = runTest(dispatcher) {
        val chats = MutableChats(listOf(conv("1", "메시지", 1)))
        val vm = ChatListViewModel(object : ChatRepository {
            var calls = 0
            override suspend fun conversations(): List<Conversation> = if (calls++ == 0) chats.list else error("network")
        })
        advanceUntilIdle()
        vm.refresh()
        advanceUntilIdle()
        assertEquals(LoadState.Loaded(listOf(conv("1", "메시지", 1))), vm.state.value)
    }

    @Test fun `대화방을 열면 그 대화의 안읽음 표시가 바로 사라진다`() = runTest(dispatcher) {
        val vm = ChatListViewModel(MutableChats(listOf(conv("1", "a", 3), conv("2", "b", 5))))
        advanceUntilIdle()
        vm.markRead("1")
        val list = (vm.state.value as LoadState.Loaded).data
        assertEquals(listOf(0, 5), list.map { it.unread })
    }

    @Test fun `채팅 검색은 상대 이름 공간 이름 메시지에서 찾고 대소문자를 가리지 않는다`() {
        val list = listOf(
            Conversation("1", "홍길동", "프로젝터 가능해요", "10:00", 0, AccountRole.PROVIDER, "배곧 카페 2층", "", 0L to 0L),
            Conversation("2", "김제공", "안녕하세요", "09:00", 1, AccountRole.PROVIDER, "정왕역 Studio", "", 0L to 0L),
        )
        assertEquals(listOf("1"), list.matching("길동").map { it.id })      // 상대 이름
        assertEquals(listOf("1"), list.matching("카페").map { it.id })      // 공간 이름
        assertEquals(listOf("1"), list.matching("프로젝터").map { it.id })  // 마지막 메시지
        assertEquals(listOf("2"), list.matching("studio").map { it.id })   // 대소문자 무시
        assertEquals(2, list.matching("  ").size)                          // 빈 검색어는 전체
        assertTrue(list.matching("없는말").isEmpty())
    }

    @Test fun `내 신고 상세는 누른 신고 한 건을 찾아 보여 준다`() = runTest(dispatcher) {
        val support = FakeSupportRepository()
        val vm = MyReportDetailViewModel(SavedStateHandle(mapOf(CommonRoutes.ARG_ID to "r2")), support)
        advanceUntilIdle()
        assertEquals("r2", ((vm.state.value as LoadState.Loaded).data)?.id)

        val missing = MyReportDetailViewModel(SavedStateHandle(mapOf(CommonRoutes.ARG_ID to "없는번호")), support)
        advanceUntilIdle()
        assertEquals(null, (missing.state.value as LoadState.Loaded).data) // 없으면 null → '찾을 수 없어요'
    }

    @Test fun `채팅 필터는 상대 유형으로 거른다`() {
        fun conv(id: String, role: AccountRole) = Conversation(id, "", "", "", 0, role, "", "", 0L to 0L)
        val list = listOf(conv("a", AccountRole.PROVIDER), conv("b", AccountRole.CREATOR))
        assertEquals(listOf("a"), list.filteredBy(ChatFilter.PROVIDER).map { it.id })
        assertEquals(listOf("b"), list.filteredBy(ChatFilter.CREATOR).map { it.id })
        assertEquals(2, list.filteredBy(ChatFilter.ALL).size)
    }

    @Test fun `신고는 내용이 있어야 제출할 수 있고 실패 뒤에도 내용이 남는다`() = runTest(dispatcher) {
        val vm = ReportViewModel(FakeSupportRepository(), SavedStateHandle(mapOf("kind" to "space", "id" to "1024", "title" to "공간")))
        assertFalse(vm.state.value.canSubmit)
        vm.onDetail("비품이 달라요")
        assertTrue(vm.state.value.canSubmit)
        vm.submit()
        advanceUntilIdle()
        assertEquals(ReportPhase.Done, vm.state.value.phase)
        vm.backToEditing()
        assertEquals("비품이 달라요", vm.state.value.detail)
    }

    @Test fun `신고 내용은 1000자에서 자른다`() {
        val vm = ReportViewModel(FakeSupportRepository(), SavedStateHandle())
        vm.onDetail("가".repeat(1200))
        assertEquals(REPORT_DETAIL_MAX, vm.state.value.detail.length)
    }

    @Test fun `아이디와 같은 비밀번호는 서버 오류 문구를 보여 준다`() = runTest(dispatcher) {
        val vm = AccountViewModel(FakeAccountRepository())
        vm.changePassword("old", "creator_siheung")
        advanceUntilIdle()
        assertEquals("아이디와 다른 비밀번호를 써 주세요", vm.passwordError.value)
        vm.changePassword("old", "newPass1!")
        advanceUntilIdle()
        assertEquals(AccountUiEvent.PasswordChanged, vm.event.value)
    }

    @Test fun `확정 예약이 없으면 탈퇴 접수`() = runTest(dispatcher) {
        val vm = AccountViewModel(FakeAccountRepository())
        vm.withdraw("password1!")
        advanceUntilIdle()
        assertEquals(AccountUiEvent.Withdrawn, vm.event.value)
    }

    @Test fun `휴대폰 번호는 숫자만 받고 인증번호 6자리가 있어야 바꿀 수 있다`() = runTest(dispatcher) {
        val vm = PhoneChangeViewModel(FakeAccountRepository())
        vm.onPhone("010-1234-5678")
        assertEquals("01012345678", vm.state.value.phone)
        vm.onCode("12345")
        assertFalse(vm.state.value.canSubmit)
        var resent: Boolean? = null
        vm.requestCode { resent = it }
        advanceUntilIdle()
        assertEquals(false, resent)
        vm.onCode("123456")
        assertTrue(vm.state.value.canSubmit)
    }

    @Test fun `사진은 탭별로 10장까지`() {
        val vm = PhotoRecordViewModel(FakePhotoRecordRepository(), SavedStateHandle())
        vm.add((1..12).map { "u$it" })
        assertEquals(PHOTO_MAX, vm.state.value.before.size)
        vm.selectTab(1)
        assertEquals(0, vm.state.value.current.size)
    }

    @Test fun `용량 표기`() {
        assertEquals("24.3MB", formatBytes((24.3 * 1024 * 1024).toLong()))
        assertEquals("512B", formatBytes(512))
    }
}

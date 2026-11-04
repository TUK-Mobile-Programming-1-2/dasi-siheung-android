package com.dasisiheung.android.feature.common

import androidx.lifecycle.SavedStateHandle
import com.dasisiheung.android.core.data.common.AccountRole
import com.dasisiheung.android.core.data.common.Conversation
import com.dasisiheung.android.core.data.common.FakeAccountRepository
import com.dasisiheung.android.core.data.common.FixtureAuthenticatedSession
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
        val vm = AccountViewModel(FakeAccountRepository(FixtureAuthenticatedSession(AccountRole.CREATOR)))
        vm.changePassword("old", "creator_siheung")
        advanceUntilIdle()
        assertEquals("아이디와 다른 비밀번호를 써 주세요", vm.passwordError.value)
        vm.changePassword("old", "newPass1!")
        advanceUntilIdle()
        assertEquals(AccountUiEvent.PasswordChanged, vm.event.value)
    }

    @Test fun `확정 예약이 없으면 탈퇴 접수`() = runTest(dispatcher) {
        val vm = AccountViewModel(FakeAccountRepository(FixtureAuthenticatedSession(AccountRole.CREATOR)))
        vm.withdraw()
        advanceUntilIdle()
        assertEquals(AccountUiEvent.Withdrawn, vm.event.value)
    }

    @Test fun `휴대폰 번호는 숫자만 받고 인증번호 6자리가 있어야 바꿀 수 있다`() = runTest(dispatcher) {
        val vm = PhoneChangeViewModel(FakeAccountRepository(FixtureAuthenticatedSession(AccountRole.CREATOR)))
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

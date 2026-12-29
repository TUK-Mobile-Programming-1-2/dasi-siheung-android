package com.dasisiheung.android.feature.common

import com.dasisiheung.android.core.data.common.AccountRepository
import com.dasisiheung.android.core.data.common.PendingAccountRepository
import com.dasisiheung.android.core.data.common.PendingAuthenticatedSession
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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

/** 휴대폰 번호 변경 ViewModel: requestCode/submit 연타 방지 및 취소·실패 복구 검증. */
@OptIn(ExperimentalCoroutinesApi::class)
class PhoneChangeViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val pendingAccount = PendingAccountRepository(PendingAuthenticatedSession())

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun `인증번호 요청 중 연타와 동시 제출을 막는다`() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        var requestCalls = 0
        var changeCalls = 0
        val account = object : AccountRepository by pendingAccount {
            override suspend fun requestPhoneCode(phone: String) {
                requestCalls++
                gate.await()
            }
            override suspend fun changePhone(phone: String, code: String) {
                changeCalls++
            }
        }
        val vm = PhoneChangeViewModel(account).apply {
            onPhone("01012345678")
            onCode("123456")
        }

        val sentEvents = mutableListOf<Boolean>()
        var doneCount = 0
        vm.requestCode { sentEvents += it }
        vm.requestCode { sentEvents += it }
        vm.submit { doneCount++ }
        runCurrent()
        vm.requestCode { sentEvents += it }
        runCurrent()

        assertTrue(vm.state.value.busy)
        assertEquals(1, requestCalls)
        assertEquals(0, changeCalls)

        gate.complete(Unit)
        advanceUntilIdle()

        assertFalse(vm.state.value.busy)
        assertTrue(vm.state.value.codeSent)
        assertEquals(listOf(false), sentEvents)
        assertEquals(0, doneCount)
    }

    @Test fun `번호 변경 제출 중 연타와 동시 인증번호 요청을 막는다`() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        var requestCalls = 0
        var changeCalls = 0
        val account = object : AccountRepository by pendingAccount {
            override suspend fun requestPhoneCode(phone: String) {
                requestCalls++
            }
            override suspend fun changePhone(phone: String, code: String) {
                changeCalls++
                gate.await()
            }
        }
        val vm = PhoneChangeViewModel(account).apply {
            onPhone("01012345678")
            onCode("123456")
        }

        var doneCount = 0
        var sentCount = 0
        vm.submit { doneCount++ }
        vm.submit { doneCount++ }
        vm.requestCode { sentCount++ }
        runCurrent()
        vm.submit { doneCount++ }
        runCurrent()

        assertTrue(vm.state.value.busy)
        assertEquals(1, changeCalls)
        assertEquals(0, requestCalls)
        assertEquals(0, doneCount)

        gate.complete(Unit)
        advanceUntilIdle()

        assertFalse(vm.state.value.busy)
        assertEquals(1, doneCount)
        assertEquals(0, sentCount)
    }

    @Test fun `제출 실패 시 오류를 표시하고 busy를 풀어 재시도할 수 있다`() = runTest(dispatcher) {
        var fail = true
        val account = object : AccountRepository by pendingAccount {
            override suspend fun changePhone(phone: String, code: String) {
                if (fail) throw IllegalStateException("인증번호가 맞지 않아요")
            }
        }
        val vm = PhoneChangeViewModel(account).apply {
            onPhone("01012345678")
            onCode("123456")
        }

        var doneCount = 0
        vm.submit { doneCount++ }
        advanceUntilIdle()

        assertEquals(0, doneCount)
        assertFalse(vm.state.value.busy)
        assertEquals("인증번호가 맞지 않아요", vm.state.value.error)

        fail = false
        vm.submit { doneCount++ }
        advanceUntilIdle()

        assertEquals(1, doneCount)
        assertFalse(vm.state.value.busy)
        assertNull(vm.state.value.error)
    }

    @Test fun `제출 취소 시 busy를 해제하고 완료 콜백을 부르지 않는다`() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val account = object : AccountRepository by pendingAccount {
            override suspend fun changePhone(phone: String, code: String) = gate.await()
        }
        val vm = PhoneChangeViewModel(account).apply {
            onPhone("01012345678")
            onCode("123456")
        }

        var doneCount = 0
        val job = vm.submit { doneCount++ }
        runCurrent()
        assertTrue(vm.state.value.busy)

        job.cancel()
        advanceUntilIdle()

        assertFalse(vm.state.value.busy)
        assertEquals(0, doneCount)
    }
}

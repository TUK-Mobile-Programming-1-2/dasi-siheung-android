package com.dasisiheung.android.feature.common

import com.dasisiheung.android.core.data.LoadState
import com.dasisiheung.android.core.data.common.MyReport
import com.dasisiheung.android.core.data.common.PendingSupportRepository
import com.dasisiheung.android.core.data.common.ReportStatus
import com.dasisiheung.android.core.data.common.SupportRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** SET-08 내 신고 내역: loads the server list, tells a real empty list from a failure, and retries on request. */
@OptIn(ExperimentalCoroutinesApi::class)
class MyReportsViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private val one = MyReport("1", "2026.11.03", "공간 · 가게", "허위 정보 · 처리를 기다리고 있어요", ReportStatus.REVIEWING)

    private fun repo(vararg outcomes: () -> List<MyReport>): Pair<SupportRepository, () -> Int> {
        var calls = 0
        val support = object : SupportRepository by PendingSupportRepository() {
            override suspend fun myReports(): List<MyReport> = outcomes[minOf(calls++, outcomes.lastIndex)]()
        }
        return support to { calls }
    }

    @Test fun showsTheListTheRepositoryReturns() = runTest(dispatcher) {
        val vm = MyReportsViewModel(repo({ listOf(one) }).first)
        advanceUntilIdle()
        assertEquals(LoadState.Loaded(listOf(one)), vm.state.value)
    }

    @Test fun aRealEmptyListIsLoadedNotFailed() = runTest(dispatcher) {
        val vm = MyReportsViewModel(repo({ emptyList() }).first)
        advanceUntilIdle()
        assertEquals(LoadState.Loaded(emptyList<MyReport>()), vm.state.value)
    }

    @Test fun aFailureIsFailedAndRetryLoadsAgain() = runTest(dispatcher) {
        val (support, calls) = repo({ throw java.io.IOException("down") }, { listOf(one) })
        val vm = MyReportsViewModel(support)
        advanceUntilIdle()
        assertEquals(LoadState.Failed, vm.state.value); assertEquals(1, calls())
        vm.reload(); advanceUntilIdle()
        assertEquals(LoadState.Loaded(listOf(one)), vm.state.value); assertEquals(2, calls())
    }

    @Test fun cancellationIsNotShownAsAFailure() = runTest(dispatcher) {
        val vm = MyReportsViewModel(repo({ throw CancellationException("left the screen") }).first)
        advanceUntilIdle()
        assertTrue(vm.state.value !is LoadState.Failed)
    }

    @Test fun anUnrecognisedStatusHasNoBadgeLabel() {
        assertEquals("", ReportStatus.UNKNOWN.label)
        assertEquals(listOf("검토 중", "처리 완료", "기각"), listOf(ReportStatus.REVIEWING, ReportStatus.DONE, ReportStatus.DISMISSED).map { it.label })
    }
}

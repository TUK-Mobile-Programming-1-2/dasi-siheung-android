package com.dasisiheung.android.feature.common

import com.dasisiheung.android.core.data.LoadState
import com.dasisiheung.android.core.data.common.Faq
import com.dasisiheung.android.core.data.common.PendingSupportRepository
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
import java.io.IOException

/** SET-06 자주 묻는 질문: loads the server FAQs, differentiates empty vs failure, and retries on request. */
@OptIn(ExperimentalCoroutinesApi::class)
class FaqViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private val one = Faq("질문 1", "답변 1", id = 1, category = "ACCOUNT")

    private fun repo(vararg outcomes: () -> List<Faq>): Pair<SupportRepository, () -> Int> {
        var calls = 0
        val support = object : SupportRepository by PendingSupportRepository() {
            override suspend fun faqs(): List<Faq> = outcomes[minOf(calls++, outcomes.lastIndex)]()
        }
        return support to { calls }
    }

    @Test fun showsTheListTheRepositoryReturns() = runTest(dispatcher) {
        val vm = FaqViewModel(repo({ listOf(one) }).first)
        advanceUntilIdle()
        assertEquals(LoadState.Loaded(listOf(one)), vm.state.value)
    }

    @Test fun aRealEmptyListIsLoadedNotFailed() = runTest(dispatcher) {
        val vm = FaqViewModel(repo({ emptyList() }).first)
        advanceUntilIdle()
        assertEquals(LoadState.Loaded(emptyList<Faq>()), vm.state.value)
    }

    @Test fun aFailureIsFailedAndRetryLoadsAgain() = runTest(dispatcher) {
        val (support, calls) = repo({ throw IOException("down") }, { listOf(one) })
        val vm = FaqViewModel(support)
        advanceUntilIdle()
        assertEquals(LoadState.Failed, vm.state.value); assertEquals(1, calls())
        vm.reload(); advanceUntilIdle()
        assertEquals(LoadState.Loaded(listOf(one)), vm.state.value); assertEquals(2, calls())
    }

    @Test fun cancellationIsNotShownAsAFailure() = runTest(dispatcher) {
        val vm = FaqViewModel(repo({ throw CancellationException("left the screen") }).first)
        advanceUntilIdle()
        assertTrue(vm.state.value !is LoadState.Failed)
    }
}

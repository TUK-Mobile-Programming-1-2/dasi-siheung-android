package com.dasisiheung.android.core.data

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LoadStateTest {
    @Test
    fun dataOrNull_returnsDataOnlyWhenLoaded() {
        assertEquals(1, LoadState.Loaded(1).dataOrNull)
        assertNull((LoadState.Pending as LoadState<Int>).dataOrNull)
        assertNull((LoadState.Failed as LoadState<Int>).dataOrNull)
    }

    @Test
    fun updateLoaded_changesOnlyLoaded() {
        val loaded = MutableStateFlow<LoadState<Int>>(LoadState.Loaded(1))
        loaded.updateLoaded { it + 1 }
        assertEquals(LoadState.Loaded(2), loaded.value)

        val skeleton = MutableStateFlow<LoadState<Int>>(LoadState.Skeleton)
        skeleton.updateLoaded { it + 1 }
        assertEquals(LoadState.Skeleton, skeleton.value)
    }

    @Test
    fun launchSkeletonTimer_firesExactlyAt300ms() = runTest {
        var fired = 0
        launchSkeletonTimer { fired++ }
        advanceTimeBy(299); runCurrent()
        assertEquals(0, fired)
        advanceTimeBy(1); runCurrent()
        assertEquals(1, fired)
    }

    @Test
    fun launchSkeletonTimer_cancelBeforeAndAfterStart() = runTest {
        var fired = 0
        launchSkeletonTimer { fired++ }.cancel()
        val running = launchSkeletonTimer { fired++ }
        runCurrent() // 지연에 들어간 뒤
        advanceTimeBy(100)
        running.cancel()
        advanceTimeBy(1000); runCurrent()
        assertEquals(0, fired)
    }

    @Test
    fun loadInto_getSet_skeletonAt300msThenLoaded() = runTest {
        var state: LoadState<String> = LoadState.Failed
        val gate = CompletableDeferred<String>()
        loadInto({ state }, { state = it }) { gate.await() }
        assertEquals(LoadState.Pending, state)
        advanceTimeBy(299); runCurrent()
        assertEquals(LoadState.Pending, state)
        advanceTimeBy(1); runCurrent()
        assertEquals(LoadState.Skeleton, state)
        gate.complete("ok"); runCurrent()
        assertEquals(LoadState.Loaded("ok"), state)
    }

    @Test
    fun loadInto_fastSuccessCancelsTimer() = runTest {
        var state: LoadState<String> = LoadState.Pending
        loadInto({ state }, { state = it }) { "fast" }
        runCurrent()
        assertEquals(LoadState.Loaded("fast"), state)
        assertEquals(0, coroutineContext.job.children.count()) // 타이머가 취소되어 남지 않는다
    }

    @Test
    fun loadInto_fastFailureCancelsTimer() = runTest {
        var state: LoadState<String> = LoadState.Pending
        loadInto({ state }, { state = it }) { error("boom") }
        runCurrent()
        assertEquals(LoadState.Failed, state)
        assertEquals(0, coroutineContext.job.children.count())
    }

    @Test
    fun loadInto_slowLoadAfterSkeletonCancelsTimerAndLoads() = runTest {
        var state: LoadState<String> = LoadState.Pending
        val gate = CompletableDeferred<String>()
        loadInto({ state }, { state = it }) { gate.await() }
        advanceTimeBy(300); runCurrent()
        assertEquals(LoadState.Skeleton, state)
        gate.complete("late"); runCurrent()
        assertEquals(LoadState.Loaded("late"), state)
        assertEquals(0, coroutineContext.job.children.count())
    }
}

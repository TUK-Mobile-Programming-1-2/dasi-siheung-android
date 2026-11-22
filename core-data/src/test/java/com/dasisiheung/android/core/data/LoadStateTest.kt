package com.dasisiheung.android.core.data

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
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
    fun launchSkeletonTimer_firesAfterDelayAndStopsWhenCancelled() = runTest {
        var fired = 0
        val timer = launchSkeletonTimer { fired++ }
        advanceTimeBy(SKELETON_DELAY_MS - 1); runCurrent()
        assertEquals(0, fired)
        advanceTimeBy(1); runCurrent()
        assertEquals(1, fired)

        val cancelled = launchSkeletonTimer { fired++ }
        cancelled.cancel()
        advanceTimeBy(SKELETON_DELAY_MS * 2); runCurrent()
        assertEquals(1, fired)
        timer.cancel()
    }

    @Test
    fun loadInto_getSet_showsSkeletonAfterDelayThenLoaded() = runTest {
        var state: LoadState<String> = LoadState.Failed
        val gate = CompletableDeferred<String>()
        loadInto({ state }, { state = it }) { gate.await() }
        assertEquals(LoadState.Pending, state)
        advanceTimeBy(SKELETON_DELAY_MS - 1); runCurrent()
        assertEquals(LoadState.Pending, state)
        advanceTimeBy(1); runCurrent()
        assertEquals(LoadState.Skeleton, state)
        gate.complete("ok"); runCurrent()
        assertEquals(LoadState.Loaded("ok"), state)
    }

    @Test
    fun loadInto_fastLoadSkipsSkeletonAndFailureIsFailed() = runTest {
        var state: LoadState<String> = LoadState.Pending
        loadInto({ state }, { state = it }) { "fast" }
        runCurrent()
        assertEquals(LoadState.Loaded("fast"), state)
        advanceTimeBy(SKELETON_DELAY_MS * 2); runCurrent()
        assertEquals(LoadState.Loaded("fast"), state)

        loadInto({ state }, { state = it }) { error("boom") }
        runCurrent()
        assertEquals(LoadState.Failed, state)
    }
}

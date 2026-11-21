package com.dasisiheung.android.feature.explore

import androidx.lifecycle.SavedStateHandle
import com.dasisiheung.android.core.data.LoadState
import com.dasisiheung.android.core.data.explore.FakeApplicationRepository
import com.dasisiheung.android.core.data.explore.FakeSpaceRepository
import com.dasisiheung.android.core.data.explore.Space
import com.dasisiheung.android.core.data.explore.SpaceRepository
import java.io.IOException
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** COM-404: 없는 공간은 없는 페이지로, 일시 실패는 '다시 시도'로 갈라 보여 준다. */
@OptIn(ExperimentalCoroutinesApi::class)
class SpaceDetailLoadTest {
    private val dispatcher = StandardTestDispatcher()
    @Before fun before() = Dispatchers.setMain(dispatcher)
    @After fun after() = Dispatchers.resetMain()

    /** 처음 [failures]번은 네트워크 오류, 그 뒤로는 실제 가짜 저장소에 맡긴다. */
    private class FlakySpaces(var failures: Int, private val real: SpaceRepository = FakeSpaceRepository()) : SpaceRepository by real {
        override suspend fun space(id: String): Space? {
            if (failures > 0) { failures--; throw IOException("offline") }
            return real.space(id)
        }
    }

    private fun vm(id: String, spaces: SpaceRepository) =
        SpaceDetailViewModel(SavedStateHandle(mapOf(ExploreRoutes.ARG_ID to id)), spaces, FakeApplicationRepository(), SearchConditions())

    @Test fun missingSpaceIsNotFoundAndRetryIsNotOffered() = runTest(dispatcher) {
        val vm = vm("no-such-space", FlakySpaces(failures = 0))
        advanceUntilIdle()
        assertEquals(LoadState.Failed, vm.space.value)
        assertTrue(vm.notFound.value)
    }

    @Test fun networkFailureIsRetryableAndRetryLoadsTheSpace() = runTest(dispatcher) {
        val vm = vm("s1", FlakySpaces(failures = 1))
        advanceUntilIdle()
        assertEquals(LoadState.Failed, vm.space.value)
        assertFalse(vm.notFound.value)

        vm.retry()
        advanceUntilIdle()
        assertEquals("s1", (vm.space.value as LoadState.Loaded).data.id)
        assertFalse(vm.notFound.value)
    }

    @Test fun retryWhileLoadedDoesNothing() = runTest(dispatcher) {
        val spaces = FlakySpaces(failures = 0)
        val vm = vm("s1", spaces)
        advanceUntilIdle()
        val loaded = vm.space.value
        spaces.failures = 1
        vm.retry()
        advanceUntilIdle()
        assertEquals(loaded, vm.space.value)
    }
}

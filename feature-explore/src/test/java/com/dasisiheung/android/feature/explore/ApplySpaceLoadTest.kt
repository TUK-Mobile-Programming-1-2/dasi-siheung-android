package com.dasisiheung.android.feature.explore

import androidx.lifecycle.SavedStateHandle
import com.dasisiheung.android.core.data.LoadState
import com.dasisiheung.android.core.data.explore.ActivityType
import com.dasisiheung.android.core.data.explore.Application
import com.dasisiheung.android.core.data.explore.ApplicationRepository
import com.dasisiheung.android.core.data.explore.FakeApplicationRepository
import com.dasisiheung.android.core.data.explore.FakeSpaceRepository
import com.dasisiheung.android.core.data.explore.FakeSpaces
import com.dasisiheung.android.core.data.explore.Space
import com.dasisiheung.android.core.data.explore.SpaceRepository
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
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

/** 공간 정보를 못 불러오면 신청서를 진행·제출하지 못하고, 다시 시도하면 보정이 적용된다. */
@OptIn(ExperimentalCoroutinesApi::class)
class ApplySpaceLoadTest {
    private val dispatcher = StandardTestDispatcher()
    @Before fun before() = Dispatchers.setMain(dispatcher)
    @After fun after() = Dispatchers.resetMain()

    private val small = FakeSpaces.first().copy(id = "s9", capacity = 6, activities = listOf(ActivityType.EXHIBIT))

    private class Spaces(var failures: Int, private val target: Space?, var bookedFailures: Int = 0) : SpaceRepository by FakeSpaceRepository() {
        val booked = setOf(LocalDate.now().plusDays(1))
        var spaceCalls = 0
        override suspend fun space(id: String): Space? {
            spaceCalls++
            if (failures > 0) { failures--; throw IOException("offline") }
            return target
        }
        override suspend fun bookedDates(spaceId: String): Set<LocalDate> {
            if (bookedFailures > 0) { bookedFailures--; throw IOException("offline") }
            return booked
        }
    }

    private class CountingApps(private val base: FakeApplicationRepository) : ApplicationRepository by base {
        var submits = 0
        override suspend fun submit(): Application { submits++; return base.submit() }
    }

    private fun fill(apps: FakeApplicationRepository) {
        apps.startDraft("s9")
        apps.updateDraft {
            it.copy(
                start = LocalDate.now().plusDays(1), end = LocalDate.now().plusDays(2), people = 50,
                noticeChecked = true, purpose = "전시", plan = "작품 전시", price = "1000",
            )
        }
    }

    private fun vm(spaces: SpaceRepository, apps: ApplicationRepository) =
        ApplyViewModel(SavedStateHandle(mapOf(ExploreRoutes.ARG_ID to "s9")), spaces, apps)

    @Test fun failedLoadBlocksValidateAndSubmitAndKeepsDraft() = runTest(dispatcher) {
        val base = FakeApplicationRepository().also(::fill)
        val apps = CountingApps(base)
        val vm = vm(Spaces(failures = 1, target = small), apps)
        advanceUntilIdle()

        assertEquals(LoadState.Failed, vm.spaceState.value)
        assertFalse(vm.notFound.value)
        assertFalse(vm.validateForm())
        var done: String? = null
        vm.submit { done = it }
        advanceUntilIdle()
        assertNull(done)
        assertEquals(0, apps.submits)
        assertEquals(SubmitPhase.Editing, vm.phase.value)
        assertEquals(50, vm.draft.value?.people)
        assertEquals("작품 전시", vm.draft.value?.plan)
    }

    @Test fun retryAppliesCapacityAndActivityClamp() = runTest(dispatcher) {
        val base = FakeApplicationRepository().also(::fill)
        val vm = vm(Spaces(failures = 1, target = small), base)
        advanceUntilIdle()
        vm.retryLoadSpace()
        advanceUntilIdle()

        assertTrue(vm.spaceState.value is LoadState.Loaded)
        assertEquals(6, vm.draft.value?.people)
        assertEquals(ActivityType.EXHIBIT, vm.draft.value?.activityType)
        assertTrue(vm.validateForm())
    }

    @Test fun missingSpaceIsNotFoundAndNotRetried() = runTest(dispatcher) {
        val spaces = Spaces(failures = 0, target = null)
        val vm = vm(spaces, FakeApplicationRepository().also(::fill))
        advanceUntilIdle()
        assertEquals(LoadState.Failed, vm.spaceState.value)
        assertTrue(vm.notFound.value)
        vm.retryLoadSpace()
        advanceUntilIdle()
        assertEquals(LoadState.Failed, vm.spaceState.value)
        assertTrue(vm.notFound.value)
        assertEquals(1, spaces.spaceCalls)
        assertFalse(vm.validateForm())
    }

    @Test fun retryThatFailsAgainStaysBlockedAndRetryableAgain() = runTest(dispatcher) {
        val vm = vm(Spaces(failures = 2, target = small), FakeApplicationRepository().also(::fill))
        advanceUntilIdle()
        vm.retryLoadSpace()
        advanceUntilIdle()
        assertEquals(LoadState.Failed, vm.spaceState.value)
        assertFalse(vm.notFound.value)
        assertFalse(vm.validateForm())
        vm.retryLoadSpace()
        advanceUntilIdle()
        assertTrue(vm.spaceState.value is LoadState.Loaded)
    }

    @Test fun pausedSummaryIsNotApplicable() = runTest(dispatcher) {
        val vm = vm(Spaces(failures = 0, target = small.copy(paused = true)), FakeApplicationRepository().also(::fill))
        advanceUntilIdle()
        assertEquals(LoadState.Failed, vm.spaceState.value)
        assertTrue(vm.notFound.value)
        assertFalse(vm.validateForm())
    }

    @Test fun retryAlsoReloadsBookedDates() = runTest(dispatcher) {
        val spaces = Spaces(failures = 1, target = small, bookedFailures = 1)
        val vm = vm(spaces, FakeApplicationRepository().also(::fill))
        advanceUntilIdle()
        assertFalse(vm.bookedLoaded.value)
        assertTrue(vm.booked.value.isEmpty())
        vm.retryLoadSpace()
        advanceUntilIdle()
        assertTrue(vm.bookedLoaded.value)
        assertEquals(spaces.booked, vm.booked.value)
    }

    @Test fun lateBookedFailureDoesNotOverwriteRetrySuccess() = runTest(dispatcher) {
        val first = CompletableDeferred<Set<LocalDate>>()
        val second = CompletableDeferred<Set<LocalDate>>()
        val queue = ArrayDeque(listOf(first, second))
        val day = LocalDate.now().plusDays(3)
        val spaces = object : SpaceRepository by FakeSpaceRepository() {
            var spaceFailures = 1
            override suspend fun space(id: String): Space? {
                if (spaceFailures > 0) { spaceFailures--; throw IOException("offline") }
                return small
            }
            // 취소돼도 늦게 실패하는 요청을 흉내 낸다.
            override suspend fun bookedDates(spaceId: String): Set<LocalDate> =
                withContext(NonCancellable) { queue.removeFirst().await() }
        }
        val vm = vm(spaces, FakeApplicationRepository().also(::fill))
        advanceUntilIdle()
        assertEquals(LoadState.Failed, vm.spaceState.value)

        vm.retryLoadSpace()
        advanceUntilIdle()
        second.complete(setOf(day))
        advanceUntilIdle()
        assertTrue(vm.bookedLoaded.value)
        first.completeExceptionally(IOException("late"))
        advanceUntilIdle()
        assertTrue(vm.bookedLoaded.value)
        assertEquals(setOf(day), vm.booked.value)
    }

    @Test fun retryDoesNotRefetchBookedDatesAlreadyLoaded() = runTest(dispatcher) {
        var bookedCalls = 0
        val spaces = object : SpaceRepository by FakeSpaceRepository() {
            var spaceFailures = 1
            override suspend fun space(id: String): Space? {
                if (spaceFailures > 0) { spaceFailures--; throw IOException("offline") }
                return small
            }
            override suspend fun bookedDates(spaceId: String): Set<LocalDate> { bookedCalls++; return emptySet() }
        }
        val vm = vm(spaces, FakeApplicationRepository().also(::fill))
        advanceUntilIdle()
        vm.retryLoadSpace()
        advanceUntilIdle()
        assertEquals(1, bookedCalls)
    }
}

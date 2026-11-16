package com.dasisiheung.android.feature.provider

import androidx.lifecycle.SavedStateHandle
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/** Issue #86 regression checks; synthetic fixtures, no deployed server or device. */
@OptIn(ExperimentalCoroutinesApi::class)
class ProviderMySpaceStateTest {
    private val dispatcher = StandardTestDispatcher()
    @Before fun before() = Dispatchers.setMain(dispatcher)
    @After fun after() = Dispatchers.resetMain()
    private val date = LocalDate.of(2026, 12, 1)
    private fun row(id: String, space: String = "s1", status: RequestStatus = RequestStatus.Pending) =
        SpaceRequest(id, space, "신청자", "전시", date, date.plusDays(2), 90000, null, status)

    @Test fun statusCardsFilterKnownStatesAndAllRestoresPausedHiddenUnknown() = runTest(dispatcher) {
        val inner = FakeProviderRepository(0)
        val spaces = SpaceStatus.entries.map { Space(it.name, it.name, "", it) } + Space("future", "future", "", null)
        val repo = object : ProviderRepository by inner { override suspend fun spaces() = spaces }
        val vm = ProviderViewModel(repo); advanceUntilIdle()
        vm.selectMySpaceFilter(MySpaceFilter.Published)
        assertEquals(listOf(SpaceStatus.Published), vm.state.value.mySpaces.map { it.status })
        vm.selectMySpaceFilter(MySpaceFilter.InReview)
        assertEquals(setOf(SpaceStatus.PendingReview, SpaceStatus.RevisionRequested, SpaceStatus.OnHold), vm.state.value.mySpaces.map { it.status }.toSet())
        vm.selectMySpaceFilter(MySpaceFilter.PendingRequests)
        assertTrue(vm.state.value.mySpaces.isEmpty())
        vm.selectMySpaceFilter(MySpaceFilter.All)
        assertEquals(spaces, vm.state.value.mySpaces)
    }

    @Test fun detailNavigationKeepsRegistrationDraftAndBackIgnoresLateAnswer() = runTest(dispatcher) {
        val inner = FakeProviderRepository(0)
        val gate = CompletableDeferred<Unit>()
        val repo = object : ProviderRepository by inner {
            override suspend fun space(id: String): SpaceDetail {
                val detail = inner.space(id)
                withContext(NonCancellable) { gate.await() }
                return detail
            }
        }
        val vm = ProviderViewModel(repo, SavedStateHandle()); advanceUntilIdle()
        vm.editDraft { it.copy(name = "진행 중인 새 공간") }
        vm.selectMySpaceFilter(MySpaceFilter.Published)
        vm.openSpaceDetail("s1"); vm.openSpaceDetail("s1"); runCurrent()
        assertEquals(listOf(ProviderScreen.Home, ProviderScreen.SpaceInfo("s1")), vm.state.value.stack)
        assertTrue(vm.state.value.spaceInfoLoading)
        assertTrue(vm.back()); gate.complete(Unit); advanceUntilIdle()
        assertEquals(ProviderScreen.Home, vm.state.value.screen)
        assertNull(vm.state.value.spaceInfo)
        assertFalse(vm.state.value.spaceInfoLoading)
        assertEquals("진행 중인 새 공간", vm.state.value.draft.name)
        assertEquals(MySpaceFilter.Published, vm.state.value.mySpaceFilter)
    }

    @Test fun detailFailureCanRetryAndNeverStartsEditing() = runTest(dispatcher) {
        val inner = FakeProviderRepository(0)
        var fail = true
        val repo = object : ProviderRepository by inner {
            override suspend fun space(id: String): SpaceDetail { if (fail) error("offline"); return inner.space(id) }
        }
        val vm = ProviderViewModel(repo); advanceUntilIdle()
        vm.openSpaceDetail("s2"); advanceUntilIdle()
        assertNotNull(vm.state.value.spaceInfoError)
        fail = false; vm.retrySpaceDetail(); advanceUntilIdle()
        assertNull(vm.state.value.spaceInfoError)
        assertEquals("s2", vm.state.value.spaceInfo?.draft?.spaceId)
        assertFalse(vm.state.value.editing)
        assertFalse(vm.state.value.showsTabBar)
        assertNull(vm.state.value.draft.spaceId)
        vm.back(); assertTrue(vm.state.value.showsTabBar)
    }

    @Test fun pendingDetailsSupplyHeadcountWithoutChangingInboxAndRetryPartialFailure() = runTest(dispatcher) {
        val inner = FakeProviderRepository(0).apply { requests = listOf(row("a"), row("b", "s2"), row("done", status = RequestStatus.Approved)) }
        var fail = true
        val read = mutableListOf<String>()
        val repo = object : ProviderRepository by inner {
            override suspend fun request(id: String): SpaceRequest {
                read += id
                if (id == "b" && fail) error("offline")
                return inner.request(id).copy(headcount = 4)
            }
        }
        val vm = ProviderViewModel(repo); advanceUntilIdle()
        val original = vm.state.value.requests
        vm.selectMySpaceFilter(MySpaceFilter.PendingRequests); vm.loadMySpaceRequestDetails(); advanceUntilIdle()
        assertEquals(listOf("a", "b"), read)
        assertEquals(4, vm.state.value.mySpaceRequestDetails["a"]?.headcount)
        assertTrue(vm.state.value.mySpaceRequestsFailed)
        assertEquals(original, vm.state.value.requests)
        assertEquals(setOf("s1", "s2"), vm.state.value.mySpaces.map { it.id }.toSet())
        fail = false; vm.loadMySpaceRequestDetails(); advanceUntilIdle()
        assertEquals(4, vm.state.value.mySpaceRequestDetails["b"]?.headcount)
        assertFalse(vm.state.value.mySpaceRequestsFailed)
        assertFalse(vm.state.value.mySpaceRequestsLoading)
        assertEquals(listOf("a", "b", "b"), read)
    }

    @Test fun changingFilterDiscardsLatePendingDetailAndAccessDenialClearsProtectedData() = runTest(dispatcher) {
        val inner = FakeProviderRepository(0).apply { requests = listOf(row("a")) }
        val gate = CompletableDeferred<Unit>()
        var deny = false
        val repo = object : ProviderRepository by inner {
            override suspend fun request(id: String): SpaceRequest {
                if (deny) throw ProviderAccessException("권한 없음")
                withContext(NonCancellable) { gate.await() }
                return inner.request(id).copy(headcount = 9)
            }
        }
        val vm = ProviderViewModel(repo); advanceUntilIdle()
        vm.selectMySpaceFilter(MySpaceFilter.PendingRequests); vm.loadMySpaceRequestDetails(); runCurrent()
        vm.selectMySpaceFilter(MySpaceFilter.Published); gate.complete(Unit); advanceUntilIdle()
        assertTrue(vm.state.value.mySpaceRequestDetails.isEmpty())
        assertFalse(vm.state.value.mySpaceRequestsLoading)
        deny = true; vm.selectMySpaceFilter(MySpaceFilter.PendingRequests); vm.loadMySpaceRequestDetails(); advanceUntilIdle()
        assertEquals("권한 없음", vm.state.value.error)
        assertTrue(vm.state.value.spaces.isEmpty())
        assertTrue(vm.state.value.requests.isEmpty())
        assertTrue(vm.state.value.mySpaceRequestDetails.isEmpty())
    }

    @Test fun sessionEndClearsBothDetailModelsAndALateSpaceResponseCannotRestoreThem() = runTest(dispatcher) {
        val inner = FakeProviderRepository(0).apply { requests = listOf(row("a")) }
        val ended = MutableSharedFlow<Unit>()
        var gate: CompletableDeferred<Unit>? = null
        val repo = object : ProviderRepository by inner {
            override val sessionEnded = ended
            override suspend fun request(id: String) = inner.request(id).copy(headcount = 7)
            override suspend fun space(id: String): SpaceDetail {
                val detail = inner.space(id)
                withContext(NonCancellable) { gate?.await() }
                return detail
            }
        }
        val saved = SavedStateHandle()
        val vm = ProviderViewModel(repo, saved); advanceUntilIdle()
        vm.selectMySpaceFilter(MySpaceFilter.PendingRequests); advanceUntilIdle()
        assertEquals(7, vm.state.value.mySpaceRequestDetails["a"]?.headcount)
        vm.openSpaceDetail("s1"); advanceUntilIdle()
        assertNotNull(vm.state.value.spaceInfo)
        gate = CompletableDeferred()
        vm.retrySpaceDetail(); runCurrent()
        ended.emit(Unit); runCurrent()
        gate.complete(Unit); advanceUntilIdle()
        assertTrue(vm.state.value.mySpaceRequestDetails.isEmpty())
        assertNull(vm.state.value.spaceInfo)
        assertTrue(vm.state.value.spaces.isEmpty())
        assertTrue(vm.state.value.requests.isEmpty())
        assertTrue(saved.keys().isEmpty())
        vm.openSpaceDetail("s1"); advanceUntilIdle()
        assertEquals(ProviderScreen.Home, vm.state.value.screen)
        assertNull(vm.state.value.spaceInfo)
    }

    @Test fun refreshedListsReuseDetailsReadOnlyNewIdsAndEvictDecidedRequests() = runTest(dispatcher) {
        val inner = FakeProviderRepository(0).apply { requests = listOf(row("a")) }
        val reads = mutableListOf<String>()
        val repo = object : ProviderRepository by inner {
            override suspend fun request(id: String): SpaceRequest { reads += id; return inner.request(id).copy(headcount = 3) }
        }
        val vm = ProviderViewModel(repo); advanceUntilIdle()
        vm.selectMySpaceFilter(MySpaceFilter.PendingRequests); advanceUntilIdle()
        assertEquals(listOf("a"), reads)
        inner.requests = listOf(row("a").copy(agreedPrice = 80000), row("b", "s2"))
        vm.load(); advanceUntilIdle(); vm.loadMySpaceRequestDetails(); advanceUntilIdle()
        assertEquals(listOf("a", "b"), reads)
        assertEquals(3, vm.state.value.mySpaceRequestDetails["a"]?.headcount)
        vm.selectMySpaceFilter(MySpaceFilter.Published)
        vm.selectMySpaceFilter(MySpaceFilter.PendingRequests); advanceUntilIdle()
        assertEquals(listOf("a", "b"), reads)
        inner.requests = listOf(row("a", status = RequestStatus.Approved), row("b", "s2"))
        vm.load(); advanceUntilIdle(); vm.loadMySpaceRequestDetails(); advanceUntilIdle()
        assertEquals(setOf("b"), vm.state.value.mySpaceRequestDetails.keys)
        assertEquals(listOf("a", "b"), reads)
    }

    @Test fun refreshDuringAReadDoesNotRestartItAndNewIdsJoinTheSameLoop() = runTest(dispatcher) {
        val inner = FakeProviderRepository(0).apply { requests = listOf(row("a")) }
        val gate = CompletableDeferred<Unit>()
        val reads = mutableListOf<String>()
        val repo = object : ProviderRepository by inner {
            override suspend fun request(id: String): SpaceRequest {
                reads += id
                if (id == "a") gate.await()
                return inner.request(id).copy(headcount = 5)
            }
        }
        val vm = ProviderViewModel(repo); advanceUntilIdle()
        vm.selectMySpaceFilter(MySpaceFilter.PendingRequests); runCurrent()
        vm.loadMySpaceRequestDetails(); runCurrent()
        assertEquals(listOf("a"), reads)
        inner.requests = listOf(row("a"), row("b"))
        vm.load(); runCurrent(); vm.loadMySpaceRequestDetails(); runCurrent()
        gate.complete(Unit); advanceUntilIdle()
        assertEquals(listOf("a", "b"), reads)
        assertEquals(setOf("a", "b"), vm.state.value.mySpaceRequestDetails.keys)
        assertFalse(vm.state.value.mySpaceRequestsLoading)
    }
}

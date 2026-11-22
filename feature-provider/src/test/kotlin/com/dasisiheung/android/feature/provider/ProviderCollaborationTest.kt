package com.dasisiheung.android.feature.provider

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Behaviour that crosses the parts of [ProviderViewModel]'s work: requests, reviews, my space and registration. A
 * denial or session end raised by one part must stop and clear the others, and the request-list tickets stay ordered
 * whichever part reads the list. Written against the undivided ViewModel, so it must hold unchanged after any split.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ProviderCollaborationTest {
    private val dispatcher = StandardTestDispatcher()
    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private fun validDraft() = SpaceDraft(name = "새 공간", address = "시흥시 정왕동 1", area = "40", capacity = "10",
        equipment = listOf(EquipmentRow("의자", "1")), pricePerDay = "30000", availableDates = listOf("2026-11-06"),
        proof = attachmentFixture(AttachmentKind.Proof), description = "소개", latitude = "37.3", longitude = "126.7",
        buildingUseCode = "SALES", activityCodes = setOf("POPUP_STORE"), proofTypeCode = "LEASE_CONTRACT")

    @Test fun aDeniedListReadEndsAnOpenEditAndBringsBackTheParkedNewSpaceForm() = runTest(dispatcher) {
        val inner = FakeProviderRepository(0)
        var deny = false
        val repo = object : ProviderRepository by inner {
            override suspend fun spaces(): List<Space> = if (deny) throw ProviderAccessException("권한 없음") else inner.spaces()
        }
        val vm = ProviderViewModel(repo); advanceUntilIdle()
        vm.editDraft { it.copy(name = "진행 중인 새 공간") }
        vm.editSpace("s1"); advanceUntilIdle()
        assertTrue(vm.state.value.editing)
        assertEquals("s1", vm.state.value.draft.spaceId)

        deny = true; vm.load(); advanceUntilIdle()
        val s = vm.state.value
        assertEquals("권한 없음", s.error)
        assertFalse(s.editing)
        assertNull(s.detail)
        assertEquals("진행 중인 새 공간", s.draft.name)
        assertNull(s.draft.spaceId)
        assertEquals(listOf<ProviderScreen>(ProviderScreen.Home), s.stack)
        assertTrue(s.spaces.isEmpty())
    }

    @Test fun aDeniedSpaceReviewReadOpenedFromTheSpaceDetailAlsoDropsThatDetail() = runTest(dispatcher) {
        val inner = FakeProviderRepository(0)
        val repo = object : ProviderRepository by inner {
            override suspend fun reviewsOf(spaceId: String): List<ReceivedReview> = throw ProviderAccessException("권한 없음")
        }
        val vm = ProviderViewModel(repo); advanceUntilIdle()
        vm.openSpaceDetail("s1"); advanceUntilIdle()
        assertNotNull(vm.state.value.spaceInfo)

        assertTrue(vm.openReviews("s1"))
        advanceUntilIdle()
        val s = vm.state.value
        assertEquals("권한 없음", s.error)
        assertNull(s.spaceInfo)
        assertFalse(s.spaceInfoLoading)
        assertEquals(listOf<ProviderScreen>(ProviderScreen.Home), s.stack)
        assertTrue(s.reviews.isEmpty())
        assertFalse(s.reviewsLoading)
        assertEquals(ReviewsFilter(), s.reviewsFilter)
    }

    @Test fun sessionEndStopsTheAddressLookupAndTheBadgeReadOfTheEndedAccount() = runTest(dispatcher) {
        val inner = FakeProviderRepository(0)
        val ended = MutableSharedFlow<Unit>()
        val badge = CompletableDeferred<Int>()
        val repo = object : ProviderRepository by inner {
            override val sessionEnded = ended
            override suspend fun unrepliedReviewCount(): Int = withContext(NonCancellable) { badge.await() }
        }
        val lookup = CompletableDeferred<GeocodeResult>()
        val saved = SavedStateHandle()
        val vm = ProviderViewModel(repo, saved, geocoder = { withContext(NonCancellable) { lookup.await() } })
        runCurrent()
        vm.open(ProviderScreen.Register())
        vm.editDraft { it.copy(address = "시흥시 정왕동 1") }
        vm.geocodeAddress(); runCurrent()
        assertTrue(vm.state.value.geocoding)

        ended.emit(Unit); runCurrent()
        badge.complete(3)
        lookup.complete(GeocodeResult.Found(GeoCoordinate(37.38, 126.803)))
        advanceUntilIdle()
        assertEquals(ProviderUiState(loading = false, registrationAvailable = false, serverBacked = repo.serverBacked), vm.state.value)
        assertTrue(saved.keys().isEmpty())
    }

    @Test fun aDeniedNewSpaceSubmitLeavesTheFormAndReturnsToTheRoot() = runTest(dispatcher) {
        val inner = FakeProviderRepository(0)
        var submits = 0
        val repo = object : ProviderRepository by inner {
            override suspend fun submit(draft: SpaceDraft): String { submits++; throw ProviderAccessException("권한 없음") }
        }
        val vm = ProviderViewModel(repo, attachmentReader = fixtureAttachmentReader); advanceUntilIdle()
        vm.open(ProviderScreen.Register(ProviderViewModel.LAST_STEP))
        vm.editDraft { validDraft() }
        vm.nextStep(); advanceUntilIdle()

        assertEquals(1, submits)
        val s = vm.state.value
        assertEquals("권한 없음", s.error)
        assertFalse(s.submitting)
        assertFalse(s.editing)
        assertNull(s.uploadProgress)
        assertEquals(SpaceDraft(), s.draft)
        assertEquals(listOf<ProviderScreen>(ProviderScreen.Home), s.stack)
    }

    @Test fun aLoadStartedBeforeADecisionCannotPutTheUndecidedListBack() = runTest(dispatcher) {
        val inner = FakeProviderRepository(0)
        var holdNextRead = false
        val held = CompletableDeferred<Unit>()
        val repo = object : ProviderRepository by inner {
            override suspend fun requests(): List<SpaceRequest> {
                val snapshot = inner.requests
                if (holdNextRead) { holdNextRead = false; withContext(NonCancellable) { held.await() } }
                return snapshot
            }
        }
        val vm = ProviderViewModel(repo); advanceUntilIdle()
        vm.selectTab(ProviderTab.Requests)
        vm.open(ProviderScreen.Review("r1")); advanceUntilIdle()

        holdNextRead = true
        vm.load(); runCurrent()
        assertTrue(vm.state.value.loading)
        vm.askApprove(); vm.confirmApprove(); advanceUntilIdle()
        assertEquals(RequestStatus.Approved, vm.state.value.requests.first { it.id == "r1" }.status)

        held.complete(Unit); advanceUntilIdle()
        val s = vm.state.value
        assertFalse(s.loading)
        assertNull(s.error)
        assertEquals(RequestStatus.Approved, s.requests.first { it.id == "r1" }.status)
        assertEquals(inner.requests, s.requests)
        assertFalse(s.requestsStale)
    }

    @Test fun backDuringTheEditReadDropsItsLateAnswer() = runTest(dispatcher) {
        val inner = FakeProviderRepository(0)
        var gate: CompletableDeferred<Unit>? = null
        val repo = object : ProviderRepository by inner {
            override suspend fun space(id: String): SpaceDetail {
                val detail = inner.space(id)
                gate?.let { withContext(NonCancellable) { it.await() } }
                return detail
            }
        }
        val vm = ProviderViewModel(repo); advanceUntilIdle()
        vm.editDraft { it.copy(name = "진행 중인 새 공간") }
        gate = CompletableDeferred()
        vm.editSpace("s1"); runCurrent()
        assertTrue(vm.state.value.detailLoading)

        assertTrue(vm.back())
        assertFalse(vm.state.value.detailLoading)
        gate!!.complete(Unit); advanceUntilIdle()
        val s = vm.state.value
        assertFalse(s.editing)
        assertNull(s.detail)
        assertEquals("진행 중인 새 공간", s.draft.name)
        assertEquals(ProviderScreen.Home, s.screen)
    }
}

package com.dasisiheung.android.feature.provider

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Per-space reads go to the server's spaceId filter (#96, #99); the viewer bounds and trusts its photo requests (#97). */
@OptIn(ExperimentalCoroutinesApi::class)
class ProviderScopedReadsTest {
    private val dispatcher = StandardTestDispatcher()
    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private val d = LocalDate.of(2026, 12, 1)
    private fun req(id: String, space: String) = SpaceRequest(id, space, "신청자$id", "전시", d, d, 1_000, "p")
    private fun review(id: String, space: String) = ReceivedReview(id, "공간 $space", "작성자", 5, "좋아요", null, spaceId = space)

    /** Fixtures distinguish account-wide results from newer scoped server results; no live server is used. */
    private class Repo(val all: List<SpaceRequest>, val allReviews: List<ReceivedReview>) : ProviderRepository by FakeProviderRepository(0) {
        val scopedRequestReads = mutableListOf<String>(); val scopedReviewReads = mutableListOf<String>(); var wholeReviewReads = 0
        override suspend fun requests() = all
        override suspend fun requestsOf(spaceId: String): List<SpaceRequest> { scopedRequestReads += spaceId; return all.filter { it.spaceId == spaceId }.map { it.copy(agreedPrice = 2_000) } }
        override suspend fun unrepliedReviewCount() = allReviews.count { it.reply == null }
        override suspend fun reviews(): List<ReceivedReview> { wholeReviewReads++; return allReviews }
        override suspend fun reviewsOf(spaceId: String): List<ReceivedReview> { scopedReviewReads += spaceId; return allReviews.filter { it.spaceId == spaceId } }
    }

    @Test fun spaceCardReadsThatSpaceAndTheScreenFilterSelectsOnlyItsRows() = runTest(dispatcher) {
        val repo = Repo(listOf(req("a1", "s1"), req("b1", "s2"), req("b2", "s2")), emptyList())
        val vm = ProviderViewModel(repo); advanceUntilIdle()
        vm.showPendingRequests("s2"); advanceUntilIdle()
        assertEquals(listOf("s2"), repo.scopedRequestReads)
        val shown = vm.state.value.requests.forSpace((vm.state.value.screen as ProviderScreen.Requests).spaceId)
        assertEquals(listOf("b1", "b2"), shown.map { it.id })
        assertEquals(listOf(2_000, 2_000), shown.map { it.agreedPrice }) // came from the scoped read
        assertEquals(3, vm.state.value.requests.size) // other spaces' rows stay for the home counts
        vm.showPendingRequests(); advanceUntilIdle()
        assertEquals(listOf("s2"), repo.scopedRequestReads) // the unscoped shortcut reads nothing extra
    }

    @Test fun forSpaceKeepsOnlyThatSpaceAndNullKeepsAll() {
        val rows = listOf(req("a", "s1"), req("b", "s2"))
        assertEquals(listOf("b"), rows.forSpace("s2").map { it.id })
        assertEquals(rows, rows.forSpace(null)); assertTrue(rows.forSpace("s9").isEmpty())
    }

    @Test fun spaceReviewsAreReadScopedAndDoNotChangeTheAccountBadge() = runTest(dispatcher) {
        val repo = Repo(emptyList(), listOf(review("1", "s1"), review("2", "s2"), review("3", "s2")))
        val vm = ProviderViewModel(repo); advanceUntilIdle()
        assertTrue(vm.openReviews("s2")); advanceUntilIdle()
        assertEquals(listOf("s2"), repo.scopedReviewReads); assertEquals(0, repo.wholeReviewReads)
        assertEquals(listOf("2", "3"), vm.state.value.reviews.map { it.id })
        assertEquals(3, vm.state.value.unrepliedReviews) // retain the account badge, not the scoped count of two
        vm.showAllSpaceReviews(); advanceUntilIdle()
        assertEquals(1, repo.wholeReviewReads); assertEquals(3, vm.state.value.reviews.size)
        assertEquals(3, vm.state.value.unrepliedReviews)
    }

    @Test fun viewerUsesTheExistingPublicPhotoPolicyAndRejectsLocalSchemesAndCredentials() {
        assertEquals("https://x.example/a.jpg", viewerPhotoUrl(" https://x.example/a.jpg "))
        assertEquals("http://x.example/a.jpg", viewerPhotoUrl("http://x.example/a.jpg"))
        listOf(null, "", "file:///sdcard/a.jpg", "content://media/1", "javascript:alert(1)", "custom://photo/a", "https://", "https://user:secret@x.example/a.jpg", "https://x.example/a b.jpg").forEach { assertNull(it, viewerPhotoSpec(it, 2400)) }
        val previous = com.dasisiheung.android.core.data.remote.ImageUrls.baseUrl
        try {
            com.dasisiheung.android.core.data.remote.ImageUrls.baseUrl = "https://api.example"
            assertEquals("https://api.example/files/a.jpg", viewerPhotoSpec("/files/a.jpg", 2400)?.url)
        } finally { com.dasisiheung.android.core.data.remote.ImageUrls.baseUrl = previous }
    }

    @Test fun requestedDecodeSizeIsBoundedAtEveryZoom() {
        assertEquals(1024, viewerDecodePx(100)); assertEquals(4096, viewerDecodePx(2400))
        assertEquals(4096, viewerDecodePx(10_000)); assertEquals(4096, viewerDecodePx(Int.MAX_VALUE))
        assertEquals(1024, viewerDecodePx(Int.MIN_VALUE))
        val request = viewerPhotoSpec("https://x.example/huge.jpg", 2400)!!
        assertEquals(4096, request.decodePx)
        assertFalse(request.toString().contains("x.example"))
        // The zoomed photo keeps within the same box: the viewer never asks for more than the cap at any zoom.
        assertEquals(4f, zoomStep(1f, Offset.Zero, 100f, Offset.Zero, IntSize(10, 10)).first)
    }

    @Test fun aLateScopedRequestCannotChangeANewerSpaceOrAnExplicitAllSpacesReset() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val base = listOf(req("a", "s1"), req("b", "s2"))
        val repo = object : ProviderRepository by FakeProviderRepository(0) {
            override suspend fun requests() = base
            override suspend fun requestsOf(spaceId: String): List<SpaceRequest> {
                if (spaceId == "s1") gate.await()
                return base.filter { it.spaceId == spaceId }.map { it.copy(agreedPrice = 9_000) }
            }
        }
        val vm = ProviderViewModel(repo); advanceUntilIdle()
        vm.showPendingRequests("s1"); runCurrent()
        vm.showPendingRequests("s2"); runCurrent()
        gate.complete(Unit); advanceUntilIdle()
        assertEquals("s2", (vm.state.value.screen as ProviderScreen.Requests).spaceId)
        assertEquals(1_000, vm.state.value.requests.single { it.id == "a" }.agreedPrice)
        assertEquals(9_000, vm.state.value.requests.single { it.id == "b" }.agreedPrice)

        val resetGate = CompletableDeferred<Unit>()
        val resetRepo = object : ProviderRepository by FakeProviderRepository(0) {
            override suspend fun requests() = base
            override suspend fun requestsOf(spaceId: String): List<SpaceRequest> { resetGate.await(); return emptyList() }
        }
        val reset = ProviderViewModel(resetRepo); advanceUntilIdle()
        reset.showPendingRequests("s1"); runCurrent(); reset.showAllSpaceRequests()
        resetGate.complete(Unit); advanceUntilIdle()
        assertNull((reset.state.value.screen as ProviderScreen.Requests).spaceId)
        assertEquals(base, reset.state.value.requests)
    }

    @Test fun staleRequestFailureCannotClearTheNewScopeAndRetryStaysScoped() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>(); val reads = mutableListOf<String>()
        val repo = object : ProviderRepository by FakeProviderRepository(0) {
            override suspend fun requests() = listOf(req("a", "s1"), req("b", "s2"))
            override suspend fun requestsOf(spaceId: String): List<SpaceRequest> {
                reads += spaceId
                if (spaceId == "s1") { gate.await(); throw ProviderAccessException("stale forbidden") }
                return listOf(req("b", "s2"))
            }
        }
        val vm = ProviderViewModel(repo); advanceUntilIdle()
        vm.showPendingRequests("s1"); runCurrent(); vm.showPendingRequests("s2"); runCurrent()
        gate.complete(Unit); advanceUntilIdle(); vm.retryRequests(); advanceUntilIdle()
        assertEquals(listOf("s1", "s2", "s2"), reads)
        assertNull(vm.state.value.error); assertFalse(vm.state.value.requestsStale)
        assertEquals("s2", (vm.state.value.screen as ProviderScreen.Requests).spaceId)
    }

    @Test fun latePinnedReviewCannotOverwriteAllReviewsEvenIfTheRepositoryIgnoresCancellation() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val all = listOf(review("1", "s1"), review("2", "s2"))
        val repo = object : ProviderRepository by FakeProviderRepository(0) {
            override suspend fun reviews() = all
            override suspend fun reviewsOf(spaceId: String) = withContext(NonCancellable) { gate.await(); listOf(review("old", "s1")) }
        }
        val vm = ProviderViewModel(repo); advanceUntilIdle()
        vm.openReviews("s1"); runCurrent(); vm.showAllSpaceReviews(); runCurrent()
        gate.complete(Unit); advanceUntilIdle()
        assertEquals(all, vm.state.value.reviews); assertEquals(ReviewsFilter(), vm.state.value.reviewsFilter)
        assertFalse(vm.state.value.reviewsLoading); assertNull(vm.state.value.reviewsError)
    }

    @Test fun reviewChipReadsTheServerScopeAndRetainsAccountChoicesAndBadgeThroughEmptyResults() = runTest(dispatcher) {
        val all = listOf(review("1", "s1"), review("2", "s2"))
        val repo = Repo(emptyList(), all)
        val vm = ProviderViewModel(repo); advanceUntilIdle(); vm.openReviews(); advanceUntilIdle()
        val choices = vm.state.value.reviewSpaceChoices
        assertEquals(2, choices.size); assertEquals(2, vm.state.value.unrepliedReviews)
        vm.filterReviews(ReviewsFilter("s2")); advanceUntilIdle()
        assertEquals(listOf("s2"), repo.scopedReviewReads)
        assertEquals(listOf("2"), vm.state.value.reviews.map { it.id }); assertEquals(choices, vm.state.value.reviewSpaceChoices)
        vm.filterReviews(ReviewsFilter("empty")); advanceUntilIdle()
        assertTrue(vm.state.value.reviews.isEmpty()); assertEquals("empty", vm.state.value.reviewsFilter.spaceId)
        assertEquals(2, vm.state.value.unrepliedReviews)
        vm.showAllSpaceReviews(); advanceUntilIdle()
        assertEquals(all, vm.state.value.reviews); assertEquals(2, repo.wholeReviewReads)
    }
}

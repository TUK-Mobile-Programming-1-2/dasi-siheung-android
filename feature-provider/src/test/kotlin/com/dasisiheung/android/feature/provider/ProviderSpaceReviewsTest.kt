package com.dasisiheung.android.feature.provider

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

/** #99: received reviews of one space, filtered here on the review payload's spaceId (the list endpoint has no space filter). */
@OptIn(ExperimentalCoroutinesApi::class)
class ProviderSpaceReviewsTest {
    private val dispatcher = StandardTestDispatcher()
    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private fun review(id: String, space: String?) = ReceivedReview(id, "공간 $space", "작성자", 5, "좋아요", null, spaceId = space)

    @Test fun pinnedSpaceKeepsOnlyItsReviewsEvenWhenItIsTheOnlyOneOrHasNone() {
        val only = listOf(review("1", "s1"), review("2", "s1"))
        // Unpinned, a lone space counts as "all"; pinned to another space it must show nothing, never everyone's.
        assertEquals(2, only.filteredBy(ReviewsFilter("s2")).size)
        assertTrue(only.filteredBy(ReviewsFilter("s2", pinned = true)).isEmpty())
        val two = only + review("3", "s2") + review("4", null)
        assertEquals(listOf("3"), two.filteredBy(ReviewsFilter("s2", pinned = true)).map { it.id })
        assertEquals(listOf("1", "2"), two.filteredBy(ReviewsFilter("s1", pinned = true)).map { it.id })
    }

    @Test fun spaceCardOpensThatSpacesReviewsAndAllReviewsReleasesTheLimit() = runTest(dispatcher) {
        val repo = FakeProviderRepository(0).also { it.receivedReviews = listOf(review("1", "s1"), review("2", "s2")) }
        val vm = ProviderViewModel(repo); advanceUntilIdle()
        assertTrue(vm.openReviews("s2")); advanceUntilIdle()
        assertEquals(ReviewsFilter("s2", pinned = true), vm.state.value.reviewsFilter)
        vm.filterReviews(vm.state.value.reviewsFilter.copy(unrepliedOnly = true))
        vm.showAllSpaceReviews()
        assertEquals(ReviewsFilter(null, unrepliedOnly = true), vm.state.value.reviewsFilter)
        assertEquals(2, vm.state.value.reviews.filteredBy(vm.state.value.reviewsFilter).size)
        // The summary entry at the top still opens everything.
        vm.back(); assertTrue(vm.openReviews()); assertEquals(ReviewsFilter(), vm.state.value.reviewsFilter)
    }

    @Test fun spaceDetailMayOpenItsReviewsButOtherNonRootScreensMayNot() = runTest(dispatcher) {
        val vm = ProviderViewModel(FakeProviderRepository(0)); advanceUntilIdle()
        vm.openSpaceDetail("s1"); advanceUntilIdle()
        assertFalse(vm.openReviews())
        assertTrue(vm.openReviews("s1")); assertEquals(ProviderScreen.Reviews, vm.state.value.screen)
        assertTrue(vm.back()); assertEquals(ProviderScreen.SpaceInfo("s1"), vm.state.value.screen)
    }
}

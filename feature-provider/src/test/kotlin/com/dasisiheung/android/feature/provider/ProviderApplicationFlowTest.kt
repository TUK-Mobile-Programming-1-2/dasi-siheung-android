package com.dasisiheung.android.feature.provider

import java.time.LocalDate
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

/** #96: per-space received requests, opening a request from the pending list, and the offer history lines. */
@OptIn(ExperimentalCoroutinesApi::class)
class ProviderApplicationFlowTest {
    private val dispatcher = StandardTestDispatcher()
    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private val d = LocalDate.of(2026, 12, 1)

    private fun twoSpaceRepo() = FakeProviderRepository(0).also {
        it.requests = listOf(
            SpaceRequest("a1", "s1", "가", "전시", d, d, 1_000, "p"),
            SpaceRequest("b1", "s2", "나", "전시", d, d, 1_000, "p"),
        )
    }

    @Test fun spaceCardShowsOnlyThatSpacesRequestsAndAllSpacesRestoresThem() = runTest(dispatcher) {
        val vm = ProviderViewModel(twoSpaceRepo()); advanceUntilIdle()
        vm.showPendingRequests("s2")
        assertEquals(listOf<ProviderScreen>(ProviderScreen.Requests(RequestStatus.Pending, "s2")), vm.state.value.stack)
        // A tab change keeps the space limit; clearing it keeps the tab.
        vm.selectRequestTab(RequestStatus.Approved)
        assertEquals("s2", (vm.state.value.screen as ProviderScreen.Requests).spaceId)
        vm.showAllSpaceRequests()
        assertEquals(listOf<ProviderScreen>(ProviderScreen.Requests(RequestStatus.Approved, null)), vm.state.value.stack)
    }

    @Test fun reviewShortcutWithoutSpaceStillListsEverySpace() = runTest(dispatcher) {
        val vm = ProviderViewModel(twoSpaceRepo()); advanceUntilIdle()
        vm.showPendingRequests()
        assertEquals(ProviderScreen.Requests(RequestStatus.Pending, null), vm.state.value.screen)
    }

    @Test fun pendingListRowOpensTheRequestDetailAndBackReturnsHome() = runTest(dispatcher) {
        val vm = ProviderViewModel(twoSpaceRepo()); advanceUntilIdle()
        vm.selectMySpaceFilter(MySpaceFilter.PendingRequests)
        vm.open(ProviderScreen.Review("b1")); advanceUntilIdle()
        assertEquals(ProviderScreen.Review("b1"), vm.state.value.screen)
        assertTrue(vm.back())
        assertEquals(ProviderScreen.Home, vm.state.value.screen)
        assertEquals(MySpaceFilter.PendingRequests, vm.state.value.mySpaceFilter)
    }

    @Test fun offerHistoryIsOldestFirstWithSideAmountAndAgreement() {
        val rows = listOf(
            OfferEntry("2", "PROVIDER", "제공자", 90_000, "조정했어요", "2026-11-16T14:30:00", "2026-11-16T15:00:00"),
            OfferEntry("1", "APPLICANT", "이이용", 80_000, null, "2026-11-15T09:05:00"),
            OfferEntry("3", null, null, null, null),
        ).historyRows()
        // Missing timestamps sort first (stable), then 11.15, then 11.16.
        assertEquals(listOf("신청자", "이이용", "내 제안"), rows.map { it.who })
        val first = rows.first { it.who == "이이용" }
        assertEquals("80,000원", first.amount); assertEquals("11.15 09:05", first.at); assertFalse(first.fromProvider); assertFalse(first.accepted)
        val mine = rows.first { it.fromProvider }
        assertEquals("90,000원", mine.amount); assertTrue(mine.accepted); assertEquals("조정했어요", mine.message)
        assertEquals("", rows.first { it.who == "신청자" }.at)
    }
}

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

    private val d = providerToday().plusDays(1)

    private fun twoSpaceRepo() = FakeProviderRepository(0).also {
        it.requests = listOf(
            SpaceRequest("a1", "s1", "가", "전시", d, d, 1_000, "p"),
            SpaceRequest("b1", "s2", "나", "전시", d, d, 1_000, "p"),
        )
    }

    @Test fun expiredPendingRequestsAreClosedWhileConfirmedBookingsKeepTheirDates() {
        val today = LocalDate.of(2027, 1, 1)
        val request = SpaceRequest("1", "s1", "가", "전시", today.minusDays(1), today.plusDays(1), 1_000, null)
        assertEquals(RequestStatus.Closed, request.displayStatus(today))
        assertEquals(RequestStatus.Pending, request.copy(start = today).displayStatus(today))
        assertFalse(request.isBookedOn(today))

        val booking = request.copy(status = RequestStatus.Approved)
        assertEquals(RequestStatus.Approved, booking.displayStatus(today))
        assertTrue(booking.isBookedOn(booking.start))
        assertTrue(booking.isBookedOn(booking.end))
        assertFalse(booking.isBookedOn(booking.end.plusDays(1)))
        assertFalse(booking.copy(status = RequestStatus.Cancelled).isBookedOn(today))
    }

    @Test fun openingABookingThatWasCancelledRemovesItFromTheCalendar() = runTest(dispatcher) {
        val repo = twoSpaceRepo()
        val booking = repo.requests.first().copy(status = RequestStatus.Approved, plan = null)
        repo.requests = listOf(booking)
        val vm = ProviderViewModel(repo)
        advanceUntilIdle()
        vm.showPendingRequests()
        vm.selectRequestTab(RequestStatus.Approved)
        assertTrue(vm.state.value.requests.single().isBookedOn(d))

        repo.requests = listOf(booking.copy(status = RequestStatus.Cancelled, statusReason = "일정 변경"))
        vm.open(ProviderScreen.Review(booking.id))
        advanceUntilIdle()

        assertEquals(RequestStatus.Cancelled, vm.state.value.requests.single().status)
        assertEquals("일정 변경", vm.state.value.requests.single().statusReason)
        assertTrue(vm.back())
        assertFalse(vm.state.value.requests.single().isBookedOn(d))
    }

    @Test fun refreshingTheCalendarReadsChangesFromTheServer() = runTest(dispatcher) {
        val repo = twoSpaceRepo()
        val vm = ProviderViewModel(repo)
        advanceUntilIdle()
        vm.showPendingRequests()
        vm.selectRequestTab(RequestStatus.Approved)
        assertEquals(0, vm.state.value.requests.count { it.isBookedOn(d) })

        repo.requests = repo.requests.map { it.copy(status = RequestStatus.Approved) }
        vm.retryRequests()
        advanceUntilIdle()
        assertEquals(2, vm.state.value.requests.count { it.isBookedOn(d) })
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
        vm.openPendingRequest("b1"); advanceUntilIdle()
        assertEquals(ProviderScreen.Review("b1"), vm.state.value.screen)
        assertTrue(vm.back())
        assertEquals(ProviderScreen.Home, vm.state.value.screen)
        assertEquals(MySpaceFilter.PendingRequests, vm.state.value.mySpaceFilter)
    }

    @Test fun pendingGroupAndRowActionExcludeTerminalOrMissingRequests() = runTest(dispatcher) {
        val repo = twoSpaceRepo()
        val yesterday = providerToday().minusDays(1)
        repo.requests = repo.requests + reqTerminal() +
            reqTerminal().copy(id = "expired", status = RequestStatus.Pending, start = yesterday, end = yesterday)
        val vm = ProviderViewModel(repo); advanceUntilIdle()
        val groups = vm.state.value.requests.pendingBySpace()
        assertEquals(listOf("a1", "b1"), groups.values.flatten().map { it.id })
        vm.selectMySpaceFilter(MySpaceFilter.PendingRequests)
        vm.openPendingRequest("done"); vm.openPendingRequest("missing"); vm.openPendingRequest("expired")
        assertEquals(ProviderScreen.Home, vm.state.value.screen)
        vm.openPendingRequest(groups.getValue("s2").single().id); advanceUntilIdle()
        assertEquals(ProviderScreen.Review("b1"), vm.state.value.screen)
        assertEquals("나", vm.state.value.requests.single { it.id == "b1" }.applicant)
        assertTrue(vm.back()); assertEquals(MySpaceFilter.PendingRequests, vm.state.value.mySpaceFilter)
    }

    private fun reqTerminal() = SpaceRequest("done", "s1", "완료", "전시", d, d, 1_000, "p", status = RequestStatus.Approved)

    @Test fun offerHistoryIsOldestFirstWithSideAmountAndAgreement() {
        val rows = listOf(
            OfferEntry("2", "PROVIDER", "제공자", 90_000, "조정했어요", "2026-11-16T14:30:00", "2026-11-16T15:00:00"),
            OfferEntry("1", "APPLICANT", "이이용", 80_000, null, "2026-11-15T09:05:00"),
            OfferEntry("3", "ADMIN", "이름", null, null),
        ).historyRows()
        // Missing timestamps sort first (stable), then 11.15, then 11.16.
        assertEquals(listOf("제안자 확인 필요", "이이용", "내 제안"), rows.map { it.who })
        assertEquals(null, rows[0].fromProvider)
        val first = rows.first { it.who == "이이용" }
        assertEquals("80,000원", first.amount); assertEquals("11.15 09:05", first.at); assertEquals(false, first.fromProvider); assertFalse(first.accepted)
        val mine = rows.first { it.fromProvider == true }
        assertEquals("90,000원", mine.amount); assertTrue(mine.accepted); assertEquals("조정했어요", mine.message)
        assertEquals("", rows[0].at)
    }

    @Test fun availableDatesCollapseIntoContiguousRanges() {
        val today = LocalDate.of(2026, 11, 16)
        assertEquals(listOf("11/20~11/25", "11/30", "12/2~12/3"),
            availableDateRanges(today = today, dates = listOf("2026-12-03", "2026-11-21", "2026-11-20", "2026-11-22", "2026-11-23", "2026-11-24", "2026-11-25", "2026-11-30", "2026-12-02", "2026-11-21")))
        assertEquals(emptyList<String>(), availableDateRanges(emptyList(), today))
        // Month and year boundaries stay contiguous; any date outside the current year shows its year; unreadable text is kept.
        assertEquals(listOf("2025/12/30~2026/1/2", "x"), availableDateRanges(listOf("2025-12-30", "2025-12-31", "2026-01-01", "2026-01-02", "x"), today))
        assertEquals(listOf("2027/1/5~2027/1/6"), availableDateRanges(listOf("2027-01-05", "2027-01-06"), today))
        assertEquals(listOf("1/5"), availableDateRanges(listOf("2027-01-05"), LocalDate.of(2027, 3, 1)))
    }

    @Test fun zoomStaysInRangeAndPanStopsAtThePhotoEdge() {
        val box = androidx.compose.ui.unit.IntSize(1000, 500)
        val zero = androidx.compose.ui.geometry.Offset.Zero
        assertEquals(1f to zero, zoomStep(1f, zero, 0.5f, androidx.compose.ui.geometry.Offset(30f, 30f), box))
        assertEquals(4f, zoomStep(2f, zero, 10f, zero, box).first)
        val (s, o) = zoomStep(2f, zero, 1f, androidx.compose.ui.geometry.Offset(900f, -900f), box)
        assertEquals(2f, s); assertEquals(androidx.compose.ui.geometry.Offset(500f, -250f), o)
    }
}

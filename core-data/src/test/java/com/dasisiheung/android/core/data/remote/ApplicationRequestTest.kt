package com.dasisiheung.android.core.data.remote

import com.dasisiheung.android.core.data.explore.ApplicationDraft
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ApplicationRequestTest {
    private val start = LocalDate.of(2026, 11, 22)
    private val end = start.plusDays(1)
    private val draft = ApplicationDraft(spaceId = "42", people = 250, purpose = "Workshop", price = "1,200")

    @Test
    fun createsRequestWithCapacityAndOfferFromTheSpace() {
        val space = SpaceDetailDto(id = 42, maxCapacity = 10, dailyPrice = 1_000)
        val request = buildApplicationRequest(space, draft, 42, start, end)

        assertEquals(42L, request.spaceId)
        assertEquals(ActivityType.POPUP_STORE, request.activityType)
        assertEquals(10, request.headcount)
        assertEquals(1_200, request.offerAmount)
        assertEquals(start.toString(), request.startDate)
        assertEquals(end.toString(), request.endDate)
    }

    @Test
    fun rejectsAClosedDayBeforeAnInvalidOffer() {
        val space = SpaceDetailDto(id = 42, availableDates = listOf(start.toString()), dailyPrice = 100)
        val error = assertThrows(ApiException::class.java) {
            buildApplicationRequest(space, draft, 42, start, end)
        }

        assertEquals(409, error.httpStatus)
        assertEquals("PERIOD_NOT_AVAILABLE", error.code)
    }

    @Test
    fun rejectsAnOfferAboveTheTotalListPrice() {
        val space = SpaceDetailDto(id = 42, dailyPrice = 100)
        val error = assertThrows(ApiException::class.java) {
            buildApplicationRequest(space, draft, 42, start, end)
        }

        assertEquals(400, error.httpStatus)
        assertEquals("INVALID_OFFER_PRICE", error.code)
    }
}

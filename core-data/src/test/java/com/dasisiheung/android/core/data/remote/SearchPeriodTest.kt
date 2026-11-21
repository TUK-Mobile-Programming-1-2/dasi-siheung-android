package com.dasisiheung.android.core.data.remote

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SearchPeriodTest {
    private val today = LocalDate.parse("2026-11-21")
    private fun d(s: String) = LocalDate.parse(s)

    @Test fun periodInsideTheServerWindowIsSent() {
        assertEquals(today to today.plusDays(2), searchablePeriod(today to today.plusDays(2), today))
        assertEquals(today.plusDays(88) to today.plusDays(90), searchablePeriod(today.plusDays(88) to today.plusDays(90), today))
    }

    @Test fun periodsTheServerRejectsAreDroppedInsteadOfFailingTheWholeSearch() {
        assertNull(searchablePeriod(d("2026-11-14") to d("2026-11-16"), today)) // stale default from days ago
        assertNull(searchablePeriod(today.plusDays(89) to today.plusDays(91), today)) // ends past 90 days
        assertNull(searchablePeriod(d("2027-03-01") to d("2027-03-03"), today)) // picked 4 months ahead
        assertNull(searchablePeriod(today.plusDays(3) to today.plusDays(1), today)) // reversed
    }
}

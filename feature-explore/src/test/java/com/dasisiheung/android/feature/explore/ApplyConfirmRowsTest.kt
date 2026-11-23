package com.dasisiheung.android.feature.explore

import com.dasisiheung.android.core.data.explore.ApplicationDraft
import org.junit.Assert.assertEquals
import org.junit.Test

class ApplyConfirmRowsTest {
    @Test
    fun `shows the concurrent headcount in people`() {
        val draft = ApplicationDraft(spaceId = "1", people = 4)

        assertEquals(listOf("동시 이용 인원" to "4명"), applyConfirmAttendanceRows(draft))
    }

    @Test
    fun `omits expected visitors when the input is whitespace`() {
        val draft = ApplicationDraft(spaceId = "1", visitors = " \t ")

        assertEquals(listOf("동시 이용 인원" to "1명"), applyConfirmAttendanceRows(draft))
    }

    @Test
    fun `shows the expected visitors text as entered`() {
        val visitors = " 하루 평균 50명 "
        val draft = ApplicationDraft(spaceId = "1", people = 3, visitors = visitors)

        assertEquals(
            listOf("동시 이용 인원" to "3명", "예상 방문 인원" to visitors),
            applyConfirmAttendanceRows(draft),
        )
    }
}

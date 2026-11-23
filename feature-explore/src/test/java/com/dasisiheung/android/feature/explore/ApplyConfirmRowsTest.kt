package com.dasisiheung.android.feature.explore

import com.dasisiheung.android.core.data.explore.ApplicationDraft
import org.junit.Assert.assertEquals
import org.junit.Test

class ApplyConfirmRowsTest {
    @Test
    fun `shows the concurrent headcount in people`() {
        val draft = ApplicationDraft(spaceId = "1", people = 4)

        assertEquals(listOf("동시 이용 인원" to "4명"), applyConfirmAttendanceRows(draft, capacity = 8))
    }

    @Test
    fun `limits the headcount to the space capacity and the submission maximum`() {
        val draft = ApplicationDraft(spaceId = "1", people = 300)

        assertEquals(listOf("동시 이용 인원" to "40명"), applyConfirmAttendanceRows(draft, capacity = 40))
        assertEquals(listOf("동시 이용 인원" to "200명"), applyConfirmAttendanceRows(draft, capacity = 250))
    }

    @Test
    fun `shows at least one person with or without a known capacity`() {
        val draft = ApplicationDraft(spaceId = "1", people = 0)

        assertEquals(listOf("동시 이용 인원" to "1명"), applyConfirmAttendanceRows(draft, capacity = 8))
        assertEquals(listOf("동시 이용 인원" to "1명"), applyConfirmAttendanceRows(draft.copy(people = -1), capacity = null))
    }

    @Test
    fun `caps the headcount at 200 as submitted when the capacity is unknown`() {
        val draft = ApplicationDraft(spaceId = "1", people = 205)

        assertEquals(listOf("동시 이용 인원" to "200명"), applyConfirmAttendanceRows(draft, capacity = null))
        assertEquals(listOf("동시 이용 인원" to "200명"), applyConfirmAttendanceRows(draft, capacity = 0))
        assertEquals(listOf("동시 이용 인원" to "150명"), applyConfirmAttendanceRows(draft.copy(people = 150), capacity = null))
    }

    @Test
    fun `keeps a headcount exactly at the capacity and at the 200 cap`() {
        assertEquals(listOf("동시 이용 인원" to "40명"), applyConfirmAttendanceRows(ApplicationDraft(spaceId = "1", people = 40), capacity = 40))
        assertEquals(listOf("동시 이용 인원" to "200명"), applyConfirmAttendanceRows(ApplicationDraft(spaceId = "1", people = 200), capacity = 200))
    }

    @Test
    fun `omits expected visitors when the input is whitespace`() {
        val draft = ApplicationDraft(spaceId = "1", visitors = " \t ")

        assertEquals(listOf("동시 이용 인원" to "1명"), applyConfirmAttendanceRows(draft, capacity = null))
    }

    @Test
    fun `omits expected visitors when the input contains only ideographic spaces`() {
        val draft = ApplicationDraft(spaceId = "1", visitors = "\u3000\u3000")

        assertEquals(listOf("동시 이용 인원" to "1명"), applyConfirmAttendanceRows(draft, capacity = null))
    }

    @Test
    fun `trims whitespace from the expected visitors text`() {
        val visitors = " 하루 평균 50명 "
        val draft = ApplicationDraft(spaceId = "1", people = 3, visitors = visitors)

        assertEquals(
            listOf("동시 이용 인원" to "3명", "예상 방문 인원" to "하루 평균 50명"),
            applyConfirmAttendanceRows(draft, capacity = null),
        )
    }
}

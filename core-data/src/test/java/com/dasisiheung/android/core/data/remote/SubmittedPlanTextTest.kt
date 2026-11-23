package com.dasisiheung.android.core.data.remote

import com.dasisiheung.android.core.data.explore.ApplicationDraft
import com.dasisiheung.android.core.data.explore.SUBMITTED_PLAN_MAX
import com.dasisiheung.android.core.data.explore.submittedPlanText
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class SubmittedPlanTextTest {
    private val date = LocalDate.of(2026, 12, 1)
    private val draft = ApplicationDraft(
        spaceId = "42",
        purpose = "활동 목적",
        plan = "활동 계획",
        visitors = " 하루 평균 50명 ",
        equipment = " 접이식 의자 ",
        price = " 1,000 ",
    )

    @Test
    fun requestKeepsEquipmentInPlanWhenThereIsNoOffer() {
        val space = SpaceDetailDto(id = 42, dailyPrice = 2_000, priceNegotiable = false)
        val request = buildApplicationRequest(space, draft, 42, date, date)

        assertEquals("활동 계획\n예상 방문객: 하루 평균 50명\n필요 비품: 접이식 의자", request.plan)
        assertEquals(submittedPlanText(draft, negotiable = false), request.plan)
    }

    @Test
    fun requestMovesEquipmentToOfferMessageWhenThereIsAnOffer() {
        val space = SpaceDetailDto(id = 42, dailyPrice = 2_000, priceNegotiable = true)
        val request = buildApplicationRequest(space, draft, 42, date, date)

        assertEquals("활동 계획\n예상 방문객: 하루 평균 50명", request.plan)
        assertEquals(submittedPlanText(draft, negotiable = true), request.plan)
        assertEquals("필요 비품: 접이식 의자", request.offerMessage)
    }

    @Test
    fun emptyPlanFallsBackToPurposeAndBlankExtrasAreOmitted() {
        val empty = draft.copy(plan = " ", visitors = " \t", equipment = " ")
        val space = SpaceDetailDto(id = 42)
        val request = buildApplicationRequest(space, empty, 42, date, date)

        assertEquals("활동 목적", request.plan)
        assertEquals(submittedPlanText(empty, negotiable = false), request.plan)
    }

    @Test
    fun requestStillCapsPlanAtServerLimit() {
        val over = draft.copy(plan = "가".repeat(SUBMITTED_PLAN_MAX))
        val space = SpaceDetailDto(id = 42)
        val request = buildApplicationRequest(space, over, 42, date, date)

        assertEquals(over.plan, request.plan)
        assertEquals(submittedPlanText(over, negotiable = false).take(SUBMITTED_PLAN_MAX), request.plan)
    }
}

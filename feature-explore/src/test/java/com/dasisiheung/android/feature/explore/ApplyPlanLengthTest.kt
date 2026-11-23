package com.dasisiheung.android.feature.explore

import com.dasisiheung.android.core.data.explore.ApplicationDraft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ApplyPlanLengthTest {
    private val draft = ApplicationDraft(
        spaceId = "42",
        noticeChecked = true,
        purpose = "활동 목적",
        visitors = " 하루 평균 50명 ",
    )

    @Test
    fun allowsCombinedLengthUpToAndIncludingLimit() {
        val maxPlanLength = PLAN_MAX - "\n예상 방문객: 하루 평균 50명".length
        for (length in (maxPlanLength - 1)..maxPlanLength) {
            assertTrue(formErrors(draft.copy(plan = "가".repeat(length)), negotiable = false).isEmpty())
        }
        val over = draft.copy(plan = "가".repeat(maxPlanLength + 1))
        assertEquals(
            "활동 계획서와 예상 방문 인원을 합쳐 2,000자까지 쓸 수 있어요",
            formErrors(over, negotiable = false)["plan"],
        )
    }

    @Test
    fun blankPlanErrorTakesPriorityOverLength() {
        val blank = draft.copy(plan = " ", purpose = "가".repeat(PLAN_MAX))
        assertEquals("활동 계획서를 적어 주세요", formErrors(blank, negotiable = false)["plan"])
    }

    @Test
    fun whitespaceOnlyVisitorsDoNotCountTowardLimit() {
        val fullPlan = draft.copy(plan = "가".repeat(PLAN_MAX), visitors = " \t\n ")
        assertTrue(formErrors(fullPlan, negotiable = false).isEmpty())
    }

    @Test
    fun planOnlyErrorOmitsVisitorsAndEquipment() {
        val over = draft.copy(
            plan = "가".repeat(PLAN_MAX + 1),
            visitors = " \t",
            equipment = "접이식 의자",
            price = "1,000",
        )
        assertEquals(
            "활동 계획서는 2,000자까지 쓸 수 있어요",
            formErrors(over, negotiable = true, maxTotalPrice = 2_000)["plan"],
        )
    }

    @Test
    fun equipmentOnlyErrorOmitsVisitors() {
        val over = draft.copy(plan = "가".repeat(PLAN_MAX), visitors = "", equipment = "접이식 의자")
        assertEquals(
            "활동 계획서와 추가 비품을 합쳐 2,000자까지 쓸 수 있어요",
            formErrors(over, negotiable = false)["plan"],
        )
    }

    @Test
    fun equipmentCountsOnlyWhenItIsSentInPlan() {
        val maxPlanLength = PLAN_MAX - "\n예상 방문객: 하루 평균 50명".length
        val withEquipment = draft.copy(plan = "가".repeat(maxPlanLength), equipment = "접이식 의자", price = "1,000")

        assertEquals(
            "활동 계획서와 예상 방문 인원, 추가 비품을 합쳐 2,000자까지 쓸 수 있어요",
            formErrors(withEquipment, negotiable = false)["plan"],
        )
        assertTrue(formErrors(withEquipment, negotiable = true, maxTotalPrice = 2_000).isEmpty())
    }
}

package com.dasisiheung.android.feature.explore

import com.dasisiheung.android.core.data.explore.ApplicationDraft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** 신청서 필수 항목: 가격 협의를 받지 않는 공간은 희망 대관료를 받지 않는다. */
class ApplyFormTest {
    private val filled = ApplicationDraft(
        spaceId = "1",
        start = LocalDate.of(2026, 12, 1),
        end = LocalDate.of(2026, 12, 2),
        noticeChecked = true,
        purpose = "팝업",
        plan = "계획",
    )

    @Test
    fun `협의 가능한 공간은 희망 대관료가 필수다`() {
        assertEquals(setOf("price"), formErrors(filled, negotiable = true).keys)
        assertTrue(formErrors(filled.copy(price = "50000"), negotiable = true).isEmpty())
        assertTrue(formErrors(filled.copy(price = "50,000"), negotiable = true, maxTotalPrice = 60_000).isEmpty())
    }

    @Test
    fun `0원이거나 등록가 합계를 넘은 희망 대관료는 오류로 표시한다`() {
        assertEquals("1원 이상의 금액을 적어 주세요", formErrors(filled.copy(price = "0"), negotiable = true)["price"])
        val over = formErrors(filled.copy(price = "70000"), negotiable = true, maxTotalPrice = 60_000)["price"]
        assertTrue(over?.contains("이하") == true)
    }

    @Test
    fun `협의 불가 공간은 희망 대관료 없이 신청할 수 있다`() {
        assertTrue(formErrors(filled, negotiable = false).isEmpty())
    }
}

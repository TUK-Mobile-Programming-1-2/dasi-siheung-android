package com.dasisiheung.android.feature.explore

import com.dasisiheung.android.core.data.explore.ApplicationDraft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 신청서 필수 항목: 가격 협의를 받지 않는 공간은 희망 대관료를 받지 않는다. */
class ApplyFormTest {
    private val filled = ApplicationDraft(spaceId = "1", noticeChecked = true, purpose = "팝업", plan = "계획")

    @Test
    fun `협의 가능한 공간은 희망 대관료가 필수다`() {
        assertEquals(setOf("price"), formErrors(filled, negotiable = true).keys)
        assertTrue(formErrors(filled.copy(price = "50000"), negotiable = true).isEmpty())
    }

    @Test
    fun `협의 불가 공간은 희망 대관료 없이 신청할 수 있다`() {
        assertTrue(formErrors(filled, negotiable = false).isEmpty())
    }
}

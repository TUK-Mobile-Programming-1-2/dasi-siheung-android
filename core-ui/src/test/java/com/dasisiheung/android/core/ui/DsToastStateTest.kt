package com.dasisiheung.android.core.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class DsToastStateTest {
    @Test fun defaultsToSuccess() {
        val s = DsToastState()
        s.show("저장했어요")
        assertEquals("저장했어요", s.message)
        assertEquals(DsToastTone.Success, s.tone)
    }

    @Test fun errorToneIsKeptAndResetByNextShow() {
        val s = DsToastState()
        s.show("실패했어요", DsToastTone.Error)
        assertEquals(DsToastTone.Error, s.tone)
        s.show("됐어요")
        assertEquals(DsToastTone.Success, s.tone)
    }
}

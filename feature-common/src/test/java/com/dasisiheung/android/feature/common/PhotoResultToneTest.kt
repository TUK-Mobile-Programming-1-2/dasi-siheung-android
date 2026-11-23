package com.dasisiheung.android.feature.common

import com.dasisiheung.android.core.ui.DsToastTone
import org.junit.Assert.assertEquals
import org.junit.Test

class PhotoResultToneTest {
    @Test fun successTextsAreSuccess() {
        assertEquals(DsToastTone.Success, photoResultTone(PHOTO_CHANGED))
        assertEquals(DsToastTone.Success, photoResultTone(PHOTO_REMOVED))
    }

    @Test fun failureAndLimitTextsAreError() {
        listOf(PHOTO_CHANGE_FAILED, PHOTO_REMOVE_FAILED, PHOTO_LIMITS).forEach {
            assertEquals(DsToastTone.Error, photoResultTone(it))
        }
    }
}

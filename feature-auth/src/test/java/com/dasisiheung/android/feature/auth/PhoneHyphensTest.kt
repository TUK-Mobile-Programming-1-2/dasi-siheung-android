package com.dasisiheung.android.feature.auth

import androidx.compose.ui.text.AnnotatedString
import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneHyphensTest {
    private fun t(digits: String) = PhoneHyphens.filter(AnnotatedString(digits))

    @Test fun formatsAndMapsCursorPastHyphens() {
        val r = t("01012345678")
        assertEquals("010-1234-5678", r.text.text)
        assertEquals(13, r.offsetMapping.originalToTransformed(11))
        assertEquals(3, r.offsetMapping.originalToTransformed(3))
        assertEquals(5, r.offsetMapping.originalToTransformed(4))
        assertEquals(11, r.offsetMapping.transformedToOriginal(13))
        assertEquals(3, r.offsetMapping.transformedToOriginal(4)) // on the hyphen -> before next digit
    }

    @Test fun partialInputMapsEveryOffset() {
        for (d in listOf("", "010", "0101", "0101234", "01012345", "0111234567", "01012345678")) {
            val r = t(d)
            for (i in 0..d.length) assertEquals(i, r.offsetMapping.transformedToOriginal(r.offsetMapping.originalToTransformed(i)))
        }
    }
}

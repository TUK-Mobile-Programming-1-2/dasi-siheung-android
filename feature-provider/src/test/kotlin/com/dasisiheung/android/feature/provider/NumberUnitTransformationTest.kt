package com.dasisiheung.android.feature.provider

import androidx.compose.ui.text.AnnotatedString
import com.dasisiheung.android.core.ui.NumberUnitTransformation
import org.junit.Assert.assertEquals
import org.junit.Test

class NumberUnitTransformationTest {
    @Test fun groupsThousandsAndAppendsUnit() {
        val t = NumberUnitTransformation("원", grouped = true)
        assertEquals("30,000원", t.filter(AnnotatedString("30000")).text.text)
        assertEquals("1,234,567원", t.filter(AnnotatedString("1234567")).text.text)
        assertEquals("999원", t.filter(AnnotatedString("999")).text.text)
        assertEquals("", t.filter(AnnotatedString("")).text.text)
        assertEquals("80㎡", NumberUnitTransformation("㎡").filter(AnnotatedString("80")).text.text)
    }

    @Test fun cursorMappingRoundTrips() {
        val t = NumberUnitTransformation("원", grouped = true)
        for (d in listOf("1", "1234", "30000", "1234567")) {
            val m = t.filter(AnnotatedString(d)).offsetMapping
            for (i in 0..d.length) assertEquals(i, m.transformedToOriginal(m.originalToTransformed(i)))
            assertEquals(d.length, m.transformedToOriginal(d.length + (d.length - 1) / 3 + 1)) // past the unit
        }
    }
}

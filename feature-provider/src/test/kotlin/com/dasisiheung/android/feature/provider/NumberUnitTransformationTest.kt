package com.dasisiheung.android.feature.provider

import androidx.compose.ui.text.AnnotatedString
import com.dasisiheung.android.core.ui.NumberUnitTransformation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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

    /** Exact copy of the pre-2026-11-01 algorithm: the oracle for output and cursor behaviour. */
    private fun reference(d: String, unit: String, grouped: Boolean): Triple<String, (Int) -> Int, (Int) -> Int> {
        val n = d.length
        fun commas(i: Int) = if (grouped) (1..minOf(i, n - 1)).count { (n - it) % 3 == 0 } else 0
        if (d.isEmpty()) return Triple(d, { it }, { it })
        val body = buildString { d.forEachIndexed { i, ch -> if (i > 0 && commas(i) > commas(i - 1)) append(','); append(ch) } }
        return Triple(body + unit, { o -> o + commas(o) }, { t -> (0..n).last { it + commas(it) <= t } })
    }

    @Test fun matchesTheReferenceForEveryLengthAndOffset() {
        for (grouped in listOf(true, false)) for (unit in listOf("원", "")) for (n in 0..13) {
            val d = "1234567890123".take(n)
            val actual = NumberUnitTransformation(unit, grouped).filter(AnnotatedString(d))
            val (text, toT, toO) = reference(d, unit, grouped)
            assertEquals("$d/$grouped", text, actual.text.text)
            for (o in 0..n) assertEquals("o2t $d/$grouped@$o", toT(o), actual.offsetMapping.originalToTransformed(o))
            for (t in 0..text.length) assertEquals("t2o $d/$grouped@$t", toO(t), actual.offsetMapping.transformedToOriginal(t))
        }
    }

    @Test fun cursorBoundariesAroundCommas() {
        val m = NumberUnitTransformation("원", grouped = true).filter(AnnotatedString("1234567")).offsetMapping // "1,234,567원"
        assertEquals(listOf(0, 2, 3, 4, 6, 7, 8, 9), (0..7).map(m::originalToTransformed))
        assertEquals(listOf(0, 0, 1, 2, 3, 3, 4, 5, 6, 7, 7), (0..10).map(m::transformedToOriginal)) // a comma maps back to its left digit
    }

    /** F12 / provider R-1: 30,000 pasted digits used to cost ~1e9 predicate evaluations per pass.
     * Audit S3: the budget is a deterministic operation count through the `step` seam, not wall-clock time. */
    @Test fun largeInputStaysWithinBudget() {
        fun run(n: Int): Long {
            var steps = 0L
            val t = NumberUnitTransformation("원", grouped = true) { steps++ }.filter(AnnotatedString("9".repeat(n)))
            val len = t.text.text.length
            assertEquals(n + (n - 1) / 3 + 1, len)
            for (o in listOf(0, 1, n / 2, n - 1, n)) assertEquals(o, t.offsetMapping.transformedToOriginal(t.offsetMapping.originalToTransformed(o)))
            assertEquals(n, t.offsetMapping.transformedToOriginal(len))
            return steps
        }
        val small = run(3_000); val large = run(30_000)
        assertTrue("30,000 digits took $large steps", large <= 3L * 30_000) // linear: a few steps per digit
        assertTrue("10x input cost ${large.toDouble() / small}x", large <= 12 * small) // not quadratic (~100x)
    }
}

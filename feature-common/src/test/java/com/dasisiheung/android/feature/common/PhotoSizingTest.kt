package com.dasisiheung.android.feature.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Codex F4: the decoded size is bounded by output pixels and long edge, whatever the aspect ratio. */
class PhotoSizingTest {
    /** Native scaled decoders (e.g. JPEG) round dimensions UP: ceil(w / s), at least 1, in Long. */
    private fun side(n: Int, s: Int) = ((n.toLong() + s - 1) / s).coerceAtLeast(1)
    private fun decoded(w: Int, h: Int, s: Int) = side(w, s) * side(h, s)

    private fun assertBounded(w: Int, h: Int, target: Int) {
        val s = thumbnailSampleSize(w, h, target)
        assertNotNull("${w}x$h", s)
        s!!
        assertTrue("power of two: $s", s >= 1 && (s and (s - 1)) == 0)
        assertTrue("pixels ${w}x$h/$s", decoded(w, h, s) <= THUMB_MAX_PIXELS)
        assertTrue("edge ${w}x$h/$s", maxOf(side(w, s), side(h, s)) <= THUMB_MAX_EDGE)
    }

    @Test fun theReviewedPanoramaIsBounded() {
        // review example: 40,000 x 400 at target 312 used to give inSampleSize=1 (16 million pixels)
        assertBounded(40_000, 400, 312)
        assertTrue(thumbnailSampleSize(40_000, 400, 312)!! > 1)
    }

    @Test fun extremeAspectRatiosAndHugeBitmapsStayWithinBudget() {
        for ((w, h) in listOf(400 to 40_000, 100_000 to 10, 10 to 100_000, 12_000 to 9_000, 8_000 to 8_000, 1 to 1, 20_000 to 1, 4_000 to 3_000)) {
            for (target in listOf(96, 312, 600)) assertBounded(w, h, target)
        }
    }

    @Test fun ordinaryPhotosKeepTheirUsualSampling() {
        assertEquals(1, thumbnailSampleSize(640, 480, 312)) // already small
        assertEquals(8, thumbnailSampleSize(4_000, 3_000, 312)) // usual "both edges stay >= target" rule (500x375)
        assertEquals(thumbnailSampleSize(3_000, 4_000, 312), thumbnailSampleSize(4_000, 3_000, 312)) // portrait = landscape
    }

    @Test fun samplingNeverGrowsWithASmallerBitmap() {
        val small = thumbnailSampleSize(2_000, 1_500, 312)!!
        val big = thumbnailSampleSize(8_000, 6_000, 312)!!
        assertTrue(big >= small)
    }

    @Test fun invalidOrExcessiveBoundsAreRejected() {
        for ((w, h) in listOf(0 to 100, 100 to 0, -1 to 5, 5 to -1, 0 to 0, THUMB_MAX_SOURCE_EDGE + 1 to 10, 10 to THUMB_MAX_SOURCE_EDGE + 1, Int.MAX_VALUE to Int.MAX_VALUE)) {
            assertNull("${w}x$h", thumbnailSampleSize(w, h, 312))
        }
        assertNull(thumbnailSampleSize(100, 100, 0))
        assertNull(thumbnailSampleSize(100, 100, -5))
    }

    @Test fun ceilRoundingNearThePixelBudgetIsRespected() {
        // review: floor says 632x632 = 399,424 at sample 2, but a JPEG scaled by 2 is 633x633 = 400,689 > 400,000
        val s = thumbnailSampleSize(1_265, 1_265, 416)!!
        assertTrue("sample $s", s >= 4)
        assertTrue(decoded(1_265, 1_265, s) <= THUMB_MAX_PIXELS)
        assertEquals(400_689L, decoded(1_265, 1_265, 2)) // the independent arithmetic behind the case
    }

    @Test fun ceilRoundingNearTheEdgeBudgetIsRespected() {
        // review: floor says 2,048 at sample 2, but ceil(4,097 / 2) = 2,049 > 2,048
        val s = thumbnailSampleSize(4_097, 97, 312)!!
        assertTrue("sample $s", s >= 4)
        assertTrue(side(4_097, s) <= THUMB_MAX_EDGE)
        assertEquals(2_049L, side(4_097, 2))
    }

    @Test fun everyBoundaryNeighbourhoodStaysInsideTheBudget() {
        for (w in listOf(1_263, 1_264, 1_265, 1_266, 4_095, 4_096, 4_097, 4_098, 8_191, 8_193)) {
            for (h in listOf(1, 49, 97, 1_265, 4_097)) for (target in listOf(96, 312, 416, 600)) assertBounded(w, h, target)
        }
    }

    @Test fun decodedGeometryIsCheckedBeforeARetainedBitmap() {
        assertTrue(decodedWithinBudget(633, 317)) // 200,661 px
        assertTrue(decodedWithinBudget(2_048, 195)) // 399,360 px, long edge exactly at the cap
        assertFalse(decodedWithinBudget(633, 633)) // 400,689 px
        assertFalse(decodedWithinBudget(2_049, 49)) // long edge over the cap
        assertFalse(decodedWithinBudget(0, 10)); assertFalse(decodedWithinBudget(10, -1))
        assertFalse(decodedWithinBudget(Int.MAX_VALUE, Int.MAX_VALUE)) // no overflow into "small"
    }
}

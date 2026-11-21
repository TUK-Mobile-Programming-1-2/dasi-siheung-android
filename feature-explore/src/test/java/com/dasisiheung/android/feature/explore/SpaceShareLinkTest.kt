package com.dasisiheung.android.feature.explore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SpaceShareLinkTest {
    @Test fun sharedTextRetainsTheNameAndAddressAndOpensTheSameSpace() {
        val text = SpaceShareLink.shareText("42", "정왕 전시 공간", "시흥시 정왕동")

        assertEquals(
            "정왕 전시 공간 · 다시, 시흥\n시흥시 정왕동\n\ndasi-siheung://space/42\nAndroid 다시, 시흥 앱에서 이용자 계정으로 열 수 있어요.",
            text,
        )
        assertEquals("42", SpaceShareLink.spaceId(text.lineSequence().elementAt(3)))
        assertEquals(Long.MAX_VALUE.toString(), SpaceShareLink.spaceId("dasi-siheung://space/${Long.MAX_VALUE}"))
    }

    @Test fun invalidIdsKeepTheTextWithoutAnUnusableLink() {
        for (id in listOf("", "s1", "42/extra", "9223372036854775808")) {
            assertEquals("공간 · 다시, 시흥\n주소", SpaceShareLink.shareText(id, "공간", "주소"))
        }
    }

    @Test fun messengerAddedSuffixesStillOpenTheSpace() {
        for (uri in listOf(
            "dasi-siheung://space/42/",
            "dasi-siheung://space/42?utm_source=share",
            "dasi-siheung://space/42?role=CREATOR",
            "dasi-siheung://space/42#details",
            "dasi-siheung://space/42/?utm_source=share#x",
        )) {
            assertEquals(uri, "42", SpaceShareLink.spaceId(uri))
        }
    }

    @Test fun onlyCanonicalInstalledAppLinksAreAccepted() {
        for (uri in listOf(
            null,
            "",
            "https://space/42",
            "DASI-SIHEUNG://space/42",
            "dasi-siheung:space/42",
            "dasi-siheung://SPACE/42",
            "dasi-siheung://other/42",
            "dasi-siheung://user@space/42",
            "dasi-siheung://space:443/42",
            "dasi-siheung://space/",
            "dasi-siheung://space//42",
            "dasi-siheung://space/42/reviews",
            "dasi-siheung://space/42//",
            "dasi-siheung://space/?x=42",
            "dasi-siheung://space/%34%32",
            "dasi-siheung://space/0",
            "dasi-siheung://space/-42",
            "dasi-siheung://space/+42",
            "dasi-siheung://space/042",
            "dasi-siheung://space/４２",
            "dasi-siheung://space/9223372036854775808",
            "dasi-siheung://space/42\n",
        )) {
            assertNull(uri, SpaceShareLink.spaceId(uri))
        }
    }
}

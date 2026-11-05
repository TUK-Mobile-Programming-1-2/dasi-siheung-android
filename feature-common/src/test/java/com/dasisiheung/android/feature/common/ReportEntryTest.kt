package com.dasisiheung.android.feature.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 신고 진입점: 호스트 화면이 넘기는 종류가 신고 화면의 경로 계약과 같다. */
class ReportEntryTest {
    @Test fun reportKindsMatchTheRouteContract() {
        assertEquals(listOf("space", "post", "chat", "user"), listOf(ReportKinds.SPACE, ReportKinds.POST, ReportKinds.CHAT, ReportKinds.USER))
    }

    @Test fun reportRouteTemplateCarriesKindIdAndTitle() {
        assertTrue(CommonRoutes.REPORT.startsWith("common/report/{kind}/{id}"))
        assertTrue(CommonRoutes.REPORT.contains("title={title}"))
    }
}

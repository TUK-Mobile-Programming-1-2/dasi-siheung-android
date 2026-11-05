package com.dasisiheung.android.feature.activity

import com.dasisiheung.android.core.data.activity.FakeMyReviews
import com.dasisiheung.android.core.data.explore.ActivityType
import com.dasisiheung.android.core.data.explore.FakeApplications
import com.dasisiheung.android.core.data.explore.FakePausedSpace
import com.dasisiheung.android.core.data.explore.FakeSpaces
import com.dasisiheung.android.core.data.explore.Region
import java.time.LocalDate

/*
 * Compose @Preview 전용 예시 데이터. 앱 실행 중에는 쓰지 않는다.
 * 날짜는 Figma 시안 문구('10.05 (1일)', '후기 작성 · 13일 남음')가 그대로 나오게 고정한다.
 */

/** Figma ACT-01을 그린 날: 10.06에 이용 완료 → 10.20 마감 → 13일 남음. */
internal val previewToday: LocalDate = LocalDate.of(2026, 10, 7)

/** ACT-01 '이용 완료' 카드(정왕역 인근 공방 갤러리 · 10.05 (1일) · 40,000원). */
internal val previewCompletedApp = FakeApplications.first { it.id == "a6" }.copy(
    start = LocalDate.of(2026, 10, 5), end = LocalDate.of(2026, 10, 5), completedAt = LocalDate.of(2026, 10, 6),
)

/** Figma ACT-01 신청 4건: 신청 완료 · 예약 확정 · 이용 완료 · 자동 취소. */
internal val previewApplications = listOf(
    FakeApplications.first { it.id == "a1" },
    FakeApplications.first { it.id == "a2" },
    previewCompletedApp,
    FakeApplications.first { it.id == "a5" },
)

/** Figma ACT-03 찜한 공간 3곳(최근 찜한 순). 마지막은 제공자가 공개를 멈춘 공간이다. */
internal val previewFavorites = listOf(
    FakeSpaces.first { it.id == "s1" }.copy(name = "배곧 아브뉴프랑 팝업A"),
    FakeSpaces.first { it.id == "s2" },
    FakePausedSpace,
)

internal val previewSimilar = SimilarSuggestion(listOf(Region.BAEGOT, Region.JEONGWANG), ActivityType.EXHIBIT, 4)

/** Figma ACT-04 내 후기 1개. */
internal val previewReviews = FakeMyReviews

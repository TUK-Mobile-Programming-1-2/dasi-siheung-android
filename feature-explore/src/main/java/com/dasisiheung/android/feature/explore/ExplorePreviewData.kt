package com.dasisiheung.android.feature.explore

import com.dasisiheung.android.core.data.explore.ApplicationDraft
import com.dasisiheung.android.core.data.explore.FakeApplications
import com.dasisiheung.android.core.data.explore.FakeBeforeAfter
import com.dasisiheung.android.core.data.explore.FakeChatRoom
import com.dasisiheung.android.core.data.explore.FakeInbox
import com.dasisiheung.android.core.data.explore.FakeReviews
import com.dasisiheung.android.core.data.explore.FakeSpaces
import com.dasisiheung.android.core.data.explore.FakeThemes
import com.dasisiheung.android.core.data.explore.ReviewSummary
import java.time.LocalDate

/*
 * Compose @Preview 전용 예시 데이터. 앱 실행 중에는 쓰지 않는다.
 * 모의 저장소(core-data Fake*)와 같은 Figma 시안 문구를 그대로 쓴다.
 */

internal val previewSpaces = FakeSpaces
internal val previewSpace = FakeSpaces.first()
internal val previewBeforeAfter = FakeBeforeAfter
internal val previewThemes = FakeThemes
internal val previewReviews = FakeReviews
internal val previewReviewSummary = ReviewSummary(4.6, 14, mapOf(5 to 10, 4 to 3, 3 to 1, 2 to 0, 1 to 0))
internal val previewInbox = FakeInbox
internal val previewChatRoom = FakeChatRoom

/** Figma 시안의 이용 날짜(11.1 ~ 11.3, 3일). */
internal val previewDates: Pair<LocalDate, LocalDate> = LocalDate.of(2026, 11, 1) to LocalDate.of(2026, 11, 3)

/** Figma 시안의 12월 일정(USR-03 공간 상세 12월 일정). */
internal val previewDecDates: Pair<LocalDate, LocalDate> = LocalDate.of(2026, 12, 5) to LocalDate.of(2026, 12, 7)

/** 상태별 신청 예시: 검토 중·예약 확정·거절·이용 완료·자동 마감. */
internal val previewReviewing = FakeApplications[0]
internal val previewConfirmed = FakeApplications[1]
internal val previewRejected = FakeApplications[2]
internal val previewCompleted = FakeApplications[3]
internal val previewAutoClosed = FakeApplications[4]

/** APP-01 시작 상태(날짜·인원만). */
internal val previewDraftDates = ApplicationDraft(spaceId = "s1", start = previewDates.first, end = previewDates.second, people = 20)

/** APP-02 신청서 작성 완료(필수 항목 모두 입력). */
internal val previewDraftFilled = previewDraftDates.copy(
    noticeChecked = true,
    purpose = "팝업 판매 · 공예품",
    visitors = "하루 평균 50명",
    plan = "시흥 창작자 6팀이 수공예품을 전시하고 판매해요.\n첫날 오후에는 체험 부스도 열어요.",
    price = "80000",
    equipment = "없음",
)
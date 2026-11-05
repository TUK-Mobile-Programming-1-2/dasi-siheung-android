package com.dasisiheung.android.core.data.activity

import com.dasisiheung.android.core.data.explore.Application
import com.dasisiheung.android.core.data.explore.ApplicationStatus
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/*
 * 05 내 활동 데이터 모델. 정의서 「계정·정책 규칙」: 후기 작성 기한은 이용 완료 후 14일(확정).
 */

/** 후기 규칙(ACT-02). */
object ReviewRules {
    /** 이용 완료 후 후기를 쓸 수 있는 날 수. */
    const val WINDOW_DAYS = 14L
    const val MIN_LENGTH = 10
    /** 서버 기준: 후기는 최대 1000자(openapi3.yaml). */
    const val MAX_LENGTH = 1_000
    const val PHOTO_MAX = 5
}

/** 후기 작성 마감일: 제공자가 이용 완료를 누른 날(없으면 이용 마지막 날)부터 14일. */
fun Application.reviewDeadline(): LocalDate = (completedAt ?: end).plusDays(ReviewRules.WINDOW_DAYS)

/** 후기를 쓸 수 있는 남은 날 수. 0이면 오늘까지, 음수면 기한이 지났다. 이용 완료가 아니면 null. */
fun Application.reviewDaysLeft(today: LocalDate): Long? =
    if (status != ApplicationStatus.COMPLETED) null else ChronoUnit.DAYS.between(today, reviewDeadline())

/** 내가 쓴 후기 한 건(ACT-04). [activity]는 활동 분류 이름('체험 클래스'). */
data class MyReview(
    val id: String,
    val applicationId: String,
    val spaceId: String,
    val spaceName: String,
    val activity: String,
    val usedAt: LocalDate,
    val usedDays: Int,
    val rating: Int,
    val text: String,
    val photos: List<String>,
    val writtenAt: LocalDate,
)

/** 후기 쓰기·수정 중 내용(ACT-02). [reviewId]가 있으면 수정이다. */
data class ReviewDraft(
    val applicationId: String,
    val reviewId: String? = null,
    val rating: Int = 0,
    val text: String = "",
    val photos: List<String> = emptyList(),
) {
    /** 별점과 10자 이상 후기가 있으면 등록할 수 있다. */
    val canSubmit: Boolean get() = rating in 1..5 && text.trim().length >= ReviewRules.MIN_LENGTH
}

package com.dasisiheung.android.core.data.activity

import com.dasisiheung.android.core.data.explore.Application
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.time.LocalDate

/*
 * FAKE: 05 내 활동 모의 저장소. 문구와 데이터는 Figma 시안 예시다.
 * 서버 계약이 확정되면 같은 인터페이스의 실제 구현으로 바꾼다(DI 바인딩만 교체).
 */

private const val FAKE_LATENCY = 400L

/** Figma ACT-04 내 후기 예시(신청 a7). */
val FakeMyReviews = listOf(
    MyReview(
        id = "mr1", applicationId = "a7", spaceId = "s2", spaceName = "정왕역 인근 공방 갤러리", activity = "체험 클래스",
        usedAt = LocalDate.of(2026, 10, 10), usedDays = 1, rating = 5,
        text = "테이블 6개 놓기 딱 좋은 크기예요. 채광이 좋아서 오후 클래스 사진이 잘 나왔어요.",
        photos = emptyList(), writtenAt = LocalDate.of(2026, 10, 12),
    ),
)

class FakeReviewRepository(
    private val today: () -> LocalDate = { LocalDate.now() },
) : ReviewRepository {
    private val reviews = MutableStateFlow(FakeMyReviews)
    override val myReviews: StateFlow<List<MyReview>> = reviews.asStateFlow()
    private val loadFailed = MutableStateFlow(false)
    override val myReviewsLoadFailed: StateFlow<Boolean> = loadFailed.asStateFlow()
    private var seq = 1

    override suspend fun reloadMyReviews() {
        delay(FAKE_LATENCY)
        loadFailed.value = false
    }

    /** 다음 [submit]을 실패시킨다(REVIEW 후기 등록 실패 화면 확인용). */
    var failNextSubmit = false

    override suspend fun submit(application: Application, draft: ReviewDraft): MyReview {
        delay(FAKE_LATENCY * 2)
        if (failNextSubmit) {
            failNextSubmit = false
            error("network")
        }
        require(draft.canSubmit) { "invalid draft" }
        val old = draft.reviewId?.let { id -> reviews.value.firstOrNull { it.id == id } }
        val review = MyReview(
            id = old?.id ?: "new${seq++}",
            applicationId = application.id,
            spaceId = application.spaceId,
            spaceName = application.spaceName,
            activity = application.activitySummary.substringBefore(" · "),
            usedAt = application.start,
            usedDays = application.days,
            rating = draft.rating,
            text = draft.text.trim(),
            photos = draft.photos,
            writtenAt = old?.writtenAt ?: today(),
        )
        reviews.update { list -> listOf(review) + list.filterNot { it.id == review.id } }
        return review
    }

    override suspend fun delete(reviewId: String) {
        delay(FAKE_LATENCY)
        reviews.update { list -> list.filterNot { it.id == reviewId } }
    }

    /** 모의: 신청마다 사용 전 3장 + 사용 후 3장을 올렸다고 본다(Figma '등록한 사진 6장'). */
    override suspend fun recordedPhotos(applicationId: String): List<String> {
        delay(FAKE_LATENCY / 2)
        return (1..6).map { "record://$applicationId/$it" }
    }
}

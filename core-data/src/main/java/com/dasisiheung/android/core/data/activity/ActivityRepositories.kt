package com.dasisiheung.android.core.data.activity

import com.dasisiheung.android.core.data.explore.Application
import kotlinx.coroutines.flow.StateFlow

/*
 * 05 내 활동 저장소 계약. 신청 내역은 03의 ApplicationRepository.myApplications(),
 * 찜한 공간은 03의 SpaceRepository.favorites를 같이 쓴다. 여기에는 후기만 둔다.
 */

/** 이용 후기 쓰기·수정·삭제(ACT-02·ACT-04). */
interface ReviewRepository {
    /** 내가 쓴 후기. 최근에 쓴 순서. */
    val myReviews: StateFlow<List<MyReview>>

    /** 마지막으로 내 후기 목록을 받기가 실패했는지. 화면은 이때 '다시 불러오기'를 보여 준다. */
    val myReviewsLoadFailed: StateFlow<Boolean>

    /** 내 후기를 끝까지 다시 받는다. 실패하면 예외를 던지고 이전 목록은 그대로 둔다. */
    suspend fun reloadMyReviews()

    /** 후기를 등록하거나([ReviewDraft.reviewId]가 있으면) 고친다. 실패하면 예외를 던지고 작성 중 내용은 화면에 남는다. */
    suspend fun submit(application: Application, draft: ReviewDraft): MyReview

    suspend fun delete(reviewId: String)

    /** 전후 사진 기록(02 공통 COM-04)에 올린 사진. 후기 쓰기의 '전후 사진 기록에서 불러오기'에 쓴다. */
    suspend fun recordedPhotos(applicationId: String): List<String>
}

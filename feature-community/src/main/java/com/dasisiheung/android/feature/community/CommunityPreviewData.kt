package com.dasisiheung.android.feature.community

import com.dasisiheung.android.core.data.community.Comment
import com.dasisiheung.android.core.data.community.FAKE_MY_NICKNAME
import com.dasisiheung.android.core.data.community.FakeComments
import com.dasisiheung.android.core.data.community.FakePosts
import com.dasisiheung.android.core.data.community.PostCategory
import com.dasisiheung.android.core.data.community.PostDetail
import com.dasisiheung.android.core.data.community.PostDraft

/*
 * Compose @Preview 전용 예시 데이터. 앱 실행 중에는 쓰지 않는다.
 * 모의 저장소(core-data FakeCommunityRepository)와 같은 Figma 시안 문구를 그대로 쓴다.
 */

private fun post(id: String) = FakePosts.first { it.id == id }

/** [COMM-01 동네생활 피드] 전체: 시안 순서대로 다섯 글. */
internal val previewAllFeed = listOf(post("p1"), post("p2"), post("p3"), post("p4"), post("p5"))

/** [COMM-01 공간 활용 이야기] */
internal val previewSpaceStoryFeed = listOf(post("p3"), post("p4"))

/** [COMM-01 시흥 지역 소식] */
internal val previewLocalNewsFeed = listOf(post("p1"))

/** [COMM-01 질문] */
internal val previewQuestionFeed = listOf(post("p2"), post("p5"), post("p6"))

/** [COMM-02 커뮤니티 글 상세] 남의 글 + 댓글 2개. */
internal val previewDetail = PostDetail(post("p1"), FakeComments.getValue("p1"))

/** [COMM-02 댓글 등록 후] 내가 방금 단 댓글이 주황 면으로 보인다. 시안은 사진 자리가 없다. */
internal val previewDetailCommented = PostDetail(
    post("p1").copy(commentCount = 3, photoCount = 0),
    FakeComments.getValue("p1") + Comment("new1", FAKE_MY_NICKNAME, "저도 소품 들고 참여하고 싶어요! 셀러 신청은 어디서 하나요?", mine = true),
)

/** [COMM-02 내 게시글 상세] 방금 올린 내 글, 댓글 없음. */
internal val previewMyDetail = PostDetail(
    post("p3").copy(id = "mine1", author = FAKE_MY_NICKNAME, postedAgo = "방금", commentCount = 0, mine = true),
    emptyList(),
)

/** [COMM-03 글쓰기] 처음 상태. 공간 활용 이야기가 골라져 있다. */
internal val previewDraftEmpty = PostDraft(category = PostCategory.SPACE_STORY)

/** [COMM-03 글쓰기 입력 완료] */
internal val previewDraftFilled = previewDraftEmpty.copy(
    title = "3단 원목 진열 매대 양도해요",
    body = "카페를 정리하면서 진열 매대를 내놓아요. 직접 가져가실 분을 찾아요.",
)

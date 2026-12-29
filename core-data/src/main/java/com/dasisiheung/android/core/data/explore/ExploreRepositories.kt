package com.dasisiheung.android.core.data.explore

import kotlinx.coroutines.flow.StateFlow
import java.time.LocalDate

/*
 * 03 탐색·신청 저장소 계약. 서버 API가 정해지면 같은 인터페이스로 실제 구현을 만들고 DI 바인딩만 바꾼다.
 */

/** 공간 탐색·상세·후기·찜·최근 검색어. */
interface SpaceRepository {
    /** [page]는 0부터. 한 번에 [pageSize]개(정의서: 20개). */
    suspend fun search(filter: SpaceFilter, sort: SpaceSort, page: Int, pageSize: Int = PAGE_SIZE): SpacePage
    suspend fun space(id: String): Space?
    /** 홈 '이번 주 예약 가능한 인기 공간'. */
    suspend fun popular(): List<Space>
    /** 홈 '우리 동네 공간'. [region]이 null이면 전체. */
    suspend fun nearby(region: Region?): List<Space>
    /** 홈 '다시 불 켜진 공간' 카드(최근 승인 건 3개). */
    suspend fun beforeAfter(): List<BeforeAfter>
    suspend fun themes(activity: ActivityType): List<ThemeArea>
    suspend fun reviewSummary(spaceId: String): ReviewSummary
    suspend fun reviews(spaceId: String, sort: ReviewSort): List<Review>
    suspend fun recentReviews(spaceId: String): List<Review> = reviews(spaceId, ReviewSort.LATEST).take(2)
    /** 이미 예약이 확정된 날짜. 달력에서 고를 수 없고 회색으로 보인다. */
    suspend fun bookedDates(spaceId: String): Set<LocalDate>

    val favorites: StateFlow<Set<String>>
    fun favoriteSummary(id: String): Space? = null
    /** 찜을 켜고 끈다. 켜졌으면 true. 실패하면 예외를 던지고 [favorites]는 바꾸지 않는다. */
    suspend fun toggleFavorite(spaceId: String): Boolean

    val recentSearches: StateFlow<List<String>>
    fun addRecentSearch(keyword: String)
    fun removeRecentSearch(keyword: String)
    fun clearRecentSearches()

    companion object {
        const val PAGE_SIZE = 20
    }
}

/** 이용 신청(APP-01~03)과 신청 상태(USR-05)·취소(CANCEL-*). */
interface ApplicationRepository {
    /** 작성 중인 신청서. 단계 사이를 오가도 남는다. */
    val draft: StateFlow<ApplicationDraft?>
    fun startDraft(spaceId: String)
    fun updateDraft(transform: (ApplicationDraft) -> ApplicationDraft)
    /** 임시저장(TOAST 임시저장). */
    suspend fun saveDraft()

    /** 신청서를 보낸다. 실패하면 예외를 던지고 작성 중 내용은 그대로 남는다. */
    suspend fun submit(): Application
    suspend fun application(id: String): Application?
    /**
     * 내 신청 내역(05 ACT-01). 거절·취소된 신청은 뺀다
     * (정의서 보류 항목: 거절 처리 방식이 정해질 때까지 모의 구현은 거절한 신청을 목록에서 뺀다).
     */
    suspend fun myApplications(): List<Application>
    /** 승인 전 신청 취소. 정의서: 승인 전에는 언제든 취소할 수 있고 제공자에게 알림이 간다. */
    suspend fun cancelApplication(id: String)
    /** 확정된 예약 취소. 이용 3일 전이 지났으면 [CancelResult.NEEDS_NEGOTIATION]. */
    suspend fun cancelReservation(id: String): CancelResult
    /** 제공자가 보낸 가격 제안을 수락한다(합의 금액이 된다). 답할 제안이 없으면 서버가 409로 거절한다. */
    suspend fun acceptOffer(applicationId: String): Application
    /** 제공자가 보낸 가격 제안을 거절한다(신청은 검토 중 유지, 다시 제안 가능). */
    suspend fun rejectOffer(applicationId: String, message: String = ""): Application
    /** 제공자의 제안에 다시 제안(역제안)한다. 금액은 이용 기간 합계(원). */
    suspend fun counterOffer(applicationId: String, amount: Int, message: String): Application
    /** 대화방 합의안을 신청서에 반영(CHAT 가격 합의 반영). */
    suspend fun applyAgreement(applicationId: String, agreement: PriceAgreement): Application
}

/** 알림함(NOTI-01). */
interface InboxRepository {
    suspend fun items(): List<InboxItem>
    suspend fun unreadCount(): Int = items().count { it.unread }
    suspend fun markRead(id: String) {}
    suspend fun markAllRead() {}
}

/** 창작자 1:1 대화방(USR-06). 대화 목록(COM-06)은 02 공통 ChatRepository가 맡는다. */
interface ChatRoomRepository {
    suspend fun room(id: String): ChatRoom
    suspend fun send(roomId: String, text: String): ChatMessage
    /** [afterMessageId] 뒤에 새로 온 메시지(서버는 5초마다 물어보라고 한다). 모의 구현은 새 메시지가 없다. */
    suspend fun newMessages(roomId: String, afterMessageId: String?): List<ChatMessage> = emptyList()
    /** 상대가 마지막으로 읽은 메시지 번호(읽음 표시용). 서버가 안 주면 null. */
    suspend fun counterpartLastRead(roomId: String): Long? = null
    /** 화면에 보인 상대 메시지까지 읽음 처리한다. */
    suspend fun markRead(roomId: String, lastMessageId: Long) {}
    /** 가격 제안 보내기(CHAT 가격 제안 보내기). */
    suspend fun proposePrice(roomId: String, price: Int, note: String)
    /** 차단(BLOCK 차단 확인). 차단하면 서로 메시지를 보낼 수 없다. */
    suspend fun block(roomId: String)
}

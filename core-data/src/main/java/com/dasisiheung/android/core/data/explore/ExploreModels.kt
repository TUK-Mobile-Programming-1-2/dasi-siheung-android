package com.dasisiheung.android.core.data.explore

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/*
 * 03 탐색·신청 데이터 모델. 정의서 「계정·정책 규칙」의 확정 값을 그대로 쓴다.
 * - 생활권·활동 분류·시설은 백엔드(GET /api/v1/options)가 정한 값과 같다.
 * - 생활권 3곳: 정왕·거북섬·배곧
 * - 활동 분류 5개: 팝업 판매·전시·체험 행사·클래스·모임(필터·추천·신청·후기 공통)
 */

/** 생활권 3곳(서버 JEONGWANG·GEOBUKSEOM·BAEGOT). */
enum class Region(val label: String) { JEONGWANG("정왕"), GEOBUKSEOM("거북섬"), BAEGOT("배곧") }

/** 활동 분류 5개. */
enum class ActivityType(val label: String) {
    POPUP("팝업 판매"), EXHIBIT("전시"), EXPERIENCE("체험 행사"), CLASS("클래스·워크숍"), MEETUP("모임"),
}

/** 필터 > 시설. */
enum class Facility(val label: String) {
    WIFI("와이파이"), ELECTRICITY("전기"), WATER("수도"), RESTROOM("화장실"), AIR_CONDITIONER("냉방"), HEATING("난방"),
    PARKING("주차"), TABLE_CHAIR("테이블·의자"), DISPLAY_SHELF("진열대"), SINK("싱크대"), SIGNBOARD("간판 설치"),
}

/** 목록 위 빠른 조건 칩. */
enum class QuickTag(val label: String) { NEAR_STATION("역 근처"), FREE_PARKING("무료 주차"), PHOTO_OK("촬영 가능"), NEGOTIABLE("금액 협의") }

/** 필터 > 예산(1일 기준) 빠른 선택. [max]가 null이면 '협의 가능' 공간만 본다. */
enum class BudgetPreset(val label: String, val max: Int?) { UNDER_30K("3만원 이하", 30_000), UNDER_50K("5만원 이하", 50_000), NEGOTIABLE("협의 가능", null) }

/** 정렬(USR-01-SORT). */
enum class SpaceSort(val label: String) { LATEST("최신순"), PRICE_LOW("가격 낮은순"), PRICE_HIGH("가격 높은순"), POPULAR("찜 많은순") }

/** 공간 탐색 조건. 필터 화면·목록 칩·검색어가 함께 바꾼다. */
data class SpaceFilter(
    val keyword: String = "",
    val regions: Set<Region> = emptySet(),
    val activities: Set<ActivityType> = emptySet(),
    val budget: BudgetPreset? = null,
    val minPrice: Int = 0,
    val maxPrice: Int = DEFAULT_MAX_PRICE,
    val facilities: Set<Facility> = emptySet(),
    val quickTags: Set<QuickTag> = emptySet(),
    /** 홈 검색 블록에서 고른 운영 인원. 정하면 그 인원을 수용할 수 있는 공간만 본다(서버 1~500). */
    val headcount: Int? = null,
    val dateRange: Pair<LocalDate, LocalDate>? = null,
) {
    /** '필터 n'에 보이는 숫자: 검색에 들어가는 조건 수(홈에서 고른 이용 날짜·인원 포함). */
    val count: Int get() = regions.size + activities.size + (if (budget != null) 1 else 0) + facilities.size +
        (if (dateRange != null) 1 else 0) + (if (headcount != null) 1 else 0)

    companion object {
        const val DEFAULT_MAX_PRICE = 50_000
    }
}

/** 시설 및 비품 한 줄의 제공 상태. */
enum class EquipmentStatus(val label: String) { INCLUDED("포함"), EXTRA("추가 비용"), BRING_OWN("직접 준비"), UNKNOWN("정보 없음") }

/** [quantity]는 제공자가 등록한 '비품'의 수량(1~999). 보유 시설 한 줄이면 null이다. */
data class Equipment(val name: String, val note: String, val status: EquipmentStatus, val quantity: Int? = null)

/** 공간 제공자 카드. */
data class SpaceHost(val name: String, val responseNote: String, val conversationId: String)

/**
 * 공간 하나. [pricePerUnit]이 null이면 '가격 문의'다.
 * [placeholder]·[emoji]는 사진이 없을 때 쓰는 자리 색·그림(실제 앱은 대표 사진을 Coil로 불러온다).
 * [mapX]·[mapY]는 지도 자리 그림 위 마커 위치(0~1)다. 카카오맵을 붙이면 위도·경도로 바꾼다.
 */
data class Space(
    val id: String,
    val name: String,
    val region: Region,
    val activities: List<ActivityType>,
    val areaM2: Int,
    val capacity: Int,
    val pricePerUnit: Int?,
    val priceUnit: String,
    val negotiable: Boolean,
    val rating: Double,
    val reviewCount: Int,
    val highlights: List<String>,
    val address: String,
    val availableToday: Boolean,
    val emoji: String,
    val placeholder: Pair<Long, Long>,
    val photoCount: Int,
    val facilities: Set<Facility>,
    val quickTags: Set<QuickTag>,
    val equipment: List<Equipment>,
    val host: SpaceHost,
    val rules: List<String>,
    val mapX: Float,
    val mapY: Float,
    val markerLabel: String,
    /** 대관 단위(일). 공간 상세 '대관 단위'에 보인다. */
    val rentUnitDays: Int = 1,
    /** 서버가 내려 주는 대표 사진 주소. 없으면 [emoji]·[placeholder] 자리 그림을 쓴다. */
    val thumbnailUrl: String? = null,
    val photoUrls: List<String> = emptyList(),
    /** 제공자가 공개를 잠시 멈춘 공간. 탐색에는 안 보이고, 찜한 공간(ACT-03)에는 '지금은 비공개예요'로 남는다. */
    val paused: Boolean = false,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
) {
    /** 대한민국 내 유효한 GPS 좌표가 있는지 확인한다. */
    val hasValidCoordinates: Boolean get() = latitude in 33.0..43.0 && longitude in 124.0..132.0
}

/** 목록 한 페이지. 정의서 로딩 정책: 20개씩, 끝에서 3개 남으면 다음 페이지. */
/** [total] is null when overlapping server queries have more pages to read. */
data class SpacePage(val items: List<Space>, val total: Int?, val hasMore: Boolean)

/** 홈 '이번 주 다시 불 켜진 공간' 카드(제공자가 등록한 전후 사진 중 최근 승인 건). */
data class BeforeAfter(
    val spaceId: String,
    val spaceName: String,
    val beforeLabel: String,
    val afterLabel: String,
    val description: String,
    val beforeEmoji: String,
    val afterEmoji: String,
    val afterPlaceholder: Pair<Long, Long>,
)

/** 이용 후기 한 건(USR-08). */
data class Review(
    val id: String,
    val author: String,
    val date: String,
    val activity: ActivityType?,
    val usedDays: Int,
    val rating: Double,
    val text: String,
    val hasPhotoRecord: Boolean,
    val usagePeriod: String? = null,
    val reply: String? = null,
)

enum class ReviewSort(val label: String) { LATEST("최신순"), RATING("평점 높은순"), PHOTO_ONLY("사진 후기만") }

/** 후기 요약: 평균, 개수, 점수별 개수(5점→1점). */
data class ReviewSummary(val average: Double, val count: Int, val distribution: Map<Int, Int>)

/** 상권 테마 추천(USR-07) 한 곳. */
data class ThemeArea(
    val id: String,
    val name: String,
    val region: Region,
    val nearby: String,
    val vacantCount: Int,
    val tags: List<String>,
    val description: String,
    val priceRange: String,
)

/** 알림함(NOTI-01) 종류. 아이콘이 종류마다 다르다. */
enum class InboxKind { CONFIRMED, MESSAGE, REJECTED, AUTO_CANCELED, REVIEW_REQUEST, PRICE_CHANGED, PRICE_OFFER }

data class InboxItem(val id: String, val kind: InboxKind, val title: String, val body: String, val time: String, val unread: Boolean, val targetId: String)

/** 신청 상태. 정의서: 신청은 제공자가 승인하는 순간에만 확정된다. */
enum class ApplicationStatus { REVIEWING, CONFIRMED, REJECTED, COMPLETED, AUTO_CLOSED, CANCELED }

/** 가격 협의 상태(서버 negotiationStatus). 신청자(창작자) 기준으로 [WAITING_APPLICANT]면 내가 답할 차례다. */
enum class NegotiationStatus {
    NONE, WAITING_PROVIDER, WAITING_APPLICANT, OFFER_REJECTED, AGREED;

    companion object {
        fun from(code: String?): NegotiationStatus = entries.firstOrNull { it.name == code } ?: NONE
    }
}

/** 가격 제안 내역 한 줄(오래된 순). [fromMe]는 이 화면을 보는 사람(신청자)이 보낸 제안인지다. */
data class OfferEntry(
    val id: String,
    val fromMe: Boolean,
    val proposerName: String,
    val amount: Int,
    val message: String,
    /** "11.16 14:30" 형태. 모르면 빈 문자열. */
    val at: String,
    /** 상대가 수락했는지(합의된 제안). */
    val accepted: Boolean,
    /** 상대가 거절했는지(거절된 제안). */
    val rejected: Boolean = false,
    /** 거절할 때 남긴 한마디(선택). */
    val rejectionMessage: String = "",
)

/** 이용 신청 한 건(USR-05 신청 상세). */
data class Application(
    val id: String,
    val number: String,
    val spaceId: String,
    val spaceName: String,
    val spaceEmoji: String,
    val placeholder: Pair<Long, Long>,
    val activitySummary: String,
    val start: LocalDate,
    val end: LocalDate,
    val people: Int,
    val proposedPrice: Int,
    val appliedAt: String,
    val status: ApplicationStatus,
    val conversationId: String,
    /** 예약 확정 뒤 최종 합의 금액. */
    val finalPrice: Int? = null,
    /** 신청 거절(APP 신청 거절) 때 제공자가 남긴 사유. */
    val rejectReason: String? = null,
    /** 자동 마감(USR-05 자동 마감) 때: 겹친 다른 신청이 확정된 날, 남아 있는 예약 가능 날짜. */
    val conflictAt: String? = null,
    val remainingDates: List<LocalDate> = emptyList(),
    /**
     * 제공자가 이용 완료를 누른 날. 정의서: 이때 후기 요청이 가고 14일 기한이 시작된다.
     * 없으면 이용 마지막 날([end])로 본다.
     */
    val completedAt: LocalDate? = null,
    /** 공간 대표 사진 주소. 없으면 '이미지 없음'. */
    val thumbnailUrl: String? = null,
    /** 가격 협의 상태. 목록·상세 배지와 '답할 차례' 표시에 쓴다. */
    val negotiation: NegotiationStatus = NegotiationStatus.NONE,
    /** 지금 답할 차례인 쪽("APPLICANT" | "PROVIDER"). 없으면 null. */
    val respondingSide: String? = null,
    /** 지금 새 제안·재제안을 보낼 수 있는 쪽("APPLICANT", "PROVIDER"). */
    val offerableSides: Set<String> = emptySet(),
    /** 가격 제안 내역(상세에서만 채워진다). */
    val offers: List<OfferEntry> = emptyList(),
) {
    /** 제공자의 제안에 내가 답할 차례. */
    val awaitingMyAnswer: Boolean
        get() = status == ApplicationStatus.REVIEWING &&
            (negotiation == NegotiationStatus.WAITING_APPLICANT || respondingSide == "APPLICANT")

    /** 제안 거절 뒤 다시 제안하거나, 서버가 신청자의 제안을 허용한 경우. */
    val canCounterOffer: Boolean
        get() = status == ApplicationStatus.REVIEWING &&
            (awaitingMyAnswer || negotiation == NegotiationStatus.OFFER_REJECTED || "APPLICANT" in offerableSides)

    val days: Int get() = (ChronoUnit.DAYS.between(start, end) + 1).toInt()
}

/**
 * 신청서 작성 중 내용(APP-01~03). 저장소가 들고 있어 단계를 오가도 남고, 임시저장도 이것을 쓴다.
 * [price]는 숫자만 담는다(화면에서 천 단위 콤마를 붙인다).
 */
data class ApplicationDraft(
    val spaceId: String,
    val start: LocalDate? = null,
    val end: LocalDate? = null,
    val people: Int = 1,
    val noticeChecked: Boolean = false,
    val activityType: ActivityType? = null,
    val purpose: String = "",
    val visitors: String = "",
    val plan: String = "",
    val price: String = "",
    val equipment: String = "",
) {
    val days: Int get() = if (start != null && end != null) (ChronoUnit.DAYS.between(start, end) + 1).toInt() else 0
}

/** 예약 취소 결과. 정의서: 이용 3일 전까지 무료 취소, 이후 제공자와 협의. */
enum class CancelResult { CANCELED, NEEDS_NEGOTIATION }

/** 대화방 메시지(USR-06). */
data class ChatMessage(val id: String, val mine: Boolean, val text: String, val time: String, val date: String = "")

/**
 * 대화방 위 '최종 합의안' 띠. [condition]은 결과 화면 문구('85,000원 · 빔 프로젝터 포함 조건으로')에 쓰는 짧은 조건이다.
 */
data class PriceAgreement(val price: Int, val note: String, val condition: String = "")

data class ChatRoom(
    val id: String,
    val title: String,
    val date: String,
    val applicationId: String?,
    val agreement: PriceAgreement?,
    val messages: List<ChatMessage>,
    /** 공간이 가격 협의를 받는지. false면 가격 제안 버튼을 막는다(서버: 409 PRICE_NEGOTIATION_NOT_ALLOWED). */
    val negotiable: Boolean = true,
    /** 대화 중인 공간. 대화방 위쪽 배너에서 공간 상세로 바로 간다. 모르면 null(배너를 숨긴다). */
    val spaceId: String? = null,
    val spaceTitle: String = "",
    val spaceThumbnailUrl: String? = null,
    /** 상대가 마지막으로 읽은 메시지 번호. 내 메시지 중 이 번호 이하는 "읽음". null이면 표시하지 않는다. */
    val counterpartLastReadMessageId: Long? = null,
    /** 대화 상대(신고·차단 대상). 서버가 안 주면 null. */
    val counterpartId: String? = null,
    val counterpartName: String = "",
    /** 이 기기에서 이 상대를 차단했는지. 차단했으면 입력줄이 막힌다. */
    val blocked: Boolean = false,
)

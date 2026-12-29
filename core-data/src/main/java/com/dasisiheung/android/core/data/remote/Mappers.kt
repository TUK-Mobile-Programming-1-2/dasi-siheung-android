package com.dasisiheung.android.core.data.remote

import com.dasisiheung.android.core.data.explore.ActivityType
import com.dasisiheung.android.core.data.explore.Application
import com.dasisiheung.android.core.data.explore.NegotiationStatus
import com.dasisiheung.android.core.data.explore.OfferEntry
import com.dasisiheung.android.core.data.explore.ApplicationStatus
import com.dasisiheung.android.core.data.explore.Equipment
import com.dasisiheung.android.core.data.explore.EquipmentStatus
import com.dasisiheung.android.core.data.explore.Facility
import com.dasisiheung.android.core.data.explore.InboxItem
import com.dasisiheung.android.core.data.explore.InboxKind
import com.dasisiheung.android.core.data.explore.Region
import com.dasisiheung.android.core.data.explore.Review
import com.dasisiheung.android.core.data.explore.Space
import com.dasisiheung.android.core.data.explore.SpaceHost
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import kotlin.math.roundToInt

/*
 * 서버 응답 ↔ 앱 모델 변환. 서버와 앱이 부르는 이름이 다른 곳(활동 분류 등)과
 * 서버에 없는 정보(수용 인원·이모지 자리 그림)를 채우는 규칙이 여기 모여 있다.
 */

// ───── 열거형 ─────

fun Region.toApi(): String = name
fun String?.toRegion(): Region = Region.entries.firstOrNull { it.name == this } ?: Region.BAEGOT

fun ActivityType.toApi(): String = when (this) {
    ActivityType.POPUP -> "POPUP_STORE"
    ActivityType.EXHIBIT -> "EXHIBITION"
    ActivityType.EXPERIENCE -> "EXPERIENCE"
    ActivityType.CLASS -> "CLASS"
    ActivityType.MEETUP -> "MEETING"
}

fun String?.toActivityType(): ActivityType? = when (this) {
    "POPUP_STORE" -> ActivityType.POPUP
    "EXHIBITION" -> ActivityType.EXHIBIT
    "EXPERIENCE" -> ActivityType.EXPERIENCE
    "CLASS" -> ActivityType.CLASS
    "MEETING" -> ActivityType.MEETUP
    else -> null
}

fun Facility.toApi(): String = name
fun String.toFacility(): Facility? = Facility.entries.firstOrNull { it.name == this }

/** 상권 테마 코드 → 화면에 보이는 이름. */
fun String?.themeLabel(): String? = when (this) {
    "FOOD_ALLEY" -> "먹자골목"
    "CHICKEN_ALLEY" -> "치킨골목"
    "CAFE_STREET" -> "카페거리"
    "CAMPUS_TOWN" -> "대학가"
    "WATERFRONT" -> "수변 관광지"
    "RESIDENTIAL" -> "주거 밀집 상권"
    "INDUSTRIAL" -> "산업단지 배후 상권"
    else -> null
}

// ───── 날짜·시간 ─────

internal val seoul: ZoneId = ZoneId.of("Asia/Seoul")

/** 서버 시각(오프셋이 있거나 없는 ISO-8601)을 서울 기준 시각으로 읽는다. */
fun String?.toDateTime(): LocalDateTime? {
    if (isNullOrBlank()) return null
    return runCatching { OffsetDateTime.parse(this).atZoneSameInstant(seoul).toLocalDateTime() }
        .recoverCatching { LocalDateTime.parse(this) }
        .getOrNull()
}

fun String?.toDate(): LocalDate? = this?.let { runCatching { LocalDate.parse(it.take(10)) }.getOrNull() }

/** '방금 / 5분 전 / 3시간 전 / 2일 전', 일주일이 넘으면 날짜. */
fun String?.agoLabel(now: LocalDateTime = LocalDateTime.now(seoul)): String {
    val t = toDateTime() ?: return ""
    val d = Duration.between(t, now)
    return when {
        d.isNegative || d.toMinutes() < 1 -> "방금"
        d.toMinutes() < 60 -> "${d.toMinutes()}분 전"
        d.toHours() < 24 -> "${d.toHours()}시간 전"
        d.toDays() < 7 -> "${d.toDays()}일 전"
        else -> "%d.%02d.%02d".format(t.year, t.monthValue, t.dayOfMonth)
    }
}

fun String?.dotDate(): String = toDateTime()?.let { "%d.%02d.%02d".format(it.year, it.monthValue, it.dayOfMonth) } ?: ""

// ───── 공간 ─────

/** 사진이 없을 때 쓰는 자리 색·그림(생활권마다 다르게). 서버에는 없는 값이다. */
private fun Region.placeholder(): Pair<Long, Long> = when (this) {
    Region.BAEGOT -> 0xFFF7D9C2 to 0xFFE7A47C
    Region.JEONGWANG -> 0xFFD7E8DA to 0xFF93BFA0
    Region.GEOBUKSEOM -> 0xFFC9DEF2 to 0xFF7AA6D3
}

private fun Region.emoji(): String = when (this) {
    Region.BAEGOT -> "🏬"
    Region.JEONGWANG -> "🏪"
    Region.GEOBUKSEOM -> "🌅"
}

/** 지도 자리 그림 위 마커 위치(0~1). 시흥시 대략 범위 안에서 위도·경도를 정규화한다. 카카오맵을 붙이면 좌표를 그대로 쓴다. */
private fun mapPosition(lat: Double, lng: Double): Pair<Float, Float> {
    val x = ((lng - 126.65) / (126.90 - 126.65)).coerceIn(0.05, 0.95)
    val y = (1 - (lat - 37.30) / (37.50 - 37.30)).coerceIn(0.05, 0.9)
    return x.toFloat() to y.toFloat()
}

private fun markerLabel(title: String, price: Int): String {
    val short = title.take(8)
    return if (price > 0) "$short ${formatMan(price)}" else short
}

private fun formatMan(amount: Int): String {
    val man = amount / 10_000.0
    return if (man % 1.0 == 0.0) "${man.toInt()}만" else "${"%.1f".format(man)}만"
}

private fun spaceBase(
    id: Long, title: String, region: String?, address: String, thumbnailUrl: String?, dailyPrice: Int, areaSqm: Double,
    theme: String?, activityTypes: List<String>, lat: Double, lng: Double, rating: Double, reviewCount: Int,
    facilities: Set<Facility>, photos: List<String>, host: SpaceHost, rules: List<String>, equipment: List<Equipment>,
    maxCapacity: Int?, priceNegotiable: Boolean, imageUrls: ImageUrlResolver,
): Space {
    val r = region.toRegion()
    val (mapX, mapY) = mapPosition(lat, lng)
    val photoUrls = photos.mapNotNull(imageUrls::resolve).ifEmpty { listOfNotNull(imageUrls.resolve(thumbnailUrl)) }
    return Space(
        id = id.toString(),
        name = title,
        region = r,
        activities = activityTypes.mapNotNull { it.toActivityType() },
        areaM2 = areaSqm.roundToInt(),
        capacity = maxCapacity ?: 0, // 서버가 정하지 않은 공간은 null(0 = 정보 없음)
        pricePerUnit = dailyPrice.takeIf { it > 0 },
        priceUnit = "일",
        negotiable = priceNegotiable, // false면 정가로만 신청할 수 있고 가격 제안은 409 PRICE_NEGOTIATION_NOT_ALLOWED
        rating = rating,
        reviewCount = reviewCount,
        highlights = listOfNotNull(theme.themeLabel()),
        address = address,
        availableToday = true,
        emoji = r.emoji(),
        placeholder = r.placeholder(),
        photoCount = photoUrls.size,
        facilities = facilities,
        quickTags = emptySet(),
        equipment = equipment,
        host = host,
        rules = rules,
        mapX = mapX,
        mapY = mapY,
        markerLabel = markerLabel(title, dailyPrice),
        thumbnailUrl = photoUrls.firstOrNull(),
        photoUrls = photoUrls,
        latitude = lat,
        longitude = lng,
    )
}

/** 대화방은 공간마다 하나다. 대화방 번호는 대화를 열어야 알 수 있어, 우선 공간 번호로 가리키고 [RemoteChatRoomRepository]가 연다. */
fun spaceConversationRef(spaceId: Long): String = "space-$spaceId"

/** 신청에서 대화를 가리킨다. 서버가 대화 번호를 주면 그 번호를, 아직 없으면(null) 신청 번호로 가리켰다가 처음 열 때 만든다. */
fun applicationConversationRef(applicationId: Long, conversationId: Long?): String =
    conversationId?.toString() ?: "application-$applicationId"

fun SpaceSummaryDto.toSpace(imageUrls: ImageUrlResolver): Space = spaceBase(
    id, title, region, address, thumbnailUrl, dailyPrice, areaSqm, commercialTheme, activityTypes, latitude, longitude,
    ratingAverage, reviewCount, emptySet(), emptyList(), SpaceHost("", "", spaceConversationRef(id)), emptyList(), emptyList(),
    maxCapacity, priceNegotiable, imageUrls,
)

fun SpaceDetailDto.toSpace(imageUrls: ImageUrlResolver): Space {
    val facilitySet = facilities.mapNotNull { it.toFacility() }.toSet()
    return spaceBase(
        id, title, region, address.let { a -> listOfNotNull(a, buildingName, unitNumber).filter { it.isNotBlank() }.joinToString(" ") },
        photos.minByOrNull { it.sortOrder }?.url, dailyPrice, areaSqm, commercialTheme, activityTypes, latitude, longitude,
        ratingAverage, reviewCount, facilitySet, photos.sortedBy { it.sortOrder }.map { it.url },
        SpaceHost(provider?.name.orEmpty().ifBlank { "공간 제공자" }, "", spaceConversationRef(id)),
        rules.orEmpty().lines().map { it.trim() }.filter { it.isNotEmpty() },
        // 제공자가 적은 비품(이름·수량)을 먼저, 그다음 보유 시설을 '포함'으로 보인다.
        equipment.map { Equipment(it.name, "${it.quantity}개", EquipmentStatus.INCLUDED, quantity = it.quantity) } +
            facilitySet.map { Equipment(it.label, "", EquipmentStatus.INCLUDED) },
        maxCapacity, priceNegotiable, imageUrls,
    )
}

fun ReviewDto.toReview(): Review = Review(
    id = id.toString(),
    author = reviewerName,
    date = createdAt.dotDate(),
    activity = activityType.toActivityType(),
    usedDays = durationDays(),
    rating = rating.toDouble(),
    text = content,
    hasPhotoRecord = false,
    usagePeriod = startDate.toDate()?.let { start ->
        endDate.toDate()?.takeIf { it >= start }?.let { end ->
            val first = start.toString().replace('-', '.')
            if (start == end) first else "$first ~ ${end.toString().replace('-', '.')}"
        }
    },
    reply = reply,
)

fun ReviewDto.durationDays(): Int {
    val s = startDate.toDate() ?: return 1
    val e = endDate.toDate() ?: return 1
    return (java.time.temporal.ChronoUnit.DAYS.between(s, e) + 1).toInt().coerceAtLeast(1)
}

// ───── 이용 신청 ─────

/** 서버 상태 → 앱 상태. 확정(APPROVED)된 예약은 이용 마지막 날이 지나면 '이용 완료'로 본다. */
fun appStatus(server: String, end: LocalDate, today: LocalDate = LocalDate.now(seoul)): ApplicationStatus = when (server) {
    "PENDING" -> ApplicationStatus.REVIEWING
    "APPROVED" -> if (end.isBefore(today)) ApplicationStatus.COMPLETED else ApplicationStatus.CONFIRMED
    "REJECTED" -> ApplicationStatus.REJECTED
    "CANCELLED" -> ApplicationStatus.CANCELED
    "CLOSED" -> ApplicationStatus.AUTO_CLOSED
    else -> ApplicationStatus.REVIEWING
}

private fun activitySummary(type: String?, title: String): String =
    listOfNotNull(type.toActivityType()?.label, title.takeIf { it.isNotBlank() }).joinToString(" · ")

fun ApplicationDto.toApplication(imageUrls: ImageUrlResolver, today: LocalDate = LocalDate.now(seoul)): Application {
    val start = startDate.toDate() ?: today
    val end = endDate.toDate() ?: start
    val s = space
    val region = s?.region.toRegion()
    val status = appStatus(status, end, today)
    val agreed = status == ApplicationStatus.CONFIRMED || status == ApplicationStatus.COMPLETED
    return Application(
        id = id.toString(),
        number = id.toString(),
        spaceId = s?.id?.toString().orEmpty(),
        spaceName = s?.title.orEmpty(),
        spaceEmoji = region.emoji(),
        placeholder = region.placeholder(),
        activitySummary = activitySummary(activityType, activityTitle),
        start = start,
        end = end,
        people = headcount,
        proposedPrice = pendingOfferAmount ?: totalPrice,
        appliedAt = createdAt.dotDate(),
        status = status,
        conversationId = applicationConversationRef(id, conversationId),
        finalPrice = totalPrice.takeIf { agreed },
        rejectReason = statusReason.takeIf { status == ApplicationStatus.REJECTED },
        conflictAt = decidedAt.dotDate().takeIf { status == ApplicationStatus.AUTO_CLOSED && it.isNotEmpty() },
        completedAt = if (status == ApplicationStatus.COMPLETED) end else null,
        thumbnailUrl = imageUrls.resolve(s?.thumbnailUrl),
        negotiation = NegotiationStatus.from(negotiationStatus),
        respondingSide = respondingSide,
        offerableSides = offerableSides.toSet(),
        offers = offers.map { it.toOfferEntry() },
    )
}

/** 제안 내역 한 줄. 신청자가 보낸 제안이 "내 제안"이다(창작자 화면 기준). */
fun PriceOfferDto.toOfferEntry(): OfferEntry = OfferEntry(
    id = id.toString(),
    fromMe = proposerSide == "APPLICANT",
    proposerName = proposerName,
    amount = amount,
    message = message.orEmpty(),
    at = createdAt.toDateTime()?.let { "%02d.%02d %02d:%02d".format(it.monthValue, it.dayOfMonth, it.hour, it.minute) }.orEmpty(),
    accepted = acceptedAt != null,
    rejected = rejectedAt != null,
    rejectionMessage = rejectionMessage.orEmpty(),
)

/** 알림 종류 코드 → 앱 알림함 분류. 가격 제안 관련 알림은 항상 신청 상세(PRICE_OFFER)로 이동한다. */
fun NotificationDto.toInboxItem(now: LocalDateTime = LocalDateTime.now(seoul)): InboxItem {
    val kind = when (type) {
        "PRICE_OFFER_RECEIVED", "PRICE_OFFER_ACCEPTED", "PRICE_OFFER_REJECTED" -> InboxKind.PRICE_OFFER
        "APPLICATION_APPROVED" -> InboxKind.CONFIRMED
        "APPLICATION_REJECTED" -> InboxKind.REJECTED
        "APPLICATION_CLOSED" -> InboxKind.AUTO_CANCELED
        "REVIEW_REQUEST" -> InboxKind.REVIEW_REQUEST
        "CHAT_MESSAGE" -> InboxKind.MESSAGE
        else -> InboxKind.PRICE_OFFER
    }
    val rawTargetId = if (kind == InboxKind.MESSAGE) conversationId else applicationId
    return InboxItem(
        id = id.toString(),
        kind = kind,
        title = title.ifBlank { if (kind == InboxKind.MESSAGE) "새 메시지" else "신청 알림" },
        body = body,
        time = createdAt.agoLabel(now),
        unread = !read,
        targetId = rawTargetId?.takeIf { it > 0 }?.toString().orEmpty(),
    )
}

fun ApplicationSummaryDto.toApplication(imageUrls: ImageUrlResolver, today: LocalDate = LocalDate.now(seoul)): Application {
    val start = startDate.toDate() ?: today
    val end = endDate.toDate() ?: start
    val status = appStatus(status, end, today)
    val agreed = status == ApplicationStatus.CONFIRMED || status == ApplicationStatus.COMPLETED
    return Application(
        id = id.toString(),
        number = id.toString(),
        spaceId = spaceId.toString(),
        spaceName = spaceTitle,
        spaceEmoji = Region.BAEGOT.emoji(),
        placeholder = Region.BAEGOT.placeholder(),
        activitySummary = activitySummary(activityType, activityTitle),
        start = start,
        end = end,
        people = 1,
        proposedPrice = totalPrice,
        appliedAt = createdAt.dotDate(),
        status = status,
        conversationId = applicationConversationRef(id, conversationId),
        finalPrice = totalPrice.takeIf { agreed },
        completedAt = if (status == ApplicationStatus.COMPLETED) end else null,
        thumbnailUrl = imageUrls.resolve(thumbnailUrl),
        negotiation = NegotiationStatus.from(negotiationStatus),
    )
}

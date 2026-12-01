package com.dasisiheung.android.core.data.explore

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/*
 * FAKE: 03 탐색·신청 모의 저장소. 문구와 데이터는 Figma 시안 예시다.
 * 서버 계약이 확정되면 같은 인터페이스의 실제 구현으로 바꾼다(DI 바인딩만 교체).
 */

private const val FAKE_LATENCY = 400L

private val railLight = Equipment("전시 레일 조명", "천장 레일등 12구 기본 제공", EquipmentStatus.INCLUDED)
private val projector = Equipment("빔 프로젝터", "1일 10,000원 · 신청 시 선택", EquipmentStatus.EXTRA)
private val displayStand = Equipment("상품 디스플레이 매대", "공간에 없어요 · 직접 지참", EquipmentStatus.BRING_OWN)
private val speaker = Equipment("음향 스피커", "구비 여부 미등록 · 문의 필요", EquipmentStatus.UNKNOWN)
private val defaultRules = listOf(
    "퇴실 시 이용 전 상태로 원상복구해 주세요 (사진 기록 필수)",
    "취소·환불 정책은 신청 확정 전에 제공자와 확인해 주세요",
)

/** Figma 시안에 나온 공간들. 목록 지연 로딩을 보여 주려고 [FakeSpaceRepository]가 24곳으로 늘린다. */
val FakeSpaces: List<Space> = listOf(
    Space(
        "s1", "배곧 아브뉴프랑 팝업스토어 1층", Region.BAEGOT, listOf(ActivityType.POPUP, ActivityType.EXHIBIT), 80, 20,
        30_000, "일", true, 4.6, 14, listOf("금액 협의", "조명·냉난방 포함"), "경기도 시흥시 배곧4로 32-27", true,
        "🏬", 0xFFF7D9C2 to 0xFFE7A47C, 5, setOf(Facility.AIR_CONDITIONER, Facility.ELECTRICITY, Facility.WIFI),
        setOf(QuickTag.NEGOTIABLE, QuickTag.FREE_PARKING), listOf(railLight, projector, displayStand, speaker),
        SpaceHost("아브뉴프랑 운영팀", "응답률 98% · 보통 1시간 이내 응답", "c1"), defaultRules, 0.42f, 0.45f, "배곧 팝업 3만",
        latitude = 37.3696, longitude = 126.7279,
    ),
    Space(
        "s2", "정왕역 인근 공방 갤러리", Region.JEONGWANG, listOf(ActivityType.EXHIBIT, ActivityType.CLASS), 45, 12,
        25_000, "일", false, 4.9, 8, listOf("빔 프로젝터"), "경기도 시흥시 정왕대로 233", true,
        "🎨", 0xFFD7E8DA to 0xFF93BFA0, 4, setOf(Facility.ELECTRICITY, Facility.TABLE_CHAIR, Facility.WIFI),
        setOf(QuickTag.NEAR_STATION, QuickTag.PHOTO_OK), listOf(railLight, projector),
        SpaceHost("정왕 공방 갤러리", "응답률 95% · 보통 2시간 이내 응답", "c3"), defaultRules, 0.25f, 0.13f, "정왕 공방 2.5만",
        latitude = 37.3518, longitude = 126.7429,
    ),
    Space(
        "s3", "거북섬 마리나 선셋 스튜디오", Region.GEOBUKSEOM, listOf(ActivityType.EXPERIENCE, ActivityType.EXHIBIT), 110, 30,
        null, "일", true, 5.0, 3, listOf("바다뷰"), "경기도 시흥시 거북섬중앙로 52", false,
        "🌅", 0xFFC9DEF2 to 0xFF7AA6D3, 6, setOf(Facility.PARKING, Facility.AIR_CONDITIONER, Facility.TABLE_CHAIR),
        setOf(QuickTag.PHOTO_OK, QuickTag.FREE_PARKING), listOf(railLight, speaker),
        SpaceHost("거북섬 마리나 스튜디오", "응답률 90% · 보통 하루 안에 응답", "c4"), defaultRules, 0.75f, 0.55f, "거북섬 요금 확인",
        latitude = 37.3228, longitude = 126.6830,
    ),
    Space(
        "s4", "정왕 먹자골목 루프탑", Region.JEONGWANG, listOf(ActivityType.MEETUP, ActivityType.POPUP), 60, 25,
        32_000, "일", false, 4.7, 21, emptyList(), "경기도 시흥시 마유로 410", true,
        "🌃", 0xFFE6DAF3 to 0xFFAE93D6, 3, setOf(Facility.TABLE_CHAIR, Facility.WIFI),
        setOf(QuickTag.NEAR_STATION), listOf(speaker, displayStand),
        SpaceHost("루프탑 운영자", "응답률 92% · 보통 3시간 이내 응답", "c6"), defaultRules, 0.66f, 0.19f, "정왕 먹자골목 3.2만",
        latitude = 37.3452, longitude = 126.7367,
    ),
    Space(
        "s5", "오이도 바다뷰 2층", Region.GEOBUKSEOM, listOf(ActivityType.EXHIBIT, ActivityType.MEETUP), 70, 18,
        50_000, "일", true, 4.5, 11, listOf("바다뷰", "금액 협의"), "경기도 시흥시 오이도로 175", true,
        "🌊", 0xFFC9DEF2 to 0xFF7AA6D3, 5, setOf(Facility.PARKING, Facility.AIR_CONDITIONER, Facility.WIFI),
        setOf(QuickTag.NEGOTIABLE, QuickTag.PHOTO_OK), listOf(railLight, projector, speaker),
        SpaceHost("오이도 빨강등대 스튜디오", "응답률 97% · 보통 1시간 이내 응답", "c2"), defaultRules, 0.12f, 0.85f, "오이도 5만",
        latitude = 37.3459, longitude = 126.6879,
    ),
    Space(
        "s6", "배곧 카페거리 모퉁이 상가", Region.BAEGOT, listOf(ActivityType.POPUP, ActivityType.CLASS), 38, 10,
        28_000, "일", false, 4.4, 9, listOf("조명 포함"), "경기도 시흥시 배곧3로 8", false,
        "☕", 0xFFF3E3B5 to 0xFFD6B25C, 4, setOf(Facility.ELECTRICITY, Facility.AIR_CONDITIONER),
        setOf(QuickTag.FREE_PARKING), listOf(railLight, displayStand),
        SpaceHost("배곧 상가 관리단", "응답률 88% · 보통 하루 안에 응답", "c7"), defaultRules, 0.25f, 0.76f, "배곧 카페거리 2.8만",
        latitude = 37.3665, longitude = 126.7245,
    ),
)

/**
 * 제공자가 공개를 잠시 멈춘 공간(05 ACT-03 '정왕역 창고형 팝업터'). 탐색 목록에는 나오지 않고
 * 이미 찜한 사람의 찜한 공간에만 '지금은 비공개예요'로 남는다.
 */
val FakePausedSpace: Space = FakeSpaces[3].copy(
    id = "s99", name = "정왕역 창고형 팝업터", activities = listOf(ActivityType.POPUP, ActivityType.EXHIBIT),
    areaM2 = 95, capacity = 30, pricePerUnit = 35_000, highlights = emptyList(), emoji = "📦", paused = true,
)

/** 지역·분류를 섞어 목록을 24곳으로 늘린다(지연 로딩 예시). */
private val allSpaces: List<Space> = FakeSpaces + (1..18).map { i ->
    val base = FakeSpaces[i % FakeSpaces.size]
    val angle = i * 0.9
    base.copy(
        id = "s${FakeSpaces.size + i}",
        name = "${base.region.label} 빈 상가 ${i}호",
        pricePerUnit = base.pricePerUnit?.let { it + i * 1_000 },
        rating = (40 + i % 10) / 10.0,
        reviewCount = 2 + i,
        highlights = emptyList(),
        availableToday = i % 3 != 0,
        latitude = base.latitude + kotlin.math.sin(angle) * 0.0045,
        longitude = base.longitude + kotlin.math.cos(angle) * 0.0055,
    )
}

/** 2026년 11~12월 중 이미 확정된 날짜(공간마다 같다고 가정). */
private val booked: Set<LocalDate> = listOf(7, 8, 14, 15, 21).map { LocalDate.of(2026, 11, it) }.toSet() +
    listOf(12, 13, 24, 25).map { LocalDate.of(2026, 12, it) }.toSet()

private fun Space.matches(f: SpaceFilter): Boolean {
    if (paused) return false
    val k = f.keyword.trim()
    if (k.isNotEmpty() && !name.contains(k) && activities.none { it.label.contains(k) } && !region.label.contains(k)) return false
    if (f.regions.isNotEmpty() && region !in f.regions) return false
    if (f.activities.isNotEmpty() && activities.none { it in f.activities }) return false
    if (f.headcount?.let { capacity < it } == true) return false
    if (f.dateRange?.let { (start, end) -> booked.any { it in start..end } } == true) return false
    if (!facilities.containsAll(f.facilities)) return false
    if (!quickTags.containsAll(f.quickTags)) return false
    when (val b = f.budget) {
        null -> Unit
        BudgetPreset.NEGOTIABLE -> if (!negotiable) return false
        else -> {
            val max = b.max
            if (pricePerUnit == null || (max != null && pricePerUnit > max)) return false
        }
    }
    // 최소·최대 금액은 가격이 있는 공간에만 적용한다('가격 문의'는 남긴다).
    if (pricePerUnit != null && (pricePerUnit < f.minPrice || pricePerUnit > f.maxPrice)) return false
    return true
}

class FakeSpaceRepository : SpaceRepository {
    /** 넣은 순서를 지키는 Set(마지막이 가장 최근에 찜한 공간). 처음 값은 Figma ACT-03 예시다. */
    private val favs = MutableStateFlow<Set<String>>(linkedSetOf("s99", "s2", "s1"))
    override val favorites: StateFlow<Set<String>> = favs.asStateFlow()
    private val recent = MutableStateFlow(listOf("팝업", "공방"))
    override val recentSearches: StateFlow<List<String>> = recent.asStateFlow()

    override suspend fun search(filter: SpaceFilter, sort: SpaceSort, page: Int, pageSize: Int): SpacePage {
        delay(FAKE_LATENCY)
        val matched = allSpaces.filter { it.matches(filter) }.let { list ->
            when (sort) {
                SpaceSort.LATEST -> list
                SpaceSort.PRICE_LOW -> list.sortedBy { it.pricePerUnit ?: Int.MAX_VALUE }
                SpaceSort.PRICE_HIGH -> list.sortedByDescending { it.pricePerUnit ?: -1 }
                SpaceSort.POPULAR -> list.sortedByDescending { it.reviewCount }
            }
        }
        val from = page * pageSize
        val items = matched.drop(from).take(pageSize)
        return SpacePage(items, matched.size, hasMore = from + items.size < matched.size)
    }

    override suspend fun space(id: String): Space? {
        delay(FAKE_LATENCY)
        return allSpaces.firstOrNull { it.id == id } ?: FakePausedSpace.takeIf { it.id == id }
    }

    override suspend fun popular(): List<Space> {
        delay(FAKE_LATENCY)
        return FakeSpaces.take(4)
    }

    override suspend fun nearby(region: Region?): List<Space> {
        delay(FAKE_LATENCY)
        return FakeSpaces.filter { region == null || it.region == region }.take(3)
    }

    override suspend fun beforeAfter(): List<BeforeAfter> {
        delay(FAKE_LATENCY)
        return FakeBeforeAfter
    }

    override suspend fun themes(activity: ActivityType): List<ThemeArea> {
        delay(FAKE_LATENCY)
        return FakeThemes[activity].orEmpty()
    }

    override suspend fun reviewSummary(spaceId: String): ReviewSummary {
        delay(FAKE_LATENCY)
        return ReviewSummary(4.6, 14, mapOf(5 to 10, 4 to 3, 3 to 1, 2 to 0, 1 to 0))
    }

    override suspend fun reviews(spaceId: String, sort: ReviewSort): List<Review> {
        delay(FAKE_LATENCY)
        return when (sort) {
            ReviewSort.LATEST -> FakeReviews
            ReviewSort.RATING -> FakeReviews.sortedByDescending { it.rating }
            ReviewSort.PHOTO_ONLY -> FakeReviews.filter { it.hasPhotoRecord }
        }
    }

    override suspend fun bookedDates(spaceId: String): Set<LocalDate> = booked

    override suspend fun toggleFavorite(spaceId: String): Boolean {
        var added = false
        favs.update { if (spaceId in it) it - spaceId else { added = true; it + spaceId } }
        return added
    }

    override fun addRecentSearch(keyword: String) {
        val k = keyword.trim()
        if (k.isNotEmpty()) recent.update { (listOf(k) + it.filterNot { o -> o == k }).take(10) }
    }

    override fun removeRecentSearch(keyword: String) = recent.update { it - keyword }
    override fun clearRecentSearches() { recent.value = emptyList() }
}

val FakeBeforeAfter = listOf(
    BeforeAfter("s1", "배곧 아브뉴프랑 1층", "이전 · 빈 상가", "지금 · 도예 마켓", "비어 있던 1층 상가에서 이번 주말 도예 마켓이 열려요", "🏚️", "🏺", 0xFFF7D9C2 to 0xFFE7A47C),
    BeforeAfter("s2", "정왕역 공방 갤러리", "이전 · 빈 상가", "지금 · 일러스트 전시", "역 앞 빈 점포가 동네 작가들의 전시장이 됐어요", "🏚️", "🖼️", 0xFFD7E8DA to 0xFF93BFA0),
    BeforeAfter("s5", "오이도 바다뷰 2층", "이전 · 빈 상가", "지금 · 플리마켓", "바다가 보이는 2층에서 주말 플리마켓이 열렸어요", "🏚️", "🛍️", 0xFFC9DEF2 to 0xFF7AA6D3),
)

val FakeThemes: Map<ActivityType, List<ThemeArea>> = mapOf(
    ActivityType.POPUP to listOf(
        ThemeArea("t1", "정왕 먹자골목", Region.JEONGWANG, "정왕역 인근", 4, listOf("음식·주점 밀집", "저녁 유동 많음"), "저녁 방문객이 많아 단기 팝업 판매 노출에 유리해요.", "25,000~35,000원 / 일"),
        ThemeArea("t2", "배곧 카페·디저트 거리", Region.BAEGOT, "아브뉴프랑 인근", 3, listOf("카페·디저트 밀집", "주말 가족 방문"), "주말 가족 방문이 많아 소품·디저트 팝업과 잘 맞아요.", "30,000원대 / 일"),
    ),
    ActivityType.EXHIBIT to listOf(
        ThemeArea("t3", "정왕역 공방 골목", Region.JEONGWANG, "정왕역 도보 5분", 5, listOf("공방 밀집", "평일 유동 많음"), "공방과 화방이 모여 있어 작은 전시를 열기 좋아요.", "20,000~30,000원 / 일"),
    ),
    ActivityType.CLASS to listOf(
        ThemeArea("t4", "배곧 학원가", Region.BAEGOT, "배곧중앙공원 인근", 2, listOf("학원 밀집", "방과 후 유동"), "아이와 함께 오는 부모가 많아 체험 클래스에 알맞아요.", "25,000원대 / 일"),
    ),
    ActivityType.MEETUP to listOf(
        ThemeArea("t5", "오이도 해안 산책로", Region.GEOBUKSEOM, "오이도 빨강등대 인근", 3, listOf("관광객 많음", "주말 저녁 붐빔"), "주말 저녁 모임과 소규모 파티 장소로 많이 찾아요.", "40,000~50,000원 / 일"),
    ),
    ActivityType.EXPERIENCE to listOf(
        ThemeArea("t6", "거북섬 마리나 상가", Region.GEOBUKSEOM, "거북섬 마리나 앞", 6, listOf("넓은 상가", "주차 편리"), "넓고 조용한 빈 상가가 많아 장기 작업실로 쓰기 좋아요.", "가격 문의"),
    ),
)

val FakeReviews = listOf(
    Review("r1", "도예가", "2026.10.12", ActivityType.POPUP, 3, 5.0, "조명이 좋아서 도자기가 예쁘게 보였어요. 원상복구 기준을 사진으로 미리 알려 주셔서 편했어요.", true),
    Review("r2", "레더빌", "2026.10.03", ActivityType.CLASS, 1, 4.0, "위치가 좋아서 지나가던 손님이 많았어요. 주말 주차가 조금 아쉬웠어요.", true),
    Review("r3", "한지공방", "2026.09.21", ActivityType.EXHIBIT, 2, 4.0, "공간이 깔끔하고 제공자분 응답이 빨랐어요.", false),
)

val FakeInbox = listOf(
    InboxItem("i1", InboxKind.CONFIRMED, "예약이 확정됐어요", "오이도 바다뷰 2층 · 10.25 (1일) 예약이 확정됐어요. 이용 안내를 확인해 주세요.", "10분 전", true, "a2"),
    InboxItem("i2", InboxKind.MESSAGE, "새 메시지", "배곧 아브뉴프랑 제공자: 그럼 85,000원에 빔 프로젝터를 무료로 포함해 드릴게요.", "30분 전", true, "c1"),
    InboxItem("i3", InboxKind.REJECTED, "신청이 승인되지 않았어요", "거북섬 마리나 선셋 스튜디오 · 제공자가 남긴 사유를 확인해 주세요.", "어제", false, "a3"),
    InboxItem("i4", InboxKind.AUTO_CANCELED, "신청이 자동 취소됐어요", "배곧 아브뉴프랑 팝업A · 겹치는 기간에 다른 신청이 확정됐어요.", "어제", false, "a5"),
    InboxItem("i5", InboxKind.REVIEW_REQUEST, "후기를 남겨 주세요", "정왕역 인근 공방 갤러리 이용이 끝났어요. 13일 안에 후기를 쓸 수 있어요.", "10.06", false, "a4"),
    InboxItem("i6", InboxKind.PRICE_CHANGED, "찜한 공간의 가격이 바뀌었어요", "배곧 아브뉴프랑 팝업스토어 1층 · 1일 30,000원 → 28,000원", "10.05", false, "s1"),
)

/** Figma 시안의 신청 상세 예시들(상태별 한 건씩). */
val FakeApplications: List<Application> = listOf(
    Application("a1", "20261016-01", "s1", "배곧 아브뉴프랑 팝업A", "🏬", 0xFFF7D9C2 to 0xFFE7A47C, "팝업 판매 · 공예품",
        LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 3), 20, 80_000, "2026.10.16", ApplicationStatus.REVIEWING, "c1"),
    Application("a2", "20261012-03", "s5", "오이도 바다뷰 2층", "🌊", 0xFFC9DEF2 to 0xFF7AA6D3, "전시 · 사진전",
        LocalDate.of(2026, 10, 25), LocalDate.of(2026, 10, 25), 10, 50_000, "2026.10.12", ApplicationStatus.CONFIRMED, "c2", finalPrice = 50_000),
    Application("a3", "20261020-02", "s3", "거북섬 마리나 선셋 스튜디오", "🌅", 0xFFC9DEF2 to 0xFF7AA6D3, "작업실 · 촬영",
        LocalDate.of(2026, 11, 8), LocalDate.of(2026, 11, 9), 6, 0, "2026.10.20", ApplicationStatus.REJECTED, "c4",
        rejectReason = "해당 기간에 공간 정비가 예정되어 있어 이용이 어려워요."),
    Application("a4", "20261001-05", "s1", "배곧 아브뉴프랑 팝업A", "🏬", 0xFFF7D9C2 to 0xFFE7A47C, "팝업 판매 · 공예품",
        LocalDate.of(2026, 10, 10), LocalDate.of(2026, 10, 12), 20, 90_000, "2026.10.01", ApplicationStatus.COMPLETED, "c1", finalPrice = 90_000),
    Application("a5", "20261016-01", "s1", "배곧 아브뉴프랑 팝업A", "🏬", 0xFFF7D9C2 to 0xFFE7A47C, "팝업 판매 · 공예품",
        LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 3), 20, 80_000, "2026.10.16 10:20", ApplicationStatus.AUTO_CLOSED, "c1",
        conflictAt = "2026.10.18", remainingDates = listOf(LocalDate.of(2026, 11, 1))),
    // 05 내 활동: 어제 이용 완료 처리돼 후기를 쓸 수 있는 신청(ACT-01 '후기 작성 · 13일 남음'). 날짜는 오늘 기준이다.
    Application("a6", "20260930-02", "s2", "정왕역 인근 공방 갤러리", "🎨", 0xFFD7E8DA to 0xFF93BFA0, "체험 클래스 · 원데이 클래스",
        LocalDate.now().minusDays(2), LocalDate.now().minusDays(2), 8, 40_000, "2026.09.30", ApplicationStatus.COMPLETED, "c3",
        finalPrice = 40_000, completedAt = LocalDate.now().minusDays(1)),
    // 05 내 활동: 후기를 이미 쓴 이용(ACT-04 '정왕역 인근 공방 갤러리' 후기).
    Application("a7", "20261005-01", "s2", "정왕역 인근 공방 갤러리", "🎨", 0xFFD7E8DA to 0xFF93BFA0, "체험 클래스 · 원데이 클래스",
        LocalDate.of(2026, 10, 10), LocalDate.of(2026, 10, 10), 6, 40_000, "2026.10.05", ApplicationStatus.COMPLETED, "c3",
        finalPrice = 40_000, completedAt = LocalDate.of(2026, 10, 11)),
)

/** 내 신청 내역 정렬: 할 일이 남은 신청(검토 중·확정)을 위로, 끝난 신청을 아래로. */
private val MY_APPLICATION_ORDER = listOf(
    ApplicationStatus.REVIEWING, ApplicationStatus.CONFIRMED, ApplicationStatus.COMPLETED, ApplicationStatus.AUTO_CLOSED, ApplicationStatus.REJECTED,
)

class FakeApplicationRepository(
    /** 오늘 날짜. 테스트에서 3일 전 규칙을 확인하려고 바꿀 수 있게 둔다. */
    private val today: () -> LocalDate = { LocalDate.now() },
) : ApplicationRepository {
    private val apps = MutableStateFlow(FakeApplications.associateBy { it.id })
    private val _draft = MutableStateFlow<ApplicationDraft?>(null)
    override val draft: StateFlow<ApplicationDraft?> = _draft.asStateFlow()
    private var seq = 1

    /** 다음 [submit]을 실패시킨다(APP 신청 실패 화면 확인용). */
    var failNextSubmit = false

    override fun startDraft(spaceId: String) {
        if (_draft.value?.spaceId != spaceId) _draft.value = ApplicationDraft(spaceId)
    }

    override fun updateDraft(transform: (ApplicationDraft) -> ApplicationDraft) = _draft.update { it?.let(transform) }

    override suspend fun saveDraft() = delay(FAKE_LATENCY)

    override suspend fun submit(): Application {
        delay(FAKE_LATENCY * 3)
        if (failNextSubmit) {
            failNextSubmit = false
            error("network")
        }
        val d = checkNotNull(_draft.value) { "draft" }
        val space = allSpaces.first { it.id == d.spaceId }
        val app = Application(
            id = "new${seq++}", number = "20261103-0$seq", spaceId = space.id, spaceName = space.name,
            spaceEmoji = space.emoji, placeholder = space.placeholder, activitySummary = d.purpose,
            start = checkNotNull(d.start), end = checkNotNull(d.end), people = d.people,
            proposedPrice = d.price.toIntOrNull() ?: 0, appliedAt = "2026.11.03", status = ApplicationStatus.REVIEWING,
            conversationId = space.host.conversationId,
        )
        apps.update { it + (app.id to app) }
        _draft.value = null
        return app
    }

    override suspend fun application(id: String): Application? {
        delay(FAKE_LATENCY)
        return apps.value[id]
    }

    override suspend fun myApplications(): List<Application> {
        delay(FAKE_LATENCY)
        return apps.value.values
            .filter { it.status != ApplicationStatus.CANCELED }
            .sortedWith(compareBy<Application> { MY_APPLICATION_ORDER.indexOf(it.status) }.thenByDescending { it.appliedAt })
    }

    override suspend fun cancelApplication(id: String) {
        delay(FAKE_LATENCY)
        apps.update { m -> m[id]?.let { m + (id to it.copy(status = ApplicationStatus.CANCELED)) } ?: m }
    }

    override suspend fun cancelReservation(id: String): CancelResult {
        delay(FAKE_LATENCY)
        val app = apps.value[id] ?: return CancelResult.NEEDS_NEGOTIATION
        // 정의서: 이용 3일 전까지 무료 취소, 그 뒤에는 제공자와 협의한다.
        if (ChronoUnit.DAYS.between(today(), app.start) < 3) return CancelResult.NEEDS_NEGOTIATION
        apps.update { it + (id to app.copy(status = ApplicationStatus.CANCELED)) }
        return CancelResult.CANCELED
    }

    override suspend fun acceptOffer(applicationId: String): Application {
        delay(FAKE_LATENCY)
        val app = checkNotNull(apps.value[applicationId]).copy(
            negotiation = NegotiationStatus.AGREED,
            respondingSide = null,
            offerableSides = emptySet(),
        )
        apps.update { it + (applicationId to app) }
        return app
    }

    override suspend fun rejectOffer(applicationId: String, message: String): Application {
        delay(FAKE_LATENCY)
        val cur = checkNotNull(apps.value[applicationId])
        val trimmed = message.trim()
        val updatedOffers = if (cur.offers.isNotEmpty()) {
            val idx = cur.offers.indexOfLast { !it.accepted && !it.rejected }
            if (idx >= 0) cur.offers.mapIndexed { i, o ->
                if (i == idx) o.copy(rejected = true, rejectionMessage = trimmed) else o
            } else cur.offers
        } else cur.offers
        val app = cur.copy(
            negotiation = NegotiationStatus.OFFER_REJECTED,
            respondingSide = null,
            offerableSides = setOf("APPLICANT", "PROVIDER"),
            offers = updatedOffers,
        )
        apps.update { it + (applicationId to app) }
        return app
    }

    override suspend fun counterOffer(applicationId: String, amount: Int, message: String): Application {
        delay(FAKE_LATENCY)
        val app = checkNotNull(apps.value[applicationId]).copy(
            proposedPrice = amount,
            negotiation = NegotiationStatus.WAITING_PROVIDER,
            respondingSide = "PROVIDER",
            offerableSides = setOf("PROVIDER"),
        )
        apps.update { it + (applicationId to app) }
        return app
    }

    override suspend fun applyAgreement(applicationId: String, agreement: PriceAgreement): Application {
        delay(FAKE_LATENCY)
        val app = checkNotNull(apps.value[applicationId]).copy(proposedPrice = agreement.price)
        apps.update { it + (applicationId to app) }
        return app
    }
}

class FakeInboxRepository : InboxRepository {
    private val itemsState = MutableStateFlow(FakeInbox)

    override suspend fun items(): List<InboxItem> {
        delay(FAKE_LATENCY)
        return itemsState.value
    }

    override suspend fun unreadCount(): Int {
        delay(FAKE_LATENCY)
        return itemsState.value.count { it.unread }
    }

    override suspend fun markRead(id: String) {
        delay(FAKE_LATENCY)
        itemsState.update { list -> list.map { if (it.id == id) it.copy(unread = false) else it } }
    }

    override suspend fun markAllRead() {
        delay(FAKE_LATENCY)
        itemsState.update { list -> list.map { it.copy(unread = false) } }
    }
}

/** Figma 대화방 예시(배곧 아브뉴프랑 제공자). 다른 대화도 같은 내용으로 보여 준다. */
val FakeChatRoom = ChatRoom(
    id = "c1",
    title = "배곧 아브뉴프랑 제공자",
    date = "2026.10.16",
    applicationId = "a1",
    agreement = PriceAgreement(85_000, "제공자가 빔 프로젝터 무료 사용을 포함해 제안했어요.", "빔 프로젝터 포함"),
    messages = listOf(
        ChatMessage("m1", false, "안녕하세요! 11월 팝업 신청서 확인했어요. 3일 등록가는 90,000원인데 조정 가능해요.", "10:24"),
        ChatMessage("m2", true, "80,000원은 3일 기준이에요. 빔 프로젝터도 쓸 수 있을까요?", "10:31"),
        ChatMessage("m3", false, "그럼 85,000원에 빔 프로젝터를 무료로 포함해 드릴게요. 퇴실 때 원상복구 사진만 부탁드려요.", "10:40"),
        ChatMessage("m4", true, "네, 프로젝터 포함 조건 좋아요! 합의안에 동의할게요.", "10:42"),
    ),
)

class FakeChatRoomRepository : ChatRoomRepository {
    private val rooms = MutableStateFlow(mapOf<String, ChatRoom>())

    override suspend fun room(id: String): ChatRoom {
        delay(FAKE_LATENCY)
        return rooms.value[id] ?: FakeChatRoom.copy(id = id).also { r -> rooms.update { it + (id to r) } }
    }

    override suspend fun send(roomId: String, text: String): ChatMessage {
        delay(FAKE_LATENCY / 2)
        val msg = ChatMessage("m${System.nanoTime()}", true, text.trim(), "10:43")
        rooms.update { m -> m[roomId]?.let { m + (roomId to it.copy(messages = it.messages + msg)) } ?: m }
        return msg
    }

    override suspend fun proposePrice(roomId: String, price: Int, note: String) = delay(FAKE_LATENCY)
    override suspend fun block(roomId: String) = delay(FAKE_LATENCY)
}

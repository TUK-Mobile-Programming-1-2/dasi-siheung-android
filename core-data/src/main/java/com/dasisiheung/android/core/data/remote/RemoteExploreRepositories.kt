package com.dasisiheung.android.core.data.remote

import com.dasisiheung.android.core.data.auth.AuthRepository
import com.dasisiheung.android.core.data.auth.SessionState
import com.dasisiheung.android.core.data.explore.AccountScoped
import com.dasisiheung.android.core.data.explore.ActivityType
import com.dasisiheung.android.core.data.explore.Application
import com.dasisiheung.android.core.data.explore.ApplicationDraft
import com.dasisiheung.android.core.data.explore.ApplicationRepository
import com.dasisiheung.android.core.data.explore.ApplicationStatus
import com.dasisiheung.android.core.data.explore.BeforeAfter
import com.dasisiheung.android.core.data.explore.BudgetPreset
import com.dasisiheung.android.core.data.explore.CancelResult
import com.dasisiheung.android.core.data.explore.ChatMessage
import com.dasisiheung.android.core.data.explore.ChatRoom
import com.dasisiheung.android.core.data.explore.ChatRoomRepository
import com.dasisiheung.android.core.data.explore.Facility
import com.dasisiheung.android.core.data.explore.InboxItem
import com.dasisiheung.android.core.data.explore.InboxRepository
import com.dasisiheung.android.core.data.explore.PriceAgreement
import com.dasisiheung.android.core.data.explore.QuickTag
import com.dasisiheung.android.core.data.explore.Region
import com.dasisiheung.android.core.data.explore.Review
import com.dasisiheung.android.core.data.explore.ReviewSort
import com.dasisiheung.android.core.data.explore.ReviewSummary
import com.dasisiheung.android.core.data.explore.Space
import com.dasisiheung.android.core.data.explore.SpaceFilter
import com.dasisiheung.android.core.data.explore.SpacePage
import com.dasisiheung.android.core.data.explore.SpaceRepository
import com.dasisiheung.android.core.data.explore.SpaceSort
import com.dasisiheung.android.core.data.explore.ThemeArea
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/*
 * 03 탐색·신청 — 서버 연결 저장소.
 * 서버에 없는 것: 홈 '다시 불 켜진 공간'(전후 사진 카드)과 알림함 → 빈 목록.
 * 서버가 지원하지 않는 필터(빠른 조건 칩 중 '역 근처'·'촬영 가능'·'금액 협의')는 서버에 보내지 않는다.
 */

private const val SERVER_PAGE_MAX = 100

class RemoteSpaceRepository(
    private val api: DasiApi,
    private val auth: AuthRepository,
) : SpaceRepository, AccountScoped {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val favs = MutableStateFlow<Set<String>>(linkedSetOf())
    override val favorites: StateFlow<Set<String>> = favs.asStateFlow()

    /** 찜한 공간 요약. 제공자가 공개를 멈춰 상세가 안 열리는 공간을 '비공개'로 보여 주려고 들고 있는다. */
    private val favoriteSummaries = HashMap<String, Space>()

    private val recent = MutableStateFlow(emptyList<String>())
    override val recentSearches: StateFlow<List<String>> = recent.asStateFlow()

    override fun clearAccountState() {
        favoriteSummaries.clear()
        favs.value = linkedSetOf()
        recent.value = emptyList()
    }

    init {
        scope.launch {
            auth.session.collectLatest { s ->
                if (s is SessionState.LoggedIn) runCatching { loadFavorites() } else favs.value = linkedSetOf()
            }
        }
    }

    /** 서버는 최근에 찜한 순으로 준다고 보고, 이 앱의 규칙(Set의 마지막이 가장 최근)에 맞게 뒤집어 담는다. */
    private suspend fun loadFavorites() {
        val items = ApiCall.call { api.myFavorites(size = SERVER_PAGE_MAX) }.content.map { it.toSpace() }
        favoriteSummaries.clear()
        items.forEach { favoriteSummaries[it.id] = it }
        favs.value = items.map { it.id }.reversed().toCollection(LinkedHashSet())
    }

    override suspend fun search(filter: SpaceFilter, sort: SpaceSort, page: Int, pageSize: Int): SpacePage {
        val facilities = (filter.facilities + listOfNotNull(Facility.PARKING.takeIf { QuickTag.FREE_PARKING in filter.quickTags })).map { it.toApi() }
        val budgetMax = filter.budget?.max
        // 슬라이더 기본 상한은 '제한 없음'이다. 사용자가 낮췄을 때만 서버에 보낸다.
        val sliderMax = filter.maxPrice.takeIf { it < SpaceFilter.DEFAULT_MAX_PRICE }
        val maxPrice = listOfNotNull(budgetMax, sliderMax).minOrNull()
        val minPrice = filter.minPrice.takeIf { it > 0 }
        val serverSort = when (sort) {
            SpaceSort.LATEST -> "LATEST"
            SpaceSort.PRICE_LOW -> "PRICE_ASC"
            SpaceSort.PRICE_HIGH -> "PRICE_DESC"
            SpaceSort.POPULAR -> "POPULAR"
        }
        // 서버는 생활권·활동 분류를 하나씩만 받는다. 여러 개를 골랐으면 조합마다 요청해 합친다.
        val regions: List<Region?> = filter.regions.toList().ifEmpty { listOf(null) }
        val activities: List<ActivityType?> = filter.activities.toList().ifEmpty { listOf(null) }
        val combos = regions.flatMap { r -> activities.map { a -> r to a } }
        val pages = coroutineScope {
            combos.map { (r, a) ->
                async {
                    ApiCall.call {
                        api.spaces(
                            region = r?.toApi(), activityType = a?.toApi(), minPrice = minPrice, maxPrice = maxPrice,
                            facilities = facilities.ifEmpty { null }, keyword = filter.keyword.trim().take(50).ifEmpty { null },
                            headcount = filter.headcount?.coerceIn(1, 500),
                            negotiableOnly = true.takeIf { QuickTag.NEGOTIABLE in filter.quickTags || filter.budget == BudgetPreset.NEGOTIABLE },
                            sort = serverSort, page = page, size = pageSize,
                        )
                    }
                }
            }.awaitAll()
        }
        val merged = pages.flatMap { it.content }.distinctBy { it.id }.let { list ->
            if (pages.size == 1) list else when (sort) {
                SpaceSort.LATEST -> list.sortedByDescending { it.id }
                SpaceSort.PRICE_LOW -> list.sortedBy { it.dailyPrice }
                SpaceSort.PRICE_HIGH -> list.sortedByDescending { it.dailyPrice }
                SpaceSort.POPULAR -> list.sortedByDescending { it.favoriteCount }
            }
        }
        return SpacePage(merged.map { it.toSpace() }, total = pages.sumOf { it.totalElements }.toInt(), hasMore = pages.any { it.hasNext })
    }

    override suspend fun space(id: String): Space? {
        val dto = try {
            ApiCall.call { api.space(id.toLong()) }
        } catch (e: ApiException) {
            // 제공자가 공개를 멈췄거나 삭제한 공간: 찜해 둔 것이면 '비공개'로 남기고, 아니면 없는 공간이다.
            if (e.httpStatus == 404 || e.httpStatus == 403) return favoriteSummaries[id]?.copy(paused = true)
            throw e
        }
        // 서버가 아는 찜 여부와 앱의 찜 목록을 맞춘다.
        favs.update { if (dto.favorited) it + id else it - id }
        return dto.toSpace()
    }

    override suspend fun popular(): List<Space> =
        ApiCall.call { api.spaces(sort = "POPULAR", size = 4) }.content.map { it.toSpace() }

    override suspend fun nearby(region: Region?): List<Space> =
        ApiCall.call { api.spaces(region = region?.toApi(), size = 3) }.content.map { it.toSpace() }

    /** 서버에 전후 사진 홍보 카드 API가 없다. */
    override suspend fun beforeAfter(): List<BeforeAfter> = emptyList()

    /** 서버에 상권 테마 추천 API가 없어, 그 활동을 허용하는 공간을 (생활권, 상권 테마)로 묶어 만든다. */
    override suspend fun themes(activity: ActivityType): List<ThemeArea> {
        val spaces = ApiCall.call { api.spaces(activityType = activity.toApi(), size = SERVER_PAGE_MAX) }.content
        return spaces.groupBy { it.region.toRegion() to it.commercialTheme }.map { (key, group) ->
            val (region, theme) = key
            val prices = group.map { it.dailyPrice }.filter { it > 0 }
            ThemeArea(
                id = "${region.name}-${theme.orEmpty()}",
                name = theme.themeLabel()?.let { "${region.label} $it" } ?: "${region.label} 일대",
                region = region,
                nearby = group.first().address,
                vacantCount = group.size,
                tags = listOfNotNull(theme.themeLabel(), "${activity.label} 가능"),
                description = "${activity.label}을(를) 열 수 있는 공간이 ${group.size}곳 있어요.",
                priceRange = when {
                    prices.isEmpty() -> "가격 문의"
                    prices.min() == prices.max() -> "%,d원 / 일".format(prices.min())
                    else -> "%,d~%,d원 / 일".format(prices.min(), prices.max())
                },
            )
        }.sortedByDescending { it.vacantCount }
    }

    override suspend fun reviewSummary(spaceId: String): ReviewSummary {
        val page = ApiCall.call { api.spaceReviews(spaceId.toLong(), size = SERVER_PAGE_MAX) }
        val ratings = page.content.map { it.rating }
        val distribution = (5 downTo 1).associateWith { star -> ratings.count { it == star } }
        return ReviewSummary(
            average = if (ratings.isEmpty()) 0.0 else ratings.average(),
            count = page.totalElements.toInt(),
            distribution = distribution,
        )
    }

    override suspend fun reviews(spaceId: String, sort: ReviewSort): List<Review> {
        // 서버 후기에는 사진 기록이 없어 '사진 후기만'은 항상 비어 있다.
        if (sort == ReviewSort.PHOTO_ONLY) return emptyList()
        val list = ApiCall.call { api.spaceReviews(spaceId.toLong(), size = SERVER_PAGE_MAX) }.content.map { it.toReview() }
        return if (sort == ReviewSort.RATING) list.sortedByDescending { it.rating } else list
    }

    /**
     * 서버는 '예약 가능한 날짜'(제공자가 연 날짜)를 주고 신청은 그 안에서만 받는다.
     * 달력에서는 오늘부터 1년 중 열려 있지 않은 날을 회색(고를 수 없음)으로 보인다.
     */
    override suspend fun bookedDates(spaceId: String): Set<LocalDate> {
        val open = ApiCall.call { api.space(spaceId.toLong()) }.availableDates.mapNotNull { it.toDate() }.toSet()
        val today = LocalDate.now()
        return (0L..365L).map { today.plusDays(it) }.filter { it !in open }.toSet()
    }

    override suspend fun toggleFavorite(spaceId: String): Boolean {
        val wasOn = spaceId in favs.value
        return try {
            val res = ApiCall.call { if (wasOn) api.unfavorite(spaceId.toLong()) else api.favorite(spaceId.toLong()) }
            favs.update { if (res.favorited) it + spaceId else it - spaceId }
            res.favorited
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // 로그인이 풀렸거나 네트워크가 끊긴 경우: 찜 상태를 바꾸지 않는다.
            wasOn
        }
    }

    override fun addRecentSearch(keyword: String) {
        val k = keyword.trim()
        if (k.isNotEmpty()) recent.update { (listOf(k) + it.filterNot { o -> o == k }).take(10) }
    }

    override fun removeRecentSearch(keyword: String) = recent.update { it - keyword }
    override fun clearRecentSearches() { recent.value = emptyList() }
}

class RemoteApplicationRepository(private val api: DasiApi) : ApplicationRepository, AccountScoped {
    private val _draft = MutableStateFlow<ApplicationDraft?>(null)

    override fun clearAccountState() { _draft.value = null }
    override val draft: StateFlow<ApplicationDraft?> = _draft.asStateFlow()

    override fun startDraft(spaceId: String) {
        if (_draft.value?.spaceId != spaceId) _draft.value = ApplicationDraft(spaceId)
    }

    override fun updateDraft(transform: (ApplicationDraft) -> ApplicationDraft) = _draft.update { it?.let(transform) }

    /** 작성 중 내용은 이미 기기 메모리에 있다. 서버에는 임시저장이 없다. */
    override suspend fun saveDraft() = Unit

    override suspend fun submit(): Application {
        val d = checkNotNull(_draft.value) { "draft" }
        val start = checkNotNull(d.start) { "start" }
        val end = checkNotNull(d.end) { "end" }
        if (end.isBefore(start)) {
            throw ApiException(400, "INVALID_PERIOD", "종료일은 시작일 이후여야 해요.")
        }
        val spaceId = d.spaceId.toLong()
        // 공간이 허용하는 활동·수용 인원·가격 협의/정가 상한·예약 가능일 안에 맞춰 신청한다.
        val space = ApiCall.call { api.space(spaceId) }
        val allowedTypes = space.activityTypes.toSet()
        val chosenType = d.activityType?.toApi()?.takeIf { allowedTypes.isEmpty() || it in allowedTypes }
        val purposeMatched = ActivityType.entries
            .filter { allowedTypes.isEmpty() || it.toApi() in allowedTypes }
            .firstOrNull { d.purpose.contains(it.label) }
            ?.toApi()
        val type = chosenType
            ?: purposeMatched
            ?: space.activityTypes.firstOrNull()
            ?: "POPUP_STORE"
        val apiType = runCatching { com.dasisiheung.android.core.data.remote.ActivityType.valueOf(type) }
            .getOrDefault(com.dasisiheung.android.core.data.remote.ActivityType.POPUP_STORE)

        val openDates = space.availableDates.mapNotNull { it.toDate() }.toSet()
        if (openDates.isNotEmpty()) {
            val daysCount = ChronoUnit.DAYS.between(start, end)
            val closedDay = (0L..daysCount).map { start.plusDays(it) }.firstOrNull { it !in openDates }
            if (closedDay != null) {
                throw ApiException(409, "PERIOD_NOT_AVAILABLE", "고른 기간에 예약할 수 없는 날짜(${closedDay})가 포함돼 있어요.")
            }
        }

        val maxCap = space.maxCapacity?.takeIf { it > 0 }?.coerceAtMost(200) ?: 200
        val headcount = d.people.coerceIn(1, maxCap)
        val days = (ChronoUnit.DAYS.between(start, end) + 1).toInt().coerceAtLeast(1)
        val listTotal = space.dailyPrice.takeIf { it > 0 }?.let { it.toLong() * days }
        // 가격 협의를 받지 않거나 정가가 0원인 공간은 제안 금액 없이 신청한다(정가 0원에 양수 제안 시 INVALID_OFFER_PRICE).
        val negotiable = space.priceNegotiable && listTotal != null
        val rawOffer = d.price.trim().replace(",", "").toIntOrNull()
        val offer = rawOffer?.takeIf { it > 0 && negotiable }
        if (offer != null && listTotal != null && offer.toLong() > listTotal) {
            throw ApiException(400, "INVALID_OFFER_PRICE", "희망 대관료(${offer}원)가 정가 합계(${listTotal}원)를 넘길 수 없어요.")
        }

        val plan = buildString {
            append(d.plan.ifBlank { d.purpose })
            if (d.visitors.isNotBlank()) append("\n예상 방문객: ${d.visitors.trim()}")
            if (offer == null && d.equipment.isNotBlank()) append("\n필요 비품: ${d.equipment.trim()}")
        }.take(2_000) // 서버 기준 활동 계획 최대 2000자
        val dto = ApiCall.call {
            api.apply(
                ApplicationRequest(
                    spaceId = spaceId,
                    activityType = apiType,
                    activityTitle = d.purpose.ifBlank { "이용 신청" }.take(60),
                    plan = plan,
                    headcount = headcount,
                    startDate = start.toString(),
                    endDate = end.toString(),
                    offerAmount = offer,
                    offerMessage = d.equipment.takeIf { it.isNotBlank() && offer != null }?.let { "필요 비품: ${it.trim()}" },
                ),
            )
        }
        _draft.value = null
        return dto.toApplication()
    }

    override suspend fun application(id: String): Application? = try {
        ApiCall.call { api.application(id.toLong()) }.toApplication()
    } catch (e: ApiException) {
        if (e.httpStatus == 404 || e.httpStatus == 403) null else throw e
    }

    override suspend fun myApplications(): List<Application> {
        val order = listOf(ApplicationStatus.REVIEWING, ApplicationStatus.CONFIRMED, ApplicationStatus.COMPLETED, ApplicationStatus.AUTO_CLOSED)
        return ApiCall.call { api.myApplications(size = SERVER_PAGE_MAX) }.content.map { it.toApplication() }
            .filter { it.status != ApplicationStatus.REJECTED && it.status != ApplicationStatus.CANCELED }
            .sortedWith(compareBy<Application> { order.indexOf(it.status) }.thenByDescending { it.id.toLong() })
    }

    override suspend fun cancelApplication(id: String) {
        ApiCall.call { api.cancelApplication(id.toLong(), CancelApplicationRequest()) }
    }

    override suspend fun cancelReservation(id: String): CancelResult {
        val app = ApiCall.call { api.application(id.toLong()) }
        // 제품 규칙: 이용 3일 전까지 무료 취소, 그 뒤에는 제공자와 협의한다(서버는 이용 시작일 전까지 취소를 받는다).
        val start = app.startDate.toDate() ?: return CancelResult.NEEDS_NEGOTIATION
        if (ChronoUnit.DAYS.between(LocalDate.now(), start) < 3) return CancelResult.NEEDS_NEGOTIATION
        ApiCall.call { api.cancelApplication(id.toLong(), CancelApplicationRequest()) }
        return CancelResult.CANCELED
    }

    override suspend fun acceptOffer(applicationId: String): Application =
        ApiCall.call { api.acceptOffer(applicationId.toLong()) }.toApplication()

    override suspend fun rejectOffer(applicationId: String, message: String): Application =
        ApiCall.call { api.rejectOffer(applicationId.toLong(), RejectOfferRequest(message.trim().ifEmpty { null })) }.toApplication()

    /** 역제안(`POST /applications/{id}/offers`). 응답에는 새 협상 상태가 들어 있다. */
    override suspend fun counterOffer(applicationId: String, amount: Int, message: String): Application =
        ApiCall.call { api.offer(applicationId.toLong(), PriceOfferRequest(amount, message.trim().ifEmpty { null })) }.toApplication()

    /** 제공자가 보낸 가격 제안을 받아들인다. */
    override suspend fun applyAgreement(applicationId: String, agreement: PriceAgreement): Application =
        ApiCall.call { api.acceptOffer(applicationId.toLong()) }.toApplication()
}

/** 알림함(GET/POST `/api/v1/notifications`). */
class RemoteInboxRepository(private val api: DasiApi) : InboxRepository {
    override suspend fun items(): List<InboxItem> =
        ApiCall.call { api.notifications(size = SERVER_PAGE_MAX) }.content.map { it.toInboxItem() }

    override suspend fun unreadCount(): Int =
        ApiCall.call { api.unreadNotificationCount() }.count.toInt()

    override suspend fun markRead(id: String) {
        val notificationId = id.toLongOrNull()?.takeIf { it > 0 } ?: return
        ApiCall.call { api.markNotificationRead(notificationId) }
    }

    override suspend fun markAllRead() {
        ApiCall.call { api.markAllNotificationsRead() }
    }
}

/**
 * 1:1 대화방. 대화방 번호는 대화를 열어야 알 수 있어서, 공간 상세·신청에서는 "space-공간번호"로 가리키고
 * 여기서 처음 열 때 서버에 대화를 만든다(이미 있으면 그 대화). 대화 목록에서는 실제 번호가 온다.
 */
class RemoteChatRoomRepository(
    private val api: DasiApi,
    private val badge: UnreadBadge,
    private val blocks: ServerBlockList? = null,
) : ChatRoomRepository, AccountScoped {
    private val conversations = HashMap<String, ConversationDto>()
    private val applicationIds = HashMap<Long, Long>()

    override fun clearAccountState() {
        conversations.clear()
        applicationIds.clear()
    }

    private suspend fun resolve(ref: String): ConversationDto {
        conversations[ref]?.let { return it }
        val conv = if (ref.startsWith("space-")) {
            ApiCall.call { api.openConversation(ref.removePrefix("space-").toLong()) }
        } else if (ref.startsWith("application-")) {
            // 신청에 아직 대화가 없으면 신청에서 바로 연다(이미 있으면 그 대화).
            ApiCall.call { api.openApplicationConversation(ref.removePrefix("application-").toLong()) }
        } else {
            ApiCall.call { api.conversations(size = SERVER_PAGE_MAX) }.content.firstOrNull { it.id.toString() == ref }
                ?: throw ApiException(404, null, "대화를 찾지 못했어요.")
        }
        conversations[ref] = conv
        return conv
    }

    override suspend fun room(id: String): ChatRoom {
        // 차단·읽음 위치는 자주 바뀌므로 들어올 때마다 대화 한 건을 새로 받는다(못 받으면 처음 받은 값).
        val conv = refreshed(resolve(id), id)
        val messages = ApiCall.call { api.messages(conv.id) }
        val app = findApplication(conv.spaceId)
        app?.let { applicationIds[conv.id] = it.id }
        val agreement = app?.takeIf { it.negotiationStatus == "WAITING_APPLICANT" && it.pendingOfferAmount != null }?.let {
            val last = it.offers.lastOrNull { o -> o.proposerSide == "PROVIDER" }
            PriceAgreement(it.pendingOfferAmount!!, last?.message?.takeIf { m -> m.isNotBlank() } ?: "제공자가 가격을 제안했어요.", last?.message.orEmpty())
        }
        // 읽음 처리 직후 하단 탭 배지를 서버 값으로 맞춘다.
        messages.lastOrNull()?.let { last -> runCatching { ApiCall.call { api.markRead(conv.id, ReadRequest(last.id)) } } }
        badge.refresh()
        val negotiable = runCatching { ApiCall.call { api.space(conv.spaceId) }.priceNegotiable }.getOrDefault(true)
        return ChatRoom(
            id = id,
            title = conv.counterpart?.name?.takeIf { it.isNotBlank() } ?: conv.spaceTitle,
            date = messages.firstOrNull()?.createdAt.dotDate().ifEmpty { LocalDate.now().toString().replace('-', '.') },
            applicationId = app?.id?.toString(),
            agreement = agreement,
            messages = messages.map { it.toChatMessage() },
            negotiable = negotiable,
            spaceId = conv.spaceId.takeIf { it != 0L }?.toString(),
            spaceTitle = conv.spaceTitle,
            spaceThumbnailUrl = ImageUrls.resolve(conv.spaceThumbnailUrl),
            counterpartLastReadMessageId = conv.counterpartLastReadMessageId,
            counterpartId = conv.counterpart?.id?.toString(),
            counterpartName = conv.counterpart?.name.orEmpty(),
            blocked = conv.blockedByMe,
        )
    }

    private suspend fun refreshed(conv: ConversationDto, ref: String): ConversationDto =
        runCatching { ApiCall.call { api.conversation(conv.id) } }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
            .getOrNull()?.also { conversations[ref] = it } ?: conv

    /** 이 공간에 내가 보낸 신청 중 아직 살아 있는 것(검토 중 우선, 그다음 확정). */
    private suspend fun findApplication(spaceId: Long): ApplicationDto? {
        val mine = runCatching { ApiCall.call { api.myApplications(size = SERVER_PAGE_MAX) }.content }.getOrNull().orEmpty()
            .filter { it.spaceId == spaceId }
        val pick = mine.firstOrNull { it.status == "PENDING" } ?: mine.firstOrNull { it.status == "APPROVED" } ?: return null
        return runCatching { ApiCall.call { api.application(pick.id) } }.getOrNull()
    }

    override suspend fun send(roomId: String, text: String): ChatMessage {
        val conv = resolve(roomId)
        return ApiCall.call { api.sendMessage(conv.id, MessageRequest(text.trim())) }.toChatMessage()
    }

    override suspend fun newMessages(roomId: String, afterMessageId: String?): List<ChatMessage> {
        val conv = resolve(roomId)
        val list = ApiCall.call { api.messages(conv.id, after = afterMessageId?.toLongOrNull()) }
        list.lastOrNull()?.let { last ->
            runCatching { ApiCall.call { api.markRead(conv.id, ReadRequest(last.id)) } }
            badge.refresh()
        }
        return list.map { it.toChatMessage() }
    }

    /** 대화 한 건(`GET /conversations/{id}`)에서 상대의 읽음 위치를 꺼낸다(대화방 폴링 때 함께 부른다). 읽은 적 없으면 0. */
    override suspend fun counterpartLastRead(roomId: String): Long? {
        val conv = resolve(roomId)
        return ApiCall.call { api.conversation(conv.id) }.counterpartLastReadMessageId
    }

    override suspend fun proposePrice(roomId: String, price: Int, note: String) {
        val conv = resolve(roomId)
        val appId = applicationIds[conv.id] ?: findApplication(conv.spaceId)?.id
            ?: throw ApiException(400, null, "가격을 제안할 신청이 없어요. 먼저 이용 신청을 해 주세요.")
        ApiCall.call { api.offer(appId, PriceOfferRequest(price, note.trim().ifEmpty { null })) }
    }

    /** 서버에 차단을 건다(`PUT /members/me/blocks/{memberId}`). 설정 > 차단한 사용자에 나타난다. */
    override suspend fun block(roomId: String) {
        val conv = resolve(roomId)
        val counterpart = conv.counterpart ?: throw ApiException(400, null, "차단할 상대를 찾지 못했어요.")
        (blocks ?: throw ApiException(400, null, "차단하지 못했어요.")).block(counterpart.id)
        conversations[roomId] = conv.copy(blockedByMe = true)
    }
}

private fun MessageDto.toChatMessage(): ChatMessage {
    val t = createdAt.toDateTime()
    return ChatMessage(id.toString(), mine, content, t?.let { "%02d:%02d".format(it.hour, it.minute) }.orEmpty(), createdAt.dotDate())
}

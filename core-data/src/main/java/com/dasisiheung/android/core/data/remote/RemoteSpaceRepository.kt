package com.dasisiheung.android.core.data.remote

import com.dasisiheung.android.core.data.auth.AuthRepository
import com.dasisiheung.android.core.data.auth.SessionState
import com.dasisiheung.android.core.data.explore.AccountScoped
import com.dasisiheung.android.core.data.explore.ActivityType
import com.dasisiheung.android.core.data.explore.BeforeAfter
import com.dasisiheung.android.core.data.explore.BudgetPreset
import com.dasisiheung.android.core.data.explore.Facility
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

class RemoteSpaceRepository(
    private val api: DasiApi,
    private val auth: AuthRepository,
    private val imageUrls: ImageUrlResolver,
    private val today: () -> LocalDate = { LocalDate.now(seoul) },
) : SpaceRepository, AccountScoped {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val favs = MutableStateFlow<Set<String>>(linkedSetOf())
    override val favorites: StateFlow<Set<String>> = favs.asStateFlow()

    /** 찜한 공간 요약. 제공자가 공개를 멈춰 상세가 안 열리는 공간을 '비공개'로 보여 주려고 들고 있는다. */
    private val favoriteSummaries = java.util.concurrent.ConcurrentHashMap<String, Space>()

    override fun favoriteSummary(id: String): Space? =
        favoriteSummaries[id]?.takeIf { id in favs.value }

    private val recent = MutableStateFlow(emptyList<String>())
    override val recentSearches: StateFlow<List<String>> = recent.asStateFlow()

    override fun clearAccountState() {
        favoriteSummaries.clear()
        favs.value = linkedSetOf()
        recent.value = emptyList()
    }

    private fun signedInMember(): Long? = (auth.session.value as? SessionState.LoggedIn)?.memberId

    init {
        scope.launch {
            var listedFor: Long? = null
            auth.session.collectLatest { s ->
                if (s is SessionState.LoggedIn) {
                    if (listedFor != s.memberId) {
                        favoriteSummaries.clear()
                        favs.value = linkedSetOf()
                    }
                    listedFor = s.memberId
                    try {
                        loadFavorites(s.memberId)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                    }
                } else {
                    listedFor = null
                    favoriteSummaries.clear()
                    favs.value = linkedSetOf()
                }
            }
        }
    }

    /**
     * 서버는 최근에 찜한 순으로 준다고 보고, 이 앱의 규칙(Set의 마지막이 가장 최근)에 맞게 뒤집어 담는다.
     * 찜은 100개를 넘을 수 있어 끝까지 받는다. 한 페이지라도 실패하면 예외를 던져 이전 목록을 그대로 둔다.
     */
    private suspend fun loadFavorites(owner: Long) {
        val items = fetchAllPages({ it.id }) { page -> ApiCall.call { api.myFavorites(page = page, size = SERVER_PAGE_MAX) } }.map { it.toSpace(imageUrls) }
        if (signedInMember() != owner) return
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
        val period = filter.dateRange?.let { searchablePeriod(it, today()) }
        val pages = coroutineScope {
            combos.map { (r, a) ->
                async {
                    ApiCall.call {
                        api.spaces(
                            region = r?.toApi(), activityType = a?.toApi(), minPrice = minPrice, maxPrice = maxPrice,
                            facilities = facilities.ifEmpty { null }, keyword = filter.keyword.trim().take(50).ifEmpty { null },
                            headcount = filter.headcount?.coerceIn(1, 500),
                            startDate = period?.first?.toString(), endDate = period?.second?.toString(),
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
        val hasMore = pages.any { it.hasNext }
        val total = when {
            activities.size <= 1 -> pages.sumOf { it.totalElements }.toInt()
            page == 0 && !hasMore -> merged.size
            else -> null
        }
        return SpacePage(merged.map { it.toSpace(imageUrls) }, total, hasMore)
    }

    override suspend fun space(id: String): Space? {
        // 잘못된 공유 링크 등 숫자가 아닌 ID는 서버에 물을 것도 없이 없는 공간이다.
        val serverId = id.toLongOrNull() ?: return null
        val dto = try {
            ApiCall.call { api.space(serverId) }
        } catch (e: ApiException) {
            // 제공자가 공개를 멈췄거나 삭제한 공간: 찜해 둔 것이면 '비공개'로 남기고, 아니면 없는 공간이다.
            // 서버가 JSON 오류(코드)로 답한 경우만 없는 공간이다. 호스팅이 서버 앞에서 HTML 404를 주는 장애(코드 없음)는
            // '없는 공간'이 아니라 다시 시도할 실패로 둔다.
            if ((e.httpStatus == 404 || e.httpStatus == 403) && e.code != null) return favoriteSummaries[id]?.copy(paused = true)
            throw e
        }
        // 서버가 아는 찜 여부와 앱의 찜 목록을 맞춘다.
        favs.update { if (dto.favorited) it + id else it - id }
        return dto.toSpace(imageUrls)
    }

    override suspend fun popular(): List<Space> =
        ApiCall.call { api.spaces(sort = "POPULAR", size = 4) }.content.map { it.toSpace(imageUrls) }

    override suspend fun nearby(region: Region?): List<Space> =
        ApiCall.call { api.spaces(region = region?.toApi(), size = 3) }.content.map { it.toSpace(imageUrls) }

    /** 서버에 전후 사진 홍보 카드 API가 없다. */
    override suspend fun beforeAfter(): List<BeforeAfter> = emptyList()

    /** 서버에 상권 테마 추천 API가 없어, 그 활동을 허용하는 공간을 (생활권, 상권 테마)로 묶어 만든다. */
    override suspend fun themes(activity: ActivityType): List<ThemeArea> {
        // 묶음(생활권·테마)과 공간 수가 잘리지 않도록 그 활동을 허용하는 공간을 끝까지 받는다.
        val spaces = fetchAllPages({ it.id }) { page ->
            ApiCall.call { api.spaces(activityType = activity.toApi(), page = page, size = SERVER_PAGE_MAX) }
        }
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

    /**
     * 공간 후기를 끝까지 받는다. 서버 응답에는 평균·분포 집계가 없어서, 평균·건수·분포를 모두 이 전체 목록에서 계산한다
     * (첫 페이지 평균과 전체 건수가 서로 다른 모집단을 섞지 않도록). 공간 상세의 평균은 쓰지 않는다.
     */
    /**
     * 공간별 후기 전체 받기. 상세 화면은 요약과 목록을 동시에 부르므로, 아직 받는 중인 받기만 함께 쓴다.
     * 끝난 받기는 다시 쓰지 않는다(후기를 쓰고 돌아오면 바로 새로 받는다).
     */
    private val reviewLoads = HashMap<String, kotlinx.coroutines.Deferred<List<ReviewDto>>>()

    private suspend fun allSpaceReviews(spaceId: String): List<ReviewDto> {
        val load = synchronized(reviewLoads) {
            reviewLoads[spaceId]?.takeIf { !it.isCompleted } ?: scope.async {
                fetchAllPages({ it.id }) { page -> ApiCall.call { api.spaceReviews(spaceId.toLong(), page = page, size = SERVER_PAGE_MAX) } }
            }.also { started ->
                reviewLoads[spaceId] = started
                // 끝나면 바로 뺀다. 남겨 두면 열어 본 공간마다 후기 전체가 메모리에 계속 남는다.
                started.invokeOnCompletion { synchronized(reviewLoads) { if (reviewLoads[spaceId] === started) reviewLoads.remove(spaceId) } }
            }
        }
        // 이 호출만 취소돼도(화면을 나감) 함께 쓰는 받기는 계속 돈다. 끝난 받기(성공·실패)는 다음 호출이 새로 받는다.
        return load.await()
    }

    override suspend fun recentReviews(spaceId: String): List<Review> =
        ApiCall.call { api.spaceReviews(spaceId.toLong(), size = 2) }.content.take(2).map { it.toReview() }

    override suspend fun reviewSummary(spaceId: String): ReviewSummary {
        val ratings = allSpaceReviews(spaceId).map { it.rating }
        val distribution = (5 downTo 1).associateWith { star -> ratings.count { it == star } }
        return ReviewSummary(
            average = if (ratings.isEmpty()) 0.0 else ratings.average(),
            count = ratings.size,
            distribution = distribution,
        )
    }

    override suspend fun reviews(spaceId: String, sort: ReviewSort): List<Review> {
        // 서버 후기에는 사진 기록이 없어 '사진 후기만'은 항상 비어 있다.
        if (sort == ReviewSort.PHOTO_ONLY) return emptyList()
        val list = allSpaceReviews(spaceId).map { it.toReview() }
        return if (sort == ReviewSort.RATING) list.sortedByDescending { it.rating } else list
    }

    /**
     * 서버는 '예약 가능한 날짜'(제공자가 연 날짜)를 주고 신청은 그 안에서만 받는다.
     * 달력에서는 오늘부터 1년 중 열려 있지 않은 날을 회색(고를 수 없음)으로 보인다.
     */
    override suspend fun bookedDates(spaceId: String): Set<LocalDate> {
        val open = ApiCall.call { api.space(spaceId.toLong()) }.availableDates.mapNotNull { it.toDate() }.toSet()
        val current = today()
        return (0L..365L).map { current.plusDays(it) }.filter { it !in open }.toSet()
    }

    override suspend fun toggleFavorite(spaceId: String): Boolean {
        val wasOn = spaceId in favs.value
        val res = ApiCall.call { if (wasOn) api.unfavorite(spaceId.toLong()) else api.favorite(spaceId.toLong()) }
        favs.update { if (res.favorited) it + spaceId else it - spaceId }
        return res.favorited
    }

    override fun addRecentSearch(keyword: String) {
        val k = keyword.trim()
        if (k.isNotEmpty()) recent.update { (listOf(k) + it.filterNot { o -> o == k }).take(10) }
    }

    override fun removeRecentSearch(keyword: String) = recent.update { it - keyword }
    override fun clearRecentSearches() { recent.value = emptyList() }
}

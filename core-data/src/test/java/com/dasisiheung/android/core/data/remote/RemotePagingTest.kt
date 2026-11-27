package com.dasisiheung.android.core.data.remote

import com.dasisiheung.android.core.data.activity.ReviewRepository
import com.dasisiheung.android.core.data.auth.AuthRepository
import com.dasisiheung.android.core.data.auth.StoredSession
import com.dasisiheung.android.core.data.auth.TokenStore
import com.dasisiheung.android.core.data.backendRetrofit
import com.dasisiheung.android.core.data.explore.ActivityType
import com.dasisiheung.android.core.data.explore.ApplicationStatus
import com.dasisiheung.android.core.data.explore.ReviewSort
import com.dasisiheung.android.core.data.explore.Region
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.create

/** 서버가 page/size대로 잘라 주는 것처럼 흉내 낸 목록. 요청한 페이지 번호를 [requested]에 남긴다. */
private fun <T> servedPages(items: List<T>, size: Int, requested: MutableList<Int>): suspend (Int) -> PageDto<T> = { page ->
    requested += page
    val from = (page * size).coerceAtMost(items.size)
    val to = ((page + 1) * size).coerceAtMost(items.size)
    PageDto(content = items.subList(from, to), page = page, size = size, totalElements = items.size.toLong(), hasNext = to < items.size)
}

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class RemotePagingTest {
    private val imageUrls = ImageUrlResolver("")

    private val delegate = backendRetrofit("https://example.invalid/", OkHttpClient()).create<DasiApi>()

    // ───── fetchAllPages 자체 ─────

    @Test
    fun fetchAllPagesLoadsEveryPageUntilHasNext() = runTest {
        val requested = mutableListOf<Int>()
        val items = (1..250).toList()
        val all = fetchAllPages({ it }, servedPages(items, 100, requested))
        assertEquals(items, all)
        assertEquals(listOf(0, 1, 2), requested)
    }

    @Test
    fun fetchAllPagesDropsDuplicateIdsAcrossPages() = runTest {
        // 두 번째 페이지 앞 10건이 첫 페이지와 겹친다(받는 사이 새 항목이 밀려 온 경우).
        val page0 = (1..100).toList()
        val page1 = (91..190).toList()
        val all = fetchAllPages({ it }) { page ->
            PageDto(content = if (page == 0) page0 else page1, page = page, hasNext = page == 0)
        }
        assertEquals((1..190).toList(), all)
    }

    @Test
    fun fetchAllPagesRetriesTheSamePageAfterAFailure() = runTest {
        val requested = mutableListOf<Int>()
        var failOnce = true
        val items = (1..250).toList()
        val serve = servedPages(items, 100, requested)
        val all = fetchAllPages({ it }) { page ->
            if (page == 1 && failOnce) {
                failOnce = false
                requested += page
                throw java.io.IOException("network")
            }
            serve(page)
        }
        assertEquals(items, all)
        // 실패한 1페이지를 건너뛰지 않고 같은 페이지를 다시 받는다.
        assertEquals(listOf(0, 1, 1, 2), requested)
    }

    @Test
    fun fetchAllPagesGivesUpAfterTheAttemptsAndThrows() = runTest {
        val requested = mutableListOf<Int>()
        val serve = servedPages((1..250).toList(), 100, requested)
        val result = runCatching {
            fetchAllPages({ it }) { page ->
                if (page == 1) {
                    requested += page
                    throw java.io.IOException("network")
                }
                serve(page)
            }
        }
        // 일부만 모인 목록을 돌려주지 않고 실패로 끝난다.
        assertTrue(result.isFailure)
        assertEquals(listOf(0, 1, 1, 1), requested)
    }

    @Test
    fun fetchAllPagesDoesNotRetryAClientErrorThatWouldFailAgain() = runTest {
        var calls = 0
        val result = runCatching {
            fetchAllPages<Int>({ it }) { calls++; throw ApiException(404, "SPACE_NOT_FOUND", "없는 공간") }
        }
        assertTrue(result.exceptionOrNull() is ApiException)
        assertEquals(1, calls)

        calls = 0
        runCatching { fetchAllPages<Int>({ it }) { calls++; throw ApiException(503, null, "점검 중") } }
        assertEquals(PAGE_ATTEMPTS, calls) // 5xx는 일시적일 수 있어 다시 시도한다
    }

    @Test
    fun fetchAllPagesFailsInsteadOfReturningATruncatedListAtThePageCap() = runTest {
        val requested = mutableListOf<Int>()
        // 서버가 매 페이지 새 항목과 hasNext=true를 계속 준다.
        val result = runCatching { fetchAllPages({ it }) { page -> requested += page; PageDto(content = listOf(page), page = page, hasNext = true) } }
        assertEquals(MAX_PAGES, requested.size)
        assertTrue(result.isFailure)
    }

    @Test
    fun fetchAllPagesStopsOnAnEmptyPageOrWhenNothingIsNew() = runTest {
        val requested = mutableListOf<Int>()
        // 빈 페이지: hasNext가 true여도 거기서 멈춘다.
        val empty = fetchAllPages({ it }) { page ->
            requested += page
            if (page == 0) PageDto(content = (1..100).toList(), page = 0, hasNext = true)
            else PageDto(content = emptyList(), page = page, hasNext = true)
        }
        assertEquals((1..100).toList(), empty)
        assertEquals(listOf(0, 1), requested)

        // 서버가 page를 무시해 같은 목록만 줘도 무한히 돌지 않는다.
        requested.clear()
        val ignored = fetchAllPages({ it }) { page ->
            requested += page
            PageDto(content = (1..100).toList(), page = page, hasNext = true)
        }
        assertEquals((1..100).toList(), ignored)
        assertEquals(listOf(0, 1), requested)
    }

    // ───── 저장소 경로 ─────

    @Test
    fun favoritesAreLoadedToTheEndAndKeepServerRecencyOrder() = runBlocking {
        // 서버는 최근 찜한 순(150이 가장 최근). 앱 규칙은 Set의 마지막이 가장 최근이다.
        val requested = mutableListOf<Int>()
        val served = (150L downTo 1L).map { SpaceSummaryDto(id = it) }
        val serve = servedPages(served, 100, requested)
        val api = object : DasiApi by delegate {
            override suspend fun myFavorites(page: Int, size: Int) = ApiResult(success = true, data = serve(page))
        }
        val tokens = TokenStore().apply { save(StoredSession(7, "회원", "member@example.invalid", "USER")) }
        val repo = RemoteSpaceRepository(api, AuthRepository(tokens), imageUrls)

        val favs = withTimeout(5_000) { repo.favorites.first { it.size == 150 } }
        assertEquals(listOf(0, 1), requested)
        assertEquals("150", favs.last())
        assertEquals("1", favs.first())
    }

    @Test
    fun nonNumericSpaceIdIsMissingWithoutAskingTheServer() = runTest {
        var called = false
        val api = object : DasiApi by delegate {
            override suspend fun space(id: Long): ApiResult<SpaceDetailDto> { called = true; error("must not be called") }
        }
        val repo = RemoteSpaceRepository(api, AuthRepository(TokenStore()), imageUrls)
        // 잘못된 공유 링크(dasi://space/abc)는 오류가 아니라 '없는 공간'이다.
        assertEquals(null, repo.space("abc"))
        assertFalse(called)
    }

    private fun spaceRepoFailingWith(status: Int, body: String, type: String): RemoteSpaceRepository {
        val api = object : DasiApi by delegate {
            override suspend fun space(id: Long): ApiResult<SpaceDetailDto> =
                throw retrofit2.HttpException(retrofit2.Response.error<Any>(status, body.toResponseBody(type.toMediaType())))
        }
        return RemoteSpaceRepository(api, AuthRepository(TokenStore()), imageUrls)
    }

    @Test
    fun serverNotFoundErrorMeansTheSpaceIsMissing() = runTest {
        val repo = spaceRepoFailingWith(404, """{"success":false,"error":{"code":"SPACE_NOT_FOUND","message":"x"}}""", "application/json")
        assertEquals(null, repo.space("999"))
    }

    @Test
    fun hostingErrorPage404IsARetryableFailureNotAMissingSpace() = runTest {
        // 서버가 내려가 호스팅(Cloudtype)이 모든 경로에 HTML 404를 줄 때: 없는 공간이 아니다.
        val repo = spaceRepoFailingWith(404, "<!DOCTYPE html><html></html>", "text/html")
        val error = runCatching { repo.space("1") }.exceptionOrNull()
        assertTrue(error is ApiException && error.httpStatus == 404 && error.code == null)
    }

    @Test
    fun spaceReviewSummaryAndListUseTheSameFullPopulation() = runTest {
        // 100건(별점 5) + 50건(별점 3). 첫 페이지만 보면 평균이 5.0이 된다.
        val requested = mutableListOf<Int>()
        val reviews = (1L..150L).map { ReviewDto(id = it, rating = if (it <= 100) 5 else 3) }
        val serve = servedPages(reviews, 100, requested)
        val gate = kotlinx.coroutines.CompletableDeferred<Unit>()
        val api = object : DasiApi by delegate {
            override suspend fun spaceReviews(id: Long, page: Int, size: Int): ApiResult<PageDto<ReviewDto>> {
                gate.await()
                return ApiResult(success = true, data = serve(page))
            }
        }
        val repo = RemoteSpaceRepository(api, AuthRepository(TokenStore()), imageUrls)

        // 상세 화면처럼 요약과 목록을 동시에 부르면 하나의 받기를 함께 쓴다(150건을 두 번 받지 않는다).
        val summaryCall = async { repo.reviewSummary("10") }
        val listCall = async { repo.reviews("10", ReviewSort.LATEST) }
        runCurrent()
        gate.complete(Unit)
        val summary = summaryCall.await()
        val list = listCall.await()
        assertEquals(150, summary.count)
        assertEquals(mapOf(5 to 100, 4 to 0, 3 to 50, 2 to 0, 1 to 0), summary.distribution)
        assertEquals(650.0 / 150.0, summary.average, 1e-9)
        assertEquals(150, list.size)
        assertEquals(listOf(0, 1), requested)

        // 끝난 받기는 다시 쓰지 않는다: 후기를 쓰고 돌아오면 새로 받는다.
        repo.reviews("10", ReviewSort.LATEST)
        assertEquals(listOf(0, 1, 0, 1), requested)
    }

    @Test
    fun themeCardsCountEverySpaceOfTheActivityNotJustTheFirstHundred() = runTest {
        val requested = mutableListOf<Int>()
        val spaces = (1L..120L).map { id ->
            if (id <= 100) SpaceSummaryDto(id = id, region = "JEONGWANG", commercialTheme = "FOOD_ALLEY")
            else SpaceSummaryDto(id = id, region = "JEONGWANG", commercialTheme = "CAFE_STREET")
        }
        val serve = servedPages(spaces, 100, requested)
        val api = object : DasiApi by delegate {
            override suspend fun spaces(
                region: String?, activityType: String?, minPrice: Int?, maxPrice: Int?, facilities: List<String>?,
                keyword: String?, headcount: Int?, negotiableOnly: Boolean?, sort: String?, page: Int, size: Int,
                startDate: String?, endDate: String?,
            ) = ApiResult(success = true, data = serve(page))
        }
        val repo = RemoteSpaceRepository(api, AuthRepository(TokenStore()), imageUrls)

        val themes = repo.themes(ActivityType.POPUP)
        assertEquals(listOf(0, 1), requested)
        assertEquals(listOf(100, 20), themes.map { it.vacantCount })
        assertFalse(themes.any { it.region != Region.JEONGWANG })
    }

    @Test
    fun myApplicationsAreLoadedToTheEndAndCanceledOnesStayOut() = runTest {
        val requested = mutableListOf<Int>()
        val apps = (1L..110L).map { id ->
            val status = when {
                id > 100 -> "APPROVED"
                id % 2 == 1L -> "PENDING"
                else -> "CANCELLED"
            }
            ApplicationSummaryDto(id = id, status = status, startDate = "2999-01-01", endDate = "2999-01-02")
        }
        val serve = servedPages(apps, 100, requested)
        val api = object : DasiApi by delegate {
            override suspend fun myApplications(status: String?, page: Int, size: Int) = ApiResult(success = true, data = serve(page))
        }
        val repo = RemoteApplicationRepository(api, imageUrls)

        val mine = repo.myApplications()
        assertEquals(listOf(0, 1), requested)
        // 대기 50건 + 확정 10건(101~110). 취소 50건은 목록에서 뺀다.
        assertEquals(60, mine.size)
        assertEquals(50, mine.count { it.status == ApplicationStatus.REVIEWING })
        assertEquals(10, mine.count { it.status == ApplicationStatus.CONFIRMED })
    }

    @Test
    fun rejectedApplicationsStayInMyListButCanceledOnesDoNot() = runTest {
        val apps = listOf(
            ApplicationSummaryDto(id = 1, status = "PENDING", startDate = "2999-01-01", endDate = "2999-01-02"),
            ApplicationSummaryDto(id = 2, status = "REJECTED", startDate = "2999-02-01", endDate = "2999-02-02"),
            ApplicationSummaryDto(id = 3, status = "CANCELLED", startDate = "2999-03-01", endDate = "2999-03-02"),
            ApplicationSummaryDto(id = 4, status = "REJECTED", startDate = "2999-04-01", endDate = "2999-04-02"),
        )
        val serve = servedPages(apps, 100, mutableListOf())
        val api = object : DasiApi by delegate {
            override suspend fun myApplications(status: String?, page: Int, size: Int) = ApiResult(success = true, data = serve(page))
        }

        val mine = RemoteApplicationRepository(api, imageUrls).myApplications()

        // 서버가 거절 알림을 만들지 않아도 신청자가 거절을 알 수 있게 거절은 남기고, 신청자가 직접 취소한 것만 뺀다.
        assertEquals(listOf("1", "2", "4"), mine.map { it.id }.sortedBy { it.toInt() })
        assertTrue(mine.none { it.status == ApplicationStatus.CANCELED })
        // 거절은 대기·확정·완료·자동 취소 뒤에 온다.
        assertEquals(ApplicationStatus.REVIEWING, mine.first().status)
        assertEquals(listOf(ApplicationStatus.REJECTED, ApplicationStatus.REJECTED), mine.drop(1).map { it.status })
    }

    @Test
    fun notificationsAreLoadedToTheEnd() = runTest {
        val requested = mutableListOf<Int>()
        val items = (1L..130L).map { NotificationDto(id = it, title = "알림 $it") }
        val serve = servedPages(items, 100, requested)
        val api = object : DasiApi by delegate {
            override suspend fun notifications(unreadOnly: Boolean?, page: Int, size: Int) = ApiResult(success = true, data = serve(page))
        }
        val all = RemoteInboxRepository(api).items()
        assertEquals(listOf(0, 1), requested)
        assertEquals(130, all.size)
    }

    @Test
    fun myReviewsKeepTheFailureAndRecoverOnRetry() = runTest {
        var failing = true
        val reviews = (1L..120L).map { ReviewDto(id = it, rating = 4) }
        val serve = servedPages(reviews, 100, mutableListOf())
        val api = object : DasiApi by delegate {
            override suspend fun myReviews(page: Int, size: Int) = if (failing) throw IllegalStateException("offline") else ApiResult(success = true, data = serve(page))
        }
        // 로그인 상태에서만 내 후기를 받는다(로그아웃이면 아무것도 받지 않는다).
        val tokens = TokenStore().apply { save(StoredSession(7, "회원", "member@example.invalid", "USER")) }
        val repo: ReviewRepository = RemoteReviewRepository(api, AuthRepository(tokens), imageUrls)
        val remote = repo as RemoteReviewRepository

        // 실패는 조용히 삼키지 않고 실패 상태로 남는다.
        assertTrue(runCatching { remote.reloadMyReviews() }.isFailure)
        assertTrue(repo.myReviewsLoadFailed.value)
        assertTrue(repo.myReviews.value.isEmpty())

        // 다시 시도하면 실패 상태가 풀리고 전부 받는다.
        failing = false
        remote.reloadMyReviews()
        assertFalse(repo.myReviewsLoadFailed.value)
        assertEquals(120, repo.myReviews.value.size)
    }

    @Test
    fun switchingAccountsClearsPreviousFavoritesEvenWhenNextFetchFails() = runTest {
        var failFavorites = false
        val api = object : DasiApi by delegate {
            override suspend fun myFavorites(page: Int, size: Int) =
                if (failFavorites) throw IllegalStateException("offline")
                else ApiResult(success = true, data = PageDto(listOf(SpaceSummaryDto(id = 10L)), totalElements = 1, hasNext = false))
        }
        val tokens = TokenStore().apply { save(StoredSession(1, "계정A", "a@example.invalid", "USER")) }
        val auth = AuthRepository(tokens)
        val repo = RemoteSpaceRepository(api, auth, imageUrls)
        // 계정 A의 찜이 채워질 때까지 기다린다.
        val deadline = System.currentTimeMillis() + 5_000
        while (repo.favorites.value.isEmpty() && System.currentTimeMillis() < deadline) kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { kotlinx.coroutines.delay(10) }
        assertEquals(setOf("10"), repo.favorites.value)

        // 로그아웃 없이 계정 B로 바로 전환됐을 때 B의 찜 받기가 실패해도 A의 찜이 남지 않는다.
        failFavorites = true
        tokens.save(StoredSession(2, "계정B", "b@example.invalid", "USER"))
        val deadline2 = System.currentTimeMillis() + 5_000
        while (repo.favorites.value.isNotEmpty() && System.currentTimeMillis() < deadline2) kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { kotlinx.coroutines.delay(10) }
        assertTrue(repo.favorites.value.isEmpty())
    }

    @Test
    fun toggleFavoriteUpdatesStateOnSuccessAndThrowsWithoutMutatingOnFailure() = runBlocking {
        var failFavorite = false
        var failUnfavorite = false
        val api = object : DasiApi by delegate {
            override suspend fun myFavorites(page: Int, size: Int) = ApiResult(
                success = true,
                data = PageDto(content = emptyList<SpaceSummaryDto>(), page = 0, size = 100, hasNext = false),
            )

            override suspend fun favorite(id: Long): ApiResult<FavoriteDto> {
                if (failFavorite) throw java.io.IOException("network down")
                return ApiResult(success = true, data = FavoriteDto(spaceId = id, favorited = true, favoriteCount = 1))
            }

            override suspend fun unfavorite(id: Long): ApiResult<FavoriteDto> {
                if (failUnfavorite) throw ApiException(500, "SERVER_ERROR", "찜 해제에 실패했어요.")
                return ApiResult(success = true, data = FavoriteDto(spaceId = id, favorited = false, favoriteCount = 0))
            }
        }
        val repo = RemoteSpaceRepository(api, AuthRepository(TokenStore()), imageUrls)

        // 1) 추가 실패 시 예외를 던지고 상태는 비어 있다.
        failFavorite = true
        assertTrue(runCatching { repo.toggleFavorite("10") }.isFailure)
        assertFalse("10" in repo.favorites.value)

        // 2) 추가 성공 시 true 반환 및 favorites 반영.
        failFavorite = false
        assertTrue(repo.toggleFavorite("10"))
        assertTrue("10" in repo.favorites.value)

        // 3) 해제 실패 시 예외를 던지고 기존 찜 상태를 유지한다.
        failUnfavorite = true
        val removeErr = runCatching { repo.toggleFavorite("10") }.exceptionOrNull()
        assertTrue(removeErr is ApiException)
        assertTrue("10" in repo.favorites.value)

        // 4) 해제 성공 시 false 반환 및 favorites에서 제거.
        failUnfavorite = false
        assertFalse(repo.toggleFavorite("10"))
        assertFalse("10" in repo.favorites.value)
    }

    @Test
    fun recentReviewsRequestsTwoItemsAndMapsHistoryFields() = runTest {
        var capturedId: Long? = null
        var capturedPage: Int? = null
        var capturedSize: Int? = null
        val reviews = listOf(
            ReviewDto(
                id = 11, reviewerName = "로스터리", activityType = "POPUP_STORE",
                startDate = "2026-11-01", endDate = "2026-11-03", rating = 5,
                content = "커피 팝업 진행", reply = "감사합니다", createdAt = "2026-11-04T09:00:00",
            ),
            ReviewDto(
                id = 12, reviewerName = "사진작가", activityType = "EXHIBITION",
                startDate = "2026-10-15", endDate = "2026-10-15", rating = 4,
                content = "전시 좋았어요", createdAt = "2026-10-20T09:00:00",
            ),
            ReviewDto(id = 13, reviewerName = "여분", content = "초과 항목", rating = 3),
        )
        val api = object : DasiApi by delegate {
            override suspend fun spaceReviews(id: Long, page: Int, size: Int): ApiResult<PageDto<ReviewDto>> {
                capturedId = id
                capturedPage = page
                capturedSize = size
                return ApiResult(success = true, data = PageDto(content = reviews, page = page, size = size, totalElements = 3, hasNext = true))
            }
        }
        val repo = RemoteSpaceRepository(api, AuthRepository(TokenStore()), imageUrls)
        val recent = repo.recentReviews("42")
        assertEquals(42L, capturedId)
        assertEquals(0, capturedPage)
        assertEquals(2, capturedSize)
        assertEquals(2, recent.size)
        assertEquals(ActivityType.POPUP, recent[0].activity)
        assertEquals("2026.11.01 ~ 2026.11.03", recent[0].usagePeriod)
        assertEquals("감사합니다", recent[0].reply)
        assertEquals(ActivityType.EXHIBIT, recent[1].activity)
        assertEquals("2026.10.15", recent[1].usagePeriod)
    }
}

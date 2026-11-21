package com.dasisiheung.android.core.data.remote

import com.dasisiheung.android.core.data.backendRetrofit
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.create

class ServerBlockListTest {
    @Test
    fun concurrentRefreshesShareOnePaginatedReadUntilExpiration() = runTest {
        val firstPage = CompletableDeferred<Unit>()
        val fixture = Fixture().apply {
            page = {
                if (it == 0) {
                    firstPage.await()
                    PageDto(content = listOf(BlockedMemberDto(7)), hasNext = true)
                } else {
                    PageDto(content = listOf(BlockedMemberDto(8)))
                }
            }
        }

        val first = async(start = CoroutineStart.UNDISPATCHED) { fixture.blocks.refreshIds() }
        val second = async(start = CoroutineStart.UNDISPATCHED) { fixture.blocks.refreshIds() }
        assertEquals(listOf(0), fixture.requests)
        firstPage.complete(Unit)
        assertEquals(setOf("7", "8"), first.await())
        assertEquals(setOf("7", "8"), second.await())
        fixture.now += 59_999_999_999L
        assertEquals(setOf("7", "8"), fixture.blocks.refreshIds())
        assertEquals(listOf(0, 1), fixture.requests)

        fixture.now++
        fixture.page = { PageDto(content = listOf(BlockedMemberDto(9))) }
        assertEquals(setOf("9"), fixture.blocks.refreshIds())
        assertEquals(listOf(0, 1, 0), fixture.requests)
    }

    @Test
    fun concurrentFailureKeepsLastIdsAndAllowsLaterRetry() = runTest {
        val fixture = Fixture()
        assertEquals(setOf("7"), fixture.blocks.refreshIds())
        fixture.now += 60_000_000_000L
        val failedPage = CompletableDeferred<Unit>()
        fixture.page = {
            failedPage.await()
            throw IOException("offline")
        }
        val first = async(start = CoroutineStart.UNDISPATCHED) { fixture.blocks.refreshIds() }
        val second = async(start = CoroutineStart.UNDISPATCHED) { fixture.blocks.refreshIds() }
        failedPage.complete(Unit)
        assertEquals(setOf("7"), first.await())
        assertEquals(setOf("7"), second.await())
        assertEquals(listOf(0, 0), fixture.requests)

        fixture.page = { PageDto() }
        assertEquals(emptySet<String>(), fixture.blocks.refreshIds())
        assertEquals(emptySet<String>(), fixture.blocks.refreshIds())
        assertEquals(listOf(0, 0, 0), fixture.requests)
    }

    @Test
    fun mutationsUpdateFreshIdsAndManagementAlwaysReadsTheServer() = runTest {
        val fixture = Fixture()
        assertEquals(setOf("7"), fixture.blocks.refreshIds())
        fixture.blocks.block(8)
        fixture.blocks.unblock(7)
        assertEquals(setOf("8"), fixture.blocks.blockedIds())
        assertEquals(setOf("8"), fixture.blocks.refreshIds())
        assertEquals(listOf(0), fixture.requests)

        fixture.page = { PageDto(content = listOf(BlockedMemberDto(11))) }
        assertEquals(1, fixture.blocks.all().size)
        assertEquals(setOf("11"), fixture.blocks.refreshIds())
        assertEquals(listOf(0, 0), fixture.requests)
    }

    @Test
    fun accountScopeChangeDiscardsInFlightResultsAndLoadsTheNewAccountIndependently() = runTest {
        val oldPage = CompletableDeferred<PageDto<BlockedMemberDto>>()
        val fixture = Fixture().apply { page = { oldPage.await() } }
        val old = async(start = CoroutineStart.UNDISPATCHED) { runCatching { fixture.blocks.refreshIds() } }
        assertEquals(listOf(0), fixture.requests)
        fixture.scope++
        assertTrue(fixture.blocks.blockedIds().isEmpty())
        fixture.page = { PageDto(content = listOf(BlockedMemberDto(12))) }
        assertEquals(setOf("12"), fixture.blocks.refreshIds())

        oldPage.complete(PageDto(content = listOf(BlockedMemberDto(7)), hasNext = true))
        // 계정이 바뀐 결과는 버리고, 코루틴 취소가 아닌 일반 실패로 알린다(화면이 실패 상태를 보일 수 있게).
        assertTrue(old.await().exceptionOrNull() is com.dasisiheung.android.core.data.common.StaleSessionException)
        assertEquals(setOf("12"), fixture.blocks.blockedIds())
        assertEquals(listOf(0, 0), fixture.requests)
    }

    @Test
    fun clearingAccountStateInvalidatesFreshIdsAndTheTtl() = runTest {
        val fixture = Fixture()
        assertEquals(setOf("7"), fixture.blocks.refreshIds())
        fixture.blocks.clearAccountState()
        assertTrue(fixture.blocks.blockedIds().isEmpty())
        fixture.page = { PageDto(content = listOf(BlockedMemberDto(13))) }
        assertEquals(setOf("13"), fixture.blocks.refreshIds())
        assertEquals(listOf(0, 0), fixture.requests)
    }

    private class Fixture {
        var now = 0L
        var scope = 0L
        val requests = mutableListOf<Int>()
        var page: suspend (Int) -> PageDto<BlockedMemberDto> = {
            PageDto(content = listOf(BlockedMemberDto(7)))
        }
        private val delegate = backendRetrofit("https://example.invalid/", OkHttpClient()).create<DasiApi>()
        private val api = object : DasiApi by delegate {
            override suspend fun blocks(page: Int, size: Int): ApiResult<PageDto<BlockedMemberDto>> {
                requests += page
                return ApiResult(success = true, data = this@Fixture.page(page))
            }

            override suspend fun block(memberId: Long) = ApiResult(success = true, data = BlockedMemberDto(memberId))

            override suspend fun unblock(memberId: Long): VoidResult = ApiResult(success = true)
        }
        val blocks = ServerBlockList(api, sessionScope = { scope }, nanoTime = { now })
    }
}

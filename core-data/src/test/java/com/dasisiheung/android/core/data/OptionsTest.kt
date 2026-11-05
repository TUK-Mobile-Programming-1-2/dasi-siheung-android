package com.dasisiheung.android.core.data

import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import retrofit2.Response
import java.util.concurrent.atomic.AtomicInteger
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.Assert.*
import org.junit.Test

class OptionsTest {
    @Test fun cacheExpiresAndFailureCanRetry() = runTest {
        val server = MockWebServer()
        try {
            server.start(); var now = 0L
            val api = backendRetrofit(server.url("/").toString(), OkHttpClient()).create(OptionsApi::class.java)
            val repository = OptionsRepository(api) { now }
            val body = """{"success":true,"data":{"signupRoles":[],"regions":[{"code":"R","label":"Region"}],"activityTypes":[],"facilities":[],"buildingUses":[],"commercialThemes":[],"usePurposes":[]}}"""
            server.enqueue(MockResponse.Builder().body(body).build())
            val legacy = (repository.get() as ApiResult.Success).data!!
            assertEquals("R", legacy.regions.single().code)
            assertTrue(legacy.proofTypes.isEmpty()); assertTrue(legacy.reportReasons.isEmpty()); assertTrue(legacy.photoPhases.isEmpty())
            repository.get(); assertEquals(1, server.requestCount)
            now = 3_600_000
            server.enqueue(MockResponse.Builder().code(503).body("unavailable").build())
            assertTrue(repository.get() is ApiResult.Failure)
            server.enqueue(MockResponse.Builder().body(body).build())
            assertTrue(repository.get() is ApiResult.Success); assertEquals(3, server.requestCount)
        } finally { server.close() }
    }
    private fun choices(code: String = "R") = Options(
        signupRoles = emptyList(), regions = listOf(OptionChoice(code, "지역")), activityTypes = emptyList(),
        facilities = listOf(OptionChoice("F", "시설")), buildingUses = listOf(OptionChoice("B", "건축물 용도")),
        commercialThemes = emptyList(), usePurposes = emptyList(),
    )
    @Test fun forceRefreshFailureRetainsFreshCacheAndExplicitRetryReplacesIt() = runTest {
        var calls = 0; var fail = false
        val api = object : OptionsApi {
            override suspend fun options(): Response<Envelope<Options>> {
                calls++
                if (fail) throw java.io.IOException()
                return Response.success(Envelope(true, choices("R$calls")))
            }
        }
        val repository = OptionsRepository(api) { 0L }
        assertEquals("R1", (repository.get() as ApiResult.Success).data?.regions?.first()?.code)
        fail = true; assertTrue(repository.get(true) is ApiResult.Failure)
        assertEquals("R1", (repository.get() as ApiResult.Success).data?.regions?.first()?.code); assertEquals(2, calls)
        fail = false
        assertEquals("R3", (repository.get(true) as ApiResult.Success).data?.regions?.first()?.code)
    }
    @Test fun emptyGroupsAreSuccessButMissingDataIsNotCached() = runTest {
        var calls = 0
        val api = object : OptionsApi {
            override suspend fun options(): Response<Envelope<Options>> {
                calls++
                return Response.success(Envelope(true, if (calls == 1) null else Options(emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList())))
            }
        }
        val repository = OptionsRepository(api) { 0L }
        assertEquals(ApiResult.Kind.PROTOCOL, (repository.get() as ApiResult.Failure).kind)
        val result = repository.get() as ApiResult.Success
        val data = requireNotNull(result.data)
        assertTrue(data.regions.isEmpty()); assertTrue(data.facilities.isEmpty()); assertTrue(data.buildingUses.isEmpty())
        repository.get(); assertEquals(2, calls)
    }
    @Test fun cancelledFetchPropagatesAndNextReaderCanRetry() = runTest {
        val entered = CompletableDeferred<Unit>(); val calls = AtomicInteger()
        val api = object : OptionsApi {
            override suspend fun options(): Response<Envelope<Options>> {
                if (calls.incrementAndGet() == 1) { entered.complete(Unit); awaitCancellation() }
                return Response.success(Envelope(true, choices()))
            }
        }
        val repository = OptionsRepository(api) { 0L }
        val first = launch { repository.get(); fail("Cancellation must propagate") }
        entered.await(); first.cancelAndJoin()
        assertTrue(repository.get() is ApiResult.Success); assertEquals(2, calls.get())
    }
    @Test fun concurrentReadersShareSuccessAndClockRollbackExpiresCache() = runTest {
        val entered = CompletableDeferred<Unit>(); val release = CompletableDeferred<Unit>(); val calls = AtomicInteger(); var now = 100L
        val api = object : OptionsApi {
            override suspend fun options(): Response<Envelope<Options>> {
                calls.incrementAndGet(); entered.complete(Unit); release.await(); return Response.success(Envelope(true, choices()))
            }
        }
        val repository = OptionsRepository(api) { now }
        val first = async { repository.get() }; entered.await()
        val second = async { repository.get() }; release.complete(Unit)
        assertTrue(first.await() is ApiResult.Success); assertTrue(second.await() is ApiResult.Success); assertEquals(1, calls.get())
        now = 99L; repository.get(); assertEquals(2, calls.get())
    }

}

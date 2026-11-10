package com.dasisiheung.android.core.data

import kotlinx.coroutines.test.runTest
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
            assertEquals("R", (repository.get() as ApiResult.Success).data?.regions?.first()?.code)
            repository.get(); assertEquals(1, server.requestCount)
            now = 3_600_000
            server.enqueue(MockResponse.Builder().code(503).body("unavailable").build())
            assertTrue(repository.get() is ApiResult.Failure)
            server.enqueue(MockResponse.Builder().body(body).build())
            assertTrue(repository.get() is ApiResult.Success); assertEquals(3, server.requestCount)
        } finally { server.close() }
    }
}

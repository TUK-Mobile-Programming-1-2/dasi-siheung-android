package com.dasisiheung.android.core.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.Assert.*
import org.junit.Test

class ApiContractTest {
    @Test fun errorsAndEmptyBodiesRetainStatusWithoutLogging() = runTest {
        val server = MockWebServer()
        try {
            server.start()
            val api = backendRetrofit(server.url("/").toString(), OkHttpClient()).create(OptionsApi::class.java)
            server.enqueue(MockResponse.Builder().code(403).body("""{"success":false,"error":{"code":"FUTURE_CODE","fieldErrors":[{"field":"x","reason":"bad"}]},"extra":1}""").build())
            val error = apiCall { api.options() } as ApiResult.Failure
            assertEquals(403, error.status); assertEquals("FUTURE_CODE", error.error?.code); assertEquals("x", error.error?.fieldErrors?.first()?.field)
            server.enqueue(MockResponse.Builder().code(401).body("not json").build())
            val nonJson = apiCall { api.options() } as ApiResult.Failure
            assertEquals(ApiResult.Kind.HTTP, nonJson.kind); assertEquals(401, nonJson.status)
            server.enqueue(MockResponse.Builder().code(200).body("").build())
            assertEquals(ApiResult.Kind.PROTOCOL, (apiCall { api.options() } as ApiResult.Failure).kind)
        } finally { server.close() }
    }
    @Test fun cancellationPropagates() = runTest {
        try { apiCall<Options> { throw CancellationException() }; fail() } catch (_: CancellationException) { }
    }
    @Test fun pageUsesLongAndBounds() {
        val page = Json.decodeFromString<PageResponse<String>>("""{"content":[],"page":0,"size":20,"totalElements":3000000000,"totalPages":1,"hasNext":false}""")
        assertEquals(3000000000L, page.totalElements)
        assertEquals(20, PageQuery().size)
        assertThrows(IllegalArgumentException::class.java) { PageQuery(size = 101) }
        assertThrows(IllegalArgumentException::class.java) { PageQuery(page = -1) }
    }
    @Test fun signupAndLogoutUseSourceContract() = runTest {
        val server = MockWebServer()
        try {
            server.start()
            val api = backendRetrofit(server.url("/").toString(), OkHttpClient()).create(RemoteAuthApi::class.java)
            server.enqueue(MockResponse.Builder().code(201).body("""{"success":true,"data":{"id":3,"email":"x@example.com","name":"n","role":"USER"}}""").build())
            val signup = apiCall { api.signup(SignupRequest("x@example.com", "test1234", "n", "01012345678", "tok", SignupRole.USER)) }
            assertEquals(201, (signup as ApiResult.Success).status)
            val signupRequest = server.takeRequest(); assertEquals("/api/v1/auth/signup", signupRequest.target); assertEquals("POST", signupRequest.method)
            server.enqueue(MockResponse.Builder().code(200).body("""{"success":true}""").build())
            val logout = apiCall { api.logout(RefreshTokenRequest("fixture")) }
            assertTrue(logout is ApiResult.Success); assertNull((logout as ApiResult.Success).data)
            assertEquals("/api/v1/auth/logout", server.takeRequest().target)
        } finally { server.close() }
    }

}

package com.dasisiheung.android.core.data

import kotlinx.coroutines.async
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.Assert.*
import org.junit.Test

class SessionTest {
    private class MemoryStore(var value: SessionTokens?) : SessionStore {
        override suspend fun read() = value
        override suspend fun replace(tokens: SessionTokens?) { value = tokens }
    }
    private val tokenBody = """{"success":true,"data":{"tokenType":"Bearer","accessToken":"new","accessTokenExpiresIn":100,"refreshToken":"rotated","refreshTokenExpiresIn":200,"member":{"id":1,"email":"x@example.com","name":"n","role":"USER"}}}"""
    @Test fun concurrentReadsRefreshOnceAndReplayOnce() = runTest {
        val server = MockWebServer()
        try {
            server.start()
            val api = backendRetrofit(server.url("/").toString(), OkHttpClient()).create(RemoteAuthApi::class.java)
            val store = MemoryStore(SessionTokens("Bearer", "old", "previous"))
            val session = SessionRepository(store, api)
            server.enqueue(MockResponse.Builder().body(tokenBody).build())
            suspend fun request(header: String): ApiResult<String> = if (header.endsWith("old")) ApiResult.Failure(ApiResult.Kind.HTTP, 401) else ApiResult.Success("ok", 200)
            val a = async { session.readWithRefresh(::request) }; val b = async { session.readWithRefresh(::request) }
            assertTrue(a.await() is ApiResult.Success); assertTrue(b.await() is ApiResult.Success)
            assertEquals(1, server.requestCount); assertEquals("rotated", store.value?.refreshToken)
        } finally { server.close() }
    }
    @Test fun logoutClearsEvenWhenServerFails() = runTest {
        val server = MockWebServer()
        try {
            server.start(); server.enqueue(MockResponse.Builder().code(500).body("failure").build())
            val store = MemoryStore(SessionTokens("Bearer", "old", "previous"))
            val session = SessionRepository(store, backendRetrofit(server.url("/").toString(), OkHttpClient()).create(RemoteAuthApi::class.java))
            assertTrue(session.logout() is ApiResult.Failure); assertNull(store.value)
            assertEquals(401, (session.readWithRefresh<String> { ApiResult.Success("bad", 200) } as ApiResult.Failure).status)
        } finally { server.close() }
    }
    @Test fun logoutDuringFirstRequestPreventsRefreshAndReplay() = runTest {
        val server = MockWebServer()
        try {
            server.start(); server.enqueue(MockResponse.Builder().body("""{"success":true}""").build())
            val store = MemoryStore(SessionTokens("Bearer", "old", "previous"))
            val session = SessionRepository(store, backendRetrofit(server.url("/").toString(), OkHttpClient()).create(RemoteAuthApi::class.java))
            val entered = CompletableDeferred<Unit>(); val release = CompletableDeferred<Unit>(); var calls = 0
            val request = async { session.readWithRefresh<String> { calls++; entered.complete(Unit); release.await(); ApiResult.Failure(ApiResult.Kind.HTTP, 401) } }
            entered.await()
            assertTrue(session.logout() is ApiResult.Success)
            release.complete(Unit)
            assertEquals(401, (request.await() as ApiResult.Failure).status)
            assertEquals(1, calls); assertEquals(1, server.requestCount); assertNull(store.value)
        } finally { server.close() }
    }

    @Test fun lateLoginCannotRestoreAfterLogout() = runTest {
        val server = MockWebServer()
        try {
            server.start(); server.enqueue(MockResponse.Builder().body("""{"success":true}""").build())
            val store = MemoryStore(SessionTokens("Bearer", "old", "previous"))
            val session = SessionRepository(store, backendRetrofit(server.url("/").toString(), OkHttpClient()).create(RemoteAuthApi::class.java))
            val ticket = session.beginLogin()
            session.logout()
            val token = TokenResponse("Bearer", "new", 1, "rotated", 1, MemberSummary(1, "x@example.com", "n", "USER"))
            assertFalse(session.replaceAfterLogin(ticket, token)); assertNull(store.value)
        } finally { server.close() }
    }

    @Test fun cancelledRefreshClearsPossiblyRotatedCredentials() = runTest {
        val server = MockWebServer()
        try {
            server.start()
            val api = backendRetrofit(server.url("/").toString(), OkHttpClient()).create(RemoteAuthApi::class.java)
            val entered = CompletableDeferred<Unit>()
            val pending = object : RemoteAuthApi by api {
                override suspend fun refresh(request: RefreshTokenRequest): retrofit2.Response<Envelope<TokenResponse>> {
                    entered.complete(Unit); awaitCancellation()
                }
            }
            val store = MemoryStore(SessionTokens("Bearer", "old", "previous"))
            val session = SessionRepository(store, pending)
            val job = launch { session.readWithRefresh<String> { ApiResult.Failure(ApiResult.Kind.HTTP, 401) } }
            entered.await(); job.cancelAndJoin(); assertNull(store.value)
        } finally { server.close() }
    }

}

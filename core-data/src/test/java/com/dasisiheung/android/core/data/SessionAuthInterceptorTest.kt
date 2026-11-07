package com.dasisiheung.android.core.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import retrofit2.create
import java.util.concurrent.TimeUnit

/** A plain OkHttp client behind [SessionAuthInterceptor] and the real [ServerSession], against a local MockWebServer. */
class SessionAuthInterceptorTest {
    private class MemoryStore(@Volatile var value: SessionTokens? = null) : SessionStore {
        override suspend fun read() = value
        override suspend fun replace(tokens: SessionTokens?) { value = tokens }
    }
    private val server = MockWebServer().apply { start() }
    private val retrofit = backendRetrofit(server.url("/").toString(), OkHttpClient())
    private val store = MemoryStore(SessionTokens("Bearer", "old-access", "old-refresh", 7, "USER"))
    private val session = ServerSession(store, retrofit.create(), retrofit.create(), CoroutineScope(Dispatchers.Unconfined))
    private val client = OkHttpClient.Builder().addInterceptor(SessionAuthInterceptor(session)).build()

    @After fun tearDown() = server.close()

    private fun respond(code: Int, body: String = """{"success":true}""") = server.enqueue(MockResponse.Builder().code(code).body(body).build())
    private fun next(): RecordedRequest = requireNotNull(server.takeRequest(5, TimeUnit.SECONDS)) { "no request reached the server" }
    private fun line(r: RecordedRequest) = "${r.method} ${r.target} ${r.headers["Authorization"]}"
    private fun profile() = """{"success":true,"data":{"id":7,"email":"x@example.com","name":"n","phone":"01012345678","role":"USER","status":"ACTIVE","createdAt":"2026-10-20T21:00:00"}}"""
    private fun tokens() = """{"success":true,"data":{"tokenType":"Bearer","accessToken":"new-access","accessTokenExpiresIn":1800,"refreshToken":"new-refresh","refreshTokenExpiresIn":1209600,"member":{"id":7,"email":"x@example.com","name":"n","role":"USER"}}}"""

    private fun restored() = runBlocking { respond(200, profile()); session.restore(); session.verification?.join(); next() }
    private fun get() = client.newCall(Request.Builder().url(server.url("/x")).build()).execute()
    private fun post() = client.newCall(Request.Builder().url(server.url("/x")).post("{}".toRequestBody()).build()).execute()

    @Test fun signedOutPassesTheRequestUntouched() {
        respond(200)
        assertEquals(200, get().use { it.code })
        assertNull(next().headers["Authorization"])
    }

    @Test fun aSignedInRequestCarriesTheSessionToken() {
        restored(); respond(200)
        assertEquals(200, get().use { it.code })
        assertEquals("GET /x Bearer old-access", line(next()))
    }

    @Test fun anExpiredTokenOnAReadRefreshesThroughTheSessionAndReplaysOnce() {
        restored(); respond(401); respond(200, tokens()); respond(200)
        assertEquals(200, get().use { it.code })
        assertEquals(listOf("GET /x Bearer old-access", "POST /api/v1/auth/refresh null", "GET /x Bearer new-access"), (1..3).map { line(next()) })
        assertEquals("new-access", store.value?.accessToken) // the encrypted session is the one that was renewed
    }

    @Test fun aMutationIsSentOnceAndOnlyTheTokenIsRenewed() {
        restored(); respond(401); respond(401); respond(200, tokens()); respond(200, profile())
        assertEquals(401, post().use { it.code })
        val sent = (1..4).map { line(next()) }
        assertEquals("POST /x Bearer old-access", sent.first())
        assertEquals(1, sent.count { it.startsWith("POST /x") }) // never replayed: repeating it stays the user's decision
        assertEquals("new-access", store.value?.accessToken)
    }

    @Test fun aReplyForAnIdentityThatLeftDuringTheCallBecomesA401() {
        restored()
        server.enqueue(MockResponse.Builder().code(200).body("mine").headersDelay(400, TimeUnit.MILLISECONDS).build())
        respond(200) // logout
        val call = CoroutineScope(Dispatchers.IO).async { get().use { it.code } }
        next() // the request is in flight
        runBlocking { session.signOut() }
        assertEquals(401, runBlocking { call.await() })
    }
}

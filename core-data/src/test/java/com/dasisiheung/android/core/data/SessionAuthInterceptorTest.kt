package com.dasisiheung.android.core.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.ResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import retrofit2.create
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** A plain OkHttp client behind [SessionAuthInterceptor] and the real [ServerSession], against a local MockWebServer. */
class SessionAuthInterceptorTest {
    private class MemoryStore(@Volatile var value: SessionTokens? = null) : SessionStore {
        @Volatile var failWrites = false // the Keystore refusing a renewed token (not an IOException)
        override suspend fun read() = value
        override suspend fun replace(tokens: SessionTokens?) { if (failWrites && tokens != null) throw IllegalStateException("keystore refused"); value = tokens }
    }
    private val server = MockWebServer().apply { start() }
    private val retrofit = backendRetrofit(server.url("/").toString(), OkHttpClient())
    private val store = MemoryStore(SessionTokens("Bearer", "old-access", "old-refresh", 7, "USER"))
    private val session = ServerSession(store, retrofit.create(), retrofit.create(), CoroutineScope(Dispatchers.Unconfined))
    private val closed = mutableListOf<Int>() // status of every reply whose body was closed
    private val client = OkHttpClient.Builder().addInterceptor(SessionAuthInterceptor(session)).addNetworkInterceptor { chain ->
        val reply = chain.proceed(chain.request())
        val body = reply.body
        reply.newBuilder().body(object : ResponseBody() {
            override fun contentType() = body.contentType()
            override fun contentLength() = body.contentLength()
            override fun source() = body.source()
            override fun close() { synchronized(closed) { closed += reply.code }; body.close() }
        }).build()
    }.build()

    @After fun tearDown() = server.close()

    private fun respond(code: Int, body: String = """{"success":true}""") = server.enqueue(MockResponse.Builder().code(code).body(body).build())
    private fun next(): RecordedRequest = requireNotNull(server.takeRequest(5, TimeUnit.SECONDS)) { "no request reached the server" }
    private fun line(r: RecordedRequest) = "${r.method} ${r.target} ${r.headers["Authorization"]}"
    private fun profile() = """{"success":true,"data":{"id":7,"email":"x@example.com","name":"n","phone":"01012345678","role":"USER","status":"ACTIVE","createdAt":"2026-10-20T21:00:00"}}"""
    private fun tokens() = """{"success":true,"data":{"tokenType":"Bearer","accessToken":"new-access","accessTokenExpiresIn":1800,"refreshToken":"new-refresh","refreshTokenExpiresIn":1209600,"member":{"id":7,"email":"x@example.com","name":"n","role":"USER"}}}"""

    private fun restored() = runBlocking { respond(200, profile()); session.restore(); session.verification?.join(); next() }
    private fun get() = client.newCall(Request.Builder().url(server.url("/x")).build()).execute()
    private fun post() = client.newCall(Request.Builder().url(server.url("/x")).post("{}".toRequestBody()).build()).execute()

    @Test fun signedOutSendsNoTokenEvenOneTheCallerAdded() {
        respond(200)
        val stale = Request.Builder().url(server.url("/x")).header("Authorization", "Bearer left-over").build()
        assertEquals(200, client.newCall(stale).execute().use { it.code })
        assertNull(next().headers["Authorization"]) // the session is the only token source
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

    @Test fun aHeadIsAReadToo() {
        restored(); respond(401, ""); respond(200, tokens()); respond(200, "") // a HEAD reply has no body
        assertEquals(200, client.newCall(Request.Builder().url(server.url("/x")).head().build()).execute().use { it.code })
        assertEquals(listOf("HEAD /x Bearer old-access", "POST /api/v1/auth/refresh null", "HEAD /x Bearer new-access"), (1..3).map { line(next()) })
    }

    @Test fun anAuthCallCarriesNoSessionTokenAndIsNeverTreatedAsAMutation() {
        restored(); respond(401) // a wrong password
        val login = Request.Builder().url(server.url("/api/v1/auth/login")).header("Authorization", "Bearer left-over").post("{}".toRequestBody()).build()
        assertEquals(401, client.newCall(login).execute().use { it.code })
        assertEquals("POST /api/v1/auth/login null", line(next()))
        assertEquals(2, server.requestCount) // restore + the login: no /members/me probe, no refresh
    }

    @Test fun aMutationIsSentOnceAndOnlyTheTokenIsRenewed() {
        restored(); respond(401); respond(401); respond(200, tokens()); respond(200, profile())
        assertEquals(401, post().use { it.code })
        val sent = (1..4).map { line(next()) }
        assertEquals("POST /x Bearer old-access", sent.first())
        assertEquals(1, sent.count { it.startsWith("POST /x") }) // never replayed: repeating it stays the user's decision
        assertEquals("new-access", store.value?.accessToken)
    }

    @Test fun aReplyThatTheCallerNeverSeesIsClosedWhenTheRenewedTokenCannotBeStored() {
        restored(); store.failWrites = true
        respond(401); respond(200, tokens())
        val failure = assertThrows(IOException::class.java) { get() } // what OkHttp hands to the caller instead of crashing its thread
        assertEquals(IllegalStateException::class.java, failure.cause?.javaClass)
        assertEquals(listOf(401), synchronized(closed) { closed.toList() })
    }

    @Test fun aReplyForAnIdentityThatLeftDuringTheCallBecomesA401() {
        restored()
        val arrived = CountDownLatch(1); val release = CountDownLatch(1)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse =
                if (request.target == "/x") { arrived.countDown(); release.await(5, TimeUnit.SECONDS); MockResponse.Builder().code(200).body("mine").build() }
                else MockResponse.Builder().code(200).body("""{"success":true}""").build() // logout
        }
        val call = CoroutineScope(Dispatchers.IO).async { get().use { it.code } }
        assertEquals(true, arrived.await(5, TimeUnit.SECONDS))
        runBlocking { session.signOut() } // finished before the reply is released: no timing window
        release.countDown()
        assertEquals(401, runBlocking { call.await() })
        assertEquals(listOf(200), synchronized(closed) { closed.toList() }) // the old account's reply is closed, not handed on
    }
}

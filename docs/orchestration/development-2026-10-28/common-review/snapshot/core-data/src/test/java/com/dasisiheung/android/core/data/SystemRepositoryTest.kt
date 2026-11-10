package com.dasisiheung.android.core.data

import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.TimeUnit

class SystemRepositoryTest {
    private val server = MockWebServer()

    @Before fun start() = server.start()
    @After fun stop() = server.close()

    private fun repo(client: OkHttpClient? = null) =
        SystemRepository(if (client == null) systemApi(server.url("/").toString()) else systemApi(server.url("/").toString(), client))

    private fun json(body: String) = MockResponse.Builder().code(200).addHeader("Content-Type", "application/json").body(body).build()

    private fun reason(r: Result<Ping>) = (r.exceptionOrNull() as PingFailure).reason

    /** Body copied from the system-ping example in backend openapi3.yaml. */
    @Test fun parsesOpenApiExample() = runTest {
        server.enqueue(json("""{"success":true,"data":{"status":"OK","serverTime":"2026-10-20T21:00:00+09:00"}}"""))
        val ping = repo().ping().getOrThrow()
        assertEquals("OK", ping.status)
        assertEquals("/api/v1/system/ping", server.takeRequest().target)
    }

    @Test fun failuresAreTypedAndCarryNoPayload() = runTest {
        server.enqueue(MockResponse.Builder().code(500).body("""{"secret":"internal stack trace"}""").build())
        val http = repo().ping()
        assertEquals(PingFailure.Reason.HTTP, reason(http))
        assertFalse(http.exceptionOrNull()!!.message!!.contains("secret"))

        server.enqueue(json("""{"success":true,"data":{"status":"DOWN","serverTime":"leaky-value"}}"""))
        val bad = repo().ping()
        assertEquals(PingFailure.Reason.UNEXPECTED_RESPONSE, reason(bad))
        assertFalse(bad.exceptionOrNull()!!.message!!.contains("leaky-value"))

        server.enqueue(json("not json"))
        assertEquals(PingFailure.Reason.UNEXPECTED_RESPONSE, reason(repo().ping()))
    }

    @Test fun hungServerTimesOutAsNetworkFailure() = runTest {
        // Headers arrive, body never does: the finite read/call timeout must end the call.
        server.enqueue(MockResponse.Builder().code(200).addHeader("Content-Type", "application/json")
            .body("""{"success":true}""").bodyDelay(5, TimeUnit.SECONDS).build())
        val short = OkHttpClient.Builder().readTimeout(200, TimeUnit.MILLISECONDS).callTimeout(1, TimeUnit.SECONDS).build()
        assertEquals(PingFailure.Reason.NETWORK, reason(repo(short).ping()))
    }

    /**
     * Real backend on the host (./gradlew bootRun in dasi-siheung-backend). Opt-in only:
     * run with env DASI_LIVE_BACKEND=http://localhost:8080/ (inherited by the test JVM), otherwise skipped.
     */
    @Test fun liveLocalBackend() = runTest {
        val base = System.getenv("DASI_LIVE_BACKEND")
        assumeTrue("live backend test is opt-in (DASI_LIVE_BACKEND=<base url>)", !base.isNullOrBlank())
        val ping = SystemRepository(systemApi(base!!)).ping().getOrThrow()
        assertEquals("OK", ping.status)
        assertTrue(ping.serverTime.isNotBlank())
    }
}

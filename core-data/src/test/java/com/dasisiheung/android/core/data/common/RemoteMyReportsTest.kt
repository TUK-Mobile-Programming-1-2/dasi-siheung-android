package com.dasisiheung.android.core.data.common

import com.dasisiheung.android.core.data.ServerSession
import com.dasisiheung.android.core.data.SessionStore
import com.dasisiheung.android.core.data.SessionTokens
import com.dasisiheung.android.core.data.backendRetrofit
import com.dasisiheung.android.core.data.remote.MyReportResponse
import com.dasisiheung.android.core.data.remote.RemoteCommunity
import com.dasisiheung.android.core.data.remote.RemoteFaqs
import com.dasisiheung.android.core.data.remote.RemoteReports
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.create
import java.util.concurrent.TimeUnit

/** GET /api/v1/members/me/reports (backend PR 50) through the real [ServerSession] against a local MockWebServer: not the live server. */
class RemoteMyReportsTest {
    private class MemoryStore(@Volatile var value: SessionTokens? = null) : SessionStore {
        override suspend fun read() = value
        override suspend fun replace(tokens: SessionTokens?) { value = tokens }
    }
    private val server = MockWebServer().apply { start() }
    private val retrofit = backendRetrofit(server.url("/").toString(), OkHttpClient())
    private val store = MemoryStore(SessionTokens("Bearer", "old-access", "old-refresh", 7, "USER"))
    private val session = ServerSession(store, retrofit.create(), retrofit.create(), CoroutineScope(Dispatchers.Unconfined))

    @After fun tearDown() = server.close()

    private fun respond(code: Int, body: String = """{"success":true}""") = server.enqueue(MockResponse.Builder().code(code).body(body).build())
    private fun next(): RecordedRequest = requireNotNull(server.takeRequest(5, TimeUnit.SECONDS)) { "no request reached the server" }
    private fun error(code: String) = """{"success":false,"error":{"code":"$code","message":"서버 문구"}}"""
    private fun profile() = """{"success":true,"data":{"id":7,"email":"x@example.com","name":"n","phone":"01012345678","role":"USER","status":"ACTIVE","createdAt":"2026-10-20T21:00:00"}}"""
    private fun tokens() = """{"success":true,"data":{"tokenType":"Bearer","accessToken":"new-access","accessTokenExpiresIn":1800,"refreshToken":"new-refresh","refreshTokenExpiresIn":1209600,"member":{"id":7,"email":"x@example.com","name":"n","role":"USER"}}}"""

    private fun restored(): ServerSession = runBlocking { respond(200, profile()); session.restore(); session.verification?.join(); next(); session }
    private fun support(s: ServerSession) = RemoteSupportRepository(s, RemoteReports(retrofit.create()), RemoteCommunity(retrofit.create()), RemoteFaqs(retrofit.create()))

    private fun row(
        id: Long, status: String = "PENDING", type: String = "SPACE", summary: String? = "정왕역 앞 코너 상가", reason: String = "FALSE_INFORMATION",
        createdAt: String = "2026-11-03T10:20:30", resolvedAt: String? = null, photoCount: Int = 0,
    ) = """{"id":$id,"targetType":"$type","targetId":10,"targetSummary":${summary?.let { "\"$it\"" } ?: "null"},"reason":"$reason","detail":"비밀 상세",""" +
        """"status":"$status","photoCount":$photoCount,"createdAt":"$createdAt","resolvedAt":${resolvedAt?.let { "\"$it\"" } ?: "null"}}"""
    private fun page(rows: List<String>, page: Int = 0, hasNext: Boolean = false) =
        """{"success":true,"data":{"content":[${rows.joinToString(",")}],"page":$page,"size":100,"totalElements":${rows.size},"totalPages":${if (hasNext) page + 2 else page + 1},"hasNext":$hasNext}}"""

    @Test fun sendsOneBearerGetWithPagingAndNoStatusFilter() {
        val s = restored(); respond(200, page(listOf(row(1))))
        val list = runBlocking { support(s).myReports() }
        val request = next()
        assertEquals("GET", request.method); assertEquals("/api/v1/members/me/reports?page=0&size=100", request.target)
        assertEquals("Bearer old-access", request.headers["Authorization"])
        assertEquals(1, list.size); assertEquals(2, server.requestCount) // restore + exactly one read
    }

    @Test fun mapsEveryKnownStatusAndShowsOnlyWhatTheServerSaid() {
        val s = restored()
        respond(200, page(listOf(
            row(3, "PENDING"), row(2, "RESOLVED", type = "POST", summary = "글 제목", reason = "SPAM", resolvedAt = "2026-11-04T09:00:00"),
            row(1, "DISMISSED", type = "MEMBER", summary = "홍길동", reason = "ABUSIVE", createdAt = "2026-10-01T00:00:00"),
        )))
        val (a, b, c) = runBlocking { support(s).myReports() }
        assertEquals(listOf("3", "2", "1"), listOf(a.id, b.id, c.id)) // the server's newest-first order is kept
        assertEquals(ReportStatus.REVIEWING, a.status); assertEquals("공간 · 정왕역 앞 코너 상가", a.title)
        assertEquals("2026.11.03", a.date); assertEquals("허위 정보 · 처리를 기다리고 있어요", a.result)
        assertEquals(ReportStatus.DONE, b.status); assertEquals("게시글 · 글 제목", b.title); assertEquals("광고 · 도배 · 조치가 완료됐어요", b.result)
        assertEquals(ReportStatus.DISMISSED, c.status); assertEquals("사용자 · 홍길동", c.title); assertEquals("욕설 · 비방 · 검토 결과 기각됐어요", c.result)
        assertEquals("2026.10.01", c.date)
        // The server sends no admin note or action: none is made up.
        assertFalse((a.result + b.result + c.result).contains("삭제")); assertFalse((a.result + b.result + c.result).contains("경고"))
    }

    @Test fun aDeletedTargetAndUnknownValuesNeverInventAStatus() {
        val s = restored()
        respond(200, page(listOf(row(5, status = "ESCALATED", type = "ROOM", summary = null, reason = "NEW_REASON"))))
        val only = runBlocking { support(s).myReports() }.single()
        assertEquals(ReportStatus.UNKNOWN, only.status); assertEquals("", only.status.label) // the screen draws no badge for it
        assertEquals("대상 · 삭제된 대상", only.title); assertEquals("", only.result)
    }

    @Test fun anEmptyServerListIsEmptyNotAnError() {
        val s = restored(); respond(200, page(emptyList()))
        assertEquals(emptyList<MyReport>(), runBlocking { support(s).myReports() })
    }

    @Test fun readsEveryPageAndDropsADuplicateRowCausedByANewReport() {
        val s = restored()
        respond(200, page(listOf(row(4), row(3)), page = 0, hasNext = true))
        respond(200, page(listOf(row(3), row(2), row(1)), page = 1, hasNext = false)) // a new report shifted row 3 to page 1
        val list = runBlocking { support(s).myReports() }
        assertEquals(listOf("4", "3", "2", "1"), list.map { it.id })
        assertEquals("/api/v1/members/me/reports?page=0&size=100", next().target)
        assertEquals("/api/v1/members/me/reports?page=1&size=100", next().target)
    }

    @Test fun aFailedLaterPageFailsTheWholeListInsteadOfShowingAPartialOne() {
        val s = restored()
        respond(200, page(listOf(row(2)), hasNext = true)); respond(500, error("INTERNAL_SERVER_ERROR"))
        assertThrows(RemoteCallException::class.java) { runBlocking { support(s).myReports() } }
    }

    @Test fun aPageNumberThatDoesNotMatchTheRequestIsRefusedAndNeverLoopsForever() {
        val s = restored()
        respond(200, page(listOf(row(1)), page = 7, hasNext = true))
        assertThrows(RemoteCallException::class.java) { runBlocking { support(s).myReports() } }
        assertEquals(2, server.requestCount)
    }

    @Test fun anExpiredTokenRefreshesOnceAndReplaysTheReadWithTheNewToken() {
        val s = restored()
        respond(401, error("EXPIRED_TOKEN")); respond(200, tokens()); respond(200, page(listOf(row(1))))
        assertEquals(1, runBlocking { support(s).myReports() }.size)
        val paths = (1..3).map { next().let { r -> "${r.method} ${r.target.substringBefore('?')}" } }
        assertEquals(listOf("GET /api/v1/members/me/reports", "POST /api/v1/auth/refresh", "GET /api/v1/members/me/reports"), paths)
    }

    @Test fun failuresAreVisibleAndDistinctFromEmpty() {
        val s = restored()
        for ((status, code) in listOf(403 to "FORBIDDEN", 404 to "RESOURCE_NOT_FOUND", 500 to "INTERNAL_SERVER_ERROR", 400 to "INVALID_INPUT")) {
            respond(status, error(code))
            val failure = assertThrows(RemoteCallException::class.java) { runBlocking { support(s).myReports() } }
            assertEquals(status, failure.failure.status)
            assertEquals("/api/v1/members/me/reports?page=0&size=100", next().target)
        }
    }

    @Test fun signedOutNeverSendsARequest() {
        val s = restored(); respond(200); runBlocking { s.signOut() }; next()
        val before = server.requestCount
        assertThrows(StaleSessionException::class.java) { runBlocking { support(s).myReports() } }
        assertEquals(before, server.requestCount)
    }

    @Test fun reportsOfAnIdentityThatLeftWhileLoadingAreDiscarded() {
        val s = restored()
        server.enqueue(MockResponse.Builder().code(200).body(page(listOf(row(1)))).bodyDelay(400, TimeUnit.MILLISECONDS).build())
        respond(200) // logout
        val loading = CoroutineScope(Dispatchers.IO).async { runCatching { support(s).myReports() } }
        next() // the reports request is in flight
        runBlocking { s.signOut() }
        val result = runBlocking { loading.await() }
        assertTrue(result.isFailure) // the old account's list is never returned after the identity changed
        assertTrue(result.exceptionOrNull() is StaleSessionException || result.exceptionOrNull() is RemoteCallException)
    }

    @Test fun logsAndStringsKeepPersonalTextOut() {
        val dto = MyReportResponse(1, "MEMBER", 9, "홍길동", "ABUSIVE", "비밀 상세", "PENDING", 2, "2026-11-03T10:20:30", null)
        assertFalse(dto.toString().contains("홍길동")); assertFalse(dto.toString().contains("비밀 상세"))
        val shown = MyReport("1", "2026.11.03", "사용자 · 홍길동", "욕설 · 비방", ReportStatus.REVIEWING)
        assertFalse(shown.toString().contains("홍길동")); assertTrue(shown.toString().contains("REVIEWING"))
    }
}

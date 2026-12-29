package com.dasisiheung.android.core.data.remote

import com.dasisiheung.android.core.data.backendRetrofit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.create
import java.time.LocalDate
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class RemoteChatRoomRepositoryTest {
    private val fixedToday = LocalDate.of(2026, 12, 1)
    private val imageUrls = ImageUrlResolver("https://api.example.com")

    private fun jsonResponse(body: String, code: Int = 200) =
        MockResponse.Builder().code(code).body(body).build()

    @Test
    fun `숫자 대화방 ID는 목록 조회 없이 단건 API를 한 번만 직접 호출한다`() {
        val server = MockWebServer().apply { start() }
        try {
            val api = backendRetrofit(server.url("/").toString(), OkHttpClient()).create<DasiApi>()
            val badge = UnreadBadge(api).apply { set(4) }
            val repo = RemoteChatRoomRepository(api, badge, imageUrls, today = { fixedToday })

            // 첫 진입: 목록 0페이지(100건)를 넘긴 대화방 ID 150을 단건 API로 바로 연다.
            server.enqueue(
                jsonResponse(
                    """{"success":true,"data":{"id":150,"spaceId":10,"spaceTitle":"배곧 작업실","counterpart":{"id":7,"name":"제공자","role":"PROVIDER"},"counterpartLastReadMessageId":5,"blockedByMe":false}}""",
                ),
            )
            server.enqueue(
                jsonResponse(
                    """{"success":true,"data":[{"id":11,"conversationId":150,"senderId":7,"senderName":"제공자","mine":false,"content":"안녕하세요","createdAt":"2026-12-01T10:00:00"}]}""",
                ),
            )
            server.enqueue(jsonResponse("""{"success":true,"data":{"content":[],"page":0,"size":100,"totalElements":0,"totalPages":0,"hasNext":false}}"""))
            server.enqueue(jsonResponse("""{"success":true,"data":{"id":10,"title":"배곧 작업실","priceNegotiable":true}}"""))

            val first = runBlocking { repo.room("150") }
            assertEquals("150", first.id)
            assertEquals("제공자", first.title)
            assertEquals(5L, first.counterpartLastReadMessageId)
            assertFalse(first.blocked)
            assertEquals(1, first.messages.size)
            assertEquals(4, badge.count.value) // room()은 자동 markRead·배지 갱신을 하지 않는다

            val firstPaths = List(4) { server.takeRequest(5, TimeUnit.SECONDS)?.target }
            assertEquals(
                listOf(
                    "/api/v1/conversations/150",
                    "/api/v1/conversations/150/messages?size=100",
                    "/api/v1/applications?page=0&size=100",
                    "/api/v1/spaces/10",
                ),
                firstPaths,
            )
            assertNull(server.takeRequest(100, TimeUnit.MILLISECONDS))

            // 재진입: 캐시에 있으면 최신 차단·읽음 상태를 단건 API 한 번으로 갱신한다.
            server.enqueue(
                jsonResponse(
                    """{"success":true,"data":{"id":150,"spaceId":10,"spaceTitle":"배곧 작업실","counterpart":{"id":7,"name":"제공자","role":"PROVIDER"},"counterpartLastReadMessageId":11,"blockedByMe":true}}""",
                ),
            )
            server.enqueue(jsonResponse("""{"success":true,"data":[]}"""))
            server.enqueue(jsonResponse("""{"success":true,"data":{"content":[],"page":0,"size":100,"totalElements":0,"totalPages":0,"hasNext":false}}"""))
            server.enqueue(jsonResponse("""{"success":true,"data":{"id":10,"title":"배곧 작업실","priceNegotiable":false}}"""))

            val second = runBlocking { repo.room("150") }
            assertEquals(11L, second.counterpartLastReadMessageId)
            assertTrue(second.blocked)
            assertFalse(second.negotiable)
            assertEquals("/api/v1/conversations/150", server.takeRequest(5, TimeUnit.SECONDS)?.target)
        } finally {
            server.close()
        }
    }

    @Test
    fun `space와 application 참조도 첫 진입 시 중복 단건 조회 없이 연다`() {
        val server = MockWebServer().apply { start() }
        try {
            val api = backendRetrofit(server.url("/").toString(), OkHttpClient()).create<DasiApi>()
            val repo = RemoteChatRoomRepository(api, UnreadBadge(api), imageUrls, today = { fixedToday })

            server.enqueue(jsonResponse("""{"success":true,"data":{"id":201,"spaceId":10,"spaceTitle":"공간 A","counterpart":{"id":7,"name":"제공자"}}}"""))
            server.enqueue(jsonResponse("""{"success":true,"data":[]}"""))
            server.enqueue(jsonResponse("""{"success":true,"data":{"content":[],"page":0,"size":100,"totalElements":0,"totalPages":0,"hasNext":false}}"""))
            server.enqueue(jsonResponse("""{"success":true,"data":{"id":10,"title":"공간 A","priceNegotiable":true}}"""))

            val fromSpace = runBlocking { repo.room("space-10") }
            assertEquals("space-10", fromSpace.id)
            val spaceReq = server.takeRequest(5, TimeUnit.SECONDS)
            assertEquals("POST", spaceReq?.method)
            assertEquals("/api/v1/spaces/10/conversations", spaceReq?.target)
            assertEquals("/api/v1/conversations/201/messages?size=100", server.takeRequest(5, TimeUnit.SECONDS)?.target)
            assertEquals("/api/v1/applications?page=0&size=100", server.takeRequest(5, TimeUnit.SECONDS)?.target)
            assertEquals("/api/v1/spaces/10", server.takeRequest(5, TimeUnit.SECONDS)?.target)
            assertNull(server.takeRequest(100, TimeUnit.MILLISECONDS))

            server.enqueue(jsonResponse("""{"success":true,"data":{"id":202,"spaceId":11,"spaceTitle":"공간 B","counterpart":{"id":8,"name":"제공자2"}}}"""))
            server.enqueue(jsonResponse("""{"success":true,"data":[]}"""))
            server.enqueue(jsonResponse("""{"success":true,"data":{"content":[],"page":0,"size":100,"totalElements":0,"totalPages":0,"hasNext":false}}"""))
            server.enqueue(jsonResponse("""{"success":true,"data":{"id":11,"title":"공간 B","priceNegotiable":true}}"""))

            val fromApp = runBlocking { repo.room("application-7") }
            assertEquals("application-7", fromApp.id)
            val appReq = server.takeRequest(5, TimeUnit.SECONDS)
            assertEquals("POST", appReq?.method)
            assertEquals("/api/v1/applications/7/conversation", appReq?.target)
            assertEquals("/api/v1/conversations/202/messages?size=100", server.takeRequest(5, TimeUnit.SECONDS)?.target)
            assertEquals("/api/v1/applications?page=0&size=100", server.takeRequest(5, TimeUnit.SECONDS)?.target)
            assertEquals("/api/v1/spaces/11", server.takeRequest(5, TimeUnit.SECONDS)?.target)
            assertNull(server.takeRequest(100, TimeUnit.MILLISECONDS))
        } finally {
            server.close()
        }
    }

    @Test
    fun `유효하지 않은 대화방 ID는 서버 목록 조회 없이 404를 던진다`() {
        val server = MockWebServer().apply { start() }
        try {
            val api = backendRetrofit(server.url("/").toString(), OkHttpClient()).create<DasiApi>()
            val repo = RemoteChatRoomRepository(api, UnreadBadge(api), imageUrls, today = { fixedToday })

            for (invalid in listOf("", "abc", "0", "-1", "space-abc", "application-0")) {
                val err = assertThrows(ApiException::class.java) { runBlocking { repo.room(invalid) } }
                assertEquals(404, err.httpStatus)
            }
            assertNull(server.takeRequest(100, TimeUnit.MILLISECONDS))
        } finally {
            server.close()
        }
    }

    @Test
    fun `newMessages는 자동 markRead를 호출하지 않고 명시적 markRead만 서버와 배지를 갱신한다`() {
        val server = MockWebServer().apply { start() }
        try {
            val api = backendRetrofit(server.url("/").toString(), OkHttpClient()).create<DasiApi>()
            val badge = UnreadBadge(api).apply { set(3) }
            val repo = RemoteChatRoomRepository(api, badge, imageUrls, today = { fixedToday })

            server.enqueue(jsonResponse("""{"success":true,"data":{"id":150,"spaceId":10,"spaceTitle":"배곧 작업실"}}"""))
            server.enqueue(
                jsonResponse(
                    """{"success":true,"data":[{"id":12,"conversationId":150,"senderId":7,"senderName":"제공자","mine":false,"content":"새 글","createdAt":"2026-12-01T10:05:00"}]}""",
                ),
            )
            val fresh = runBlocking { repo.newMessages("150", afterMessageId = "11") }
            assertEquals(listOf("12"), fresh.map { it.id })
            assertEquals(3, badge.count.value)
            assertEquals("/api/v1/conversations/150", server.takeRequest(5, TimeUnit.SECONDS)?.target)
            assertEquals("/api/v1/conversations/150/messages?after=11&size=100", server.takeRequest(5, TimeUnit.SECONDS)?.target)
            assertNull(server.takeRequest(100, TimeUnit.MILLISECONDS))

            // 0 이하는 서버를 호출하지 않는다.
            runBlocking { repo.markRead("150", 0L) }
            assertNull(server.takeRequest(100, TimeUnit.MILLISECONDS))

            // 명시적 markRead 호출 시 읽음 API와 배지 갱신이 실행된다.
            server.enqueue(jsonResponse("""{"success":true,"data":{"id":150,"spaceId":10,"spaceTitle":"배곧 작업실"}}"""))
            server.enqueue(jsonResponse("""{"success":true,"data":{"count":1}}"""))
            runBlocking { repo.markRead("150", 12L) }
            val readReq = server.takeRequest(5, TimeUnit.SECONDS)
            assertEquals("POST", readReq?.method)
            assertEquals("/api/v1/conversations/150/read", readReq?.target)
            assertEquals("""{"lastMessageId":12}""", readReq?.body?.utf8())
            assertEquals("/api/v1/conversations/unread-count", server.takeRequest(5, TimeUnit.SECONDS)?.target)
            assertEquals(1, badge.count.value)
        } finally {
            server.close()
        }
    }

    @Test
    fun `clearAccountState가 진행 중인 resolve와 겹치면 이전 계정 캐시를 남기지 않는다`() = runTest {
        val delegate = backendRetrofit("https://example.invalid/", OkHttpClient()).create<DasiApi>()
        val conversationCalls = AtomicInteger(0)
        val firstEntered = CompletableDeferred<Unit>()
        val releaseFirst = CompletableDeferred<Unit>()
        val api = object : DasiApi by delegate {
            override suspend fun conversation(id: Long): ApiResult<ConversationDto> {
                if (conversationCalls.incrementAndGet() == 1) {
                    firstEntered.complete(Unit)
                    releaseFirst.await()
                }
                return ApiResult(success = true, data = ConversationDto(id = id, spaceId = 10, spaceTitle = "공간"))
            }

            override suspend fun messages(id: Long, after: Long?, before: Long?, size: Int) =
                ApiResult(success = true, data = emptyList<MessageDto>())
        }
        val repo = RemoteChatRoomRepository(api, UnreadBadge(api), imageUrls, today = { fixedToday })

        val inFlight = launch { repo.newMessages("150", null) }
        firstEntered.await()
        repo.clearAccountState()
        releaseFirst.complete(Unit)
        inFlight.join()

        // clearAccountState 이전에 시작된 조회 결과는 캐시에 남지 않으므로 다음 호출이 새로 단건 조회한다.
        repo.newMessages("150", null)
        assertEquals(2, conversationCalls.get())
    }

    @Test
    fun `다중 스레드에서 캐시 접근과 clearAccountState가 동시에 실행되어도 안전하다`() = runBlocking {
        val delegate = backendRetrofit("https://example.invalid/", OkHttpClient()).create<DasiApi>()
        val api = object : DasiApi by delegate {
            override suspend fun conversation(id: Long) =
                ApiResult(success = true, data = ConversationDto(id = id, spaceId = 1L, spaceTitle = "공간 $id"))

            override suspend fun messages(id: Long, after: Long?, before: Long?, size: Int) =
                ApiResult(success = true, data = listOf(MessageDto(id = id * 10, conversationId = id, content = "hi")))

            override suspend fun myApplications(status: String?, page: Int, size: Int) =
                ApiResult(
                    success = true,
                    data = PageDto(
                        content = listOf(
                            ApplicationSummaryDto(
                                id = 1L,
                                status = "PENDING",
                                spaceId = 1L,
                                startDate = "2026-12-10",
                                endDate = "2026-12-11",
                            ),
                        ),
                    ),
                )

            override suspend fun application(id: Long) =
                ApiResult(
                    success = true,
                    data = ApplicationDto(id = id, status = "PENDING", startDate = "2026-12-10", endDate = "2026-12-11"),
                )

            override suspend fun space(id: Long) =
                ApiResult(success = true, data = SpaceDetailDto(id = id, title = "공간 $id"))
        }
        val repo = RemoteChatRoomRepository(api, UnreadBadge(api), imageUrls, today = { fixedToday })

        coroutineScope {
            val workers = (1..8).map { worker ->
                async(Dispatchers.Default) {
                    repeat(40) { step ->
                        val roomId = ((worker * 100) + step).toString()
                        val room = repo.room(roomId)
                        assertEquals(roomId, room.id)
                        assertEquals("1", room.applicationId)
                        repo.newMessages(roomId, null)
                    }
                }
            }
            val cleaner = async(Dispatchers.Default) {
                repeat(80) {
                    repo.clearAccountState()
                }
            }
            workers.awaitAll()
            cleaner.await()
        }
    }
}

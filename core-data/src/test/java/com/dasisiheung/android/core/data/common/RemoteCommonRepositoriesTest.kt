package com.dasisiheung.android.core.data.common

import com.dasisiheung.android.core.data.AuthResult
import com.dasisiheung.android.core.data.Options
import com.dasisiheung.android.core.data.OptionsApi
import com.dasisiheung.android.core.data.ApiResult
import com.dasisiheung.android.core.data.PageResponse
import com.dasisiheung.android.core.data.ServerSession
import com.dasisiheung.android.core.data.SessionStore
import com.dasisiheung.android.core.data.SessionTokens
import com.dasisiheung.android.core.data.apiCall
import com.dasisiheung.android.core.data.backendRetrofit
import com.dasisiheung.android.core.data.remote.ActivityPhotoPhase
import com.dasisiheung.android.core.data.remote.ConversationResponse
import com.dasisiheung.android.core.data.remote.Counterpart
import com.dasisiheung.android.core.data.remote.RemoteApplications
import com.dasisiheung.android.core.data.remote.RemoteCommunity
import com.dasisiheung.android.core.data.remote.RemoteConversations
import com.dasisiheung.android.core.data.remote.RemoteFaqs
import com.dasisiheung.android.core.data.remote.RemoteReports
import com.dasisiheung.android.core.data.remote.UploadRejectedException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import retrofit2.create
import com.dasisiheung.android.core.data.remote.MessageResponse
import java.time.LocalDate
import java.util.concurrent.TimeUnit

/** Real [ServerSession] and Retrofit against a local MockWebServer with synthetic values: not the live server. */
class RemoteCommonRepositoriesTest {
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
    private fun profile(id: Long = 7, name: String = "홍길동") =
        """{"success":true,"data":{"id":$id,"email":"x@example.com","name":"$name","phone":"01012345678","role":"USER","status":"ACTIVE","createdAt":"2026-10-20T21:00:00"}}"""
    private fun tokens(access: String = "new-access", refresh: String = "new-refresh") =
        """{"success":true,"data":{"tokenType":"Bearer","accessToken":"$access","accessTokenExpiresIn":1800,"refreshToken":"$refresh","refreshTokenExpiresIn":1209600,"member":{"id":7,"email":"x@example.com","name":"n","role":"USER"}}}"""
    private fun error(code: String) = """{"success":false,"error":{"code":"$code","message":"서버 문구"}}"""

    /** Restores the session and consumes its background identity check, so later requests are the test's own. */
    private fun restored(): ServerSession = runBlocking {
        respond(200, profile()); session.restore(); session.verification?.join(); next(); session
    }
    private fun account(s: ServerSession) =
        RemoteAccountRepository(s, s, retrofit.create(), retrofit.create(), { throw AssertionError("no upload in this test") }, CoroutineScope(Dispatchers.Unconfined))

    private fun awaitProfile(repo: RemoteAccountRepository, name: String) {
        val end = System.currentTimeMillis() + 5_000
        while (repo.profile.value.name != name && System.currentTimeMillis() < end) Thread.sleep(10)
        assertEquals(name, repo.profile.value.name)
    }

    // ---- account ----

    @Test fun profileComesFromTheServerAndShowsNoFullPhone() {
        val s = restored()
        respond(200, profile())
        val repo = account(s)
        awaitProfile(repo, "홍길동")
        assertEquals("/api/v1/members/me", next().target)
        val shown = repo.profile.value
        assertEquals(AccountRole.CREATOR, shown.role); assertEquals("x@example.com", shown.loginId)
        assertEquals("010-****-5678", shown.maskedPhone); assertEquals("2026.10.20", shown.joinedAt)
        assertEquals("", shown.intro) // the server has no intro: not invented
    }

    @Test fun profileNeverOutlivesItsIdentity() {
        val s = restored()
        respond(200, profile())
        val repo = account(s)
        awaitProfile(repo, "홍길동"); next()
        respond(200) // logout
        assertEquals(SignOutOutcome.Done, runBlocking { s.signOut() })
        assertEquals("", repo.profile.value.name); assertNull(repo.profile.value.role)
    }

    @Test fun anOfflineStartRecoversOnRefresh() {
        val s = restored()
        respond(503, "down")
        val repo = account(s)
        next() // the load reached the server; its 503 is handled asynchronously after this
        val end = System.currentTimeMillis() + 5_000
        while (!repo.profileLoadFailed.value && System.currentTimeMillis() < end) Thread.sleep(10)
        assertEquals("", repo.profile.value.name)
        assertTrue(repo.profileLoadFailed.value)
        respond(200, profile(name = "돌아옴"))
        runBlocking { repo.refresh() }
        assertEquals("돌아옴", repo.profile.value.name)
        assertFalse(repo.profileLoadFailed.value)
    }

    @Test fun changePasswordSendsOnceAndShowsTheServerReasonInTheField() {
        val s = restored()
        respond(200, profile()); val repo = account(s); awaitProfile(repo, "홍길동"); next()
        respond(200)
        runBlocking { repo.changePassword("old12345", "new12345") }
        val request = next()
        assertEquals("PATCH", request.method); assertEquals("/api/v1/members/me/password", request.target)
        assertEquals("""{"currentPassword":"old12345","newPassword":"new12345"}""", request.body?.utf8())
        assertEquals("Bearer old-access", request.headers["Authorization"])

        for ((code, field) in listOf("PASSWORD_MISMATCH" to "currentPassword", "SAME_AS_CURRENT_PASSWORD" to "newPassword")) {
            respond(400, error(code))
            val e = assertThrows(FieldErrorException::class.java) { runBlocking { repo.changePassword("a", "b") } }
            assertEquals(field, e.field); assertEquals("서버 문구", e.message); next()
        }
        respond(400, """{"success":false,"error":{"code":"INVALID_INPUT","fieldErrors":[{"field":"newPassword","reason":"형식"}]}}""")
        assertEquals("형식", assertThrows(FieldErrorException::class.java) { runBlocking { repo.changePassword("a", "b") } }.message); next()
        respond(500, "oops")
        val failure = assertThrows(RemoteCallException::class.java) { runBlocking { repo.changePassword("a", "b") } }
        assertFalse(failure.message!!.contains("oops")); next()
    }

    @Test fun anExpiredTokenRenewsButTheMutationIsNotReplayed() {
        val s = restored()
        respond(200, profile()); val repo = account(s); awaitProfile(repo, "홍길동"); next()
        respond(401, error("EXPIRED_TOKEN")) // the password change
        respond(401, error("EXPIRED_TOKEN")); respond(200, tokens()); respond(200, profile()) // token renewal: GET me, refresh, GET me
        assertThrows(RemoteCallException::class.java) { runBlocking { repo.changePassword("a", "b") } }
        val paths = List(4) { next().let { "${it.method} ${it.target}" } }
        assertEquals(listOf("PATCH /api/v1/members/me/password", "GET /api/v1/members/me", "POST /api/v1/auth/refresh", "GET /api/v1/members/me"), paths)
        assertEquals("new-refresh", store.value?.refreshToken)
        assertEquals(6, server.requestCount) // restore 1 + load 1 + these 4: nothing else was sent
    }

    @Test fun aReadIsReplayedOnceAfterRenewal() {
        val s = restored()
        val chat = RemoteChatRepository(s, RemoteConversations(retrofit.create()), today = { LocalDate.of(2026, 11, 5) })
        respond(401, error("EXPIRED_TOKEN")); respond(200, tokens())
        respond(200, """{"success":true,"data":{"content":[],"page":0,"size":100,"totalElements":0,"totalPages":0,"hasNext":false}}""")
        assertEquals(emptyList<Conversation>(), runBlocking { chat.conversations() })
        assertEquals("Bearer old-access", next().headers["Authorization"])
        assertEquals("/api/v1/auth/refresh", next().target)
        assertEquals("Bearer new-access", next().headers["Authorization"])
    }

    @Test fun withdrawSendsThePasswordOnceThenEndsTheSession() {
        val s = restored()
        respond(200, profile()); val repo = account(s); awaitProfile(repo, "홍길동"); next()
        respond(200); respond(200) // withdraw, then logout
        assertEquals(WithdrawResult.Accepted, runBlocking { repo.withdraw("pw123456") })
        val request = next()
        assertEquals("POST", request.method); assertEquals("/api/v1/members/me/withdraw", request.target); assertEquals("""{"password":"pw123456"}""", request.body?.utf8())
        assertEquals("/api/v1/auth/logout", next().target)
        assertNull(store.value); assertNull(s.role.value); assertFalse(s.snapshot.value.expired)
    }

    @Test fun aRefusedWithdrawKeepsTheSession() {
        val s = restored()
        respond(200, profile()); val repo = account(s); awaitProfile(repo, "홍길동"); next()
        respond(400, error("PASSWORD_MISMATCH"))
        assertEquals(WithdrawResult.WrongPassword, runBlocking { repo.withdraw("wrong") })
        next()
        respond(409, error("WITHDRAWAL_BLOCKED_BY_APPLICATION"))
        assertEquals(WithdrawResult.BlockedByReservation, runBlocking { repo.withdraw("pw123456") })
        next()
        respond(503, "down")
        assertEquals(WithdrawResult.Unavailable, runBlocking { repo.withdraw("pw123456") })
        next()
        assertEquals(AccountRole.CREATOR, s.role.value); assertNotNull(store.value)
    }

    @Test fun noServerContractMeansARefusalNotAFakeSuccess() {
        val s = restored()
        respond(200, profile()); val repo = account(s); awaitProfile(repo, "홍길동"); next()
        val before = server.requestCount
        assertThrows(PendingBackendException::class.java) { runBlocking { repo.updateProfile("n", "i") } }
        assertThrows(PendingBackendException::class.java) { runBlocking { repo.requestPhoneCode("01012345678") } }
        assertThrows(PendingBackendException::class.java) { runBlocking { repo.changePhone("01012345678", "123456") } }
        val support = support(s)
        // faqs() now has a server endpoint: covered in faqsReturnsServerList().
        // myReports() now has a server endpoint: its contract is covered in RemoteMyReportsTest.
        assertThrows(PendingBackendException::class.java) { runBlocking { support.blockedUsers() } }
        assertThrows(PendingBackendException::class.java) { runBlocking { support.createInquiry("계정", "x", emptyList()) } }
        assertThrows(PendingBackendException::class.java) { runBlocking { support.unblock("1") } }
        assertEquals(before, server.requestCount)
    }

    // ---- notification settings ----

    private fun settingsJson(chat: Boolean = true, marketing: Boolean = true, start: Int = 23) =
        """{"success":true,"data":{"push":true,"chat":$chat,"activity":false,"favoriteSpace":false,"marketing":$marketing,"dndEnabled":true,"dndStartHour":$start,"dndEndHour":7,"marketingConsentedAt":null,"updatedAt":"2026-11-09T10:00:00"}}"""
    private fun notifications(s: ServerSession) = RemoteNotificationSettingsRepository(s, retrofit.create(), CoroutineScope(Dispatchers.Unconfined))
    private fun awaitSettings(repo: RemoteNotificationSettingsRepository, expected: NotificationSettings) {
        val end = System.currentTimeMillis() + 5_000
        while (repo.settings.value != expected && System.currentTimeMillis() < end) Thread.sleep(10)
        assertEquals(expected, repo.settings.value)
    }
    private val saved = NotificationSettings(push = true, chat = true, activity = false, favoriteSpace = false, marketing = true, dndEnabled = true, dndStartHour = 23, dndEndHour = 7)

    @Test fun notificationSettingsAreReadThenReplacedWholeAndTheSavedReplyShows() {
        val s = restored()
        respond(200, settingsJson())
        val repo = notifications(s)
        awaitSettings(repo, saved)
        assertEquals("GET /api/v1/members/me/notification-settings", next().let { "${it.method} ${it.target}" })

        respond(200, settingsJson(chat = false, start = 22)) // the server's saved values win over what was sent
        runBlocking { repo.update(saved.copy(chat = false)) }
        val put = next()
        assertEquals("PUT", put.method); assertEquals("Bearer old-access", put.headers["Authorization"])
        // Every field goes, also those equal to the app's defaults: the server requires all eight.
        assertEquals("""{"push":true,"chat":false,"activity":false,"favoriteSpace":false,"marketing":true,"dndEnabled":true,"dndStartHour":23,"dndEndHour":7}""", put.body?.utf8())
        assertEquals(saved.copy(chat = false, dndStartHour = 22), repo.settings.value)

        respond(400, """{"success":false,"error":{"code":"INVALID_INPUT","fieldErrors":[{"field":"dndHoursDistinct","reason":"같은 시각"}]}}""")
        assertThrows(RemoteCallException::class.java) { runBlocking { repo.update(saved.copy(dndStartHour = 7)) } }
        next()
        assertEquals("a refused change puts the saved values back", saved.copy(chat = false, dndStartHour = 22), repo.settings.value)

        respond(503, "down") // the server may have saved it anyway
        respond(503, "down") // and the read after it fails too
        assertThrows(RemoteCallException::class.java) { runBlocking { repo.update(saved.copy(marketing = false)) } }
        assertEquals(listOf("PUT", "GET"), List(2) { next().method }) // read again, not guessed back
        assertEquals("the old values stay on screen, not the defaults", saved.copy(chat = false, dndStartHour = 22), repo.settings.value)
        respond(200, settingsJson(chat = true, marketing = false, start = 22))
        assertThrows("a stale value is not built on", PendingBackendException::class.java) { runBlocking { repo.update(saved) } }
        awaitSettings(repo, saved.copy(marketing = false, dndStartHour = 22))
        assertEquals("GET", next().method)
    }

    /** A screen opening reads again, so a full replace never carries what another device has changed since. */
    @Test fun refreshPicksUpAnotherDevicesChangeButNeverOneOlderThanAWrite() {
        val s = restored()
        respond(200, settingsJson())
        val repo = notifications(s)
        awaitSettings(repo, saved); next()
        respond(200, settingsJson(marketing = false)) // consent withdrawn elsewhere
        runBlocking { repo.refresh() }
        assertEquals(saved.copy(marketing = false), repo.settings.value); next()

        // A read that is still on its way when a write finishes may predate it, so it is dropped.
        server.enqueue(MockResponse.Builder().code(200).headersDelay(500, TimeUnit.MILLISECONDS).body(settingsJson(chat = true, marketing = false)).build())
        respond(200, settingsJson(chat = false, marketing = false))
        val slowRead = CoroutineScope(Dispatchers.IO).launch { repo.refresh() }
        assertEquals("GET", next().method)
        runBlocking { repo.update(saved.copy(chat = false, marketing = false)) }
        assertEquals("PUT", next().method)
        runBlocking { slowRead.join() }
        assertEquals(saved.copy(chat = false, marketing = false), repo.settings.value)

        // Two reads at once: the older one answering last does not bring back what the newer one saw changed.
        server.enqueue(MockResponse.Builder().code(200).headersDelay(500, TimeUnit.MILLISECONDS).body(settingsJson(chat = false, marketing = true)).build())
        respond(200, settingsJson(chat = false, marketing = false))
        val olderRead = CoroutineScope(Dispatchers.IO).launch { repo.refresh() }
        assertEquals("GET", next().method)
        runBlocking { repo.refresh() }; next()
        runBlocking { olderRead.join() }
        assertEquals(saved.copy(chat = false, marketing = false), repo.settings.value)

        // But a newer read that fails voids nothing: the older one's fresh answer still lands.
        server.enqueue(MockResponse.Builder().code(200).headersDelay(500, TimeUnit.MILLISECONDS).body(settingsJson(chat = true, marketing = false)).build())
        respond(503, "down")
        val goodRead = CoroutineScope(Dispatchers.IO).launch { repo.refresh() }
        assertEquals("GET", next().method)
        runBlocking { repo.refresh() }; next()
        runBlocking { goodRead.join() }
        assertEquals(saved.copy(chat = true, marketing = false), repo.settings.value)
    }

    @Test fun noChangeIsSentBeforeTheFirstReadAndSettingsNeverOutliveTheirIdentity() {
        val s = restored()
        respond(503, "down")
        val repo = notifications(s)
        next() // the failed first read
        respond(200, settingsJson()) // the read the refused change starts again
        assertThrows(PendingBackendException::class.java) { runBlocking { repo.update(NotificationSettings(chat = false)) } }
        awaitSettings(repo, saved)
        assertEquals("GET", next().method) // no PUT carried the defaults over the saved values

        respond(200) // logout
        assertEquals(SignOutOutcome.Done, runBlocking { s.signOut() })
        assertEquals(NotificationSettings(), repo.settings.value)
    }

    // ---- chat ----

    @Test fun conversationsMapWithoutInventingARole() {
        val today = LocalDate.of(2026, 11, 5)
        val mapped = ConversationResponse(6, spaceTitle = "공간", counterpart = Counterpart(2, "상대", "ADMIN"), lastMessagePreview = "안녕", lastMessageAt = "2026-11-05T10:35:00", unreadCount = 3).toConversation(today)
        assertEquals("6", mapped.id); assertEquals("상대", mapped.title); assertEquals("안녕", mapped.lastMessage); assertEquals("10:35", mapped.time); assertEquals(3, mapped.unread); assertEquals("공간", mapped.context)
        assertNull(mapped.counterpartRole); assertNull(mapped.counterpartPhotoUrl)
        assertEquals("https://cdn/p.webp", ConversationResponse(1, counterpart = Counterpart(2, "p", "USER", "https://cdn/p.webp")).toConversation(today).counterpartPhotoUrl)
        assertEquals(AccountRole.PROVIDER, ConversationResponse(1, counterpart = Counterpart(2, "p", "PROVIDER")).toConversation(today).counterpartRole)
        assertEquals("", ConversationResponse(1).toConversation(today).time)
        assertEquals("10.10", shortTime("2026-10-10T09:00:00+09:00", today))
        // 메시지는 날짜와 상관없이 말풍선 옆에 시각을 보이고, 날짜는 따로 담는다(대화방 날짜 구분선 기준).
        val old = MessageResponse(id = 1, content = "안녕", createdAt = "2026-10-10T09:05:00+09:00").toChatMessage(today)
        assertEquals("09:05", old.time); assertEquals("2026.10.10", old.date)
        assertEquals("", MessageResponse(id = 2).toChatMessage(today).date)
    }

    @Test fun aFailedListIsAFailureNotAnEmptyList() {
        val s = restored()
        respond(403, error("FORBIDDEN"))
        val chat = RemoteChatRepository(s, RemoteConversations(retrofit.create()))
        assertEquals(403, assertThrows(RemoteCallException::class.java) { runBlocking { chat.conversations() } }.failure.status)
    }

    @Test fun conversationListReadsEveryPageWithTheSameIdentity() {
        val s = restored()
        for (page in 0..1) respond(200, """{"success":true,"data":{"content":[{"id":${page + 1}}],"page":$page,"size":100,"totalElements":2,"totalPages":2,"hasNext":${page == 0}}}""")
        val list = runBlocking { RemoteChatRepository(s, RemoteConversations(retrofit.create())).conversations() }
        assertEquals(listOf("1", "2"), list.map { it.id })
        for (page in 0..1) {
            val request = next()
            assertEquals("/api/v1/conversations?page=$page&size=100", request.target)
            assertEquals("Bearer old-access", request.headers["Authorization"])
        }
    }

    @Test fun oneConversationIsReadByIdNotFromTheWholeList() {
        val s = restored()
        respond(200, """{"success":true,"data":{"id":7,"counterpart":{"id":3,"name":"상대"},"blockedByMe":true,"counterpartLastReadMessageId":42}}""")
        val chat = RemoteChatRepository(s, RemoteConversations(retrofit.create()))
        val c = runBlocking { chat.conversation("7") }!!
        assertEquals("/api/v1/conversations/7", next().target)
        assertTrue(c.blocked)
        assertEquals(42L, c.counterpartLastReadMessageId)
        respond(404, error("CONVERSATION_NOT_FOUND"))
        assertNull(runBlocking { chat.conversation("7") }); next()
        respond(403, error("NOT_CONVERSATION_MEMBER"))
        assertNull(runBlocking { chat.conversation("7") }); next()
        respond(500, error("INTERNAL_ERROR"))
        assertThrows(RemoteCallException::class.java) { runBlocking { chat.conversation("7") } }
    }

    @Test fun messagesReadsFromApiAndMapsToChatMessage() {
        val s = restored()
        respond(200, """{"success":true,"data":[{"id":42,"conversationId":7,"senderId":10,"senderName":"상대방","mine":false,"content":"안녕하세요","createdAt":"2026-11-05T12:00:00+09:00"}]}""")
        val chat = RemoteChatRepository(s, RemoteConversations(retrofit.create()), today = { LocalDate.of(2026, 11, 5) })
        val list = runBlocking { chat.messages("7") }
        assertEquals(1, list.size)
        assertEquals("42", list.first().id)
        assertEquals("안녕하세요", list.first().content)
        assertEquals("상대방", list.first().senderName)
        assertFalse(list.first().mine)
        assertEquals("/api/v1/conversations/7/messages", next().target)
    }

    @Test fun sendMessagePostsContent() {
        val s = restored()
        respond(200, """{"success":true,"data":{"id":43,"conversationId":7,"mine":true,"content":"반갑습니다","createdAt":"2026-11-05T12:01:00+09:00"}}""")
        val chat = RemoteChatRepository(s, RemoteConversations(retrofit.create()), today = { LocalDate.of(2026, 11, 5) })
        val msg = runBlocking { chat.sendMessage("7", "반갑습니다") }
        assertEquals("43", msg.id)
        assertTrue(msg.mine)
        assertEquals("반갑습니다", msg.content)
        val req = next()
        assertEquals("/api/v1/conversations/7/messages", req.target)
        assertEquals("POST", req.method)
        assertTrue(req.body?.utf8()?.contains("반갑습니다") == true)
    }

    @Test fun incompleteOrRepeatedPagesNeverBecomeACompleteList() {
        assertThrows(RemoteCallException::class.java) {
            runBlocking { completeList(maxPages = 2) { q -> ApiResult.Success(PageResponse(listOf(q.page), q.page, 100, 300, 3, true), 200) } }
        }
        assertThrows(RemoteCallException::class.java) {
            runBlocking { completeList<Int> { ApiResult.Success(PageResponse(emptyList(), 1, 100, 0, 0, false), 200) } }
        }
        assertThrows(RemoteCallException::class.java) {
            runBlocking { completeList<Int> { ApiResult.Failure(ApiResult.Kind.NETWORK) } }
        }
    }

    // ---- support ----

    private fun support(s: ServerSession) = RemoteSupportRepository(s, RemoteReports(retrofit.create()), RemoteCommunity(retrofit.create()), RemoteFaqs(retrofit.create()))

    @Test fun faqsReturnsServerList() {
        val s = restored()
        val support = support(s)
        respond(200, """{"success":true,"data":[{"id":1,"category":"ACCOUNT","question":"질문1","answer":"답변1"},{"id":2,"category":"SPACE","question":"질문2","answer":"답변2"}]}""")
        val result = runBlocking { support.faqs() }
        val req = next()
        assertEquals("/api/v1/faqs", req.target)
        assertEquals(2, result.size)
        assertEquals(Faq("질문1", "답변1", 1L, "ACCOUNT"), result[0])
        assertEquals(Faq("질문2", "답변2", 2L, "SPACE"), result[1])
    }

    @Test fun faqsReturnsBuiltInWhenApiIsNull() {
        val s = restored()
        val support = RemoteSupportRepository(s, RemoteReports(retrofit.create()), RemoteCommunity(retrofit.create()), null)
        val result = runBlocking { support.faqs() }
        assertEquals(5, result.size)
        assertEquals("신청은 언제 확정되나요?", result[0].question)
    }

    @Test fun reportSendsServerCodesAndChatCannotSubmit() {
        val s = restored()
        val support = support(s)
        assertEquals(listOf("FRAUD", "FALSE_INFORMATION", "ABUSIVE", "SPAM", "INAPPROPRIATE", "OTHER"), support.reportReasons("space").map { it.code })
        assertEquals(emptyList<ReportReason>(), support.reportReasons("chat"))
        respond(201, """{"success":true,"data":{"id":1,"status":"PENDING"}}""")
        runBlocking { support.report(ReportTarget("user", "12", "t"), "SPAM", "내용") }
        val request = next()
        assertEquals("/api/v1/reports", request.target); assertEquals("Bearer old-access", request.headers["Authorization"])
        assertTrue(request.headers["Content-Type"]!!.startsWith("multipart/form-data"))
        val sent = request.body!!.utf8()
        for ((name, value) in listOf("targetType" to "MEMBER", "targetId" to "12", "reason" to "SPAM", "detail" to "내용")) {
            assertTrue(name, Regex("""name="$name"\r\n(?:[^\r\n]+\r\n)*\r\n$value\r\n""").containsMatchIn(sent))
        }
        val count = server.requestCount
        assertThrows(PendingBackendException::class.java) { runBlocking { support.report(ReportTarget("chat", "12", "t"), "SPAM", "d") } }
        assertThrows(PendingBackendException::class.java) { runBlocking { support.report(ReportTarget("space", "not-a-number", "t"), "SPAM", "d") } }
        assertEquals(count, server.requestCount)
        respond(409, error("DUPLICATE_REPORT"))
        assertThrows(RemoteCallException::class.java) { runBlocking { support.report(ReportTarget("space", "1", "t"), "SPAM", "d") } }
    }

    @Test fun noticesListHasNoBodiesAndOneOpenFetchesItsBody() {
        val s = restored(); val support = support(s); val base = server.requestCount
        respond(200, """{"success":true,"data":{"content":[{"id":2,"category":"NOTICE","title":"점검","createdAt":"2026-10-20T09:00:00"}],"page":0,"size":100,"totalElements":1,"totalPages":1,"hasNext":false}}""")
        val list = runBlocking { support.notices() }
        assertEquals("/api/v1/community/posts?category=NOTICE&page=0&size=100", next().target)
        assertEquals(Notice("2", "공지", "점검", "2026.10.20", emptyList()), list.single())
        assertEquals(base + 1, server.requestCount) // listing never opens a post: an open raises its view count

        respond(200, """{"success":true,"data":{"id":2,"category":"NOTICE","title":"점검","content":"첫 줄\n\n둘째 줄","createdAt":"2026-10-20T09:00:00"}}""")
        assertEquals(listOf("첫 줄", "둘째 줄"), runBlocking { support.notice("2") }?.body)
        assertNull(next().headers["Authorization"])

        respond(200, """{"success":true,"data":{"id":3,"category":"QUESTION","title":"질문"}}""")
        assertNull(runBlocking { support.notice("3") }); next() // another category is not a notice
        respond(404, error("POST_NOT_FOUND"))
        assertNull(runBlocking { support.notice("4") }); next()
        assertNull(runBlocking { support.notice("abc") })
        respond(503, "down")
        assertThrows(RemoteCallException::class.java) { runBlocking { support.notice("5") } }
    }

    // ---- photos ----

    @Test fun photosUploadOncePerCallAndRejectedFilesSendNothing() {
        val s = restored()
        val applications = RemoteApplications(retrofit.create(), retrofit.create())
        val repo = RemotePhotoRecordRepository(s, applications) { uri ->
            if (uri == "gif") throw UploadRejectedException("unsupported file type")
            "x".toRequestBody("image/jpeg".toMediaType())
        }
        respond(201, """{"success":true,"data":[]}""")
        runBlocking { repo.upload("3", ActivityPhotoPhase.AFTER, listOf("a", "b")) }
        assertEquals("/api/v1/applications/3/activity-photos?phase=AFTER", next().target)
        val count = server.requestCount
        assertThrows(UploadRejectedException::class.java) { runBlocking { repo.upload("3", ActivityPhotoPhase.AFTER, listOf("a", "gif")) } }
        assertThrows(PendingBackendException::class.java) { runBlocking { repo.upload("not-a-number", ActivityPhotoPhase.AFTER, listOf("a")) } }
        assertEquals(count, server.requestCount)
        respond(409, error("ACTIVITY_PHOTO_NOT_ALLOWED"))
        assertThrows(RemoteCallException::class.java) { runBlocking { repo.upload("3", ActivityPhotoPhase.AFTER, listOf("a")) } }
        next()

        respond(
            200,
            """{"success":true,"data":[{"id":10,"phase":"BEFORE","uploaderSide":"APPLICANT","uploaderName":"김창작","url":"https://cdn.example.com/p1.jpg?token=signed-secret","createdAt":"2026-11-20T10:00:00"}]}""",
        )
        val listed = runBlocking { repo.list("3") }
        assertEquals("/api/v1/applications/3/activity-photos", next().target)
        assertEquals(ActivityPhotoPhase.BEFORE, listed.single().phase)
        assertEquals("https://cdn.example.com/p1.jpg?token=signed-secret", listed.single().url)
        assertFalse(listed.single().toString().contains("signed-secret"))

        respond(200)
        runBlocking { repo.delete("3", 10L) }
        val delReq = next()
        assertEquals("DELETE", delReq.method)
        assertEquals("/api/v1/applications/3/activity-photos/10", delReq.target)
    }

    // ---- review fixes ----

    @Test fun aRetryAfterAWithdrawalWhoseReplyWasLostEndsTheSession() {
        val s = restored()
        respond(200, profile()); val repo = account(s); awaitProfile(repo, "홍길동"); next()
        respond(404, error("MEMBER_NOT_FOUND")); respond(200) // the account is already gone, then logout
        assertEquals(WithdrawResult.Accepted, runBlocking { repo.withdraw("pw123456") })
        assertNull(store.value); assertNull(s.role.value)
        assertTrue(s.snapshot.value.withdrawn); assertFalse(s.snapshot.value.expired)
    }

    @Test fun anotherNotFoundDoesNotEndTheSession() {
        val s = restored()
        respond(200, profile()); val repo = account(s); awaitProfile(repo, "홍길동"); next()
        respond(404, error("RESOURCE_NOT_FOUND"))
        assertEquals(WithdrawResult.Unavailable, runBlocking { repo.withdraw("pw123456") })
        assertNotNull(store.value); assertEquals(AccountRole.CREATOR, s.role.value)
    }

    @Test fun leavingTheScreenDuringAWithdrawalStillEndsTheSession() = runBlocking {
        val s = restored()
        respond(200, profile()); val repo = account(s); awaitProfile(repo, "홍길동"); next()
        server.enqueue(MockResponse.Builder().code(200).headersDelay(300, TimeUnit.MILLISECONDS).body("""{"success":true}""").build()); respond(200)
        val job = launch(Dispatchers.IO) { repo.withdraw("pw123456") }
        assertEquals("/api/v1/members/me/withdraw", next().target)
        job.cancel(); job.join()
        assertNull(store.value); assertNull(s.role.value); assertTrue(s.snapshot.value.withdrawn)
    }

    @Test fun uploadUsesTheIdentityThatAskedEvenIfAnotherLogsInDuringFileLookup() {
        val s = restored()
        val applications = RemoteApplications(retrofit.create(), retrofit.create())
        val caller = Thread.currentThread()
        var lookupThread: Thread? = null
        val repo = RemotePhotoRecordRepository(s, applications) {
            lookupThread = Thread.currentThread()
            runBlocking { respond(200); s.signOut(); respond(200, tokens()); assertEquals(AuthResult.Success, s.login("b@example.com", "pw123456")) }
            "x".toRequestBody("image/jpeg".toMediaType())
        }
        val failure = assertThrows(RemoteCallException::class.java) { runBlocking { repo.upload("3", ActivityPhotoPhase.AFTER, listOf("a")) } }
        assertEquals(401, failure.failure.status)
        assertNotSame(caller, lookupThread) // resolver queries stay off the caller's thread
        val targets = List(server.requestCount - 1) { next().target }
        assertFalse(targets.toString(), targets.any { it.contains("activity-photos") })
    }

    @Test fun aConversationMovedBetweenPagesIsListedOnce() {
        val s = restored()
        val chat = RemoteChatRepository(s, RemoteConversations(retrofit.create()), today = { LocalDate.of(2026, 11, 5) })
        respond(200, """{"success":true,"data":{"content":[{"id":1},{"id":2}],"page":0,"size":100,"totalElements":3,"totalPages":2,"hasNext":true}}""")
        respond(200, """{"success":true,"data":{"content":[{"id":2},{"id":3}],"page":1,"size":100,"totalElements":3,"totalPages":2,"hasNext":false}}""")
        assertEquals(listOf("1", "2", "3"), runBlocking { chat.conversations() }.map { it.id })
    }

    @Test fun aConversationPrintsNoMessageOrName() {
        val printed = ConversationResponse(6, spaceTitle = "공간명", counterpart = Counterpart(2, "홍길동", "USER"), lastMessagePreview = "비밀").toConversation(LocalDate.of(2026, 11, 5)).toString()
        listOf("비밀", "홍길동", "공간명").forEach { assertFalse(it, printed.contains(it)) }
    }

    @Test fun maskingNeverShowsAShortOrMissingNumber() {
        assertEquals("", maskPhone(null)); assertEquals("", maskPhone("0101")); assertEquals("010-****-5678", maskPhone("01012345678"))
    }

    @Test fun optionsDecodeAllTwentyLists() {
        val groups = listOf(
            "signupRoles", "regions", "activityTypes", "facilities", "buildingUses", "commercialThemes", "usePurposes",
            "proofTypes", "spaceStatuses", "reviewDecisions", "spaceSorts", "applicationStatuses", "negotiationStatuses",
            "offerSides", "photoPhases", "postCategories", "reportTargetTypes", "reportReasons", "reportStatuses", "reportActions",
        )
        val data = groups.joinToString(",") { "\"$it\":[{\"code\":\"code-$it\",\"label\":\"label-$it\"}]" }
        respond(200, "{\"success\":true,\"data\":{$data}}")
        val api: OptionsApi = retrofit.create()
        val options: Options = (runBlocking { apiCall { api.options() } } as ApiResult.Success).data!!
        val decoded = listOf(
            options.signupRoles, options.regions, options.activityTypes, options.facilities, options.buildingUses,
            options.commercialThemes, options.usePurposes, options.proofTypes, options.spaceStatuses, options.reviewDecisions,
            options.spaceSorts, options.applicationStatuses, options.negotiationStatuses, options.offerSides, options.photoPhases,
            options.postCategories, options.reportTargetTypes, options.reportReasons, options.reportStatuses, options.reportActions,
        )
        groups.zip(decoded).forEach { (name, choices) ->
            assertEquals("code-$name", choices.single().code)
            assertEquals("label-$name", choices.single().label)
        }
        val request = next()
        assertEquals("/api/v1/options", request.target)
        assertNull(request.headers["Authorization"])
    }

    @Test fun onlyAnAbsoluteWebAddressReachesTheImageLoader() {
        assertEquals("https://x.supabase.co/storage/v1/object/public/p/a.jpg", webImageUrl(" https://x.supabase.co/storage/v1/object/public/p/a.jpg "))
        assertEquals("http://localhost:8080/local-storage/public/a.jpg", webImageUrl("http://localhost:8080/local-storage/public/a.jpg"))
        for (bad in listOf(null, "", "/files/a.jpg", "files/a.jpg", "file:///data/data/x/shared_prefs/a.xml", "content://media/1", "javascript:x")) {
            assertNull(bad, webImageUrl(bad))
        }
    }
    private fun inquirySupport(s: ServerSession, body: (String) -> okhttp3.RequestBody = {
        "synthetic-photo".toRequestBody("image/jpeg".toMediaType())
    }) = RemoteSupportRepository(s, RemoteReports(retrofit.create()), RemoteCommunity(retrofit.create()),
        inquiries = com.dasisiheung.android.core.data.remote.RemoteInquiries(retrofit.create()), inquiryPhotoBody = body)

    private fun inquiryJson(count: Int = 0) = """{"success":true,"data":{"id":12,"category":"ACCOUNT","content":"내용","status":"WAITING","photoCount":$count,"photos":[],"createdAt":"2026-11-16T10:00:00"}}"""

    @Test fun inquiryCreatesWithMappedCategoryAndRealPhotoUrisPrevalidated() {
        val s = restored()
        val seen = mutableListOf<String>()
        val repo = inquirySupport(s) { seen += it; "image".toRequestBody("image/png".toMediaType()) }
        respond(201, inquiryJson())
        val receipt = runBlocking { repo.createInquiry("계정", " 내용 ", listOf("content://photo/1")) }
        val request = next()
        assertEquals("POST", request.method); assertEquals("/api/v1/inquiries", request.target)
        assertEquals("Bearer old-access", request.headers["Authorization"])
        assertEquals("""{"category":"ACCOUNT","content":"내용"}""", request.body!!.utf8())
        assertEquals(listOf("content://photo/1"), seen)
        assertEquals(InquiryReceipt(12, s.snapshot.value.scope, 7), receipt)
        assertFalse(com.dasisiheung.android.core.data.remote.InquiryRequest("ACCOUNT", "private text").toString().contains("private text"))
    }

    @Test fun inquiryPhotoRetryUsesSameIdAndReconcilesAmbiguousSuccess() {
        val s = restored(); val repo = inquirySupport(s)
        respond(201, inquiryJson())
        val uris = listOf("content://photo/1")
        val receipt = runBlocking { repo.createInquiry("계정", "내용", uris) }; next()
        respond(200, inquiryJson()); respond(500, error("INTERNAL_ERROR"))
        assertThrows(RemoteCallException::class.java) { runBlocking { repo.uploadInquiryPhotos(receipt, uris) } }
        assertEquals("GET", next().method)
        val failed = next(); assertEquals("/api/v1/inquiries/12/photos", failed.target)
        assertTrue(failed.body!!.utf8().contains("name=\"files\""))
        respond(200, inquiryJson(1)) // server already has the photo: previous response may have been lost
        runBlocking { repo.uploadInquiryPhotos(receipt, uris) }
        assertEquals("/api/v1/inquiries/12", next().target)
        assertEquals(4, server.requestCount - 1) // create, detail, upload, reconciliation; no duplicate POST
    }

    @Test fun inquiryUploadIsExplicitlyRetriedAfterUncommittedFailure() {
        val s = restored(); val repo = inquirySupport(s)
        val receipt = InquiryReceipt(12, s.snapshot.value.scope, 7)
        respond(200, inquiryJson()); respond(413, error("FILE_TOO_LARGE"))
        assertThrows(RemoteCallException::class.java) { runBlocking { repo.uploadInquiryPhotos(receipt, listOf("content://photo/1")) } }
        next(); next()
        respond(200, inquiryJson()); respond(200, inquiryJson(1))
        runBlocking { repo.uploadInquiryPhotos(receipt, listOf("content://photo/1")) }
        next(); assertEquals("/api/v1/inquiries/12/photos", next().target)
    }

    @Test fun inquiryRejectsInvalidPhotosBeforeCreationAndNeverUploadsUnderAnotherScope() {
        val s = restored(); val repo = inquirySupport(s) { throw UploadRejectedException("bad type or size") }
        val before = server.requestCount
        assertThrows(UploadRejectedException::class.java) { runBlocking { repo.createInquiry("계정", "내용", List(4) { "content://$it" }) } }
        assertThrows(UploadRejectedException::class.java) { runBlocking { repo.createInquiry("계정", "내용", listOf("content://1")) } }
        assertThrows(IllegalArgumentException::class.java) { runBlocking { repo.createInquiry("bad category", "내용", emptyList()) } }
        assertThrows(StaleSessionException::class.java) { runBlocking { repo.uploadInquiryPhotos(InquiryReceipt(12, s.snapshot.value.scope - 1, 8), listOf("content://1")) } }
        assertEquals(before, server.requestCount)
    }

    @Test fun inquiryDetailUsesFreshAuthorizedReadAndDoesNotHideForbiddenAsMissing() {
        val s = restored(); val repo = inquirySupport(s)
        respond(200, inquiryJson(1)); assertEquals(12L, runBlocking { repo.inquiry(12) }!!.id); next()
        respond(404, error("INQUIRY_NOT_FOUND")); assertNull(runBlocking { repo.inquiry(12) }); next()
        respond(403, error("NOT_INQUIRY_OWNER"))
        assertThrows(RemoteCallException::class.java) { runBlocking { repo.inquiry(12) } }; next()
        val photo = com.dasisiheung.android.core.data.remote.InquiryPhoto(1, "https://example.com/private?token=secret")
        assertFalse(photo.toString().contains("secret"))
    }

    @Test fun myInquiriesPageThroughOwnEndpointWithoutInventingPhotoUrls() {
        val s = restored(); val repo = inquirySupport(s)
        fun page(n: Int, hasNext: Boolean, id: Long) = """{"success":true,"data":{"content":[{"id":$id,"category":"ACCOUNT","content":"내용","status":"WAITING","photoCount":0,"photos":null,"createdAt":"2026-11-16T10:00:00"}],"page":$n,"size":100,"totalElements":2,"totalPages":2,"hasNext":$hasNext}}"""
        respond(200, page(0, true, 12)); respond(200, page(1, false, 11))
        val rows = runBlocking { repo.myInquiries() }
        assertEquals(listOf(12L, 11L), rows.map { it.id }); assertNull(rows.first().photos)
        assertEquals("/api/v1/members/me/inquiries?page=0&size=100", next().target)
        assertEquals("/api/v1/members/me/inquiries?page=1&size=100", next().target)
    }

    @Test fun restoredNewServerSessionReconcilesReceiptUsingStableOwnerNotOldProcessScope() {
        // restored() creates a new ServerSession from the stored account; its current scope starts at one.
        val s = restored(); val repo = inquirySupport(s)
        assertEquals(7L, s.snapshot.value.memberId)
        assertEquals(1L, s.snapshot.value.scope)
        respond(200, inquiryJson(1))
        runBlocking { repo.uploadInquiryPhotos(InquiryReceipt(12, 9, 7), listOf("content://photo/1")) }
        assertEquals("/api/v1/inquiries/12", next().target)
        val before = server.requestCount
        assertThrows(StaleSessionException::class.java) {
            runBlocking { repo.uploadInquiryPhotos(InquiryReceipt(12, 1, 8), listOf("content://photo/1")) }
        }
        assertEquals(before, server.requestCount)
    }

}

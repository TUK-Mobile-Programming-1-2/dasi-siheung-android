package com.dasisiheung.android.core.data

import com.dasisiheung.android.core.data.remote.EquipmentItem
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import mockwebserver3.SocketEffect
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.create

/** Local fixtures shaped like the frozen spec (sha256 6cfbae5a…): no production host is contacted. */
class RemoteProviderWritesTest {
    private val auth = "Bearer fixture-token"
    private val server = MockWebServer()
    private lateinit var writes: RemoteProviderSpaceWrites
    private lateinit var applications: RemoteProviderApplications
    private lateinit var reviews: RemoteProviderReviews

    @Before fun setUp() {
        server.start()
        val retrofit = backendRetrofit(server.url("/").toString(), OkHttpClient())
        writes = RemoteProviderSpaceWrites(retrofit.create(), retrofit.create())
        applications = RemoteProviderApplications(retrofit.create())
        reviews = RemoteProviderReviews(retrofit.create())
    }

    @After fun tearDown() = server.close()

    private fun json(code: Int, body: String) = MockResponse.Builder().code(code).body(body).build()
    private fun taken(): RecordedRequest = server.takeRequest()
    private fun RecordedRequest.bodyText() = body!!.utf8()

    private val spaceJson = """{"success":true,"data":{"id":9007199254740993,"status":"PENDING_REVIEW","latitude":0.0,"longitude":-180.0,"areaSqm":33.06,
        "dailyPrice":0,"facilities":[],"activityTypes":["POPUP_STORE"],"availableDates":[],"photos":[],"proofs":[]}}"""
    private val writeBody = SpaceWriteRequest(
        title = "제목", description = "소개", address = "주소", latitude = 0.0, longitude = -180.0, areaSqm = "33.06",
        buildingUse = "SALES", dailyPrice = 0, facilities = emptyList(), activityTypes = listOf("POPUP_STORE"),
        equipment = emptyList(), priceNegotiable = true,
    )

    @Test fun registerPostsTheSpaceRequestAndReturnsCreated() = runBlocking {
        server.enqueue(json(201, spaceJson))
        val result = writes.register(auth, writeBody.copy(rules = "수칙", availableDates = listOf("2026-11-06"))) as ApiResult.Success
        assertEquals(201, result.status)
        assertEquals(9007199254740993L, result.data!!.id)
        val request = taken()
        assertEquals("POST", request.method); assertEquals("/api/v1/provider/spaces", request.target)
        assertEquals(auth, request.headers["Authorization"])
        assertTrue(request.headers["Content-Type"]!!.startsWith("application/json"))
        val sent = Json.parseToJsonElement(request.bodyText()).jsonObject
        assertEquals("33.06", sent.getValue("areaSqm").toString()) // a JSON number, not a string
        assertEquals("0.0", sent.getValue("latitude").toString()) // zero is a value, not a missing one
        assertEquals("-180.0", sent.getValue("longitude").toString())
        assertEquals("SALES", sent.getValue("buildingUse").jsonPrimitive.content)
        assertEquals("2026-11-06", sent.getValue("availableDates").jsonArray.single().jsonPrimitive.content)
        assertTrue(sent.containsKey("facilities")) // an empty list is sent: PUT must be able to clear it
    }

    /** Backend #48 on the wire: capacity only when set, equipment in order with numeric quantities, negotiation always. */
    @Test fun capacityEquipmentAndNegotiationGoOutAsTheServerNamesThem() = runBlocking {
        server.enqueue(json(201, spaceJson)); server.enqueue(json(200, spaceJson))
        writes.register(auth, writeBody.copy(maxCapacity = 500, priceNegotiable = false,
            equipment = listOf(EquipmentItem("접이식 테이블", 4), EquipmentItem("의자", 999))))
        val sent = Json.parseToJsonElement(taken().bodyText()).jsonObject
        assertEquals("500", sent.getValue("maxCapacity").toString())
        assertEquals("false", sent.getValue("priceNegotiable").toString())
        assertEquals("""[{"name":"접이식 테이블","quantity":4},{"name":"의자","quantity":999}]""", sent.getValue("equipment").toString())
        writes.update(auth, 7, writeBody)
        val cleared = Json.parseToJsonElement(taken().bodyText()).jsonObject
        assertFalse(cleared.containsKey("maxCapacity")) // null = no limit, left out
        assertEquals("[]", cleared.getValue("equipment").toString()) // PUT replaces: an empty list clears it
        assertEquals("true", cleared.getValue("priceNegotiable").toString())
    }

    @Test fun providerSpaceReadsCapacityEquipmentAndNegotiationOrTheServerDefaults() = runBlocking {
        val withFields = spaceJson.replace("\"dailyPrice\":0,", "\"dailyPrice\":0,\"maxCapacity\":10,\"priceNegotiable\":false," +
            "\"equipment\":[{\"name\":\"의자\",\"quantity\":4}],")
        server.enqueue(json(200, withFields)); server.enqueue(json(200, spaceJson))
        val read = (writes.update(auth, 7, writeBody) as ApiResult.Success).data!!
        assertEquals(10, read.maxCapacity); assertFalse(read.priceNegotiable); assertEquals(listOf(EquipmentItem("의자", 4)), read.equipment)
        assertFalse(read.equipment.toString().contains("의자")) // names are user text
        val older = (writes.update(auth, 7, writeBody) as ApiResult.Success).data!!
        assertNull(older.maxCapacity); assertTrue(older.priceNegotiable); assertTrue(older.equipment.isEmpty())
    }

    @Test fun updateLeavesOutUnsetOptionalsSoTheCalendarIsKept() = runBlocking {
        server.enqueue(json(200, spaceJson))
        assertTrue(writes.update(auth, 7, writeBody) is ApiResult.Success)
        val request = taken()
        assertEquals("PUT", request.method); assertEquals("/api/v1/provider/spaces/7", request.target)
        val sent = Json.parseToJsonElement(request.bodyText()).jsonObject
        for (absent in listOf("availableDates", "rules", "buildingName", "unitNumber", "commercialTheme", "region")) assertFalse(absent, sent.containsKey(absent))
    }

    @Test fun availableDatesReplaceTheWholeCalendarAndEmptyIsAllowed() = runBlocking {
        server.enqueue(json(200, spaceJson))
        writes.changeAvailableDates(auth, 7, emptyList())
        val request = taken()
        assertEquals("PUT", request.method); assertEquals("/api/v1/provider/spaces/7/available-dates", request.target)
        assertEquals("""{"dates":[]}""", request.bodyText())
    }

    @Test fun lifecycleCommandsHaveTheirOwnPathsAndNoBodyFields() = runBlocking {
        val commands = listOf<Pair<String, suspend () -> Any>>(
            "pause" to { writes.pause(auth, 7) }, "resume" to { writes.resume(auth, 7) }, "resubmit" to { writes.resubmit(auth, 7) },
        )
        for ((name, send) in commands) {
            server.enqueue(json(200, spaceJson))
            assertTrue(name, send() is ApiResult.Success<*>)
            val request = taken()
            assertEquals("POST", request.method); assertEquals("/api/v1/provider/spaces/7/$name", request.target)
            assertEquals(auth, request.headers["Authorization"])
        }
    }

    @Test fun reorderSendsEveryIdInOrderAndGetsTheList() = runBlocking {
        server.enqueue(json(200, """{"success":true,"data":[{"id":5000000000,"url":"https://files.invalid/p","sortOrder":0}]}"""))
        val list = (writes.reorderPhotos(auth, 7, listOf(5_000_000_000, 1)) as ApiResult.Success).data!!
        assertEquals(5_000_000_000L, list.single().id)
        val request = taken()
        assertEquals("PUT", request.method); assertEquals("/api/v1/provider/spaces/7/photos/order", request.target)
        assertEquals("""{"photoIds":[5000000000,1]}""", request.bodyText())
    }

    @Test fun deletesAcceptAnEnvelopeWithoutData() = runBlocking {
        server.enqueue(json(200, """{"success":true}"""))
        assertTrue(writes.deletePhoto(auth, 7, 8) is ApiResult.Success)
        var request = taken()
        assertEquals("DELETE", request.method); assertEquals("/api/v1/provider/spaces/7/photos/8", request.target)
        server.enqueue(json(200, """{"success":true,"data":null}"""))
        assertNull((writes.deleteProof(auth, 7, 9) as ApiResult.Success).data)
        request = taken()
        assertEquals("DELETE", request.method); assertEquals("/api/v1/provider/spaces/7/proofs/9", request.target)
    }

    private fun upload(name: String, mime: String, bytes: ByteArray, onOpen: () -> Unit = {}) =
        ProviderUpload(name, mime, bytes.size.toLong()) { onOpen(); ByteArrayInputStream(bytes) }

    @Test fun photosGoAsRepeatedFilesPartsWithTheirTypeAndBytes() = runBlocking {
        server.enqueue(json(201, """{"success":true,"data":[{"id":1,"url":"https://files.invalid/1","sortOrder":0},{"id":2,"url":"https://files.invalid/2","sortOrder":1}]}"""))
        val list = (writes.addPhotos(auth, 7, listOf(upload("a.jpg", "image/jpeg", "AAA".toByteArray()), upload("b.png", "image/png", "BBBB".toByteArray()))) as ApiResult.Success).data!!
        assertEquals(listOf(1L, 2L), list.map { it.id })
        val request = taken()
        assertEquals("POST", request.method); assertEquals("/api/v1/provider/spaces/7/photos", request.target)
        assertEquals(auth, request.headers["Authorization"])
        assertTrue(request.headers["Content-Type"]!!.startsWith("multipart/form-data; boundary="))
        val text = request.bodyText()
        assertTrue(text, text.contains("""name="files"; filename="a.jpg""""))
        assertTrue(text, text.contains("""name="files"; filename="b.png""""))
        assertTrue(text, text.contains("Content-Type: image/jpeg")); assertTrue(text, text.contains("Content-Type: image/png"))
        assertTrue(text, text.contains("AAA")); assertTrue(text, text.contains("BBBB"))
    }

    @Test fun proofTypeTravelsInTheQueryAndTheFileInPartFile() = runBlocking {
        server.enqueue(json(201, """{"success":true,"data":{"id":3,"proofType":"LEASE_CONTRACT","originalName":"계약서.pdf","contentType":"application/pdf","fileSize":3,"url":"https://files.invalid/private?sig=SECRET","createdAt":"2026-11-05T10:00:00"}}"""))
        val proof = (writes.addProof(auth, 7, "LEASE_CONTRACT", upload("p.pdf", "application/pdf", "PDF".toByteArray())) as ApiResult.Success).data!!
        assertEquals(3L, proof.id); assertFalse(proof.toString().contains("SECRET"))
        val request = taken()
        assertEquals("/api/v1/provider/spaces/7/proofs?proofType=LEASE_CONTRACT", request.target)
        val text = request.bodyText()
        assertTrue(text, text.contains("""name="file"; filename="p.pdf""""))
        assertFalse(text, text.contains("""name="proofType""""))
    }

    /** A revoked grant throws SecurityException on OkHttp's thread; unconverted, it would take the process down. */
    @Test fun aFileThatCannotBeOpenedIsAFailureNotACrash() = runBlocking {
        val denied = ProviderUpload("a.jpg", "image/jpeg", 3) { throw SecurityException("grant revoked") }
        val result = writes.addPhotos(auth, 7, listOf(denied)) as ApiResult.Failure
        assertEquals(ApiResult.Kind.NETWORK, result.kind)
    }

    @Test fun theUploadStreamIsClosedAfterSending() = runBlocking {
        var closed = false
        val bytes = "AAA".toByteArray()
        server.enqueue(json(201, """{"success":true,"data":[]}"""))
        val file = ProviderUpload("a.jpg", "image/jpeg", 3) {
            object : InputStream() {
                val inner = ByteArrayInputStream(bytes)
                override fun read() = inner.read()
                override fun close() { closed = true }
            }
        }
        assertTrue(writes.addPhotos(auth, 7, listOf(file)) is ApiResult.Success)
        assertTrue(closed)
    }

    @Test fun uploadBodyIsOneShotSoItCanNeverBeSentTwice() {
        assertTrue(StreamingFileBody(upload("a", "image/png", ByteArray(1))).isOneShot())
        assertEquals(1L, StreamingFileBody(upload("a", "image/png", ByteArray(1))).contentLength())
    }

    /**
     * The server has the whole POST and the connection dies before any answer, so it may have been applied: the same POST
     * must not go out again on its own. OkHttp only replays on a connection that already carried traffic, hence the warm-up.
     * The server records a request before its response-start effect closes the socket, so the count cannot lag the failure.
     */
    @Test fun writeClientDoesNotReplayAfterALostConnection() = runBlocking {
        val writes = RemoteProviderSpaceWrites(
            backendRetrofit(server.url("/").toString(), providerWriteHttp).create(),
            backendRetrofit(server.url("/").toString(), providerUploadHttp).create(),
        )
        server.enqueue(json(200, spaceJson))
        assertTrue(writes.pause(auth, 7) is ApiResult.Success)
        server.enqueue(MockResponse.Builder().onResponseStart(SocketEffect.CloseSocket()).build())
        server.enqueue(json(201, spaceJson))
        val result = writes.register(auth, writeBody)
        assertEquals("warm-up plus exactly one POST", 2, server.requestCount)
        assertEquals(ApiResult.Kind.NETWORK, (result as ApiResult.Failure).kind)
        val warmUp = taken()
        val lost = taken()
        assertEquals("the POST must ride the connection a replay would need", warmUp.connectionIndex, lost.connectionIndex)
        assertEquals("POST", lost.method); assertEquals("/api/v1/provider/spaces", lost.target)
        assertNull(lost.failure)
        assertEquals(Json.encodeToString(SpaceWriteRequest.serializer(), writeBody), lost.bodyText())
        assertEquals("the queued success must still be unused", 201, (writes.pause(auth, 7) as ApiResult.Success).status)
    }

    @Test fun uploadClientAllowsALongCallButStaysFinite() {
        assertEquals(TimeUnit.MINUTES.toMillis(5).toInt(), providerUploadHttp.callTimeoutMillis)
        assertFalse(providerUploadHttp.retryOnConnectionFailure)
        assertFalse(providerWriteHttp.retryOnConnectionFailure)
        assertFalse(providerWriteHttp.followRedirects)
        assertFalse(providerWriteHttp.followSslRedirects)
        assertFalse(providerUploadHttp.followRedirects)
        assertFalse(providerUploadHttp.followSslRedirects)
    }

    @Test fun productionProviderRemoteDoesNotFollow307RedirectOnRegistration() = runBlocking {
        val remote = providerRemote(server.url("/").toString())
        server.enqueue(MockResponse.Builder().code(307).addHeader("Location", "/redirected").build())
        server.enqueue(json(201, spaceJson))
        val result = remote.writes.register(auth, writeBody)
        assertTrue(result is ApiResult.Failure)
        assertEquals(307, (result as ApiResult.Failure).status)
        assertEquals(1, server.requestCount)
    }

    @Test fun productionProviderRemoteDoesNotFollow308RedirectOnApplicationDecision() = runBlocking {
        val remote = providerRemote(server.url("/").toString())
        server.enqueue(MockResponse.Builder().code(308).addHeader("Location", "/redirected").build())
        server.enqueue(json(200, """{"success":true,"data":{"applicationId":42,"status":"APPROVED"}}"""))
        val result = remote.applications.approve(auth, 42)
        assertTrue(result is ApiResult.Failure)
        assertEquals(308, (result as ApiResult.Failure).status)
        assertEquals(1, server.requestCount)
    }

    @Test fun productionProviderRemoteDoesNotRetryOn503WithRetryAfterZero() = runBlocking {
        val remote = providerRemote(server.url("/").toString())
        server.enqueue(MockResponse.Builder().code(503).addHeader("Retry-After", "0")
            .body("""{"success":false,"error":{"code":"SERVICE_UNAVAILABLE","message":"잠시 후 다시 시도해 주세요"}}""").build())
        server.enqueue(json(201, spaceJson))
        val result = remote.writes.register(auth, writeBody)
        assertTrue(result is ApiResult.Failure)
        val failure = result as ApiResult.Failure
        assertEquals(503, failure.status)
        assertEquals("SERVICE_UNAVAILABLE", failure.error?.code)
        assertEquals(1, server.requestCount)
    }

    @Test fun serverRefusalsKeepCodeMessageAndFieldErrors() = runBlocking {
        server.enqueue(json(400, """{"success":false,"error":{"code":"INVALID_INPUT","message":"m","fieldErrors":[{"field":"title","reason":"공백일 수 없습니다"}]}}"""))
        val invalid = writes.register(auth, writeBody) as ApiResult.Failure
        assertEquals(400, invalid.status); assertEquals("INVALID_INPUT", invalid.error?.code); assertEquals("title", invalid.error?.fieldErrors?.single()?.field)
        for ((status, code) in listOf(401 to "EXPIRED_TOKEN", 403 to "NOT_SPACE_OWNER", 404 to "SPACE_NOT_FOUND", 409 to "INVALID_SPACE_STATUS", 413 to "FILE_TOO_LARGE", 503 to "STORAGE_UNAVAILABLE")) {
            server.enqueue(json(status, """{"success":false,"error":{"code":"$code","message":"m"}}"""))
            val failure = writes.pause(auth, 7) as ApiResult.Failure
            assertEquals(status, failure.status); assertEquals(code, failure.error?.code)
        }
        server.enqueue(json(502, "<html>bad gateway</html>"))
        assertEquals(ApiResult.Kind.HTTP, (writes.resume(auth, 7) as ApiResult.Failure).kind)
    }

    @Test fun applicationListCarriesOptionalFiltersOnlyWhenSet() = runBlocking {
        val page = """{"success":true,"data":{"content":[{"id":1,"status":"FUTURE","spaceId":2,"startDate":"2026-11-06","endDate":"2026-11-07","totalPrice":100,"thumbnailUrl":null,"createdAt":"2026-11-05T10:00:00"}],"page":1,"size":50,"totalElements":51,"totalPages":2,"hasNext":false}}"""
        server.enqueue(json(200, page))
        val data = (applications.list(auth, PageQuery(1, 50), "PENDING", 2) as ApiResult.Success).data!!
        assertEquals("FUTURE", data.content.single().status); assertFalse(data.hasNext)
        assertEquals("/api/v1/provider/applications?status=PENDING&spaceId=2&page=1&size=50", taken().target)
        server.enqueue(json(200, page))
        applications.list(auth)
        assertEquals("/api/v1/provider/applications?page=0&size=20", taken().target)
    }

    @Test fun applicationDetailKeepsNegotiationFieldsAndRedactsPersonalText() = runBlocking {
        server.enqueue(json(200, """{"success":true,"data":{"id":1,"status":"PENDING","statusReason":null,"space":{"id":2,"title":"공간","region":"BAEGOT","address":"비공개주소"},
            "applicant":{"id":9,"name":"이이용"},"activityType":"POPUP_STORE","activityTitle":"활동","plan":"비밀 계획","headcount":3,"startDate":"2026-11-06","endDate":"2026-11-07","days":2,
            "listDailyPrice":50000,"listTotalPrice":100000,"totalPrice":90000,"negotiationStatus":"AGREED","pendingOfferAmount":null,
            "offers":[{"id":4,"proposerSide":"APPLICANT","proposerName":"이이용","amount":90000,"message":"한마디","acceptedAt":"2026-11-05T10:00:00","createdAt":"2026-11-05T09:00:00"}],
            "createdAt":"2026-11-05T09:00:00","decidedAt":null}}"""))
        val detail = (applications.detail(auth, 1) as ApiResult.Success).data!!
        assertEquals(100000, detail.listTotalPrice); assertEquals(90000, detail.offers.single().amount); assertEquals(2, detail.days); assertEquals("BAEGOT", detail.space?.region)
        val printed = "$detail ${detail.space} ${detail.applicant} ${detail.offers}"
        for (secret in listOf("이이용", "비밀 계획", "한마디", "비공개주소")) assertFalse(secret, printed.contains(secret))
    }

    @Test fun reviewReplyPostsContentAndRedacts() = runBlocking {
        server.enqueue(json(200, """{"success":true,"data":{"id":5,"spaceId":2,"reviewerName":"이이용","rating":5,"content":"좋아요","reply":"감사합니다","repliedAt":"2026-11-05T10:00:00"}}"""))
        val reply = (reviews.reply(auth, 5, "감사합니다") as ApiResult.Success).data!!
        assertEquals("감사합니다", reply.reply)
        for (secret in listOf("이이용", "좋아요", "감사합니다")) assertFalse(secret, reply.toString().contains(secret))
        val request = taken()
        assertEquals("POST", request.method); assertEquals("/api/v1/reviews/5/reply", request.target)
        assertEquals("""{"content":"감사합니다"}""", request.bodyText())
        assertEquals(auth, request.headers["Authorization"])
    }

    @Test fun conversationLinksAreOptionalAndKeepLongPrecision() = runBlocking {
        val row = """{"id":1,"status":"PENDING","spaceId":2,"startDate":"2026-11-06","endDate":"2026-11-07","totalPrice":0}"""
        for (link in listOf("", ",\"conversationId\":null", ",\"conversationId\":9007199254740993")) {
            val data = row.dropLast(1) + link + "}"
            server.enqueue(json(200, """{"success":true,"data":{"content":[$data],"page":0,"size":20,"totalElements":1,"totalPages":1,"hasNext":false}}"""))
            val summary = (applications.list(auth) as ApiResult.Success).data!!.content.single()
            server.enqueue(json(200, """{"success":true,"data":$data}"""))
            val detail = (applications.detail(auth, 1) as ApiResult.Success).data!!
            val expected = if (link.contains("9007199254740993")) 9007199254740993L else null
            assertEquals(expected, summary.conversationId); assertEquals(expected, detail.conversationId)
            taken(); taken()
        }
    }

    /** A user-requested future mapping tested locally, not evidence that the endpoint is deployed. */
    @Test fun receivedReviewsCarryAuthAndPageQueryAndDoNotHideAnUnavailableEndpoint() = runBlocking {
        server.enqueue(json(200, """{"success":true,"data":{"content":[{"id":7,"rating":5,"content":"후기","reply":null}],"page":1,"size":20,"totalElements":21,"totalPages":2,"hasNext":false}}"""))
        val page = (reviews.list(auth, PageQuery(1, 20)) as ApiResult.Success).data!!
        assertEquals(7L, page.content.single().id); assertEquals(1, page.page); assertNull(page.content.single().reply)
        val req = taken()
        assertEquals("GET", req.method); assertEquals("/api/v1/provider/reviews?page=1&size=20", req.target)
        assertEquals(auth, req.headers["Authorization"])
        server.enqueue(json(404, """{"success":false,"error":{"code":"NOT_FOUND","message":"unavailable"}}"""))
        assertEquals(404, (reviews.list(auth) as ApiResult.Failure).status)
        taken()
        Unit
    }

    @Test fun aChangedFileSizeStopsTheStreamAndClosesIt() {
        for (actual in listOf(2, 4)) {
            var closed = false
            val body = StreamingFileBody(ProviderUpload("a.jpg", "image/jpeg", 3) {
                object : ByteArrayInputStream(ByteArray(actual)) {
                    override fun close() { closed = true; super.close() }
                }
            })
            org.junit.Assert.assertThrows(java.io.IOException::class.java) { body.writeTo(okio.Buffer()) }
            assertTrue(closed)
        }
    }

    @Test fun writeRequestToStringIsRedacted() {
        assertEquals("SpaceWriteRequest(redacted)", writeBody.toString())
        assertFalse(upload("계약서.pdf", "application/pdf", ByteArray(1)).toString().contains("계약서"))
    }

    @Test fun buildingUseEtcIsOmittedWhenNullAndSentAndDecodedWhenPresent() = runBlocking {
        val withEtc = spaceJson.replace("\"dailyPrice\":0,", "\"buildingUse\":\"ETC\",\"buildingUseEtc\":\"복합 문화 공간\",\"dailyPrice\":0,")
        server.enqueue(json(201, withEtc))
        val created = (writes.register(auth, writeBody.copy(buildingUse = "ETC", buildingUseEtc = "복합 문화 공간")) as ApiResult.Success).data!!
        assertEquals("복합 문화 공간", created.buildingUseEtc)
        val sentWith = Json.parseToJsonElement(taken().bodyText()).jsonObject
        assertEquals("ETC", sentWith.getValue("buildingUse").jsonPrimitive.content)
        assertEquals("복합 문화 공간", sentWith.getValue("buildingUseEtc").jsonPrimitive.content)

        server.enqueue(json(200, spaceJson))
        val updated = (writes.update(auth, 7, writeBody) as ApiResult.Success).data!!
        assertNull(updated.buildingUseEtc)
        val sentWithout = Json.parseToJsonElement(taken().bodyText()).jsonObject
        assertFalse(sentWithout.containsKey("buildingUseEtc"))
    }
}

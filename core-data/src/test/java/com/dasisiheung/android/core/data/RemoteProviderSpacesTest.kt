package com.dasisiheung.android.core.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import kotlinx.coroutines.withTimeout
import okhttp3.Call
import okhttp3.EventListener
import okhttp3.OkHttpClient
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Local fixtures only (backend main 57ebad8): no production host is contacted. */
class RemoteProviderSpacesTest {
    private val auth = "Bearer fixture-token"

    private fun MockWebServer.client(http: OkHttpClient = OkHttpClient()) =
        RemoteProviderSpaces(backendRetrofit(url("/").toString(), http).create(RemoteProviderSpacesApi::class.java))

    private fun json(body: String) = MockResponse.Builder().code(200).body(body).build()

    private inline fun withServer(block: (MockWebServer) -> Unit) {
        val server = MockWebServer()
        try { server.start(); block(server) } finally { server.close() }
    }

    @Test fun listSendsGetPathQueryAndExplicitAuthorization() = runTest {
        withServer { server ->
            val repo = server.client()
            server.enqueue(json("""{"success":true,"data":{"content":[],"page":2,"size":50,"totalElements":0,"totalPages":0,"hasNext":false}}"""))
            val result = kotlinx.coroutines.runBlocking { repo.list(auth, "PENDING_REVIEW", PageQuery(page = 2, size = 50)) }
            assertTrue(result is ApiResult.Success)
            val request = server.takeRequest()
            assertEquals("GET", request.method)
            assertEquals("/api/v1/provider/spaces?status=PENDING_REVIEW&page=2&size=50", request.target)
            assertEquals(auth, request.headers["Authorization"])

            server.enqueue(json("""{"success":true,"data":{"content":[],"page":0,"size":20,"totalElements":0,"totalPages":0,"hasNext":false}}"""))
            kotlinx.coroutines.runBlocking { repo.list(auth) }
            assertEquals("/api/v1/provider/spaces?page=0&size=20", server.takeRequest().target) // status omitted when null
        }
    }

    @Test fun summaryKeepsNullsUnknownCodesLongsAndRawTimes() = runTest {
        withServer { server ->
            server.enqueue(json("""{"success":true,"data":{"content":[
                {"id":9007199254740993,"title":"공간","region":"FUTURE_REGION","status":"FUTURE_STATUS","reviewComment":null,"thumbnailUrl":null,
                 "dailyPrice":50000,"photoCount":0,"proofCount":1,"availableDateCount":14,"updatedAt":"2026-10-22T00:30:00.123456","brandNewField":true}
              ],"page":0,"size":20,"totalElements":3000000000,"totalPages":1,"hasNext":false}}"""))
            val page = (kotlinx.coroutines.runBlocking { server.client().list(auth) } as ApiResult.Success).data!!
            val item = page.content.single()
            assertEquals(9007199254740993L, item.id) // beyond 2^53 and Int
            assertEquals("FUTURE_STATUS", item.status); assertEquals("FUTURE_REGION", item.region)
            assertNull(item.reviewComment); assertNull(item.thumbnailUrl)
            assertEquals("2026-10-22T00:30:00.123456", item.updatedAt) // no offset invented, no conversion
            assertEquals(3_000_000_000L, page.totalElements)
        }
    }

    private val detailJson = """{"success":true,"data":{
        "id":9007199254740993,"status":"REVISION_REQUESTED","reviewComment":null,"reviewedAt":null,"region":null,
        "title":"t","description":null,"rules":null,"address":"도로명 1","buildingName":null,"unitNumber":null,
        "latitude":37.3517,"longitude":126.7428,"areaSqm":33.060,"buildingUse":"FUTURE_USE","commercialTheme":null,
        "dailyPrice":50000,"facilities":["WIFI","FUTURE_FACILITY"],"activityTypes":["FUTURE_ACTIVITY"],
        "availableDates":["2026-11-01","2026-11-02"],
        "photos":[{"id":5000000000,"url":"https://files.invalid/p/1","sortOrder":0}],
        "proofs":[{"id":6000000000,"proofType":"FUTURE_PROOF","originalName":"계약서.pdf","contentType":"application/pdf","fileSize":3000000000,"url":"https://files.invalid/private/1?sig=SECRET","createdAt":"2026-10-22T00:30:00"}],
        "createdAt":"2026-10-21T10:00:00","updatedAt":"2026-10-22T00:30:00.5"}}"""

    @Test fun detailKeepsNullableFieldsDecimalLongsAndUnknownEnums() = runTest {
        withServer { server ->
            val repo = server.client()
            server.enqueue(json(detailJson))
            val detail = (kotlinx.coroutines.runBlocking { repo.detail(auth, 9007199254740993L) } as ApiResult.Success).data!!
            val request = server.takeRequest()
            assertEquals("GET", request.method); assertEquals("/api/v1/provider/spaces/9007199254740993", request.target)
            assertEquals(auth, request.headers["Authorization"])
            assertEquals(9007199254740993L, detail.id); assertEquals("REVISION_REQUESTED", detail.status)
            assertNull(detail.reviewComment); assertNull(detail.reviewedAt); assertNull(detail.region); assertNull(detail.description)
            assertNull(detail.buildingName); assertNull(detail.commercialTheme)
            assertEquals("33.060", detail.areaSqm) // trailing zero survives: no Double round trip
            assertEquals("FUTURE_USE", detail.buildingUse)
            assertNull(detail.buildingUseEtc)
            assertEquals(listOf("WIFI", "FUTURE_FACILITY"), detail.facilities); assertEquals(listOf("FUTURE_ACTIVITY"), detail.activityTypes)
            assertEquals(listOf("2026-11-01", "2026-11-02"), detail.availableDates)
            assertEquals(5_000_000_000L, detail.photos.single().id)
            val proof = detail.proofs.single()
            assertEquals(6_000_000_000L, proof.id); assertEquals(3_000_000_000L, proof.fileSize); assertEquals("FUTURE_PROOF", proof.proofType)
            assertEquals("2026-10-22T00:30:00", proof.createdAt); assertEquals("2026-10-22T00:30:00.5", detail.updatedAt)
        }
    }

    @Test fun areaKeepsDigitsDoubleCannotHold() = runTest {
        withServer { server ->
            val body = detailJson.replace("33.060", "0.1000000000000000055511151231257827")
            server.enqueue(json(body))
            val detail = (kotlinx.coroutines.runBlocking { server.client().detail(auth, 1) } as ApiResult.Success).data!!
            assertEquals("0.1000000000000000055511151231257827", detail.areaSqm)
        }
    }

    @Test fun proofsEndpointReturnsAListAndEmptyIsSuccess() = runTest {
        withServer { server ->
            val repo = server.client()
            server.enqueue(json("""{"success":true,"data":[{"id":1,"proofType":"LEASE_CONTRACT","originalName":"a.pdf","contentType":"application/pdf","fileSize":204800,"url":"https://files.invalid/x","createdAt":"2026-10-22T00:30:00"}]}"""))
            val list = (kotlinx.coroutines.runBlocking { repo.proofs(auth, 7) } as ApiResult.Success).data!!
            val request = server.takeRequest()
            assertEquals("GET", request.method); assertEquals("/api/v1/provider/spaces/7/proofs", request.target)
            assertEquals(auth, request.headers["Authorization"])
            assertEquals(1, list.size)
            server.enqueue(json("""{"success":true,"data":[]}"""))
            assertEquals(emptyList<SpaceProofResponse>(), (kotlinx.coroutines.runBlocking { repo.proofs(auth, 7) } as ApiResult.Success).data)
        }
    }

    @Test fun toStringNeverShowsProofUrlNamesAddressOrCoordinates() = runTest {
        withServer { server ->
            server.enqueue(json(detailJson))
            val detail = (kotlinx.coroutines.runBlocking { server.client().detail(auth, 1) } as ApiResult.Success).data!!
            val printed = detail.toString() + detail.proofs.single().toString() + detail.photos.toString()
            for (secret in listOf("SECRET", "files.invalid/private", "계약서", "도로명", "37.3517", "126.7428", "fixture-token")) {
                assertFalse(secret, printed.contains(secret))
            }
        }
    }

    @Test fun httpErrorsKeepStatusAndUnknownCodesWithoutBodyLeak() = runTest {
        withServer { server ->
            val repo = server.client()
            server.enqueue(MockResponse.Builder().code(403).body("""{"success":false,"error":{"code":"FUTURE_CODE","message":"m"}}""").build())
            val forbidden = kotlinx.coroutines.runBlocking { repo.proofs(auth, 1) } as ApiResult.Failure
            assertEquals(403, forbidden.status); assertEquals("FUTURE_CODE", forbidden.error?.code); assertEquals(ApiResult.Kind.SERVER, forbidden.kind)
            server.enqueue(MockResponse.Builder().code(404).body("<html>").build())
            val missing = kotlinx.coroutines.runBlocking { repo.detail(auth, 1) } as ApiResult.Failure
            assertEquals(ApiResult.Kind.HTTP, missing.kind); assertEquals(404, missing.status)
        }
    }

    @Test fun malformedSuccessBodiesAreProtocolFailures() = runTest {
        withServer { server ->
            val repo = server.client()
            server.enqueue(json(detailJson.replace("\"areaSqm\":33.060", "\"areaSqm\":\"33.060\""))) // string, not a JSON number
            assertEquals(ApiResult.Kind.PROTOCOL, (kotlinx.coroutines.runBlocking { repo.detail(auth, 1) } as ApiResult.Failure).kind)
            server.enqueue(json("""{"success":true,"data":{"content":[{"id":1}],"page":0,"size":20,"totalElements":1,"totalPages":1,"hasNext":false}}"""))
            assertEquals(ApiResult.Kind.PROTOCOL, (kotlinx.coroutines.runBlocking { repo.list(auth) } as ApiResult.Failure).kind)
        }
    }

    /** Argon AF-1: only a real JSON number is accepted; booleans and other primitives are protocol failures. */
    @Test fun nonNumericAreaPrimitivesAreProtocolFailures() = runTest {
        withServer { server ->
            val repo = server.client()
            for (bad in listOf("true", "false", "\"\"", "01", "1.", ".5", "+1", "NaN")) {
                server.enqueue(json(detailJson.replace("\"areaSqm\":33.060", "\"areaSqm\":$bad")))
                val result = kotlinx.coroutines.runBlocking { repo.detail(auth, 1) }
                assertEquals(bad, ApiResult.Kind.PROTOCOL, (result as ApiResult.Failure).kind)
            }
            for (good in listOf("0", "-12.50", "33.060", "1e3", "2.5E-2")) {
                server.enqueue(json(detailJson.replace("\"areaSqm\":33.060", "\"areaSqm\":$good")))
                assertEquals(good, (kotlinx.coroutines.runBlocking { repo.detail(auth, 1) } as ApiResult.Success).data!!.areaSqm)
            }
        }
    }

    /** Argon AF-1: encoding never writes non-numeric text unquoted into JSON. */
    @Test fun encodingRejectsNonNumericAreaAndKeepsValidTextVerbatim() {
        val base = kotlinx.serialization.json.Json.decodeFromString(ProviderSpaceResponse.serializer(), detailJson.substringAfter("\"data\":").dropLast(1))
        val ok = kotlinx.serialization.json.Json.encodeToString(ProviderSpaceResponse.serializer(), base)
        assertTrue(ok.contains("\"areaSqm\":33.060"))
        val injected = base.copy(areaSqm = "0,\"status\":\"PUBLISHED\"")
        assertThrows(kotlinx.serialization.SerializationException::class.java) {
            kotlinx.serialization.json.Json.encodeToString(ProviderSpaceResponse.serializer(), injected)
        }
    }

    @Test fun unreachableServerIsNetworkFailure() = runTest {
        val server = MockWebServer(); server.start()
        val repo = server.client(); server.close()
        assertEquals(ApiResult.Kind.NETWORK, (kotlinx.coroutines.runBlocking { repo.proofs(auth, 1) } as ApiResult.Failure).kind)
    }

    @Test fun cancellationPropagatesAndInFlightCallIsCancelled() = runTest {
        try { RemoteProviderSpaces(object : RemoteProviderSpacesApi {
            override suspend fun spaces(authorization: String, status: String?, page: Int, size: Int) = throw CancellationException()
            override suspend fun space(authorization: String, spaceId: Long) = throw CancellationException()
            override suspend fun proofs(authorization: String, spaceId: Long) = throw CancellationException()
        }).proofs(auth, 1); fail() } catch (_: CancellationException) { }

        withServer { server ->
            server.enqueue(MockResponse.Builder().code(200).headersDelay(30, TimeUnit.SECONDS).body("""{"success":true,"data":[]}""").build())
            // Codex CR-1: observe the OkHttp call itself, not only the coroutine. canceled() fires when Call.cancel() runs.
            val httpCanceled = CountDownLatch(1)
            val http = OkHttpClient.Builder().eventListener(object : EventListener() {
                override fun canceled(call: Call) { httpCanceled.countDown() }
            }).build()
            val repo = server.client(http)
            var finished = false
            val job = kotlinx.coroutines.CoroutineScope(Dispatchers.Default).launch { repo.proofs(auth, 1); finished = true }
            server.takeRequest() // the request reached the server and is now waiting
            job.cancel()
            assertTrue("HTTP call was not cancelled promptly", httpCanceled.await(5, TimeUnit.SECONDS)) // far below the 30 s server delay
            kotlinx.coroutines.runBlocking { withTimeout(5_000) { job.join() } }
            assertTrue(job.isCancelled); assertFalse(finished)
        }
    }
}

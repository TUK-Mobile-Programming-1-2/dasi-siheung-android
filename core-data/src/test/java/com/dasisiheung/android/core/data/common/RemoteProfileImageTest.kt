package com.dasisiheung.android.core.data.common

import com.dasisiheung.android.core.data.ApiResult
import com.dasisiheung.android.core.data.PROFILE_IMAGE_MAX_BYTES
import com.dasisiheung.android.core.data.ServerSession
import com.dasisiheung.android.core.data.SessionStore
import com.dasisiheung.android.core.data.SessionTokens
import com.dasisiheung.android.core.data.backendRetrofit
import com.dasisiheung.android.core.data.remote.ACTIVITY_PHOTO_TYPES
import com.dasisiheung.android.core.data.remote.StreamBody
import com.dasisiheung.android.core.data.remote.UploadRejectedException
import com.dasisiheung.android.core.data.remote.checkUpload
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.create
import java.io.ByteArrayInputStream
import java.util.concurrent.TimeUnit

/** POST·DELETE /api/v1/members/me/profile-image (backend PR 51) through the real [ServerSession] against a local MockWebServer: not the live server. */
class RemoteProfileImageTest {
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
    /** [photo] null sends `"profileImageUrl":null`; [omit] leaves the field out, as the server's NON_NULL Jackson does. */
    private fun profile(photo: String?, omit: Boolean = false) =
        """{"success":true,"data":{"id":7,"email":"x@example.com","name":"홍길동","phone":"01012345678",""" +
            (if (omit) "" else """"profileImageUrl":${photo?.let { "\"$it\"" } ?: "null"},""") +
            """"role":"USER","status":"ACTIVE","createdAt":"2026-10-20T21:00:00"}}"""
    private fun tokens() =
        """{"success":true,"data":{"tokenType":"Bearer","accessToken":"new-access","accessTokenExpiresIn":1800,"refreshToken":"new-refresh","refreshTokenExpiresIn":1209600,"member":{"id":7,"email":"x@example.com","name":"n","role":"USER"}}}"""

    /** Restored, with the background identity check and the repository's first load consumed: later requests are the test's own. */
    private fun repo(body: (String) -> okhttp3.RequestBody = { "jpeg-bytes".toRequestBody("image/jpeg".toMediaType()) }): RemoteAccountRepository {
        runBlocking { respond(200, profile(null)); session.restore(); session.verification?.join(); next() }
        respond(200, profile("https://cdn/old.jpg"))
        val repo = RemoteAccountRepository(session, session, retrofit.create(), retrofit.create(), body, CoroutineScope(Dispatchers.Unconfined))
        val end = System.currentTimeMillis() + 5_000
        while (repo.profile.value.photoUrl == null && System.currentTimeMillis() < end) Thread.sleep(10)
        assertEquals("https://cdn/old.jpg", repo.profile.value.photoUrl)
        assertEquals("/api/v1/members/me", next().target)
        return repo
    }

    @Test fun uploadsOneImagePartWithTheBearerAndShowsTheNewPhoto() {
        val repo = repo()
        respond(200, profile("https://cdn/new.webp"))
        runBlocking { repo.changeProfilePhoto("content://picked/1") }
        val request = next()
        assertEquals("POST", request.method); assertEquals("/api/v1/members/me/profile-image", request.target)
        assertEquals("Bearer old-access", request.headers["Authorization"])
        assertTrue(request.headers["Content-Type"]!!.startsWith("multipart/form-data"))
        val body = request.body!!.utf8()
        assertTrue(body, body.contains("""Content-Disposition: form-data; name="image"; filename="profile""""))
        assertTrue(body, body.contains("Content-Type: image/jpeg")); assertTrue(body.contains("jpeg-bytes"))
        assertTrue(body, !body.contains("content://")) // the picked URI stays on the device
        assertEquals("https://cdn/new.webp", repo.profile.value.photoUrl)
    }

    @Test fun serverLimitsFailVisiblyAndKeepTheOldPhoto() {
        val repo = repo()
        respond(413, error("FILE_TOO_LARGE"))
        val tooLarge = assertThrows(RemoteCallException::class.java) { runBlocking { repo.changeProfilePhoto("content://picked/1") } }
        assertEquals(413, tooLarge.failure.status)
        respond(400, error("UNSUPPORTED_FILE_TYPE"))
        val wrongType = assertThrows(RemoteCallException::class.java) { runBlocking { repo.changeProfilePhoto("content://picked/1") } }
        assertEquals("UNSUPPORTED_FILE_TYPE", wrongType.failure.error?.code)
        assertEquals("https://cdn/old.jpg", repo.profile.value.photoUrl)
    }

    @Test fun aRejectedFileSendsNothing() {
        val repo = repo { throw UploadRejectedException("invalid file size") }
        val before = server.requestCount
        assertThrows(UploadRejectedException::class.java) { runBlocking { repo.changeProfilePhoto("content://picked/1") } }
        assertEquals(before, server.requestCount)
    }

    /** Every reply is queued, so nothing waits for a timeout and a replay would reach the server and be counted. */
    @Test fun anExpiredTokenRenewsButTheOneShotUploadIsNotReplayed() {
        val repo = repo()
        respond(401, error("EXPIRED_TOKEN")) // the upload
        respond(401, error("EXPIRED_TOKEN")); respond(200, tokens()); respond(200, profile("https://cdn/old.jpg")) // renewal: GET me, refresh, GET me
        respond(200, profile("https://cdn/replayed.jpg")) // would answer a replayed upload
        val failure = assertThrows(RemoteCallException::class.java) { runBlocking { repo.changeProfilePhoto("content://picked/1") } }
        assertEquals(401, failure.failure.status)
        val paths = List(4) { next().let { "${it.method} ${it.target}" } }
        assertEquals(listOf("POST /api/v1/members/me/profile-image", "GET /api/v1/members/me", "POST /api/v1/auth/refresh", "GET /api/v1/members/me"), paths)
        assertEquals("new-refresh", store.value?.refreshToken)
        assertEquals(6, server.requestCount) // restore 1 + load 1 + these 4: the upload went out once
        assertEquals("https://cdn/old.jpg", repo.profile.value.photoUrl)
    }

    @Test fun aSlowReadStartedBeforeAWriteNeverUndoesIt() {
        val repo = repo()
        server.enqueue(MockResponse.Builder().code(200).body(profile("https://cdn/old.jpg")).headersDelay(300, TimeUnit.MILLISECONDS).build())
        respond(200, profile("https://cdn/new.webp"))
        runBlocking {
            val read = async(Dispatchers.IO) { repo.refresh() }
            assertEquals("/api/v1/members/me", next().target) // the read is at the server first, its reply held back
            repo.changeProfilePhoto("content://picked/1")
            read.await()
        }
        assertEquals("https://cdn/new.webp", repo.profile.value.photoUrl)
        respond(200, profile("https://cdn/later.png"))
        runBlocking { repo.refresh() } // a read started after the write still applies
        assertEquals("https://cdn/later.png", repo.profile.value.photoUrl)
    }

    @Test fun aFileOverTheLimitWhileStreamingReadsAsTheSizeLimit() {
        val repo = repo { StreamBody("image/jpeg".toMediaType(), -1, 5) { ByteArrayInputStream(ByteArray(6)) } } // size unknown up front
        val failure = assertThrows(RemoteCallException::class.java) { runBlocking { repo.changeProfilePhoto("content://picked/1") } }
        assertEquals(ApiResult.Kind.NETWORK, failure.failure.kind); assertEquals("FILE_TOO_LARGE", failure.failure.error?.code)
        assertEquals("https://cdn/old.jpg", repo.profile.value.photoUrl)
    }

    @Test fun removeSendsDeleteAndShowsTheDefaultImage() {
        val repo = repo()
        respond(200, profile(null))
        runBlocking { repo.removeProfilePhoto() }
        val request = next()
        assertEquals("DELETE", request.method); assertEquals("/api/v1/members/me/profile-image", request.target)
        assertEquals("Bearer old-access", request.headers["Authorization"])
        assertNull(repo.profile.value.photoUrl)
    }

    @Test fun anOmittedPhotoFieldMeansTheDefaultImage() {
        val repo = repo()
        respond(200, profile(null, omit = true))
        runBlocking { repo.removeProfilePhoto() }
        next()
        assertNull(repo.profile.value.photoUrl)
    }

    @Test fun deviceLimitsMatchTheServerProfilePolicy() {
        checkUpload("image/webp", PROFILE_IMAGE_MAX_BYTES, ACTIVITY_PHOTO_TYPES, PROFILE_IMAGE_MAX_BYTES)
        assertThrows(UploadRejectedException::class.java) { checkUpload("image/jpeg", PROFILE_IMAGE_MAX_BYTES + 1, ACTIVITY_PHOTO_TYPES, PROFILE_IMAGE_MAX_BYTES) }
        assertThrows(UploadRejectedException::class.java) { checkUpload("image/gif", 10, ACTIVITY_PHOTO_TYPES, PROFILE_IMAGE_MAX_BYTES) }
    }
}

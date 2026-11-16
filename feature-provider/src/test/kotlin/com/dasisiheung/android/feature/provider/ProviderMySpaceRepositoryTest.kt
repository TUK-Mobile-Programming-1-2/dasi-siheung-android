package com.dasisiheung.android.feature.provider

import com.dasisiheung.android.core.data.ServerSession
import com.dasisiheung.android.core.data.SessionStore
import com.dasisiheung.android.core.data.SessionTokens
import com.dasisiheung.android.core.data.backendRetrofit
import com.dasisiheung.android.core.data.providerRemote
import com.dasisiheung.android.core.data.remote.ImageUrls
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import retrofit2.create

/** Real DTO decoding and repository mapping over MockWebServer, never a deployed service. */
class ProviderMySpaceRepositoryTest {
    private val server = MockWebServer().apply { start() }
    private lateinit var repo: RemoteProviderRepository
    private fun enqueue(data: String) = server.enqueue(MockResponse.Builder().code(200).body("""{"success":true,"data":$data}""").build())
    @Before fun before() = runBlocking {
        val store = object : SessionStore {
            var tokens: SessionTokens? = null
            override suspend fun read() = tokens
            override suspend fun replace(tokens: SessionTokens?) { this.tokens = tokens }
        }
        val retrofit = backendRetrofit(server.url("/").toString(), OkHttpClient())
        val session = ServerSession(store, retrofit.create(), retrofit.create())
        enqueue("""{"tokenType":"Bearer","accessToken":"a1","accessTokenExpiresIn":1800,"refreshToken":"r1","refreshTokenExpiresIn":1209600,"member":{"id":7,"email":"fixture@example.com","name":"fixture","role":"PROVIDER"}}""")
        session.login("fixture@example.com", "fixture")
        server.takeRequest()
        repo = RemoteProviderRepository(session.snapshot.value, session, providerRemote(server.url("/").toString()))
    }
    @After fun after() = server.close()

    @Test fun photoMappingRejectsLocalPathsWithoutABaseAndNonNetworkSchemesOrCredentials() {
        val previous = ImageUrls.baseUrl
        try {
            ImageUrls.baseUrl = ""
            assertNull(providerPhotoUrl("/data/user/0/fixture/files/private.jpg"))
            assertNull(providerPhotoUrl("content://fixture/private.jpg"))
            assertNull(providerPhotoUrl("file:///data/user/0/fixture/files/private.jpg"))
            assertNull(providerPhotoUrl("https://user:secret@images.invalid/private.jpg"))
            assertNull(providerPhotoUrl("https://"))
            assertEquals("https://images.invalid/public.jpg", providerPhotoUrl(" https://images.invalid/public.jpg "))
            ImageUrls.baseUrl = "https://api.invalid"
            assertEquals("https://api.invalid/files/public.jpg", providerPhotoUrl("/files/public.jpg"))
            assertNull(providerPhotoUrl("content://fixture/private.jpg"))
            assertNull(providerPhotoUrl("file:///data/user/0/fixture/files/private.jpg"))
            assertEquals("http://10.0.2.2/public.jpg", providerPhotoUrl("http://10.0.2.2/public.jpg"))
        } finally {
            ImageUrls.baseUrl = previous
        }
    }

    @Test fun listThumbnailIsMappedAndBlankUrlRemainsAbsent() = runBlocking {
        enqueue("""{"content":[{"id":1,"status":"PUBLISHED","thumbnailUrl":"https://images.invalid/main.jpg","dailyPrice":50000,"photoCount":2,"proofCount":1,"availableDateCount":1},{"id":2,"status":"PENDING_REVIEW","thumbnailUrl":"  ","dailyPrice":0,"photoCount":0,"proofCount":0,"availableDateCount":0}],"page":0,"size":100,"totalElements":2,"totalPages":1,"hasNext":false}""")
        val spaces = repo.spaces()
        assertEquals("https://images.invalid/main.jpg", spaces[0].thumbnailUrl)
        assertNull(spaces[1].thumbnailUrl)
        assertFalse(spaces[0].toString().contains("images.invalid"))
        assertEquals("/api/v1/provider/spaces?page=0&size=100", server.takeRequest().target)
    }

    @Test fun detailKeepsOrderedPublicPhotosAndReviewReasonButDropsPrivateProofLink() = runBlocking {
        enqueue("""{"id":1,"status":"REVISION_REQUESTED","reviewComment":"사진 보완","title":"공간","latitude":37.35,"longitude":126.74,"dailyPrice":50000,"facilities":[],"activityTypes":[],"availableDates":[],"photos":[{"id":11,"url":"https://images.invalid/second.jpg","sortOrder":1},{"id":10,"url":"https://images.invalid/main.jpg","sortOrder":0}],"proofs":[{"id":20,"fileSize":3,"url":"https://private.invalid/?token=SECRET"}]}""")
        val detail = repo.space("1")
        assertEquals(listOf("10", "11"), detail.photos.map { it.id })
        assertEquals(listOf("https://images.invalid/main.jpg", "https://images.invalid/second.jpg"), detail.photos.map { it.url })
        assertEquals("사진 보완", detail.reviewComment)
        assertFalse(detail.photos.toString().contains("images.invalid"))
        assertFalse(detail.proofs.toString().contains("SECRET"))
        assertEquals("/api/v1/provider/spaces/1", server.takeRequest().target)
    }

    @Test fun photoUploadAndReorderResponsesKeepPreviewUrls() = runBlocking {
        val photos = """[{"id":10,"url":"https://images.invalid/old.jpg","sortOrder":0},{"id":11,"url":"https://images.invalid/new.jpg","sortOrder":1}]"""
        enqueue(photos)
        val added = repo.addPhotos("1", listOf(attachmentFixture(AttachmentKind.Photo))) { java.io.ByteArrayInputStream(ByteArray(1024)) }
        assertEquals(listOf("https://images.invalid/old.jpg", "https://images.invalid/new.jpg"), added.map { it.url })
        assertEquals("POST", server.takeRequest().method)
        enqueue("""[{"id":10,"url":"https://images.invalid/old.jpg","sortOrder":1},{"id":11,"url":"https://images.invalid/new.jpg","sortOrder":0}]""")
        val ordered = repo.reorderPhotos("1", listOf("11", "10"))
        assertEquals(listOf("https://images.invalid/new.jpg", "https://images.invalid/old.jpg"), ordered.map { it.url })
        assertEquals("PUT", server.takeRequest().method)
    }
}

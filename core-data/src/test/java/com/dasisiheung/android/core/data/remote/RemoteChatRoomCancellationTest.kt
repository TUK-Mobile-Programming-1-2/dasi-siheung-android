package com.dasisiheung.android.core.data.remote

import com.dasisiheung.android.core.data.backendRetrofit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.create

class RemoteChatRoomCancellationTest {
    @Test fun canceledMarkReadDoesNotRefreshTheBadge() = runTest {
        val delegate = backendRetrofit("https://example.invalid/", OkHttpClient()).create<DasiApi>()
        val api = object : DasiApi by delegate {
            override suspend fun conversation(id: Long) =
                ApiResult(success = true, data = ConversationDto(id))

            override suspend fun markRead(id: Long, body: ReadRequest): ApiResult<ConversationDto> =
                withTimeout(50) { awaitCancellation() }

            override suspend fun unreadCount() = ApiResult(success = true, data = UnreadCountDto(0))
        }
        val badge = UnreadBadge(api).apply { set(3) }
        val repo = RemoteChatRoomRepository(api, badge, ImageUrlResolver("https://example.invalid"))

        val result = runCatching { repo.markRead("1", lastMessageId = 2L) }

        assertTrue(result.exceptionOrNull() is CancellationException)
        assertEquals(3, badge.count.value)
    }

    @Test fun newMessagesDoesNotInvokeMarkReadOrRefreshTheBadge() = runTest {
        val delegate = backendRetrofit("https://example.invalid/", OkHttpClient()).create<DasiApi>()
        var markReadCalled = false
        val api = object : DasiApi by delegate {
            override suspend fun conversation(id: Long) =
                ApiResult(success = true, data = ConversationDto(id))

            override suspend fun messages(id: Long, after: Long?, before: Long?, size: Int) =
                ApiResult(success = true, data = listOf(MessageDto(2)))

            override suspend fun markRead(id: Long, body: ReadRequest): ApiResult<ConversationDto> {
                markReadCalled = true
                return ApiResult(success = true, data = ConversationDto(id))
            }

            override suspend fun unreadCount() = ApiResult(success = true, data = UnreadCountDto(0))
        }
        val badge = UnreadBadge(api).apply { set(3) }
        val repo = RemoteChatRoomRepository(api, badge, ImageUrlResolver("https://example.invalid"))

        val messages = repo.newMessages("1", afterMessageId = "1")

        assertEquals(listOf("2"), messages.map { it.id })
        assertEquals(false, markReadCalled)
        assertEquals(3, badge.count.value)
    }
}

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
    @Test fun canceledMarkReadDoesNotReturnMessagesOrRefreshTheBadge() = runTest {
        val delegate = backendRetrofit("https://example.invalid/", OkHttpClient()).create<DasiApi>()
        val api = object : DasiApi by delegate {
            override suspend fun conversations(page: Int, size: Int) =
                ApiResult(success = true, data = PageDto(content = listOf(ConversationDto(1))))

            override suspend fun messages(id: Long, after: Long?, before: Long?, size: Int) =
                ApiResult(success = true, data = listOf(MessageDto(2)))

            override suspend fun markRead(id: Long, body: ReadRequest): ApiResult<ConversationDto> =
                withTimeout(50) { awaitCancellation() }

            override suspend fun unreadCount() = ApiResult(success = true, data = UnreadCountDto(0))
        }
        val badge = UnreadBadge(api).apply { set(3) }
        val repo = RemoteChatRoomRepository(api, badge, ImageUrlResolver("https://example.invalid"))

        val result = runCatching { repo.newMessages("1", afterMessageId = "1") }

        assertTrue(result.exceptionOrNull() is CancellationException)
        assertEquals(3, badge.count.value)
    }
}

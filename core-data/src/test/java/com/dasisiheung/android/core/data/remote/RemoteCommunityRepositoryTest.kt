package com.dasisiheung.android.core.data.remote

import com.dasisiheung.android.core.data.auth.AuthRepository
import com.dasisiheung.android.core.data.auth.StoredSession
import com.dasisiheung.android.core.data.auth.TokenStore
import com.dasisiheung.android.core.data.backendRetrofit
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.create

class RemoteCommunityRepositoryTest {
    private val imageUrls = ImageUrlResolver("")

    @Test
    fun commentPagesPreserveServerOrderMappingAndHasNextAfterBlockFiltering() = runTest {
        val postAuthor = AuthorDto(9, "작성자")
        val myAuthor = AuthorDto(8, "나")
        val blockedAuthor = AuthorDto(7, "차단한 회원")
        val requests = mutableListOf<Triple<Long, Int, Int>>()
        val delegate = backendRetrofit("https://example.invalid/", OkHttpClient()).create<DasiApi>()
        val api = object : DasiApi by delegate {
            override suspend fun post(id: Long) = ApiResult(
                success = true,
                data = PostDetailDto(id, author = postAuthor, commentCount = 202),
            )

            override suspend fun comments(id: Long, page: Int, size: Int): ApiResult<PageDto<CommentDto>> {
                requests += Triple(id, page, size)
                val content = when (page) {
                    0 -> (1L..100L).map { CommentDto(it, author = if (it == 1L) blockedAuthor else postAuthor) }
                    1 -> (101L..200L).map { CommentDto(it, author = blockedAuthor) }
                    2 -> listOf(
                        CommentDto(202, author = postAuthor, content = "마지막 페이지 첫 댓글"),
                        CommentDto(201, author = myAuthor, content = "내 댓글", editedAt = "2026-10-20T21:00:00"),
                    )
                    else -> error("Unexpected comment page $page")
                }
                return ApiResult(success = true, data = PageDto(content = content, hasNext = page < 2))
            }

            override suspend fun blocks(page: Int, size: Int) = ApiResult(
                success = true,
                data = PageDto(content = listOf(BlockedMemberDto(blockedAuthor.id))),
            )
        }
        val tokens = TokenStore().apply { save(StoredSession(myAuthor.id, myAuthor.name, "me@example.invalid", "USER")) }
        val repo = RemoteCommunityRepository(api, AuthRepository(tokens), imageUrls, blocks = ServerBlockList(api))

        val detail = checkNotNull(repo.post("11"))
        assertEquals(listOf(Triple(11L, 0, 100)), requests)
        assertEquals((2..100).map(Int::toString), detail.comments.map { it.id })
        assertTrue(detail.hasMoreComments)
        assertTrue(detail.comments.all { it.byPostAuthor && it.authorId == postAuthor.id })

        val hiddenPage = repo.comments(detail.post, page = 1)
        assertTrue(hiddenPage.items.isEmpty())
        assertTrue(hiddenPage.hasMore)

        val lastPage = repo.comments(detail.post, page = 2)
        assertEquals(listOf(Triple(11L, 0, 100), Triple(11L, 1, 100), Triple(11L, 2, 100)), requests)
        assertEquals(listOf("202", "201"), lastPage.items.map { it.id })
        assertFalse(lastPage.hasMore)
        val ownComment = lastPage.items.last()
        assertEquals("내 댓글", ownComment.text)
        assertTrue(ownComment.mine)
        assertTrue(ownComment.edited)
        assertFalse(ownComment.byPostAuthor)
    }
}

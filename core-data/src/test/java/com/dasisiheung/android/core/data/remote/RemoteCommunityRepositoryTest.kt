package com.dasisiheung.android.core.data.remote

import com.dasisiheung.android.core.data.auth.AuthRepository
import com.dasisiheung.android.core.data.auth.StoredSession
import com.dasisiheung.android.core.data.auth.TokenStore
import com.dasisiheung.android.core.data.backendRetrofit
import com.dasisiheung.android.core.data.community.PostCreationUnconfirmed
import com.dasisiheung.android.core.data.community.PostDraft
import com.dasisiheung.android.core.data.community.PostPhotosIncomplete
import java.io.IOException
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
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
    fun retryUsesSavedIdAndExistingPhotoDeletionUsesServerPhotoId() = runTest {
        val calls = mutableListOf<String>()
        val delegate = backendRetrofit("https://example.invalid/", OkHttpClient()).create<DasiApi>()
        val api = object : DasiApi by delegate {
            override suspend fun writePost(body: PostRequest): ApiResult<PostDetailDto> {
                calls += "create"
                return ApiResult(success = true, data = PostDetailDto(42, "LOCAL_NEWS", body.title, body.content))
            }

            override suspend fun post(id: Long): ApiResult<PostDetailDto> {
                calls += "read:$id"
                return ApiResult(success = true, data = PostDetailDto(id, "LOCAL_NEWS", "새 글", "본문"))
            }

            override suspend fun editPost(id: Long, body: PostRequest): ApiResult<PostDetailDto> {
                calls += "edit:$id"
                return ApiResult(success = true, data = PostDetailDto(id, "LOCAL_NEWS", body.title, body.content, photos = listOf(PostPhotoDto(9))))
            }

            override suspend fun addPostPhotos(id: Long, files: List<MultipartBody.Part>): ApiResult<List<PostPhotoDto>> {
                calls += "photos:$id"
                if (calls.count { it == "photos:42" } == 1) throw IOException("offline")
                return ApiResult(success = true, data = listOf(PostPhotoDto(9, "https://example.invalid/9.jpg")))
            }

            override suspend fun deletePostPhoto(id: Long, photoId: Long): VoidResult {
                calls += "delete:$id/$photoId"
                return ApiResult(success = true)
            }
        }
        val repo = RemoteCommunityRepository(api, AuthRepository(TokenStore()), imageUrls)
        val draft = PostDraft(title = "새 글", body = "본문")
        val part = MultipartBody.Part.createFormData("files", "test.jpg", byteArrayOf(1).toRequestBody())
        val failed = runCatching { repo.submitPrepared(draft, listOf(part)) }.exceptionOrNull() as PostPhotosIncomplete
        assertEquals("42", failed.draft.editingId)

        val saved = repo.submitPrepared(failed.draft, listOf(part))
        assertEquals(listOf(9L), saved.photoAttachments.map { it.id })
        val edited = repo.submit(draft.copy(editingId = saved.id, removedPhotoIds = setOf(9)))
        assertTrue(edited.photoAttachments.isEmpty())
        assertEquals(listOf("create", "photos:42", "read:42", "photos:42", "edit:42", "delete:42/9"), calls)
    }

    @Test
    fun lostCreateResponseIsReportedAsUnconfirmed() = runTest {
        val delegate = backendRetrofit("https://example.invalid/", OkHttpClient()).create<DasiApi>()
        val api = object : DasiApi by delegate {
            override suspend fun writePost(body: PostRequest): ApiResult<PostDetailDto> = throw IOException("connection lost")
        }
        val repo = RemoteCommunityRepository(api, AuthRepository(TokenStore()), imageUrls)
        val result = runCatching { repo.submit(PostDraft(title = "새 글", body = "본문")) }
        assertTrue(result.exceptionOrNull() is PostCreationUnconfirmed)
    }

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

package com.dasisiheung.android.core.data.remote

import com.dasisiheung.android.core.data.Envelope
import com.dasisiheung.android.core.data.PageQuery
import com.dasisiheung.android.core.data.PageResponse
import com.dasisiheung.android.core.data.apiCall
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

/** Server categories (NOTICE..QUESTION) plus the four Figma COM-01 community board categories (TRADE..QUOTE). */
@Serializable enum class PostCategory { NOTICE, LOCAL_NEWS, SPACE_STORY, RECRUIT, QUESTION, TRADE, NETWORKING, LOCAL_INFO, QUOTE }

@Serializable class PostRequest(val category: PostCategory, val title: String, val content: String)
@Serializable class CommentRequest(val content: String)

@Serializable data class AuthorInfo(val id: Long, val name: String? = null, val role: String? = null) {
    override fun toString() = "AuthorInfo(id=$id, role=$role)"
}
@Serializable
data class PostSummaryResponse(val id: Long, val category: String? = null, val title: String? = null, val author: AuthorInfo? = null, val commentCount: Int? = null, val viewCount: Int? = null, val createdAt: String? = null) {
    override fun toString() = "PostSummaryResponse(id=$id, category=$category)"
}
@Serializable
data class PostDetailResponse(
    val id: Long, val category: String? = null, val title: String? = null, val content: String? = null, val author: AuthorInfo? = null, val commentCount: Int? = null,
    val viewCount: Int? = null, val mine: Boolean? = null, val createdAt: String? = null, val updatedAt: String? = null,
) {
    override fun toString() = "PostDetailResponse(id=$id, category=$category)"
}
@Serializable
data class CommentResponse(val id: Long, val postId: Long? = null, val author: AuthorInfo? = null, val content: String? = null, val createdAt: String? = null) {
    override fun toString() = "CommentResponse(id=$id)"
}

interface RemoteCommunityApi {
    @GET("api/v1/community/posts")
    suspend fun posts(@Query("category") category: PostCategory?, @Query("keyword") keyword: String?, @Query("page") page: Int, @Query("size") size: Int): Response<Envelope<PageResponse<PostSummaryResponse>>>
    /** The token is optional: without one, [PostDetailResponse.mine] is false. Each open raises viewCount, so never prefetch this. */
    @GET("api/v1/community/posts/{postId}")
    suspend fun post(@Header("Authorization") authorization: String?, @Path("postId") postId: Long): Response<Envelope<PostDetailResponse>>
    @POST("api/v1/community/posts")
    suspend fun write(@Header("Authorization") authorization: String, @Body request: PostRequest): Response<Envelope<PostDetailResponse>>
    @PUT("api/v1/community/posts/{postId}")
    suspend fun edit(@Header("Authorization") authorization: String, @Path("postId") postId: Long, @Body request: PostRequest): Response<Envelope<PostDetailResponse>>
    @DELETE("api/v1/community/posts/{postId}")
    suspend fun delete(@Header("Authorization") authorization: String, @Path("postId") postId: Long): Response<Envelope<JsonElement>>
    @GET("api/v1/community/posts/{postId}/comments")
    suspend fun comments(@Path("postId") postId: Long, @Query("page") page: Int, @Query("size") size: Int): Response<Envelope<PageResponse<CommentResponse>>>
    @POST("api/v1/community/posts/{postId}/comments")
    suspend fun writeComment(@Header("Authorization") authorization: String, @Path("postId") postId: Long, @Body request: CommentRequest): Response<Envelope<CommentResponse>>
    @DELETE("api/v1/community/comments/{commentId}")
    suspend fun deleteComment(@Header("Authorization") authorization: String, @Path("commentId") commentId: Long): Response<Envelope<JsonElement>>
}

class RemoteCommunity(private val api: RemoteCommunityApi) {
    suspend fun posts(category: PostCategory? = null, keyword: String? = null, query: PageQuery = PageQuery()) = apiCall { api.posts(category, keyword, query.page, query.size) }
    suspend fun post(postId: Long, authorization: String? = null) = apiCall { api.post(authorization, postId) }
    suspend fun write(authorization: String, request: PostRequest) = apiCall { api.write(authorization, request) }
    suspend fun edit(authorization: String, postId: Long, request: PostRequest) = apiCall { api.edit(authorization, postId, request) }
    suspend fun delete(authorization: String, postId: Long) = apiCall { api.delete(authorization, postId) }
    suspend fun comments(postId: Long, query: PageQuery = PageQuery()) = apiCall { api.comments(postId, query.page, query.size) }
    suspend fun writeComment(authorization: String, postId: Long, content: String) = apiCall { api.writeComment(authorization, postId, CommentRequest(content)) }
    suspend fun deleteComment(authorization: String, commentId: Long) = apiCall { api.deleteComment(authorization, commentId) }
}

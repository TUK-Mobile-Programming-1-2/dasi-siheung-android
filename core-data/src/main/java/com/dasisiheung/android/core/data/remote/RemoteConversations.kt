package com.dasisiheung.android.core.data.remote

import com.dasisiheung.android.core.data.Envelope
import com.dasisiheung.android.core.data.PageQuery
import com.dasisiheung.android.core.data.PageResponse
import com.dasisiheung.android.core.data.apiCall
import kotlinx.serialization.Serializable
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

@Serializable class MessageRequest(val content: String)
@Serializable class ReadRequest(val lastMessageId: Long)

/** [profileImageUrl] is null when the counterpart has no photo or has withdrawn. */
@Serializable data class Counterpart(val id: Long, val name: String? = null, val role: String? = null, val profileImageUrl: String? = null) {
    override fun toString() = "Counterpart(id=$id, role=$role)"
}
@Serializable
data class ConversationResponse(
    val id: Long, val spaceId: Long? = null, val spaceTitle: String? = null, val spaceThumbnailUrl: String? = null, val counterpart: Counterpart? = null,
    val lastMessagePreview: String? = null, val lastMessageAt: String? = null, val unreadCount: Long? = null, val myLastReadMessageId: Long? = null,
    val counterpartLastReadMessageId: Long? = null, val blockedByMe: Boolean? = null,
) {
    override fun toString() = "ConversationResponse(id=$id, unreadCount=$unreadCount)"
}
@Serializable
data class MessageResponse(val id: Long, val conversationId: Long? = null, val senderId: Long? = null, val senderName: String? = null, val mine: Boolean? = null, val content: String? = null, val createdAt: String? = null) {
    override fun toString() = "MessageResponse(id=$id)"
}
@Serializable data class UnreadCountResponse(val count: Long? = null)

interface RemoteConversationsApi {
    @POST("api/v1/spaces/{spaceId}/conversations")
    suspend fun open(@Header("Authorization") authorization: String, @Path("spaceId") spaceId: Long): Response<Envelope<ConversationResponse>>
    @POST("api/v1/applications/{applicationId}/conversation")
    suspend fun openForApplication(@Header("Authorization") authorization: String, @Path("applicationId") applicationId: String): Response<Envelope<ConversationResponse>>
    @GET("api/v1/conversations")
    suspend fun mine(@Header("Authorization") authorization: String, @Query("page") page: Int, @Query("size") size: Int): Response<Envelope<PageResponse<ConversationResponse>>>
    @GET("api/v1/conversations/{conversationId}")
    suspend fun one(@Header("Authorization") authorization: String, @Path("conversationId") id: Long): Response<Envelope<ConversationResponse>>
    @GET("api/v1/conversations/unread-count")
    suspend fun unreadCount(@Header("Authorization") authorization: String): Response<Envelope<UnreadCountResponse>>
    @GET("api/v1/conversations/{conversationId}/messages")
    suspend fun messages(@Header("Authorization") authorization: String, @Path("conversationId") id: Long, @Query("after") after: Long?, @Query("before") before: Long?, @Query("size") size: Int?): Response<Envelope<List<MessageResponse>>>
    @POST("api/v1/conversations/{conversationId}/messages")
    suspend fun send(@Header("Authorization") authorization: String, @Path("conversationId") id: Long, @Body request: MessageRequest): Response<Envelope<MessageResponse>>
    @POST("api/v1/conversations/{conversationId}/read")
    suspend fun markRead(@Header("Authorization") authorization: String, @Path("conversationId") id: Long, @Body request: ReadRequest): Response<Envelope<ConversationResponse>>
}

class RemoteConversations(private val api: RemoteConversationsApi) {
    /** The server returns the existing conversation if there is one, so repeating this is harmless. */
    suspend fun open(authorization: String, spaceId: Long) = apiCall { api.open(authorization, spaceId) }
    /** Opens or returns an existing conversation tied to an application. */
    suspend fun openForApplication(authorization: String, applicationId: String) = apiCall { api.openForApplication(authorization, applicationId) }
    suspend fun mine(authorization: String, query: PageQuery = PageQuery()) = apiCall { api.mine(authorization, query.page, query.size) }
    /** One conversation: the chat room polls it for the counterpart's read position and block state. 403/404 when not a member or gone. */
    suspend fun one(authorization: String, id: Long) = apiCall { api.one(authorization, id) }
    /** For the tab badge; the spec asks for every 30 seconds. */
    suspend fun unreadCount(authorization: String) = apiCall { api.unreadCount(authorization) }
    /** Oldest first. [after]: newer than that id (the spec polls every 5 seconds). [before]: older. Neither: the latest. */
    suspend fun messages(authorization: String, id: Long, after: Long? = null, before: Long? = null, size: Int? = null) = apiCall { api.messages(authorization, id, after, before, size) }
    suspend fun send(authorization: String, id: Long, content: String) = apiCall { api.send(authorization, id, MessageRequest(content)) }
    suspend fun markRead(authorization: String, id: Long, lastMessageId: Long) = apiCall { api.markRead(authorization, id, ReadRequest(lastMessageId)) }
}

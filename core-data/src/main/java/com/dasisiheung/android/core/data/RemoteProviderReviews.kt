package com.dasisiheung.android.core.data

import kotlinx.serialization.Serializable
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/** Schema ReviewResponse, for received reviews and replies. Dates and times keep the server's text verbatim. */
@Serializable
data class ProviderReviewResponse(
    val id: Long, val spaceId: Long? = null, val spaceTitle: String? = null, val applicationId: Long? = null,
    val reviewerName: String? = null, val activityType: String? = null, val startDate: String? = null, val endDate: String? = null,
    val rating: Int? = null, val content: String? = null, val reply: String? = null, val repliedAt: String? = null,
    val createdAt: String? = null, val updatedAt: String? = null,
) {
    override fun toString() = "ProviderReviewResponse(id=$id)"
}

@Serializable class ReviewReplyRequest(val content: String)

interface RemoteProviderReviewsApi {
    /** User-requested provider inbox contract. Absent from the 2026-11-05 live spec: 404 must remain unavailable. */
    @GET("api/v1/provider/reviews")
    suspend fun list(
        @Header("Authorization") authorization: String,
        @Query("page") page: Int, @Query("size") size: Int,
    ): Response<Envelope<PageResponse<ProviderReviewResponse>>>

    /** Sending again replaces the reply, so a retry never makes a second one. */
    @POST("api/v1/reviews/{reviewId}/reply")
    suspend fun reply(
        @Header("Authorization") authorization: String, @Path("reviewId") reviewId: Long, @Body request: ReviewReplyRequest,
    ): Response<Envelope<ProviderReviewResponse>>
}

class RemoteProviderReviews(private val api: RemoteProviderReviewsApi, private val replies: RemoteProviderReviewsApi = api) {
    suspend fun list(authorization: String, query: PageQuery = PageQuery()) =
        apiCall { api.list(authorization, query.page, query.size) }

    suspend fun reply(authorization: String, reviewId: Long, content: String) =
        apiCall { replies.reply(authorization, reviewId, ReviewReplyRequest(content)) }
}

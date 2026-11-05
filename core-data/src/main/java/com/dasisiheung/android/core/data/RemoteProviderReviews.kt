package com.dasisiheung.android.core.data

import kotlinx.serialization.Serializable
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path

/** Schema ReviewResponse, as a provider's reply gets it back. Dates and times are the server's text, kept verbatim. */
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
    /** Sending again replaces the reply, so a retry never makes a second one. */
    @POST("api/v1/reviews/{reviewId}/reply")
    suspend fun reply(
        @Header("Authorization") authorization: String, @Path("reviewId") reviewId: Long, @Body request: ReviewReplyRequest,
    ): Response<Envelope<ProviderReviewResponse>>
}

class RemoteProviderReviews(private val api: RemoteProviderReviewsApi) {
    suspend fun reply(authorization: String, reviewId: Long, content: String) =
        apiCall { api.reply(authorization, reviewId, ReviewReplyRequest(content)) }
}

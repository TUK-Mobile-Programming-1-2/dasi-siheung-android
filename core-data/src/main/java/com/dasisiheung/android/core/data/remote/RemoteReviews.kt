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

@Serializable class ReviewRequest(val rating: Int, val content: String)

@Serializable
data class ReviewResponse(
    val id: Long, val spaceId: Long? = null, val spaceTitle: String? = null, val applicationId: Long? = null, val reviewerName: String? = null,
    val activityType: String? = null, val startDate: String? = null, val endDate: String? = null, val rating: Int? = null, val content: String? = null,
    val reply: String? = null, val repliedAt: String? = null, val createdAt: String? = null, val updatedAt: String? = null,
) {
    override fun toString() = "ReviewResponse(id=$id, rating=$rating)"
}

/** The provider's reply (POST /reviews/{id}/reply) belongs to the provider adapters; [received] lists reviews across the provider's spaces. */
interface RemoteReviewsApi {
    @POST("api/v1/applications/{applicationId}/review")
    suspend fun write(@Header("Authorization") authorization: String, @Path("applicationId") applicationId: Long, @Body request: ReviewRequest): Response<Envelope<ReviewResponse>>
    @PUT("api/v1/reviews/{reviewId}")
    suspend fun edit(@Header("Authorization") authorization: String, @Path("reviewId") reviewId: Long, @Body request: ReviewRequest): Response<Envelope<ReviewResponse>>
    @DELETE("api/v1/reviews/{reviewId}")
    suspend fun delete(@Header("Authorization") authorization: String, @Path("reviewId") reviewId: Long): Response<Envelope<JsonElement>>
    @GET("api/v1/spaces/{spaceId}/reviews")
    suspend fun forSpace(@Path("spaceId") spaceId: Long, @Query("page") page: Int, @Query("size") size: Int): Response<Envelope<PageResponse<ReviewResponse>>>
    @GET("api/v1/members/me/reviews")
    suspend fun mine(@Header("Authorization") authorization: String, @Query("page") page: Int, @Query("size") size: Int): Response<Envelope<PageResponse<ReviewResponse>>>
    @GET("api/v1/provider/reviews")
    suspend fun received(
        @Header("Authorization") authorization: String,
        @Query("spaceId") spaceId: Long?,
        @Query("replied") replied: Boolean?,
        @Query("page") page: Int,
        @Query("size") size: Int,
    ): Response<Envelope<PageResponse<ReviewResponse>>>
}

class RemoteReviews(private val api: RemoteReviewsApi) {
    suspend fun write(authorization: String, applicationId: Long, request: ReviewRequest) = apiCall { api.write(authorization, applicationId, request) }
    suspend fun edit(authorization: String, reviewId: Long, request: ReviewRequest) = apiCall { api.edit(authorization, reviewId, request) }
    suspend fun delete(authorization: String, reviewId: Long) = apiCall { api.delete(authorization, reviewId) }
    suspend fun forSpace(spaceId: Long, query: PageQuery = PageQuery()) = apiCall { api.forSpace(spaceId, query.page, query.size) }
    suspend fun mine(authorization: String, query: PageQuery = PageQuery()) = apiCall { api.mine(authorization, query.page, query.size) }
    suspend fun received(authorization: String, spaceId: Long? = null, replied: Boolean? = null, query: PageQuery = PageQuery()) =
        apiCall { api.received(authorization, spaceId, replied, query.page, query.size) }
}

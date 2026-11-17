package com.dasisiheung.android.core.data.remote

import com.dasisiheung.android.core.data.Envelope
import com.dasisiheung.android.core.data.PageResponse
import com.dasisiheung.android.core.data.apiCall
import kotlinx.serialization.Serializable
import okhttp3.MultipartBody
import okhttp3.RequestBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query

const val INQUIRY_PHOTO_LIMIT = 3
const val INQUIRY_PHOTO_BYTES = 10L * 1024 * 1024

@Serializable
data class InquiryRequest(val category: String, val content: String) {
    override fun toString() = "InquiryRequest(category=$category)"
}

@Serializable
data class InquiryPhoto(val id: Long? = null, val url: String? = null) {
    override fun toString() = "InquiryPhoto(id=$id)" // signed URL must not enter logs
}

@Serializable
data class InquiryResponse(
    val id: Long? = null, val category: String? = null, val content: String? = null,
    val status: String? = null, val answer: String? = null, val answeredAt: String? = null,
    val photoCount: Int? = null, val photos: List<InquiryPhoto>? = null, val createdAt: String? = null,
) {
    override fun toString() = "InquiryResponse(id=$id, status=$status)"
}

interface RemoteInquiriesApi {
    @POST("api/v1/inquiries")
    suspend fun create(@Header("Authorization") auth: String, @Body request: InquiryRequest): Response<Envelope<InquiryResponse>>
    @GET("api/v1/members/me/inquiries")
    suspend fun mine(@Header("Authorization") auth: String, @Query("page") page: Int, @Query("size") size: Int): Response<Envelope<PageResponse<InquiryResponse>>>
    @GET("api/v1/inquiries/{id}")
    suspend fun detail(@Header("Authorization") auth: String, @Path("id") id: Long): Response<Envelope<InquiryResponse>>
    @Multipart
    @POST("api/v1/inquiries/{id}/photos")
    suspend fun photos(@Header("Authorization") auth: String, @Path("id") id: Long, @Part files: List<MultipartBody.Part>): Response<Envelope<InquiryResponse>>
}

class RemoteInquiries(private val api: RemoteInquiriesApi, private val uploads: RemoteInquiriesApi = api) {
    suspend fun create(auth: String, request: InquiryRequest) = apiCall { api.create(auth, request) }
    suspend fun mine(auth: String, page: Int, size: Int) = apiCall { api.mine(auth, page, size) }
    suspend fun detail(auth: String, id: Long) = apiCall { api.detail(auth, id) }
    suspend fun photos(auth: String, id: Long, bodies: List<RequestBody>) = apiCall {
        require(bodies.size in 1..INQUIRY_PHOTO_LIMIT)
        uploads.photos(auth, id, bodies.mapIndexed { i, body -> MultipartBody.Part.createFormData("files", "photo-$i", body) })
    }
}

package com.dasisiheung.android.core.data.remote

import com.dasisiheung.android.core.data.BuildConfig
import com.dasisiheung.android.core.data.Envelope
import com.dasisiheung.android.core.data.PageQuery
import com.dasisiheung.android.core.data.PageResponse
import com.dasisiheung.android.core.data.ProfileImageUploadApi
import com.dasisiheung.android.core.data.RemoteMemberApi
import com.dasisiheung.android.core.data.apiCall
import com.dasisiheung.android.core.data.backendRetrofit
import com.dasisiheung.android.core.data.http
import com.dasisiheung.android.core.data.uploadHttp
import kotlinx.serialization.Serializable
import okhttp3.MultipartBody
import okhttp3.RequestBody
import retrofit2.Response
import retrofit2.create
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Query

@Serializable enum class ReportTargetType { SPACE, POST, COMMENT, MEMBER }
@Serializable enum class ReportReasonCode { FRAUD, FALSE_INFORMATION, ABUSIVE, SPAM, INAPPROPRIATE, OTHER }

/** The spec's limits for report evidence photos: JPG/PNG/WEBP like [ACTIVITY_PHOTO_TYPES]. Only admins see them. */
const val REPORT_PHOTO_MAX_BYTES = 10L * 1024 * 1024
const val REPORT_PHOTO_MAX_COUNT = 5

class ReportRequest(val targetType: ReportTargetType, val targetId: Long, val reason: ReportReasonCode, val detail: String? = null)

/** [url] is a 10-minute signed link: treat it as a bearer secret, never cache or persist it. */
@Serializable data class ReportPhotoResponse(val id: Long, val url: String? = null) {
    override fun toString() = "ReportPhotoResponse(id=$id)"
}
@Serializable
data class ReportResponse(
    val id: Long, val targetType: String? = null, val targetId: Long? = null, val reason: String? = null, val detail: String? = null,
    val status: String? = null, val photos: List<ReportPhotoResponse> = emptyList(), val createdAt: String? = null,
) {
    override fun toString() = "ReportResponse(id=$id, status=$status)"
}

/**
 * One of the caller's own reports (GET /api/v1/members/me/reports, backend PR 50). The server never sends admin notes, the
 * action taken or photo links, only [photoCount]; [targetSummary] is null once the target was deleted and [resolvedAt]
 * until the report is handled. Enum-like fields stay text so a value added later cannot break parsing the whole page.
 * [detail] is the reporter's own free text and [targetSummary] may name a person: neither reaches [toString].
 */
@Serializable
data class MyReportResponse(
    val id: Long, val targetType: String? = null, val targetId: Long? = null, val targetSummary: String? = null,
    val reason: String? = null, val detail: String? = null, val status: String? = null, val photoCount: Int = 0,
    val createdAt: String? = null, val resolvedAt: String? = null,
) {
    override fun toString() = "MyReportResponse(id=$id, status=$status, photoCount=$photoCount)"
}

/** On a Retrofit built on [uploadHttp], because photos may be attached. */
interface RemoteReportsApi {
    @Multipart @POST("api/v1/reports")
    suspend fun report(@Header("Authorization") authorization: String, @Part parts: List<MultipartBody.Part>): Response<Envelope<ReportResponse>>

    /** Newest first, the caller's own reports only. [status] is PENDING, RESOLVED or DISMISSED; null asks for all of them. */
    @GET("api/v1/members/me/reports")
    suspend fun mine(
        @Header("Authorization") authorization: String, @Query("status") status: String?, @Query("page") page: Int, @Query("size") size: Int,
    ): Response<Envelope<PageResponse<MyReportResponse>>>
}

class RemoteReports(private val api: RemoteReportsApi) {
    /** Read-only, so a 401 may refresh and replay it. */
    suspend fun mine(authorization: String, query: PageQuery = PageQuery(), status: String? = null) =
        apiCall { api.mine(authorization, status, query.page, query.size) }

    /** Multipart since the live schema of 2026-11-05 13:32: the fields are text parts, [photos] optional bodies under one name. */
    suspend fun report(authorization: String, request: ReportRequest, photos: List<RequestBody> = emptyList()) = apiCall {
        require(photos.size <= REPORT_PHOTO_MAX_COUNT)
        val fields = listOfNotNull(
            "targetType" to request.targetType.name, "targetId" to request.targetId.toString(), "reason" to request.reason.name,
            request.detail?.takeIf(String::isNotBlank)?.let { "detail" to it },
        ).map { (name, value) -> MultipartBody.Part.createFormData(name, value) }
        api.report(authorization, fields + photos.mapIndexed { i, body -> MultipartBody.Part.createFormData("photos", "photo-$i", body) })
    }
}

/** Every non-provider client against one server; build one per process. */
class MobileRemote(
    val members: RemoteMemberApi, val spaces: RemoteSpaces, val applications: RemoteApplications, val reviews: RemoteReviews,
    val conversations: RemoteConversations, val community: RemoteCommunity, val reports: RemoteReports,
    val profileImages: ProfileImageUploadApi, val faqs: RemoteFaqs, val inquiries: RemoteInquiries,
)

fun mobileRemote(baseUrl: String = BuildConfig.API_BASE_URL): MobileRemote {
    val retrofit = backendRetrofit(baseUrl, http)
    val uploads = backendRetrofit(baseUrl, uploadHttp)
    return MobileRemote(
        retrofit.create(), RemoteSpaces(retrofit.create()), RemoteApplications(retrofit.create(), uploads.create()), RemoteReviews(retrofit.create()),
        RemoteConversations(retrofit.create()), RemoteCommunity(retrofit.create()), RemoteReports(uploads.create()), uploads.create(),
        RemoteFaqs(retrofit.create()), RemoteInquiries(retrofit.create(), uploads.create()),
    )
}

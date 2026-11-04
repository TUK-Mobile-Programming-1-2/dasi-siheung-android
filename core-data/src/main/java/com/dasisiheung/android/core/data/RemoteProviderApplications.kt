package com.dasisiheung.android.core.data

import kotlinx.serialization.Serializable
import retrofit2.Response
import retrofit2.create
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Received applications, from the live /v3/api-docs (fetched 2026-11-04). Enum-like values stay strings, as in
 * [ProviderSpaceSummaryResponse]; dates are the server's yyyy-MM-dd text. The toStrings keep personal text out of logs.
 */
@Serializable
data class ApplicationSummaryResponse(
    val id: Long, val status: String, val spaceId: Long, val spaceTitle: String? = null, val applicantName: String? = null,
    val activityType: String? = null, val activityTitle: String? = null, val startDate: String, val endDate: String,
    val totalPrice: Int, val negotiationStatus: String? = null,
) {
    override fun toString() = "ApplicationSummaryResponse(id=$id, status=$status)"
}

@Serializable data class ApplicationSpaceInfo(val id: Long)
@Serializable data class ApplicationApplicantInfo(val name: String? = null) {
    override fun toString() = "ApplicationApplicantInfo(redacted)"
}

@Serializable
data class ApplicationResponse(
    val id: Long, val status: String, val statusReason: String? = null, val space: ApplicationSpaceInfo? = null,
    val applicant: ApplicationApplicantInfo? = null, val activityType: String? = null, val activityTitle: String? = null,
    val plan: String? = null, val startDate: String, val endDate: String, val totalPrice: Int, val negotiationStatus: String? = null,
) {
    override fun toString() = "ApplicationResponse(id=$id, status=$status)"
}

@Serializable class RejectApplicationRequest(val reason: String)

interface RemoteProviderApplicationsApi {
    @GET("api/v1/provider/applications")
    suspend fun applications(
        @Header("Authorization") authorization: String, @Query("page") page: Int, @Query("size") size: Int,
    ): Response<Envelope<PageResponse<ApplicationSummaryResponse>>>

    @GET("api/v1/applications/{applicationId}")
    suspend fun detail(@Header("Authorization") authorization: String, @Path("applicationId") id: Long): Response<Envelope<ApplicationResponse>>

    @POST("api/v1/provider/applications/{applicationId}/approve")
    suspend fun approve(@Header("Authorization") authorization: String, @Path("applicationId") id: Long): Response<Envelope<ApplicationResponse>>

    @POST("api/v1/provider/applications/{applicationId}/reject")
    suspend fun reject(
        @Header("Authorization") authorization: String, @Path("applicationId") id: Long, @Body request: RejectApplicationRequest,
    ): Response<Envelope<ApplicationResponse>>
}

class RemoteProviderApplications(private val api: RemoteProviderApplicationsApi) {
    suspend fun list(authorization: String, query: PageQuery = PageQuery()) = apiCall { api.applications(authorization, query.page, query.size) }
    suspend fun detail(authorization: String, id: Long) = apiCall { api.detail(authorization, id) }
    suspend fun approve(authorization: String, id: Long) = apiCall { api.approve(authorization, id) }
    suspend fun reject(authorization: String, id: Long, request: RejectApplicationRequest) = apiCall { api.reject(authorization, id, request) }
}

class ProviderRemote(val spaces: RemoteProviderSpaces, val applications: RemoteProviderApplications)

fun providerRemote(baseUrl: String = BuildConfig.API_BASE_URL): ProviderRemote {
    val retrofit = backendRetrofit(baseUrl, http)
    return ProviderRemote(RemoteProviderSpaces(retrofit.create()), RemoteProviderApplications(retrofit.create()))
}

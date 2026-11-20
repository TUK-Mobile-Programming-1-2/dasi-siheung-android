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
 * Received applications, from the frozen /v3/api-docs of 2026-11-05. Enum-like values stay strings, as in
 * [ProviderSpaceSummaryResponse]; dates and times are the server's text. The toStrings keep personal text out of logs.
 */
@Serializable
data class ApplicationSummaryResponse(
    val id: Long, val status: String, val spaceId: Long, val spaceTitle: String? = null, val thumbnailUrl: String? = null,
    val applicantName: String? = null, val activityType: String? = null, val activityTitle: String? = null,
    val startDate: String, val endDate: String, val totalPrice: Int, val negotiationStatus: String? = null, val createdAt: String? = null,
    /** Optional until the backend deploys the conversation link; an application id is never its fallback. */
    val conversationId: Long? = null,
) {
    override fun toString() = "ApplicationSummaryResponse(id=$id, status=$status)"
}

@Serializable
data class ApplicationSpaceInfo(val id: Long, val title: String? = null, val region: String? = null, val address: String? = null, val thumbnailUrl: String? = null) {
    override fun toString() = "ApplicationSpaceInfo(id=$id)"
}
@Serializable data class ApplicationApplicantInfo(val id: Long? = null, val name: String? = null) {
    override fun toString() = "ApplicationApplicantInfo(redacted)"
}

@Serializable
data class PriceOfferResponse(
    val id: Long, val proposerSide: String? = null, val proposerName: String? = null, val amount: Int? = null, val message: String? = null,
    val acceptedAt: String? = null, val rejectedAt: String? = null, val rejectionMessage: String? = null, val createdAt: String? = null,
) {
    override fun toString() = "PriceOfferResponse(id=$id)"
}

@Serializable
data class ApplicationResponse(
    val id: Long, val status: String, val statusReason: String? = null, val space: ApplicationSpaceInfo? = null,
    val applicant: ApplicationApplicantInfo? = null, val activityType: String? = null, val activityTitle: String? = null,
    val plan: String? = null, val headcount: Int? = null, val startDate: String, val endDate: String, val days: Int? = null,
    val listDailyPrice: Int? = null, val listTotalPrice: Int? = null, val totalPrice: Int, val negotiationStatus: String? = null,
    val pendingOfferAmount: Int? = null, val respondingSide: String? = null, val offerableSides: List<String> = emptyList(),
    val offers: List<PriceOfferResponse> = emptyList(), val createdAt: String? = null, val decidedAt: String? = null,
    val conversationId: Long? = null,
) {
    override fun toString() = "ApplicationResponse(id=$id, status=$status)"
}

/** Only the id of schema ConversationResponse: the chat screen reads the rest itself. */
@Serializable
data class ApplicationConversationResponse(val id: Long)

@Serializable class RejectApplicationRequest(val reason: String)
/** Schema PriceOfferRequest: [amount] is the whole period's total; a null [message] is left out of the JSON. */
@Serializable class ProviderOfferRequest(val amount: Int, val message: String? = null)
@Serializable data class ProviderRejectOfferRequest(val message: String? = null) {
    override fun toString() = "ProviderRejectOfferRequest(hasMessage=${!message.isNullOrBlank()})"
}

interface RemoteProviderApplicationsApi {
    @GET("api/v1/provider/applications")
    suspend fun applications(
        @Header("Authorization") authorization: String, @Query("status") status: String?, @Query("spaceId") spaceId: Long?,
        @Query("page") page: Int, @Query("size") size: Int,
    ): Response<Envelope<PageResponse<ApplicationSummaryResponse>>>

    /** Operation owned by common (getApplication); the provider's review reads the plan through it. */
    @GET("api/v1/applications/{applicationId}")
    suspend fun detail(@Header("Authorization") authorization: String, @Path("applicationId") id: Long): Response<Envelope<ApplicationResponse>>

    @POST("api/v1/provider/applications/{applicationId}/approve")
    suspend fun approve(@Header("Authorization") authorization: String, @Path("applicationId") id: Long): Response<Envelope<ApplicationResponse>>

    @POST("api/v1/provider/applications/{applicationId}/reject")
    suspend fun reject(
        @Header("Authorization") authorization: String, @Path("applicationId") id: Long, @Body request: RejectApplicationRequest,
    ): Response<Envelope<ApplicationResponse>>

    /** Both sides use these; only a provider's turn is reachable from the provider screens. */
    @POST("api/v1/applications/{applicationId}/offers")
    suspend fun offer(
        @Header("Authorization") authorization: String, @Path("applicationId") id: Long, @Body request: ProviderOfferRequest,
    ): Response<Envelope<ApplicationResponse>>

    @POST("api/v1/applications/{applicationId}/offers/accept")
    suspend fun acceptOffer(@Header("Authorization") authorization: String, @Path("applicationId") id: Long): Response<Envelope<ApplicationResponse>>

    @POST("api/v1/applications/{applicationId}/offers/reject")
    suspend fun rejectOffer(
        @Header("Authorization") authorization: String,
        @Path("applicationId") id: Long,
        @Body request: ProviderRejectOfferRequest = ProviderRejectOfferRequest(),
    ): Response<Envelope<ApplicationResponse>>

    /** Backend #46: opens the chat for this application, or returns the existing one (idempotent). */
    @POST("api/v1/applications/{applicationId}/conversation")
    suspend fun conversation(@Header("Authorization") authorization: String, @Path("applicationId") id: Long): Response<Envelope<ApplicationConversationResponse>>
}

/** [decisions] is a client that does not replay on a lost connection; reads keep the normal one. */
class RemoteProviderApplications(private val api: RemoteProviderApplicationsApi, private val decisions: RemoteProviderApplicationsApi = api) {
    suspend fun list(authorization: String, query: PageQuery = PageQuery(), status: String? = null, spaceId: Long? = null) =
        apiCall { api.applications(authorization, status, spaceId, query.page, query.size) }
    suspend fun detail(authorization: String, id: Long) = apiCall { api.detail(authorization, id) }
    suspend fun approve(authorization: String, id: Long) = apiCall { decisions.approve(authorization, id) }
    suspend fun reject(authorization: String, id: Long, request: RejectApplicationRequest) = apiCall { decisions.reject(authorization, id, request) }
    suspend fun offer(authorization: String, id: Long, request: ProviderOfferRequest) = apiCall { decisions.offer(authorization, id, request) }
    suspend fun acceptOffer(authorization: String, id: Long) = apiCall { decisions.acceptOffer(authorization, id) }
    suspend fun rejectOffer(authorization: String, id: Long, request: ProviderRejectOfferRequest = ProviderRejectOfferRequest()) =
        apiCall { decisions.rejectOffer(authorization, id, request) }
    /** Idempotent on the server, so it goes through the reading client. */
    suspend fun conversation(authorization: String, id: Long) = apiCall { api.conversation(authorization, id) }
}

class ProviderRemote(
    val spaces: RemoteProviderSpaces,
    val applications: RemoteProviderApplications,
    val writes: RemoteProviderSpaceWrites,
    val reviews: RemoteProviderReviews,
    val options: OptionsReader,
)

fun providerRemote(baseUrl: String = BuildConfig.API_BASE_URL): ProviderRemote {
    val reads = backendRetrofit(baseUrl, http)
    val writes = backendRetrofit(baseUrl, providerWriteHttp)
    val uploads = backendRetrofit(baseUrl, providerUploadHttp)
    return ProviderRemote(
        RemoteProviderSpaces(reads.create()),
        RemoteProviderApplications(reads.create(), writes.create()),
        RemoteProviderSpaceWrites(writes.create(), uploads.create()),
        RemoteProviderReviews(reads.create(), writes.create()),
        OptionsRepository(reads.create()),
    )
}

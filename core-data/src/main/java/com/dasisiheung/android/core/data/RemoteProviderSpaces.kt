package com.dasisiheung.android.core.data

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonEncoder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonUnquotedLiteral
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * PROVIDER read contracts for backend main 57ebad8 (ProviderSpaceController GET x3, 4 response DTOs).
 * Status, region and every enum-like value stay strings so a code added by the server never breaks decoding.
 * Times are the server's offset-less LocalDateTime text, kept verbatim (no zone is assumed or applied).
 */
@Serializable
data class ProviderSpaceSummaryResponse(
    val id: Long, val title: String? = null, val region: String? = null, val status: String,
    val reviewComment: String? = null, val thumbnailUrl: String? = null, val dailyPrice: Int,
    val photoCount: Int, val proofCount: Int, val availableDateCount: Int, val updatedAt: String? = null,
) {
    // Comment, title and thumbnail may be personal; keep them out of logs.
    override fun toString() = "ProviderSpaceSummaryResponse(id=$id, status=$status)"
}

@Serializable
data class SpacePhotoResponse(val id: Long, val url: String? = null, val sortOrder: Int) {
    override fun toString() = "SpacePhotoResponse(id=$id, sortOrder=$sortOrder)"
}

/**
 * [url] is a 10-minute signed link to a private file and works without Authorization: treat it as a bearer secret.
 * HTTPS only, no disk/image-loader caching, no SavedState/DB persistence, no logging; fetch again whenever the screen opens.
 */
@Serializable
data class SpaceProofResponse(
    val id: Long, val proofType: String? = null, val originalName: String? = null, val contentType: String? = null,
    val fileSize: Long, val url: String? = null, val createdAt: String? = null,
) {
    // url is a 10-minute signed link and originalName is user content: never printed.
    override fun toString() = "SpaceProofResponse(id=$id, proofType=$proofType)"
}

@Serializable
data class ProviderSpaceResponse(
    val id: Long, val status: String, val reviewComment: String? = null, val reviewedAt: String? = null, val region: String? = null,
    val title: String? = null, val description: String? = null, val rules: String? = null, val address: String? = null,
    val buildingName: String? = null, val unitNumber: String? = null, val latitude: Double, val longitude: Double,
    /** Raw JSON number text from the server (e.g. "33.060"); never routed through Double. */
    @Serializable(with = RawNumberSerializer::class) val areaSqm: String? = null,
    val buildingUse: String? = null, val commercialTheme: String? = null, val dailyPrice: Int,
    val facilities: List<String>, val activityTypes: List<String>,
    /** Backend #48. Absent on an older server: no limit, no equipment, negotiable, the server's own defaults. */
    val maxCapacity: Int? = null, val equipment: List<EquipmentItem> = emptyList(), val priceNegotiable: Boolean = true,
    val availableDates: List<String>,
    val photos: List<SpacePhotoResponse>, val proofs: List<SpaceProofResponse>,
    val createdAt: String? = null, val updatedAt: String? = null,
) {
    // Address, coordinates and unit are location data; the proof/photo toStrings are already redacted.
    override fun toString() = "ProviderSpaceResponse(id=$id, status=$status, photos=${photos.size}, proofs=${proofs.size})"
}

/** Schema EquipmentItem (backend #48): one lent item, in the provider's order. Read and written with the same shape. */
@Serializable
data class EquipmentItem(val name: String, val quantity: Int) {
    override fun toString() = "EquipmentItem(quantity=$quantity)"
}

private val jsonNumber = Regex("-?(?:0|[1-9]\\d*)(?:\\.\\d+)?(?:[eE][+-]?\\d+)?")

/** Keeps a JSON number as its exact source text; strings, booleans and anything else are rejected (RFC 8259 grammar). */
@OptIn(ExperimentalSerializationApi::class)
internal object RawNumberSerializer : KSerializer<String> {
    override val descriptor = PrimitiveSerialDescriptor("RawNumber", PrimitiveKind.STRING)
    override fun deserialize(decoder: Decoder): String {
        val element = (decoder as? JsonDecoder ?: throw SerializationException("JSON only")).decodeJsonElement()
        val primitive = element as? JsonPrimitive
        if (primitive == null || primitive.isString || !jsonNumber.matches(primitive.content)) throw SerializationException("expected a JSON number")
        return primitive.content
    }
    override fun serialize(encoder: Encoder, value: String) {
        if (!jsonNumber.matches(value)) throw SerializationException("expected a JSON number") // never write raw text unquoted
        (encoder as? JsonEncoder ?: throw SerializationException("JSON only")).encodeJsonElement(JsonUnquotedLiteral(value))
    }
}

/**
 * Authorization is passed in by the caller on every call; nothing here acquires, refreshes or stores a token.
 * Precondition: a well-formed header value (no CR/LF or control characters); OkHttp rejects others with an
 * IllegalArgumentException that [apiCall] does not convert (same as [RemoteMemberApi]).
 * Client state built from these reads must be scoped to the signed-in member and dropped on logout, 401 or 403.
 */
interface RemoteProviderSpacesApi {
    @GET("api/v1/provider/spaces")
    suspend fun spaces(
        @Header("Authorization") authorization: String, @Query("status") status: String?,
        @Query("page") page: Int, @Query("size") size: Int,
    ): Response<Envelope<PageResponse<ProviderSpaceSummaryResponse>>>

    @GET("api/v1/provider/spaces/{spaceId}")
    suspend fun space(@Header("Authorization") authorization: String, @Path("spaceId") spaceId: Long): Response<Envelope<ProviderSpaceResponse>>

    @GET("api/v1/provider/spaces/{spaceId}/proofs")
    suspend fun proofs(@Header("Authorization") authorization: String, @Path("spaceId") spaceId: Long): Response<Envelope<List<SpaceProofResponse>>>
}

/** Explicit construction only (see [providerRemote]). */
class RemoteProviderSpaces(private val api: RemoteProviderSpacesApi) {
    suspend fun list(authorization: String, status: String? = null, query: PageQuery = PageQuery()) =
        apiCall { api.spaces(authorization, status, query.page, query.size) }
    suspend fun detail(authorization: String, spaceId: Long) = apiCall { api.space(authorization, spaceId) }
    suspend fun proofs(authorization: String, spaceId: Long) = apiCall { api.proofs(authorization, spaceId) }
}

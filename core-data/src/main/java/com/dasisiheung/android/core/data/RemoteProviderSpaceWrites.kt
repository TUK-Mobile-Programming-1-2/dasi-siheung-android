package com.dasisiheung.android.core.data

import com.dasisiheung.android.core.data.remote.EquipmentItem
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.TimeUnit
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import okhttp3.Authenticator
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.RequestBody
import okio.BufferedSink
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.Header
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Write side of Provider Space, from the frozen /v3/api-docs of 2026-11-05 (sha256 6cfbae5a…). Schema SpaceRequest: the
 * Kotlin name differs only because feature-provider has its own SpaceRequest. A null optional is left out of the JSON,
 * so null [availableDates] on update keeps the server's calendar, as the operation documents.
 * PUT replaces the whole space (backend #48), so [equipment] and [priceNegotiable] have no default and are always sent;
 * a null [maxCapacity] is left out, which the server reads as "no limit".
 */
@Serializable
data class SpaceWriteRequest(
    val title: String, val description: String, val rules: String? = null, val address: String,
    val buildingName: String? = null, val unitNumber: String? = null, val latitude: Double, val longitude: Double,
    /** Exact decimal text; goes out as a JSON number and never through Double. */
    @Serializable(with = RawNumberSerializer::class) val areaSqm: String,
    val buildingUse: String, val buildingUseEtc: String? = null, val commercialTheme: String? = null, val dailyPrice: Int,
    val facilities: List<String>, val activityTypes: List<String>, val availableDates: List<String>? = null,
    val maxCapacity: Int? = null, val equipment: List<EquipmentItem>, val priceNegotiable: Boolean,
) {
    // Everything here is user text or location data.
    override fun toString() = "SpaceWriteRequest(redacted)"
}

@Serializable class AvailableDatesRequest(val dates: List<String>)
@Serializable class PhotoOrderRequest(val photoIds: List<Long>)

/** One local file for a multipart part. [open] is called once, off the main thread; it is closed after sending. */
class ProviderUpload(val fileName: String, val mimeType: String, val sizeBytes: Long, val open: () -> InputStream) {
    override fun toString() = "ProviderUpload(mimeType=$mimeType, sizeBytes=$sizeBytes)"
}

interface RemoteProviderSpaceWritesApi {
    @POST("api/v1/provider/spaces")
    suspend fun register(@Header("Authorization") authorization: String, @Body request: SpaceWriteRequest): Response<Envelope<ProviderSpaceResponse>>

    @PUT("api/v1/provider/spaces/{spaceId}")
    suspend fun update(
        @Header("Authorization") authorization: String, @Path("spaceId") spaceId: Long, @Body request: SpaceWriteRequest,
    ): Response<Envelope<ProviderSpaceResponse>>

    @PUT("api/v1/provider/spaces/{spaceId}/available-dates")
    suspend fun changeAvailableDates(
        @Header("Authorization") authorization: String, @Path("spaceId") spaceId: Long, @Body request: AvailableDatesRequest,
    ): Response<Envelope<ProviderSpaceResponse>>

    @POST("api/v1/provider/spaces/{spaceId}/pause")
    suspend fun pause(@Header("Authorization") authorization: String, @Path("spaceId") spaceId: Long): Response<Envelope<ProviderSpaceResponse>>

    @POST("api/v1/provider/spaces/{spaceId}/resume")
    suspend fun resume(@Header("Authorization") authorization: String, @Path("spaceId") spaceId: Long): Response<Envelope<ProviderSpaceResponse>>

    @POST("api/v1/provider/spaces/{spaceId}/resubmit")
    suspend fun resubmit(@Header("Authorization") authorization: String, @Path("spaceId") spaceId: Long): Response<Envelope<ProviderSpaceResponse>>

    @PUT("api/v1/provider/spaces/{spaceId}/photos/order")
    suspend fun reorderPhotos(
        @Header("Authorization") authorization: String, @Path("spaceId") spaceId: Long, @Body request: PhotoOrderRequest,
    ): Response<Envelope<List<SpacePhotoResponse>>>

    @DELETE("api/v1/provider/spaces/{spaceId}/photos/{photoId}")
    suspend fun deletePhoto(
        @Header("Authorization") authorization: String, @Path("spaceId") spaceId: Long, @Path("photoId") photoId: Long,
    ): Response<Envelope<JsonElement>>

    @DELETE("api/v1/provider/spaces/{spaceId}/proofs/{proofId}")
    suspend fun deleteProof(
        @Header("Authorization") authorization: String, @Path("spaceId") spaceId: Long, @Path("proofId") proofId: Long,
    ): Response<Envelope<JsonElement>>
}

/** Part name "files"; the server keeps all or none of one request. */
interface RemoteProviderPhotoUploadApi {
    @Multipart
    @POST("api/v1/provider/spaces/{spaceId}/photos")
    suspend fun addPhotos(
        @Header("Authorization") authorization: String, @Path("spaceId") spaceId: Long, @Part files: List<MultipartBody.Part>,
    ): Response<Envelope<List<SpacePhotoResponse>>>

    /**
     * Wire contract, reconciled: the spec's structured field says `in: query` while its description says "multipart part";
     * the backend's `@RequestParam ProofType` accepts both. The structured field is what is sent, part "file" holds the file.
     */
    @Multipart
    @POST("api/v1/provider/spaces/{spaceId}/proofs")
    suspend fun addProof(
        @Header("Authorization") authorization: String, @Path("spaceId") spaceId: Long, @Query("proofType") proofType: String,
        @Part file: MultipartBody.Part,
    ): Response<Envelope<SpaceProofResponse>>
}

/** Explicit construction only (see [providerRemote]). Sends what it is given: a retry is the caller's decision. */
class RemoteProviderSpaceWrites(private val api: RemoteProviderSpaceWritesApi, private val uploads: RemoteProviderPhotoUploadApi) {
    suspend fun register(authorization: String, request: SpaceWriteRequest) = apiCall { api.register(authorization, request) }
    suspend fun update(authorization: String, spaceId: Long, request: SpaceWriteRequest) = apiCall { api.update(authorization, spaceId, request) }
    suspend fun changeAvailableDates(authorization: String, spaceId: Long, dates: List<String>) =
        apiCall { api.changeAvailableDates(authorization, spaceId, AvailableDatesRequest(dates)) }
    suspend fun pause(authorization: String, spaceId: Long) = apiCall { api.pause(authorization, spaceId) }
    suspend fun resume(authorization: String, spaceId: Long) = apiCall { api.resume(authorization, spaceId) }
    suspend fun resubmit(authorization: String, spaceId: Long) = apiCall { api.resubmit(authorization, spaceId) }
    suspend fun reorderPhotos(authorization: String, spaceId: Long, photoIds: List<Long>) =
        apiCall { api.reorderPhotos(authorization, spaceId, PhotoOrderRequest(photoIds)) }
    suspend fun deletePhoto(authorization: String, spaceId: Long, photoId: Long): ApiResult<Unit> =
        apiCall { api.deletePhoto(authorization, spaceId, photoId) }.withoutData()
    suspend fun deleteProof(authorization: String, spaceId: Long, proofId: Long): ApiResult<Unit> =
        apiCall { api.deleteProof(authorization, spaceId, proofId) }.withoutData()
    suspend fun addPhotos(authorization: String, spaceId: Long, files: List<ProviderUpload>) =
        apiCall { uploads.addPhotos(authorization, spaceId, files.map { it.part("files") }) }
    suspend fun addProof(authorization: String, spaceId: Long, proofType: String, file: ProviderUpload) =
        apiCall { uploads.addProof(authorization, spaceId, proofType, file.part("file")) }
}

private fun ApiResult<JsonElement>.withoutData(): ApiResult<Unit> = when (this) {
    is ApiResult.Success -> ApiResult.Success(null, status)
    is ApiResult.Failure -> this
}

private fun ProviderUpload.part(name: String) = MultipartBody.Part.createFormData(name, fileName, StreamingFileBody(this))

/**
 * Streams the file instead of buffering it. One-shot, so OkHttp never sends it twice. Anything unchecked from the file's
 * provider (a revoked grant is a SecurityException) becomes an IOException: on OkHttp's dispatcher thread it would crash the app.
 */
internal class StreamingFileBody(private val file: ProviderUpload) : RequestBody() {
    override fun contentType() = file.mimeType.toMediaType()
    override fun contentLength() = file.sizeBytes
    override fun isOneShot() = true
    override fun writeTo(sink: BufferedSink) {
        try {
            file.open().use { input ->
                val buffer = ByteArray(8192)
                var remaining = file.sizeBytes
                while (remaining > 0) {
                    val read = input.read(buffer, 0, minOf(remaining, buffer.size.toLong()).toInt())
                    if (read <= 0) throw IOException("file size changed")
                    sink.write(buffer, 0, read)
                    remaining -= read
                }
                if (input.read() != -1) throw IOException("file size changed")
            }
        } catch (e: RuntimeException) {
            throw IOException("file could not be read")
        }
    }
}

/**
 * The shared client gives a whole call 15 s, far too short for a 20 MB proof on a phone network, and replays a request on
 * a lost connection, redirect, or 503 Retry-After, which could register a space twice. These two own timeouts and single-attempt
 * protections stay here until a shared upload factory exists.
 */
internal val providerWriteHttp: OkHttpClient = http.newBuilder()
    .retryOnConnectionFailure(false)
    .followRedirects(false)
    .followSslRedirects(false)
    .authenticator(Authenticator.NONE)
    .addNetworkInterceptor { chain ->
        val response = chain.proceed(chain.request())
        if (response.code == 503) response.newBuilder().removeHeader("Retry-After").build() else response
    }
    .build()
internal val providerUploadHttp: OkHttpClient = providerWriteHttp.newBuilder()
    .writeTimeout(60, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).callTimeout(5, TimeUnit.MINUTES).build()

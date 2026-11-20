package com.dasisiheung.android.core.data.remote

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import com.dasisiheung.android.core.data.Envelope
import com.dasisiheung.android.core.data.PageQuery
import com.dasisiheung.android.core.data.PageResponse
import com.dasisiheung.android.core.data.apiCall
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream

enum class ApplicationStatus { PENDING, APPROVED, REJECTED, CANCELLED, CLOSED }
enum class ActivityPhotoPhase { BEFORE, AFTER }

@Serializable
class ApplicationRequest(
    val spaceId: Long, val activityType: ActivityType, val activityTitle: String, val plan: String, val headcount: Int,
    val startDate: String, val endDate: String, val offerAmount: Int? = null, val offerMessage: String? = null,
)
@Serializable class CancelApplicationRequest(val reason: String? = null)
@Serializable class PriceOfferRequest(val amount: Int, val message: String? = null)
@Serializable data class RejectOfferRequest(val message: String? = null) {
    override fun toString() = "RejectOfferRequest(hasMessage=${!message.isNullOrBlank()})"
}

@Serializable data class ApplicationSpaceInfo(val id: Long, val title: String? = null, val region: String? = null, val address: String? = null, val thumbnailUrl: String? = null) {
    override fun toString() = "ApplicationSpaceInfo(id=$id)"
}
@Serializable data class ApplicantInfo(val id: Long, val name: String? = null) {
    override fun toString() = "ApplicantInfo(id=$id)"
}
@Serializable
data class PriceOfferResponse(
    val id: Long,
    val proposerSide: String? = null,
    val proposerName: String? = null,
    val amount: Int? = null,
    val message: String? = null,
    val acceptedAt: String? = null,
    val rejectedAt: String? = null,
    val rejectionMessage: String? = null,
    val createdAt: String? = null,
) {
    override fun toString() = "PriceOfferResponse(id=$id, proposerSide=$proposerSide)"
}

/** The full applicant-side shape; the provider screens keep their narrower DTO in core.data. */
@Serializable
data class ApplicationResponse(
    val id: Long, val status: String? = null, val statusReason: String? = null, val space: ApplicationSpaceInfo? = null, val applicant: ApplicantInfo? = null,
    val activityType: String? = null, val activityTitle: String? = null, val plan: String? = null, val headcount: Int? = null, val startDate: String? = null, val endDate: String? = null,
    val days: Int? = null, val listDailyPrice: Int? = null, val listTotalPrice: Int? = null, val totalPrice: Int? = null, val negotiationStatus: String? = null,
    val pendingOfferAmount: Int? = null, val respondingSide: String? = null, val offerableSides: List<String> = emptyList(),
    val offers: List<PriceOfferResponse> = emptyList(), val conversationId: Long? = null,
    val createdAt: String? = null, val decidedAt: String? = null,
) {
    override fun toString() = "ApplicationResponse(id=$id, status=$status)"
}
@Serializable
data class ApplicationSummaryResponse(
    val id: Long, val status: String? = null, val spaceId: Long? = null, val spaceTitle: String? = null, val thumbnailUrl: String? = null, val applicantName: String? = null,
    val activityType: String? = null, val activityTitle: String? = null, val startDate: String? = null, val endDate: String? = null,
    val totalPrice: Int? = null, val negotiationStatus: String? = null, val conversationId: Long? = null, val createdAt: String? = null,
) {
    override fun toString() = "ApplicationSummaryResponse(id=$id, status=$status)"
}

/** [url] is a 10-minute signed link: treat it as a bearer secret, never cache or persist it, fetch again when the screen opens. */
@Serializable
data class ActivityPhotoResponse(val id: Long, val phase: String? = null, val uploaderSide: String? = null, val uploaderName: String? = null, val url: String? = null, val createdAt: String? = null) {
    override fun toString() = "ActivityPhotoResponse(id=$id, phase=$phase)"
}

interface RemoteApplicationsApi {
    @GET("api/v1/applications")
    suspend fun mine(@Header("Authorization") authorization: String, @Query("status") status: ApplicationStatus?, @Query("page") page: Int, @Query("size") size: Int): Response<Envelope<PageResponse<ApplicationSummaryResponse>>>
    @POST("api/v1/applications")
    suspend fun submit(@Header("Authorization") authorization: String, @Body request: ApplicationRequest): Response<Envelope<ApplicationResponse>>
    @GET("api/v1/applications/{applicationId}")
    suspend fun detail(@Header("Authorization") authorization: String, @Path("applicationId") id: Long): Response<Envelope<ApplicationResponse>>
    @POST("api/v1/applications/{applicationId}/cancel")
    suspend fun cancel(@Header("Authorization") authorization: String, @Path("applicationId") id: Long, @Body request: CancelApplicationRequest): Response<Envelope<ApplicationResponse>>
    @POST("api/v1/applications/{applicationId}/offers")
    suspend fun offer(@Header("Authorization") authorization: String, @Path("applicationId") id: Long, @Body request: PriceOfferRequest): Response<Envelope<ApplicationResponse>>
    @POST("api/v1/applications/{applicationId}/offers/accept")
    suspend fun acceptOffer(@Header("Authorization") authorization: String, @Path("applicationId") id: Long): Response<Envelope<ApplicationResponse>>
    @POST("api/v1/applications/{applicationId}/offers/reject")
    suspend fun rejectOffer(@Header("Authorization") authorization: String, @Path("applicationId") id: Long, @Body request: RejectOfferRequest = RejectOfferRequest()): Response<Envelope<ApplicationResponse>>
    @GET("api/v1/applications/{applicationId}/activity-photos")
    suspend fun photos(@Header("Authorization") authorization: String, @Path("applicationId") id: Long): Response<Envelope<List<ActivityPhotoResponse>>>
    @DELETE("api/v1/applications/{applicationId}/activity-photos/{photoId}")
    suspend fun deletePhoto(@Header("Authorization") authorization: String, @Path("applicationId") id: Long, @Path("photoId") photoId: Long): Response<Envelope<JsonElement>>
}

/** On its own interface because it needs a Retrofit built on [com.dasisiheung.android.core.data.uploadHttp]'s longer timeouts. */
interface ActivityPhotoUploadApi {
    /** `phase` is a query parameter in the spec's parameter list and the backend's @RequestParam; only its description calls it a part. */
    @Multipart @POST("api/v1/applications/{applicationId}/activity-photos")
    suspend fun upload(@Header("Authorization") authorization: String, @Path("applicationId") id: Long, @Query("phase") phase: ActivityPhotoPhase, @Part files: List<MultipartBody.Part>): Response<Envelope<List<ActivityPhotoResponse>>>
}

class RemoteApplications(private val api: RemoteApplicationsApi, private val uploads: ActivityPhotoUploadApi) {
    suspend fun mine(authorization: String, status: ApplicationStatus? = null, query: PageQuery = PageQuery()) = apiCall { api.mine(authorization, status, query.page, query.size) }
    suspend fun submit(authorization: String, request: ApplicationRequest) = apiCall { api.submit(authorization, request) }
    suspend fun detail(authorization: String, id: Long) = apiCall { api.detail(authorization, id) }
    suspend fun cancel(authorization: String, id: Long, reason: String? = null) = apiCall { api.cancel(authorization, id, CancelApplicationRequest(reason)) }
    suspend fun offer(authorization: String, id: Long, request: PriceOfferRequest) = apiCall { api.offer(authorization, id, request) }
    suspend fun acceptOffer(authorization: String, id: Long) = apiCall { api.acceptOffer(authorization, id) }
    suspend fun rejectOffer(authorization: String, id: Long, message: String? = null) = apiCall { api.rejectOffer(authorization, id, RejectOfferRequest(message)) }
    suspend fun photos(authorization: String, id: Long) = apiCall { api.photos(authorization, id) }
    suspend fun deletePhoto(authorization: String, id: Long, photoId: Long) = apiCall { api.deletePhoto(authorization, id, photoId) }
    suspend fun uploadPhotos(authorization: String, id: Long, phase: ActivityPhotoPhase, files: List<RequestBody>) = apiCall {
        require(files.size in 1..ACTIVITY_PHOTO_MAX_COUNT)
        // The picked file's own name stays on the device: the part only needs some name for the server to accept it as a file.
        uploads.upload(authorization, id, phase, files.mapIndexed { i, body -> MultipartBody.Part.createFormData("files", "photo-$i", body) })
    }
}

/** The spec's limits for one activity photo upload; the count is per phase, and the server also counts photos already there. */
val ACTIVITY_PHOTO_TYPES = setOf("image/jpeg", "image/png", "image/webp")
const val ACTIVITY_PHOTO_MAX_BYTES = 10L * 1024 * 1024
const val ACTIVITY_PHOTO_MAX_COUNT = 10

/** A picked file breaks a declared limit: nothing was sent. Holds no file name or URI. */
class UploadRejectedException(reason: String) : Exception(reason)

/**
 * The file turned out larger than its limit while streaming (its size was unknown or under-reported), so the request was
 * aborted. An [IOException], because only that may leave [StreamBody.writeTo] on OkHttp's callback thread; [apiCall][com.dasisiheung.android.core.data.apiCall]
 * reports it as a NETWORK failure with the server's FILE_TOO_LARGE code. Holds no file name or URI.
 */
class UploadTooLargeException : IOException("file too large")

internal fun checkUpload(type: String?, size: Long?, allowedTypes: Set<String>, maxBytes: Long) {
    if (type !in allowedTypes) throw UploadRejectedException("unsupported file type")
    if (size != null && (size < 0 || size > maxBytes)) throw UploadRejectedException("invalid file size")
}

/**
 * Streams a picked file, one read at a time, so a batch is never held in memory. [writeTo] turns every failure into an
 * [IOException], because anything else thrown inside an OkHttp async call kills its dispatcher thread (a lost URI grant
 * throws SecurityException). A file whose real length passes [maxBytes] aborts the request, whatever its size claimed.
 */
internal class StreamBody(private val type: MediaType?, private val length: Long, private val maxBytes: Long, private val open: () -> InputStream?) : RequestBody() {
    override fun isOneShot() = true
    override fun contentType() = type
    override fun contentLength() = length
    override fun writeTo(sink: BufferedSink) {
        try {
            (open() ?: throw IOException("unreadable file")).use { input ->
                val buffer = ByteArray(8 * 1024)
                var total = 0L
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > maxBytes) throw UploadTooLargeException()
                    sink.write(buffer, 0, read)
                }
            }
        } catch (e: IOException) {
            throw e
        } catch (_: Exception) {
            throw IOException("unreadable file") // no cause: it could name the URI
        }
    }
}

/**
 * A picked content URI as an upload body, or [UploadRejectedException] if its type or known size breaks the limits.
 * Provider uploads call this with their own limits (photos: JPG/PNG/WEBP 10 MB, proofs: PDF/JPG/PNG 20 MB).
 */
fun contentUriBody(resolver: ContentResolver, uri: String, allowedTypes: Set<String>, maxBytes: Long): RequestBody {
    val parsed = Uri.parse(uri)
    if (parsed.scheme != "content") throw UploadRejectedException("unsupported URI scheme")
    val type = try { resolver.getType(parsed) } catch (_: Exception) { null }
    val size = try {
        resolver.query(parsed, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { if (it.moveToFirst() && !it.isNull(0)) it.getLong(0) else null }
    } catch (_: Exception) { null }
    checkUpload(type, size, allowedTypes, maxBytes)
    return StreamBody(type?.toMediaTypeOrNull(), size ?: -1L, maxBytes) { resolver.openInputStream(parsed) }
}

private const val ACTIVITY_PHOTO_MAX_DIMENSION = 2048

/**
 * Prepares a picked photo URI for activity photo upload.
 * JPG/PNG/WEBP within [maxBytes] streams directly; HEIC/HEIF, legacy `image/jpg`, missing MIME, or oversized camera
 * photos are downsampled and JPEG-reencoded so Android photo-picker items do not fail locally before upload.
 */
fun activityPhotoUriBody(resolver: ContentResolver, uri: String, maxBytes: Long = ACTIVITY_PHOTO_MAX_BYTES): RequestBody {
    val parsed = Uri.parse(uri)
    if (parsed.scheme != "content") throw UploadRejectedException("unsupported URI scheme")
    val type = try { resolver.getType(parsed) } catch (_: Exception) { null }
    val size = try {
        resolver.query(parsed, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { if (it.moveToFirst() && !it.isNull(0)) it.getLong(0) else null }
    } catch (_: Exception) { null }
    if (type in ACTIVITY_PHOTO_TYPES && size != null && size in 1..maxBytes) {
        return contentUriBody(resolver, uri, ACTIVITY_PHOTO_TYPES, maxBytes)
    }
    if (type != null && (!type.startsWith("image/", ignoreCase = true) ||
            type.equals("image/gif", ignoreCase = true) ||
            type.equals("image/svg+xml", ignoreCase = true))
    ) {
        throw UploadRejectedException("unsupported file type")
    }
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    try {
        resolver.openInputStream(parsed)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    } catch (_: Exception) {
        throw UploadRejectedException("unreadable file")
    }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw UploadRejectedException("unsupported file type")
    var sample = 1
    while ((bounds.outWidth / sample) > ACTIVITY_PHOTO_MAX_DIMENSION || (bounds.outHeight / sample) > ACTIVITY_PHOTO_MAX_DIMENSION) {
        sample *= 2
    }
    val decoded = try {
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        resolver.openInputStream(parsed)?.use { BitmapFactory.decodeStream(it, null, opts) }
    } catch (_: Exception) {
        null
    } ?: throw UploadRejectedException("unsupported file type")
    val encoded = try {
        compressWithinLimit(decoded, maxBytes)
    } finally {
        decoded.recycle()
    } ?: throw UploadRejectedException("invalid file size")
    return encoded.toRequestBody("image/jpeg".toMediaType())
}

private fun compressWithinLimit(bitmap: Bitmap, maxBytes: Long): ByteArray? {
    for (quality in intArrayOf(88, 75)) {
        val out = ByteArrayOutputStream()
        if (!bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)) return null
        val bytes = out.toByteArray()
        if (bytes.size <= maxBytes) return bytes
    }
    return null
}

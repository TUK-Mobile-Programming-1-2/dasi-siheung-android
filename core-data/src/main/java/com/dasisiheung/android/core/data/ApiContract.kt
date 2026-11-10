package com.dasisiheung.android.core.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import com.dasisiheung.android.core.data.remote.UploadTooLargeException
import okhttp3.ResponseBody
import retrofit2.Response
import java.io.IOException

@Serializable
data class Envelope<T>(val success: Boolean? = null, val data: T? = null, val error: ApiError? = null)
@Serializable
data class ApiError(val code: String? = null, val message: String? = null, val fieldErrors: List<FieldError>? = null)
@Serializable
data class FieldError(val field: String? = null, val reason: String? = null)

sealed interface ApiResult<out T> {
    data class Success<T>(val data: T?, val status: Int) : ApiResult<T>
    data class Failure(val kind: Kind, val status: Int? = null, val error: ApiError? = null) : ApiResult<Nothing>
    enum class Kind { NETWORK, HTTP, SERVER, PROTOCOL }
}

private val errorJson = Json { ignoreUnknownKeys = true }

/** Does not log bodies or exceptions. A missing body on HTTP 200 is a protocol failure. */
suspend fun <T> apiCall(dispatcher: CoroutineDispatcher = Dispatchers.IO, call: suspend () -> Response<Envelope<T>>): ApiResult<T> = withContext(dispatcher) { try {
    val response = call()
    val status = response.code()
    if (!response.isSuccessful) {
        val error = response.errorBody()?.use { parseError(it) }
        ApiResult.Failure(if (error == null) ApiResult.Kind.HTTP else ApiResult.Kind.SERVER, status, error)
    } else {
        val body = response.body()
        when {
            body == null -> ApiResult.Failure(ApiResult.Kind.PROTOCOL, status)
            body.success == true && body.error == null -> ApiResult.Success(body.data, status)
            body.success == false && body.error != null -> ApiResult.Failure(ApiResult.Kind.SERVER, status, body.error)
            else -> ApiResult.Failure(ApiResult.Kind.PROTOCOL, status)
        }
    }
} catch (e: CancellationException) {
    throw e
} catch (_: UploadTooLargeException) {
    // Still NETWORK for callers that only look at the kind; the code tells a screen to show the size limit, not "try again".
    ApiResult.Failure(ApiResult.Kind.NETWORK, error = ApiError(code = "FILE_TOO_LARGE"))
} catch (_: IOException) {
    ApiResult.Failure(ApiResult.Kind.NETWORK)
} catch (_: SerializationException) {
    ApiResult.Failure(ApiResult.Kind.PROTOCOL)
} }

private fun parseError(body: ResponseBody): ApiError? = try {
    errorJson.decodeFromString<Envelope<kotlinx.serialization.json.JsonElement>>(body.string()).error
} catch (_: SerializationException) { null }

@Serializable
data class PageResponse<T>(val content: List<T>, val page: Int, val size: Int, val totalElements: Long, val totalPages: Int, val hasNext: Boolean)
data class PageQuery(val page: Int = 0, val size: Int = 20) {
    init { require(page >= 0 && size in 1..100) }
}

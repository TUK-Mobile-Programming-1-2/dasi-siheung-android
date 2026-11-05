package com.dasisiheung.android.core.data

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.http.GET
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** Common envelope from backend openapi3.yaml: { success, data }. */
@Serializable
data class ApiResponse<T>(val success: Boolean, val data: T? = null)

/** GET /api/v1/system/ping — the only endpoint in the backend's verified OpenAPI spec. */
@Serializable
data class Ping(val status: String, val serverTime: String)

interface SystemApi {
    @GET("api/v1/system/ping")
    suspend fun ping(): ApiResponse<Ping>
}

/** Generic, payload-free failure: the message is only the [reason] name, never response bodies or exception text. */
class PingFailure(val reason: Reason) : Exception(reason.name) {
    enum class Reason { NETWORK, HTTP, UNEXPECTED_RESPONSE }
}

@Singleton
class SystemRepository @Inject constructor(private val api: SystemApi) {
    /** Success only when the server answers success=true and status=OK. */
    suspend fun ping(): Result<Ping> = try {
        val r = api.ping()
        val data = r.data
        if (r.success && data?.status == "OK") Result.success(data) else Result.failure(PingFailure(PingFailure.Reason.UNEXPECTED_RESPONSE))
    } catch (e: CancellationException) {
        throw e
    } catch (e: IOException) {
        Result.failure(PingFailure(PingFailure.Reason.NETWORK))
    } catch (e: HttpException) {
        Result.failure(PingFailure(PingFailure.Reason.HTTP))
    } catch (e: SerializationException) {
        Result.failure(PingFailure(PingFailure.Reason.UNEXPECTED_RESPONSE))
    } catch (e: Exception) {
        Result.failure(PingFailure(PingFailure.Reason.UNEXPECTED_RESPONSE))
    }
}

private val json = Json { ignoreUnknownKeys = true }

// Finite timeouts so a hung server cannot leave a request pending forever.
internal val http = OkHttpClient.Builder()
    .connectTimeout(10, TimeUnit.SECONDS)
    .readTimeout(10, TimeUnit.SECONDS)
    .callTimeout(15, TimeUnit.SECONDS)
    .build()

/** For multipart only: [http]'s 15 seconds cannot carry large parts, but the call stays bounded. Provisional: not measured against the live server. */
internal val uploadHttp = http.newBuilder()
    .writeTimeout(60, TimeUnit.SECONDS)
    .readTimeout(60, TimeUnit.SECONDS)
    .callTimeout(120, TimeUnit.SECONDS)
    .build()

fun systemApi(baseUrl: String, client: OkHttpClient = http): SystemApi = Retrofit.Builder()
    .baseUrl(baseUrl)
    .client(client)
    .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
    .build()
    .create(SystemApi::class.java)

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {
    @Provides @Singleton
    fun provideSystemApi(): SystemApi = systemApi(BuildConfig.API_BASE_URL)
}

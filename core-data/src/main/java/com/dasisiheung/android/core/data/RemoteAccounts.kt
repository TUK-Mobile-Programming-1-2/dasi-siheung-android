package com.dasisiheung.android.core.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.Authenticator
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.PATCH
import retrofit2.http.POST

@Serializable enum class SignupRole { USER, PROVIDER }
@Serializable class SignupRequest(val email: String, val password: String, val name: String, val phone: String, val role: SignupRole)
@Serializable class LoginRequest(val email: String, val password: String)
@Serializable class RefreshTokenRequest(val refreshToken: String)
@Serializable class UpdateProfileRequest(val name: String? = null, val phone: String? = null) {
    init { require(name != null || phone != null); require(name == null || name.isNotBlank()) }
}
@Serializable class ChangePasswordRequest(val currentPassword: String, val newPassword: String)
@Serializable class WithdrawRequest(val password: String)
@Serializable data class MemberSummary(val id: Long, val email: String, val name: String, val role: String) {
    override fun toString() = "MemberSummary(id=$id, redacted)"
}
@Serializable data class MyProfile(val id: Long, val email: String, val name: String, val phone: String? = null, val role: String, val status: String, val createdAt: String) {
    override fun toString() = "MyProfile(id=$id, redacted)"
}
@Serializable class TokenResponse(val tokenType: String, val accessToken: String, val accessTokenExpiresIn: Long, val refreshToken: String, val refreshTokenExpiresIn: Long, val member: MemberSummary)

interface RemoteAuthApi {
    @POST("api/v1/auth/signup") suspend fun signup(@Body request: SignupRequest): Response<Envelope<MemberSummary>>
    @POST("api/v1/auth/login") suspend fun login(@Body request: LoginRequest): Response<Envelope<TokenResponse>>
    @POST("api/v1/auth/refresh") suspend fun refresh(@Body request: RefreshTokenRequest): Response<Envelope<TokenResponse>>
    @POST("api/v1/auth/logout") suspend fun logout(@Body request: RefreshTokenRequest): Response<Envelope<kotlinx.serialization.json.JsonElement>>
}
interface RemoteMemberApi {
    @GET("api/v1/members/me") suspend fun me(@Header("Authorization") authorization: String): Response<Envelope<MyProfile>>
    @PATCH("api/v1/members/me") suspend fun update(@Header("Authorization") authorization: String, @Body request: UpdateProfileRequest): Response<Envelope<MyProfile>>
    @PATCH("api/v1/members/me/password") suspend fun password(@Header("Authorization") authorization: String, @Body request: ChangePasswordRequest): Response<Envelope<kotlinx.serialization.json.JsonElement>>
    @POST("api/v1/members/me/withdraw") suspend fun withdraw(@Header("Authorization") authorization: String, @Body request: WithdrawRequest): Response<Envelope<kotlinx.serialization.json.JsonElement>>
}

/** Explicit construction only: the release binding goes through [serverSession]. */
fun backendRetrofit(baseUrl: String, client: OkHttpClient): Retrofit {
    val oneAttempt = client.singleAttempt()
    return Retrofit.Builder()
        .baseUrl(baseUrl)
        .callFactory { request -> (if (request.method == "GET") client else oneAttempt).newCall(request) }
        .addConverterFactory(Json { ignoreUnknownKeys = true }.asConverterFactory("application/json".toMediaType()))
        .build()
}

/**
 * Sends a request exactly once: OkHttp would otherwise resend it itself after a connection failure, on a 408, after a
 * 307/308 redirect or on a 503 with Retry-After: 0, and the server may already have processed the first copy. 3xx and
 * 503 reach the caller as failures. The 503 follow-up has no client switch, so its trigger header is removed.
 */
private fun OkHttpClient.singleAttempt() = newBuilder()
    .retryOnConnectionFailure(false)
    .followRedirects(false)
    .followSslRedirects(false)
    .authenticator(Authenticator.NONE)
    .addNetworkInterceptor { chain ->
        val response = chain.proceed(chain.request())
        if (response.code == 503) response.newBuilder().removeHeader("Retry-After").build() else response
    }
    .build()

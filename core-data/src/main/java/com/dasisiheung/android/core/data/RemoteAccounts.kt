package com.dasisiheung.android.core.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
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
@Serializable data class MemberSummary(val id: Long, val email: String, val name: String, val role: String)
@Serializable data class MyProfile(val id: Long, val email: String, val name: String, val phone: String, val role: String, val status: String, val createdAt: String)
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

/** Explicit construction only; no production/UI binding until product and deployment decisions. */
fun backendRetrofit(baseUrl: String, client: OkHttpClient): Retrofit = Retrofit.Builder()
    .baseUrl(baseUrl).client(client)
    .addConverterFactory(Json { ignoreUnknownKeys = true }.asConverterFactory("application/json".toMediaType()))
    .build()

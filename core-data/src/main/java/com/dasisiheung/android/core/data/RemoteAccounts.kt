package com.dasisiheung.android.core.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.Authenticator
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Multipart
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Part

@Serializable enum class SignupRole { USER, PROVIDER }
@Serializable class SignupRequest(val email: String, val password: String, val name: String, val phone: String, val phoneVerificationToken: String, val role: SignupRole)
@Serializable class PhoneOtpRequest(val phone: String)
@Serializable class PhoneOtpVerifyRequest(val phone: String, val code: String)
@Serializable class PhoneOtpSent(val phone: String = "", val expiresIn: Long = 0)
@Serializable class PhoneVerification(val phoneVerificationToken: String, val expiresIn: Long = 0)
@Serializable class LoginRequest(val email: String, val password: String)
@Serializable class RefreshTokenRequest(val refreshToken: String)
@Serializable class UpdateProfileRequest(val name: String? = null, val phone: String? = null) {
    init { require(name != null || phone != null); require(name == null || name.isNotBlank()) }
}
@Serializable class ChangePasswordRequest(val currentPassword: String, val newPassword: String)
@Serializable class WithdrawRequest(val password: String)
/**
 * Backend #53 notification settings: the PUT body and the reply, all eight fields required (no defaults, so every one is
 * sent). The reply's marketingConsentedAt and updatedAt are the server's own record and are not read.
 */
@Serializable data class NotificationSettingsBody(
    val push: Boolean, val chat: Boolean, val activity: Boolean, val favoriteSpace: Boolean, val marketing: Boolean,
    val dndEnabled: Boolean, val dndStartHour: Int, val dndEndHour: Int,
)
@Serializable data class PushTokenRequest(val token: String)
@Serializable data class MemberSummary(val id: Long, val email: String, val name: String, val role: String) {
    override fun toString() = "MemberSummary(id=$id, redacted)"
}
/** [profileImageUrl] is null when the member has no photo: the app shows its default image (backend PR 51). */
@Serializable data class MyProfile(
    val id: Long,
    val email: String = "",
    val name: String = "",
    val phone: String? = null,
    val role: String = "",
    val status: String = "",
    val createdAt: String? = null,
    val profileImageUrl: String? = null,
) {
    override fun toString() = "MyProfile(id=$id, redacted)"
}
@Serializable class TokenResponse(val tokenType: String, val accessToken: String, val accessTokenExpiresIn: Long, val refreshToken: String, val refreshTokenExpiresIn: Long, val member: MemberSummary)

interface RemoteAuthApi {
    @POST("api/v1/auth/signup") suspend fun signup(@Body request: SignupRequest): Response<Envelope<MemberSummary>>
    @POST("api/v1/auth/phone/otp") suspend fun sendPhoneOtp(@Body request: PhoneOtpRequest): Response<Envelope<PhoneOtpSent>>
    @POST("api/v1/auth/phone/otp/verify") suspend fun verifyPhoneOtp(@Body request: PhoneOtpVerifyRequest): Response<Envelope<PhoneVerification>>
    @POST("api/v1/auth/login") suspend fun login(@Body request: LoginRequest): Response<Envelope<TokenResponse>>
    @POST("api/v1/auth/refresh") suspend fun refresh(@Body request: RefreshTokenRequest): Response<Envelope<TokenResponse>>
    @POST("api/v1/auth/logout") suspend fun logout(@Body request: RefreshTokenRequest): Response<Envelope<kotlinx.serialization.json.JsonElement>>
}
interface RemoteMemberApi {
    @GET("api/v1/members/me") suspend fun me(@Header("Authorization") authorization: String): Response<Envelope<MyProfile>>
    @PATCH("api/v1/members/me") suspend fun update(@Header("Authorization") authorization: String, @Body request: UpdateProfileRequest): Response<Envelope<MyProfile>>
    @PATCH("api/v1/members/me/password") suspend fun password(@Header("Authorization") authorization: String, @Body request: ChangePasswordRequest): Response<Envelope<kotlinx.serialization.json.JsonElement>>
    @POST("api/v1/members/me/withdraw") suspend fun withdraw(@Header("Authorization") authorization: String, @Body request: WithdrawRequest): Response<Envelope<kotlinx.serialization.json.JsonElement>>
    /** Back to the default image; 200 even when there was no photo. */
    @DELETE("api/v1/members/me/profile-image") suspend fun deleteProfileImage(@Header("Authorization") authorization: String): Response<Envelope<MyProfile>>
    /** Never saved: the defaults. */
    @GET("api/v1/members/me/notification-settings") suspend fun notificationSettings(@Header("Authorization") authorization: String): Response<Envelope<NotificationSettingsBody>>
    /** Replaces all of them; the reply is what was saved. */
    @PUT("api/v1/members/me/notification-settings")
    suspend fun updateNotificationSettings(@Header("Authorization") authorization: String, @Body request: NotificationSettingsBody): Response<Envelope<NotificationSettingsBody>>
    /** 푸시 토큰 등록 (FCM 토큰 갱신 또는 로그인 시 등록) */
    @PUT("api/v1/members/me/push-tokens")
    suspend fun registerPushToken(@Header("Authorization") authorization: String, @Body request: PushTokenRequest): Response<Envelope<kotlinx.serialization.json.JsonElement>>
    /** 푸시 토큰 해제 (로그아웃 시 호출) */
    @DELETE("api/v1/members/me/push-tokens")
    suspend fun unregisterPushToken(@Header("Authorization") authorization: String): Response<Envelope<kotlinx.serialization.json.JsonElement>>
}

/** On a Retrofit built on [uploadHttp], like the other multipart calls. One photo in part `image`; it replaces the old one. */
interface ProfileImageUploadApi {
    @Multipart @POST("api/v1/members/me/profile-image")
    suspend fun upload(@Header("Authorization") authorization: String, @Part image: MultipartBody.Part): Response<Envelope<MyProfile>>
}

/** The server's UploadPolicy.PROFILE_IMAGE: the activity photo types (JPG/PNG/WEBP), but only up to 5 MB. */
const val PROFILE_IMAGE_MAX_BYTES = 5L * 1024 * 1024

private val backendJson = Json { ignoreUnknownKeys = true }

/** Explicit construction only: the release binding goes through [serverSession]. */
fun backendRetrofit(baseUrl: String, client: OkHttpClient): Retrofit {
    val oneAttempt = client.singleAttempt()
    return Retrofit.Builder()
        .baseUrl(baseUrl)
        .callFactory { request -> (if (request.method == "GET") client else oneAttempt).newCall(request) }
        .addConverterFactory(backendJson.asConverterFactory("application/json".toMediaType()))
        .build()
}

/**
 * Sends a request exactly once: OkHttp would otherwise resend it itself after a connection failure, on a 408, after a
 * 307/308 redirect or on a 503 with Retry-After: 0, and the server may already have processed the first copy. 3xx and
 * 503 reach the caller as failures. The 503 follow-up has no client switch, so its trigger header is removed.
 */
internal fun OkHttpClient.singleAttempt() = newBuilder()
    .retryOnConnectionFailure(false)
    .followRedirects(false)
    .followSslRedirects(false)
    .authenticator(Authenticator.NONE)
    .addNetworkInterceptor { chain ->
        val response = chain.proceed(chain.request())
        if (response.code == 503) response.newBuilder().removeHeader("Retry-After").build() else response
    }
    .build()

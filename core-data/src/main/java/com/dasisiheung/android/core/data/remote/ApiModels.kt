package com.dasisiheung.android.core.data.remote

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/*
 * 백엔드 API(다시, 시흥 API v1) 요청·응답 모양. 서버 명세: <서버 주소>/swagger-ui/index.html
 * 열거형 값은 서버가 늘려도 앱이 깨지지 않게 문자열로 받고, 매퍼에서 앱 모델로 바꾼다.
 * 날짜는 문자열(yyyy-MM-dd, ISO-8601)로 받는다.
 */

/** 모든 응답의 겉 포장. 실패하면 [error]가 채워진다. */
@Serializable
data class ApiResult<T>(val success: Boolean = false, val data: T? = null, val error: ApiError? = null)

/** 데이터 없이 성공만 알리는 응답(`data`가 null). */
typealias VoidResult = ApiResult<JsonElement>

@Serializable
data class ApiError(val code: String? = null, val message: String? = null, val fieldErrors: List<FieldErrorDto>? = null)

@Serializable
data class FieldErrorDto(val field: String? = null, val reason: String? = null)

@Serializable
data class PageDto<T>(
    val content: List<T> = emptyList(),
    val page: Int = 0,
    val size: Int = 0,
    val totalElements: Long = 0,
    val totalPages: Int = 0,
    val hasNext: Boolean = false,
)

// ───── 인증 ─────

@Serializable data class SignupRequest(val email: String, val password: String, val name: String, val phone: String, val role: String)
@Serializable data class LoginRequest(val email: String, val password: String)
@Serializable data class RefreshTokenRequest(val refreshToken: String)

@Serializable
data class MemberSummaryDto(val id: Long, val email: String = "", val name: String = "", val role: String = "USER")

@Serializable
data class TokenDto(
    val tokenType: String = "Bearer",
    val accessToken: String,
    val accessTokenExpiresIn: Long = 0,
    val refreshToken: String,
    val refreshTokenExpiresIn: Long = 0,
    val member: MemberSummaryDto? = null,
)

// ───── 내 정보 ─────

@Serializable
data class MyProfileDto(
    val id: Long,
    val email: String = "",
    val name: String = "",
    val phone: String? = null,
    val role: String = "USER",
    val status: String = "ACTIVE",
    val createdAt: String? = null,
)

@Serializable data class UpdateProfileRequest(val name: String? = null, val phone: String? = null)
@Serializable data class ChangePasswordRequest(val currentPassword: String, val newPassword: String)
@Serializable data class WithdrawRequest(val password: String)

// ───── 공간 ─────

@Serializable
data class SpaceSummaryDto(
    val id: Long,
    val title: String = "",
    val region: String? = null,
    val address: String = "",
    val thumbnailUrl: String? = null,
    val dailyPrice: Int = 0,
    val areaSqm: Double = 0.0,
    val commercialTheme: String? = null,
    val activityTypes: List<String> = emptyList(),
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val maxCapacity: Int? = null,
    val priceNegotiable: Boolean = true,
    val favoriteCount: Int = 0,
    val reviewCount: Int = 0,
    val ratingAverage: Double = 0.0,
)

@Serializable data class SpacePhotoDto(val id: Long = 0, val url: String = "", val sortOrder: Int = 0)
@Serializable data class ProviderProfileDto(val id: Long, val name: String = "")

/** 제공자가 빌려주는 비품 한 줄(이름, 수량 1~999). */
@Serializable data class EquipmentDto(val name: String = "", val quantity: Int = 1)

@Serializable
data class SpaceDetailDto(
    val id: Long,
    val region: String? = null,
    val title: String = "",
    val description: String = "",
    val rules: String? = null,
    val address: String = "",
    val buildingName: String? = null,
    val unitNumber: String? = null,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val areaSqm: Double = 0.0,
    val buildingUse: String? = null,
    val commercialTheme: String? = null,
    val dailyPrice: Int = 0,
    val facilities: List<String> = emptyList(),
    val activityTypes: List<String> = emptyList(),
    val availableDates: List<String> = emptyList(),
    val photos: List<SpacePhotoDto> = emptyList(),
    val equipment: List<EquipmentDto> = emptyList(),
    val maxCapacity: Int? = null,
    val priceNegotiable: Boolean = true,
    val provider: ProviderProfileDto? = null,
    val favoriteCount: Int = 0,
    val reviewCount: Int = 0,
    val ratingAverage: Double = 0.0,
    val favorited: Boolean = false,
)

@Serializable data class FavoriteDto(val spaceId: Long, val favorited: Boolean, val favoriteCount: Int = 0)

@Serializable
data class ReviewDto(
    val id: Long,
    val spaceId: Long = 0,
    val spaceTitle: String = "",
    val applicationId: Long = 0,
    val reviewerName: String = "",
    val activityType: String? = null,
    val startDate: String? = null,
    val endDate: String? = null,
    val rating: Int = 0,
    val content: String = "",
    val reply: String? = null,
    val repliedAt: String? = null,
    val createdAt: String? = null,
    val updatedAt: String? = null,
)

@Serializable data class ReviewRequest(val rating: Int, val content: String)

// ───── 이용 신청 ─────

@Serializable
data class ApplicationSpaceDto(
    val id: Long,
    val title: String = "",
    val region: String? = null,
    val address: String = "",
    val thumbnailUrl: String? = null,
)

@Serializable data class ApplicantDto(val id: Long, val name: String = "")

@Serializable
data class PriceOfferDto(
    val id: Long = 0,
    val proposerSide: String = "APPLICANT",
    val proposerName: String = "",
    val amount: Int = 0,
    val message: String? = null,
    val acceptedAt: String? = null,
    val createdAt: String? = null,
)

@Serializable
data class ApplicationDto(
    val id: Long,
    val status: String = "PENDING",
    val statusReason: String? = null,
    val space: ApplicationSpaceDto? = null,
    val applicant: ApplicantDto? = null,
    val activityType: String? = null,
    val activityTitle: String = "",
    val plan: String = "",
    val headcount: Int = 1,
    val startDate: String,
    val endDate: String,
    val days: Int = 1,
    val listDailyPrice: Int = 0,
    val listTotalPrice: Int = 0,
    val totalPrice: Int = 0,
    val negotiationStatus: String = "NONE",
    /** 신청자 ↔ 제공자 1:1 대화 번호. 아직 없으면 null(POST /applications/{id}/conversation 으로 연다). */
    val conversationId: Long? = null,
    val pendingOfferAmount: Int? = null,
    val offers: List<PriceOfferDto> = emptyList(),
    val createdAt: String? = null,
    val decidedAt: String? = null,
)

@Serializable
data class ApplicationSummaryDto(
    val id: Long,
    val status: String = "PENDING",
    val spaceId: Long = 0,
    val spaceTitle: String = "",
    val thumbnailUrl: String? = null,
    val applicantName: String = "",
    val activityType: String? = null,
    val activityTitle: String = "",
    val startDate: String,
    val endDate: String,
    val totalPrice: Int = 0,
    val negotiationStatus: String = "NONE",
    val conversationId: Long? = null,
    val createdAt: String? = null,
)

@Serializable
data class ApplicationRequest(
    val spaceId: Long,
    val activityType: String,
    val activityTitle: String,
    val plan: String,
    val headcount: Int,
    val startDate: String,
    val endDate: String,
    val offerAmount: Int? = null,
    val offerMessage: String? = null,
)

@Serializable data class PriceOfferRequest(val amount: Int, val message: String? = null)
@Serializable data class CancelApplicationRequest(val reason: String? = null)

@Serializable
data class ActivityPhotoDto(
    val id: Long,
    val phase: String = "BEFORE",
    val uploaderSide: String = "APPLICANT",
    val uploaderName: String = "",
    val url: String = "",
    val createdAt: String? = null,
)

// ───── 대화 ─────

@Serializable data class CounterpartDto(val id: Long, val name: String = "", val role: String = "PROVIDER")

@Serializable
data class ConversationDto(
    val id: Long,
    val spaceId: Long = 0,
    val spaceTitle: String = "",
    val spaceThumbnailUrl: String? = null,
    val counterpart: CounterpartDto? = null,
    val lastMessagePreview: String? = null,
    val lastMessageAt: String? = null,
    val unreadCount: Long = 0,
    val myLastReadMessageId: Long? = null,
)

@Serializable
data class MessageDto(
    val id: Long,
    val conversationId: Long = 0,
    val senderId: Long = 0,
    val senderName: String = "",
    val mine: Boolean = false,
    val content: String = "",
    val createdAt: String? = null,
)

@Serializable data class MessageRequest(val content: String)
@Serializable data class ReadRequest(val lastMessageId: Long)
@Serializable data class UnreadCountDto(val count: Long = 0)

// ───── 커뮤니티 ─────

@Serializable data class AuthorDto(val id: Long = 0, val name: String = "", val role: String = "USER")

@Serializable
data class PostSummaryDto(
    val id: Long,
    val category: String = "QUESTION",
    val title: String = "",
    val author: AuthorDto? = null,
    val commentCount: Int = 0,
    val viewCount: Int = 0,
    val createdAt: String? = null,
)

@Serializable
data class PostDetailDto(
    val id: Long,
    val category: String = "QUESTION",
    val title: String = "",
    val content: String = "",
    val author: AuthorDto? = null,
    val commentCount: Int = 0,
    val viewCount: Int = 0,
    val mine: Boolean = false,
    val createdAt: String? = null,
    val updatedAt: String? = null,
)

@Serializable data class PostRequest(val category: String, val title: String, val content: String)

@Serializable
data class CommentDto(
    val id: Long,
    val postId: Long = 0,
    val author: AuthorDto? = null,
    val content: String = "",
    val createdAt: String? = null,
)

@Serializable data class CommentRequest(val content: String)

// ───── 신고 ─────

@Serializable
data class ReportDto(
    val id: Long,
    val targetType: String = "",
    val targetId: Long = 0,
    val reason: String = "",
    val detail: String? = null,
    val status: String = "PENDING",
    val createdAt: String? = null,
)

// ───── 선택지 ─────

@Serializable data class OptionItemDto(val code: String = "", val label: String = "")
@Serializable data class PingDto(val status: String = "", val serverTime: String? = null)

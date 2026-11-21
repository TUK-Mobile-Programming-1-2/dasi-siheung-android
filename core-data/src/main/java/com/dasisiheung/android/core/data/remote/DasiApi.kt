package com.dasisiheung.android.core.data.remote

import okhttp3.MultipartBody
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Multipart
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * 백엔드 REST API(`/api/v1`). 로그인이 필요한 요청에는 [AuthInterceptor]가 토큰을 붙인다.
 * 사용 위치: `Remote*Repository`. 오류 처리는 [ApiCall.call]이 한다.
 */
interface DasiApi {
    // ───── 인증 (토큰 없이) ─────
    @POST("api/v1/auth/signup") suspend fun signup(@Body body: SignupRequest): ApiResult<MemberSummaryDto>
    @POST("api/v1/auth/login") suspend fun login(@Body body: LoginRequest): ApiResult<TokenDto>
    @POST("api/v1/auth/logout") suspend fun logout(@Body body: RefreshTokenRequest): VoidResult

    // ───── 내 정보 ─────
    @GET("api/v1/members/me") suspend fun me(): ApiResult<MyProfileDto>
    @PATCH("api/v1/members/me") suspend fun updateMe(@Body body: UpdateProfileRequest): ApiResult<MyProfileDto>
    @PATCH("api/v1/members/me/password") suspend fun changePassword(@Body body: ChangePasswordRequest): VoidResult
    @POST("api/v1/members/me/withdraw") suspend fun withdraw(@Body body: WithdrawRequest): VoidResult

    // ───── 푸시(FCM) 기기 토큰 ─────
    /** 앱 시작·로그인 직후·토큰 갱신 때 호출. 같은 토큰을 반복해도 되고, 마지막 로그인 계정으로 옮겨진다. */
    @PUT("api/v1/members/me/push-tokens") suspend fun registerPushToken(@Body body: PushTokenRequest): VoidResult
    /** 로그아웃 전에 호출. 이미 없어도 200. */
    @DELETE("api/v1/members/me/push-tokens") suspend fun unregisterPushToken(@Query("token") token: String): VoidResult

    // ───── 공간 ─────
    @GET("api/v1/spaces")
    suspend fun spaces(
        @Query("region") region: String? = null,
        @Query("activityType") activityType: String? = null,
        @Query("minPrice") minPrice: Int? = null,
        @Query("maxPrice") maxPrice: Int? = null,
        @Query("facilities") facilities: List<String>? = null,
        @Query("keyword") keyword: String? = null,
        @Query("headcount") headcount: Int? = null,
        @Query("negotiableOnly") negotiableOnly: Boolean? = null,
        @Query("sort") sort: String? = null,
        @Query("page") page: Int = 0,
        @Query("size") size: Int = 20,
        @Query("startDate") startDate: String? = null,
        @Query("endDate") endDate: String? = null,
    ): ApiResult<PageDto<SpaceSummaryDto>>

    @GET("api/v1/spaces/{id}") suspend fun space(@Path("id") id: Long): ApiResult<SpaceDetailDto>

    @GET("api/v1/spaces/{id}/reviews")
    suspend fun spaceReviews(@Path("id") id: Long, @Query("page") page: Int = 0, @Query("size") size: Int = 100): ApiResult<PageDto<ReviewDto>>

    @PUT("api/v1/spaces/{id}/favorite") suspend fun favorite(@Path("id") id: Long): ApiResult<FavoriteDto>
    @DELETE("api/v1/spaces/{id}/favorite") suspend fun unfavorite(@Path("id") id: Long): ApiResult<FavoriteDto>
    @GET("api/v1/members/me/favorites")
    suspend fun myFavorites(@Query("page") page: Int = 0, @Query("size") size: Int = 100): ApiResult<PageDto<SpaceSummaryDto>>

    // ───── 이용 신청 ─────
    @POST("api/v1/applications") suspend fun apply(@Body body: ApplicationRequest): ApiResult<ApplicationDto>

    @GET("api/v1/applications")
    suspend fun myApplications(
        @Query("status") status: String? = null,
        @Query("page") page: Int = 0,
        @Query("size") size: Int = 100,
    ): ApiResult<PageDto<ApplicationSummaryDto>>

    @GET("api/v1/applications/{id}") suspend fun application(@Path("id") id: Long): ApiResult<ApplicationDto>
    @POST("api/v1/applications/{id}/cancel") suspend fun cancelApplication(@Path("id") id: Long, @Body body: CancelApplicationRequest): ApiResult<ApplicationDto>
    @POST("api/v1/applications/{id}/offers") suspend fun offer(@Path("id") id: Long, @Body body: PriceOfferRequest): ApiResult<ApplicationDto>
    @POST("api/v1/applications/{id}/offers/accept") suspend fun acceptOffer(@Path("id") id: Long): ApiResult<ApplicationDto>
    @POST("api/v1/applications/{id}/offers/reject") suspend fun rejectOffer(@Path("id") id: Long, @Body body: RejectOfferRequest = RejectOfferRequest()): ApiResult<ApplicationDto>
    @POST("api/v1/applications/{id}/conversation") suspend fun openApplicationConversation(@Path("id") id: Long): ApiResult<ConversationDto>
    @GET("api/v1/applications/{id}/activity-photos") suspend fun activityPhotos(@Path("id") id: Long): ApiResult<List<ActivityPhotoDto>>

    // ───── 후기 ─────
    @POST("api/v1/applications/{id}/review") suspend fun writeReview(@Path("id") applicationId: Long, @Body body: ReviewRequest): ApiResult<ReviewDto>
    @PUT("api/v1/reviews/{id}") suspend fun editReview(@Path("id") id: Long, @Body body: ReviewRequest): ApiResult<ReviewDto>
    @DELETE("api/v1/reviews/{id}") suspend fun deleteReview(@Path("id") id: Long): VoidResult
    @GET("api/v1/members/me/reviews")
    suspend fun myReviews(@Query("page") page: Int = 0, @Query("size") size: Int = 100): ApiResult<PageDto<ReviewDto>>

    // ───── 대화 ─────
    @GET("api/v1/conversations")
    suspend fun conversations(@Query("page") page: Int = 0, @Query("size") size: Int = 50): ApiResult<PageDto<ConversationDto>>

    /** 대화 한 건(대화방 5초 폴링용): 상대 읽음 위치·차단 여부를 목록 전체 없이 받는다. 참여자가 아니면 403. */
    @GET("api/v1/conversations/{id}") suspend fun conversation(@Path("id") id: Long): ApiResult<ConversationDto>

    @POST("api/v1/spaces/{spaceId}/conversations") suspend fun openConversation(@Path("spaceId") spaceId: Long): ApiResult<ConversationDto>

    @GET("api/v1/conversations/{id}/messages")
    suspend fun messages(
        @Path("id") id: Long,
        @Query("after") after: Long? = null,
        @Query("before") before: Long? = null,
        @Query("size") size: Int = 100,
    ): ApiResult<List<MessageDto>>

    @POST("api/v1/conversations/{id}/messages") suspend fun sendMessage(@Path("id") id: Long, @Body body: MessageRequest): ApiResult<MessageDto>
    @POST("api/v1/conversations/{id}/read") suspend fun markRead(@Path("id") id: Long, @Body body: ReadRequest): ApiResult<ConversationDto>
    @GET("api/v1/conversations/unread-count") suspend fun unreadCount(): ApiResult<UnreadCountDto>

    // ───── 커뮤니티 ─────
    @GET("api/v1/community/posts")
    suspend fun posts(
        @Query("category") category: String? = null,
        @Query("keyword") keyword: String? = null,
        @Query("page") page: Int = 0,
        @Query("size") size: Int = 20,
    ): ApiResult<PageDto<PostSummaryDto>>

    @GET("api/v1/community/posts/{id}") suspend fun post(@Path("id") id: Long): ApiResult<PostDetailDto>
    @POST("api/v1/community/posts") suspend fun writePost(@Body body: PostRequest): ApiResult<PostDetailDto>
    @PUT("api/v1/community/posts/{id}") suspend fun editPost(@Path("id") id: Long, @Body body: PostRequest): ApiResult<PostDetailDto>
    @DELETE("api/v1/community/posts/{id}") suspend fun deletePost(@Path("id") id: Long): VoidResult

    @GET("api/v1/community/posts/{id}/comments")
    suspend fun comments(@Path("id") id: Long, @Query("page") page: Int = 0, @Query("size") size: Int = 100): ApiResult<PageDto<CommentDto>>

    /** 글을 쓴 뒤 받은 글 번호로 사진을 올린다. 파트 이름은 files, 글당 최대 5장(JPG·PNG·WEBP 10MB). */
    @Multipart
    @POST("api/v1/community/posts/{id}/photos")
    suspend fun addPostPhotos(@Path("id") id: Long, @Part files: List<MultipartBody.Part>): ApiResult<List<PostPhotoDto>>
    @DELETE("api/v1/community/posts/{id}/photos/{photoId}") suspend fun deletePostPhoto(@Path("id") id: Long, @Path("photoId") photoId: Long): VoidResult

    @POST("api/v1/community/posts/{id}/comments") suspend fun writeComment(@Path("id") id: Long, @Body body: CommentRequest): ApiResult<CommentDto>
    /** 내 댓글만 고칠 수 있다(남의 댓글은 403 NOT_COMMENT_AUTHOR). */
    @PATCH("api/v1/community/comments/{commentId}") suspend fun editComment(@Path("commentId") commentId: Long, @Body body: CommentRequest): ApiResult<CommentDto>

    // ───── 차단 ─────
    /** 이미 차단했어도 200. */
    @PUT("api/v1/members/me/blocks/{memberId}") suspend fun block(@Path("memberId") memberId: Long): ApiResult<BlockedMemberDto>
    /** 차단하지 않았어도 200. */
    @DELETE("api/v1/members/me/blocks/{memberId}") suspend fun unblock(@Path("memberId") memberId: Long): VoidResult
    @GET("api/v1/members/me/blocks") suspend fun blocks(@Query("page") page: Int = 0, @Query("size") size: Int = 100): ApiResult<PageDto<BlockedMemberDto>>

    // ───── 신고 ─────
    @Multipart
    @POST("api/v1/reports")
    suspend fun report(@Part parts: List<MultipartBody.Part>): ApiResult<ReportDto>

    // ───── 알림 ─────
    @GET("api/v1/notifications")
    suspend fun notifications(
        @Query("unreadOnly") unreadOnly: Boolean? = null,
        @Query("page") page: Int = 0,
        @Query("size") size: Int = 50,
    ): ApiResult<PageDto<NotificationDto>>

    @GET("api/v1/notifications/unread-count")
    suspend fun unreadNotificationCount(): ApiResult<UnreadCountDto>

    @POST("api/v1/notifications/{notificationId}/read")
    suspend fun markNotificationRead(@Path("notificationId") notificationId: Long): ApiResult<NotificationDto>

    @POST("api/v1/notifications/read-all")
    suspend fun markAllNotificationsRead(): ApiResult<UnreadCountDto>

    // ───── 기타 ─────
    @GET("api/v1/system/ping") suspend fun ping(): ApiResult<PingDto>
}

package com.dasisiheung.android.core.data.common

import com.dasisiheung.android.core.data.remote.ActivityPhotoPhase
import kotlinx.coroutines.flow.StateFlow

/** 마이·계정 정보·프로필·휴대폰 번호(02 공통). 서버: GET·PATCH /api/v1/members/me 등. */
interface AccountRepository {
    val profile: StateFlow<MyProfile>
    /** Fetches the profile again if it comes from a server; screens call this on opening, so an offline start recovers. */
    suspend fun refresh() {}
    suspend fun updateProfile(nickname: String, intro: String)
    suspend fun requestPhoneCode(phone: String)
    suspend fun changePhone(phone: String, code: String)
    /** 서버 검증 실패는 [FieldErrorException]으로 던진다. */
    suspend fun changePassword(current: String, new: String)
    /** [password] is the current one: the server asks for it to confirm. Never stored. */
    suspend fun withdraw(password: String): WithdrawResult
    /** [SignOutOutcome.Done] only when the credentials were really cleared; otherwise [SignOutOutcome.Unavailable]. */
    suspend fun logout(): SignOutOutcome
}

interface NotificationSettingsRepository {
    val settings: StateFlow<NotificationSettings>
    suspend fun update(settings: NotificationSettings)
}

interface ChatRepository {
    /** 1:1 대화 목록(COM-06). */
    suspend fun conversations(): List<Conversation>
}

/** 공지·FAQ·1:1 문의·신고·차단(설정 하위 화면과 통합 신고 센터). */
interface SupportRepository {
    suspend fun notices(): List<Notice>
    /** One notice with its body, or null if it does not exist. */
    suspend fun notice(id: String): Notice? = notices().firstOrNull { it.id == id }
    suspend fun faqs(): List<Faq>
    suspend fun sendInquiry(type: String, content: String, photoCount: Int)
    fun reportReasons(kind: String): List<ReportReason>
    /** [reason] is [ReportReason.code]. */
    suspend fun report(target: ReportTarget, reason: String, detail: String)
    suspend fun myReports(): List<MyReport>
    suspend fun blockedUsers(): List<BlockedUser>
    suspend fun unblock(userId: String)
}

/** 전후 사진 기록(COM-04). */
interface PhotoRecordRepository {
    /** Uploads one phase in one request; [uris] are picked content URIs. It either all arrives or the call fails. */
    suspend fun upload(applicationId: String, phase: ActivityPhotoPhase, uris: List<String>)
}

package com.dasisiheung.android.core.data.common

import kotlinx.coroutines.flow.StateFlow

/** 마이·계정 정보·프로필·휴대폰 번호(02 공통). 서버: GET·PATCH /api/v1/members/me 등. */
interface AccountRepository {
    val profile: StateFlow<MyProfile>
    suspend fun updateProfile(nickname: String, intro: String)
    /** 프로필 사진을 바꾼다. [uri]는 사진 선택기가 준 주소. 서버 API가 없어 이 기기에만 저장한다. */
    suspend fun setProfilePhoto(uri: String)
    suspend fun requestPhoneCode(phone: String)
    suspend fun changePhone(phone: String, code: String)
    /** 서버 검증 실패는 [FieldErrorException]으로 던진다. */
    suspend fun changePassword(current: String, new: String)
    /** 서버가 비밀번호를 한 번 더 확인한다. 틀리면 [FieldErrorException]. */
    suspend fun withdraw(password: String): WithdrawResult
    suspend fun logout()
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
    suspend fun faqs(): List<Faq>
    suspend fun sendInquiry(type: String, content: String, photoCount: Int)
    fun reportReasons(kind: String): List<ReportReason>
    suspend fun report(target: ReportTarget, reason: String, detail: String)
    suspend fun myReports(): List<MyReport>
    suspend fun blockedUsers(): List<BlockedUser>
    suspend fun unblock(userId: String)
}

/** 전후 사진 기록(COM-04). */
interface PhotoRecordRepository {
    suspend fun save(applicationId: String, beforeCount: Int, afterCount: Int)
}

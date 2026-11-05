package com.dasisiheung.android.core.data.common

/** 계정 유형. 한 계정의 유형은 바꿀 수 없다(설정 > 계정 전환은 로그아웃 후 다른 계정 로그인). */
enum class AccountRole(val label: String) { CREATOR("창작자"), PROVIDER("제공자") }

data class MyProfile(
    val name: String,
    val nickname: String,
    val intro: String,
    val role: AccountRole,
    val loginId: String,
    val region: String,
    val joinedAt: String,
    val maskedPhone: String,
    /** 확정된 예약이 있으면 탈퇴할 수 없다. */
    val hasConfirmedReservation: Boolean,
    /** 프로필 사진. 서버에 프로필 사진 API가 없어 이 기기에만 저장된 파일 주소다. 없으면 이름 첫 글자를 보인다. */
    val photoUrl: String? = null,
)

/** 설정 > 알림. 서버에 저장하고 방해금지 시간도 서버가 지킨다. 시각은 0~24시. */
data class NotificationSettings(
    val push: Boolean = true,
    val chat: Boolean = true,
    val activity: Boolean = true,
    val favoriteSpace: Boolean = false,
    val marketing: Boolean = false,
    val dndEnabled: Boolean = true,
    val dndStartHour: Int = 22,
    val dndEndHour: Int = 8,
)

data class Conversation(
    val id: String,
    val title: String,
    val lastMessage: String,
    val time: String,
    val unread: Int,
    val counterpartRole: AccountRole,
    val context: String,
    val emoji: String,
    /** 사진이 없을 때 쓰는 자리 색(시작·끝). 실제 앱은 공간 대표 사진을 쓴다. */
    val placeholder: Pair<Long, Long>,
    /** 공간 대표 사진 주소. 없으면 '이미지 없음'. */
    val thumbnailUrl: String? = null,
)

data class Notice(val id: String, val tag: String, val title: String, val date: String, val body: List<String>)

data class Faq(val question: String, val answer: String)

enum class ReportStatus(val label: String) { REVIEWING("검토 중"), DONE("처리 완료") }

/**
 * 내가 접수한 신고 한 건. 위 다섯 칸은 목록 카드, 아래 칸은 상세 화면에 쓴다(없으면 빈 문자열).
 * [targetKind]는 공간·게시글·댓글·채팅, [targetTitle]은 신고한 대상의 제목, [reportedAt]은 접수 시각이다.
 */
data class MyReport(
    val id: String,
    val date: String,
    val title: String,
    val result: String,
    val status: ReportStatus,
    val targetKind: String = "",
    val targetTitle: String = "",
    val reason: String = "",
    val detail: String = "",
    val reportedAt: String = "",
)

data class BlockedUser(val id: String, val nickname: String, val blockedAt: String)

/** 신고 대상. 공간·게시글·채팅에서 통합 신고 센터로 들어온다. */
data class ReportTarget(val kind: String, val id: String, val title: String)

data class ReportReason(val title: String, val description: String)

/** 1:1 문의 유형. */
val InquiryTypes = listOf("신청·예약", "결제·환불", "계정", "공간 정보", "기타")

/** 탈퇴 결과. 확정된 예약이 있으면 [BlockedByReservation]. */
sealed interface WithdrawResult {
    data object Accepted : WithdrawResult
    data object BlockedByReservation : WithdrawResult
}

/** 서버 검증 오류(error.fieldErrors)를 화면에 그대로 보여 주기 위한 예외. */
class FieldErrorException(val field: String, override val message: String) : Exception(message)

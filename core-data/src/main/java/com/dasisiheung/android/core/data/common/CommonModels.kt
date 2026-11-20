package com.dasisiheung.android.core.data.common

/** 계정 유형. 한 계정의 유형은 바꿀 수 없다(설정 > 계정 전환은 로그아웃 후 다른 계정 로그인). */
enum class AccountRole(val label: String) { CREATOR("창작자"), PROVIDER("제공자") }

data class MyProfile(
    val name: String,
    val nickname: String,
    val intro: String,
    /** Role of the signed-in account; null while no authenticated session provides one (never defaulted to a role). */
    val role: AccountRole?,
    val loginId: String,
    val region: String,
    val joinedAt: String,
    val maskedPhone: String,
    /** 확정된 예약이 있으면 탈퇴할 수 없다. */
    val hasConfirmedReservation: Boolean,
    /** Public, non-expiring photo address; null shows the default image. */
    val photoUrl: String? = null,
) {
    override fun toString() = "MyProfile(role=$role, redacted=true)"
}

/** 설정 > 알림. release는 회원별로 서버에 저장한다(backend #53). 방해금지는 시작 포함·끝 미포함, 시작 > 끝이면 자정을 넘는다. 시각은 0~23시. */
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
    /** Null for a counterpart with no mobile role (ADMIN or a code added later): never defaulted to a role. */
    val counterpartRole: AccountRole?,
    val context: String,
    val emoji: String,
    /** 사진이 없을 때 쓰는 자리 색(시작·끝). 실제 앱은 공간 대표 사진을 쓴다. */
    val placeholder: Pair<Long, Long>,
    /** The counterpart's profile photo; null when there is none or they withdrew. */
    val counterpartPhotoUrl: String? = null,
    /** 신고·차단 대상인 대화 상대 회원 번호. 서버가 안 주면 null(신고·차단을 막고 안내한다). */
    val counterpartId: String? = null,
    /** 대화 중인 공간. 대화방 위쪽 배너에서 공간 상세로 간다. 모르면 null(배너를 숨긴다). */
    val spaceId: String? = null,
    val spaceThumbnailUrl: String? = null,
    /** 내가 차단한 상대인지(서버 차단 목록). */
    val blocked: Boolean = false,
    /** 상대가 마지막으로 읽은 메시지 번호. 한 번도 안 읽었으면 0(서버 규칙). */
    val counterpartLastReadMessageId: Long = 0L,
) {
    override fun toString() = "Conversation(id=$id, unread=$unread)" // names and messages stay out of logs
}

data class ChatMessage(
    val id: String,
    val conversationId: String = "",
    val senderId: Long? = null,
    val senderName: String? = null,
    val mine: Boolean = false,
    val content: String = "",
    val time: String = "",
    /** "2026.11.16". 날짜 구분선을 넣는 기준이다. 모르면 빈 문자열. */
    val date: String = "",
) {
    val text: String get() = content
    /** 상대가 읽은 내 메시지인지: 내 메시지 중 번호가 상대 읽음 위치 이하면 "읽음". */
    fun readBy(counterpartLastReadMessageId: Long): Boolean = mine && id.toLongOrNull()?.let { it > 0 && it <= counterpartLastReadMessageId } == true
    override fun toString() = "ChatMessage(id=$id, mine=$mine)"
}

data class Notice(val id: String, val tag: String, val title: String, val date: String, val body: List<String>)

data class Faq(val question: String, val answer: String, val id: Long = 0, val category: String? = null)

/** [DISMISSED] and [UNKNOWN] come from the server only: an unrecognised status has no label, so no badge claims one. */
enum class ReportStatus(val label: String) { REVIEWING("검토 중"), DONE("처리 완료"), DISMISSED("기각"), UNKNOWN("") }

/** [title] can name the reported person or a deleted space: it stays out of [toString]. */
data class MyReport(
    val id: String, val date: String, val title: String, val result: String, val status: ReportStatus,
    // 상세 화면용. 서버가 주지 않으면 빈 문자열. [detail]은 신고자가 쓴 글이라 toString에 넣지 않는다.
    val targetKind: String = "", val targetTitle: String = "", val reason: String = "", val detail: String = "", val reportedAt: String = "",
) {
    override fun toString() = "MyReport(id=$id, status=$status)"
}

data class BlockedUser(val id: String, val nickname: String, val blockedAt: String)

/** 신고 대상. 공간·게시글·채팅에서 통합 신고 센터로 들어온다. */
data class ReportTarget(val kind: String, val id: String, val title: String)

/** [code] is what the server receives; [title] is what the screen shows. */
data class ReportReason(val title: String, val description: String, val code: String = title)

/** 1:1 문의 유형. */
val InquiryTypes = listOf("신청·예약", "결제·환불", "계정", "공간 정보", "기타")

/** 탈퇴 결과. 확정된 예약이 있으면 [BlockedByReservation]. */
sealed interface WithdrawResult {
    data object Accepted : WithdrawResult
    data object BlockedByReservation : WithdrawResult
    /** The server refused the password: nothing was withdrawn. */
    data object WrongPassword : WithdrawResult
    /** No server/secure-session bridge is wired yet: nothing was withdrawn. */
    data object Unavailable : WithdrawResult
}

/** The account scope changed (sign-out, withdraw, another identity) while a write was in flight; nothing was applied. */
class StaleSessionException : Exception("account scope changed")

/** A server-backed action was requested but no real backend/session bridge exists yet; nothing was sent or saved. */
class PendingBackendException(override val message: String = "pending backend integration") : Exception(message)

/** 서버 검증 오류(error.fieldErrors)를 화면에 그대로 보여 주기 위한 예외. */
class FieldErrorException(val field: String, override val message: String) : Exception(message)

/** An inquiry already created for an identity; never recreate it just to retry attachments. */
data class InquiryReceipt(val id: Long, val scope: Long, val ownerId: Long? = null)

fun inquiryCategory(type: String): String = when (type) {
    "신청·예약", "APPLICATION" -> "APPLICATION"
    "결제·환불", "PAYMENT" -> "PAYMENT"
    "계정", "ACCOUNT" -> "ACCOUNT"
    "공간 정보", "SPACE" -> "SPACE"
    "기타", "ETC" -> "ETC"
    else -> throw IllegalArgumentException("unknown inquiry category")
}

/** 업로드된 이용 전·후 활동 사진 한 장. [url]은 10분 만료 서명 링크이므로 절대 toString이나 영구 저장소에 남기지 않는다. */
data class RecordedPhoto(
    val id: Long,
    val phase: com.dasisiheung.android.core.data.remote.ActivityPhotoPhase,
    val url: String,
    val uploaderName: String = "",
    val createdAt: String = "",
) {
    override fun toString() = "RecordedPhoto(id=$id, phase=$phase)"
}

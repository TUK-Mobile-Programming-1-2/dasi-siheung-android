package com.dasisiheung.android.core.data.remote

import com.dasisiheung.android.core.data.auth.AuthRepository
import com.dasisiheung.android.core.data.auth.SessionState
import com.dasisiheung.android.core.data.common.AccountRepository
import com.dasisiheung.android.core.data.common.AccountRole
import com.dasisiheung.android.core.data.common.BlockedUser
import com.dasisiheung.android.core.data.common.ChatRepository
import com.dasisiheung.android.core.data.common.Conversation
import com.dasisiheung.android.core.data.common.FakeSupportRepository
import com.dasisiheung.android.core.data.common.FieldErrorException
import com.dasisiheung.android.core.data.common.MyProfile
import com.dasisiheung.android.core.data.common.MyReport
import com.dasisiheung.android.core.data.common.Notice
import com.dasisiheung.android.core.data.common.Faq
import com.dasisiheung.android.core.data.common.ReportReason
import com.dasisiheung.android.core.data.common.ReportStatus
import com.dasisiheung.android.core.data.common.ReportTarget
import com.dasisiheung.android.core.data.common.SupportRepository
import com.dasisiheung.android.core.data.common.WithdrawResult
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.io.File
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import okhttp3.MultipartBody
import java.time.LocalDate

/*
 * 02 공통 — 서버 연결 저장소.
 * 서버에 API가 있는 것: 내 정보·비밀번호·탈퇴·로그아웃, 대화 목록, 신고 접수.
 * 서버에 API가 없는 것(공지·FAQ·1:1 문의·차단·내 신고 내역·알림 설정·전후 사진 기록)은
 * 기존 모의 구현을 그대로 쓴다. 서버가 만들어지면 여기서 바꾼다.
 */

private val serverRoles = mapOf("USER" to AccountRole.CREATOR, "PROVIDER" to AccountRole.PROVIDER)

internal fun String.toAccountRole(): AccountRole = serverRoles[this] ?: AccountRole.CREATOR

private fun maskPhone(phone: String?): String {
    val d = phone.orEmpty().filter(Char::isDigit)
    return if (d.length >= 8) "${d.take(3)}-****-${d.takeLast(4)}" else ""
}

private const val MAX_PHOTO_PX = 512

private val EMPTY_PROFILE = MyProfile("", "", "", AccountRole.CREATOR, "", "시흥", "", "", false)

class RemoteAccountRepository(
    private val api: DasiApi,
    private val auth: AuthRepository,
    private val context: Context,
) : AccountRepository {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val state = MutableStateFlow(EMPTY_PROFILE)
    override val profile: StateFlow<MyProfile> = state.asStateFlow()

    init {
        // 로그인하면 내 정보를 불러오고, 로그아웃하면 비운다.
        scope.launch {
            auth.session.collectLatest { s ->
                when (s) {
                    is SessionState.LoggedIn -> runCatching { refresh() }
                    else -> state.value = EMPTY_PROFILE
                }
            }
        }
    }

    private suspend fun refresh() {
        val me = ApiCall.call { api.me() }
        // 확정된 예약(이용 마지막 날이 지나지 않은 승인 건)이 있으면 탈퇴할 수 없다.
        val today = LocalDate.now()
        val hasReservation = runCatching {
            ApiCall.call { api.myApplications(status = "APPROVED", size = 100) }.content.any { (it.endDate.toDate() ?: today) >= today }
        }.getOrDefault(false)
        state.value = MyProfile(
            name = me.name,
            nickname = me.name,
            intro = "",
            role = me.role.toAccountRole(),
            loginId = me.email,
            region = "시흥",
            joinedAt = me.createdAt.dotDate(),
            maskedPhone = maskPhone(me.phone),
            hasConfirmedReservation = hasReservation,
            photoUrl = savedPhoto(me.id),
        )
    }

    // ───── 프로필 사진(서버 API 없음 → 이 기기에만 저장) ─────

    private fun photoDir() = File(context.filesDir, "profile-photo").apply { mkdirs() }

    /** 회원별로 가장 최근에 저장한 사진 파일 주소. 없으면 null. */
    private fun savedPhoto(memberId: Long): String? =
        photoDir().listFiles { f -> f.name.startsWith("$memberId-") }?.maxByOrNull { it.lastModified() }?.let { Uri.fromFile(it).toString() }

    /** 고른 사진을 512px 안으로 줄여 JPEG로 저장한다. 파일 이름이 매번 달라서 이미지 캐시가 옛 사진을 붙들지 않는다. */
    override suspend fun setProfilePhoto(uri: String) {
        val memberId = (auth.session.value as? SessionState.LoggedIn)?.memberId ?: error("로그인이 필요해요")
        val file = withContext(Dispatchers.IO) {
            val source = ImageDecoder.createSource(context.contentResolver, Uri.parse(uri))
            val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val longest = maxOf(info.size.width, info.size.height)
                if (longest > MAX_PHOTO_PX) {
                    val scale = MAX_PHOTO_PX.toFloat() / longest
                    decoder.setTargetSize((info.size.width * scale).toInt().coerceAtLeast(1), (info.size.height * scale).toInt().coerceAtLeast(1))
                }
            }
            val out = File(photoDir(), "$memberId-${System.currentTimeMillis()}.jpg")
            out.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }
            photoDir().listFiles { f -> f.name.startsWith("$memberId-") && f != out }?.forEach { it.delete() }
            out
        }
        state.update { it.copy(photoUrl = Uri.fromFile(file).toString()) }
    }

    /** 서버에는 소개글이 없어 닉네임(이름)만 저장한다. */
    override suspend fun updateProfile(nickname: String, intro: String) {
        ApiCall.call { api.updateMe(UpdateProfileRequest(name = nickname.trim())) }
        refresh()
    }

    /** 서버에 휴대폰 인증번호 API가 없어 아무것도 보내지 않는다. */
    override suspend fun requestPhoneCode(phone: String) = Unit

    /** 서버에 인증번호 확인이 없어 [code]는 쓰지 않고 번호만 바꾼다. */
    override suspend fun changePhone(phone: String, code: String) {
        try {
            ApiCall.call { api.updateMe(UpdateProfileRequest(phone = phone)) }
        } catch (e: ApiException) {
            throw FieldErrorException(e.fieldErrors.firstOrNull()?.field ?: "phone", e.fieldErrors.firstOrNull()?.reason ?: e.message)
        }
        refresh()
    }

    override suspend fun changePassword(current: String, new: String) {
        try {
            ApiCall.callUnit { api.changePassword(ChangePasswordRequest(current, new)) }
        } catch (e: ApiException) {
            val first = e.fieldErrors.firstOrNull()
            throw FieldErrorException(first?.field ?: "currentPassword", first?.reason ?: e.message)
        }
    }

    override suspend fun withdraw(password: String): WithdrawResult {
        if (state.value.hasConfirmedReservation) return WithdrawResult.BlockedByReservation
        try {
            ApiCall.callUnit { api.withdraw(WithdrawRequest(password)) }
        } catch (e: ApiException) {
            // 규격: 비밀번호가 틀리면 400 PASSWORD_MISMATCH. 예약 때문에 못 하는 경우는 규격에 없어, 위에서 앱이 미리 막는다.
            throw FieldErrorException("password", e.fieldErrors.firstOrNull()?.reason ?: e.message)
        }
        auth.clearLocal()
        return WithdrawResult.Accepted
    }

    override suspend fun logout() = auth.logout()
}

/** 내 대화 목록(COM-06). 서버: GET /api/v1/conversations. */
class RemoteChatRepository(private val api: DasiApi, private val badge: UnreadBadge) : ChatRepository {
    override suspend fun conversations(): List<Conversation> {
        val list = ApiCall.call { api.conversations(size = 100) }.content
        // 목록을 받을 때마다 하단 탭 배지의 합계도 맞춘다.
        badge.set(list.sumOf { it.unreadCount }.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
        return list.map { it.toConversation() }
    }
}

internal fun ConversationDto.toConversation(): Conversation = Conversation(
    id = id.toString(),
    title = counterpart?.name?.takeIf { it.isNotBlank() } ?: spaceTitle,
    lastMessage = lastMessagePreview.orEmpty(),
    time = lastMessageAt.chatTimeLabel(),
    unread = unreadCount.toInt(),
    counterpartRole = (counterpart?.role ?: "PROVIDER").toAccountRole(),
    context = spaceTitle,
    emoji = "🏬",
    placeholder = 0xFFF7D9C2 to 0xFFE7A47C,
    thumbnailUrl = ImageUrls.resolve(spaceThumbnailUrl),
)

/** 이 기기에서 접수한 신고 한 건. 서버에 '내 신고 목록' API가 없어 접수할 때 기기에 적어 둔다. */
@Serializable
internal data class StoredReport(
    val id: String,
    val date: String,
    val title: String,
    val kind: String = "",
    val targetTitle: String = "",
    val reason: String = "",
    val detail: String = "",
    val time: String = "",
)

/** 접수한 신고를 회원별로 SharedPreferences에 적어 둔다(최근 50건). 다른 계정으로 로그인하면 그 계정 것만 보인다. */
internal class ReportLog(context: Context, private val auth: AuthRepository) {
    private val prefs = context.getSharedPreferences("report-log", Context.MODE_PRIVATE)
    private val serializer = ListSerializer(StoredReport.serializer())

    private fun key(): String? = (auth.session.value as? SessionState.LoggedIn)?.memberId?.let { "reports-$it" }

    fun list(): List<StoredReport> {
        val raw = prefs.getString(key() ?: return emptyList(), null) ?: return emptyList()
        return runCatching { ApiJson.decodeFromString(serializer, raw) }.getOrDefault(emptyList())
    }

    fun add(report: StoredReport) {
        val k = key() ?: return
        val next = (listOf(report) + list().filterNot { it.id == report.id }).take(50)
        prefs.edit().putString(k, ApiJson.encodeToString(serializer, next)).apply()
    }
}

/**
 * 공지·FAQ·1:1 문의·차단은 서버 API가 없어 모의 구현을 쓰고, 신고 접수만 서버(POST /api/v1/reports)로 보낸다.
 * 신고 사유는 서버가 정한 6가지다([REASONS]). 서버에 내 신고 목록 API가 없어서, 내 신고 내역은
 * 이 기기에서 접수한 신고만 보인다(처리 결과는 알 수 없어 '접수됨'으로 둔다).
 */
class RemoteSupportRepository(
    private val api: DasiApi,
    auth: AuthRepository,
    context: Context,
    private val fake: SupportRepository = FakeSupportRepository(),
) : SupportRepository {
    private val log = ReportLog(context, auth)

    override suspend fun notices(): List<Notice> = fake.notices()
    override suspend fun faqs(): List<Faq> = fake.faqs()
    override suspend fun sendInquiry(type: String, content: String, photoCount: Int) = fake.sendInquiry(type, content, photoCount)
    override suspend fun myReports(): List<MyReport> = log.list().map {
        MyReport(
            it.id, it.date, it.title, "접수됐어요. 관리자가 확인하고 있어요.", ReportStatus.REVIEWING,
            targetKind = it.kind, targetTitle = it.targetTitle, reason = it.reason, detail = it.detail, reportedAt = it.time,
        )
    }
    override suspend fun blockedUsers(): List<BlockedUser> = fake.blockedUsers()
    override suspend fun unblock(userId: String) = fake.unblock(userId)

    override fun reportReasons(kind: String): List<ReportReason> = REASONS.map { ReportReason(it.label, it.hint) }

    override suspend fun report(target: ReportTarget, reason: String, detail: String) {
        val code = REASONS.firstOrNull { it.label == reason }?.code ?: "OTHER"
        val (type, id) = when (target.kind) {
            "space" -> "SPACE" to target.id.toLong()
            "post" -> "POST" to target.id.toLong()
            "comment" -> "COMMENT" to target.id.toLong()
            // 채팅 신고는 대화 상대(회원)를 신고하는 것이다.
            else -> "MEMBER" to counterpartId(target.id)
        }
        val parts = buildList {
            add(MultipartBody.Part.createFormData("targetType", type))
            add(MultipartBody.Part.createFormData("targetId", id.toString()))
            add(MultipartBody.Part.createFormData("reason", code))
            if (detail.isNotBlank()) add(MultipartBody.Part.createFormData("detail", detail.trim()))
        }
        val sent = ApiCall.call { api.report(parts) }
        val kind = when (target.kind) { "space" -> "공간"; "post" -> "게시글"; "comment" -> "댓글"; else -> "채팅" }
        val time = sent.createdAt.toDateTime()?.let { "%d.%02d.%02d %02d:%02d".format(it.year, it.monthValue, it.dayOfMonth, it.hour, it.minute) }.orEmpty()
        log.add(StoredReport(sent.id.toString(), sent.createdAt.dotDate(), "$kind · $reason", kind, target.title, reason, detail.trim(), time))
    }

    private suspend fun counterpartId(ref: String): Long {
        val conversation = if (ref.startsWith("space-")) {
            ApiCall.call { api.openConversation(ref.removePrefix("space-").toLong()) }
        } else if (ref.startsWith("application-")) {
            ApiCall.call { api.openApplicationConversation(ref.removePrefix("application-").toLong()) }
        } else {
            ApiCall.call { api.conversations(size = 100) }.content.first { it.id.toString() == ref }
        }
        return checkNotNull(conversation.counterpart) { "counterpart" }.id
    }

    private class Reason(val code: String, val label: String, val hint: String)

    private companion object {
        val REASONS = listOf(
            Reason("FRAUD", "사기 · 권한 없는 공간", "공간을 빌려줄 권한이 없는데 모집하고 있어요"),
            Reason("FALSE_INFORMATION", "허위 정보", "사진·가격·시설 정보가 실제와 달라요"),
            Reason("ABUSIVE", "욕설 · 비방", "욕설이나 비방, 괴롭힘이 있어요"),
            Reason("SPAM", "광고 · 도배", "광고나 반복 게시로 방해돼요"),
            Reason("INAPPROPRIATE", "부적절한 내용", "불법이거나 불쾌한 내용이에요"),
            Reason("OTHER", "기타", "위 사유에 해당하지 않아요"),
        )
    }
}

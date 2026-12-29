package com.dasisiheung.android.core.data.common

import com.dasisiheung.android.core.data.remote.ActivityPhotoPhase
import com.dasisiheung.android.core.data.remote.InquiryResponse
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/*
 * FIXTURE (debug source set: absent from release builds): 02 공통 화면용 모의 저장소. 문구와 데이터는 Figma 시안 예시다.
 * 서버 계약이 확정되면 같은 인터페이스의 실제 구현으로 바꾼다(DI 바인딩만 교체).
 */

private const val FAKE_LATENCY = 400L

/**
 * FIXTURE (debug preview only). Identity comes from the injected [session]: the role picks the fixture account and
 * every edit is tagged with the session snapshot's scope. After sign-out, withdraw or another
 * identity the old edits are not shown, the profile is blank while signed out, and a write that was in flight in the
 * old scope fails with [StaleSessionException] instead of landing in the new one.
 */
class FakeAccountRepository(private val session: AuthenticatedSession) : AccountRepository {
    override val supportsPhoneChange: Boolean = true

    private data class Edits(val scope: Long, val nickname: String? = null, val intro: String? = null, val maskedPhone: String? = null, val photoUrl: String? = null)

    private val edits = MutableStateFlow(Edits(scope = -1))

    // One snapshot emission carries role AND scope, so a collector can never see a new role with the old identity's edits.
    override val profile: StateFlow<MyProfile> = combineState(session.snapshot, edits) { snap, e ->
        val role = snap.role ?: return@combineState blankProfile(null)
        val base = fixtureAccount(role)
        val live = e.takeIf { it.scope == snap.scope }
        base.copy(
            nickname = live?.nickname ?: base.nickname, intro = live?.intro ?: base.intro, maskedPhone = live?.maskedPhone ?: base.maskedPhone,
            photoUrl = live?.photoUrl,
        )
    }

    private fun fixtureAccount(role: AccountRole) = MyProfile(
        name = "홍길동",
        nickname = if (role == AccountRole.CREATOR) "시흥 창작자 홍길동" else "시흥 공간 제공자 홍길동",
        intro = "배곧에서 핸드메이드 소품을 만들어요",
        role = role,
        loginId = if (role == AccountRole.CREATOR) "creator_siheung" else "provider_siheung",
        region = "시흥",
        joinedAt = "2026.10.01",
        maskedPhone = "010-****-4321",
        hasConfirmedReservation = false,
    )

    /**
     * Captures the identity up front, waits the fixture latency, and applies the edit only if that exact identity is
     * still current. Edits are scope-tagged, so even a write racing the final check is invisible to another identity.
     */
    private suspend fun scoped(apply: (Edits) -> Edits) {
        val snap = session.snapshot.value
        if (snap.role == null) throw StaleSessionException()
        delay(FAKE_LATENCY)
        if (session.snapshot.value != snap) throw StaleSessionException()
        edits.update { apply(if (it.scope == snap.scope) it else Edits(snap.scope)) }
    }

    override suspend fun updateProfile(nickname: String, intro: String) = scoped { it.copy(nickname = nickname, intro = intro) }

    /** The fixture has no server: the picked URI itself stands in for the photo address. */
    override suspend fun changeProfilePhoto(uri: String) = scoped { it.copy(photoUrl = uri) }

    override suspend fun removeProfilePhoto() = scoped { it.copy(photoUrl = null) }

    override suspend fun requestPhoneCode(phone: String) = scoped { it }

    override suspend fun changePhone(phone: String, code: String) {
        if (code.length != 6) { delay(FAKE_LATENCY); throw FieldErrorException("code", "인증번호 6자리를 확인해 주세요") }
        scoped { it.copy(maskedPhone = "${phone.take(3)}-****-${phone.takeLast(4)}") }
    }

    override suspend fun changePassword(current: String, new: String) {
        val loginId = profile.value.loginId
        scoped { it }
        // 비밀번호 규칙은 서버가 검사한다. 모의 구현은 아이디와 같은 경우만 막는다.
        if (new == loginId) throw FieldErrorException("newPassword", "아이디와 다른 비밀번호를 써 주세요")
    }

    override suspend fun withdraw(password: String): WithdrawResult {
        val snap = session.snapshot.value
        if (snap.role == null) throw StaleSessionException()
        delay(FAKE_LATENCY)
        // The withdrawn fixture account's session ends, but only if it is still that same identity.
        return if (session.signOut(snap) == SignOutOutcome.Done) WithdrawResult.Accepted else throw StaleSessionException()
    }

    override suspend fun logout(): SignOutOutcome {
        val snap = session.snapshot.value
        if (snap.role == null) return SignOutOutcome.Stale
        delay(FAKE_LATENCY)
        return session.signOut(snap) // compare-and-clear: a newer identity is never signed out by this old request
    }
}

class FakeNotificationSettingsRepository : NotificationSettingsRepository {
    private val state = MutableStateFlow(NotificationSettings())
    override val settings: StateFlow<NotificationSettings> = state.asStateFlow()
    override suspend fun update(settings: NotificationSettings) {
        state.value = settings
    }
}

class FakeChatRepository : ChatRepository {
    private val fakeMessages = mutableListOf(
        ChatMessage("1", "c1", 101L, "배곧 아브뉴프랑 제공자", false, "안녕하세요! 팝업 공간 신청 문의드립니다.", "10:30"),
        ChatMessage("2", "c1", 100L, "나", true, "네 안녕하세요! 빔 프로젝터 사용 가능한가요?", "10:32"),
        ChatMessage("3", "c1", 101L, "배곧 아브뉴프랑 제공자", false, "네, 프로젝터 포함 조건 좋아요! 합의안에 동의할게요.", "10:35"),
    )

    override suspend fun conversations(): List<Conversation> {
        delay(FAKE_LATENCY)
        return listOf(
            Conversation("c1", "배곧 아브뉴프랑 제공자", "네, 프로젝터 포함 조건 좋아요! 합의안에 동의할게요.", "10:35", 2,
                AccountRole.PROVIDER, "배곧 아브뉴프랑 팝업A", "🏬", 0xFFF7D9C2 to 0xFFE7A47C, counterpartLastReadMessageId = 2L),
            Conversation("c2", "오이도 빨강등대 스튜디오", "이용 신청서 검토 완료되었습니다. 승인 처리합니다.", "어제", 0,
                AccountRole.PROVIDER, "오이도 바다뷰 2층", "🌊", 0xFFC9DEF2 to 0xFF7AA6D3),
            Conversation("c3", "정왕역 공방 갤러리 제공자", "토요일 오후 4시간 대관 가능해요. 테이블 6개 있어요.", "월요일", 0,
                AccountRole.PROVIDER, "정왕역 인근 공방 갤러리", "🎨", 0xFFD7E8DA to 0xFF93BFA0),
            Conversation("c4", "거북섬 마리나 스튜디오", "요금은 협의 가능해요. 희망 금액을 신청서에 적어 주세요.", "10.12", 0,
                AccountRole.PROVIDER, "거북섬 마리나 선셋 스튜디오", "🌅", 0xFFC9DEF2 to 0xFF7AA6D3),
            Conversation("c5", "조명공방", "주말 대여 가능해요. 직접 수령 부탁드려요.", "10.10", 0,
                AccountRole.CREATOR, "거래·대여 · LED 레일등 세트", "💡", 0xFFF3E3B5 to 0xFFD6B25C),
        ).mapIndexed { i, c -> c.copy(counterpartId = "${101 + i}", spaceId = "s${i + 1}").let { it.copy(blocked = it.counterpartId in blockedIds) } }
    }

    private val blockedIds = mutableSetOf<String>()

    override suspend fun block(conversation: Conversation) {
        blockedIds += conversation.counterpartId ?: throw PendingBackendException("no counterpart")
    }

    override suspend fun conversation(id: String): Conversation? = conversations().firstOrNull { it.id == id }

    override suspend fun messages(conversationId: String, after: Long?, before: Long?, size: Int?): List<ChatMessage> {
        delay(FAKE_LATENCY)
        val room = fakeMessages.filter { it.conversationId == conversationId }
        // 서버와 같이: before면 그보다 앞의 마지막 size건, 아니면 최근 size건(오래된 순).
        if (before == null) return room.takeLast(size ?: 50)
        return room.filter { (it.id.toLongOrNull() ?: 0L) < before }.takeLast(size ?: 50)
    }

    override suspend fun sendMessage(conversationId: String, content: String): ChatMessage {
        delay(FAKE_LATENCY)
        val msg = ChatMessage("${fakeMessages.size + 1}", conversationId, 100L, "나", true, content, "방금")
        fakeMessages.add(msg)
        return msg
    }

    override suspend fun markRead(conversationId: String, lastMessageId: Long) = Unit
    /** 미리보기 빌드도 알림 답장 뒤 읽음 처리가 실패하지 않게 둔다(세션 검사는 서버 저장소에만 있다). */
    override suspend fun markRead(conversationId: String, lastMessageId: Long, origin: SessionSnapshot) = markRead(conversationId, lastMessageId)

    override suspend fun openForApplication(applicationId: String): Conversation = conversations().first()

    override suspend fun openForSpace(spaceId: Long): Conversation = conversations().first()
}

class FakeSupportRepository : SupportRepository {
    private val blocked = MutableStateFlow<List<BlockedUser>>(emptyList())
    private val previewInquiries = listOf(
        InquiryResponse(id = 3, category = "APPLICATION", content = "시연용 문의 · 예약 가능 날짜가 궁금해요.",
            status = "WAITING", createdAt = "2026-11-19T12:00:00"),
        InquiryResponse(id = 2, category = "ACCOUNT", content = "시연용 문의 · 연락처를 변경하고 싶어요.",
            status = "ANSWERED", createdAt = "2026-11-18T09:00:00", answeredAt = "2026-11-18T12:00:00",
            answer = "마이 > 설정에서 연락처를 변경할 수 있어요."),
    )

    override suspend fun notices(): List<Notice> {
        delay(FAKE_LATENCY)
        return listOf(
            Notice("n1", "안내", "11월 정기 점검 (11.05 02:00~04:00)", "2026.10.20", listOf(
                "11월 5일(목) 새벽 2시부터 4시까지 서버 점검이 있어요.",
                "점검 중에는 앱 접속과 채팅이 잠시 멈춰요. 진행 중인 신청과 예약 내역은 그대로 유지돼요.",
            )),
            Notice("n2", "신규", "예약 가능 날짜 캘린더가 생겼어요", "2026.10.14", listOf(
                "공간 상세에서 예약 가능한 날짜를 달력으로 바로 볼 수 있어요.",
                "회색 날짜는 이미 예약이 확정된 날이라 신청할 수 없어요.",
            )),
            Notice("n3", "정책", "위치기반서비스 이용약관 개정 안내", "2026.10.01", listOf(
                "위치정보를 서버에 저장하지 않는다는 내용을 약관에 명확히 넣었어요.",
                "개정 약관은 설정 > 위치기반서비스 이용약관에서 볼 수 있어요.",
            )),
            Notice("n4", "이벤트", "첫 팝업 신청 수수료 무료", "2026.09.25", listOf(
                "12월 31일까지 처음 승인된 신청 1건은 수수료가 없어요.",
                "혜택은 승인 시점에 자동으로 적용돼요.",
            )),
        )
    }

    override suspend fun faqs(): List<Faq> {
        delay(FAKE_LATENCY)
        return listOf(
            Faq("신청 후 언제 확정되나요?", "제공자가 승인하는 순간 확정돼요. 같은 기간에 겹치는 다른 신청은 자동으로 취소돼요."),
            Faq("취소는 언제까지 할 수 있나요?", "승인 전에는 언제든 취소할 수 있어요. 확정된 예약은 이용 3일 전까지 무료로 취소되고, 그 뒤에는 제공자와 협의해요."),
            Faq("가격 협의는 어떻게 하나요?", "공간 상세에서 제공자에게 채팅으로 문의하면 대화방에서 제공자가 가격을 제안할 수 있어요."),
            Faq("후기는 언제 쓸 수 있나요?", "제공자가 이용 완료를 확인한 뒤 14일 안에 내 활동 > 신청 내역에서 쓸 수 있어요."),
            Faq("제공자와 창작자 계정을 같이 쓸 수 있나요?", "계정은 유형별로 따로 만들어요. 설정 > 계정 전환에서 다른 유형의 계정으로 로그인해 쓸 수 있어요."),
        )
    }

    override suspend fun createInquiry(type: String, content: String, photoUris: List<String>): InquiryReceipt {
        delay(FAKE_LATENCY)
        return InquiryReceipt(1L, 0L, 1L)
    }
    override suspend fun uploadInquiryPhotos(receipt: InquiryReceipt, photoUris: List<String>) = delay(FAKE_LATENCY)

    override suspend fun myInquiries(): List<InquiryResponse> {
        delay(FAKE_LATENCY)
        return previewInquiries
    }

    override suspend fun inquiry(id: Long): InquiryResponse? {
        delay(FAKE_LATENCY)
        return previewInquiries.firstOrNull { it.id == id }
    }

    override fun reportReasons(kind: String): List<ReportReason> = listOf(
        ReportReason("허위 매물·비품 정보 불일치", "사진·비품 정보가 실제와 달라요"),
        ReportReason("불법·부적절한 이용 안내", "허가되지 않은 용도나 위험한 이용을 유도해요"),
        ReportReason("기타", "위 사유에 해당하지 않아요"),
    )

    override suspend fun report(target: ReportTarget, reason: String, detail: String) = delay(FAKE_LATENCY)

    override suspend fun myReports(): List<MyReport> {
        delay(FAKE_LATENCY)
        return listOf(
            MyReport("r1", "2026.10.17", "게시글 · 외부 결제를 유도하는 거래", "신고한 게시글이 삭제되고 작성자에게 경고가 갔어요.", ReportStatus.DONE),
            MyReport("r2", "2026.10.09", "채팅 · 욕설·비방", "관리자가 확인하고 있어요. 결과는 알림으로 알려 드려요.", ReportStatus.REVIEWING),
        )
    }

    override suspend fun blockedUsers(): List<BlockedUser> {
        delay(FAKE_LATENCY)
        return blocked.value
    }

    override suspend fun unblock(userId: String) {
        delay(FAKE_LATENCY)
        blocked.update { list -> list.filterNot { it.id == userId } }
    }
}

class FakePhotoRecordRepository : PhotoRecordRepository {
    private var nextId = 1L
    private val stored = mutableMapOf<String, MutableList<RecordedPhoto>>()

    override suspend fun upload(applicationId: String, phase: ActivityPhotoPhase, uris: List<String>) {
        delay(FAKE_LATENCY)
        val bucket = stored.getOrPut(applicationId) { mutableListOf() }
        uris.forEach { uri ->
            bucket += RecordedPhoto(id = nextId++, phase = phase, url = uri, uploaderName = "홍길동", createdAt = "2026.11.01")
        }
    }

    override suspend fun list(applicationId: String): List<RecordedPhoto> {
        delay(FAKE_LATENCY)
        return stored[applicationId].orEmpty().toList()
    }

    override suspend fun delete(applicationId: String, photoId: Long) {
        delay(FAKE_LATENCY)
        stored[applicationId]?.removeAll { it.id == photoId }
    }
}

/** FIXTURE (debug preview only): a session with a chosen role. It holds no credentials and talks to no server. */
class FixtureAuthenticatedSession(initial: AccountRole?) : AuthenticatedSession {
    private val state = MutableStateFlow(SessionSnapshot(initial, 0L, memberId = if (initial == null) null else 1L))
    override val snapshot: StateFlow<SessionSnapshot> = state.asStateFlow()

    /** Choosing an account in the preview is always a new identity, even for the same role. One atomic update. */
    fun setRole(role: AccountRole?) { state.update { SessionSnapshot(role, it.scope + 1, memberId = if (role == null) null else 1L) } }

    override suspend fun signOut(expected: SessionSnapshot): SignOutOutcome {
        while (true) {
            val current = state.value
            if (current != expected || current.role == null) return SignOutOutcome.Stale
            if (state.compareAndSet(current, SessionSnapshot(null, current.scope + 1))) return SignOutOutcome.Done
        }
    }
}

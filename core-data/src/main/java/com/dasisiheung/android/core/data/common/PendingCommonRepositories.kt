package com.dasisiheung.android.core.data.common

import com.dasisiheung.android.core.data.remote.ActivityPhotoPhase
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/*
 * PENDING: production default for the 02 common repositories until the matching backend contracts and the secure
 * session store are wired. Reads return empty/blank values (the screens already render empty/failed states) and every
 * write throws [PendingBackendException]: nothing is saved, sent, or claimed as done. No fake account is created.
 */

internal fun blankProfile(role: AccountRole?) = MyProfile(
    name = "", nickname = "", intro = "", role = role, loginId = "", region = "", joinedAt = "", maskedPhone = "",
    hasConfirmedReservation = false,
)

/** A [StateFlow] view of [source] mapped by [transform]; the value is computed on read, no scope is needed. */
internal fun <A, R> mapState(source: StateFlow<A>, transform: (A) -> R): StateFlow<R> = object : StateFlow<R> {
    override val value: R get() = transform(source.value)
    override val replayCache: List<R> get() = listOf(value)
    override suspend fun collect(collector: FlowCollector<R>): Nothing {
        source.map(transform).distinctUntilChanged().collect(collector)
        awaitCancellation()
    }
}

internal fun <A, B, R> combineState(a: StateFlow<A>, b: StateFlow<B>, transform: (A, B) -> R): StateFlow<R> = object : StateFlow<R> {
    override val value: R get() = transform(a.value, b.value)
    override val replayCache: List<R> get() = listOf(value)
    override suspend fun collect(collector: FlowCollector<R>): Nothing {
        combine(a, b, transform).distinctUntilChanged().collect(collector)
        awaitCancellation()
    }
}

class PendingAccountRepository(private val session: AuthenticatedSession) : AccountRepository {
    override val profile: StateFlow<MyProfile> = mapState(session.role, ::blankProfile)
    override suspend fun updateProfile(nickname: String, intro: String) = throw PendingBackendException()
    override suspend fun changeProfilePhoto(uri: String) = throw PendingBackendException()
    override suspend fun removeProfilePhoto() = throw PendingBackendException()
    override suspend fun requestPhoneCode(phone: String) = throw PendingBackendException()
    override suspend fun changePhone(phone: String, code: String) = throw PendingBackendException()
    override suspend fun changePassword(current: String, new: String) = throw PendingBackendException()
    override suspend fun withdraw(password: String): WithdrawResult = WithdrawResult.Unavailable
    override suspend fun logout(): SignOutOutcome = session.signOut()
}

class PendingNotificationSettingsRepository : NotificationSettingsRepository {
    override val settings: StateFlow<NotificationSettings> = MutableStateFlow(NotificationSettings()).asStateFlow()
    override suspend fun update(settings: NotificationSettings) = throw PendingBackendException()
}

class PendingChatRepository : ChatRepository {
    override suspend fun conversations(): List<Conversation> = emptyList()
    override suspend fun conversation(id: String): Conversation? = null
    override suspend fun messages(conversationId: String, after: Long?, before: Long?, size: Int?): List<ChatMessage> = emptyList()
    override suspend fun sendMessage(conversationId: String, content: String): ChatMessage = throw PendingBackendException()
    override suspend fun markRead(conversationId: String, lastMessageId: Long) = Unit
    override suspend fun markRead(conversationId: String, lastMessageId: Long, origin: SessionSnapshot) = markRead(conversationId, lastMessageId)
    override suspend fun openForApplication(applicationId: String): Conversation = throw PendingBackendException()
    override suspend fun openForSpace(spaceId: Long): Conversation = throw PendingBackendException()
}

class PendingSupportRepository : SupportRepository {
    override suspend fun notices(): List<Notice> = emptyList()
    override suspend fun faqs(): List<Faq> = emptyList()
    override suspend fun createInquiry(type: String, content: String, photoUris: List<String>): InquiryReceipt = throw PendingBackendException()
    override suspend fun uploadInquiryPhotos(receipt: InquiryReceipt, photoUris: List<String>): Unit = throw PendingBackendException()
    override fun reportReasons(kind: String): List<ReportReason> = emptyList()
    override suspend fun report(target: ReportTarget, reason: String, detail: String) = throw PendingBackendException()
    override suspend fun myReports(): List<MyReport> = emptyList()
    override suspend fun blockedUsers(): List<BlockedUser> = emptyList()
    override suspend fun unblock(userId: String) = throw PendingBackendException()
}

class PendingPhotoRecordRepository : PhotoRecordRepository {
    override suspend fun upload(applicationId: String, phase: ActivityPhotoPhase, uris: List<String>) = throw PendingBackendException()
}

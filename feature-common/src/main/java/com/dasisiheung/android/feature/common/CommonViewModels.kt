package com.dasisiheung.android.feature.common

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dasisiheung.android.core.data.ThemeMode
import com.dasisiheung.android.core.data.ThemeModeRepository
import com.dasisiheung.android.core.data.common.PendingBackendException
import com.dasisiheung.android.core.data.common.AccountRepository
import com.dasisiheung.android.core.data.common.AccountRole
import com.dasisiheung.android.core.data.common.AuthenticatedSession
import com.dasisiheung.android.core.data.common.BlockedUser
import com.dasisiheung.android.core.data.common.ChatMessage
import com.dasisiheung.android.core.data.common.ChatRepository
import com.dasisiheung.android.core.data.common.Conversation
import com.dasisiheung.android.core.data.common.Faq
import com.dasisiheung.android.core.data.common.FieldErrorException
import com.dasisiheung.android.core.data.common.MyReport
import com.dasisiheung.android.core.data.common.Notice
import com.dasisiheung.android.core.data.common.NotificationSettings
import com.dasisiheung.android.core.data.common.NotificationSettingsRepository
import com.dasisiheung.android.core.data.common.PhotoRecordRepository
import com.dasisiheung.android.core.data.common.RecordedPhoto
import com.dasisiheung.android.core.data.common.RemoteCallException
import com.dasisiheung.android.core.data.common.ReportTarget
import com.dasisiheung.android.core.data.common.SupportRepository
import com.dasisiheung.android.core.data.common.SignOutOutcome
import com.dasisiheung.android.core.data.common.WithdrawResult
import com.dasisiheung.android.core.data.remote.ActivityPhotoPhase
import com.dasisiheung.android.core.data.remote.UploadRejectedException
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

/** 목록 불러오기 상태. 300ms 안에 오면 스켈레톤 없이 바로 그린다(깜빡임 방지). */
sealed interface LoadState<out T> {
    data object Pending : LoadState<Nothing>
    data object Skeleton : LoadState<Nothing>
    data class Loaded<T>(val data: T) : LoadState<T>
    data object Failed : LoadState<Nothing>
}

internal const val SKELETON_DELAY_MS = 300L

/** [block]을 불러오며 300ms가 지나도 끝나지 않으면 Skeleton으로 바꾼다. */
internal fun <T> CoroutineScope.loadInto(target: MutableStateFlow<LoadState<T>>, block: suspend () -> T) {
    target.value = LoadState.Pending
    val skeleton = launch {
        delay(SKELETON_DELAY_MS)
        if (target.value == LoadState.Pending) target.value = LoadState.Skeleton
    }
    launch {
        target.value = try {
            LoadState.Loaded(block())
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            LoadState.Failed
        }
        skeleton.cancel()
    }
}

// ── COM-05 마이 ─────────────────────────────────────────────

@HiltViewModel
class MyViewModel @Inject constructor(private val account: AccountRepository) : ViewModel() {
    val profile = account.profile
    val loadFailed = account.profileLoadFailed
    init { refresh() }
    fun refresh() { viewModelScope.launch { account.refresh() } }
}

// ── COM-06 채팅 목록 ────────────────────────────────────────

enum class ChatFilter(val label: String) { ALL("전체"), PROVIDER("제공자"), CREATOR("창작자") }

@HiltViewModel
class ChatListViewModel @Inject constructor(private val chat: ChatRepository, session: AuthenticatedSession) : ViewModel() {
    val role = session.role
    private val _state = MutableStateFlow<LoadState<List<Conversation>>>(LoadState.Pending)
    val state: StateFlow<LoadState<List<Conversation>>> = _state.asStateFlow()
    private val _filter = MutableStateFlow(ChatFilter.ALL)
    val filter: StateFlow<ChatFilter> = _filter.asStateFlow()

    init { reload() }

    /** reload·조용한 새로고침이 겹칠 때 늦게 끝난 쪽의 결과를 버리기 위한 세대 번호. */
    private var generation = 0

    fun reload() {
        generation++
        viewModelScope.loadInto(_state) { chat.conversations() }
    }

    /**
     * 화면 깜빡임 없이 목록(마지막 메시지 미리보기·안읽음 수)만 새로 맞춘다. 실패하면 지금 목록을 그대로 둔다.
     * 첫 불러오기·다시 시도가 진행 중이면(Pending·Skeleton) 같은 요청을 또 보내지 않는다.
     */
    suspend fun refreshQuietly() {
        if (_state.value == LoadState.Pending || _state.value == LoadState.Skeleton) return
        val mine = generation
        try {
            val list = chat.conversations()
            if (mine == generation) _state.value = LoadState.Loaded(list)
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
        }
    }
    fun setFilter(f: ChatFilter) { _filter.value = f }
}

internal fun List<Conversation>.filteredBy(f: ChatFilter) = when (f) {
    ChatFilter.ALL -> this
    ChatFilter.PROVIDER -> filter { it.counterpartRole == AccountRole.PROVIDER }
    ChatFilter.CREATOR -> filter { it.counterpartRole == AccountRole.CREATOR }
}

/** 검색어가 대화 상대·공간 이름·마지막 메시지 중 하나에 들어 있는 대화만(대소문자 무시). 검색어가 비면 그대로. */
internal fun List<Conversation>.matching(query: String): List<Conversation> {
    val q = query.trim()
    if (q.isEmpty()) return this
    return filter { it.title.contains(q, ignoreCase = true) || it.context.contains(q, ignoreCase = true) || it.lastMessage.contains(q, ignoreCase = true) }
}

/** 안읽음 배지: 99 초과 시 '99+'. */
internal fun unreadLabel(count: Int) = if (count > 99) "99+" else count.toString()

// ── COM-06 1:1 대화방 ───────────────────────────────────────

const val CHAT_POLL_MS = 5000L
const val CHAT_LIST_POLL_MS = 5000L
/** 서버 기본 메시지 개수. 받은 개수가 이 값과 같으면 지난 메시지가 더 있을 수 있다. */
internal const val CHAT_PAGE = 50

@HiltViewModel
class ChatRoomViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val chat: ChatRepository,
    session: AuthenticatedSession,
) : ViewModel() {
    val conversationId: String = savedStateHandle[CommonRoutes.ARG_ID] ?: ""
    val role = session.role

    private val _conversation = MutableStateFlow<Conversation?>(null)
    val conversation: StateFlow<Conversation?> = _conversation.asStateFlow()

    private val _messages = MutableStateFlow<LoadState<List<ChatMessage>>>(LoadState.Pending)
    val messages: StateFlow<LoadState<List<ChatMessage>>> = _messages.asStateFlow()

    private val _input = MutableStateFlow("")
    val input: StateFlow<String> = _input.asStateFlow()

    private val _sending = MutableStateFlow(false)
    val sending: StateFlow<Boolean> = _sending.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()
    fun consumeError() { _error.value = null }

    // init보다 먼저 선언해야 한다. init의 loadMessages()가 바로 값을 쓸 수 있다(Main.immediate·즉시 끝나는 저장소).
    /** 지난 메시지를 더 불러오는 중인지. 같은 페이지를 두 번 요청하지 않게 막는다. */
    private val _loadingOlder = MutableStateFlow(false)
    val loadingOlder: StateFlow<Boolean> = _loadingOlder.asStateFlow()

    /** 화면 위쪽(오래된 쪽)에 더 있을 수 있는지. 마지막 받은 페이지가 가득 찼을 때만 true. */
    private val _hasOlder = MutableStateFlow(false)
    val hasOlder: StateFlow<Boolean> = _hasOlder.asStateFlow()

    /** 지난 메시지 받기가 실패했는지. 실패 뒤에는 자동으로 다시 부르지 않고 사용자가 눌러야 다시 시도한다. */
    private val _olderFailed = MutableStateFlow(false)
    val olderFailed: StateFlow<Boolean> = _olderFailed.asStateFlow()

    init {
        loadConversation()
        loadMessages()
    }

    fun loadConversation() {
        if (conversationId.isBlank()) return
        viewModelScope.launch { refreshConversation() }
    }

    fun loadMessages() {
        if (conversationId.isBlank()) return
        _olderFailed.value = false // 새로 불러오면 지난 메시지 자동 받기도 다시 켠다
        viewModelScope.loadInto(_messages) {
            // 개수를 직접 정해 보낸다. 서버 기본값에 기대면 '페이지가 가득 찼는가' 판단이 어긋날 수 있다.
            val list = chat.messages(conversationId, size = CHAT_PAGE)
            _hasOlder.value = list.size >= CHAT_PAGE
            list
        }
    }

    /**
     * 가장 오래된 메시지보다 앞의 한 페이지를 받아 앞에 붙인다(GET ...messages?before=첫 메시지 ID).
     * [auto]는 스크롤로 저절로 부른 경우다. 직전에 실패했으면 오프라인에서 요청·오류 알림이 끝없이 반복되지 않게 건너뛴다.
     */
    fun loadOlder(auto: Boolean = false) {
        if (conversationId.isBlank() || _loadingOlder.value || !_hasOlder.value) return
        if (auto && _olderFailed.value) return
        _olderFailed.value = false
        val firstId = (_messages.value as? LoadState.Loaded)?.data?.firstOrNull()?.id?.toLongOrNull()
        if (firstId == null || firstId <= 0) return
        _loadingOlder.value = true
        viewModelScope.launch {
            try {
                val older = chat.messages(conversationId, before = firstId, size = CHAT_PAGE)
                var added = 0
                _messages.update { state ->
                    val now = (state as? LoadState.Loaded)?.data ?: return@update state
                    val known = now.mapTo(HashSet()) { it.id }
                    val fresh = older.filter { it.id !in known }
                    added = fresh.size
                    LoadState.Loaded(fresh + now)
                }
                // 새로 붙은 게 없으면 더 가도 같은 답이다(서버가 before를 무시하는 경우). 같은 요청을 반복하지 않게 멈춘다.
                _hasOlder.value = older.size >= CHAT_PAGE && added > 0
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _olderFailed.value = true
                _error.value = "이전 메시지를 불러오지 못했어요. 다시 시도해 주세요."
            } finally {
                _loadingOlder.value = false
            }
        }
    }

    suspend fun pollNewMessages() {
        if (conversationId.isBlank()) return
        refreshConversation()
        // 빈 대화방(Loaded 빈 목록)도 폴링한다. lastId가 null이면 최근 메시지를 받는다.
        val loaded = (_messages.value as? LoadState.Loaded)?.data ?: return
        val lastId = loaded.lastOrNull()?.id?.toLongOrNull()
        try {
            val fresh = chat.messages(conversationId, after = lastId)
            if (fresh.isNotEmpty()) appendMessages(fresh)
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
        }
        acknowledgeVisibleMessages()
    }

    /** 새 메시지를 붙일 때는 지금 상태를 다시 읽는다. 받는 사이 지난 메시지가 앞에 붙었을 수 있다. */
    private fun appendMessages(fresh: List<ChatMessage>) {
        _messages.update { state ->
            val now = (state as? LoadState.Loaded)?.data ?: return@update state
            val known = now.mapTo(HashSet()) { it.id }
            val added = fresh.filter { it.id !in known }
            if (added.isEmpty()) state else LoadState.Loaded(now + added)
        }
    }

    /**
     * 상대 읽음 위치·차단 여부를 대화 한 건(GET /conversations/{id})으로 다시 받는다. 받는 사이 차단하기가 끝났으면
     * 그 값을 덮지 않는다(compareAndSet). 실패하면 지금 값을 둔다.
     */
    private suspend fun refreshConversation() {
        val before = _conversation.value
        val fresh = try {
            chat.conversation(conversationId)
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            null
        } ?: return
        _conversation.compareAndSet(before, fresh)
    }

    fun onInput(v: String) { _input.value = v.take(1000) }

    fun send() {
        val text = _input.value.trim()
        if (text.isEmpty() || _sending.value || conversationId.isBlank() || _conversation.value?.blocked == true) return
        _input.value = ""
        _sending.value = true
        viewModelScope.launch {
            try {
                val msg = chat.sendMessage(conversationId, text)
                _messages.update { state ->
                    val now = (state as? LoadState.Loaded)?.data ?: emptyList()
                    if (now.any { it.id == msg.id }) state else LoadState.Loaded(now + msg)
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _input.value = text
                // 한 사람이라도 차단했으면 서버가 403 BLOCKED_MEMBER로 막는다. 누가 차단했는지 말하지 않는 서버 문구를 그대로 보인다.
                _error.value = blockedMemberMessage(e) ?: "메시지를 보내지 못했어요. 잠시 뒤 다시 시도해 주세요."
            } finally {
                _sending.value = false
            }
        }
    }

    /** 차단하기 → 입력을 막고 [onBlocked]로 완료 토스트. 상대를 모르거나 저장하지 못하면 오류 문구만 보인다. */
    fun block(onBlocked: () -> Unit) {
        val c = _conversation.value ?: return
        viewModelScope.launch {
            try {
                chat.block(c)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _error.value = "차단하지 못했어요. 잠시 뒤 다시 시도해 주세요."
                return@launch
            }
            _conversation.value = c.copy(blocked = true)
            _input.value = ""
            onBlocked()
        }
    }

    private var visibleMessageId: Long? = null
    private var acknowledgedMessageId = 0L
    private val readMutex = kotlinx.coroutines.sync.Mutex()

    /** Called only by the resumed room with IDs intersecting the list viewport; null means the room is hidden. */
    suspend fun visibleMessagesChanged(lastId: Long?) {
        visibleMessageId = lastId?.takeIf { id ->
            id > 0 && (_messages.value as? LoadState.Loaded)?.data?.any { it.id.toLongOrNull() == id } == true
        }
        if (lastId != null) acknowledgeVisibleMessages()
    }

    /** A later resumed poll retries a failed visible watermark, including when no new messages arrive. */
    private suspend fun acknowledgeVisibleMessages() {
        readMutex.lock()
        try {
            val id = visibleMessageId ?: return
            if (id <= acknowledgedMessageId) return
            try {
                chat.markRead(conversationId, id)
                acknowledgedMessageId = maxOf(acknowledgedMessageId, id)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                // Keep the watermark pending; never launch a detached retry or mark fetched/off-screen rows.
            }
        } finally {
            readMutex.unlock()
        }
    }

}

internal fun blockedMemberMessage(e: Exception): String? =
    (e as? RemoteCallException)?.failure?.error?.takeIf { it.code == "BLOCKED_MEMBER" }?.message?.takeIf { it.isNotBlank() }

// ── COM-08 설정 ─────────────────────────────────────────────

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val account: AccountRepository,
    private val notifications: NotificationSettingsRepository,
    private val themeModes: ThemeModeRepository,
    @param:ApplicationContext private val context: Context,
) : ViewModel() {
    val profile = account.profile
    val settings = notifications.settings
    val themeMode = themeModes.themeMode.stateIn(viewModelScope, SharingStarted.Eagerly, ThemeMode.SYSTEM)

    private val _cacheBytes = MutableStateFlow(0L)
    val cacheBytes: StateFlow<Long> = _cacheBytes.asStateFlow()
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    init {
        refreshCache()
        viewModelScope.launch { notifications.refresh() }
    }

    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { themeModes.setThemeMode(mode) }

    private val _message = MutableStateFlow<String?>(null)
    /** One-shot user message (e.g. a notification change that was not saved). */
    val message: StateFlow<String?> = _message.asStateFlow()
    fun consumeMessage() { _message.value = null }

    fun update(transform: (NotificationSettings) -> NotificationSettings) = viewModelScope.launch {
        applyNotificationUpdate(notifications, transform)?.let { _message.value = it }
    }

    fun refreshCache() = viewModelScope.launch {
        _cacheBytes.value = withContext(Dispatchers.IO) { context.cacheDir.walkBottomUp().filter(File::isFile).sumOf(File::length) }
    }

    /** 이미지·지도 임시 파일 삭제. */
    fun clearCache(onDone: () -> Unit) = viewModelScope.launch {
        withContext(Dispatchers.IO) { context.cacheDir.listFiles()?.forEach { it.deleteRecursively() } }
        refreshCache().join()
        onDone()
    }

    /** [onSignedOut] runs only after the credentials were really cleared; [onUnavailable] otherwise (no fake logout). */
    fun logout(onSignedOut: () -> Unit, onUnavailable: () -> Unit) = viewModelScope.launch {
        _busy.value = true
        val outcome = signOutThen(account, onSignedOut)
        _busy.value = false
        if (outcome is SignOutOutcome.Unavailable) onUnavailable() // a stale request neither navigates nor complains
    }
}

internal fun formatBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024 -> "%.1fMB".format(bytes / 1024.0 / 1024.0)
    bytes >= 1024 -> "%.0fKB".format(bytes / 1024.0)
    else -> "${bytes}B"
}

// ── COM-02 계정 정보 ────────────────────────────────────────

sealed interface AccountUiEvent {
    data object PasswordChanged : AccountUiEvent
    data object WithdrawBlocked : AccountUiEvent
    data object WithdrawWrongPassword : AccountUiEvent
    /** The server did not confirm a withdrawal. */
    data object WithdrawUnavailable : AccountUiEvent
    data object Withdrawn : AccountUiEvent
}

@HiltViewModel
class AccountViewModel @Inject constructor(private val account: AccountRepository) : ViewModel() {
    val profile = account.profile
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()
    private val _passwordError = MutableStateFlow<String?>(null)
    val passwordError: StateFlow<String?> = _passwordError.asStateFlow()
    private val _event = MutableStateFlow<AccountUiEvent?>(null)
    val event: StateFlow<AccountUiEvent?> = _event.asStateFlow()

    fun clearPasswordError() { _passwordError.value = null }
    fun consumeEvent() { _event.value = null }

    fun changePassword(current: String, new: String) = viewModelScope.launch {
        if (_busy.value) return@launch
        _busy.value = true
        try {
            account.changePassword(current, new)
            _event.value = AccountUiEvent.PasswordChanged
        } catch (e: FieldErrorException) {
            _passwordError.value = e.message
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            _passwordError.value = "비밀번호를 바꾸지 못했어요. 잠시 뒤 다시 시도해 주세요."
        } finally {
            _busy.value = false
        }
    }

    fun withdraw(password: String) = viewModelScope.launch {
        if (_busy.value) return@launch
        _busy.value = true
        try {
            val result = try { account.withdraw(password) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { null }
            _event.value = withdrawEvent(result)
        } finally {
            _busy.value = false
        }
    }
}

// ── SET-01 프로필 관리 ──────────────────────────────────────

@HiltViewModel
class ProfileViewModel @Inject constructor(private val account: AccountRepository) : ViewModel() {
    val profile = account.profile
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    /**
     * [onSaved] only after a real save; [onFailed] otherwise. A cancelled save reports neither and still clears busy.
     * Null when ignored because another profile action is running.
     */
    fun save(nickname: String, intro: String, onSaved: () -> Unit, onFailed: () -> Unit): Job? {
        if (_busy.value) return null
        _busy.value = true // before launching, like the photo actions: a second tap in the same frame is ignored
        return viewModelScope.launch {
            val ok = try {
                attempt { account.updateProfile(nickname.trim(), intro.trim()) }.isSuccess
            } finally {
                _busy.value = false
            }
            if (ok) onSaved() else onFailed()
        }
    }

    /** [onResult] gets the toast text once the photo is replaced, or why it was not. Ignored while another action runs. */
    fun changePhoto(uri: String, onResult: (String) -> Unit) = photoAction(PHOTO_CHANGED, PHOTO_CHANGE_FAILED, onResult) { account.changeProfilePhoto(uri) }

    fun removePhoto(onResult: (String) -> Unit) = photoAction(PHOTO_REMOVED, PHOTO_REMOVE_FAILED, onResult) { account.removeProfilePhoto() }

    private fun photoAction(done: String, failed: String, onResult: (String) -> Unit, action: suspend () -> Unit) {
        if (_busy.value) return
        _busy.value = true // before launching: a second tap in the same frame is ignored
        viewModelScope.launch {
            val result = try { attempt { action() } } finally { _busy.value = false }
            onResult(result.fold({ done }, { if (it.breaksPhotoLimits()) PHOTO_LIMITS else failed }))
        }
    }
}

internal const val PHOTO_CHANGED = "프로필 사진을 바꿨어요"
internal const val PHOTO_REMOVED = "프로필 사진을 삭제했어요"
internal const val PHOTO_LIMITS = "JPG·PNG·WEBP 사진을 5MB 이하로 올려 주세요"
internal const val PHOTO_CHANGE_FAILED = "사진을 바꾸지 못했어요. 잠시 뒤 다시 시도해 주세요"
internal const val PHOTO_REMOVE_FAILED = "사진을 삭제하지 못했어요. 잠시 뒤 다시 시도해 주세요"

/** Refused on the device before sending, or by the server's own type/size check (backend UploadPolicy.PROFILE_IMAGE). */
private fun Throwable.breaksPhotoLimits() = this is UploadRejectedException ||
    this is RemoteCallException && (failure.status == 413 || failure.error?.code in setOf("FILE_TOO_LARGE", "UNSUPPORTED_FILE_TYPE", "FILE_REQUIRED"))

// ── SET-02 휴대폰 번호 변경 ─────────────────────────────────

internal const val PHONE_CODE_FAILED = "인증번호를 보내지 못했어요. 잠시 뒤 다시 시도해 주세요"

data class PhoneChangeState(
    val phone: String = "",
    val code: String = "",
    val codeSent: Boolean = false,
    val busy: Boolean = false,
    val error: String? = null,
) {
    val canSubmit get() = codeSent && code.length == 6 && !busy

    override fun toString() = "PhoneChangeState(codeSent=$codeSent, busy=$busy)"
}

@HiltViewModel
class PhoneChangeViewModel @Inject constructor(private val account: AccountRepository) : ViewModel() {
    val profile = account.profile
    private val _state = MutableStateFlow(PhoneChangeState())
    val state: StateFlow<PhoneChangeState> = _state.asStateFlow()

    fun onPhone(v: String) = _state.update { it.copy(phone = v.filter(Char::isDigit).take(11), error = null) }
    fun onCode(v: String) = _state.update { it.copy(code = v.filter(Char::isDigit).take(6), error = null) }

    fun requestCode(onSent: (resend: Boolean) -> Unit) = viewModelScope.launch {
        val resend = _state.value.codeSent
        _state.update { it.copy(busy = true, error = null) }
        val ok = try {
            attempt { account.requestPhoneCode(_state.value.phone) }.isSuccess
        } finally {
            _state.update { it.copy(busy = false) } // also on cancellation
        }
        if (ok) {
            _state.update { it.copy(codeSent = true) }
            onSent(resend)
        } else {
            // A failed request keeps the previous code state (an earlier code stays valid) and says so.
            _state.update { it.copy(error = PHONE_CODE_FAILED) }
        }
    }

    fun submit(onDone: () -> Unit) = viewModelScope.launch {
        _state.update { it.copy(busy = true) }
        try {
            account.changePhone(_state.value.phone, _state.value.code)
            _state.update { it.copy(busy = false) }
            onDone()
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            _state.update { it.copy(busy = false, error = e.message ?: "번호를 바꾸지 못했어요") }
        }
    }
}

// ── SET-03 방해금지 시간 ────────────────────────────────────

@HiltViewModel
class DndViewModel @Inject constructor(private val notifications: NotificationSettingsRepository) : ViewModel() {
    val settings = notifications.settings

    init { viewModelScope.launch { notifications.refresh() } }
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    fun consumeMessage() { _message.value = null }

    fun update(transform: (NotificationSettings) -> NotificationSettings) = viewModelScope.launch {
        applyNotificationUpdate(notifications, transform)?.let { _message.value = it }
    }
}

// ── SET-04~08 고객 지원·개인정보 ────────────────────────────

@HiltViewModel
class NoticesViewModel @Inject constructor(private val support: SupportRepository) : ViewModel() {
    private val _state = MutableStateFlow<LoadState<List<Notice>>>(LoadState.Pending)
    val state: StateFlow<LoadState<List<Notice>>> = _state.asStateFlow()
    init { viewModelScope.loadInto(_state) { support.notices() } }
}

/** Opens one notice; the list is not reloaded for it. Keeps the list's state shape, so the detail screen can show "gone". */
@HiltViewModel
class NoticeDetailViewModel @Inject constructor(private val support: SupportRepository, savedStateHandle: SavedStateHandle) : ViewModel() {
    private val _state = MutableStateFlow<LoadState<List<Notice>>>(LoadState.Pending)
    val state: StateFlow<LoadState<List<Notice>>> = _state.asStateFlow()
    init {
        val id = savedStateHandle.get<String>(CommonRoutes.ARG_ID).orEmpty()
        viewModelScope.loadInto(_state) { listOfNotNull(support.notice(id)) }
    }
}

@HiltViewModel
class FaqViewModel @Inject constructor(private val support: SupportRepository) : ViewModel() {
    private val _state = MutableStateFlow<LoadState<List<Faq>>>(LoadState.Pending)
    val state: StateFlow<LoadState<List<Faq>>> = _state.asStateFlow()
    init { reload() }
    fun reload() = viewModelScope.loadInto(_state) { support.faqs() }
}

@HiltViewModel
class MyReportsViewModel @Inject constructor(private val support: SupportRepository) : ViewModel() {
    private val _state = MutableStateFlow<LoadState<List<MyReport>>>(LoadState.Pending)
    val state: StateFlow<LoadState<List<MyReport>>> = _state.asStateFlow()
    init { reload() }
    fun reload() = viewModelScope.loadInto(_state) { support.myReports() }
}

/** 내 신고 상세: 목록에서 누른 신고 한 건을 찾아 보여 준다. 없으면(null) '찾을 수 없어요'. */
@HiltViewModel
class MyReportDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val support: SupportRepository,
) : ViewModel() {
    private val id: String = savedStateHandle[CommonRoutes.ARG_ID] ?: ""
    private val _state = MutableStateFlow<LoadState<MyReport?>>(LoadState.Pending)
    val state: StateFlow<LoadState<MyReport?>> = _state.asStateFlow()
    init { reload() }
    fun reload() = viewModelScope.loadInto(_state) { support.myReports().firstOrNull { it.id == id } }
}

@HiltViewModel
class BlockedUsersViewModel @Inject constructor(private val support: SupportRepository) : ViewModel() {
    private val _state = MutableStateFlow<LoadState<List<BlockedUser>>>(LoadState.Pending)
    val state: StateFlow<LoadState<List<BlockedUser>>> = _state.asStateFlow()
    init { reload() }
    private fun reload() = viewModelScope.loadInto(_state) { support.blockedUsers() }
    fun unblock(id: String) = viewModelScope.launch {
        attempt { support.unblock(id) }
        reload()
    }
}

data class PendingInquiryUpload(
    val receipt: com.dasisiheung.android.core.data.common.InquiryReceipt,
    val type: String, val content: String, val uris: List<String>,
) {
    override fun toString() = "PendingInquiryUpload(id=${receipt.id}, photos=${uris.size})"
}

@HiltViewModel
class InquiryViewModel @Inject constructor(
    private val support: SupportRepository,
    private val saved: SavedStateHandle,
    private val session: AuthenticatedSession,
) : ViewModel() {
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()
    private val _pending = MutableStateFlow(restorePending())
    val pending: StateFlow<PendingInquiryUpload?> = kotlinx.coroutines.flow.combine(_pending, session.snapshot) { draft, identity ->
        draft?.takeIf { identity.role != null && identity.memberId != null && it.receipt.ownerId == identity.memberId }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private fun restorePending(): PendingInquiryUpload? {
        val id = saved.get<Long>("inquiry.id") ?: return null
        val scope = saved.get<Long>("inquiry.scope") ?: return null
        val ownerId = saved.get<Long>("inquiry.owner") ?: return null
        return PendingInquiryUpload(com.dasisiheung.android.core.data.common.InquiryReceipt(id, scope, ownerId),
            saved["inquiry.type"] ?: "", saved["inquiry.content"] ?: "", saved.get<ArrayList<String>>("inquiry.uris").orEmpty())
    }

    private fun rememberPending(value: PendingInquiryUpload?) {
        saved["inquiry.id"] = value?.receipt?.id
        saved["inquiry.scope"] = value?.receipt?.scope
        saved["inquiry.owner"] = value?.receipt?.ownerId
        saved["inquiry.type"] = value?.type
        saved["inquiry.content"] = value?.content
        saved.set<ArrayList<String>?>("inquiry.uris", value?.let { ArrayList(it.uris) })
        _pending.value = value
    }

    @Volatile
    private var activeSendJob: kotlinx.coroutines.Job? = null

    /**
     * 전송이 진행 중이면 끝날 때(완료·실패·취소) [onDone]을 실행하고 true를 반환한다.
     * 진행 중인 전송이 없으면 false를 반환한다.
     */
    internal fun runWhenSendEnds(onDone: () -> Unit): Boolean {
        val job = activeSendJob?.takeIf { it.isActive } ?: return false
        job.invokeOnCompletion { onDone() }
        return true
    }

    /** The text was already accepted; the user may explicitly finish without the failed attachments. */
    fun finishAcceptedInquiry(onDone: () -> Unit) {
        val draft = _pending.value ?: return
        if (_busy.value || session.snapshot.value.memberId == null || draft.receipt.ownerId != session.snapshot.value.memberId) return
        rememberPending(null)
        onDone()
    }

    fun send(type: String, content: String, photos: List<String>, onSent: () -> Unit, onFailed: (String) -> Unit) = viewModelScope.launch {
        if (_busy.value) return@launch
        val job = coroutineContext[kotlinx.coroutines.Job]
        activeSendJob = job
        _busy.value = true
        try {
            var draft = _pending.value
            if (draft != null && (session.snapshot.value.memberId == null || draft.receipt.ownerId != session.snapshot.value.memberId)) {
                rememberPending(null)
                draft = null
            }
            if (draft == null) {
                val uris = photos.toList()
                val receipt = support.createInquiry(type, content.trim(), uris)
                draft = PendingInquiryUpload(receipt, type, content.trim(), uris)
                // Persist before uploading: cancellation/process recreation must not create the same inquiry again.
                rememberPending(draft)
            }
            support.uploadInquiryPhotos(draft.receipt, draft.uris)
            rememberPending(null)
            onSent()
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            val message = when {
                _pending.value != null -> "문의는 접수됐지만 사진을 확인하지 못했어요. 사진 다시 보내기를 눌러 주세요."
                e is PendingBackendException -> "1:1 문의는 아직 준비 중이라 보낼 수 없어요. 자주 묻는 질문을 먼저 확인해 주세요"
                e is UploadRejectedException -> "사진은 JPG·PNG·WEBP 형식으로 한 장당 10MB, 최대 3장까지 보낼 수 있어요."
                else -> "문의를 보내지 못했어요. 내용을 유지했으니 다시 시도해 주세요."
            }
            onFailed(message)
        } finally {
            if (activeSendJob === job) activeSendJob = null
            _busy.value = false
        }
    }
}

// ── COM-07 통합 신고 센터 ───────────────────────────────────

enum class ReportPhase { Editing, Sending, Done, Failed }

data class ReportState(
    val reasonIndex: Int = 0,
    val detail: String = "",
    val phase: ReportPhase = ReportPhase.Editing,
    /** False when the repository offers no reason to pick (pending backend): nothing can be submitted. */
    val reasonsAvailable: Boolean = true,
) {
    val canSubmit get() = reasonsAvailable && detail.isNotBlank() && phase == ReportPhase.Editing
}

const val REPORT_DETAIL_MAX = 1000

@HiltViewModel
class ReportViewModel @Inject constructor(
    private val support: SupportRepository,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    val target = ReportTarget(
        kind = savedStateHandle.get<String>(CommonRoutes.ARG_KIND) ?: "space",
        id = savedStateHandle.get<String>(CommonRoutes.ARG_ID) ?: "",
        title = savedStateHandle.get<String>(CommonRoutes.ARG_TITLE) ?: "",
    )
    val reasons = support.reportReasons(target.kind)
    private val _state = MutableStateFlow(ReportState(reasonsAvailable = reasons.isNotEmpty()))
    val state: StateFlow<ReportState> = _state.asStateFlow()

    fun selectReason(i: Int) = _state.update { it.copy(reasonIndex = i) }
    fun onDetail(v: String) = _state.update { it.copy(detail = v.take(REPORT_DETAIL_MAX)) }

    fun submit() = viewModelScope.launch {
        val s = _state.value
        if (s.phase == ReportPhase.Sending) return@launch // a second tap before recomposition would end on a false 409 failure
        val reason = reasons.getOrNull(s.reasonIndex)
        if (reason == null) { // never fall back to the first reason (or index an empty list)
            _state.update { it.copy(phase = ReportPhase.Failed) }
            return@launch
        }
        _state.update { it.copy(phase = ReportPhase.Sending) }
        val ok = try {
            attempt { support.report(target, reason.code, s.detail.trim()) }.isSuccess
        } catch (e: kotlinx.coroutines.CancellationException) {
            _state.update { it.copy(phase = ReportPhase.Editing) } // cancelled: back to editing, not "sent" or "failed"
            throw e
        }
        _state.update { it.copy(phase = if (ok) ReportPhase.Done else ReportPhase.Failed) }
    }

    /** 실패 화면의 '내용 확인': 입력한 내용은 그대로 두고 작성 화면으로 돌아간다. */
    fun backToEditing() = _state.update { it.copy(phase = ReportPhase.Editing) }
}

// ── COM-04 전후 사진 기록 ───────────────────────────────────

enum class PhotoPhase { Editing, Saving, Saved, Failed }

const val PHOTO_MAX = 10

data class PhotoRecordState(
    val tab: Int = 0,
    val before: List<String> = emptyList(),
    val after: List<String> = emptyList(),
    val phase: PhotoPhase = PhotoPhase.Editing,
    val uploadedBefore: List<RecordedPhoto> = emptyList(),
    val uploadedAfter: List<RecordedPhoto> = emptyList(),
    val loadingUploaded: Boolean = false,
    val errorMessage: String? = null,
) {
    val current get() = if (tab == 0) before else after
    val currentUploaded get() = if (tab == 0) uploadedBefore else uploadedAfter
    val currentTotalCount get() = currentUploaded.size + current.size
}

@HiltViewModel
class PhotoRecordViewModel @Inject constructor(
    private val photos: PhotoRecordRepository,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    private val applicationId = savedStateHandle.get<String>(CommonRoutes.ARG_ID) ?: ""
    private val _state = MutableStateFlow(PhotoRecordState())
    val state: StateFlow<PhotoRecordState> = _state.asStateFlow()

    init {
        if (applicationId.isNotBlank()) loadUploaded()
    }

    fun loadUploaded() = viewModelScope.launch {
        if (applicationId.isBlank()) return@launch
        _state.update { it.copy(loadingUploaded = true) }
        val result = attempt { photos.list(applicationId) }
        result.onSuccess { list ->
            _state.update {
                it.copy(
                    uploadedBefore = list.filter { p -> p.phase == ActivityPhotoPhase.BEFORE },
                    uploadedAfter = list.filter { p -> p.phase == ActivityPhotoPhase.AFTER },
                    loadingUploaded = false,
                )
            }
        }.onFailure {
            _state.update { it.copy(loadingUploaded = false) }
        }
    }

    fun selectTab(i: Int) = _state.update { it.copy(tab = i) }

    fun add(uris: List<String>) = _state.update {
        if (it.phase == PhotoPhase.Saving) it
        else if (it.tab == 0) {
            val room = (PHOTO_MAX - it.uploadedBefore.size).coerceAtLeast(0)
            it.copy(before = (it.before + uris).distinct().take(room))
        } else {
            val room = (PHOTO_MAX - it.uploadedAfter.size).coerceAtLeast(0)
            it.copy(after = (it.after + uris).distinct().take(room))
        }
    }

    fun remove(uri: String) = _state.update {
        if (it.phase == PhotoPhase.Saving) it
        else if (it.tab == 0) it.copy(before = it.before - uri) else it.copy(after = it.after - uri)
    }

    fun deleteUploaded(photoId: Long) = viewModelScope.launch {
        if (applicationId.isBlank() || _state.value.phase == PhotoPhase.Saving) return@launch
        val result = attempt { photos.delete(applicationId, photoId) }
        result.onSuccess {
            refreshUploadedQuietly()
        }.onFailure { e ->
            val msg = when {
                e is RemoteCallException && (e.failure.status == 403 || e.failure.error?.code == "NOT_PHOTO_UPLOADER") ->
                    "본인이 올린 사진만 삭제할 수 있어요."
                else -> "사진을 삭제하지 못했어요. 잠시 뒤 다시 시도해 주세요."
            }
            _state.update { it.copy(errorMessage = msg) }
        }
    }

    fun consumeError() = _state.update { it.copy(errorMessage = null) }

    /** A phase that arrived leaves the state at once, so "다시 올리기" only sends what is still missing. */
    fun save() = viewModelScope.launch {
        val batch = _state.value
        if (batch.phase == PhotoPhase.Saving || (batch.before.isEmpty() && batch.after.isEmpty())) return@launch
        _state.update { it.copy(phase = PhotoPhase.Saving, errorMessage = null) }
        val result = try {
            attempt {
                batch.before.takeIf { it.isNotEmpty() }?.let { photos.upload(applicationId, ActivityPhotoPhase.BEFORE, it); _state.update { s -> s.copy(before = emptyList()) } }
                batch.after.takeIf { it.isNotEmpty() }?.let { photos.upload(applicationId, ActivityPhotoPhase.AFTER, it); _state.update { s -> s.copy(after = emptyList()) } }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            _state.update { it.copy(phase = PhotoPhase.Editing) }
            throw e
        }
        refreshUploadedQuietly()
        _state.update {
            if (result.isSuccess) it.copy(phase = PhotoPhase.Saved, errorMessage = null)
            else it.copy(phase = PhotoPhase.Failed, errorMessage = photoUploadErrorMessage(result.exceptionOrNull()))
        }
    }

    private suspend fun refreshUploadedQuietly() {
        if (applicationId.isBlank()) return
        attempt { photos.list(applicationId) }.onSuccess { list ->
            _state.update {
                it.copy(
                    uploadedBefore = list.filter { p -> p.phase == ActivityPhotoPhase.BEFORE },
                    uploadedAfter = list.filter { p -> p.phase == ActivityPhotoPhase.AFTER },
                )
            }
        }
    }

    fun backToEditing() = _state.update { it.copy(phase = PhotoPhase.Editing, errorMessage = null) }
}

internal fun photoUploadErrorMessage(failure: Throwable?): String {
    val remote = failure as? RemoteCallException
    val code = remote?.failure?.error?.code
    val serverMessage = remote?.failure?.error?.message?.takeIf { it.isNotBlank() }
    return when {
        code == "ACTIVITY_PHOTO_NOT_ALLOWED" ->
            serverMessage ?: "이용 전 사진은 시작 하루 전~종료일, 이용 후 사진은 시작일~종료 7일 뒤에만 올릴 수 있어요."
        code == "ACTIVITY_PHOTO_LIMIT_EXCEEDED" ->
            serverMessage ?: "이용 전·후 사진은 각각 최대 ${PHOTO_MAX}장까지 올릴 수 있어요."
        remote != null && (remote.failure.status == 413 || code in setOf("FILE_TOO_LARGE", "UNSUPPORTED_FILE_TYPE", "FILE_REQUIRED")) ->
            "사진은 JPG·PNG·WEBP 형식으로 한 장당 10MB 이하만 올릴 수 있어요."
        remote?.failure?.status == 401 ->
            "로그인 상태를 갱신했어요. '다시 올리기'를 한 번 더 눌러 주세요."
        serverMessage != null -> serverMessage
        failure is UploadRejectedException ->
            "지원하지 않는 형식이거나 10MB를 넘는 사진이에요. JPG·PNG·WEBP 사진을 골라 주세요."
        else -> "실패한 사진은 다시 올릴 수 있어요.\n원본 사진은 지우지 말고 다시 시도해 주세요."
    }
}

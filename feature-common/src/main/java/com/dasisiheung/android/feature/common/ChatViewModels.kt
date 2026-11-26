package com.dasisiheung.android.feature.common

import com.dasisiheung.android.core.data.LoadState
import com.dasisiheung.android.core.data.dataOrNull
import com.dasisiheung.android.core.data.loadInto
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dasisiheung.android.core.data.common.AccountRepository
import com.dasisiheung.android.core.data.common.AccountRole
import com.dasisiheung.android.core.data.common.AuthenticatedSession
import com.dasisiheung.android.core.data.common.ChatMessage
import com.dasisiheung.android.core.data.common.ChatRepository
import com.dasisiheung.android.core.data.common.Conversation
import com.dasisiheung.android.core.data.common.RemoteCallException
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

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

    private var lastFetchedMessageId: Long? = null
    private var messagesGeneration = 0
    private val _lastSentMessageId = MutableStateFlow<String?>(null)
    val lastSentMessageId = _lastSentMessageId.asStateFlow()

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
        val generation = ++messagesGeneration
        lastFetchedMessageId = null
        _olderFailed.value = false // 새로 불러오면 지난 메시지 자동 받기도 다시 켠다
        viewModelScope.loadInto(
            get = { _messages.value },
            set = { if (generation == messagesGeneration) _messages.value = it },
        ) {
            // 개수를 직접 정해 보낸다. 서버 기본값에 기대면 '페이지가 가득 찼는가' 판단이 어긋날 수 있다.
            val list = chat.messages(conversationId, size = CHAT_PAGE)
            if (generation == messagesGeneration) {
                lastFetchedMessageId = list.mapNotNull { it.id.toLongOrNull() }.maxOrNull()
                _hasOlder.value = list.size >= CHAT_PAGE
            }
            mergeMessages(list, _messages.value.dataOrNull.orEmpty())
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
        val firstId = _messages.value.dataOrNull?.firstOrNull()?.id?.toLongOrNull()
        if (firstId == null || firstId <= 0) return
        val generation = messagesGeneration
        _loadingOlder.value = true
        viewModelScope.launch {
            try {
                val older = chat.messages(conversationId, before = firstId, size = CHAT_PAGE)
                if (generation != messagesGeneration) return@launch
                var added = 0
                _messages.update { state ->
                    val now = state.dataOrNull ?: return@update state
                    val known = now.mapTo(HashSet()) { it.id }
                    val fresh = older.filter { it.id !in known }
                    added = fresh.size
                    LoadState.Loaded(fresh + now)
                }
                // 새로 붙은 게 없으면 더 가도 같은 답이다(서버가 before를 무시하는 경우). 같은 요청을 반복하지 않게 멈춘다.
                _hasOlder.value = older.size >= CHAT_PAGE && added > 0
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                if (generation != messagesGeneration) return@launch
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
        if (_messages.value.dataOrNull == null) return
        val generation = messagesGeneration
        try {
            val fresh = chat.messages(conversationId, after = lastFetchedMessageId)
            if (generation != messagesGeneration) return
            fresh.mapNotNull { it.id.toLongOrNull() }.maxOrNull()?.let { newest ->
                lastFetchedMessageId = maxOf(lastFetchedMessageId ?: newest, newest)
            }
            if (fresh.isNotEmpty()) appendMessages(fresh)
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
        }
        acknowledgeVisibleMessages()
    }

    /** 새 메시지를 붙일 때는 지금 상태를 다시 읽는다. 받는 사이 지난 메시지가 앞에 붙었을 수 있다. */
    private fun appendMessages(fresh: List<ChatMessage>) {
        _messages.update { state ->
            val now = state.dataOrNull ?: return@update state
            LoadState.Loaded(mergeMessages(now, fresh))
        }
    }

    private fun mergeMessages(current: List<ChatMessage>, fresh: List<ChatMessage>): List<ChatMessage> =
        (current + fresh).distinctBy { it.id }
            .sortedWith(compareBy<ChatMessage> { it.id.toLongOrNull() ?: Long.MAX_VALUE }.thenBy { it.id })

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
                    val now = state.dataOrNull ?: emptyList()
                    LoadState.Loaded(mergeMessages(now, listOf(msg)))
                }
                _lastSentMessageId.value = msg.id
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _input.compareAndSet("", text)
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
            id > 0 && _messages.value.dataOrNull?.any { it.id.toLongOrNull() == id } == true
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

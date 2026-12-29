package com.dasisiheung.android.feature.explore

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dasisiheung.android.core.data.LoadState
import com.dasisiheung.android.core.data.dataOrNull
import com.dasisiheung.android.core.data.updateLoaded
import com.dasisiheung.android.core.data.explore.Application
import com.dasisiheung.android.core.data.explore.ApplicationRepository
import com.dasisiheung.android.core.data.explore.ChatMessage
import com.dasisiheung.android.core.data.explore.ChatRoom
import com.dasisiheung.android.core.data.explore.ChatRoomRepository
import com.dasisiheung.android.core.data.explore.PriceAgreement
import com.dasisiheung.android.core.data.loadInto
import com.dasisiheung.android.core.data.remote.ApiException
import com.dasisiheung.android.core.data.tryOrNull
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import javax.inject.Inject

/** 대화방이 열려 있는 동안 새 메시지를 묻는 간격(서버 안내: 5초). */
const val CHAT_POLL_MS = 5_000L

// ── USR-06 1:1 대화방 ───────────────────────────────────────

@HiltViewModel
class ChatRoomViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val rooms: ChatRoomRepository,
    private val applications: ApplicationRepository,
) : ViewModel() {
    private val id: String = savedStateHandle[ExploreRoutes.ARG_ID] ?: ""
    private val _room = MutableStateFlow<LoadState<ChatRoom>>(LoadState.Pending)
    val room: StateFlow<LoadState<ChatRoom>> = _room.asStateFlow()
    private val _input = MutableStateFlow("")
    val input: StateFlow<String> = _input.asStateFlow()
    /** 대화에 묶인 신청. 가격 제안 시트의 '이용 기간'에 쓴다. */
    private val _application = MutableStateFlow<Application?>(null)
    val application: StateFlow<Application?> = _application.asStateFlow()
    /** 차단하면 서로 메시지를 보낼 수 없다(BLOCK 차단 확인). */
    private val _blocked = MutableStateFlow(false)
    val blocked: StateFlow<Boolean> = _blocked.asStateFlow()

    /** 보내기·가격 제안이 실패했을 때 화면에 한 번 알릴 문구. */
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()
    fun consumeError() { _error.value = null }

    init {
        load()
        viewModelScope.launch {
            room.collect { s ->
                // 이전에 차단한 상대면 들어오자마자 입력을 막는다.
                if (s.dataOrNull?.blocked == true) _blocked.value = true
                val appId = s.dataOrNull?.applicationId ?: return@collect
                if (_application.value?.id != appId) _application.value = tryOrNull { applications.application(appId) }
            }
        }
    }

    private fun load() = viewModelScope.loadInto(_room) { rooms.room(id) }

    fun retry() {
        if (_room.value == LoadState.Failed) load()
    }

    /** 새 메시지를 한 번 물어본다. 화면이 RESUMED 상태인 동안 [CHAT_POLL_MS]마다 화면이 부른다(서버는 웹소켓 없이 5초 폴링을 안내한다). */
    suspend fun pollNewMessages() {
        val loaded = _room.value.dataOrNull ?: return
        val fresh = tryOrNull { rooms.newMessages(id, loaded.messages.lastOrNull()?.id) }.orEmpty()
        if (fresh.isNotEmpty()) appendMessages(fresh)
        // 내 메시지가 있을 때만 상대의 읽음 위치를 다시 확인한다(서버가 안 주면 null이라 아무 일도 없다).
        if (loaded.messages.any { it.mine } || fresh.any { it.mine }) {
            val read = tryOrNull { rooms.counterpartLastRead(id) }
            if (read != null) _room.updateLoaded { if (it.counterpartLastReadMessageId != read) it.copy(counterpartLastReadMessageId = read) else it }
        }
        acknowledgeVisibleMessages()
    }

    private var visibleMessageId: Long? = null
    private var acknowledgedMessageId = 0L
    private val readMutex = Mutex()

    /** 화면이 RESUMED 상태일 때 뷰포트에 보이는 가장 최신 상대 메시지 번호(없으면 null). */
    suspend fun visibleMessagesChanged(lastId: Long?) {
        visibleMessageId = lastId?.takeIf { messageId ->
            messageId > 0 && _room.value.dataOrNull?.messages?.any { !it.mine && it.id.toLongOrNull() == messageId } == true
        }
        if (visibleMessageId != null) acknowledgeVisibleMessages()
    }

    /** 실패한 읽음 처리는 화면이 RESUMED 상태인 다음 폴링에서 다시 시도한다. */
    private suspend fun acknowledgeVisibleMessages() {
        readMutex.lock()
        try {
            val messageId = visibleMessageId ?: return
            if (messageId <= acknowledgedMessageId) return
            try {
                rooms.markRead(id, messageId)
                acknowledgedMessageId = maxOf(acknowledgedMessageId, messageId)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // 실패 시 워터마크를 유지하고 다음 RESUMED 폴링에서 다시 시도한다.
            }
        } finally {
            readMutex.unlock()
        }
    }

    private fun appendMessages(list: List<ChatMessage>) = _room.updateLoaded { room ->
        val known = room.messages.map { it.id }.toSet()
        room.copy(messages = room.messages + list.filter { it.id !in known })
    }

    fun onInput(v: String) { _input.value = v.take(1_000) }

    /** 보내기(USR-06 메시지 보낸 뒤). */
    fun send() {
        val text = _input.value.trim()
        if (text.isEmpty() || _blocked.value) return
        _input.value = ""
        viewModelScope.launch {
            var blockedMessage: String? = null
            val msg = try {
                rooms.send(id, text)
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                // 한 사람이라도 차단했으면 서버가 403 BLOCKED_MEMBER로 막는다(누가 차단했는지는 알려 주지 않는다).
                if (e.code == "BLOCKED_MEMBER") blockedMessage = e.message
                null
            } catch (e: Exception) {
                null
            }
            if (msg != null) appendMessages(listOf(msg)) else {
                // 보내지 못했다: 쓰던 글을 돌려 놓는다.
                if (_input.value.isEmpty()) _input.value = text
                _error.value = blockedMessage ?: "메시지를 보내지 못했어요. 잠시 뒤 다시 시도해 주세요."
            }
        }
    }

    /** 가격 제안 보내기 → TOAST 가격 제안 전송. */
    fun proposePrice(price: Int, note: String, onSent: () -> Unit) = viewModelScope.launch {
        try {
            rooms.proposePrice(id, price, note)
            onSent()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _error.value = (e as? ApiException)?.message ?: "가격 제안을 보내지 못했어요. 잠시 뒤 다시 시도해 주세요."
        }
    }

    /** 차단하기 → TOAST 차단 완료. */
    fun block(onBlocked: () -> Unit) = viewModelScope.launch {
        if (tryOrNull { rooms.block(id) } == null) {
            _error.value = "차단하지 못했어요. 잠시 뒤 다시 시도해 주세요."
            return@launch
        }
        _blocked.value = true
        _input.value = ""
        onBlocked()
    }

    /** '제안 동의하고 신청서 고치기' → CHAT 가격 합의 반영. */
    fun acceptAgreement(onApplied: (applicationId: String, agreement: PriceAgreement) -> Unit) = viewModelScope.launch {
        val r = _room.value.dataOrNull ?: return@launch
        val appId = r.applicationId ?: return@launch
        val agreement = r.agreement ?: return@launch
        if (tryOrNull { applications.applyAgreement(appId, agreement) } == null) {
            _error.value = "제안을 반영하지 못했어요. 잠시 뒤 다시 시도해 주세요."
            return@launch
        }
        onApplied(appId, agreement)
    }
}

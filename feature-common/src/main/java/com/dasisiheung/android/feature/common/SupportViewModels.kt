package com.dasisiheung.android.feature.common

import com.dasisiheung.android.core.data.LoadState
import com.dasisiheung.android.core.data.loadInto
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dasisiheung.android.core.data.common.PendingBackendException
import com.dasisiheung.android.core.data.common.AuthenticatedSession
import com.dasisiheung.android.core.data.common.BlockedUser
import com.dasisiheung.android.core.data.common.Faq
import com.dasisiheung.android.core.data.common.MyReport
import com.dasisiheung.android.core.data.common.Notice
import com.dasisiheung.android.core.data.common.SupportRepository
import com.dasisiheung.android.core.data.remote.UploadRejectedException
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

// ── SET-04~08 고객 지원·개인정보 ────────────────────────────

@HiltViewModel
class NoticesViewModel @Inject constructor(private val support: SupportRepository) : ViewModel() {
    private val _state = MutableStateFlow<LoadState<List<Notice>>>(LoadState.Pending)
    val state: StateFlow<LoadState<List<Notice>>> = _state.asStateFlow()
    init { load() }
    private fun load() = viewModelScope.loadInto(_state) { support.notices() }
    fun retry() {
        if (_state.value == LoadState.Failed) load()
    }
}

/** Opens one notice; the list is not reloaded for it. null means "gone". */
@HiltViewModel
class NoticeDetailViewModel @Inject constructor(private val support: SupportRepository, savedStateHandle: SavedStateHandle) : ViewModel() {
    private val id = savedStateHandle.get<String>(CommonRoutes.ARG_ID).orEmpty()
    private val _state = MutableStateFlow<LoadState<Notice?>>(LoadState.Pending)
    val state: StateFlow<LoadState<Notice?>> = _state.asStateFlow()
    init { load() }
    private fun load() = viewModelScope.loadInto(_state) { support.notice(id) }
    fun retry() {
        if (_state.value == LoadState.Failed) load()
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
    fun retry() {
        if (_state.value == LoadState.Failed) reload()
    }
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

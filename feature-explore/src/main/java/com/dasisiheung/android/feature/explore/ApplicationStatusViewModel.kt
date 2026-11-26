package com.dasisiheung.android.feature.explore

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dasisiheung.android.core.data.LoadState
import com.dasisiheung.android.core.data.explore.Application
import com.dasisiheung.android.core.data.explore.ApplicationRepository
import com.dasisiheung.android.core.data.explore.CancelResult
import com.dasisiheung.android.core.data.loadInto
import com.dasisiheung.android.core.data.remote.ApiException
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

// ── USR-05 신청 상태 · CANCEL ───────────────────────────────

/** 신청 상세에서 띄우는 확인창. */
enum class StatusDialog { CancelApplication, CancelReservation, NeedsNegotiation, AcceptOffer, RejectOffer, CounterOffer }

@HiltViewModel
class ApplicationStatusViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val applications: ApplicationRepository,
) : ViewModel() {
    private val id: String = savedStateHandle[ExploreRoutes.ARG_ID] ?: ""
    private val _app = MutableStateFlow<LoadState<Application>>(LoadState.Pending)
    val app: StateFlow<LoadState<Application>> = _app.asStateFlow()
    private val _dialog = MutableStateFlow<StatusDialog?>(null)
    val dialog: StateFlow<StatusDialog?> = _dialog.asStateFlow()
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    init { load() }

    private fun load() = viewModelScope.loadInto(_app) { checkNotNull(applications.application(id)) }

    fun retry() {
        if (_app.value == LoadState.Failed) load()
    }

    fun showDialog(d: StatusDialog?) { _dialog.value = d }

    /** 제안을 수락·역제안했는데 서버가 거절했을 때 화면에 한 번 알릴 문구. */
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    private val _messageIsError = MutableStateFlow(false)
    val messageIsError: StateFlow<Boolean> = _messageIsError.asStateFlow()
    fun consumeMessage() { _message.value = null }

    /** 제공자가 보낸 제안 수락. 성공하면 신청을 다시 받아 합의 상태를 보여 준다. */
    fun acceptOffer() = respond("제안을 수락했어요. 합의한 금액으로 진행돼요.") { applications.acceptOffer(id) }

    /** 제공자가 보낸 제안 거절. 신청은 검토 중으로 남고 다시 제안할 수 있다. */
    fun rejectOffer(note: String = "") = respond("제안을 거절했어요. 새 가격을 제안하거나 대화로 조율할 수 있어요.") {
        applications.rejectOffer(id, note)
    }

    /** 제공자의 제안에 다시 제안(역제안). */
    fun counterOffer(amount: Int, note: String) = respond("다시 제안을 보냈어요. 제공자의 답변을 기다려요.") { applications.counterOffer(id, amount, note) }

    private fun respond(success: String, call: suspend () -> Application) = viewModelScope.launch {
        if (_busy.value) return@launch
        _busy.value = true
        try {
            call()
            // 제안 내역·협상 상태는 서버 값으로 다시 받는다.
            applications.application(id)?.let { _app.value = LoadState.Loaded(it) }
            _messageIsError.value = false
            _message.value = success
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiException) {
            _messageIsError.value = true
            _message.value = e.message
        } catch (e: Exception) {
            _messageIsError.value = true
            _message.value = "처리하지 못했어요. 잠시 뒤 다시 시도해 주세요."
        } finally {
            _busy.value = false
        }
    }

    /** '신청 취소하기' → 확인창 → 취소(CANCEL 신청 취소 완료). */
    fun cancelApplication(onDone: () -> Unit) = viewModelScope.launch {
        if (_busy.value) return@launch
        _dialog.value = null
        _busy.value = true
        try {
            applications.cancelApplication(id)
            onDone()
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiException) {
            _messageIsError.value = true
            _message.value = e.message.ifBlank { "신청을 취소하지 못했어요. 잠시 뒤 다시 시도해 주세요." }
        } catch (_: Exception) {
            _messageIsError.value = true
            _message.value = "신청을 취소하지 못했어요. 잠시 뒤 다시 시도해 주세요."
        } finally {
            _busy.value = false
        }
    }

    /** '예약 취소하기' → 확인창 → 3일 전이면 취소, 지났으면 '제공자와 협의가 필요해요'. */
    fun cancelReservation(onDone: () -> Unit) = viewModelScope.launch {
        if (_busy.value) return@launch
        _dialog.value = null
        _busy.value = true
        val result = try {
            applications.cancelReservation(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiException) {
            _messageIsError.value = true
            _message.value = e.message.ifBlank { "예약을 취소하지 못했어요. 잠시 뒤 다시 시도해 주세요." }
            null
        } catch (_: Exception) {
            _messageIsError.value = true
            _message.value = "예약을 취소하지 못했어요. 잠시 뒤 다시 시도해 주세요."
            null
        } finally {
            _busy.value = false
        }
        when (result) {
            CancelResult.CANCELED -> onDone()
            CancelResult.NEEDS_NEGOTIATION -> _dialog.value = StatusDialog.NeedsNegotiation
            null -> Unit
        }
    }
}

package com.dasisiheung.android.feature.provider

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ReviewConfirm { Approve, Reject }

sealed interface ProviderScreen {
    data object Home : ProviderScreen
    data class Requests(val tab: RequestStatus = RequestStatus.Pending) : ProviderScreen
    data class Review(val requestId: String, val confirm: ReviewConfirm? = null) : ProviderScreen
    data class Register(val step: Int = 0) : ProviderScreen
}

data class ProviderUiState(
    val loading: Boolean = true,
    val error: String? = null,
    val submitting: Boolean = false,
    val spaces: List<Space> = emptyList(),
    val requests: List<SpaceRequest> = emptyList(),
    val stack: List<ProviderScreen> = listOf(ProviderScreen.Home),
    val draft: SpaceDraft = SpaceDraft(),
    val draftError: String? = null,
    val toast: String? = null,
    val attachmentBusy: Boolean = false,
    val attachmentError: String? = null,
    /** Per photo URI; bumped only when that photo is reselected or rechecked, so its thumbnail alone re-decodes. */
    val previewTokens: Map<String, Int> = emptyMap(),
    /** Reject dialog input for the open review; kept after a failed reject, cleared on success or another review. */
    val rejectReason: String = "",
    val rejectError: String? = null,
    /** The latest request-list refresh failed, so statuses and counts may be outdated; the UI offers a retry. */
    val requestsStale: Boolean = false,
    /** Plan of the open review, when its list row came without one; [reviewPlanFailed] offers a retry. */
    val reviewPlan: String? = null,
    val reviewPlanFailed: Boolean = false,
    val registrationAvailable: Boolean = true,
) {
    // Plan, reject reason, error texts and the lists' contents are not printed; the lists redact themselves.
    override fun toString() = "ProviderUiState(loading=$loading, screen=$screen, spaces=${spaces.size}, requests=${requests.size})"

    val screen get() = stack.last()
    val pendingCount get() = requests.count { it.status == RequestStatus.Pending }
    /** Root tab owning the stack; the bottom bar shows only on that root, never over registration/review flows. */
    val rootTab get() = if (stack.first() is ProviderScreen.Requests) ProviderTab.Requests else ProviderTab.MySpace
    val showsTabBar get() = stack.size == 1
}

class ProviderViewModel(
    private val repo: ProviderRepository,
    private val saved: SavedStateHandle = SavedStateHandle(),
    private val attachmentReader: ProviderAttachmentReader = UnavailableAttachmentReader,
) : ViewModel() {
    // Survives process death: the root tab, its request filter, the registration draft and its step. Other screens restart at their root.
    // Only a visible tab is restored; names saved by older builds (Confirmed/AutoCancelled) fall back to Pending.
    private var requestsFilter = RequestStatus.tabs.firstOrNull { it.name == saved.get<Any?>(KEY_FILTER) } ?: RequestStatus.Pending
    private val _state = run {
        // Older builds saved unbounded text; repair it once here, before the UI or SavedStateHandle sees it.
        val restored = (saved.get<Any?>(KEY_DRAFT) as? SpaceDraft)?.forRestore()
        val draft = restored?.bounded()
        MutableStateFlow(
            ProviderUiState(
                draft = draft ?: SpaceDraft(),
                stack = listOfNotNull(
                    if (saved.get<Any?>(KEY_ROOT) == ProviderTab.Requests.name) ProviderScreen.Requests(requestsFilter) else ProviderScreen.Home,
                    (saved.get<Any?>(KEY_STEP) as? Int)?.takeIf { repo.registrationAvailable }?.let { ProviderScreen.Register(it.coerceIn(0, LAST_STEP)) },
                ),
                registrationAvailable = repo.registrationAvailable,
                toast = if (draft != restored) "일부 입력이 너무 길어 줄였어요" else null,
            )
        )
    }
    val state: StateFlow<ProviderUiState> = _state

    private var loadJob: Job? = null
    private var attachmentJob: Job? = null
    private var planJob: Job? = null
    private var attachmentRevision = 0
    /** Bumped per dataset by every completed mutation, so an earlier load cannot overwrite that dataset only. */
    private var spacesRevision = 0
    private var requestsRevision = 0
    /** Ticket of every request-list read (load or refresh) and of the newest one applied, so reads land in start order. */
    private var requestReads = 0
    private var appliedRead = 0
    /**
     * Request link waiting for a load to settle, so it is judged against a real list. Dropped by any later user
     * navigation; not saved, since a link is a one-shot host event that a recreated host delivers again.
     */
    private var deferredLink: String? = null

    init {
        load()
        viewModelScope.launch {
            _state.collect {
                saved[KEY_DRAFT] = it.draft
                saved[KEY_STEP] = (it.screen as? ProviderScreen.Register)?.step
                saved[KEY_ROOT] = it.rootTab.name
                saved[KEY_FILTER] = requestsFilter.name
            }
        }
        viewModelScope.launch { repo.sessionEnded.take(1).collect { endSession() } }
    }

    /** The identity is gone: this VM never works again, and nothing of that account stays in memory or saved state. */
    private fun endSession() {
        viewModelScope.cancel()
        _state.value = ProviderUiState(loading = false, registrationAvailable = repo.registrationAvailable)
        saved.keys().forEach { saved.remove<Any?>(it) }
    }

    /** 401/403 on a read: what this account saw must not stay on screen. The root shows why and can retry. */
    private fun denied(message: String?) {
        spacesRevision++
        requestsRevision++
        deferredLink = null
        _state.update {
            it.copy(loading = false, error = message, spaces = emptyList(), requests = emptyList(), requestsStale = false,
                reviewPlan = null, stack = listOf(it.stack.first()))
        }
    }

    fun load() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            val spacesAt = spacesRevision
            val requestsAt = requestsRevision
            val ticket = ++requestReads
            val spaces = try {
                repo.spaces()
            } catch (e: CancellationException) {
                throw e
            } catch (e: ProviderAccessException) {
                return@launch denied(e.message)
            } catch (_: Exception) {
                return@launch _state.update { it.copy(loading = false, error = "내 공간을 불러오지 못했어요") }
            }
            val requests = try {
                repo.requests()
            } catch (e: CancellationException) {
                throw e
            } catch (e: ProviderAccessException) {
                return@launch denied(e.message)
            } catch (_: Exception) {
                // A request failure only counts if no newer read or mutation has already replaced this list since.
                val superseded = requestsAt != requestsRevision || ticket < appliedRead
                _state.update {
                    it.copy(loading = false, spaces = if (spacesAt == spacesRevision) spaces else it.spaces,
                        error = if (superseded) it.error else "내 공간을 불러오지 못했어요")
                }
                return@launch settleDeferredLink()
            }
            // A dataset a mutation (or, for requests, a newer read) already replaced is stale; the other one is still applied.
            val applyRequests = claimRead(ticket, requestsAt)
            _state.update {
                (if (applyRequests) it.withRequests(requests).copy(requestsStale = false) else it)
                    .copy(loading = false, spaces = if (spacesAt == spacesRevision) spaces else it.spaces)
            }
            settleDeferredLink()
        }
    }

    /** After a load settled: a failed one keeps the link for the retry, since its list says nothing about the request. */
    private fun settleDeferredLink() {
        val s = _state.value
        if (s.loading || s.error != null) return
        val id = deferredLink ?: return
        deferredLink = null
        open(ProviderScreen.Review(id))
    }

    /**
     * A request-list read may be applied only if no local mutation happened since it started and no read started
     * later was already applied; claiming it records it as the newest applied read.
     */
    private fun claimRead(ticket: Int, revisionAtStart: Int): Boolean {
        if (revisionAtStart != requestsRevision || ticket < appliedRead) return false
        appliedRead = ticket
        return true
    }

    /**
     * Re-reads the request list only, without the full-screen spinner: after a decision, after a refused decision and
     * from the stale-list retry. A failure marks the list stale unless a newer read or mutation already superseded it;
     * so does a cancellation (quietly, no toast), since the list may still hold rows the server closed.
     */
    private suspend fun refreshRequests() {
        val at = requestsRevision
        val ticket = ++requestReads
        fun current() = at == requestsRevision && ticket > appliedRead
        val fresh = try {
            repo.requests()
        } catch (e: CancellationException) {
            if (current()) _state.update { it.copy(requestsStale = true) }
            throw e
        } catch (e: ProviderAccessException) {
            return denied(e.message)
        } catch (_: Exception) {
            if (current()) _state.update { it.copy(requestsStale = true, toast = "목록을 새로 불러오지 못했어요") }
            return
        }
        if (claimRead(ticket, at)) _state.update { it.withRequests(fresh).copy(requestsStale = false) }
    }

    /** Retry for a stale request list. Only reads; a decision that already succeeded is never sent again. */
    fun retryRequests() {
        viewModelScope.launch { refreshRequests() }
    }

    /**
     * Applies a fetched request list. A review only makes sense for a pending request: one that vanished would render
     * blank, and one decided elsewhere (decisions stay in the list) would offer actions that do nothing; both are dropped.
     */
    private fun ProviderUiState.withRequests(fresh: List<SpaceRequest>): ProviderUiState {
        val gone = stack.filterIsInstance<ProviderScreen.Review>()
            .filter { s -> fresh.none { r -> r.id == s.requestId && r.status == RequestStatus.Pending } }
        val toast = when {
            gone.isEmpty() -> toast
            gone.any { s -> fresh.any { r -> r.id == s.requestId } } -> "이미 처리된 신청이에요"
            else -> "신청을 찾을 수 없어요"
        }
        return copy(requests = fresh, stack = stack - gone.toSet(), toast = toast)
    }

    /** Ignored while submitting and when the same kind of screen is already on top, so a double tap cannot stack it twice. */
    fun open(screen: ProviderScreen) {
        val s = _state.value
        if (s.submitting || s.screen::class == screen::class) return
        // A stale row tap can name a request a refresh already removed or decided.
        if (screen is ProviderScreen.Review && !isPending(screen.requestId)) return _state.update { it.copy(toast = "신청을 찾을 수 없어요") }
        if (screen is ProviderScreen.Register && !s.registrationAvailable) return _state.update { it.copy(toast = "공간 등록은 아직 앱에서 준비 중이에요") }
        if (screen !is ProviderScreen.Register) cancelAttachmentWork()
        deferredLink = null
        _state.update {
            val review = screen is ProviderScreen.Review
            it.copy(stack = it.stack + screen, draftError = null,
                rejectReason = if (review) "" else it.rejectReason, rejectError = if (review) null else it.rejectError)
        }
        if (screen is ProviderScreen.Review) loadReviewPlan(screen.requestId)
    }

    /** The list row has no plan on the live server; it is fetched for the open review only and never blocks a decision. */
    private fun loadReviewPlan(id: String) {
        planJob?.cancel()
        _state.update { it.copy(reviewPlan = null, reviewPlanFailed = false) }
        if (_state.value.requests.firstOrNull { it.id == id }?.plan != null) return
        fun stillOpen() = (_state.value.screen as? ProviderScreen.Review)?.requestId == id
        planJob = viewModelScope.launch {
            try {
                val plan = repo.request(id).plan
                if (stillOpen()) _state.update { it.copy(reviewPlan = plan.orEmpty()) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ProviderAccessException) {
                denied(e.message)
            } catch (_: Exception) {
                if (stillOpen()) _state.update { it.copy(reviewPlanFailed = true) }
            }
        }
    }

    fun retryReviewPlan() {
        (_state.value.screen as? ProviderScreen.Review)?.let { loadReviewPlan(it.requestId) }
    }

    /** Returns false when already at the root so the caller can exit the provider flow. */
    fun back(): Boolean {
        val s = _state.value
        if (s.submitting) return true
        val top = s.screen
        when {
            top is ProviderScreen.Review && top.confirm != null -> cancelConfirm()
            top is ProviderScreen.Register && top.step > 0 -> replaceTop(ProviderScreen.Register(top.step - 1))
            s.stack.size > 1 -> {
                if (top is ProviderScreen.Register) cancelAttachmentWork()
                _state.update { it.copy(stack = it.stack.dropLast(1), draftError = null) }
            }
            // Standard Android tabs: back from a non-start root returns to the start tab before leaving.
            top is ProviderScreen.Requests -> selectTab(ProviderTab.MySpace)
            else -> return false
        }
        return true
    }

    fun selectRequestTab(tab: RequestStatus) {
        val s = _state.value
        if (s.submitting || s.screen !is ProviderScreen.Requests || tab !in RequestStatus.tabs) return
        requestsFilter = tab
        deferredLink = null
        replaceTop(ProviderScreen.Requests(tab))
    }

    /**
     * "받은 신청 검토" shortcut: always the pending list, not the remembered filter. Root-only like the bar, and the
     * remembered filter changes only when the visible list does, so a refused call leaves no hidden state behind.
     */
    fun showPendingRequests() {
        val s = _state.value
        if (s.submitting || !s.showsTabBar) return
        if (s.rootTab == ProviderTab.Requests) return selectRequestTab(RequestStatus.Pending)
        requestsFilter = RequestStatus.Pending
        selectTab(ProviderTab.Requests)
    }

    /**
     * Bottom-bar selection. Only roots switch, so registration drafts, review dialogs and in-flight work are never
     * dropped; re-selecting the active tab is a no-op (no duplicate root). Provider roots only: Chat/My are host-owned
     * and go through [onBottomTab], which knows whether the host wired them.
     */
    internal fun selectTab(tab: ProviderTab) {
        val s = _state.value
        if (s.submitting || !s.showsTabBar || tab == ProviderTab.Chat || tab == ProviderTab.My || tab == s.rootTab) return
        val root = if (tab == ProviderTab.Requests) ProviderScreen.Requests(requestsFilter) else ProviderScreen.Home
        deferredLink = null
        _state.update { it.copy(stack = listOf(root), draftError = null) }
    }

    /** A host-owned destination (Chat/My) has no host screen wired; the current screen and drafts stay as they are. */
    private fun hostUnavailable(tab: ProviderTab) = _state.update { it.copy(toast = "${tab.label} 화면은 아직 연결되지 않았어요") }

    /**
     * Single gate for every bottom-bar tap, host-owned tabs included. State is read at tap time, so a callback the
     * renderer retained or deferred cannot leave registration, review, a dialog or an in-flight submit.
     */
    fun onBottomTab(tab: ProviderTab, host: ((ProviderTab) -> Unit)?) {
        val s = _state.value
        if (s.submitting || !s.showsTabBar) return
        if (tab != ProviderTab.Chat && tab != ProviderTab.My) return selectTab(tab)
        if (host == null) return hostUnavailable(tab)
        deferredLink = null
        host(tab)
    }

    /**
     * Host → provider: show [tab] when the host comes back from its own screen (e.g. 내 공간 tapped on the common 마이).
     * The current root keeps its stack; another provider root opens only from a root, so a registration, review or
     * submit is never dropped. Returns whether [tab] is now the provider's root; Chat/My are host-owned and return false.
     */
    fun showRoot(tab: ProviderTab): Boolean {
        deferredLink = null
        // selectTab refuses Chat/My, and rootTab is never one of them.
        if (tab != _state.value.rootTab) selectTab(tab)
        return _state.value.rootTab == tab
    }

    /**
     * Host → provider: open the review of [requestId] (a common screen's application link). Only from a root, like
     * the bar; a request that is gone or already decided says so via [open]. Returns whether that review is shown now.
     * While a load is running or has failed the list cannot answer, so the link waits on the Requests root (spinner or
     * retry) for the load to succeed; the newest link wins and any later navigation drops it.
     */
    fun openRequest(requestId: String): Boolean {
        if (!showRoot(ProviderTab.Requests) || !_state.value.showsTabBar) return false
        if (_state.value.loading || _state.value.error != null) {
            deferredLink = requestId
            return false
        }
        open(ProviderScreen.Review(requestId))
        return (_state.value.screen as? ProviderScreen.Review)?.requestId == requestId
    }

    /** HST-04 "채팅": the host owns the conversation screen; without one the action says so. */
    fun openChat(requestId: String, host: ((String) -> Unit)?) {
        val s = _state.value
        val review = s.screen as? ProviderScreen.Review ?: return
        if (s.submitting || review.confirm != null || review.requestId != requestId) return
        host?.invoke(requestId) ?: hostUnavailable(ProviderTab.Chat)
    }

    fun askApprove() = ask(ReviewConfirm.Approve)
    fun askReject() = ask(ReviewConfirm.Reject)

    fun cancelConfirm() {
        val review = _state.value.screen as? ProviderScreen.Review ?: return
        if (!_state.value.submitting) replaceTop(review.copy(confirm = null))
    }

    fun confirmApprove() = act(ReviewConfirm.Approve, "승인했어요. 겹치는 신청은 자동 마감됐어요") { repo.approve(it) }

    /**
     * Reject dialog input. Like the draft fields, growth past the limit is refused with an error. The limit is judged
     * on the trimmed text that is sent, with a raw bound so surrounding whitespace cannot grow without end.
     */
    fun editRejectReason(text: String) {
        val s = _state.value
        if (s.submitting || (s.screen as? ProviderScreen.Review)?.confirm != ReviewConfirm.Reject) return
        val tooLong = text.trim().length > MAX_REJECT_REASON || text.length > MAX_REJECT_REASON * 2
        // Growth of either length counts: replacing padding with text keeps the raw length but grows the trimmed one.
        val grows = text.length > s.rejectReason.length || text.trim().length > s.rejectReason.trim().length
        if (tooLong && grows) {
            return _state.update { it.copy(rejectError = "거절 사유는 ${MAX_REJECT_REASON}자까지 쓸 수 있어요") }
        }
        _state.update { it.copy(rejectReason = text, rejectError = null) }
    }

    /** Sends the trimmed reason; an invalid one keeps the dialog open with the error instead of calling the server. */
    fun confirmReject() {
        val s = _state.value
        if ((s.screen as? ProviderScreen.Review)?.confirm != ReviewConfirm.Reject || s.submitting) return
        rejectReasonError(s.rejectReason)?.let { error -> return _state.update { it.copy(rejectError = error) } }
        val reason = s.rejectReason.trim()
        act(ReviewConfirm.Reject, "신청을 거절했어요") { repo.reject(it, reason) }
    }

    private fun ask(kind: ReviewConfirm) {
        val s = _state.value
        val review = s.screen as? ProviderScreen.Review ?: return
        if (s.submitting || !isPending(review.requestId)) return
        _state.update { it.copy(stack = it.stack.dropLast(1) + review.copy(confirm = kind), draftError = null, rejectError = null) }
    }

    private fun isPending(id: String) = _state.value.requests.any { it.id == id && it.status == RequestStatus.Pending }

    /**
     * Runs only with the matching confirmation open on a still-pending request; one action at a time. The server
     * answers with the decided request only: that is shown at once, then the list is fetched for the requests it
     * closed and the counts.
     */
    private fun act(kind: ReviewConfirm, done: String, block: suspend (String) -> SpaceRequest) {
        val s = _state.value
        val review = s.screen as? ProviderScreen.Review ?: return
        if (review.confirm != kind || s.submitting || !isPending(review.requestId)) return
        _state.update { it.copy(submitting = true, stack = it.stack.dropLast(1) + review.copy(confirm = null)) }
        viewModelScope.launch {
            val decided = try {
                block(review.requestId)
            } catch (e: CancellationException) {
                _state.update { it.copy(submitting = false) }
                throw e
            } catch (e: Exception) {
                val answered = e is ApprovalBlockedException || e is ProviderAccessException || e is DecisionOutcomeUnknownException
                val msg = if (answered) e.message else "처리하지 못했어요. 다시 시도해 주세요"
                _state.update { it.copy(submitting = false, toast = msg) }
                // This list may disagree with the server (refused, or possibly applied): read it again. The decision is never resent.
                if (answered) refreshRequests()
                return@launch
            }
            requestsRevision++
            // The decided request no longer has a review, wherever it sits in the stack.
            _state.update {
                it.copy(submitting = false, requests = it.requests.map { r -> if (r.id == decided.id) decided else r },
                    toast = done, rejectReason = "", rejectError = null,
                    stack = it.stack.filterNot { s -> s is ProviderScreen.Review && s.requestId == review.requestId })
            }
            // Outside the decision's cleanup: by now another decision may hold the lock, and a cancelled refresh must not
            // release it. Until this lands, requests the server closed still read as pending.
            refreshRequests()
        }
    }

    /**
     * Ignored while a submit is in flight: the submitted snapshot is final and the draft is reset on success.
     * An edit that makes a field over-limit is refused with an error, so neither saved state nor the price formatter
     * sees unbounded text; only the fields the edit changed are judged.
     */
    fun editDraft(transform: (SpaceDraft) -> SpaceDraft) {
        if (_state.value.submitting) return
        _state.update {
            val next = transform(it.draft)
            val error = next.inputLimitError(it.draft)
            if (error != null) it.copy(draftError = error) else it.copy(draft = next, draftError = null)
        }
    }

    private fun SpaceDraft.inputLimitError(prev: SpaceDraft): String? {
        fun grew(field: (SpaceDraft) -> String?, limit: Int) = field(this).let { it != null && it != field(prev) && it.length > limit }
        val text = listOf<(SpaceDraft) -> String?>({ it.name }, { it.address }, { it.period }) + Equip.entries.map { e -> { d -> d.equipment[e] } }
        return when {
            listOf<(SpaceDraft) -> String?>({ it.area }, { it.capacity }, { it.pricePerDay }).any { grew(it, MAX_DIGITS) } -> "숫자는 ${MAX_DIGITS}자리까지 입력할 수 있어요"
            text.any { grew(it, MAX_TEXT) } -> "한 칸에 ${MAX_TEXT}자까지 입력할 수 있어요"
            else -> null
        }
    }

    /** Text keeps its leading [MAX_TEXT] chars; a number keeps its leading [MAX_DIGITS] digits only while still a positive Int. */
    private fun SpaceDraft.bounded(): SpaceDraft {
        fun text(v: String) = v.take(MAX_TEXT)
        fun digits(v: String) = if (v.length <= MAX_DIGITS) v else v.take(MAX_DIGITS).takeIf { (it.toIntOrNull() ?: 0) > 0 }.orEmpty()
        return copy(name = text(name), address = text(address), period = text(period), equipment = equipment.mapValues { text(it.value) },
            area = digits(area), capacity = digits(capacity), pricePerDay = digits(pricePerDay))
    }

    fun selectBuildingUse(code: String?, choices: ProviderChoiceState) = editDraft { it.withBuildingUse(code, choices) }

    fun setFacilitySelected(code: String, selected: Boolean, choices: ProviderChoiceState) =
        editDraft { it.withFacility(code, selected, choices) }

    fun clearFacilities() = editDraft { it.copy(facilityCodes = emptySet()) }

    /** Empty/cancelled picker results leave the whole draft, including the old selection, intact. */
    fun selectAttachments(kind: AttachmentKind, uris: List<String>) {
        if (uris.isEmpty() || _state.value.submitting || _state.value.screen !is ProviderScreen.Register) return
        if (kind == AttachmentKind.Photo) {
            val existing = _state.value.draft.photos.map { it.uri }.toSet()
            if (existing.size + uris.distinct().count { it !in existing } > MAX_PHOTOS) {
                return _state.update { it.copy(attachmentError = "사진은 공간당 최대 ${MAX_PHOTOS}장까지 선택할 수 있어요") }
            }
        }
        cancelAttachmentWork()
        val revision = attachmentRevision
        _state.update { it.copy(attachmentBusy = true, attachmentError = null) }
        attachmentJob = viewModelScope.launch {
            try {
                // A batch is applied only after every item passes; cancellation/failure keeps the old draft.
                val selected = uris.distinct().map { inspectAttachment(it, kind) }
                val selectedUris = selected.map { it.uri }.toHashSet()
                if (revision != attachmentRevision) return@launch
                _state.update { state ->
                    val draft = if (kind == AttachmentKind.Proof) state.draft.copy(proof = selected.single())
                        else state.draft.copy(photos = state.draft.photos.filterNot { it.uri in selectedUris } + selected)
                    // Any photo just re-read (also as the proof, when one file plays both roles) re-decodes; others don't.
                    state.copy(draft = draft, draftError = null,
                        previewTokens = state.previewTokens.bump(selectedUris.filter { u -> draft.photos.any { it.uri == u } }))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (revision == attachmentRevision) _state.update {
                    it.copy(attachmentError = (e as? LocalAttachmentException)?.message ?: "파일을 읽지 못했어요. 다시 선택해 주세요")
                }
            } finally {
                if (revision == attachmentRevision) _state.update { it.copy(attachmentBusy = false) }
            }
        }
    }

    fun removeAttachment(file: LocalAttachment) {
        if (_state.value.submitting) return
        cancelAttachmentWork()
        _state.update { it.copy(draft = if (file.kind == AttachmentKind.Proof)
            it.draft.copy(proof = it.draft.proof?.takeUnless { proof -> proof.uri == file.uri })
            else it.draft.copy(photos = it.draft.photos.filterNot { photo -> photo.uri == file.uri }),
            previewTokens = if (file.kind == AttachmentKind.Photo) it.previewTokens - file.uri else it.previewTokens,
            attachmentError = null, draftError = null) }
    }

    fun cancelAttachmentSelection() {
        cancelAttachmentWork()
        _state.update { it.copy(attachmentError = null) }
    }

    fun attachmentPickerUnavailable() = _state.update {
        it.copy(attachmentError = "파일 선택기를 열지 못했어요. 잠시 후 다시 시도해 주세요")
    }

    /**
     * Explicit retry re-reads everything. Host resume passes [onlyIfNeeded] so routine resumes do not re-read
     * already validated files; the final local submission still re-reads every file before submitting.
     */
    fun recheckAttachments(onlyIfNeeded: Boolean = false) {
        val snapshot = _state.value.draft
        if (_state.value.submitting || _state.value.attachmentBusy || (snapshot.proof == null && snapshot.photos.isEmpty())) return
        if (onlyIfNeeded && snapshot.proof?.access != AttachmentAccess.NeedsCheck &&
            snapshot.photos.none { it.access == AttachmentAccess.NeedsCheck }) return
        cancelAttachmentWork()
        val revision = attachmentRevision
        _state.update { it.copy(attachmentBusy = true, attachmentError = null) }
        attachmentJob = viewModelScope.launch {
            try {
                val checked = checkedAttachments(snapshot)
                if (revision == attachmentRevision) _state.update {
                    it.copy(draft = it.draft.copy(proof = checked.proof, photos = checked.photos),
                        previewTokens = it.previewTokens.bump(checked.photos.map { p -> p.uri }))
                }
            } finally {
                if (revision == attachmentRevision) _state.update { it.copy(attachmentBusy = false) }
            }
        }
    }

    private suspend fun inspectAttachment(uri: String, kind: AttachmentKind): LocalAttachment {
        requireContentUri(uri)
        val file = attachmentReader.inspect(uri, kind)
        if (file.uri != uri || file.kind != kind || file.sizeBytes !in 1..kind.maxBytes || file.mimeType !in kind.mimeTypes) {
            throw LocalAttachmentException("파일 정보를 다시 확인해 주세요")
        }
        return file.copy(access = AttachmentAccess.LocalSelected)
    }

    private suspend fun checkedAttachments(draft: SpaceDraft): SpaceDraft {
        suspend fun check(file: LocalAttachment, kind: AttachmentKind): LocalAttachment = try {
            inspectAttachment(file.uri, kind)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            file.copy(access = AttachmentAccess.Unavailable)
        }
        return draft.copy(proof = draft.proof?.let { check(it, AttachmentKind.Proof) },
            photos = draft.photos.map { check(it, AttachmentKind.Photo) })
    }

    private fun cancelAttachmentWork() {
        attachmentRevision++
        attachmentJob?.cancel()
        _state.update { it.copy(attachmentBusy = false) }
    }

    fun goToStep(step: Int) {
        if (_state.value.screen is ProviderScreen.Register && !_state.value.submitting) replaceTop(ProviderScreen.Register(step.coerceIn(0, LAST_STEP)))
    }

    fun nextStep() {
        val s = _state.value
        val step = (s.screen as? ProviderScreen.Register)?.step ?: return
        // Steps 0-2 never read attachments, so a background file check must not block them.
        if (s.submitting || (s.attachmentBusy && step >= ATTACHMENT_STEP)) return
        // Restore and editDraft keep the draft bounded; never advance or submit if that invariant were broken.
        if (s.draft.bounded() != s.draft) return _state.update { it.copy(draftError = "한 칸에 ${MAX_TEXT}자까지 입력할 수 있어요") }
        val error = s.draft.stepError(step)
        if (error != null) return _state.update { it.copy(draftError = error) }
        if (step < LAST_STEP) return replaceTop(ProviderScreen.Register(step + 1))
        // Final gate: every step must still be valid (earlier steps may have been skipped or edited since).
        val firstInvalid = (0 until LAST_STEP).firstOrNull { s.draft.stepError(it) != null }
        if (firstInvalid != null) {
            return _state.update { it.copy(stack = it.stack.dropLast(1) + ProviderScreen.Register(firstInvalid), draftError = it.draft.stepError(firstInvalid)) }
        }
        val snapshot = s.draft
        _state.update { it.copy(submitting = true) }
        viewModelScope.launch {
            try {
                val checked = checkedAttachments(snapshot)
                val attachmentError = checked.stepError(3)
                if (attachmentError != null) {
                    _state.update { it.copy(submitting = false, draft = checked,
                        stack = it.stack.dropLast(1) + ProviderScreen.Register(3), draftError = attachmentError) }
                    return@launch
                }
                val spaces = repo.submit(checked)
                spacesRevision++
                _state.update {
                    it.copy(submitting = false, spaces = spaces, draft = SpaceDraft(), previewTokens = emptyMap(), stack = listOf(ProviderScreen.Home),
                        toast = "검수 요청을 기기 안에서만 모의로 처리했어요")
                }
            } catch (e: CancellationException) {
                _state.update { it.copy(submitting = false) }
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(submitting = false, toast = "제출하지 못했어요. 입력한 내용은 그대로 있어요") }
            }
        }
    }

    /** Leaves registration; the draft is kept for this task (incl. process death) but is not a saved draft: closing the app drops it. */
    fun saveDraftAndExit() {
        if (_state.value.submitting) return
        cancelAttachmentWork()
        _state.update {
            it.copy(stack = it.stack.filterNot { s -> s is ProviderScreen.Register }, draftError = null,
                toast = "앱을 닫으면 작성 중인 내용이 사라져요 (임시저장 미지원)")
        }
    }

    fun toastShown() = _state.update { it.copy(toast = null) }

    /** Validation errors belong to the step that raised them, so any in-place screen change clears them. */
    private fun Map<String, Int>.bump(uris: Collection<String>) = this + uris.associateWith { (this[it] ?: 0) + 1 }

    private fun replaceTop(screen: ProviderScreen) =
        _state.update { it.copy(stack = it.stack.dropLast(1) + screen, draftError = null) }

    companion object {
        const val LAST_STEP = 4
        const val ATTACHMENT_STEP = 3
        /** Technical input bounds (not product rules): free text per field, and the digits of a positive Int. */
        const val MAX_TEXT = 1000
        val MAX_DIGITS = Int.MAX_VALUE.toString().length
        private const val KEY_DRAFT = "provider_draft"
        private const val KEY_STEP = "provider_register_step"
        private const val KEY_ROOT = "provider_root_tab"
        private const val KEY_FILTER = "provider_requests_filter"
    }
}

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
import java.time.LocalDate

class ProviderViewModel(
    private val repo: ProviderRepository,
    private val saved: SavedStateHandle = SavedStateHandle(),
    private val attachmentReader: ProviderAttachmentReader = UnavailableAttachmentReader,
    private val geocoder: SpaceGeocoder = UnavailableSpaceGeocoder,
    private val today: () -> LocalDate = ::providerToday,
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
                editing = saved.get<Any?>("provider_editing") as? Boolean ?: false,
                registrationAvailable = repo.registrationAvailable,
                serverBacked = repo.serverBacked,
                toast = if (draft != restored) "일부 입력이 너무 길어 줄였어요" else null,
                today = today(),
            )
        )
    }
    val state: StateFlow<ProviderUiState> = _state

    private val store = ProviderStore(repo, saved, viewModelScope, _state, today).apply {
        initialDraft = saved.get<Any?>("provider_initial_draft") as? SpaceDraft
        initialDates = initialDraft?.availableDates.orEmpty()
        parkedDraft = (saved.get<Any?>(KEY_PARKED) as? SpaceDraft)?.forRestore()
    }
    /** The parts' only way into work that crosses them; this ViewModel orders it. */
    private val coordinator: ProviderCoordinator = object : ProviderCoordinator {
        override fun denied(message: String?) = this@ProviderViewModel.denied(message)
        override fun load() = this@ProviderViewModel.load()
        override fun open(screen: ProviderScreen) = this@ProviderViewModel.open(screen)
        override fun back(): Boolean = this@ProviderViewModel.back()
        override fun cancelAttachmentWork() = this@ProviderViewModel.cancelAttachmentWork()
        override fun cancelGeocoding() = this@ProviderViewModel.cancelGeocoding()
        override fun closeEditing() = this@ProviderViewModel.closeEditing()
    }
    private val reviews: ProviderReviews = ProviderReviews(store, coordinator)
    private val received: ProviderRequests = ProviderRequests(store, coordinator)
    private val mySpace: ProviderMySpace = ProviderMySpace(store, coordinator)
    private val registration: ProviderRegistration = ProviderRegistration(store, coordinator, attachmentReader, geocoder)

    private var loadJob: Job? = null
    private var active: Boolean
        get() = store.active
        set(value) { store.active = value }
    private var initialDraft: SpaceDraft?
        get() = store.initialDraft
        set(value) { store.initialDraft = value }
    private var initialDates: List<String>
        get() = store.initialDates
        set(value) { store.initialDates = value }
    private var parkedDraft: SpaceDraft?
        get() = store.parkedDraft
        set(value) { store.parkedDraft = value }
    private var spacesRevision: Int
        get() = store.spacesRevision
        set(value) { store.spacesRevision = value }
    private var deferredLink: String?
        get() = store.deferredLink
        set(value) { store.deferredLink = value }

    init {
        load()
        loadOptions()
        _state.value.draft.spaceId?.takeIf { _state.value.editing }?.let { id -> viewModelScope.launch { mySpace.refreshDetail(id) } }
        viewModelScope.launch {
            _state.collect {
                saved[KEY_DRAFT] = it.draft
                saved[KEY_STEP] = (it.screen as? ProviderScreen.Register)?.step
                saved[KEY_ROOT] = it.rootTab.name
                saved[KEY_FILTER] = requestsFilter.name
                saved["provider_editing"] = it.editing
                saved["provider_initial_draft"] = initialDraft
                saved[KEY_PARKED] = parkedDraft
            }
        }
        viewModelScope.launch { repo.sessionEnded.take(1).collect { endSession() } }
    }

    /** The identity is gone: this VM never works again, and nothing of that account stays in memory or saved state. */
    private fun endSession() {
        active = false
        registration.stopGeocoding()
        mySpace.invalidateDetail()
        initialDraft = null
        initialDates = emptyList()
        parkedDraft = null
        viewModelScope.cancel()
        _state.value = ProviderUiState(loading = false, registrationAvailable = false, serverBacked = repo.serverBacked)
        saved.keys().forEach { saved.remove<Any?>(it) }
    }

    /** 401/403 on a read: what this account saw must not stay on screen. The root shows why and can retry. */
    private fun denied(message: String?) {
        cancelGeocoding()
        mySpace.cancelRequestDetails()
        reviews.cancelReads()
        reviews.cancelReply()
        received.cancelPlan()
        received.cancelChat()
        reviews.cancelBadge()
        mySpace.filesChanged = false
        closeEditing()
        spacesRevision++
        received.requestsRevision++
        deferredLink = null
        _state.update {
            it.copy(loading = false, submitting = false, error = message, spaces = emptyList(), requests = emptyList(), requestsStale = false,
                mySpaceRequestDetails = emptyMap(), mySpaceRequestsLoading = false, mySpaceRequestsFailed = false,
                spaceInfo = null, spaceInfoLoading = false, spaceInfoError = null,
                geocoding = false, geocodeError = null, lastGeocodedAddress = null, manualCoordinatesOpen = false,
                reviewPlan = null, reviewPlanFailed = false, reviewOffer = null, rejectReason = "", rejectError = null, offerAmount = "", offerMessage = "",
                offerError = null, offerMessageError = null, offerRejectMessage = "", offerRejectMessageError = null, stack = listOf(it.stack.first()), reviews = emptyList(), reviewsLoading = false,
                reviewsError = null, reviewsFilter = ReviewsFilter(), reviewSpaceChoices = emptyList(), replyText = "", replyError = null, replyOutcomeUnknown = false, unrepliedReviews = null,
                chatOpening = null, pendingChat = null)
        }
    }

    fun load() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            val spacesAt = spacesRevision
            val requestsAt = received.requestsRevision
            val ticket = ++received.requestReads
            val spaces = try {
                repo.spaces()
            } catch (e: CancellationException) {
                throw e
            } catch (e: ProviderAccessException) {
                return@launch denied(e.message)
            } catch (_: Exception) {
                return@launch _state.update { it.copy(loading = false, error = "내 공간을 불러오지 못했어요") }
            }
            if (spacesAt == spacesRevision) _state.update { it.copy(spaces = spaces) }
            val requests = try {
                repo.requests()
            } catch (e: CancellationException) {
                throw e
            } catch (e: ProviderAccessException) {
                return@launch denied(e.message)
            } catch (_: Exception) {
                // A request failure only counts if no newer read or mutation has already replaced this list since.
                val superseded = requestsAt != received.requestsRevision || ticket < received.appliedRead
                _state.update {
                    it.copy(loading = false, spaces = if (spacesAt == spacesRevision) spaces else it.spaces,
                        error = if (superseded) it.error else "내 공간을 불러오지 못했어요")
                }
                return@launch settleDeferredLink()
            }
            // A dataset a mutation (or, for requests, a newer read) already replaced is stale; the other one is still applied.
            val applyRequests = received.claimRead(ticket, requestsAt)
            _state.update {
                (if (applyRequests) it.withRequests(requests).copy(requestsStale = false) else it)
                    .copy(loading = false, spaces = if (spacesAt == spacesRevision) spaces else it.spaces, today = today())
            }
            settleDeferredLink()
            received.readOfferIfItsTurnChanged()
            reviews.refreshReviewBadge()
        }
    }

    /** After a load settled: a failed one keeps the link for the retry, since its list says nothing about the request. */
    private fun settleDeferredLink() {
        val s = _state.value
        if (s.loading || s.error != null) return
        val id = deferredLink ?: return
        deferredLink = null
        openRequest(id)
    }

    // Received requests (list reads, decisions, offers, chat): ProviderRequests.
    fun retryRequests() = received.retryRequests()
    fun openPendingRequest(id: String) = received.openPendingRequest(id)

    /** Ignored while submitting and when the same kind of screen is already on top, so a double tap cannot stack it twice. */
    fun open(screen: ProviderScreen) {
        val s = _state.value
        if (s.submitting || s.detailLoading || s.screen::class == screen::class) return
        // A stale row tap can name a request a refresh already removed.
        if (screen is ProviderScreen.Review && s.requests.none { it.id == screen.requestId }) return _state.update { it.copy(toast = "신청을 찾을 수 없어요") }
        if (screen is ProviderScreen.Register && !s.registrationAvailable) return _state.update { it.copy(toast = "공간 등록은 아직 앱에서 준비 중이에요") }
        if (screen !is ProviderScreen.Register) {
            cancelAttachmentWork()
            cancelGeocoding()
        }
        deferredLink = null
        _state.update {
            val review = screen is ProviderScreen.Review
            // A form whose last send has no known outcome opens where that can be resolved.
            val target = if (screen is ProviderScreen.Register && it.draft.outcomeUnknown) ProviderScreen.Register(LAST_STEP) else screen
            it.copy(stack = it.stack + target, draftError = null,
                geocodeError = if (screen is ProviderScreen.Register) null else it.geocodeError,
                rejectReason = if (review) "" else it.rejectReason, rejectError = if (review) null else it.rejectError,
                offerAmount = if (review) "" else it.offerAmount, offerMessage = if (review) "" else it.offerMessage, offerError = if (review) null else it.offerError,
                offerMessageError = if (review) null else it.offerMessageError,
                offerRejectMessage = if (review) "" else it.offerRejectMessage, offerRejectMessageError = if (review) null else it.offerRejectMessageError)
        }
        if (screen is ProviderScreen.Review) received.loadReviewPlan(screen.requestId)
    }

    fun retryReviewPlan() = received.retryReviewPlan()

    /** Returns false when already at the root so the caller can exit the provider flow. */
    fun back(): Boolean {
        val s = _state.value
        if (s.submitting) return true
        if (s.detailLoading) { mySpace.cancelDetail(); _state.update { it.copy(detailLoading = false) }; return true }
        if (s.spaceConfirmation != null) { cancelSpaceAction(); return true }
        val top = s.screen
        when {
            top is ProviderScreen.Review && top.confirm != null -> cancelConfirm()
            top is ProviderScreen.Register && top.step > 0 -> {
                cancelGeocoding()
                replaceTop(ProviderScreen.Register(top.step - 1))
            }
            s.stack.size > 1 -> {
                if (top is ProviderScreen.Reviews || top is ProviderScreen.Reply) {
                    reviews.cancelReads()
                }
                if (top is ProviderScreen.SpaceInfo) {
                    mySpace.cancelDetail()
                    _state.update { it.copy(spaceInfo = null, spaceInfoLoading = false, spaceInfoError = null) }
                }
                if (top is ProviderScreen.Register) {
                    cancelAttachmentWork()
                    cancelGeocoding()
                    if (s.editing) closeEditing()
                }
                _state.update { it.copy(stack = it.stack.dropLast(1), draftError = null,
                    geocodeError = if (top is ProviderScreen.Register) null else it.geocodeError,
                    reviewsLoading = false, replyText = "", replyError = null, replyOutcomeUnknown = false) }
                // A canceled list read must not leave an empty, apparently successful inbox after returning from a reply.
                if (top is ProviderScreen.Reply) loadReviews()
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
        replaceTop(ProviderScreen.Requests(tab, (s.screen as ProviderScreen.Requests).spaceId))
    }

    /**
     * "받은 신청 검토" shortcut: always the pending list, not the remembered filter. Root-only like the bar, and the
     * remembered filter changes only when the visible list does, so a refused call leaves no hidden state behind.
     * [spaceId] (a space card's button) limits the list to that space; null lists every space.
     */
    fun showPendingRequests(spaceId: String? = null) {
        val s = _state.value
        if (s.submitting || s.detailLoading || !s.showsTabBar) return
        requestsFilter = RequestStatus.Pending
        deferredLink = null
        _state.update { it.copy(stack = listOf(ProviderScreen.Requests(RequestStatus.Pending, spaceId)), draftError = null) }
        val scopeTicket = ++received.requestScopeTicket
        if (spaceId != null) viewModelScope.launch { received.refreshSpaceRequests(spaceId, scopeTicket) }
    }

    fun showAllSpaceRequests() = received.showAllSpaceRequests()

    /**
     * Bottom-bar selection. Only roots switch, so registration drafts, review dialogs and in-flight work are never
     * dropped; re-selecting the active tab is a no-op (no duplicate root). Provider roots only: Chat/My are host-owned
     * and go through [onBottomTab], which knows whether the host wired them.
     */
    internal fun selectTab(tab: ProviderTab) {
        val s = _state.value
        if (s.submitting || s.detailLoading || !s.showsTabBar || tab == ProviderTab.Chat || tab == ProviderTab.My || tab == s.rootTab) return
        val root = if (tab == ProviderTab.Requests) ProviderScreen.Requests(requestsFilter) else ProviderScreen.Home
        received.requestScopeTicket++
        deferredLink = null
        _state.update { it.copy(stack = listOf(root), draftError = null) }
    }

    private fun hostUnavailable(tab: ProviderTab) = store.hostUnavailable(tab)

    /**
     * Single gate for every bottom-bar tap, host-owned tabs included. State is read at tap time, so a callback the
     * renderer retained or deferred cannot leave registration, review, a dialog or an in-flight submit.
     */
    fun onBottomTab(tab: ProviderTab, host: ((ProviderTab) -> Unit)?) {
        val s = _state.value
        if (s.submitting || s.detailLoading || !s.showsTabBar) return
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
        if (!received.isPending(requestId)) {
            _state.update { it.copy(toast = "신청을 찾을 수 없어요") }
            return false
        }
        open(ProviderScreen.Review(requestId))
        return (_state.value.screen as? ProviderScreen.Review)?.requestId == requestId
    }

    fun openChat(requestId: String, host: ((String) -> Unit)?) = received.openChat(requestId, host)
    fun chatOpened(host: ((String) -> Unit)?) = received.chatOpened(host)

    // Received reviews and replies: ProviderReviews.
    fun openReviews(spaceId: String? = null): Boolean = reviews.openReviews(spaceId)
    fun showAllSpaceReviews() = reviews.showAllSpaceReviews()
    fun filterReviews(filter: ReviewsFilter) = reviews.filterReviews(filter)
    fun loadReviews() = reviews.loadReviews()
    fun openReply(id: String) = reviews.openReply(id)
    fun editReply(text: String) = reviews.editReply(text)
    fun sendReply() = reviews.sendReply()
    fun refreshReviewsAfterReply() = reviews.refreshReviewsAfterReply()

    fun askApprove() = received.askApprove()
    fun askReject() = received.askReject()
    fun askAcceptOffer() = received.askAcceptOffer()
    fun askRejectOffer() = received.askRejectOffer()
    fun askCounterOffer() = received.askCounterOffer()
    fun cancelConfirm() = received.cancelConfirm()
    fun confirmApprove() = received.confirmApprove()
    fun editRejectReason(text: String) = received.editRejectReason(text)
    fun confirmReject() = received.confirmReject()
    fun editOfferAmount(text: String) = received.editOfferAmount(text)
    fun editOfferMessage(text: String) = received.editOfferMessage(text)
    fun editOfferRejectMessage(text: String) = received.editOfferRejectMessage(text)
    fun confirmAcceptOffer() = received.confirmAcceptOffer()
    fun confirmRejectOffer() = received.confirmRejectOffer()
    fun confirmCounterOffer() = received.confirmCounterOffer()

    // Registration and edit form (draft, attachments, address lookup, submit): ProviderRegistration.
    fun editDraft(transform: (SpaceDraft) -> SpaceDraft) = registration.editDraft(transform)
    fun loadOptions() = registration.loadOptions()

    // My spaces (filter, details, pause/resume/resubmit, edits and their files): ProviderMySpace.
    fun selectMySpaceFilter(filter: MySpaceFilter) = mySpace.selectMySpaceFilter(filter)
    fun loadMySpaceRequestDetails() = mySpace.loadMySpaceRequestDetails()
    fun openSpaceDetail(id: String) = mySpace.openSpaceDetail(id)
    fun retrySpaceDetail() = mySpace.retrySpaceDetail()
    fun editSpace(id: String) = mySpace.editSpace(id)
    fun askSpaceAction(id: String, action: SpaceAction) = mySpace.askSpaceAction(id, action)
    fun cancelSpaceAction() = mySpace.cancelSpaceAction()
    fun confirmSpaceAction() = mySpace.confirmSpaceAction()
    private fun closeEditing() = mySpace.closeEditing()
    fun askDeleteFile(kind: ServerFileKind, fileId: String) = mySpace.askDeleteFile(kind, fileId)
    fun cancelDeleteFile() = mySpace.cancelDeleteFile()
    fun confirmDeleteFile() = mySpace.confirmDeleteFile()
    fun movePhoto(photoId: String, delta: Int) = mySpace.movePhoto(photoId, delta)

    fun retryAfterUnknownOutcome() = registration.retryAfterUnknownOutcome()
    fun discardAfterUnknownOutcome() = registration.discardAfterUnknownOutcome()
    fun selectActivity(code: String, selected: Boolean) = registration.selectActivity(code, selected)
    fun selectTheme(code: String?) = registration.selectTheme(code)
    fun selectBuildingUse(code: String?, choices: ProviderChoiceState) = registration.selectBuildingUse(code, choices)
    fun setFacilitySelected(code: String, selected: Boolean, choices: ProviderChoiceState) =
        registration.setFacilitySelected(code, selected, choices)
    fun clearFacilities() = registration.clearFacilities()
    fun selectAttachments(kind: AttachmentKind, uris: List<String>) = registration.selectAttachments(kind, uris)
    fun removeAttachment(file: LocalAttachment) = registration.removeAttachment(file)
    fun cancelAttachmentSelection() = registration.cancelAttachmentSelection()
    fun attachmentPickerUnavailable() = registration.attachmentPickerUnavailable()
    fun recheckAttachments(onlyIfNeeded: Boolean = false) = registration.recheckAttachments(onlyIfNeeded)
    private fun cancelAttachmentWork() = registration.cancelAttachmentWork()
    private fun cancelGeocoding() = registration.cancelGeocoding()
    fun toggleManualCoordinates() = registration.toggleManualCoordinates()
    fun geocodeAddress(advanceOnSuccess: Boolean = false) = registration.geocodeAddress(advanceOnSuccess)
    fun goToStep(step: Int) = registration.goToStep(step)
    fun nextStep() = registration.nextStep()
    fun saveDraftAndExit() = registration.saveDraftAndExit()

    fun toastShown() = _state.update { it.copy(toast = null) }

    private fun replaceTop(screen: ProviderScreen) = store.replaceTop(screen)

    companion object {
        const val LAST_STEP = 4
        const val ATTACHMENT_STEP = 3
        /** Technical input bounds (not product rules): free text per field, and the digits of a positive Int. */
        const val MAX_TEXT = 1000
        val MAX_DIGITS = Int.MAX_VALUE.toString().length
        internal const val KEY_DRAFT = "provider_draft"
        private const val KEY_STEP = "provider_register_step"
        private const val KEY_ROOT = "provider_root_tab"
        private const val KEY_FILTER = "provider_requests_filter"
        private const val KEY_PARKED = "provider_parked_draft"
    }
}

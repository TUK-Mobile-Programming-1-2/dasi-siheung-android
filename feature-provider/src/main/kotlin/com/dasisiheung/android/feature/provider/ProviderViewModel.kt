package com.dasisiheung.android.feature.provider

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Locale

enum class ReviewConfirm { Approve, Reject, AcceptOffer, RejectOffer, CounterOffer }

/**
 * What the open review's detail says about the offer; a list row has neither value. [negotiation] is the turn it was read
 * at: after a provider's own counter-offer [pendingAmount] is the provider's amount, which must never read as the applicant's.
 */
data class ReviewOffer(
    val negotiation: Negotiation,
    val pendingAmount: Int?,
    val listTotal: Int?,
    val offerableSides: Set<String> = emptySet(),
)
enum class SpaceAction(val label: String) {
    Pause("공개 중단"), Resume("공개 재개"), Resubmit("다시 검수 요청");

    /** What the server accepts; a review comment is optional, so RESUBMIT never depends on one being present. */
    fun allowedFrom(status: SpaceStatus?) = when (this) {
        Pause -> status == SpaceStatus.Published
        Resume -> status == SpaceStatus.Paused
        Resubmit -> status == SpaceStatus.RevisionRequested || status == SpaceStatus.OnHold
    }
}
data class SpaceConfirmation(val id: String, val action: SpaceAction)
enum class ServerFileKind { Photo, Proof }
data class FileDeletion(val kind: ServerFileKind, val fileId: String)

enum class MySpaceFilter(val label: String) { All("전체 공간"), Published("공개 중"), InReview("검수 중"), PendingRequests("대기 신청") }

sealed interface ProviderScreen {
    data object Home : ProviderScreen
    data class SpaceInfo(val spaceId: String) : ProviderScreen
    /** [spaceId] limits the list to one space (from that space's card); null shows every space. */
    data class Requests(val tab: RequestStatus = RequestStatus.Pending, val spaceId: String? = null) : ProviderScreen
    data class Review(val requestId: String, val confirm: ReviewConfirm? = null) : ProviderScreen
    data class Register(val step: Int = 0) : ProviderScreen
    data object Reviews : ProviderScreen
    data class Reply(val reviewId: String) : ProviderScreen
}

data class ProviderUiState(
    val loading: Boolean = true,
    val error: String? = null,
    val submitting: Boolean = false,
    val spaces: List<Space> = emptyList(),
    val mySpaceFilter: MySpaceFilter = MySpaceFilter.All,
    val mySpaceRequestDetails: Map<String, SpaceRequest> = emptyMap(),
    val mySpaceRequestsLoading: Boolean = false,
    val mySpaceRequestsFailed: Boolean = false,
    val spaceInfo: SpaceDetail? = null,
    val spaceInfoLoading: Boolean = false,
    val spaceInfoError: String? = null,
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
    val reviewOffer: ReviewOffer? = null,
    /** Counter-offer dialog input; kept after a failed send, cleared on success or another review. */
    val offerAmount: String = "",
    val offerMessage: String = "",
    val offerError: String? = null,
    val offerMessageError: String? = null,
    /** Offer rejection optional message dialog input; cleared on success or another review. */
    val offerRejectMessage: String = "",
    val offerRejectMessageError: String? = null,
    val registrationAvailable: Boolean = true,
    val serverBacked: Boolean = false,
    val options: ProviderOptions? = null,
    val optionsLoading: Boolean = false,
    val optionsError: Boolean = false,
    val geocoding: Boolean = false,
    val geocodeError: String? = null,
    val lastGeocodedAddress: String? = null,
    val manualCoordinatesOpen: Boolean = false,
    val detailLoading: Boolean = false,
    val detail: SpaceDetail? = null,
    val editing: Boolean = false,
    val spaceConfirmation: SpaceConfirmation? = null,
    val fileDeletion: FileDeletion? = null,
    /** "2/5" while files go up, one request each. */
    val uploadProgress: String? = null,
    val reviews: List<ReceivedReview> = emptyList(),
    /** Account-wide chip choices survive a scoped read; a scoped response must not erase other choices. */
    val reviewSpaceChoices: List<Pair<String, String>> = emptyList(),
    val reviewsLoading: Boolean = false,
    val reviewsError: String? = null,
    val reviewsFilter: ReviewsFilter = ReviewsFilter(),
    val replyText: String = "",
    val replyError: String? = null,
    val replyOutcomeUnknown: Boolean = false,
    /** Reviews waiting for a reply (backend #47 badge); null until known. */
    val unrepliedReviews: Int? = null,
    /** The request whose chat is being opened on the server; its 채팅 button waits. */
    val chatOpening: String? = null,
    /** A chat opened for the request on screen, for the screen to hand to its current host once ([ProviderViewModel.chatOpened]). */
    val pendingChat: String? = null,
) {
    // Plan, reject reason, error texts and the lists' contents are not printed; the lists redact themselves.
    override fun toString() = "ProviderUiState(loading=$loading, screen=$screen, spaces=${spaces.size}, requests=${requests.size})"

    val screen get() = stack.last()
    /** The applicant's offer awaiting this provider, only while the detail and the list agree that it is their turn. */
    val offerToAnswer: ReviewOffer? get() {
        val id = (screen as? ProviderScreen.Review)?.requestId
        return reviewOffer?.takeIf { it.negotiation == Negotiation.WaitingForProvider &&
            requests.firstOrNull { r -> r.id == id }?.negotiation == Negotiation.WaitingForProvider }
    }
    /** The provider's own pending offer awaiting the applicant, only while the detail and the list agree that it is their turn. */
    val sentOfferAmount: Int? get() {
        val id = (screen as? ProviderScreen.Review)?.requestId
        return reviewOffer?.takeIf { it.negotiation == Negotiation.WaitingForApplicant &&
            requests.firstOrNull { r -> r.id == id }?.negotiation == Negotiation.WaitingForApplicant }?.pendingAmount
    }
    fun choiceState(items: List<ProviderChoice>?): ProviderChoiceState = when {
        optionsLoading -> ProviderChoiceState.Loading
        optionsError -> ProviderChoiceState.Error("선택 목록을 불러오지 못했어요")
        items == null -> ProviderChoiceState.NotRequested
        else -> ProviderChoiceState.Content(items).forDisplay()
    }
    val pendingCount get() = requests.count { it.status == RequestStatus.Pending }
    val mySpaces get() = spaces.filter {
        when (mySpaceFilter) {
            MySpaceFilter.All -> true
            MySpaceFilter.Published -> it.status == SpaceStatus.Published
            MySpaceFilter.InReview -> it.status?.inReview == true
            MySpaceFilter.PendingRequests -> requests.any { r -> r.spaceId == it.id && r.status == RequestStatus.Pending }
        }
    }
    /** Root tab owning the stack; the bottom bar shows only on that root, never over registration/review flows. */
    val rootTab get() = if (stack.first() is ProviderScreen.Requests) ProviderTab.Requests else ProviderTab.MySpace
    val showsTabBar get() = stack.size == 1
}

class ProviderViewModel(
    private val repo: ProviderRepository,
    private val saved: SavedStateHandle = SavedStateHandle(),
    private val attachmentReader: ProviderAttachmentReader = UnavailableAttachmentReader,
    private val geocoder: SpaceGeocoder = UnavailableSpaceGeocoder,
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
            )
        )
    }
    val state: StateFlow<ProviderUiState> = _state

    private var loadJob: Job? = null
    private var attachmentJob: Job? = null
    private var geocodeJob: Job? = null
    private var planJob: Job? = null
    private var detailJob: Job? = null
    private var optionsJob: Job? = null
    private var reviewsJob: Job? = null
    private var replyJob: Job? = null
    private var chatJob: Job? = null
    private var badgeJob: Job? = null
    private var filesJob: Job? = null
    private var geocodeTicket = 0
    private var reviewsTicket = 0
    private var detailTicket = 0
    private var mySpaceRequestsJob: Job? = null
    private var mySpaceRequestsTicket = 0
    private var active = true
    private var initialDraft: SpaceDraft? = saved.get<Any?>("provider_initial_draft") as? SpaceDraft
    private var initialDates: List<String> = initialDraft?.availableDates.orEmpty()
    /** The new-space form an edit interrupted; it comes back when the edit ends. */
    private var parkedDraft: SpaceDraft? = (saved.get<Any?>(KEY_PARKED) as? SpaceDraft)?.forRestore()
    /** Saved photos/proofs changed during this edit, so the list's counts and status must be read again. */
    private var filesChanged = false
    private var attachmentRevision = 0
    /** Bumped per dataset by every completed mutation, so an earlier load cannot overwrite that dataset only. */
    private var spacesRevision = 0
    private var requestsRevision = 0
    /** Ticket of every request-list read (load or refresh) and of the newest one applied, so reads land in start order. */
    private var requestReads = 0
    private var appliedRead = 0
    private var requestScopeTicket = 0
    /**
     * Request link waiting for a load to settle, so it is judged against a real list. Dropped by any later user
     * navigation; not saved, since a link is a one-shot host event that a recreated host delivers again.
     */
    private var deferredLink: String? = null

    init {
        load()
        loadOptions()
        _state.value.draft.spaceId?.takeIf { _state.value.editing }?.let { id -> viewModelScope.launch { refreshDetail(id) } }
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
        geocodeTicket++
        geocodeJob?.cancel()
        detailTicket++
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
        mySpaceRequestsTicket++
        mySpaceRequestsJob?.cancel()
        reviewsTicket++
        reviewsJob?.cancel()
        replyJob?.cancel()
        planJob?.cancel()
        chatJob?.cancel()
        badgeJob?.cancel()
        filesChanged = false
        closeEditing()
        spacesRevision++
        requestsRevision++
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

    /** The home badge. A failure only hides it: the inbox itself reports why when opened. */
    private fun refreshReviewBadge() {
        // A newer refresh replaces an older one, so a slow earlier answer cannot overwrite a fresher count.
        badgeJob?.cancel()
        val ticket = reviewsTicket
        badgeJob = viewModelScope.launch {
            val count = try { repo.unrepliedReviewCount() } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
            if (active && ticket == reviewsTicket) _state.update { it.copy(unrepliedReviews = count) }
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
            if (spacesAt == spacesRevision) _state.update { it.copy(spaces = spaces) }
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
            readOfferIfItsTurnChanged()
            refreshReviewBadge()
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
        if (claimRead(ticket, at)) {
            _state.update { it.withRequests(fresh).copy(requestsStale = false) }
            readOfferIfItsTurnChanged()
        }
    }

    /** A list that hands the open review to either side's turn says nothing about the amount: only the detail does. */
    private fun readOfferIfItsTurnChanged() {
        val s = _state.value
        val id = (s.screen as? ProviderScreen.Review)?.requestId ?: return
        val row = s.requests.firstOrNull { it.id == id } ?: return
        val needsOffer = row.negotiation == Negotiation.WaitingForProvider ||
            row.negotiation == Negotiation.WaitingForApplicant ||
            row.negotiation == Negotiation.OfferRejected
        if (needsOffer && s.reviewOffer == null && !s.reviewPlanFailed && planJob?.isActive != true) loadReviewPlan(id)
    }

    /** An open offer dialog names an amount or ceiling that is no longer known to be current. */
    private fun ProviderUiState.withoutOfferDialog(): ProviderUiState {
        val top = screen as? ProviderScreen.Review ?: return this
        return if (top.confirm == ReviewConfirm.AcceptOffer || top.confirm == ReviewConfirm.RejectOffer || top.confirm == ReviewConfirm.CounterOffer) {
            copy(stack = stack.dropLast(1) + top.copy(confirm = null))
        } else this
    }

    /** Retry for a stale request list. Only reads; a decision that already succeeded is never sent again. */
    fun retryRequests() {
        val space = _state.value.stack.filterIsInstance<ProviderScreen.Requests>().lastOrNull()?.spaceId
        val scopeTicket = requestScopeTicket
        viewModelScope.launch { if (space == null) refreshRequests() else refreshSpaceRequests(space, scopeTicket) }
    }

    /** The home pending-row action rechecks the live row, so a stale tap cannot open a now-terminal request. */
    fun openPendingRequest(id: String) {
        val s = _state.value
        if (s.screen != ProviderScreen.Home || s.mySpaceFilter != MySpaceFilter.PendingRequests ||
            s.requests.none { it.id == id && it.status == RequestStatus.Pending }) return
        open(ProviderScreen.Review(id))
    }

    /**
     * Applies a fetched request list. A review that vanished is dropped; a review that was opened while pending
     * and was decided elsewhere is also dropped so stale action buttons cannot stay on screen. Reviews opened
     * directly for already-decided (e.g. Approved/Closed) requests stay open as read-only details.
     */
    private fun ProviderUiState.withRequests(fresh: List<SpaceRequest>): ProviderUiState {
        val gone = stack.filterIsInstance<ProviderScreen.Review>().filter { s ->
            val wasPending = requests.firstOrNull { it.id == s.requestId }?.status == RequestStatus.Pending
            val next = fresh.firstOrNull { it.id == s.requestId }
            next == null || (wasPending && next.status != RequestStatus.Pending)
        }
        val toast = when {
            gone.isEmpty() -> toast
            gone.any { s -> fresh.any { r -> r.id == s.requestId } } -> "이미 처리된 신청이에요"
            else -> "신청을 찾을 수 없어요"
        }
        val open = (screen as? ProviderScreen.Review)?.requestId
        val prev = requests.firstOrNull { it.id == open }
        val row = fresh.firstOrNull { it.id == open }
        val next = copy(stack = stack - gone.toSet(), toast = toast,
            // The detail may know fields that the list row omits.
            requests = fresh.map {
                if (it.id == open && prev != null) it.copy(
                    conversationId = it.conversationId ?: prev.conversationId,
                    plan = it.plan ?: prev.plan,
                    headcount = it.headcount ?: prev.headcount,
                    activityType = it.activityType ?: prev.activityType,
                    listDailyPrice = it.listDailyPrice ?: prev.listDailyPrice,
                    listTotalPrice = it.listTotalPrice ?: prev.listTotalPrice,
                    pendingOfferAmount = if (prev.negotiation == it.negotiation) (it.pendingOfferAmount ?: prev.pendingOfferAmount) else it.pendingOfferAmount,
                    statusReason = it.statusReason ?: prev.statusReason,
                    decidedAt = it.decidedAt ?: prev.decidedAt,
                    respondingSide = it.respondingSide ?: prev.respondingSide,
                    offerableSides = it.offerableSides.ifEmpty { prev.offerableSides },
                    offers = if (prev.negotiation == it.negotiation) it.offers.ifEmpty { prev.offers } else it.offers,
                ) else it
            })
        // Another turn makes the amount on screen someone else's: drop it, and any dialog built on it.
        return if (row != null && reviewOffer != null && reviewOffer.negotiation != row.negotiation) {
            next.withoutOfferDialog().copy(reviewOffer = null, reviewPlanFailed = false)
        } else next
    }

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
        if (screen is ProviderScreen.Review) loadReviewPlan(screen.requestId)
    }

    /** The list row has no plan on the live server; it is fetched for the open review only and never blocks a decision. */
    private fun loadReviewPlan(id: String) {
        planJob?.cancel()
        _state.update { it.withoutOfferDialog().copy(reviewPlan = null, reviewPlanFailed = false, reviewOffer = null) }
        val row = _state.value.requests.firstOrNull { it.id == id }
        if (row?.plan != null && !row.negotiating && row.negotiation != Negotiation.OfferRejected && !_state.value.serverBacked) return
        fun stillOpen() = (_state.value.screen as? ProviderScreen.Review)?.requestId == id
        planJob = viewModelScope.launch {
            try {
                val detail = repo.request(id)
                check(detail.id == id && detail.spaceId == row?.spaceId) { "request detail mismatch" }
                if (detail.negotiation == Negotiation.WaitingForProvider && (detail.pendingOfferAmount == null || detail.listTotalPrice == null)) {
                    throw IllegalStateException("negotiation detail missing pending amount or list total")
                }
                if (stillOpen()) _state.update { state ->
                    state.copy(reviewPlan = detail.plan.orEmpty(), reviewOffer = ReviewOffer(detail.negotiation, detail.pendingOfferAmount, detail.listTotalPrice, detail.offerableSides), requests = state.requests.map {
                        // The detail is the newer read: its turn, amount, and application fields must agree with what is shown.
                        if (it.id == id) it.copy(
                            plan = detail.plan,
                            conversationId = detail.conversationId,
                            negotiation = detail.negotiation,
                            agreedPrice = detail.agreedPrice,
                            pendingOfferAmount = detail.pendingOfferAmount,
                            listTotalPrice = detail.listTotalPrice,
                            headcount = detail.headcount,
                            activityType = detail.activityType ?: it.activityType,
                            listDailyPrice = detail.listDailyPrice,
                            statusReason = detail.statusReason ?: it.statusReason,
                            createdAt = detail.createdAt ?: it.createdAt,
                            decidedAt = detail.decidedAt ?: it.decidedAt,
                            respondingSide = detail.respondingSide,
                            offerableSides = detail.offerableSides,
                            offers = detail.offers,
                        ) else it
                    })
                }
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
        if (s.detailLoading) { detailTicket++; detailJob?.cancel(); _state.update { it.copy(detailLoading = false) }; return true }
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
                    reviewsTicket++
                    reviewsJob?.cancel()
                }
                if (top is ProviderScreen.SpaceInfo) {
                    detailTicket++
                    detailJob?.cancel()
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
        val scopeTicket = ++requestScopeTicket
        if (spaceId != null) viewModelScope.launch { refreshSpaceRequests(spaceId, scopeTicket) }
    }

    /**
     * Reads one space's requests with the server's spaceId filter and puts them in place of that space's rows; the other
     * spaces' rows stay. Ordered against the other request reads like [refreshRequests].
     */
    private suspend fun refreshSpaceRequests(spaceId: String, scopeTicket: Int) {
        if (!active || scopeTicket != requestScopeTicket) return
        val at = requestsRevision
        val ticket = ++requestReads
        fun currentScope() = active && scopeTicket == requestScopeTicket
        val scoped = try {
            repo.requestsOf(spaceId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: ProviderAccessException) {
            if (currentScope()) denied(e.message)
            return
        } catch (_: Exception) {
            if (currentScope() && at == requestsRevision && ticket > appliedRead) _state.update { it.copy(requestsStale = true, toast = "목록을 새로 불러오지 못했어요") }
            return
        }
        if (currentScope() && claimRead(ticket, at)) {
            _state.update { it.withRequests(it.requests.filter { r -> r.spaceId != spaceId } + scoped.filter { r -> r.spaceId == spaceId }).copy(requestsStale = false) }
            readOfferIfItsTurnChanged()
        }
    }

    /** Drops the per-space limit of the open received-requests list, keeping its status tab. */
    fun showAllSpaceRequests() {
        val s = _state.value
        val top = s.screen as? ProviderScreen.Requests ?: return
        if (s.submitting || top.spaceId == null) return
        requestScopeTicket++
        replaceTop(top.copy(spaceId = null))
    }

    /**
     * Bottom-bar selection. Only roots switch, so registration drafts, review dialogs and in-flight work are never
     * dropped; re-selecting the active tab is a no-op (no duplicate root). Provider roots only: Chat/My are host-owned
     * and go through [onBottomTab], which knows whether the host wired them.
     */
    internal fun selectTab(tab: ProviderTab) {
        val s = _state.value
        if (s.submitting || s.detailLoading || !s.showsTabBar || tab == ProviderTab.Chat || tab == ProviderTab.My || tab == s.rootTab) return
        val root = if (tab == ProviderTab.Requests) ProviderScreen.Requests(requestsFilter) else ProviderScreen.Home
        requestScopeTicket++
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
        if (!isPending(requestId)) {
            _state.update { it.copy(toast = "신청을 찾을 수 없어요") }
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
        if (host == null) return hostUnavailable(ProviderTab.Chat)
        val known = s.requests.firstOrNull { it.id == requestId }?.conversationId?.takeIf { it.isNotBlank() }
        if (known != null) return host(known)
        // No chat yet: the provider may open it (backend #46). A second tap on the same request waits for the first;
        // another request's tap replaces it. The host is not kept across the call: the screen's current one gets the id.
        if (s.chatOpening == requestId) return
        chatJob?.cancel()
        _state.update { it.copy(chatOpening = requestId) }
        chatJob = viewModelScope.launch {
            try {
                val id = repo.openConversation(requestId)
                currentCoroutineContext().ensureActive()
                if (!active) return@launch
                _state.update { st ->
                    st.copy(chatOpening = null, requests = st.requests.map { if (it.id == requestId) it.copy(conversationId = id) else it },
                        pendingChat = id.takeIf { (st.screen as? ProviderScreen.Review)?.requestId == requestId })
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // An access refusal here concerns this one request; nothing of another identity is on screen to clear.
                val message = if (e is ProviderFeatureUnavailableException || e is ProviderAccessException) e.message else "채팅을 열지 못했어요. 다시 시도해 주세요"
                if (active) _state.update { it.copy(chatOpening = null, toast = message) }
            }
        }
    }

    /** The screen hands a chat [openChat] opened to its current [host], once. */
    fun chatOpened(host: ((String) -> Unit)?) {
        val id = _state.value.pendingChat ?: return
        _state.update { it.copy(pendingChat = null) }
        host?.invoke(id) ?: hostUnavailable(ProviderTab.Chat)
    }

    /**
     * Provider-owned received reviews; never discards a registration draft or another open flow. [spaceId] (a space card
     * or its detail) shows only that space's reviews, filtered here on the payload's spaceId; the detail may open it too.
     */
    fun openReviews(spaceId: String? = null): Boolean {
        val s = _state.value
        if (!active || s.submitting || s.detailLoading || !(s.showsTabBar || (spaceId != null && s.screen is ProviderScreen.SpaceInfo))) return false
        deferredLink = null
        open(ProviderScreen.Reviews)
        if (_state.value.screen == ProviderScreen.Reviews) _state.update { it.copy(reviewsFilter = ReviewsFilter(spaceId, pinned = spaceId != null)) }
        loadReviews()
        return _state.value.screen == ProviderScreen.Reviews
    }

    /** Leaves the one-space view of the received reviews for all spaces; the reply filter stays. */
    fun showAllSpaceReviews() {
        if (!active || _state.value.screen != ProviderScreen.Reviews) return
        _state.update { it.copy(reviewsFilter = it.reviewsFilter.copy(spaceId = null, pinned = false)) }
        loadReviews()
    }

    fun filterReviews(filter: ReviewsFilter) {
        if (!active || _state.value.screen != ProviderScreen.Reviews) return
        val scopeChanged = filter.spaceId != _state.value.reviewsFilter.spaceId
        _state.update { it.copy(reviewsFilter = filter) }
        if (scopeChanged) loadReviews()
    }

    fun loadReviews() {
        val s = _state.value
        if (!active || s.submitting || s.screen != ProviderScreen.Reviews) return
        reviewsJob?.cancel()
        val ticket = ++reviewsTicket
        _state.update { it.copy(reviewsLoading = true, reviewsError = null) }
        // A one-space view reads only that space (server filter), so its list must not set the account-wide badge.
        val scope = s.reviewsFilter.spaceId
        reviewsJob = viewModelScope.launch {
            try {
                val reviews = if (scope != null) repo.reviewsOf(scope) else repo.reviews()
                currentCoroutineContext().ensureActive()
                if (active && ticket == reviewsTicket && _state.value.screen == ProviderScreen.Reviews) {
                    _state.update { it.copy(reviews = reviews.filter { r -> scope == null || r.spaceId == scope }, reviewsLoading = false,
                        reviewSpaceChoices = if (scope == null) reviews.reviewSpaces() else it.reviewSpaceChoices,
                        unrepliedReviews = if (scope != null) it.unrepliedReviews else reviews.count { r -> r.reply == null }) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ProviderAccessException) {
                if (active && ticket == reviewsTicket) denied(e.message)
            } catch (e: Exception) {
                if (active && ticket == reviewsTicket) _state.update {
                    it.copy(reviewsLoading = false, reviewsError = if (e is ProviderFeatureUnavailableException) e.message else "받은 후기를 불러오지 못했어요")
                }
            }
        }
    }

    fun openReply(id: String) {
        val s = _state.value
        if (!active || s.submitting || s.screen != ProviderScreen.Reviews || s.reviewsLoading || s.reviewsError != null) return
        val review = s.reviews.firstOrNull { it.id == id } ?: return
        _state.update { it.copy(stack = it.stack + ProviderScreen.Reply(id), replyText = review.reply.orEmpty(), replyError = null, replyOutcomeUnknown = false) }
    }

    fun editReply(text: String) {
        val s = _state.value
        if (!active || s.submitting || s.replyOutcomeUnknown || s.screen !is ProviderScreen.Reply) return
        _state.update { it.copy(replyText = text.take(MAX_REVIEW_REPLY + 1), replyError = null) }
    }

    fun sendReply() {
        val s = _state.value
        val screen = s.screen as? ProviderScreen.Reply ?: return
        if (!active || s.submitting || s.replyOutcomeUnknown || s.reviews.none { it.id == screen.reviewId }) return
        reviewReplyError(s.replyText)?.let { error -> _state.update { it.copy(replyError = error) }; return }
        val content = s.replyText.trim()
        _state.update { it.copy(submitting = true, replyError = null) }
        replyJob = viewModelScope.launch {
            try {
                val reply = repo.replyToReview(screen.reviewId, content)
                currentCoroutineContext().ensureActive()
                if (!active || _state.value.screen != screen) return@launch
                if (reply.reviewId != screen.reviewId || reply.reply == null) throw DecisionOutcomeUnknownException("답글 결과를 확인하지 못했어요")
                _state.update { state ->
                    val reviews = state.reviews.map { if (it.id == reply.reviewId) it.copy(reply = reply.reply) else it }
                    // A one-space list cannot recount the account: it only takes off the one review that just got its first reply.
                    val answered = state.reviews.any { it.id == reply.reviewId && it.reply == null }
                    state.copy(submitting = false, stack = state.stack.dropLast(1), reviews = reviews,
                    unrepliedReviews = if (state.reviewsFilter.spaceId != null) state.unrepliedReviews?.let { if (answered) maxOf(it - 1, 0) else it } else reviews.count { it.reply == null },
                    replyText = "", replyError = null, replyOutcomeUnknown = false, toast = if (state.serverBacked) "답글을 저장했어요" else "기기 안에서 답글을 모의 저장했어요") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ProviderAccessException) {
                if (active) { _state.update { it.copy(submitting = false) }; denied(e.message) }
            } catch (e: Exception) {
                if (active) _state.update { it.copy(submitting = false,
                    replyOutcomeUnknown = e !is SpaceRefusedException,
                    replyError = if (e is SpaceRefusedException) e.message else "답글 처리 결과를 확인하지 못했어요. 목록을 새로 확인해 주세요") }
            }
        }
    }

    fun refreshReviewsAfterReply() {
        val s = _state.value
        if (s.screen !is ProviderScreen.Reply || !s.replyOutcomeUnknown || s.submitting) return
        back()
    }

    fun askApprove() = ask(ReviewConfirm.Approve)
    fun askReject() = ask(ReviewConfirm.Reject)
    fun askAcceptOffer() = ask(ReviewConfirm.AcceptOffer)
    fun askRejectOffer() = ask(ReviewConfirm.RejectOffer)
    fun askCounterOffer() = ask(ReviewConfirm.CounterOffer)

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

    fun editOfferAmount(text: String) {
        val s = _state.value
        if (s.submitting || (s.screen as? ProviderScreen.Review)?.confirm != ReviewConfirm.CounterOffer) return
        _state.update { it.copy(offerAmount = text.filter(Char::isDigit).take(MAX_DIGITS), offerError = null) }
    }

    fun editOfferMessage(text: String) {
        val s = _state.value
        if (s.submitting || (s.screen as? ProviderScreen.Review)?.confirm != ReviewConfirm.CounterOffer) return
        val tooLong = text.trim().length > MAX_OFFER_MESSAGE || text.length > MAX_OFFER_MESSAGE * 2
        val grows = text.length > s.offerMessage.length || text.trim().length > s.offerMessage.trim().length
        if (tooLong && grows) return _state.update { it.copy(offerMessageError = "한마디는 ${MAX_OFFER_MESSAGE}자까지 쓸 수 있어요") }
        _state.update { it.copy(offerMessage = text, offerMessageError = null) }
    }

    fun editOfferRejectMessage(text: String) {
        val s = _state.value
        if (s.submitting || (s.screen as? ProviderScreen.Review)?.confirm != ReviewConfirm.RejectOffer) return
        val tooLong = text.trim().length > MAX_OFFER_MESSAGE || text.length > MAX_OFFER_MESSAGE * 2
        val grows = text.length > s.offerRejectMessage.length || text.trim().length > s.offerRejectMessage.trim().length
        if (tooLong && grows) return _state.update { it.copy(offerRejectMessageError = "한마디는 ${MAX_OFFER_MESSAGE}자까지 쓸 수 있어요") }
        _state.update { it.copy(offerRejectMessage = text, offerRejectMessageError = null) }
    }

    /** The server takes whatever is pending, so the amount must still be on screen; the toast then says what was actually agreed. */
    fun confirmAcceptOffer() {
        val s = _state.value
        if ((s.screen as? ProviderScreen.Review)?.confirm != ReviewConfirm.AcceptOffer || s.submitting) return
        if (s.offerToAnswer?.pendingAmount == null) return cancelConfirm()
        negotiate(ReviewConfirm.AcceptOffer, { "${NumberFormat.getInstance(Locale.KOREA).format(it.agreedPrice)}원으로 합의했어요. 이제 승인할 수 있어요" }) { repo.acceptOffer(it) }
    }

    /** Rejects only the pending offer; the application stays pending for re-offer or approval at current price. */
    fun confirmRejectOffer() {
        val s = _state.value
        if ((s.screen as? ProviderScreen.Review)?.confirm != ReviewConfirm.RejectOffer || s.submitting) return
        if (s.offerToAnswer == null) return cancelConfirm()
        val message = s.offerRejectMessage.trim().ifEmpty { null }
        negotiate(ReviewConfirm.RejectOffer, { "제안을 거절했어요. 현재 금액으로 승인하거나 다시 제안할 수 있어요" }) { repo.rejectOffer(it, message) }
    }

    /** An invalid amount keeps the dialog open with the error instead of calling the server. */
    fun confirmCounterOffer() {
        val s = _state.value
        if ((s.screen as? ProviderScreen.Review)?.confirm != ReviewConfirm.CounterOffer || s.submitting) return
        val row = s.requests.firstOrNull { it.id == (s.screen as? ProviderScreen.Review)?.requestId }
        val listTotal = s.offerToAnswer?.listTotal
            ?: s.reviewOffer?.takeIf { canCounterOffer(row, it) }?.listTotal
            ?: return cancelConfirm()
        offerAmountError(s.offerAmount, listTotal)?.let { error -> return _state.update { it.copy(offerError = error) } }
        val amount = s.offerAmount.toInt()
        val message = s.offerMessage.trim().ifEmpty { null }
        negotiate(ReviewConfirm.CounterOffer, { "역제안을 보냈어요. 신청자의 답을 기다려 주세요" }) { repo.counterOffer(it, amount, message) }
    }

    private fun canCounterOffer(row: SpaceRequest?, offer: ReviewOffer?): Boolean {
        if (row == null || offer == null || row.negotiation != offer.negotiation) return false
        if (row.negotiation == Negotiation.WaitingForApplicant || row.negotiation == Negotiation.Unknown) return false
        return row.negotiation == Negotiation.WaitingForProvider ||
            row.negotiation == Negotiation.OfferRejected ||
            "PROVIDER" in row.offerableSides ||
            "PROVIDER" in offer.offerableSides
    }

    /**
     * Like [act], but the request stays pending, so its review stays open with the answer. A refused or unanswered send
     * re-reads the list and the offer; it is never sent again by itself.
     */
    private fun negotiate(kind: ReviewConfirm, done: (SpaceRequest) -> String, block: suspend (String) -> SpaceRequest) {
        val s = _state.value
        val review = s.screen as? ProviderScreen.Review ?: return
        if (review.confirm != kind || s.submitting || !isPending(review.requestId)) return
        _state.update { it.copy(submitting = true, stack = it.stack.dropLast(1) + review.copy(confirm = null)) }
        fun stillOpen() = (_state.value.screen as? ProviderScreen.Review)?.requestId == review.requestId
        viewModelScope.launch {
            val updated = try {
                block(review.requestId)
            } catch (e: CancellationException) {
                _state.update { it.copy(submitting = false) }
                throw e
            } catch (e: Exception) {
                val answered = e is ApprovalBlockedException || e is ProviderAccessException || e is DecisionOutcomeUnknownException
                _state.update { it.copy(submitting = false, toast = if (answered) e.message else "처리하지 못했어요. 다시 시도해 주세요") }
                if (answered) refreshRequests()
                if (answered && stillOpen()) loadReviewPlan(review.requestId)
                return@launch
            }
            requestsRevision++
            _state.update {
                it.copy(submitting = false, toast = done(updated), offerAmount = "", offerMessage = "", offerError = null, offerMessageError = null,
                    offerRejectMessage = "", offerRejectMessageError = null,
                    reviewOffer = ReviewOffer(updated.negotiation, updated.pendingOfferAmount, updated.listTotalPrice, updated.offerableSides),
                    requests = it.requests.map { r -> if (r.id == updated.id) updated else r })
            }
            refreshRequests()
        }
    }

    private fun ask(kind: ReviewConfirm) {
        val s = _state.value
        val review = s.screen as? ProviderScreen.Review ?: return
        if (s.submitting || !isPending(review.requestId)) return
        val row = s.requests.firstOrNull { it.id == review.requestId }
        val negotiation = row?.negotiation
        when (kind) {
            ReviewConfirm.Approve -> if (row?.approvable != true) return
            // Both wait for the detail: the amount being accepted must be on screen, and an offer has a ceiling to check.
            ReviewConfirm.AcceptOffer -> if (s.offerToAnswer?.pendingAmount == null) return
            ReviewConfirm.RejectOffer -> if (s.offerToAnswer == null) return
            ReviewConfirm.CounterOffer -> if (!canCounterOffer(row, s.reviewOffer) || s.reviewOffer?.listTotal == null) return
            ReviewConfirm.Reject -> Unit
        }
        _state.update {
            it.copy(
                stack = it.stack.dropLast(1) + review.copy(confirm = kind),
                draftError = null,
                rejectError = null,
                offerError = null,
                offerMessageError = null,
                offerRejectMessageError = null,
            )
        }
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
        if (!active || _state.value.submitting) return
        var cancelGeocode = false
        _state.update { state ->
            val prev = state.draft
            val next = transform(prev)
            val error = next.inputLimitError(prev)
            if (error != null) {
                state.copy(draftError = error)
            } else {
                val addrChanged = next.address.trim() != prev.address.trim()
                val coordsChanged = next.latitude != prev.latitude || next.longitude != prev.longitude
                val clearAutoCoords = addrChanged && !coordsChanged && state.lastGeocodedAddress != null && next.address.trim() != state.lastGeocodedAddress
                if (addrChanged || coordsChanged) cancelGeocode = true
                val adjustedDraft = if (clearAutoCoords) next.copy(latitude = "", longitude = "") else next
                state.copy(
                    draft = adjustedDraft,
                    draftError = null,
                    geocoding = if (addrChanged || coordsChanged) false else state.geocoding,
                    geocodeError = if (addrChanged || coordsChanged) null else state.geocodeError,
                    lastGeocodedAddress = when {
                        clearAutoCoords -> null
                        coordsChanged -> null
                        else -> state.lastGeocodedAddress
                    },
                )
            }
        }
        if (cancelGeocode) {
            geocodeTicket++
            geocodeJob?.cancel()
        }
    }

    private fun SpaceDraft.inputLimitError(prev: SpaceDraft): String? {
        fun grew(value: String, old: String, max: Int) = value != old && value.length > max
        val tooLong = grew(name, prev.name, MAX_SPACE_TITLE) || grew(address, prev.address, MAX_SPACE_ADDRESS) ||
            grew(description, prev.description, MAX_SPACE_DESCRIPTION) || grew(rules, prev.rules, MAX_SPACE_RULES) ||
            grew(buildingName, prev.buildingName, MAX_BUILDING_NAME) || grew(unitNumber, prev.unitNumber, MAX_UNIT_NUMBER) ||
            grew(latitude, prev.latitude, 25) || grew(longitude, prev.longitude, 25) ||
            equipment.any { row -> grew(row.name, prev.equipment.firstOrNull { it.id == row.id }?.name.orEmpty(), MAX_EQUIPMENT_NAME) }
        // A count typed past its range or with a non-digit is refused as typed, never cut: "1520" must not become "152".
        fun badCount(value: String, old: String, max: Int) = value != old && (value.length > max.toString().length || !value.all(Char::isDigit))
        return when {
            equipment.size > MAX_EQUIPMENT && equipment.size > prev.equipment.size -> "비품은 ${MAX_EQUIPMENT}줄까지 적을 수 있어요"
            equipment.any { row -> grew(row.quantity, prev.equipment.firstOrNull { it.id == row.id }?.quantity.orEmpty(), MAX_DIGITS) } -> "숫자는 ${MAX_DIGITS}자리까지 입력할 수 있어요"
            listOf(area to prev.area, capacity to prev.capacity, pricePerDay to prev.pricePerDay).any { (n,o) -> grew(n,o,MAX_DIGITS) } -> "숫자는 ${MAX_DIGITS}자리까지 입력할 수 있어요"
            badCount(capacity, prev.capacity, MAX_CAPACITY) -> "최대 수용 인원은 1~${MAX_CAPACITY}명, 숫자로 입력해 주세요"
            equipment.any { row -> badCount(row.quantity, prev.equipment.firstOrNull { it.id == row.id }?.quantity.orEmpty(), MAX_EQUIPMENT_QUANTITY) } ->
                "비품 수량은 1~${MAX_EQUIPMENT_QUANTITY}개, 숫자로 입력해 주세요"
            grew(buildingUseEtc, prev.buildingUseEtc, MAX_BUILDING_USE_ETC) -> "기타 건축물 용도는 ${MAX_BUILDING_USE_ETC}자까지 쓸 수 있어요"
            tooLong -> "입력할 수 있는 길이를 넘었어요"
            availableDates.size > MAX_AVAILABLE_DATES -> "이용 가능 날짜는 ${MAX_AVAILABLE_DATES}일까지 고를 수 있어요"
            else -> null
        }
    }

    private fun SpaceDraft.bounded(): SpaceDraft = copy(
        name = name.take(MAX_SPACE_TITLE), address = address.take(MAX_SPACE_ADDRESS), description = description.take(MAX_SPACE_DESCRIPTION),
        rules = rules.take(MAX_SPACE_RULES), buildingName = buildingName.take(MAX_BUILDING_NAME), unitNumber = unitNumber.take(MAX_UNIT_NUMBER),
        buildingUseEtc = buildingUseEtc.take(MAX_BUILDING_USE_ETC),
        latitude = latitude.take(25), longitude = longitude.take(25),
        equipment = equipment.take(MAX_EQUIPMENT).map { it.copy(name = it.name.take(MAX_EQUIPMENT_NAME), quantity = it.quantity.take(MAX_DIGITS)) }, area = area.take(MAX_DIGITS), capacity = capacity.take(MAX_DIGITS),
        pricePerDay = if (pricePerDay.length > MAX_DIGITS && pricePerDay.take(MAX_DIGITS).toIntOrNull() == null) "" else pricePerDay.take(MAX_DIGITS), availableDates = availableDates.take(MAX_AVAILABLE_DATES),
    )

    fun loadOptions() {
        if (optionsJob?.isActive == true) return
        _state.update { it.copy(optionsLoading = true, optionsError = false) }
        optionsJob = viewModelScope.launch {
            try { val choices = repo.options(); _state.update { it.copy(options = choices) } }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { _state.update { it.copy(optionsError = true) } }
            finally { _state.update { it.copy(optionsLoading = false) } }
        }
    }

    fun selectMySpaceFilter(filter: MySpaceFilter) {
        val s = _state.value
        if (!active || s.screen != ProviderScreen.Home || s.submitting || s.detailLoading || filter == s.mySpaceFilter) return
        mySpaceRequestsTicket++
        mySpaceRequestsJob?.cancel()
        _state.update { it.copy(mySpaceFilter = filter, mySpaceRequestsLoading = false) }
        if (filter == MySpaceFilter.PendingRequests) loadMySpaceRequestDetails()
    }

    /** Headcount exists only in application detail; this read never changes the received-request screen's state. */
    fun loadMySpaceRequestDetails() {
        val s = _state.value
        if (!active || s.screen != ProviderScreen.Home || s.mySpaceFilter != MySpaceFilter.PendingRequests) return
        val pending = s.requests.filter { it.status == RequestStatus.Pending }.associateBy { it.id }
        val cached = s.mySpaceRequestDetails.filter { (id, detail) -> pending[id]?.spaceId == detail.spaceId }
        _state.update { it.copy(mySpaceRequestDetails = cached) }
        // The running loop picks up new IDs itself; a list refresh must not cancel/restart its current read.
        if (mySpaceRequestsJob?.isActive == true) return
        val missing = pending.keys.any { it !in cached }
        _state.update { it.copy(mySpaceRequestsLoading = missing, mySpaceRequestsFailed = false) }
        if (!missing) return
        val ticket = ++mySpaceRequestsTicket
        fun current() = active && ticket == mySpaceRequestsTicket && _state.value.screen == ProviderScreen.Home &&
            _state.value.mySpaceFilter == MySpaceFilter.PendingRequests
        mySpaceRequestsJob = viewModelScope.launch {
            val attempted = mutableSetOf<String>()
            // Each reader takes the next unread row in list order from the latest state. Readers share [attempted]
            // safely because they all run on the main thread and only pick a row between suspensions.
            suspend fun readNext() {
                while (current()) {
                    val latest = _state.value
                    val row = latest.requests.firstOrNull { it.status == RequestStatus.Pending && it.id !in attempted &&
                        it.id !in latest.mySpaceRequestDetails } ?: break
                    attempted += row.id
                    try {
                        val detail = repo.request(row.id)
                        check(detail.id == row.id && detail.spaceId == row.spaceId)
                        if (current()) _state.update { state ->
                            if (state.requests.any { it.id == row.id && it.spaceId == row.spaceId && it.status == RequestStatus.Pending })
                                state.copy(mySpaceRequestDetails = state.mySpaceRequestDetails + (row.id to detail)) else state
                        }
                    } catch (e: CancellationException) { throw e }
                    catch (e: ProviderAccessException) { denied(e.message); return }
                    catch (_: Exception) { if (current()) _state.update { it.copy(mySpaceRequestsFailed = true) } }
                }
            }
            try {
                // ponytail: no list-level headcount in the contract, so one detail read per pending row, a few at a time.
                coroutineScope { repeat(MY_SPACE_DETAIL_READS) { launch { readNext() } } }
            } finally {
                if (ticket == mySpaceRequestsTicket) _state.update { it.copy(mySpaceRequestsLoading = false) }
            }
        }
    }

    fun openSpaceDetail(id: String) {
        val s = _state.value
        if (!active || s.screen != ProviderScreen.Home || s.loading || s.error != null || s.submitting || s.detailLoading) return
        deferredLink = null
        _state.update { it.copy(stack = it.stack + ProviderScreen.SpaceInfo(id), spaceInfo = null, spaceInfoError = null) }
        retrySpaceDetail()
    }

    fun retrySpaceDetail() {
        val id = (_state.value.screen as? ProviderScreen.SpaceInfo)?.spaceId ?: return
        if (!active || _state.value.spaceInfoLoading) return
        detailJob?.cancel()
        val ticket = ++detailTicket
        _state.update { it.copy(spaceInfoLoading = true, spaceInfoError = null) }
        detailJob = viewModelScope.launch {
            try {
                val detail = repo.space(id)
                check(detail.draft.spaceId == id)
                if (ticket == detailTicket) _state.update { it.copy(spaceInfo = detail) }
            } catch (e: CancellationException) { throw e }
            catch (e: ProviderAccessException) { denied(e.message) }
            catch (_: Exception) {
                if (ticket == detailTicket) _state.update { it.copy(spaceInfoError = "공간 정보를 불러오지 못했어요. 다시 시도해 주세요") }
            } finally {
                if (ticket == detailTicket) _state.update { it.copy(spaceInfoLoading = false) }
            }
        }
    }

    fun editSpace(id: String) {
        val s = _state.value
        if (!active || s.loading || s.error != null || s.submitting || s.detailLoading || !s.showsTabBar) return
        deferredLink = null
        val ticket = ++detailTicket
        _state.update { it.copy(detailLoading = true) }
        detailJob = viewModelScope.launch {
            try {
                val detail = repo.space(id)
                if (ticket != detailTicket) return@launch
                initialDraft = detail.draft.serverFields()
                initialDates = detail.draft.availableDates
                parkedDraft = _state.value.draft
                cancelAttachmentWork()
                cancelGeocoding()
                val d = detail.draft
                val hasValidCoords = d.address.trim().isNotEmpty() &&
                    coordinateOf(d.latitude, MAX_LATITUDE) != null &&
                    coordinateOf(d.longitude, MAX_LONGITUDE) != null
                _state.update { it.copy(draft = d, detail = detail, editing = true,
                    stack = it.stack + ProviderScreen.Register(), draftError = null, previewTokens = emptyMap(),
                    geocoding = false, geocodeError = null, manualCoordinatesOpen = false,
                    lastGeocodedAddress = if (hasValidCoords) d.address.trim() else null) }
            } catch (e: CancellationException) { throw e }
            catch (e: ProviderAccessException) { denied(e.message) }
            catch (_: Exception) { if (ticket == detailTicket) _state.update { it.copy(toast = "공간 정보를 불러오지 못했어요. 다시 시도해 주세요") } }
            finally { if (ticket == detailTicket) _state.update { it.copy(detailLoading = false) } }
        }
    }

    fun askSpaceAction(id: String, action: SpaceAction) {
        val s = _state.value
        if (!active || s.loading || s.error != null || s.submitting || s.detailLoading || !s.showsTabBar) return
        val status = s.spaces.firstOrNull { it.id == id }?.status ?: return
        if (action.allowedFrom(status)) _state.update { it.copy(spaceConfirmation = SpaceConfirmation(id, action)) }
    }

    fun cancelSpaceAction() { if (!_state.value.submitting) _state.update { it.copy(spaceConfirmation = null) } }

    fun confirmSpaceAction() {
        val s = _state.value
        val confirmation = s.spaceConfirmation ?: return
        if (s.submitting) return
        _state.update { it.copy(submitting = true, spaceConfirmation = null) }
        viewModelScope.launch {
            try {
                when (confirmation.action) {
                    SpaceAction.Pause -> repo.pause(confirmation.id)
                    SpaceAction.Resume -> repo.resume(confirmation.id)
                    SpaceAction.Resubmit -> repo.resubmit(confirmation.id)
                }
                spacesRevision++
                _state.update { it.copy(toast = if (repo.serverBacked) "${confirmation.action.label} 요청을 처리했어요" else "기기 안에서만 모의로 처리했어요") }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { _state.update { it.copy(toast = spaceError(e)) } }
            finally { _state.update { it.copy(submitting = false) } }
            load() // Read only, including after a lost answer; never replay the command.
        }
    }

    /** Ends an edit: the form that names a server space goes away, so it can never reach a new registration. */
    private fun closeEditing() {
        cancelGeocoding()
        detailTicket++
        detailJob?.cancel()
        filesJob?.cancel()
        val back = parkedDraft ?: SpaceDraft()
        parkedDraft = null
        initialDraft = null
        initialDates = emptyList()
        _state.update { it.copy(editing = false, detail = null, draft = back, previewTokens = emptyMap(), fileDeletion = null, uploadProgress = null,
            geocoding = false, geocodeError = null, lastGeocodedAddress = null, manualCoordinatesOpen = false) }
        if (filesChanged) { filesChanged = false; load() }
    }

    private suspend fun refreshDetail(id: String) {
        val ticket = detailTicket
        val fresh = try {
            repo.space(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: ProviderAccessException) {
            denied(e.message)
            return
        } catch (_: Exception) {
            return // The rows stay as they are; the server still judges every change.
        }
        if (ticket == detailTicket && _state.value.editing && _state.value.draft.spaceId == id) _state.update { it.copy(detail = fresh) }
    }

    fun askDeleteFile(kind: ServerFileKind, fileId: String) {
        val s = _state.value
        if (!s.submitting && s.editing && s.detail != null) _state.update { it.copy(fileDeletion = FileDeletion(kind, fileId)) }
    }

    fun cancelDeleteFile() { if (!_state.value.submitting) _state.update { it.copy(fileDeletion = null) } }

    fun confirmDeleteFile() {
        val deletion = _state.value.fileDeletion ?: return
        changeFiles("삭제했어요") { id, detail ->
            when (deletion.kind) {
                ServerFileKind.Photo -> {
                    repo.deletePhoto(id, deletion.fileId)
                    detail.copy(photos = detail.photos.filterNot { it.id == deletion.fileId })
                }
                ServerFileKind.Proof -> {
                    repo.deleteProof(id, deletion.fileId)
                    val fresh = try {
                        repo.proofs(id)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: ProviderAccessException) {
                        throw e
                    } catch (_: Exception) {
                        detail.proofs.filterNot { it.id == deletion.fileId } // The delete itself was answered.
                    }
                    detail.copy(proofs = fresh)
                }
            }
        }
    }

    /** The first photo is the main one. The server takes the whole order, so a stale list is refused rather than half applied. */
    fun movePhoto(photoId: String, delta: Int) {
        val photos = _state.value.detail?.photos ?: return
        val from = photos.indexOfFirst { it.id == photoId }
        val to = from + delta
        if (from < 0 || to !in photos.indices) return
        val order = photos.map { it.id }.toMutableList().apply { add(to, removeAt(from)) }
        changeFiles(null) { id, detail -> detail.copy(photos = repo.reorderPhotos(id, order)) }
    }

    /** One file action at a time, never resent; anything but a clean answer re-reads what the server holds. */
    private fun changeFiles(done: String?, block: suspend (String, SpaceDetail) -> SpaceDetail) {
        val s = _state.value
        val id = s.draft.spaceId
        val detail = s.detail
        if (id == null || detail == null || !s.editing || s.submitting || s.draft.outcomeUnknown) return
        _state.update { it.copy(submitting = true, fileDeletion = null) }
        val ticket = detailTicket
        filesJob?.cancel()
        filesJob = viewModelScope.launch {
            try {
                val next = block(id, detail)
                if (ticket != detailTicket) return@launch
                filesChanged = true
                _state.update { it.copy(detail = next, toast = done ?: it.toast) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ProviderAccessException) {
                denied(e.message)
            } catch (e: Exception) {
                if (ticket != detailTicket) return@launch
                filesChanged = true
                _state.update { it.copy(toast = spaceError(e)) }
                refreshDetail(id)
            } finally {
                if (ticket == detailTicket) _state.update { it.copy(submitting = false) }
            }
        }
    }

    /** The user checked the list and decided the last send did not land: the next tap sends it. Never automatic. */
    fun retryAfterUnknownOutcome() {
        if (!_state.value.submitting) _state.update { it.copy(draft = it.draft.copy(outcomeUnknown = false), draftError = null) }
    }

    /** The user checked the list and decided it did land: the form goes away and nothing is sent. */
    fun discardAfterUnknownOutcome() {
        val s = _state.value
        if (s.submitting || !s.draft.outcomeUnknown) return
        cancelAttachmentWork()
        cancelGeocoding()
        if (s.editing) closeEditing() else _state.update {
            it.copy(draft = SpaceDraft(), previewTokens = emptyMap(), lastGeocodedAddress = null, manualCoordinatesOpen = false)
        }
        _state.update { it.copy(stack = it.stack.filterNot { screen -> screen is ProviderScreen.Register }, draftError = null, geocodeError = null) }
        load()
    }

    private fun spaceError(e: Exception) = when (e) {
        is SpaceRefusedException, is ProviderAccessException, is DecisionOutcomeUnknownException -> e.message
        else -> "처리하지 못했어요. 입력한 내용은 그대로 있어요"
    }

    fun selectActivity(code: String, selected: Boolean) = editDraft {
        if (!selected) it.copy(activityCodes = it.activityCodes - code)
        else if (_state.value.options?.activityTypes?.any { c -> c.code == code } == true) it.copy(activityCodes = it.activityCodes + code) else it
    }

    fun selectTheme(code: String?) = editDraft {
        if (code == null || _state.value.options?.commercialThemes?.any { c -> c.code == code } == true) it.copy(commercialThemeCode = code) else it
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
            if (existing.size + (_state.value.detail?.photos?.size ?: 0) + uris.distinct().count { it !in existing } > MAX_PHOTOS) {
                return _state.update { it.copy(attachmentError = "사진은 공간당 최대 ${MAX_PHOTOS}장까지 선택할 수 있어요") }
            }
        }
        if (kind == AttachmentKind.Proof && (_state.value.detail?.proofs?.size ?: 0) >= MAX_PROOFS) {
            return _state.update { it.copy(attachmentError = "증빙은 공간당 최대 ${MAX_PROOFS}개까지 올릴 수 있어요") }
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

    private fun cancelGeocoding() {
        geocodeTicket++
        geocodeJob?.cancel()
        _state.update { it.copy(geocoding = false) }
    }

    fun toggleManualCoordinates() {
        val s = _state.value
        if (!active || s.submitting || s.geocoding || s.screen !is ProviderScreen.Register) return
        _state.update { it.copy(manualCoordinatesOpen = !it.manualCoordinatesOpen, draftError = null) }
    }

    fun geocodeAddress(advanceOnSuccess: Boolean = false) {
        val s = _state.value
        val step = (s.screen as? ProviderScreen.Register)?.step ?: return
        if (!active || s.submitting || s.geocoding || step != 0) return
        val trimmedAddress = s.draft.address.trim()
        if (trimmedAddress.isEmpty()) {
            _state.update { it.copy(geocodeError = "도로명 주소를 먼저 입력해 주세요", draftError = null) }
            return
        }
        if (trimmedAddress.length > MAX_SPACE_ADDRESS) {
            _state.update { it.copy(geocodeError = "도로명 주소는 ${MAX_SPACE_ADDRESS}자까지 쓸 수 있어요", draftError = null) }
            return
        }
        geocodeJob?.cancel()
        val ticket = ++geocodeTicket
        _state.update { it.copy(geocoding = true, geocodeError = null, draftError = null) }
        geocodeJob = viewModelScope.launch {
            val result = try {
                geocoder.geocode(trimmedAddress)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                GeocodeResult.Failed
            }
            if (!active || ticket != geocodeTicket) return@launch
            val current = _state.value
            val currentScreen = current.screen as? ProviderScreen.Register
            if (currentScreen?.step != 0 || current.draft.address.trim() != trimmedAddress) {
                _state.update { it.copy(geocoding = false) }
                return@launch
            }
            when (result) {
                is GeocodeResult.Found -> {
                    val latText = coordinateText(result.coordinate.latitude)
                    val lngText = coordinateText(result.coordinate.longitude)
                    val nextDraft = current.draft.copy(latitude = latText, longitude = lngText)
                    val stepError = if (advanceOnSuccess) nextDraft.stepError(0) else null
                    _state.update {
                        it.copy(
                            draft = nextDraft,
                            geocoding = false,
                            geocodeError = null,
                            lastGeocodedAddress = trimmedAddress,
                            draftError = stepError,
                            stack = if (advanceOnSuccess && stepError == null) {
                                it.stack.dropLast(1) + ProviderScreen.Register(1)
                            } else {
                                it.stack
                            },
                        )
                    }
                }
                GeocodeResult.NotFound -> _state.update {
                    it.copy(
                        geocoding = false,
                        manualCoordinatesOpen = true,
                        geocodeError = "입력한 주소의 좌표를 찾지 못했어요. 주소를 확인하거나 아래에서 좌표를 직접 입력해 주세요.",
                    )
                }
                GeocodeResult.Unavailable -> _state.update {
                    it.copy(
                        geocoding = false,
                        manualCoordinatesOpen = true,
                        geocodeError = "이 기기에서는 주소 자동 변환을 사용할 수 없어요. 아래에서 좌표를 직접 입력해 주세요.",
                    )
                }
                GeocodeResult.Failed -> _state.update {
                    it.copy(
                        geocoding = false,
                        manualCoordinatesOpen = true,
                        geocodeError = "주소를 좌표로 변환하지 못했어요. 잠시 후 다시 시도하거나 아래에서 좌표를 직접 입력해 주세요.",
                    )
                }
            }
        }
    }

    fun goToStep(step: Int) {
        if (_state.value.screen is ProviderScreen.Register && !_state.value.submitting) {
            cancelGeocoding()
            replaceTop(ProviderScreen.Register(step.coerceIn(0, LAST_STEP)))
        }
    }

    fun nextStep() {
        val s = _state.value
        val step = (s.screen as? ProviderScreen.Register)?.step ?: return
        // Steps 0-2 never read attachments, so a background file check must not block them.
        if (s.submitting || (step == 0 && s.geocoding) || (s.attachmentBusy && step >= ATTACHMENT_STEP)) return
        // Restore and editDraft keep the draft bounded; never advance or submit if that invariant were broken.
        if (s.draft.bounded() != s.draft) return _state.update { it.copy(draftError = "한 칸에 ${MAX_TEXT}자까지 입력할 수 있어요") }
        if (step == 0) {
            s.draft.nonCoordinateStep0Error()?.let { error ->
                return _state.update { it.copy(draftError = error) }
            }
            val hasCoords = coordinateOf(s.draft.latitude, MAX_LATITUDE) != null &&
                coordinateOf(s.draft.longitude, MAX_LONGITUDE) != null
            if (!hasCoords && !s.manualCoordinatesOpen) {
                geocodeAddress(advanceOnSuccess = true)
                return
            }
        }
        val error = s.draft.stepError(step)
        if (error != null) return _state.update { it.copy(draftError = error) }
        if (step < LAST_STEP) return replaceTop(ProviderScreen.Register(step + 1))
        // Final gate: every step must still be valid (earlier steps may have been skipped or edited since).
        val firstInvalid = (0 until LAST_STEP).firstOrNull { s.draft.stepError(it) != null }
        if (firstInvalid != null) {
            return _state.update { it.copy(stack = it.stack.dropLast(1) + ProviderScreen.Register(firstInvalid), draftError = it.draft.stepError(firstInvalid)) }
        }
        if (s.draft.outcomeUnknown) return _state.update { it.copy(draftError = "이전 요청 결과를 확인하지 못했어요. 내 공간 목록에서 등록·첨부 내역을 먼저 확인해 주세요") }
        val snapshot = s.draft
        _state.update { it.copy(submitting = true) }
        viewModelScope.launch {
            try {
                var draft = checkedAttachments(snapshot)
                draft.stepError(3)?.let { error ->
                    _state.update { it.copy(draft = draft, stack = it.stack.dropLast(1) + ProviderScreen.Register(3), draftError = error) }
                    return@launch
                }
                suspend fun mutate(block: suspend () -> Unit) {
                    if (repo.serverBacked) _state.update { it.copy(draft = it.draft.copy(outcomeUnknown = true)) }
                    // Save synchronously before suspending: process death must not permit an automatic replay.
                    saved[KEY_DRAFT] = _state.value.draft
                    try { block(); currentCoroutineContext().ensureActive() }
                    catch (e: SpaceRefusedException) { _state.update { it.copy(draft = it.draft.copy(outcomeUnknown = false)) }; throw e }
                    catch (e: ProviderAccessException) { _state.update { it.copy(draft = it.draft.copy(outcomeUnknown = false)) }; throw e }
                    _state.update { it.copy(draft = it.draft.copy(outcomeUnknown = false)) }
                }
                var id = draft.spaceId
                if (id == null) {
                    mutate {
                        id = repo.submit(draft)
                        currentCoroutineContext().ensureActive()
                        draft = draft.copy(spaceId = id)
                        initialDraft = draft.serverFields(); initialDates = draft.availableDates
                        _state.update { it.copy(draft = draft, editing = true, detail = SpaceDetail(null, draft, emptyList(), emptyList())) }
                    }
                    spacesRevision++
                } else if (_state.value.editing && draft.serverFields() != initialDraft) {
                    val target = id
                    val datesChanged = draft.availableDates != initialDates
                    val fieldsChanged = draft.serverFields().copy(availableDates = initialDates) != initialDraft
                    mutate {
                        if (fieldsChanged) repo.update(target, draft, sendDates = datesChanged)
                        else repo.changeAvailableDates(target, draft.availableDates)
                        initialDraft = draft.serverFields(); initialDates = draft.availableDates
                    }
                    spacesRevision++
                }
                val target = checkNotNull(id)
                // One request per file: the server caps a request at 100MB, and a file that landed is never offered again.
                val total = listOfNotNull(draft.proof).size + draft.photos.size
                var sent = 0
                fun progress() = _state.update { it.copy(uploadProgress = "${++sent}/$total") }
                draft.proof?.let { file ->
                    progress()
                    lateinit var proof: ServerProof
                    mutate { proof = repo.addProof(target, checkNotNull(draft.proofTypeCode), file) { attachmentReader.openForUpload(it.uri) } }
                    draft = draft.copy(proof = null, proofTypeCode = null)
                    _state.update { it.copy(draft = draft, detail = it.detail?.run { copy(proofs = proofs + proof) }) }
                }
                for (photo in draft.photos) {
                    progress()
                    var photos = emptyList<ServerPhoto>()
                    mutate { photos = repo.addPhotos(target, listOf(photo)) { attachmentReader.openForUpload(it.uri) } }
                    draft = draft.copy(photos = draft.photos - photo)
                    _state.update { it.copy(draft = draft, detail = it.detail?.copy(photos = photos), previewTokens = it.previewTokens - photo.uri) }
                }
                closeEditing()
                _state.update { it.copy(stack = listOf(ProviderScreen.Home),
                    toast = if (repo.serverBacked) "공간 정보를 저장했어요. 검수 상태는 내 공간에서 확인해 주세요" else "검수 요청을 기기 안에서만 모의로 처리했어요") }
                load()
            } catch (e: CancellationException) { throw e }
            catch (e: ProviderAccessException) { denied(e.message) }
            catch (e: Exception) {
                _state.update { it.copy(draftError = spaceError(e), toast = spaceError(e)) }
                if (e is DecisionOutcomeUnknownException) load() // The list is how the user finds out what landed.
            }
            finally { _state.update { it.copy(submitting = false, uploadProgress = null) }; if (active) saved[KEY_DRAFT] = _state.value.draft }
        }
    }

    /** Leaves the wizard with local saved-state metadata only; no server draft endpoint exists. */
    fun saveDraftAndExit() {
        val s = _state.value
        if (s.submitting) return
        cancelAttachmentWork()
        cancelGeocoding()
        val toast = when {
            !repo.serverBacked -> "서버에 저장하지 않은 로컬 모의 내용이에요"
            s.draft.outcomeUnknown -> "요청 결과를 확인하지 못했어요. 내 공간에서 등록·첨부 내역을 확인해 주세요"
            s.draft.spaceId != null -> "이미 저장된 내용은 그대로예요. 나머지는 공간 수정에서 이어서 할 수 있어요"
            else -> "작성 내용은 서버에 저장하지 않았어요. 나중에 다시 입력해야 할 수 있어요"
        }
        if (s.editing) closeEditing()
        _state.update { it.copy(stack = it.stack.filterNot { screen -> screen is ProviderScreen.Register }, draftError = null, geocodeError = null, toast = toast) }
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
        /** Pending-request detail reads in flight at once on the home pending filter. */
        private const val MY_SPACE_DETAIL_READS = 4
        val MAX_DIGITS = Int.MAX_VALUE.toString().length
        private const val KEY_DRAFT = "provider_draft"
        private const val KEY_STEP = "provider_register_step"
        private const val KEY_ROOT = "provider_root_tab"
        private const val KEY_FILTER = "provider_requests_filter"
        private const val KEY_PARKED = "provider_parked_draft"
    }
}

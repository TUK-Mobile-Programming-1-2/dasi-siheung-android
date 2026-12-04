package com.dasisiheung.android.feature.provider

import com.dasisiheung.android.feature.provider.ProviderViewModel.Companion.MAX_DIGITS
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Locale

/**
 * Received requests: reading the list (whole or one space), the open review's detail, decisions, price offers and
 * the chat a request opens. Owns the request-list tickets; [ProviderViewModel.load] and a denial order against them too.
 */
internal class ProviderRequests(store: ProviderStore, vm: ProviderCoordinator) : ProviderPart(store, vm) {
    private var planJob: Job? = null
    private var chatJob: Job? = null
    /** Bumped by every completed decision (and by a denial), so a list read started earlier is not applied. */
    var requestsRevision = 0
    /** Ticket of every request-list read (load or refresh) and of the newest one applied, so reads land in start order. */
    var requestReads = 0
    var appliedRead = 0
    /** Bumped whenever the received-requests list changes scope, so a one-space read for an older scope is dropped. */
    var requestScopeTicket = 0

    fun cancelPlan() {
        planJob?.cancel()
    }

    fun cancelChat() {
        chatJob?.cancel()
    }

    /**
     * A request-list read may be applied only if no local mutation happened since it started and no read started
     * later was already applied; claiming it records it as the newest applied read.
     */
    fun claimRead(ticket: Int, revisionAtStart: Int): Boolean {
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
            return vm.denied(e.message)
        } catch (_: Exception) {
            if (current()) _state.update { it.copy(requestsStale = true, toast = "목록을 새로 불러오지 못했어요") }
            return
        }
        if (claimRead(ticket, at)) {
            _state.update { it.withRequests(fresh).copy(requestsStale = false, today = today()) }
            readOfferIfItsTurnChanged()
        }
    }

    /** A list that hands the open review to either side's turn says nothing about the amount: only the detail does. */
    fun readOfferIfItsTurnChanged() {
        val s = _state.value
        val id = (s.screen as? ProviderScreen.Review)?.requestId ?: return
        val row = s.requests.firstOrNull { it.id == id } ?: return
        val needsOffer = row.negotiation == Negotiation.WaitingForProvider ||
            row.negotiation == Negotiation.WaitingForApplicant ||
            row.negotiation == Negotiation.OfferRejected
        if (needsOffer && s.reviewOffer == null && !s.reviewPlanFailed && planJob?.isActive != true) loadReviewPlan(id)
    }

    /** Refreshes the current scope without replaying decisions. */
    fun retryRequests() {
        val space = _state.value.stack.filterIsInstance<ProviderScreen.Requests>().lastOrNull()?.spaceId
        val scopeTicket = requestScopeTicket
        viewModelScope.launch { if (space == null) refreshRequests() else refreshSpaceRequests(space, scopeTicket) }
    }

    /** The home pending-row action rechecks the live row, so a stale tap cannot open a now-terminal request. */
    fun openPendingRequest(id: String) {
        val s = _state.value
        val currentDay = today()
        if (s.screen != ProviderScreen.Home || s.mySpaceFilter != MySpaceFilter.PendingRequests ||
            s.requests.none { it.id == id && it.displayStatus(currentDay) == RequestStatus.Pending }) return
        vm.open(ProviderScreen.Review(id))
    }

    /** The list row has no plan on the live server; it is fetched for the open review only and never blocks a decision. */
    fun loadReviewPlan(id: String) {
        planJob?.cancel()
        _state.update { it.withoutOfferDialog().copy(reviewPlan = null, reviewPlanFailed = false, reviewOffer = null) }
        val row = _state.value.requests.firstOrNull { it.id == id }
        if (row?.plan != null && !row.negotiating && row.negotiation != Negotiation.OfferRejected && !_state.value.serverBacked) return
        fun stillOpen() = (_state.value.screen as? ProviderScreen.Review)?.requestId == id
        val revisionAtStart = requestsRevision
        val readAtStart = appliedRead
        planJob = viewModelScope.launch {
            try {
                val detail = repo.request(id)
                check(detail.id == id && detail.spaceId == row?.spaceId) { "request detail mismatch" }
                if (detail.negotiation == Negotiation.WaitingForProvider && (detail.pendingOfferAmount == null || detail.listTotalPrice == null)) {
                    throw IllegalStateException("negotiation detail missing pending amount or list total")
                }
                if (!stillOpen()) return@launch
                val statusIsCurrent = revisionAtStart == requestsRevision && readAtStart == appliedRead
                if (statusIsCurrent && row?.status != detail.status) requestsRevision++
                _state.update { state ->
                    state.copy(reviewPlan = detail.plan.orEmpty(), reviewOffer = ReviewOffer(detail.negotiation, detail.pendingOfferAmount, detail.listTotalPrice, detail.offerableSides), requests = state.requests.map {
                        // The detail is the newer read: its turn, amount, and application fields must agree with what is shown.
                        if (it.id == id) it.copy(
                            plan = detail.plan,
                            status = if (statusIsCurrent) detail.status else it.status,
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
                vm.denied(e.message)
            } catch (_: Exception) {
                if (stillOpen()) _state.update { it.copy(reviewPlanFailed = true) }
            }
        }
    }

    fun retryReviewPlan() {
        (_state.value.screen as? ProviderScreen.Review)?.let { loadReviewPlan(it.requestId) }
    }

    /**
     * Reads one space's requests with the server's spaceId filter and puts them in place of that space's rows; the other
     * spaces' rows stay. Ordered against the other request reads like [refreshRequests].
     */
    suspend fun refreshSpaceRequests(spaceId: String, scopeTicket: Int) {
        if (!active || scopeTicket != requestScopeTicket) return
        val at = requestsRevision
        val ticket = ++requestReads
        fun currentScope() = active && scopeTicket == requestScopeTicket
        val scoped = try {
            repo.requestsOf(spaceId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: ProviderAccessException) {
            if (currentScope()) vm.denied(e.message)
            return
        } catch (_: Exception) {
            if (currentScope() && at == requestsRevision && ticket > appliedRead) _state.update { it.copy(requestsStale = true, toast = "목록을 새로 불러오지 못했어요") }
            return
        }
        if (currentScope() && claimRead(ticket, at)) {
            _state.update { it.withRequests(it.requests.filter { r -> r.spaceId != spaceId } + scoped.filter { r -> r.spaceId == spaceId }).copy(requestsStale = false, today = today()) }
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
        if (review.confirm != kind || s.submitting) return
        if (!isPending(review.requestId)) return cancelConfirm()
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

    fun isPending(id: String): Boolean {
        val currentDay = today()
        return _state.value.requests.any { it.id == id && it.displayStatus(currentDay) == RequestStatus.Pending }
    }

    /**
     * Runs only with the matching confirmation open on a still-pending request; one action at a time. The server
     * answers with the decided request only: that is shown at once, then the list is fetched for the requests it
     * closed and the counts.
     */
    private fun act(kind: ReviewConfirm, done: String, block: suspend (String) -> SpaceRequest) {
        val s = _state.value
        val review = s.screen as? ProviderScreen.Review ?: return
        if (review.confirm != kind || s.submitting) return
        if (!isPending(review.requestId)) return cancelConfirm()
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
}

/** An open offer dialog names an amount or ceiling that is no longer known to be current. */
private fun ProviderUiState.withoutOfferDialog(): ProviderUiState {
    val top = screen as? ProviderScreen.Review ?: return this
    return if (top.confirm == ReviewConfirm.AcceptOffer || top.confirm == ReviewConfirm.RejectOffer || top.confirm == ReviewConfirm.CounterOffer) {
        copy(stack = stack.dropLast(1) + top.copy(confirm = null))
    } else this
}

/**
 * Applies a fetched request list. A review that vanished is dropped; a review that was opened while pending
 * and was decided elsewhere is also dropped so stale action buttons cannot stay on screen. Reviews opened
 * directly for already-decided (e.g. Approved/Closed) requests stay open as read-only details.
 */
internal fun ProviderUiState.withRequests(fresh: List<SpaceRequest>): ProviderUiState {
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

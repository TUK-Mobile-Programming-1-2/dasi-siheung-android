package com.dasisiheung.android.feature.provider

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Received reviews: the inbox and its one-space view, replies, and the home badge. Owns the reviews ticket, so a list
 * or badge answer that a newer read, a leave or a denial replaced is never applied.
 */
internal class ProviderReviews(store: ProviderStore, vm: ProviderCoordinator) : ProviderPart(store, vm) {
    private var reviewsJob: Job? = null
    private var replyJob: Job? = null
    private var badgeJob: Job? = null
    private var reviewsTicket = 0

    /** Leaving or clearing the inbox: a running list read must not land. */
    fun cancelReads() {
        reviewsTicket++
        reviewsJob?.cancel()
    }

    fun cancelReply() {
        replyJob?.cancel()
    }

    fun cancelBadge() {
        badgeJob?.cancel()
    }

    /** The home badge. A failure only hides it: the inbox itself reports why when opened. */
    fun refreshReviewBadge() {
        // A newer refresh replaces an older one, so a slow earlier answer cannot overwrite a fresher count.
        badgeJob?.cancel()
        val ticket = reviewsTicket
        badgeJob = viewModelScope.launch {
            val count = try { repo.unrepliedReviewCount() } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
            if (active && ticket == reviewsTicket) _state.update { it.copy(unrepliedReviews = count) }
        }
    }

    /**
     * Provider-owned received reviews; never discards a registration draft or another open flow. [spaceId] (a space card
     * or its detail) shows only that space's reviews, filtered here on the payload's spaceId; the detail may open it too.
     */
    fun openReviews(spaceId: String? = null): Boolean {
        val s = _state.value
        if (!active || s.submitting || s.detailLoading || !(s.showsTabBar || (spaceId != null && s.screen is ProviderScreen.SpaceInfo))) return false
        deferredLink = null
        vm.open(ProviderScreen.Reviews)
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
                if (active && ticket == reviewsTicket) vm.denied(e.message)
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
                if (active) { _state.update { it.copy(submitting = false) }; vm.denied(e.message) }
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
        vm.back()
    }
}

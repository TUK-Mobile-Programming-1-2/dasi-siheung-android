package com.dasisiheung.android.feature.provider

import java.time.LocalDate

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
    val today: LocalDate = providerToday(),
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
    val pendingCount get() = requests.count { it.displayStatus(today) == RequestStatus.Pending }
    val mySpaces get() = spaces.filter {
        when (mySpaceFilter) {
            MySpaceFilter.All -> true
            MySpaceFilter.Published -> it.status == SpaceStatus.Published
            MySpaceFilter.InReview -> it.status?.inReview == true
            MySpaceFilter.PendingRequests -> requests.any { r -> r.spaceId == it.id && r.displayStatus(today) == RequestStatus.Pending }
        }
    }
    /** Root tab owning the stack; the bottom bar shows only on that root, never over registration/review flows. */
    val rootTab get() = if (stack.first() is ProviderScreen.Requests) ProviderTab.Requests else ProviderTab.MySpace
    val showsTabBar get() = stack.size == 1
}

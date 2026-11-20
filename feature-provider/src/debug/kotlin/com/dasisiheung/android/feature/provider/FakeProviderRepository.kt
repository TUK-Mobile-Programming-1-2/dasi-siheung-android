package com.dasisiheung.android.feature.provider

import androidx.compose.runtime.Composable
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import java.io.InputStream
import java.time.LocalDate
import kotlinx.coroutines.delay

// DEBUG SOURCE SET ONLY: local fixtures for the preview host and tests. Release has no fake provider data in its classpath.

/** The preview host's VM: same owner rule as the main overload, always over the local fixtures. */
@Composable
fun providerViewModel(owner: ViewModelStoreOwner = checkNotNull(LocalViewModelStoreOwner.current)): ProviderViewModel =
    providerViewModel(owner) { FakeProviderRepository() }

class FakeProviderRepository(private val latencyMs: Long = 400) : ProviderRepository {
    override val registrationAvailable get() = true
    private val d = LocalDate.of(2026, 11, 1)
    private var spaces = listOf(
        Space("s1", "배곧 아브뉴프랑 팝업A", "80㎡ · 30,000원 / 일", SpaceStatus.Published),
        Space("s2", "정왕동 상가 2층 전시공간", "검수 심사 중 · 증빙 재첨부 필요", SpaceStatus.RevisionRequested,
            "임대차계약서를 알아볼 수 없어요. 다시 첨부해 주세요."),
    )
    var requests = listOf(
        SpaceRequest("r1", "s1", "홍길동", "팝업 판매 · 공예품", d, d.plusDays(2), 85_000,
            "시흥 로컬 청년 창작자들과 함께 자체 제작 수공예품을 전시 및 판매합니다.", conversationId = "101"),
        SpaceRequest("r2", "s1", "김OO", "전시", d.plusDays(1), d.plusDays(2), 60_000, "소규모 사진 전시"),
        SpaceRequest("r3", "s1", "박OO", "워크숍", d, d.plusDays(2), 90_000, "가죽 공예 원데이 클래스"),
    )
    var failNext = false
    var receivedReviews = listOf(ReceivedReview("1", "시연용 공간", "시연 작성자", 5, "기기 안의 모의 후기입니다.", null, spaceId = "s1"))
    /** Holds what a detail read returns, by space id; a space with no entry has fixture fields only. */
    val details = HashMap<String, SpaceDetail>()
    private var nextFile = 100
    private val options = ProviderOptions(
        activityTypes = listOf(ProviderChoice("POPUP_STORE", "팝업 판매"), ProviderChoice("EXHIBITION", "전시")),
        facilities = listOf(ProviderChoice("WIFI", "와이파이"), ProviderChoice("PARKING", "주차")),
        buildingUses = listOf(ProviderChoice("SALES", "판매시설"), ProviderChoice("ETC", "기타")),
        commercialThemes = listOf(ProviderChoice("CAFE_STREET", "카페 거리")),
    )

    private suspend fun step() { delay(latencyMs); if (failNext) { failNext = false; error("fake failure") } }

    override suspend fun spaces(): List<Space> { step(); return spaces }
    override suspend fun requests(): List<SpaceRequest> = requests
    override suspend fun request(id: String): SpaceRequest = requests.first { it.id == id }

    // Single assignment after computing the whole new list = atomic within this simulation.
    override suspend fun approve(id: String): SpaceRequest {
        step()
        requests = approve(id, requests)
        return requests.first { it.id == id }
    }

    override suspend fun reject(id: String, reason: String): SpaceRequest {
        step()
        rejectReasonError(reason)?.let { throw IllegalArgumentException(it) }
        val target = requests.firstOrNull { it.id == id && it.status == RequestStatus.Pending }
            ?: throw ApprovalBlockedException("이미 처리된 신청이에요")
        val rejected = target.copy(status = RequestStatus.Rejected, statusReason = reason.trim(), negotiation = Negotiation.Settled, pendingOfferAmount = null)
        requests = requests.map { if (it.id == id) rejected else it }
        return rejected
    }

    override suspend fun acceptOffer(id: String): SpaceRequest {
        step()
        val target = requests.firstOrNull { it.id == id && it.status == RequestStatus.Pending && it.negotiation == Negotiation.WaitingForProvider && it.pendingOfferAmount != null }
            ?: throw ApprovalBlockedException("수락할 가격 제안이 없어요")
        val agreed = target.copy(agreedPrice = target.pendingOfferAmount!!, pendingOfferAmount = null, negotiation = Negotiation.Settled, respondingSide = null, offerableSides = emptySet())
        requests = requests.map { if (it.id == id) agreed else it }
        return agreed
    }

    override suspend fun rejectOffer(id: String, message: String?): SpaceRequest {
        step()
        val target = requests.firstOrNull { it.id == id && it.status == RequestStatus.Pending && it.negotiation == Negotiation.WaitingForProvider }
            ?: throw ApprovalBlockedException("거절할 가격 제안이 없어요")
        val trimmed = message?.trim()?.takeIf { it.isNotEmpty() }
        if ((trimmed?.length ?: 0) > MAX_OFFER_MESSAGE) throw ApprovalBlockedException("한마디는 ${MAX_OFFER_MESSAGE}자까지 쓸 수 있어요")
        val updatedOffers = if (target.offers.isNotEmpty()) {
            val idx = target.offers.indexOfLast { it.acceptedAt == null && it.rejectedAt == null }
            if (idx >= 0) target.offers.mapIndexed { i, o ->
                if (i == idx) o.copy(rejectedAt = "2026-11-20T12:00:00", rejectionMessage = trimmed) else o
            } else target.offers
        } else target.offers
        val rejected = target.copy(
            pendingOfferAmount = null,
            negotiation = Negotiation.OfferRejected,
            respondingSide = null,
            offerableSides = setOf("APPLICANT", "PROVIDER"),
            offers = updatedOffers,
        )
        requests = requests.map { if (it.id == id) rejected else it }
        return rejected
    }

    override suspend fun counterOffer(id: String, amount: Int, message: String?): SpaceRequest {
        step()
        val target = requests.firstOrNull {
            it.id == id && it.status == RequestStatus.Pending &&
                (it.negotiation == Negotiation.WaitingForProvider || it.negotiation == Negotiation.OfferRejected || "PROVIDER" in it.offerableSides) &&
                it.negotiation != Negotiation.WaitingForApplicant
        } ?: throw ApprovalBlockedException("상대방의 답변을 기다리는 중이에요")
        offerAmountError(amount.toString(), target.listTotalPrice)?.let { throw ApprovalBlockedException(it) }
        if ((message?.length ?: 0) > MAX_OFFER_MESSAGE) throw ApprovalBlockedException("한마디는 ${MAX_OFFER_MESSAGE}자까지 쓸 수 있어요")
        val countered = target.copy(
            pendingOfferAmount = amount,
            negotiation = Negotiation.WaitingForApplicant,
            respondingSide = "APPLICANT",
            offerableSides = setOf("APPLICANT"),
        )
        requests = requests.map { if (it.id == id) countered else it }
        return countered
    }

    override suspend fun submit(draft: SpaceDraft): String {
        step()
        val id = "s${spaces.size + 1}"
        spaces = spaces + Space(id, draft.name, "${draft.area}㎡ · ${draft.pricePerDay}원 / 일", SpaceStatus.PendingReview)
        details[id] = SpaceDetail(SpaceStatus.PendingReview, draft.serverFields().copy(spaceId = id), emptyList(), emptyList())
        return id
    }

    override suspend fun options() = options

    private fun detail(id: String) = details.getOrPut(id) {
        val space = spaces.first { it.id == id }
        SpaceDetail(space.status, SpaceDraft(spaceId = id, name = space.name, description = "로컬 시연용 공간", address = "시흥시 정왕동 1", latitude = "37.3517",
            longitude = "126.7428", area = "80", pricePerDay = "30000", availableDates = listOf(d.toString()), activityCodes = setOf("POPUP_STORE"), buildingUseCode = "SALES"),
            listOf(ServerPhoto("${id}p1", 0), ServerPhoto("${id}p2", 1)), listOf(ServerProof("${id}f1", ProofType.LeaseContract.serverCode, "임대차계약서.pdf", 2048)))
    }

    override suspend fun space(id: String): SpaceDetail { step(); return detail(id) }

    override suspend fun update(id: String, draft: SpaceDraft, sendDates: Boolean) {
        step()
        val old = detail(id)
        val dates = if (sendDates) draft.availableDates else old.draft.availableDates
        details[id] = old.copy(draft = draft.serverFields().copy(spaceId = id, availableDates = dates))
        spaces = spaces.map { if (it.id == id) it.copy(name = draft.name) else it }
    }

    override suspend fun changeAvailableDates(id: String, dates: List<String>) {
        step()
        details[id] = detail(id).let { it.copy(draft = it.draft.copy(availableDates = dates)) }
    }

    private fun setStatus(id: String, from: Set<SpaceStatus>, to: SpaceStatus) {
        if (spaces.first { it.id == id }.status !in from) throw SpaceRefusedException("현재 공간 상태에서는 할 수 없는 작업이에요")
        spaces = spaces.map { if (it.id == id) it.copy(status = to, fixReason = null) else it }
        details[id] = detail(id).copy(status = to)
    }

    override suspend fun pause(id: String) { step(); setStatus(id, setOf(SpaceStatus.Published), SpaceStatus.Paused) }
    override suspend fun resume(id: String) { step(); setStatus(id, setOf(SpaceStatus.Paused), SpaceStatus.Published) }
    override suspend fun resubmit(id: String) { step(); setStatus(id, setOf(SpaceStatus.RevisionRequested, SpaceStatus.OnHold), SpaceStatus.PendingReview) }

    override suspend fun addPhotos(id: String, files: List<LocalAttachment>, open: (LocalAttachment) -> InputStream): List<ServerPhoto> {
        step()
        val old = detail(id)
        val photos = old.photos + files.mapIndexed { i, _ -> ServerPhoto("p${nextFile++}", old.photos.size + i) }
        details[id] = old.copy(photos = photos)
        return photos
    }

    override suspend fun deletePhoto(id: String, photoId: String) {
        step()
        details[id] = detail(id).let { it.copy(photos = it.photos.filterNot { p -> p.id == photoId }) }
    }

    override suspend fun reorderPhotos(id: String, photoIds: List<String>): List<ServerPhoto> {
        step()
        val photos = photoIds.mapIndexed { i, p -> ServerPhoto(p, i) }
        details[id] = detail(id).copy(photos = photos)
        return photos
    }

    override suspend fun proofs(id: String): List<ServerProof> { step(); return detail(id).proofs }

    override suspend fun addProof(id: String, typeCode: String, file: LocalAttachment, open: (LocalAttachment) -> InputStream): ServerProof {
        step()
        val proof = ServerProof("f${nextFile++}", typeCode, file.name, file.sizeBytes)
        details[id] = detail(id).let { it.copy(proofs = it.proofs + proof) }
        return proof
    }

    override suspend fun deleteProof(id: String, proofId: String) {
        step()
        details[id] = detail(id).let { it.copy(proofs = it.proofs.filterNot { p -> p.id == proofId }) }
    }

    override suspend fun reviews(): List<ReceivedReview> { step(); return receivedReviews }

    override suspend fun replyToReview(reviewId: String, content: String): ReviewReply {
        step()
        reviewReplyError(content)?.let { throw SpaceRefusedException(it) }
        if (receivedReviews.none { it.id == reviewId }) throw SpaceRefusedException("후기를 찾을 수 없어요")
        receivedReviews = receivedReviews.map { if (it.id == reviewId) it.copy(reply = content.trim()) else it }
        return ReviewReply(reviewId, content.trim())
    }

    // Neither consumes failNext: the badge runs after every load and must not take a failure meant for another call.
    override suspend fun unrepliedReviewCount(): Int { delay(latencyMs); return receivedReviews.count { it.reply == null } }

    /** Like the server: one chat per request, the same id on every call. */
    override suspend fun openConversation(id: String): String {
        delay(latencyMs)
        val request = requests.firstOrNull { it.id == id } ?: throw ProviderAccessException("이 신청의 채팅을 열 수 없어요")
        request.conversationId?.let { return it }
        val opened = "${900 + requests.indexOf(request)}"
        requests = requests.map { if (it.id == id) it.copy(conversationId = opened) else it }
        return opened
    }
}

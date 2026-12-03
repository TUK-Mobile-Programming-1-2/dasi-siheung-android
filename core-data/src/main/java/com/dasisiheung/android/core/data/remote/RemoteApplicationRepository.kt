package com.dasisiheung.android.core.data.remote

import com.dasisiheung.android.core.data.auth.AuthRepository
import com.dasisiheung.android.core.data.auth.SessionState
import com.dasisiheung.android.core.data.explore.AccountScoped
import com.dasisiheung.android.core.data.explore.ActivityType
import com.dasisiheung.android.core.data.explore.Application
import com.dasisiheung.android.core.data.explore.ApplicationDraft
import com.dasisiheung.android.core.data.explore.SUBMITTED_PLAN_MAX
import com.dasisiheung.android.core.data.explore.submittedPlanText
import com.dasisiheung.android.core.data.explore.ApplicationDraftCleanup
import com.dasisiheung.android.core.data.explore.ApplicationRepository
import com.dasisiheung.android.core.data.explore.ApplicationStatus
import com.dasisiheung.android.core.data.explore.CancelResult
import com.dasisiheung.android.core.data.explore.PriceAgreement
import com.dasisiheung.android.core.data.tryOrNull
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.temporal.ChronoUnit

class RemoteApplicationRepository(
    private val api: DasiApi,
    private val imageUrls: ImageUrlResolver,
    private val auth: AuthRepository? = null,
    private val draftStore: ApplicationDraftStore? = null,
    private val today: () -> LocalDate = { LocalDate.now(seoul) },
) : ApplicationRepository, AccountScoped, ApplicationDraftCleanup {
    private val _draft = MutableStateFlow<ApplicationDraft?>(null)
    /** [owner]와 [_draft]는 화면(메인)과 계정 정리(백그라운드)가 함께 바꾸므로 이 잠금 안에서만 바꾼다. */
    private val draftLock = Any()
    @Volatile private var owner: Long? = null
    private val draftMutex = Mutex()
    private val draftGeneration = java.util.concurrent.atomic.AtomicLong()
    private val memberId: Long? get() = (auth?.session?.value as? SessionState.LoggedIn)?.memberId

    /**
     * 다른 계정의 초안이면 지운다. 주인이 없는 초안(세션 복원 전·로그아웃 중에 시작)은 지우지 않고
     * 처음 보이는 회원이 이어받는다([adoptUnownedDraft]).
     */
    override fun clearAccountState() {
        synchronized(draftLock) {
            val current = owner
            if (current != null && current != memberId) { draftGeneration.incrementAndGet(); owner = null; _draft.value = null }
        }
    }
    override val draft: StateFlow<ApplicationDraft?> = _draft.asStateFlow()

    override fun startDraft(spaceId: String) {
        synchronized(draftLock) {
            val current = memberId
            if (owner != current || _draft.value?.spaceId != spaceId) {
                draftGeneration.incrementAndGet()
                owner = current
                _draft.value = current?.let { storedDraft(it, spaceId) } ?: ApplicationDraft(spaceId)
            }
        }
    }

    /**
     * 기기에 저장된 초안. 읽지 못하면(깨진 기록, 이름이 바뀐 enum) 그 기록을 지우고 새 초안으로 시작한다.
     * 지우지 않으면 그 공간에서는 다음 저장도 계속 막힌다.
     */
    private fun storedDraft(account: Long, spaceId: String): ApplicationDraft? {
        val store = draftStore ?: return null
        val stored = runCatching { store.read(account, spaceId) }.getOrElse {
            runCatching { store.remove(account, spaceId) }
            null
        } ?: return null
        // 지난 날짜로 저장된 기간은 비운다. 그대로 두면 보내기에서야 서버가 거절한다.
        val start = stored.start
        return if (start != null && start.isBefore(today())) stored.copy(start = null, end = null) else stored
    }

    /**
     * 로그아웃·계정 전환 뒤 이전 회원이 기기에 저장한 초안을 모두 지운다(AccountStateCleaner가 부른다).
     * 저장과 같은 잠금 안에서 지운다. 로그아웃 직전에 시작한 저장이 지운 뒤에 다시 써 넣지 않게 한다.
     */
    override suspend fun forgetStoredDrafts(memberId: Long) {
        draftMutex.withLock { tryOrNull { draftStore?.removeAll(memberId) } }
    }

    /**
     * 로그인한 회원 말고 다른 회원의 초안과 보관 기간이 지난 초안을 지운다. 토큰 만료로 남겨 둔 초안이
     * 다른 사람이 로그인한 뒤에도, 다시 읽히지 않아 무기한 남는 일을 막는다.
     */
    override suspend fun sweepStoredDrafts(signedInMember: Long) {
        draftMutex.withLock { tryOrNull { draftStore?.removeOthersAndExpired(signedInMember) } }
    }

    /**
     * 세션이 복원되기 전(회원 ID 없음)에 시작한 초안은 아직 주인이 없다. 처음 로그인 상태가 보이면
     * 다른 계정으로 보고 지우지 않고 그 회원의 초안으로 넘긴다. 아직 손대지 않은 빈 초안이면 저장된 초안을 불러온다.
     */
    private fun adoptUnownedDraft() {
        synchronized(draftLock) {
            val current = memberId ?: return
            if (auth == null || owner != null) return
            owner = current
            val draft = _draft.value ?: return
            if (draft == ApplicationDraft(draft.spaceId)) storedDraft(current, draft.spaceId)?.let { _draft.value = it }
        }
    }

    override fun updateDraft(transform: (ApplicationDraft) -> ApplicationDraft) {
        synchronized(draftLock) {
            adoptUnownedDraft()
            if (auth != null && owner != memberId) { clearAccountState(); return }
            _draft.update { it?.let(transform) }
        }
    }

    override suspend fun saveDraft() {
        val store = checkNotNull(draftStore)
        val (account, value, generation) = synchronized(draftLock) {
            adoptUnownedDraft()
            val acc = checkNotNull(memberId) { "no signed-in account" }
            val current = checkNotNull(_draft.value) { "no draft" }
            check(owner == acc)
            Triple(acc, current, draftGeneration.get())
        }
        draftMutex.withLock {
            check(generation == draftGeneration.get() && memberId == account && owner == account)
            withContext(Dispatchers.IO) { store.write(account, value) }
            check(memberId == account && owner == account && generation == draftGeneration.get()) { "draft context changed" }
        }
    }

    override suspend fun submit(): Application {
        val (d, submissionOwner, submissionGeneration) = synchronized(draftLock) {
            adoptUnownedDraft()
            Triple(checkNotNull(_draft.value) { "draft" }, owner, draftGeneration.get())
        }
        val start = checkNotNull(d.start) { "start" }
        val end = checkNotNull(d.end) { "end" }
        if (end.isBefore(start)) {
            throw ApiException(400, "INVALID_PERIOD", "종료일은 시작일 이후여야 해요.")
        }
        val spaceId = d.spaceId.toLong()
        // 공간이 허용하는 활동·수용 인원·가격 협의/정가 상한·예약 가능일 안에 맞춰 신청한다.
        val space = ApiCall.call { api.space(spaceId) }
        val request = buildApplicationRequest(space, d, spaceId, start, end)
        val dto = ApiCall.call { api.apply(request) }
        val clearedCurrent = synchronized(draftLock) {
            if (!draftGeneration.compareAndSet(submissionGeneration, submissionGeneration + 1)) return@synchronized false
            if (owner == submissionOwner && _draft.value?.spaceId == d.spaceId) _draft.value = null
            true
        }
        if (clearedCurrent && submissionOwner != null && draftStore != null) {
            // The server submission has already succeeded; a local cleanup failure must not report it as failed.
            try {
                draftMutex.withLock { if (draftGeneration.get() == submissionGeneration + 1) withContext(Dispatchers.IO) { draftStore.remove(submissionOwner, d.spaceId) } }
            } catch (e: CancellationException) { throw e } catch (_: Exception) { }
        }
        return dto.toApplication(imageUrls, today())
    }

    override suspend fun application(id: String): Application? = try {
        ApiCall.call { api.application(id.toLong()) }.toApplication(imageUrls, today())
    } catch (e: ApiException) {
        if (e.httpStatus == 404 || e.httpStatus == 403) null else throw e
    }

    /**
     * 내가 보낸 신청 목록. 신청자가 직접 취소한 것은 뺀다.
     * 거절된 신청은 남긴다: 서버가 승인·거절 알림을 만들지 않아도 신청자가 거절과 사유를 이 목록에서 알 수 있어야 한다.
     * 신청은 100건을 넘을 수 있어 끝까지 받은 뒤 거른다. 그래서 칩별 개수가 일부만 세지 않는다.
     */
    override suspend fun myApplications(): List<Application> {
        val order = listOf(ApplicationStatus.REVIEWING, ApplicationStatus.CONFIRMED, ApplicationStatus.COMPLETED, ApplicationStatus.AUTO_CLOSED, ApplicationStatus.REJECTED)
        val currentDay = today()
        return fetchAllPages({ it.id }) { page -> ApiCall.call { api.myApplications(page = page, size = SERVER_PAGE_MAX) } }
            .map { it.toApplication(imageUrls, currentDay) }
            .filter { it.status != ApplicationStatus.CANCELED }
            .sortedWith(compareBy<Application> { order.indexOf(it.status) }.thenByDescending { it.id.toLong() })
    }

    override suspend fun cancelApplication(id: String) {
        ApiCall.call { api.cancelApplication(id.toLong(), CancelApplicationRequest()) }
    }

    override suspend fun cancelReservation(id: String): CancelResult {
        val app = ApiCall.call { api.application(id.toLong()) }
        // 제품 규칙: 이용 3일 전까지 무료 취소, 그 뒤에는 제공자와 협의한다(서버는 이용 시작일 전까지 취소를 받는다).
        val start = app.startDate.toDate() ?: return CancelResult.NEEDS_NEGOTIATION
        if (ChronoUnit.DAYS.between(today(), start) < 3) return CancelResult.NEEDS_NEGOTIATION
        ApiCall.call { api.cancelApplication(id.toLong(), CancelApplicationRequest()) }
        return CancelResult.CANCELED
    }

    override suspend fun acceptOffer(applicationId: String): Application =
        ApiCall.call { api.acceptOffer(applicationId.toLong()) }.toApplication(imageUrls, today())

    override suspend fun rejectOffer(applicationId: String, message: String): Application =
        ApiCall.call { api.rejectOffer(applicationId.toLong(), RejectOfferRequest(message.trim().ifEmpty { null })) }.toApplication(imageUrls, today())

    /** 역제안(`POST /applications/{id}/offers`). 응답에는 새 협상 상태가 들어 있다. */
    override suspend fun counterOffer(applicationId: String, amount: Int, message: String): Application =
        ApiCall.call { api.offer(applicationId.toLong(), PriceOfferRequest(amount, message.trim().ifEmpty { null })) }.toApplication(imageUrls, today())

    /** 제공자가 보낸 가격 제안을 받아들인다. */
    override suspend fun applyAgreement(applicationId: String, agreement: PriceAgreement): Application =
        ApiCall.call { api.acceptOffer(applicationId.toLong()) }.toApplication(imageUrls, today())
}

internal fun buildApplicationRequest(
    space: SpaceDetailDto,
    d: ApplicationDraft,
    spaceId: Long,
    start: LocalDate,
    end: LocalDate,
): ApplicationRequest {
    val allowedTypes = space.activityTypes.toSet()
    val chosenType = d.activityType?.toApi()?.takeIf { allowedTypes.isEmpty() || it in allowedTypes }
    val purposeMatched = ActivityType.entries
        .filter { allowedTypes.isEmpty() || it.toApi() in allowedTypes }
        .firstOrNull { d.purpose.contains(it.label) }
        ?.toApi()
    val type = chosenType
        ?: purposeMatched
        ?: space.activityTypes.firstOrNull()
        ?: "POPUP_STORE"
    val apiType = runCatching { com.dasisiheung.android.core.data.remote.ActivityType.valueOf(type) }
        .getOrDefault(com.dasisiheung.android.core.data.remote.ActivityType.POPUP_STORE)

    val openDates = space.availableDates.mapNotNull { it.toDate() }.toSet()
    if (openDates.isNotEmpty()) {
        val daysCount = ChronoUnit.DAYS.between(start, end)
        val closedDay = (0L..daysCount).map { start.plusDays(it) }.firstOrNull { it !in openDates }
        if (closedDay != null) {
            throw ApiException(409, "PERIOD_NOT_AVAILABLE", "고른 기간에 예약할 수 없는 날짜(${closedDay})가 포함돼 있어요.")
        }
    }

    val maxCap = space.maxCapacity?.takeIf { it > 0 }?.coerceAtMost(200) ?: 200
    val headcount = d.people.coerceIn(1, maxCap)
    val days = (ChronoUnit.DAYS.between(start, end) + 1).toInt().coerceAtLeast(1)
    val listTotal = space.dailyPrice.takeIf { it > 0 }?.let { it.toLong() * days }
    // 가격 협의를 받지 않거나 정가가 0원인 공간은 제안 금액 없이 신청한다(정가 0원에 양수 제안 시 INVALID_OFFER_PRICE).
    val negotiable = space.priceNegotiable && listTotal != null
    val rawOffer = d.price.trim().replace(",", "").toIntOrNull()
    val offer = rawOffer?.takeIf { it > 0 && negotiable }
    if (offer != null && listTotal != null && offer.toLong() > listTotal) {
        throw ApiException(400, "INVALID_OFFER_PRICE", "희망 대관료(${offer}원)가 정가 합계(${listTotal}원)를 넘길 수 없어요.")
    }

    val plan = submittedPlanText(d, negotiable).take(SUBMITTED_PLAN_MAX)
    return ApplicationRequest(
        spaceId = spaceId,
        activityType = apiType,
        activityTitle = d.purpose.ifBlank { "이용 신청" }.take(60),
        plan = plan,
        headcount = headcount,
        startDate = start.toString(),
        endDate = end.toString(),
        offerAmount = offer,
        offerMessage = d.equipment.takeIf { it.isNotBlank() && offer != null }?.let { "필요 비품: ${it.trim()}" },
    )
}

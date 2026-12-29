package com.dasisiheung.android.feature.explore

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dasisiheung.android.core.data.explore.ApplicationDraft
import com.dasisiheung.android.core.data.explore.ApplicationRepository
import com.dasisiheung.android.core.data.explore.SUBMITTED_PLAN_MAX
import com.dasisiheung.android.core.data.explore.Space
import com.dasisiheung.android.core.data.explore.SpaceRepository
import com.dasisiheung.android.core.data.explore.submittedPlanText
import com.dasisiheung.android.core.data.remote.ApiException
import com.dasisiheung.android.core.data.LoadState
import com.dasisiheung.android.core.data.loadInto
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import javax.inject.Inject

// ── APP-01~03 이용 신청 ─────────────────────────────────────

/** 신청서 보내기 단계(APP 신청서 보내는 중 · APP 신청 실패). */
enum class SubmitPhase { Editing, Sending, Failed }

/** 활동 계획서 최대 글자 수. */
/** 서버 기준: 활동 계획은 최대 2000자(openapi3.yaml). */
const val PLAN_MAX = SUBMITTED_PLAN_MAX

/**
 * 신청 3단계가 함께 쓴다. 작성 중 내용은 [ApplicationRepository.draft]에 있어 단계를 오가도 남는다.
 */
@HiltViewModel
class ApplyViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val spaces: SpaceRepository,
    private val applications: ApplicationRepository,
) : ViewModel() {
    private val spaceId: String = savedStateHandle[ExploreRoutes.ARG_ID] ?: ""
    private val _space = MutableStateFlow<Space?>(null)
    val space: StateFlow<Space?> = _space.asStateFlow()
    /** 공간 정보 불러오기 상태. 불러오지 못하면 신청서를 진행·제출할 수 없다. */
    private val _spaceState = MutableStateFlow<LoadState<Space>>(LoadState.Pending)
    val spaceState: StateFlow<LoadState<Space>> = _spaceState.asStateFlow()
    /** 서버가 '없는 공간'이라고 답했는지(다시 시도해도 같다). */
    private val _notFound = MutableStateFlow(false)
    val notFound: StateFlow<Boolean> = _notFound.asStateFlow()
    private val _booked = MutableStateFlow(emptySet<LocalDate>())
    val booked: StateFlow<Set<LocalDate>> = _booked.asStateFlow()
    private val _bookedLoaded = MutableStateFlow(false)
    val bookedLoaded: StateFlow<Boolean> = _bookedLoaded.asStateFlow()
    val draft: StateFlow<ApplicationDraft?> = applications.draft
    private val _phase = MutableStateFlow(SubmitPhase.Editing)
    val phase: StateFlow<SubmitPhase> = _phase.asStateFlow()
    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()
    /** 신청서 오류는 '다음'을 누른 뒤에만 보인다(Figma 구현 메모). */
    private val _showErrors = MutableStateFlow(false)
    val showErrors: StateFlow<Boolean> = _showErrors.asStateFlow()

    init {
        applications.startDraft(spaceId)
        loadSpace()
        loadBooked()
    }

    private var bookedJob: Job? = null
    private var bookedGeneration = 0

    /** 예약일 조회는 한 번에 하나만 둔다. 다시 부르면 이전 요청은 취소하고, 늦게 도착한 이전 결과는 세대 번호로 버린다. */
    private fun loadBooked() {
        bookedJob?.cancel()
        val generation = ++bookedGeneration
        bookedJob = viewModelScope.launch {
            val result = try {
                Result.success(spaces.bookedDates(spaceId))
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Result.failure(t)
            }
            if (generation != bookedGeneration) return@launch
            _booked.value = result.getOrNull().orEmpty()
            _bookedLoaded.value = result.isSuccess
        }
    }

    /** 공간 정보를 불러오지 못한 뒤 '다시 시도'. 불러오는 중이거나 이미 불러왔으면 무시한다. 작성 중인 초안은 건드리지 않는다. */
    fun retryLoadSpace() {
        if (_spaceState.value == LoadState.Failed && !_notFound.value) {
            loadSpace()
            if (!_bookedLoaded.value) loadBooked()
        }
    }

    private fun loadSpace() {
        _notFound.value = false
        viewModelScope.loadInto(_spaceState) {
            val loaded = spaces.space(spaceId) ?: run { _notFound.value = true; throw NoSuchElementException("space $spaceId") }
            // 리포지토리는 멈춘·비공개 공간의 찜 요약을 돌려줄 수 있다. 신청은 받을 수 없으니 불러온 것으로 보지 않는다.
            if (loaded.paused) { _notFound.value = true; throw NoSuchElementException("space $spaceId is not open") }
            applySpaceToDraft(loaded)
            _space.value = loaded
            loaded
        }
    }

    /** 공간의 수용 인원·허용 활동 유형에 맞게 초안을 보정한다(처음 불러올 때와 다시 시도 뒤 모두). */
    private fun applySpaceToDraft(loaded: Space) {
        val maxCap = loaded.capacity.takeIf { it > 0 }?.coerceAtMost(200) ?: 200
        applications.updateDraft { cur ->
            val validActivity = cur.activityType?.takeIf { loaded.activities.isEmpty() || it in loaded.activities }
                ?: loaded.activities.firstOrNull()
            cur.copy(
                people = cur.people.coerceIn(1, maxCap),
                activityType = validActivity,
            )
        }
    }

    fun update(transform: (ApplicationDraft) -> ApplicationDraft) = applications.updateDraft(transform)

    /** APP-02 '다음': 필수 항목이 비면 오류를 켜고 false. 공간 정보를 못 불러왔으면 항상 false. */
    fun validateForm(): Boolean {
        if (_spaceState.value !is LoadState.Loaded) return false
        val ok = draft.value?.let { d ->
            val unitPrice = _space.value?.pricePerUnit?.takeIf { it > 0 }
            val negotiable = _space.value?.let { it.negotiable && unitPrice != null } ?: true
            val maxTotal = maxTotalPrice(unitPrice, d.days)
            formErrors(d, negotiable, maxTotal).isEmpty()
        } == true
        _showErrors.value = !ok
        return ok
    }

    fun saveDraft(onResult: (Boolean) -> Unit) = viewModelScope.launch {
        try {
            applications.saveDraft()
            onResult(true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            onResult(false)
        }
    }

    /** APP-03 '신청하기'. 성공하면 [onDone](신청 id), 실패하면 APP 신청 실패 화면(입력은 남는다). */
    fun submit(onDone: (String) -> Unit): Job? {
        if (_spaceState.value !is LoadState.Loaded || _phase.value == SubmitPhase.Sending) return null
        _errorMessage.value = null
        _phase.value = SubmitPhase.Sending
        return viewModelScope.launch {
            try {
                val app = applications.submit()
                _phase.value = SubmitPhase.Editing
                onDone(app.id)
            } catch (e: CancellationException) {
                _phase.value = SubmitPhase.Editing
                throw e
            } catch (t: Throwable) {
                _errorMessage.value = applySubmitErrorMessage(t)
                _phase.value = SubmitPhase.Failed
            }
        }.also { job ->
            job.invokeOnCompletion { cause ->
                if (cause is CancellationException && _phase.value == SubmitPhase.Sending) {
                    _phase.value = SubmitPhase.Editing
                }
            }
        }
    }

    fun backToEditing() {
        _errorMessage.value = null
        _phase.value = SubmitPhase.Editing
    }
}

internal fun isDateRangeValid(
    start: LocalDate?,
    end: LocalDate?,
    booked: Set<LocalDate>,
    today: LocalDate = LocalDate.now(),
): Boolean {
    if (start == null || end == null) return false
    if (end.isBefore(start) || start.isBefore(today)) return false
    if (ChronoUnit.DAYS.between(start, end) + 1 > MAX_RENTAL_DAYS) return false
    return !rangeContainsBooked(start, end, booked)
}

/** 1일 등록가와 대여 일수의 합계를 [Long]으로 계산한다(고액·장기 조합 Int 오버플로 방지). */
internal fun maxTotalPrice(unitPrice: Int?, days: Int): Long? =
    unitPrice?.takeIf { it > 0 }?.let { it.toLong() * days.coerceAtLeast(1) }

/** 신청서 필수 항목 오류. 키는 항목 이름. */
internal fun formErrors(
    d: ApplicationDraft,
    negotiable: Boolean = true,
    maxTotalPrice: Long? = null,
): Map<String, String> = buildMap {
    if (!d.noticeChecked) put("notice", "안내를 확인해 주세요")
    if (d.purpose.isBlank()) put("purpose", "활동 분류와 목적을 적어 주세요")
    if (d.plan.isBlank()) {
        put("plan", "활동 계획서를 적어 주세요")
    } else {
        val planLength = submittedPlanText(d, negotiable).length
        if (planLength > PLAN_MAX) {
            val lengthWithoutEquipment = submittedPlanText(d.copy(equipment = ""), negotiable).length
            val includesVisitors = lengthWithoutEquipment > d.plan.length
            val includesEquipment = planLength > lengthWithoutEquipment
            val message = when {
                includesVisitors && includesEquipment -> "활동 계획서와 예상 방문 인원, 추가 비품을 합쳐 2,000자까지 쓸 수 있어요"
                includesVisitors -> "활동 계획서와 예상 방문 인원을 합쳐 2,000자까지 쓸 수 있어요"
                includesEquipment -> "활동 계획서와 추가 비품을 합쳐 2,000자까지 쓸 수 있어요"
                else -> "활동 계획서는 2,000자까지 쓸 수 있어요"
            }
            put("plan", message)
        }
    }
    // 가격 협의를 받지 않거나 등록가가 0원인 공간은 정가(또는 가격 문의)로만 신청하므로 희망 대관료를 받지 않는다.
    if (negotiable) {
        val parsed = d.price.trim().replace(",", "").toIntOrNull()
        when {
            d.price.isBlank() -> put("price", "희망 대관료를 적어 주세요")
            parsed == null || parsed <= 0 -> put("price", "1원 이상의 금액을 적어 주세요")
            maxTotalPrice != null && parsed.toLong() > maxTotalPrice -> put("price", "등록가(${formatWon(maxTotalPrice)}) 이하로 적어 주세요")
        }
    }
}

private fun applySubmitErrorMessage(t: Throwable): String {
    if (t is ApiException) {
        val fieldReason = t.fieldErrors.firstOrNull { !it.reason.isNullOrBlank() }?.reason
        if (!fieldReason.isNullOrBlank()) return fieldReason
        return when (t.code) {
            "ACTIVITY_NOT_ALLOWED" -> "이 공간에서 허용하지 않는 활동 유형이에요. 활동 목적을 다시 확인해 주세요."
            "PRICE_NEGOTIATION_NOT_ALLOWED" -> "가격 협의를 받지 않는 공간이에요. 정가로 다시 신청해 주세요."
            "INVALID_OFFER_PRICE" -> t.message.takeIf { it.isNotBlank() } ?: "희망 대관료는 등록가 이하의 금액이어야 해요."
            "HEADCOUNT_EXCEEDS_CAPACITY" -> "동시 이용 인원이 공간 최대 수용 인원을 넘었어요."
            "PERIOD_NOT_AVAILABLE" -> "고른 기간에 예약할 수 없는 날짜가 포함돼 있어요."
            "SPACE_NOT_AVAILABLE", "SPACE_PAUSED" -> "현재 신청을 받을 수 없는 공간이에요."
            else -> t.message.takeIf { it.isNotBlank() } ?: "신청서를 보내지 못했어요.\n입력한 내용은 그대로 남아 있어요."
        }
    }
    return "연결이 끊어졌어요.\n입력한 내용은 그대로 남아 있어요."
}

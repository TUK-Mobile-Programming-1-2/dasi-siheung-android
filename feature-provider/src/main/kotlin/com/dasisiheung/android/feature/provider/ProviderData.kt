package com.dasisiheung.android.feature.provider

import java.time.LocalDate
import kotlinx.coroutines.delay

// LOCAL FAKE. Status names and decision rules follow the merged backend provider API (backend main e2d387c6,
// read-only reference); this module has no network layer, so nothing here is a live server call.

/** Server SpaceStatus, one-to-one; an unknown code maps to null instead of being folded into a known state. */
enum class SpaceStatus(val serverCode: String, val label: String) {
    PendingReview("PENDING_REVIEW", "검수 중"),
    RevisionRequested("REVISION_REQUESTED", "보완 요청"),
    OnHold("ON_HOLD", "검수 보류"),
    Published("PUBLISHED", "공개 중"),
    Paused("PAUSED", "공개 중단"),
    Hidden("HIDDEN", "비공개"),
    ;

    /** Still with the admin review, which is what HST-00 counts as "검수 중". */
    val inReview get() = this == PendingReview || this == RevisionRequested || this == OnHold

    companion object {
        fun fromServer(code: String): SpaceStatus? = entries.firstOrNull { it.serverCode == code }
    }
}

data class Space(
    val id: String,
    val name: String,
    val summary: String,
    val status: SpaceStatus,
    val fixReason: String? = null,
)

/**
 * Server ApplicationStatus, one-to-one. CLOSED is the server closing an overlapping pending request when another one
 * is approved; it is not the applicant's CANCELLED.
 */
enum class RequestStatus(val serverCode: String, val tabLabel: String) {
    Pending("PENDING", "검토 전"),
    Approved("APPROVED", "예약 확정"),
    Rejected("REJECTED", "거절"),
    Cancelled("CANCELLED", "신청 취소"),
    Closed("CLOSED", "자동 마감"),
    ;

    companion object {
        fun fromServer(code: String): RequestStatus? = entries.firstOrNull { it.serverCode == code }

        /** HST-03 filter tabs (provisional layout). Rejected/cancelled requests stay in the data but have no tab yet. */
        val tabs = listOf(Pending, Approved, Closed)
    }
}

data class SpaceRequest(
    val id: String,
    val spaceId: String,
    val applicant: String,
    val activity: String,
    val start: LocalDate,
    val end: LocalDate,
    /** Amount for the whole period, as the server reports it; not a daily rate. */
    val agreedPrice: Int,
    val plan: String,
    val status: RequestStatus = RequestStatus.Pending,
    /** Server statusReason, e.g. the provider's rejection reason. */
    val statusReason: String? = null,
)

enum class Overlap(val label: String) { Partial("부분 겹침"), Full("전체 겹침") }

private fun SpaceRequest.overlaps(o: SpaceRequest) =
    o.id != id && o.spaceId == spaceId && !o.start.isAfter(end) && !o.end.isBefore(start)

/** Pending requests on the same space whose dates intersect [target]; the server closes these on approval. */
fun conflictsOf(target: SpaceRequest, all: List<SpaceRequest>): List<Pair<SpaceRequest, Overlap>> =
    all.filter { it.status == RequestStatus.Pending && target.overlaps(it) }
        .map { it to if (!it.start.isAfter(target.start) && !it.end.isBefore(target.end)) Overlap.Full else Overlap.Partial }

/** A confirmed booking already holding any of [target]'s dates blocks approval. */
fun confirmedOverlap(target: SpaceRequest, all: List<SpaceRequest>): SpaceRequest? =
    all.firstOrNull { it.status == RequestStatus.Approved && target.overlaps(it) }

class ApprovalBlockedException(message: String) : IllegalStateException(message)

/** Approves [id] and closes only the overlapping pending rows, all-or-nothing (mirrors the backend rule). */
fun approve(id: String, all: List<SpaceRequest>): List<SpaceRequest> {
    val target = all.firstOrNull { it.id == id } ?: throw ApprovalBlockedException("신청을 찾을 수 없어요")
    if (target.status != RequestStatus.Pending) throw ApprovalBlockedException("이미 처리된 신청이에요")
    confirmedOverlap(target, all)?.let { throw ApprovalBlockedException("${it.applicant} 님의 확정 예약과 날짜가 겹쳐 승인할 수 없어요") }
    val closed = conflictsOf(target, all).map { it.first.id }.toSet()
    return all.map {
        when (it.id) {
            id -> it.copy(status = RequestStatus.Approved)
            in closed -> it.copy(status = RequestStatus.Closed)
            else -> it
        }
    }
}

/** Server limit for a rejection reason. */
const val MAX_REJECT_REASON = 500

/** A rejection needs a reason: not blank and at most [MAX_REJECT_REASON] characters, judged on the trimmed text that is sent. */
fun rejectReasonError(reason: String): String? = reason.trim().let {
    when {
        it.isEmpty() -> "거절 사유를 입력해 주세요"
        it.length > MAX_REJECT_REASON -> "거절 사유는 ${MAX_REJECT_REASON}자까지 쓸 수 있어요"
        else -> null
    }
}

/** REG-02 four equipment categories (Figma 760:3790…). */
enum class Equip(val label: String) { Included("포함"), Extra("추가 비용"), Bring("직접 준비"), Unknown("정보 없음") }

/** Backend SpaceRequest bounds (pinned source 57ebad8a, dto/space/SpaceRequest.java). */
const val MAX_SPACE_TITLE = 60
const val MAX_DAILY_PRICE = 10_000_000
/** areaSqm: @DecimalMin("1.00") @Digits(integer = 6, fraction = 2). */
private val AREA_SQM = Regex("""\d{1,6}(\.\d{1,2})?""")

/**
 * Saved-state metadata only. Content remains with its document provider; nothing is uploaded.
 *
 * Not yet mappable to the backend SpaceRequest: it requires description, latitude/longitude and at least one
 * activityType, which this form does not collect; buildingUse is required there but optional here; [period] is free
 * text, not the availableDates set. [capacity], [equipment] and [negotiable] have no SpaceRequest field and must not
 * be sent; region is judged by the server from the coordinates.
 */
data class SpaceDraft(
    val name: String = "",
    val address: String = "",
    val area: String = "",
    val capacity: String = "",
    val equipment: Map<Equip, String> = emptyMap(),
    val pricePerDay: String = "",
    val period: String = "",
    val negotiable: Boolean = true,
    val proof: LocalAttachment? = null,
    val photos: List<LocalAttachment> = emptyList(),
    val facilityCodes: Set<String> = emptySet(),
    val buildingUseCode: String? = null,
) : java.io.Serializable {
    internal fun forRestore() = copy(
        proof = proof?.copy(access = AttachmentAccess.NeedsCheck),
        photos = photos.map { it.copy(access = AttachmentAccess.NeedsCheck) },
    )
}

/** Per-step validation error, or null when the step can advance. Steps: 0 기본 정보 · 1 비품 · 2 일정·요금 · 3 증빙 · 4 제출. */
fun SpaceDraft.stepError(step: Int): String? = when (step) {
    0 -> when {
        name.isBlank() -> "공간명을 입력해 주세요"
        name.length > MAX_SPACE_TITLE -> "공간명은 ${MAX_SPACE_TITLE}자까지 쓸 수 있어요"
        address.isBlank() -> "도로명 주소를 입력해 주세요"
        area.isBlank() -> "전용 면적을 숫자로 입력해 주세요"
        !AREA_SQM.matches(area) || area.toBigDecimal() < java.math.BigDecimal.ONE -> "전용 면적은 1~999,999.99㎡, 소수 둘째 자리까지 입력할 수 있어요"
        capacity.toIntOrNull()?.takeIf { it > 0 } == null -> "최대 수용 인원을 숫자로 입력해 주세요"
        else -> null
    }
    1 -> if (equipment.values.all { it.isBlank() }) "비품을 한 항목 이상 입력해 주세요" else null
    2 -> when {
        pricePerDay.toIntOrNull()?.takeIf { it >= 0 } == null -> "기본 요금을 숫자로 입력해 주세요"
        pricePerDay.toInt() > MAX_DAILY_PRICE -> "기본 요금은 1일 10,000,000원까지 입력할 수 있어요"
        period.isBlank() -> "이용 가능 기간을 입력해 주세요"
        else -> null
    }
    3 -> when {
        proof == null -> "제공 권한 증빙을 선택해 주세요"
        proof.access != AttachmentAccess.LocalSelected -> "증빙 파일을 다시 확인하거나 선택해 주세요"
        photos.any { it.access != AttachmentAccess.LocalSelected } -> "현장 사진을 다시 확인하거나 삭제해 주세요"
        else -> null
    }
    else -> null
}

interface ProviderRepository {
    suspend fun spaces(): List<Space>
    suspend fun requests(): List<SpaceRequest>
    /**
     * Returns only the approved request, like the server; the overlapping requests it closed show up on the next
     * [requests]. Throws [ApprovalBlockedException] when approval is not allowed.
     */
    suspend fun approve(id: String): SpaceRequest
    /**
     * Returns the rejected request, which stays in the list as REJECTED with the trimmed [reason].
     * Throws [ApprovalBlockedException] when the request is no longer pending.
     */
    suspend fun reject(id: String, reason: String): SpaceRequest
    /**
     * Local simulation only: the backend has register and photo/proof upload endpoints, but the Android remote
     * submit/upload is not implemented. Returns the updated space list.
     */
    suspend fun submit(draft: SpaceDraft): List<Space>
}

class FakeProviderRepository(private val latencyMs: Long = 400) : ProviderRepository {
    private val d = LocalDate.of(2026, 11, 1)
    private var spaces = listOf(
        Space("s1", "배곧 아브뉴프랑 팝업A", "80㎡ · 30,000원 / 일", SpaceStatus.Published),
        Space("s2", "정왕동 상가 2층 전시공간", "검수 심사 중 · 증빙 재첨부 필요", SpaceStatus.RevisionRequested,
            "임대차계약서를 알아볼 수 없어요. 다시 첨부해 주세요."),
    )
    var requests = listOf(
        SpaceRequest("r1", "s1", "홍길동", "팝업 판매 · 공예품", d, d.plusDays(2), 85_000,
            "시흥 로컬 청년 창작자들과 함께 자체 제작 수공예품을 전시 및 판매합니다."),
        SpaceRequest("r2", "s1", "김OO", "전시", d.plusDays(1), d.plusDays(2), 60_000, "소규모 사진 전시"),
        SpaceRequest("r3", "s1", "박OO", "워크숍", d, d.plusDays(2), 90_000, "가죽 공예 원데이 클래스"),
    )
    var failNext = false

    private suspend fun step() { delay(latencyMs); if (failNext) { failNext = false; error("fake failure") } }

    override suspend fun spaces(): List<Space> { step(); return spaces }
    override suspend fun requests(): List<SpaceRequest> = requests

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
        val rejected = target.copy(status = RequestStatus.Rejected, statusReason = reason.trim())
        requests = requests.map { if (it.id == id) rejected else it }
        return rejected
    }

    override suspend fun submit(draft: SpaceDraft): List<Space> {
        step()
        spaces = spaces + Space("s${spaces.size + 1}", draft.name, "${draft.area}㎡ · ${draft.pricePerDay}원 / 일", SpaceStatus.PendingReview)
        return spaces
    }
}

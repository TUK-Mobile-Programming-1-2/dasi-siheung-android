package com.dasisiheung.android.feature.provider

import java.time.LocalDate
import kotlinx.coroutines.delay

// FAKE DATA ONLY: no provider/space/application API contract is confirmed yet
// Auth/member/options source contracts do not define space registration or uploads.

enum class SpaceStatus(val label: String) { Public("공개 중"), Reviewing("검수 중"), NeedsFix("보완 요청") }

data class Space(
    val id: String,
    val name: String,
    val summary: String,
    val status: SpaceStatus,
    val fixReason: String? = null,
)

enum class RequestStatus(val tabLabel: String) { Pending("검토 전"), Confirmed("예약 확정"), AutoCancelled("자동 취소") }

data class SpaceRequest(
    val id: String,
    val spaceId: String,
    val applicant: String,
    val activity: String,
    val start: LocalDate,
    val end: LocalDate,
    val agreedPrice: Int,
    val plan: String,
    val status: RequestStatus = RequestStatus.Pending,
)

enum class Overlap(val label: String) { Partial("부분 겹침"), Full("전체 겹침") }

private fun SpaceRequest.overlaps(o: SpaceRequest) =
    o.id != id && o.spaceId == spaceId && !o.start.isAfter(end) && !o.end.isBefore(start)

/** Pending requests on the same space whose dates intersect [target]; these get auto-cancelled on approval. */
fun conflictsOf(target: SpaceRequest, all: List<SpaceRequest>): List<Pair<SpaceRequest, Overlap>> =
    all.filter { it.status == RequestStatus.Pending && target.overlaps(it) }
        .map { it to if (!it.start.isAfter(target.start) && !it.end.isBefore(target.end)) Overlap.Full else Overlap.Partial }

/** A confirmed booking already holding any of [target]'s dates blocks approval. */
fun confirmedOverlap(target: SpaceRequest, all: List<SpaceRequest>): SpaceRequest? =
    all.firstOrNull { it.status == RequestStatus.Confirmed && target.overlaps(it) }

class ApprovalBlockedException(message: String) : IllegalStateException(message)

/** Confirms [id] and auto-cancels only overlapping pending rows, all-or-nothing (mirrors the backend rule). */
fun approve(id: String, all: List<SpaceRequest>): List<SpaceRequest> {
    val target = all.firstOrNull { it.id == id } ?: throw ApprovalBlockedException("신청을 찾을 수 없어요")
    if (target.status != RequestStatus.Pending) throw ApprovalBlockedException("이미 처리된 신청이에요")
    confirmedOverlap(target, all)?.let { throw ApprovalBlockedException("${it.applicant} 님의 확정 예약과 날짜가 겹쳐 승인할 수 없어요") }
    val cancelled = conflictsOf(target, all).map { it.first.id }.toSet()
    return all.map {
        when (it.id) {
            id -> it.copy(status = RequestStatus.Confirmed)
            in cancelled -> it.copy(status = RequestStatus.AutoCancelled)
            else -> it
        }
    }
}

/** REG-02 four equipment categories (Figma 760:3790…). */
enum class Equip(val label: String) { Included("포함"), Extra("추가 비용"), Bring("직접 준비"), Unknown("정보 없음") }

/** Saved-state metadata only. Content remains with its document provider; nothing is uploaded. */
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
        name.length > 50 -> "공간명은 50자까지 쓸 수 있어요"
        address.isBlank() -> "도로명 주소를 입력해 주세요"
        area.toIntOrNull()?.takeIf { it > 0 } == null -> "전용 면적을 숫자로 입력해 주세요"
        capacity.toIntOrNull()?.takeIf { it > 0 } == null -> "최대 수용 인원을 숫자로 입력해 주세요"
        else -> null
    }
    1 -> if (equipment.values.all { it.isBlank() }) "비품을 한 항목 이상 입력해 주세요" else null
    2 -> when {
        pricePerDay.toIntOrNull()?.takeIf { it > 0 } == null -> "기본 요금을 숫자로 입력해 주세요"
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
    /** Returns the updated request list. Throws [ApprovalBlockedException] when approval is not allowed. */
    suspend fun approve(id: String): List<SpaceRequest>
    /** Returns the updated request list. Throws [ApprovalBlockedException] when the request is no longer pending. */
    suspend fun reject(id: String): List<SpaceRequest>
    /** Local simulation only: no upload or submit contract exists. Returns the updated space list. */
    suspend fun submit(draft: SpaceDraft): List<Space>
}

class FakeProviderRepository(private val latencyMs: Long = 400) : ProviderRepository {
    private val d = LocalDate.of(2026, 11, 1)
    private var spaces = listOf(
        Space("s1", "배곧 아브뉴프랑 팝업A", "80㎡ · 30,000원 / 일", SpaceStatus.Public),
        Space("s2", "정왕동 상가 2층 전시공간", "검수 심사 중 · 증빙 재첨부 필요", SpaceStatus.NeedsFix,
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
    override suspend fun approve(id: String): List<SpaceRequest> { step(); requests = approve(id, requests); return requests }

    override suspend fun reject(id: String): List<SpaceRequest> {
        step()
        if (requests.none { it.id == id && it.status == RequestStatus.Pending }) throw ApprovalBlockedException("이미 처리된 신청이에요")
        requests = requests.filterNot { it.id == id }
        return requests
    }

    override suspend fun submit(draft: SpaceDraft): List<Space> {
        step()
        spaces = spaces + Space("s${spaces.size + 1}", draft.name, "${draft.area}㎡ · ${draft.pricePerDay}원 / 일", SpaceStatus.Reviewing)
        return spaces
    }
}

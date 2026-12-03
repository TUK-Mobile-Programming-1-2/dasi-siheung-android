package com.dasisiheung.android.feature.provider

import java.io.InputStream
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

// Screen models and rules. Status names and decision rules follow the backend provider API; the live implementation
// is RemoteProviderRepository, and the local fixtures live in the debug source set.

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
    /** Null: a code this build does not know. The card says so instead of folding it into a known state. */
    val status: SpaceStatus?,
    val fixReason: String? = null,
    val thumbnailUrl: String? = null,
) {
    // Names and reasons are user text; keep them out of logs and crash reports.
    override fun toString() = "Space(id=$id, status=$status)"
}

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

        /** HST-03 filter tabs include every known server status. */
        val tabs = listOf(Pending, Approved, Rejected, Cancelled, Closed)
    }
}

/** Whose answer a price offer waits for. Unknown: a code this build does not know, so nothing is offered and approval stays closed. */
enum class Negotiation { Settled, WaitingForProvider, WaitingForApplicant, OfferRejected, Unknown }

/** One offer entry from the server's application detail; personal text stays out of toString(). */
data class OfferEntry(
    val id: String,
    val proposerSide: String?,
    val proposerName: String?,
    val amount: Int?,
    val message: String?,
    val createdAt: String? = null,
    val acceptedAt: String? = null,
    val rejectedAt: String? = null,
    val rejectionMessage: String? = null,
) {
    override fun toString() = "OfferEntry(id=$id, side=$proposerSide)"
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
    /** Null in a list row: the server sends the plan only with one request ([ProviderRepository.request]). */
    val plan: String?,
    val status: RequestStatus = RequestStatus.Pending,
    /** Server statusReason, e.g. the provider's rejection reason. */
    val statusReason: String? = null,
    /** Anything but [Negotiation.Settled]: [agreedPrice] is not final and the server refuses approval. */
    val negotiation: Negotiation = Negotiation.Settled,
    /** Server conversation link only; null means the host cannot open a conversation for this request. */
    val conversationId: String? = null,
    /** Detail only: the amount waiting for an answer and the ceiling for an offer. A list row has neither. */
    val pendingOfferAmount: Int? = null,
    val listTotalPrice: Int? = null,
    val headcount: Int? = null,
    val activityType: String? = null,
    val listDailyPrice: Int? = null,
    val createdAt: String? = null,
    val decidedAt: String? = null,
    val respondingSide: String? = null,
    val offerableSides: Set<String> = emptySet(),
    val offers: List<OfferEntry> = emptyList(),
) {
    val negotiating get() = negotiation == Negotiation.WaitingForProvider || negotiation == Negotiation.WaitingForApplicant || negotiation == Negotiation.Unknown
    val approvable get() = negotiation == Negotiation.Settled || negotiation == Negotiation.OfferRejected

    // Applicant, plan and reasons are personal text; keep them out of logs and crash reports.
    override fun toString() = "SpaceRequest(id=$id, spaceId=$spaceId, status=$status)"
}

internal fun providerToday(): LocalDate = LocalDate.now(ZoneId.of("Asia/Seoul"))

internal fun SpaceRequest.displayStatus(today: LocalDate = providerToday()): RequestStatus =
    if (status == RequestStatus.Pending && start < today) RequestStatus.Closed else status

internal fun SpaceRequest.isBookedOn(day: LocalDate): Boolean =
    status == RequestStatus.Approved && day >= start && day <= end

/** Server limit for an offer's message. */
const val MAX_OFFER_MESSAGE = 300

/** An offer is the whole period's total, from 1 won up to the list total, which the server also enforces. */
fun offerAmountError(text: String, listTotal: Int?): String? {
    val amount = text.toIntOrNull()
    return when {
        // Digits that overflow Int are a number too large, not "not a number".
        amount == null && listTotal != null && text.isNotEmpty() && text.all(Char::isDigit) -> "제안 금액은 정가 합계 이하로 입력해 주세요"
        amount == null || amount < 1 -> "제안 금액을 1원 이상 숫자로 입력해 주세요"
        listTotal != null && amount > listTotal -> "제안 금액은 정가 합계 이하로 입력해 주세요"
        else -> null
    }
}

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

/** The server answered 401/403. [message] is shown as is. */
class ProviderAccessException(message: String) : IllegalStateException(message)

class ProviderFeatureUnavailableException(message: String) : IllegalStateException(message)

/** The server refused a space change, so nothing changed. [message] is shown as is. */
class SpaceRefusedException(message: String) : IllegalStateException(message)

/** A mutation got no usable answer and may have been applied: re-read, never send it again. [message] is shown as is. */
class DecisionOutcomeUnknownException(message: String) : IllegalStateException(message)

/** Approves [id] and closes only the overlapping pending rows, all-or-nothing (mirrors the backend rule). */
fun approve(id: String, all: List<SpaceRequest>): List<SpaceRequest> {
    val target = all.firstOrNull { it.id == id } ?: throw ApprovalBlockedException("신청을 찾을 수 없어요")
    if (target.status != RequestStatus.Pending) throw ApprovalBlockedException("이미 처리된 신청이에요")
    if (!target.approvable) throw ApprovalBlockedException("가격 협의가 끝나야 승인할 수 있어요")
    confirmedOverlap(target, all)?.let { throw ApprovalBlockedException("${it.applicant} 님의 확정 예약과 날짜가 겹쳐 승인할 수 없어요") }
    val closed = conflictsOf(target, all).map { it.first.id }.toSet()
    return all.map {
        when (it.id) {
            id -> it.copy(status = RequestStatus.Approved)
            in closed -> it.copy(status = RequestStatus.Closed, negotiation = Negotiation.Settled, pendingOfferAmount = null)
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

/**
 * One lent item (backend #48 EquipmentItem). Replaces Figma REG-02's four provision categories, which had no quantity.
 * [quantity] stays the typed digits until [stepError] has accepted it. [id] is local only, never sent: it keys the row
 * on screen so deleting one does not move focus or text into its neighbour. It is left out of equality: two drafts with
 * the same rows are the same draft, so an edit that changes nothing sends nothing.
 */
data class EquipmentRow(val name: String = "", val quantity: String = "", val id: String = java.util.UUID.randomUUID().toString()) : java.io.Serializable {
    override fun equals(other: Any?) = other is EquipmentRow && other.name == name && other.quantity == quantity
    override fun hashCode() = 31 * name.hashCode() + quantity.hashCode()
    override fun toString() = "EquipmentRow(quantity=$quantity)"
}

/** Bounds of schema SpaceRequest in the frozen /v3/api-docs (sha256 6cfbae5a…). */
const val MAX_SPACE_TITLE = 60
const val MAX_SPACE_DESCRIPTION = 2000
const val MAX_SPACE_RULES = 2000
const val MAX_SPACE_ADDRESS = 200
const val MAX_BUILDING_NAME = 60
const val MAX_UNIT_NUMBER = 30
const val BUILDING_USE_ETC = "ETC"
const val MAX_BUILDING_USE_ETC = 50
private const val BUILDING_USE_ETC_PREFIX = "[건축물 용도(기타): "
private const val BUILDING_USE_ETC_SUFFIX = "]"
const val MAX_DAILY_PRICE = 10_000_000
const val MAX_AVAILABLE_DATES = 366
/** Backend #48 SpaceRequest/EquipmentItem bounds. */
const val MAX_CAPACITY = 500
const val MAX_EQUIPMENT = 20
const val MAX_EQUIPMENT_NAME = 40
const val MAX_EQUIPMENT_QUANTITY = 999
/** areaSqm: @DecimalMin("1.00") @Digits(integer = 6, fraction = 2) in the backend source; the spec states only the minimum. */
private val AREA_SQM = Regex("""\d{1,6}(\.\d{1,2})?""")
private val COORDINATE = Regex("""-?\d{1,3}(\.\d{1,20})?""")

/**
 * A coordinate typed by the provider, or null. Only plain "." decimals pass, so a comma from a locale, an exponent, NaN or
 * Infinity is refused rather than misread or rounded into something else. Zero is a real coordinate.
 */
internal fun coordinateOf(text: String, limit: Double): Double? =
    text.takeIf { COORDINATE.matches(it) }?.toDouble()?.takeIf { it in -limit..limit }

/** Text that reads back as the same value in [coordinateOf]; Double.toString would give an exponent for small values. */
internal fun coordinateText(value: Double): String = java.math.BigDecimal(value.toString()).stripTrailingZeros().toPlainString()

const val MAX_LATITUDE = 90.0
const val MAX_LONGITUDE = 180.0

/**
 * Normalizes custom "기타" building use text to a single trimmed line when [buildingUseCode] is [BUILDING_USE_ETC],
 * or `null` otherwise (so non-ETC writes omit `buildingUseEtc`).
 */
internal fun normalizedBuildingUseEtc(
    buildingUseCode: String?,
    buildingUseEtc: String?,
): String? {
    if (buildingUseCode != BUILDING_USE_ETC) return null
    return buildingUseEtc?.replace('\r', ' ')?.replace('\n', ' ')?.trim()?.takeIf { it.isNotEmpty() }
}

/**
 * Normalizes and prepends custom "기타" building use text to [description] when [buildingUseCode] is [BUILDING_USE_ETC]
 * as a backward-compatible fallback alongside the dedicated `buildingUseEtc` request field (backend #69).
 */
internal fun formatDescriptionWithBuildingUseEtc(
    description: String,
    buildingUseCode: String?,
    buildingUseEtc: String,
): String {
    val trimmedDesc = description.trim()
    val custom = normalizedBuildingUseEtc(buildingUseCode, buildingUseEtc) ?: return trimmedDesc
    return "$BUILDING_USE_ETC_PREFIX$custom$BUILDING_USE_ETC_SUFFIX\n$trimmedDesc"
}

/**
 * Inverse of [formatDescriptionWithBuildingUseEtc]: extracts `(buildingUseEtc, cleanDescription)`
 * when reading a space with `buildingUse == ETC`, or `"" to rawDescription` otherwise.
 */
internal fun extractBuildingUseEtc(
    buildingUseCode: String?,
    rawDescription: String,
): Pair<String, String> {
    if (buildingUseCode != BUILDING_USE_ETC || !rawDescription.startsWith(BUILDING_USE_ETC_PREFIX)) {
        return "" to rawDescription
    }
    val lineEnd = rawDescription.indexOf('\n').let { if (it < 0) rawDescription.length else it }
    if (lineEnd <= BUILDING_USE_ETC_PREFIX.length || rawDescription[lineEnd - 1] != ']') {
        return "" to rawDescription
    }
    val custom = rawDescription.substring(BUILDING_USE_ETC_PREFIX.length, lineEnd - 1).trim()
    if (custom.isEmpty() || custom.length > MAX_BUILDING_USE_ETC) return "" to rawDescription
    val bodyStart = if (lineEnd < rawDescription.length && rawDescription[lineEnd] == '\n') lineEnd + 1 else lineEnd
    return custom to rawDescription.substring(bodyStart)
}

/** Server ProofType, one-to-one. The spec's options have a proofTypes group, but this branch's shared Options DTO does not decode it yet. */
enum class ProofType(val serverCode: String, val label: String) {
    RegistryCertificate("REGISTRY_CERTIFICATE", "등기사항증명서"),
    LeaseContract("LEASE_CONTRACT", "임대차계약서"),
    SubleaseConsent("SUBLEASE_CONSENT", "전대 동의서"),
    PowerOfAttorney("POWER_OF_ATTORNEY", "위임장"),
    BusinessRegistration("BUSINESS_REGISTRATION", "사업자등록증"),
    Other("OTHER", "기타"),
    ;

    companion object {
        val choices = entries.map { ProviderChoice(it.serverCode, it.label) }
    }
}

/**
 * Saved-state metadata only: no photo or proof link, and file content stays with its document provider.
 * [capacity] blank means no limit; [equipment] keeps the provider's order. Region is judged by the server from the coordinates. [latitude]/[longitude] are resolved from the address via device geocoding or typed as a fallback.
 * [spaceId] is known once the server holds this space: a retry then only sends what is still missing.
 */
data class SpaceDraft(
    val name: String = "",
    val address: String = "",
    val area: String = "",
    val capacity: String = "",
    val equipment: List<EquipmentRow> = emptyList(),
    val pricePerDay: String = "",
    val negotiable: Boolean = true,
    val proof: LocalAttachment? = null,
    val photos: List<LocalAttachment> = emptyList(),
    val facilityCodes: Set<String> = emptySet(),
    val buildingUseCode: String? = null,
    val description: String = "",
    val rules: String = "",
    val buildingName: String = "",
    val unitNumber: String = "",
    val latitude: String = "",
    val longitude: String = "",
    val activityCodes: Set<String> = emptySet(),
    val commercialThemeCode: String? = null,
    val proofTypeCode: String? = null,
    val spaceId: String? = null,
    /** Sorted yyyy-MM-dd; an edit preserves non-contiguous server dates. */
    val availableDates: List<String> = emptyList(),
    /** Persisted before a non-idempotent write; an interrupted result must never be replayed on restore. */
    val outcomeUnknown: Boolean = false,
    /** Custom building use description when [buildingUseCode] is [BUILDING_USE_ETC]. */
    val buildingUseEtc: String = "",
) : java.io.Serializable {
    // Address and name are personal text; print only whether a step's data exists.
    override fun toString() = "SpaceDraft(proof=${proof != null}, photos=${photos.size})"

    internal fun forRestore() = copy(
        proof = proof?.copy(access = AttachmentAccess.NeedsCheck),
        photos = photos.map { it.copy(access = AttachmentAccess.NeedsCheck) },
    )

    /** The fields PUT carries: an edit compares these to know what actually changed. */
    internal fun serverFields() = copy(
        proof = null,
        photos = emptyList(),
        proofTypeCode = null,
        outcomeUnknown = false,
        buildingUseEtc = if (buildingUseCode == BUILDING_USE_ETC) buildingUseEtc else "",
    )
}

/** The server's duplicate rule: names compared stripped and case-insensitively. */
private fun equipmentKey(name: String) = name.trim().lowercase(java.util.Locale.ROOT)

private fun SpaceDraft.equipmentError(): String? {
    if (equipment.size > MAX_EQUIPMENT) return "비품은 ${MAX_EQUIPMENT}줄까지 적을 수 있어요"
    equipment.forEachIndexed { i, row ->
        val name = row.name.trim()
        when {
            name.isEmpty() -> return "${i + 1}번째 비품 이름을 입력하거나 그 줄을 지워 주세요"
            name.length > MAX_EQUIPMENT_NAME -> return "비품 이름은 ${MAX_EQUIPMENT_NAME}자까지 쓸 수 있어요"
            row.quantity.toIntOrNull()?.takeIf { it in 1..MAX_EQUIPMENT_QUANTITY } == null ->
                return "${i + 1}번째 비품 수량을 1~${MAX_EQUIPMENT_QUANTITY} 사이 숫자로 입력해 주세요"
        }
    }
    val keys = equipment.map { equipmentKey(it.name) }
    return keys.firstOrNull { k -> keys.count { it == k } > 1 }?.let { "같은 이름의 비품이 있어요. 수량으로 합쳐 주세요" }
}

/** Validation for Step 0 fields excluding coordinates, allowing auto-geocoding before checking lat/lng. */
internal fun SpaceDraft.nonCoordinateStep0Error(): String? = when {
    name.isBlank() -> "공간명을 입력해 주세요"
    name.length > MAX_SPACE_TITLE -> "공간명은 ${MAX_SPACE_TITLE}자까지 쓸 수 있어요"
    description.isBlank() -> "공간 소개를 입력해 주세요"
    description.length > MAX_SPACE_DESCRIPTION -> "공간 소개는 ${MAX_SPACE_DESCRIPTION}자까지 쓸 수 있어요"
    address.isBlank() -> "도로명 주소를 입력해 주세요"
    address.length > MAX_SPACE_ADDRESS -> "도로명 주소는 ${MAX_SPACE_ADDRESS}자까지 쓸 수 있어요"
    buildingName.length > MAX_BUILDING_NAME -> "건물 이름은 ${MAX_BUILDING_NAME}자까지 쓸 수 있어요"
    unitNumber.length > MAX_UNIT_NUMBER -> "호실은 ${MAX_UNIT_NUMBER}자까지 쓸 수 있어요"
    area.isBlank() -> "전용 면적을 숫자로 입력해 주세요"
    !AREA_SQM.matches(area) || area.toBigDecimal() < java.math.BigDecimal.ONE -> "전용 면적은 1~999,999.99㎡, 소수 둘째 자리까지 입력할 수 있어요"
    capacity.isNotEmpty() && capacity.toIntOrNull()?.takeIf { it in 1..MAX_CAPACITY } == null -> "최대 수용 인원은 1~${MAX_CAPACITY}명으로 입력하거나 비워 두세요"
    buildingUseCode == null -> "건축물 용도를 선택해 주세요"
    buildingUseCode == BUILDING_USE_ETC && buildingUseEtc.isBlank() -> "기타 건축물 용도를 직접 입력해 주세요"
    buildingUseCode == BUILDING_USE_ETC && buildingUseEtc.trim().length > MAX_BUILDING_USE_ETC ->
        "기타 건축물 용도는 ${MAX_BUILDING_USE_ETC}자까지 쓸 수 있어요"
    buildingUseCode == BUILDING_USE_ETC && formatDescriptionWithBuildingUseEtc(description, buildingUseCode, buildingUseEtc).length > MAX_SPACE_DESCRIPTION ->
        "공간 소개와 기타 건축물 용도를 합쳐 ${MAX_SPACE_DESCRIPTION}자까지 쓸 수 있어요"
    else -> null
}

/** Per-step validation error, or null when the step can advance. Steps: 0 기본 정보 · 1 시설·활동·비품 · 2 일정·요금 · 3 증빙 · 4 제출. */
fun SpaceDraft.stepError(step: Int): String? = when (step) {
    0 -> nonCoordinateStep0Error() ?: when {
        coordinateOf(latitude, MAX_LATITUDE) == null -> "위도를 -90~90 사이의 숫자로 입력해 주세요"
        coordinateOf(longitude, MAX_LONGITUDE) == null -> "경도를 -180~180 사이의 숫자로 입력해 주세요"
        else -> null
    }
    1 -> if (activityCodes.isEmpty()) "허용 활동을 한 개 이상 선택해 주세요" else equipmentError()
    2 -> when {
        // Digits that overflow Int (10 digits past 2,147,483,647) are a number too large, not "not a number".
        pricePerDay.isNotEmpty() && pricePerDay.all(Char::isDigit) && pricePerDay.toIntOrNull() == null ->
            "기본 요금은 1일 10,000,000원까지 입력할 수 있어요"
        pricePerDay.toIntOrNull()?.takeIf { it >= 0 } == null -> "기본 요금을 숫자로 입력해 주세요"
        pricePerDay.toInt() > MAX_DAILY_PRICE -> "기본 요금은 1일 10,000,000원까지 입력할 수 있어요"
        availableDates.isEmpty() && spaceId == null -> "이용 가능 기간을 선택해 주세요"
        availableDates.size > MAX_AVAILABLE_DATES -> "이용 가능 날짜는 ${MAX_AVAILABLE_DATES}일까지 고를 수 있어요"
        availableDates.any { runCatching { LocalDate.parse(it).toString() != it }.getOrDefault(true) } -> "이용 가능 날짜를 다시 선택해 주세요"
        rules.length > MAX_SPACE_RULES -> "이용 수칙은 ${MAX_SPACE_RULES}자까지 쓸 수 있어요"
        else -> null
    }
    3 -> when {
        proof == null && spaceId == null -> "제공 권한 증빙을 선택해 주세요"
        proof != null && proof.access != AttachmentAccess.LocalSelected -> "증빙 파일을 다시 확인하거나 선택해 주세요"
        proof != null && ProofType.entries.none { it.serverCode == proofTypeCode } -> "증빙 종류를 선택해 주세요"
        photos.any { it.access != AttachmentAccess.LocalSelected } -> "현장 사진을 다시 확인하거나 삭제해 주세요"
        else -> null
    }
    else -> null
}

/** Available days of the inclusive range, in the server's date format. */
internal fun datesBetween(start: LocalDate, end: LocalDate): List<String> =
    generateSequence(start) { it.plusDays(1) }.takeWhile { !it.isAfter(end) }.take(MAX_AVAILABLE_DATES + 1).map(LocalDate::toString).toList()

/** Choice groups of GET /api/v1/options the provider forms use; submitted as codes, shown as labels. */
data class ProviderOptions(
    val activityTypes: List<ProviderChoice>,
    val facilities: List<ProviderChoice>,
    val buildingUses: List<ProviderChoice>,
    val commercialThemes: List<ProviderChoice>,
)

/** Public space photo; private proof links never enter this model. */
data class ServerPhoto(val id: String, val sortOrder: Int, val url: String? = null) {
    override fun toString() = "ServerPhoto(id=$id, sortOrder=$sortOrder)"
}

/** A proof the server holds. Its signed link is a bearer secret and has no viewer here, so it is never mapped. */
data class ServerProof(val id: String, val typeCode: String?, val name: String?, val sizeBytes: Long) {
    override fun toString() = "ServerProof(id=$id, typeCode=$typeCode)"
}

data class SpaceDetail(
    val status: SpaceStatus?,
    /** [SpaceDraft.spaceId] is set; every field PUT would send comes from the server, so saving loses nothing. */
    val draft: SpaceDraft,
    val photos: List<ServerPhoto>,
    val proofs: List<ServerProof>,
    val reviewComment: String? = null,
) {
    override fun toString() = "SpaceDetail(id=${draft.spaceId}, status=$status)"
}

/** In-memory inbox item, never saved to SavedStateHandle or printed with personal text. */
data class ReceivedReview(
    val id: String,
    val spaceTitle: String,
    val reviewerName: String,
    val rating: Int?,
    val content: String,
    val reply: String?,
    val spaceId: String? = null,
) {
    override fun toString() = "ReceivedReview(id=$id)"
}

/** Pending rows supplied to the grouped home list; terminal requests never receive a pending-row action. */
internal fun List<SpaceRequest>.pendingBySpace(today: LocalDate = providerToday()): Map<String, List<SpaceRequest>> =
    filter { it.displayStatus(today) == RequestStatus.Pending }.groupBy { it.spaceId }

/** The rows of one space (null: all), as the received-requests screen shows them. */
fun List<SpaceRequest>.forSpace(spaceId: String?): List<SpaceRequest> = if (spaceId == null) this else filter { it.spaceId == spaceId }

/** The inbox filter, applied to the reviews already read: one space (null: all) and/or only those waiting for a reply. */
data class ReviewsFilter(val spaceId: String? = null, val unrepliedOnly: Boolean = false,
    /** Opened from one space (card or detail): that space only, even when it has no review or is the only one with any. */
    val pinned: Boolean = false)

/**
 * The spaces the inbox can narrow to, as (id, chip label) in list order; a review with no space id is never one.
 * Spaces sharing a title are numbered "(1)", "(2)" by id, not list order: a reload keeps the numbers while the same
 * spaces share the title. The chip filters by id, so a renumbered label never filters the wrong space.
 */
fun List<ReceivedReview>.reviewSpaces(): List<Pair<String, String>> {
    val spaces = mapNotNull { r -> r.spaceId?.let { it to r.spaceTitle } }.distinctBy { it.first }
    val numbers = spaces.groupBy { it.second }.values.filter { it.size > 1 }.flatMap { same ->
        same.sortedWith(compareBy({ it.first.toLongOrNull() }, { it.first })).mapIndexed { i, (id, _) -> id to i + 1 }
    }.toMap()
    return spaces.map { (id, title) -> id to (numbers[id]?.let { "$title ($it)" } ?: title) }
}

/** A selected space remains explicit even when its latest server result is empty; the screen always offers reset. */
fun List<ReceivedReview>.filteredSpace(filter: ReviewsFilter): String? = filter.spaceId

fun List<ReceivedReview>.filteredBy(filter: ReviewsFilter): List<ReceivedReview> {
    val space = filteredSpace(filter)
    return filter { (space == null || it.spaceId == space) && (!filter.unrepliedOnly || it.reply == null) }
}

/** The server-confirmed reply. */
data class ReviewReply(val reviewId: String, val reply: String?) {
    override fun toString() = "ReviewReply(reviewId=$reviewId)"
}

const val MAX_REVIEW_REPLY = 500

fun reviewReplyError(content: String): String? = content.trim().let {
    when {
        it.isEmpty() -> "답글을 입력해 주세요"
        it.length > MAX_REVIEW_REPLY -> "답글은 ${MAX_REVIEW_REPLY}자까지 쓸 수 있어요"
        else -> null
    }
}

interface ProviderRepository {
    /** False: registration is not connected, so its screens stay closed rather than pretending to submit. */
    val registrationAvailable: Boolean get() = false
    /** True: writes reach the real server, so the screens must not call them a local simulation. */
    val serverBacked: Boolean get() = false
    /** Emits when the identity this repository belongs to is gone; its data must not outlive that. */
    val sessionEnded: Flow<Unit> get() = emptyFlow()
    suspend fun spaces(): List<Space>
    suspend fun requests(): List<SpaceRequest>
    /** Only [spaceId]'s requests. A server-backed repository sends the server's spaceId filter and pages the scoped result. */
    suspend fun requestsOf(spaceId: String): List<SpaceRequest> = requests().filter { it.spaceId == spaceId }
    /** One request with its plan. */
    suspend fun request(id: String): SpaceRequest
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
    /** Agrees on the applicant's waiting offer. The request stays pending: approval is still a separate decision. */
    suspend fun acceptOffer(id: String): SpaceRequest
    /** Rejects the applicant's waiting offer while keeping the application pending so both sides can re-offer or approve. */
    suspend fun rejectOffer(id: String, message: String? = null): SpaceRequest
    /** Answers the applicant's waiting offer (or re-offers after rejection) with another total. */
    suspend fun counterOffer(id: String, amount: Int, message: String?): SpaceRequest
    /** Registers the space without its files and returns the new id; they go up afterwards, as the server requires. */
    suspend fun submit(draft: SpaceDraft): String
    suspend fun options(): ProviderOptions
    suspend fun space(id: String): SpaceDetail
    /** [sendDates] false leaves the server's calendar as it is. */
    suspend fun update(id: String, draft: SpaceDraft, sendDates: Boolean)
    /** Replaces the whole calendar; unlike [update] it can never send the space back to review. */
    suspend fun changeAvailableDates(id: String, dates: List<String>)
    suspend fun pause(id: String)
    suspend fun resume(id: String)
    suspend fun resubmit(id: String)
    suspend fun addPhotos(id: String, files: List<LocalAttachment>, open: (LocalAttachment) -> InputStream): List<ServerPhoto>
    suspend fun deletePhoto(id: String, photoId: String)
    /** [photoIds] must hold every photo of the space; the first becomes the main one. */
    suspend fun reorderPhotos(id: String, photoIds: List<String>): List<ServerPhoto>
    suspend fun proofs(id: String): List<ServerProof>
    suspend fun addProof(id: String, typeCode: String, file: LocalAttachment, open: (LocalAttachment) -> InputStream): ServerProof
    suspend fun deleteProof(id: String, proofId: String)
    /** Until deployed, the inbox reports unavailable rather than an empty successful list. */
    suspend fun reviews(): List<ReceivedReview> = throw ProviderFeatureUnavailableException("받은 후기 API는 아직 연결되지 않았어요")
    /** Only [spaceId]'s reviews; same rule as [requestsOf]. */
    suspend fun reviewsOf(spaceId: String): List<ReceivedReview> = reviews().filter { it.spaceId == spaceId }
    /** Sending again replaces the reply. */
    suspend fun replyToReview(reviewId: String, content: String): ReviewReply
    /** Reviews still waiting for a reply, for the home badge; null when the count is not available. */
    suspend fun unrepliedReviewCount(): Int? = null
    /** The chat for request [id], opened on the server when it has none yet (backend #46); returns its conversation id. */
    suspend fun openConversation(id: String): String = throw ProviderFeatureUnavailableException("채팅 연결은 아직 준비되지 않았어요")
}

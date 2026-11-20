package com.dasisiheung.android.feature.provider

/** Presentation values only: a host maps its own Options repository to these, without leaking DTOs. */
data class ProviderChoice(val code: String, val label: String)

sealed interface ProviderChoiceState {
    data object NotRequested : ProviderChoiceState
    data object Loading : ProviderChoiceState
    data object Empty : ProviderChoiceState
    data class Content(val choices: List<ProviderChoice>) : ProviderChoiceState
    data class Error(val message: String) : ProviderChoiceState
}

/**
 * One independently loaded host group. Errors must contain safe user-facing text, not HTTP bodies.
 * NotRequested means not connected/requested, never a fake successful empty list.
 * Equipment rows are free text the provider lends, never a Facility code or recommendation.
 */
data class ProviderChoicePresentation(
    val state: ProviderChoiceState = ProviderChoiceState.NotRequested,
    val onRetry: (() -> Unit)? = null,
)

/** Empty/ambiguous payloads are not usable loaded choices. Never pick the first duplicate code. */
internal fun ProviderChoiceState.forDisplay(): ProviderChoiceState = when (this) {
    is ProviderChoiceState.Content -> when {
        choices.isEmpty() -> ProviderChoiceState.Empty
        choices.any { it.code.isBlank() || it.label.isBlank() } || choices.map { it.code }.toSet().size != choices.size ->
            ProviderChoiceState.Error("선택 목록 정보를 확인하지 못했어요")
        else -> this
    }
    else -> this
}

internal fun ProviderChoiceState.choice(code: String): ProviderChoice? =
    (forDisplay() as? ProviderChoiceState.Content)?.choices?.singleOrNull { it.code == code }

/**
 * Labels are resolved from the current host state, not persisted in place of stable codes. Users see labels only;
 * a code appears only when a loaded list proves it stale, so it can still be identified and removed.
 */
internal fun describeProviderChoice(code: String?, state: ProviderChoiceState): String = when {
    code == null -> "선택 안 함"
    state.forDisplay() !is ProviderChoiceState.Content -> "선택됨 · 목록을 불러오면 이름이 보여요"
    else -> state.choice(code)?.label ?: "목록에 없는 항목 ($code)"
}

internal fun describeBuildingUse(
    code: String?,
    buildingUseEtc: String,
    state: ProviderChoiceState,
): String {
    val base = describeProviderChoice(code, state)
    val custom = buildingUseEtc.trim()
    return if (code == BUILDING_USE_ETC && custom.isNotEmpty()) {
        if (state.forDisplay() is ProviderChoiceState.Content && state.choice(code) != null) {
            "$base ($custom)"
        } else {
            "기타 ($custom)"
        }
    } else {
        base
    }
}

internal fun SpaceDraft.withBuildingUse(code: String?, state: ProviderChoiceState): SpaceDraft =
    if (code == null || state.choice(code) != null) {
        copy(
            buildingUseCode = code,
            buildingUseEtc = if (code == BUILDING_USE_ETC) buildingUseEtc else "",
        )
    } else this

internal fun SpaceDraft.withFacility(code: String, selected: Boolean, state: ProviderChoiceState): SpaceDraft = when {
    !selected -> copy(facilityCodes = facilityCodes - code) // Clear remains possible after failure/stale restore.
    state.choice(code) != null -> copy(facilityCodes = facilityCodes + code)
    else -> this
}

/** One price-offer line of a request's history, already formatted for display. [fromProvider] is null for a side this build does not know. */
data class OfferRow(
    val fromProvider: Boolean?,
    val who: String,
    val amount: String,
    val message: String,
    val at: String,
    val accepted: Boolean,
    val rejected: Boolean = false,
    val rejectionMessage: String = "",
) {
    // Names, amounts and messages are personal text; keep them out of logs and crash reports.
    override fun toString() = "OfferRow(fromProvider=$fromProvider, accepted=$accepted, rejected=$rejected)"
}

/** Oldest first (ISO timestamps sort as text; the sort is stable, so equal or missing times keep the server order). */
internal fun List<OfferEntry>.historyRows(): List<OfferRow> = sortedBy { it.createdAt.orEmpty() }.map {
    val provider = when (it.proposerSide) { "PROVIDER" -> true; "APPLICANT" -> false; else -> null }
    OfferRow(
        fromProvider = provider,
        who = when (provider) {
            true -> "내 제안"
            false -> it.proposerName?.takeIf(String::isNotBlank)?.take(MAX_OFFER_NAME) ?: "신청자"
            null -> "제안자 확인 필요"
        },
        amount = it.amount?.let { a -> "${java.text.NumberFormat.getInstance(java.util.Locale.KOREA).format(a)}원" } ?: "금액 확인 필요",
        message = it.message.orEmpty(),
        at = it.createdAt?.takeIf { t -> t.length >= 16 }?.let { t -> "${t.substring(5, 10).replace('-', '.')} ${t.substring(11, 16)}" }.orEmpty(),
        accepted = it.acceptedAt != null,
        rejected = it.rejectedAt != null,
        rejectionMessage = it.rejectionMessage.orEmpty(),
    )
}

private const val MAX_OFFER_NAME = 20

/**
 * Available dates as contiguous runs ("11/20~11/25", a lone day "11/30"). The year shows when any date is outside the
 * current year or the dates span more than one year, so "2027/1/5" is never mistaken for this year. Unparseable strings
 * are kept as they are at the end, so nothing the server sent is hidden.
 */
internal fun availableDateRanges(dates: List<String>, today: java.time.LocalDate = java.time.LocalDate.now()): List<String> {
    val parsed = dates.mapNotNull { runCatching { java.time.LocalDate.parse(it) }.getOrNull() }.distinct().sorted()
    val odd = dates.filter { d -> runCatching { java.time.LocalDate.parse(d) }.isFailure }
    val fmt = java.time.format.DateTimeFormatter.ofPattern(if (parsed.any { it.year != today.year }) "yyyy/M/d" else "M/d")
    val runs = mutableListOf<MutableList<java.time.LocalDate>>()
    parsed.forEach { d -> if (runs.lastOrNull()?.last()?.plusDays(1) == d) runs.last().add(d) else runs.add(mutableListOf(d)) }
    return runs.map { r -> if (r.size == 1) fmt.format(r[0]) else "${fmt.format(r.first())}~${fmt.format(r.last())}" } + odd
}

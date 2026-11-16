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

internal fun SpaceDraft.withBuildingUse(code: String?, state: ProviderChoiceState): SpaceDraft =
    if (code == null || state.choice(code) != null) copy(buildingUseCode = code) else this

internal fun SpaceDraft.withFacility(code: String, selected: Boolean, state: ProviderChoiceState): SpaceDraft = when {
    !selected -> copy(facilityCodes = facilityCodes - code) // Clear remains possible after failure/stale restore.
    state.choice(code) != null -> copy(facilityCodes = facilityCodes + code)
    else -> this
}

/** One price-offer line of a request's history, already formatted for display. */
data class OfferRow(val fromProvider: Boolean, val who: String, val amount: String, val message: String, val at: String, val accepted: Boolean)

/** Oldest first (ISO timestamps sort as text; the sort is stable, so equal or missing times keep the server order). */
internal fun List<OfferEntry>.historyRows(): List<OfferRow> = sortedBy { it.createdAt.orEmpty() }.map {
    val provider = it.proposerSide == "PROVIDER"
    OfferRow(
        fromProvider = provider,
        who = if (provider) "내 제안" else it.proposerName?.takeIf(String::isNotBlank) ?: "신청자",
        amount = it.amount?.let { a -> "${java.text.NumberFormat.getInstance(java.util.Locale.KOREA).format(a)}원" } ?: "금액 확인 필요",
        message = it.message.orEmpty(),
        at = it.createdAt?.takeIf { t -> t.length >= 16 }?.let { t -> "${t.substring(5, 10).replace('-', '.')} ${t.substring(11, 16)}" }.orEmpty(),
        accepted = it.acceptedAt != null,
    )
}

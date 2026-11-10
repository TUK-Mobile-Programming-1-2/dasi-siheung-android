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
 * Equip remains a provision/cost category, never a Facility code or recommendation.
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
            ProviderChoiceState.Error("선택 목록 정보를 확인하지 못했어요. 다시 시도해 주세요")
        else -> this
    }
    else -> this
}

internal fun ProviderChoiceState.choice(code: String): ProviderChoice? =
    (forDisplay() as? ProviderChoiceState.Content)?.choices?.singleOrNull { it.code == code }

/** Labels are resolved from the current host state, not persisted in place of stable codes. */
internal fun describeProviderChoice(code: String?, state: ProviderChoiceState): String = when {
    code == null -> "선택 안 함"
    else -> state.choice(code)?.let { "${it.label} (${it.code})" } ?: "미확인 코드: $code"
}

internal fun SpaceDraft.withRegion(code: String?, state: ProviderChoiceState): SpaceDraft =
    if (code == null || state.choice(code) != null) copy(regionCode = code) else this

internal fun SpaceDraft.withBuildingUse(code: String?, state: ProviderChoiceState): SpaceDraft =
    if (code == null || state.choice(code) != null) copy(buildingUseCode = code) else this

internal fun SpaceDraft.withFacility(code: String, selected: Boolean, state: ProviderChoiceState): SpaceDraft = when {
    !selected -> copy(facilityCodes = facilityCodes - code) // Clear remains possible after failure/stale restore.
    state.choice(code) != null -> copy(facilityCodes = facilityCodes + code)
    else -> this
}

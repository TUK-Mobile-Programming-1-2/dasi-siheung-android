package com.dasisiheung.android.feature.common

import com.dasisiheung.android.core.data.common.AccountRepository
import com.dasisiheung.android.core.data.common.AccountRole
import com.dasisiheung.android.core.data.common.NotificationSettings
import com.dasisiheung.android.core.data.common.NotificationSettingsRepository
import com.dasisiheung.android.core.data.common.SignOutOutcome
import com.dasisiheung.android.core.data.common.WithdrawResult
import kotlinx.coroutines.CancellationException

/** 설정 > 계정 전환 대상: 지금과 다른 유형. 역할을 모르면(인증 세션 없음) 전환을 제안하지 않는다. */
internal fun switchTarget(current: AccountRole?): AccountRole? = when (current) {
    AccountRole.CREATOR -> AccountRole.PROVIDER
    AccountRole.PROVIDER -> AccountRole.CREATOR
    null -> null
}

/**
 * Signs out through the repository's session bridge and calls [then] (navigate to the auth entry) only when the
 * credentials were really cleared. An unavailable or failing bridge returns [SignOutOutcome.Unavailable] and never navigates.
 */
internal suspend fun signOutThen(account: AccountRepository, then: () -> Unit): SignOutOutcome {
    val outcome = try {
        account.logout()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        SignOutOutcome.Unavailable("sign-out failed")
    }
    if (outcome == SignOutOutcome.Done) then()
    return outcome
}

/** Like runCatching, but a cancelled coroutine stays cancelled (the CancellationException is rethrown). */
internal suspend inline fun <T> attempt(block: () -> T): Result<T> = try {
    Result.success(block())
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    Result.failure(e)
}

internal const val NOTIFICATION_SAVE_FAILED = "알림 설정을 저장하지 못했어요. 잠시 뒤 다시 시도해 주세요"

/** Applies a notification change; returns null on success or the user message when it was not saved (old value kept). */
internal suspend fun applyNotificationUpdate(
    repo: NotificationSettingsRepository,
    transform: (NotificationSettings) -> NotificationSettings,
): String? = if (attempt { repo.update(transform(repo.settings.value)) }.isSuccess) null else NOTIFICATION_SAVE_FAILED

internal fun withdrawEvent(result: WithdrawResult?): AccountUiEvent = when (result) {
    WithdrawResult.Accepted -> AccountUiEvent.Withdrawn
    WithdrawResult.BlockedByReservation -> AccountUiEvent.WithdrawBlocked
    WithdrawResult.WrongPassword -> AccountUiEvent.WithdrawWrongPassword
    WithdrawResult.Unavailable, null -> AccountUiEvent.WithdrawUnavailable
}

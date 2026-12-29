package com.dasisiheung.android.feature.common

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dasisiheung.android.core.data.ThemeMode
import com.dasisiheung.android.core.data.ThemeModeStore
import com.dasisiheung.android.core.data.common.AccountRepository
import com.dasisiheung.android.core.data.common.AppCacheCleaner
import com.dasisiheung.android.core.data.common.FieldErrorException
import com.dasisiheung.android.core.data.common.NotificationSettings
import com.dasisiheung.android.core.data.common.NotificationSettingsRepository
import com.dasisiheung.android.core.data.common.RemoteCallException
import com.dasisiheung.android.core.data.common.SignOutOutcome
import com.dasisiheung.android.core.data.remote.UploadRejectedException
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

// ── COM-08 설정 ─────────────────────────────────────────────

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val account: AccountRepository,
    private val notifications: NotificationSettingsRepository,
    private val themeModes: ThemeModeStore,
    private val cacheCleaner: AppCacheCleaner,
) : ViewModel() {
    val profile = account.profile
    val settings = notifications.settings
    val themeMode = themeModes.themeMode.stateIn(viewModelScope, SharingStarted.Eagerly, ThemeMode.SYSTEM)
    val phoneChangeAvailable: Boolean get() = account.supportsPhoneChange

    private val _cacheBytes = MutableStateFlow(0L)
    val cacheBytes: StateFlow<Long> = _cacheBytes.asStateFlow()
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()
    private var clearingCache = false

    init {
        refreshCache()
        viewModelScope.launch { notifications.refresh() }
    }

    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { themeModes.setThemeMode(mode) }

    private val _message = MutableStateFlow<String?>(null)
    /** One-shot user message (e.g. a notification change that was not saved). */
    val message: StateFlow<String?> = _message.asStateFlow()
    fun consumeMessage() { _message.value = null }

    fun update(transform: (NotificationSettings) -> NotificationSettings) = viewModelScope.launch {
        applyNotificationUpdate(notifications, transform)?.let { _message.value = it }
    }

    fun refreshCache() = viewModelScope.launch {
        _cacheBytes.value = cacheCleaner.measureBytes()
    }

    /** Coil 3 메모리·디스크 캐시와 임시 파일(`image_cache` 직접 삭제 제외)을 안전하게 비운다. */
    fun clearCache(onDone: () -> Unit) = viewModelScope.launch {
        if (clearingCache) return@launch
        clearingCache = true
        try {
            cacheCleaner.clearAll()
            _cacheBytes.value = cacheCleaner.measureBytes()
        } finally {
            clearingCache = false
        }
        onDone()
    }

    /** [onSignedOut] runs only after the credentials were really cleared; [onUnavailable] otherwise (no fake logout). */
    fun logout(onSignedOut: () -> Unit, onUnavailable: () -> Unit) = viewModelScope.launch {
        _busy.value = true
        val outcome = signOutThen(account, onSignedOut)
        _busy.value = false
        if (outcome is SignOutOutcome.Unavailable) onUnavailable() // a stale request neither navigates nor complains
    }
}

internal fun formatBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024 -> "%.1fMB".format(bytes / 1024.0 / 1024.0)
    bytes >= 1024 -> "%.0fKB".format(bytes / 1024.0)
    else -> "${bytes}B"
}

// ── COM-02 계정 정보 ────────────────────────────────────────

sealed interface AccountUiEvent {
    data object PasswordChanged : AccountUiEvent
    data object WithdrawBlocked : AccountUiEvent
    data object WithdrawWrongPassword : AccountUiEvent
    /** The server did not confirm a withdrawal. */
    data object WithdrawUnavailable : AccountUiEvent
    data object Withdrawn : AccountUiEvent
}

@HiltViewModel
class AccountViewModel @Inject constructor(private val account: AccountRepository) : ViewModel() {
    val profile = account.profile
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()
    private val _passwordError = MutableStateFlow<String?>(null)
    val passwordError: StateFlow<String?> = _passwordError.asStateFlow()
    private val _event = MutableStateFlow<AccountUiEvent?>(null)
    val event: StateFlow<AccountUiEvent?> = _event.asStateFlow()

    fun clearPasswordError() { _passwordError.value = null }
    fun consumeEvent() { _event.value = null }

    fun changePassword(current: String, new: String) = viewModelScope.launch {
        if (_busy.value) return@launch
        _busy.value = true
        try {
            account.changePassword(current, new)
            _event.value = AccountUiEvent.PasswordChanged
        } catch (e: FieldErrorException) {
            _passwordError.value = e.message
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            _passwordError.value = "비밀번호를 바꾸지 못했어요. 잠시 뒤 다시 시도해 주세요."
        } finally {
            _busy.value = false
        }
    }

    fun withdraw(password: String) = viewModelScope.launch {
        if (_busy.value) return@launch
        _busy.value = true
        try {
            val result = try { account.withdraw(password) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { null }
            _event.value = withdrawEvent(result)
        } finally {
            _busy.value = false
        }
    }
}

// ── SET-01 프로필 관리 ──────────────────────────────────────

@HiltViewModel
class ProfileViewModel @Inject constructor(private val account: AccountRepository) : ViewModel() {
    val profile = account.profile
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    /**
     * [onSaved] only after a real save; [onFailed] otherwise. A cancelled save reports neither and still clears busy.
     * Null when ignored because another profile action is running.
     */
    fun save(nickname: String, intro: String, onSaved: () -> Unit, onFailed: () -> Unit): Job? {
        if (_busy.value) return null
        _busy.value = true // before launching, like the photo actions: a second tap in the same frame is ignored
        return viewModelScope.launch {
            val ok = try {
                attempt { account.updateProfile(nickname.trim(), intro.trim()) }.isSuccess
            } finally {
                _busy.value = false
            }
            if (ok) onSaved() else onFailed()
        }
    }

    /** [onResult] gets the toast text once the photo is replaced, or why it was not. Ignored while another action runs. */
    fun changePhoto(uri: String, onResult: (String) -> Unit) = photoAction(PHOTO_CHANGED, PHOTO_CHANGE_FAILED, onResult) { account.changeProfilePhoto(uri) }

    fun removePhoto(onResult: (String) -> Unit) = photoAction(PHOTO_REMOVED, PHOTO_REMOVE_FAILED, onResult) { account.removeProfilePhoto() }

    private fun photoAction(done: String, failed: String, onResult: (String) -> Unit, action: suspend () -> Unit) {
        if (_busy.value) return
        _busy.value = true // before launching: a second tap in the same frame is ignored
        viewModelScope.launch {
            val result = try { attempt { action() } } finally { _busy.value = false }
            onResult(result.fold({ done }, { if (it.breaksPhotoLimits()) PHOTO_LIMITS else failed }))
        }
    }
}

internal const val PHOTO_CHANGED = "프로필 사진을 바꿨어요"
internal const val PHOTO_REMOVED = "프로필 사진을 삭제했어요"
internal const val PHOTO_LIMITS = "JPG·PNG·WEBP 사진을 5MB 이하로 올려 주세요"
internal const val PHOTO_CHANGE_FAILED = "사진을 바꾸지 못했어요. 잠시 뒤 다시 시도해 주세요"
internal const val PHOTO_REMOVE_FAILED = "사진을 삭제하지 못했어요. 잠시 뒤 다시 시도해 주세요"

/** 프로필 사진 결과 문구의 토스트 톤: 성공 문구 두 개만 Success, 나머지(실패·제한)는 Error. */
internal fun photoResultTone(text: String): com.dasisiheung.android.core.ui.DsToastTone =
    if (text == PHOTO_CHANGED || text == PHOTO_REMOVED) com.dasisiheung.android.core.ui.DsToastTone.Success
    else com.dasisiheung.android.core.ui.DsToastTone.Error

/** Refused on the device before sending, or by the server's own type/size check (backend UploadPolicy.PROFILE_IMAGE). */
private fun Throwable.breaksPhotoLimits() = this is UploadRejectedException ||
    this is RemoteCallException && (failure.status == 413 || failure.error?.code in setOf("FILE_TOO_LARGE", "UNSUPPORTED_FILE_TYPE", "FILE_REQUIRED"))

// ── SET-02 휴대폰 번호 변경 ─────────────────────────────────

internal const val PHONE_CODE_FAILED = "인증번호를 보내지 못했어요. 잠시 뒤 다시 시도해 주세요"

data class PhoneChangeState(
    val phone: String = "",
    val code: String = "",
    val codeSent: Boolean = false,
    val busy: Boolean = false,
    val error: String? = null,
) {
    val canSubmit get() = codeSent && code.length == 6 && !busy

    override fun toString() = "PhoneChangeState(codeSent=$codeSent, busy=$busy)"
}

@HiltViewModel
class PhoneChangeViewModel @Inject constructor(private val account: AccountRepository) : ViewModel() {
    val profile = account.profile
    private val _state = MutableStateFlow(PhoneChangeState())
    val state: StateFlow<PhoneChangeState> = _state.asStateFlow()

    fun onPhone(v: String) = _state.update { it.copy(phone = v.filter(Char::isDigit).take(11), error = null) }
    fun onCode(v: String) = _state.update { it.copy(code = v.filter(Char::isDigit).take(6), error = null) }

    fun requestCode(onSent: (resend: Boolean) -> Unit) = viewModelScope.launch {
        if (_state.value.busy) return@launch
        val resend = _state.value.codeSent
        _state.update { it.copy(busy = true, error = null) }
        val ok = try {
            attempt { account.requestPhoneCode(_state.value.phone) }.isSuccess
        } finally {
            _state.update { it.copy(busy = false) } // also on cancellation
        }
        if (ok) {
            _state.update { it.copy(codeSent = true) }
            onSent(resend)
        } else {
            // A failed request keeps the previous code state (an earlier code stays valid) and says so.
            _state.update { it.copy(error = PHONE_CODE_FAILED) }
        }
    }

    fun submit(onDone: () -> Unit) = viewModelScope.launch {
        if (_state.value.busy) return@launch
        _state.update { it.copy(busy = true, error = null) }
        val ok = try {
            account.changePhone(_state.value.phone, _state.value.code)
            true
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.update { it.copy(error = e.message ?: "번호를 바꾸지 못했어요") }
            false
        } finally {
            _state.update { it.copy(busy = false) }
        }
        if (ok) onDone()
    }
}

// ── SET-03 방해금지 시간 ────────────────────────────────────

@HiltViewModel
class DndViewModel @Inject constructor(private val notifications: NotificationSettingsRepository) : ViewModel() {
    val settings = notifications.settings

    init { viewModelScope.launch { notifications.refresh() } }
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    fun consumeMessage() { _message.value = null }

    fun update(transform: (NotificationSettings) -> NotificationSettings) = viewModelScope.launch {
        applyNotificationUpdate(notifications, transform)?.let { _message.value = it }
    }
}

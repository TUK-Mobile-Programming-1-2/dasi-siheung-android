package com.dasisiheung.android.feature.common

import com.dasisiheung.android.core.data.LoadState
import com.dasisiheung.android.core.data.tryOrNull
import com.dasisiheung.android.core.data.loadInto
import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dasisiheung.android.core.data.ThemeMode
import com.dasisiheung.android.core.data.ThemeModeRepository
import com.dasisiheung.android.core.data.common.AccountRepository
import com.dasisiheung.android.core.data.common.AccountRole
import com.dasisiheung.android.core.data.common.BlockedUser
import com.dasisiheung.android.core.data.common.ChatRepository
import com.dasisiheung.android.core.data.common.Conversation
import com.dasisiheung.android.core.data.common.Faq
import com.dasisiheung.android.core.data.common.FieldErrorException
import com.dasisiheung.android.core.data.common.MyReport
import com.dasisiheung.android.core.data.common.Notice
import com.dasisiheung.android.core.data.common.NotificationSettings
import com.dasisiheung.android.core.data.common.NotificationSettingsRepository
import com.dasisiheung.android.core.data.common.PhotoRecordRepository
import com.dasisiheung.android.core.data.common.ReportTarget
import com.dasisiheung.android.core.data.common.SupportRepository
import com.dasisiheung.android.core.data.common.WithdrawResult
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

// ── COM-05 마이 ─────────────────────────────────────────────

@HiltViewModel
class MyViewModel @Inject constructor(account: AccountRepository) : ViewModel() {
    val profile = account.profile
}

// ── COM-06 채팅 목록 ────────────────────────────────────────

enum class ChatFilter(val label: String) { ALL("전체"), PROVIDER("제공자"), CREATOR("창작자") }

@HiltViewModel
class ChatListViewModel @Inject constructor(private val chat: ChatRepository) : ViewModel() {
    private val _state = MutableStateFlow<LoadState<List<Conversation>>>(LoadState.Pending)
    val state: StateFlow<LoadState<List<Conversation>>> = _state.asStateFlow()
    private val _filter = MutableStateFlow(ChatFilter.ALL)
    val filter: StateFlow<ChatFilter> = _filter.asStateFlow()

    init { reload() }

    fun reload() = viewModelScope.loadInto(_state) { chat.conversations() }

    /**
     * 화면을 가리지 않고 조용히 다시 불러온다. 대화방에서 돌아왔을 때와 목록을 보는 동안 주기적으로 불러서
     * 마지막 메시지·안읽음 숫자가 바로 바뀌게 한다. 실패하면 지금 목록을 그대로 둔다.
     */
    fun refresh() = viewModelScope.launch {
        val list = tryOrNull { chat.conversations() } ?: return@launch
        _state.value = LoadState.Loaded(list)
    }

    /** 대화방을 여는 순간 그 대화의 안읽음 표시를 먼저 지운다(서버 읽음 처리는 대화방이 한다). */
    fun markRead(id: String) = _state.update { s ->
        if (s is LoadState.Loaded) LoadState.Loaded(s.data.map { if (it.id == id) it.copy(unread = 0) else it }) else s
    }

    fun setFilter(f: ChatFilter) { _filter.value = f }
}

internal fun List<Conversation>.filteredBy(f: ChatFilter) = when (f) {
    ChatFilter.ALL -> this
    ChatFilter.PROVIDER -> filter { it.counterpartRole == AccountRole.PROVIDER }
    ChatFilter.CREATOR -> filter { it.counterpartRole == AccountRole.CREATOR }
}

/** 검색어가 대화 상대·공간 이름·마지막 메시지 중 하나에 들어 있는 대화만(대소문자 무시). 검색어가 비면 그대로. */
internal fun List<Conversation>.matching(query: String): List<Conversation> {
    val q = query.trim()
    if (q.isEmpty()) return this
    return filter { it.title.contains(q, ignoreCase = true) || it.context.contains(q, ignoreCase = true) || it.lastMessage.contains(q, ignoreCase = true) }
}

/** 안읽음 배지: 99 초과 시 '99+'. */
internal fun unreadLabel(count: Int) = if (count > 99) "99+" else count.toString()

// ── COM-08 설정 ─────────────────────────────────────────────

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val account: AccountRepository,
    private val notifications: NotificationSettingsRepository,
    private val themeModes: ThemeModeRepository,
    @param:ApplicationContext private val context: Context,
) : ViewModel() {
    val profile = account.profile
    val settings = notifications.settings
    val themeMode = themeModes.themeMode.stateIn(viewModelScope, SharingStarted.Eagerly, ThemeMode.SYSTEM)

    private val _cacheBytes = MutableStateFlow(0L)
    val cacheBytes: StateFlow<Long> = _cacheBytes.asStateFlow()
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    init { refreshCache() }

    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { themeModes.setThemeMode(mode) }

    fun update(transform: (NotificationSettings) -> NotificationSettings) = viewModelScope.launch {
        notifications.update(transform(settings.value))
    }

    fun refreshCache() = viewModelScope.launch {
        _cacheBytes.value = withContext(Dispatchers.IO) { context.cacheDir.walkBottomUp().filter(File::isFile).sumOf(File::length) }
    }

    /** 이미지·지도 임시 파일 삭제. */
    fun clearCache(onDone: () -> Unit) = viewModelScope.launch {
        withContext(Dispatchers.IO) { context.cacheDir.listFiles()?.forEach { it.deleteRecursively() } }
        refreshCache().join()
        onDone()
    }

    fun logout(onDone: () -> Unit) = viewModelScope.launch {
        _busy.value = true
        runCatching { account.logout() }
        _busy.value = false
        onDone()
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
        if (password.isEmpty()) {
            _passwordError.value = "탈퇴하려면 현재 비밀번호를 입력해 주세요"
            return@launch
        }
        _busy.value = true
        val result = try {
            account.withdraw(password)
        } catch (e: FieldErrorException) {
            _passwordError.value = e.message
            null
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            _passwordError.value = "탈퇴를 처리하지 못했어요. 잠시 뒤 다시 시도해 주세요."
            null
        }
        _busy.value = false
        _event.value = when (result) {
            WithdrawResult.Accepted -> AccountUiEvent.Withdrawn
            WithdrawResult.BlockedByReservation -> AccountUiEvent.WithdrawBlocked
            null -> null
        }
    }
}

// ── SET-01 프로필 관리 ──────────────────────────────────────

@HiltViewModel
class ProfileViewModel @Inject constructor(private val account: AccountRepository) : ViewModel() {
    val profile = account.profile
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    /** 사진 선택기에서 고른 사진을 프로필 사진으로 저장한다. 실패하면 false. */
    fun setPhoto(uri: String, onDone: (Boolean) -> Unit) = viewModelScope.launch {
        _busy.value = true
        val ok = runCatching { account.setProfilePhoto(uri) }.isSuccess
        _busy.value = false
        onDone(ok)
    }

    fun save(nickname: String, intro: String, onSaved: () -> Unit) = viewModelScope.launch {
        _busy.value = true
        val ok = runCatching { account.updateProfile(nickname.trim(), intro.trim()) }.isSuccess
        _busy.value = false
        if (ok) onSaved()
    }
}

// ── SET-02 휴대폰 번호 변경 ─────────────────────────────────

data class PhoneChangeState(
    val phone: String = "",
    val code: String = "",
    val codeSent: Boolean = false,
    val busy: Boolean = false,
    val error: String? = null,
) {
    val canSubmit get() = codeSent && code.length == 6 && !busy
}

@HiltViewModel
class PhoneChangeViewModel @Inject constructor(private val account: AccountRepository) : ViewModel() {
    val profile = account.profile
    private val _state = MutableStateFlow(PhoneChangeState())
    val state: StateFlow<PhoneChangeState> = _state.asStateFlow()

    fun onPhone(v: String) = _state.update { it.copy(phone = v.filter(Char::isDigit).take(11), error = null) }
    fun onCode(v: String) = _state.update { it.copy(code = v.filter(Char::isDigit).take(6), error = null) }

    fun requestCode(onSent: (resend: Boolean) -> Unit) = viewModelScope.launch {
        val resend = _state.value.codeSent
        _state.update { it.copy(busy = true) }
        runCatching { account.requestPhoneCode(_state.value.phone) }
        _state.update { it.copy(busy = false, codeSent = true) }
        onSent(resend)
    }

    fun submit(onDone: () -> Unit) = viewModelScope.launch {
        _state.update { it.copy(busy = true) }
        try {
            account.changePhone(_state.value.phone, _state.value.code)
            _state.update { it.copy(busy = false) }
            onDone()
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            _state.update { it.copy(busy = false, error = e.message ?: "번호를 바꾸지 못했어요") }
        }
    }
}

// ── SET-03 방해금지 시간 ────────────────────────────────────

@HiltViewModel
class DndViewModel @Inject constructor(private val notifications: NotificationSettingsRepository) : ViewModel() {
    val settings = notifications.settings
    fun update(transform: (NotificationSettings) -> NotificationSettings) = viewModelScope.launch {
        notifications.update(transform(settings.value))
    }
}

// ── SET-04~08 고객 지원·개인정보 ────────────────────────────

@HiltViewModel
class NoticesViewModel @Inject constructor(private val support: SupportRepository) : ViewModel() {
    private val _state = MutableStateFlow<LoadState<List<Notice>>>(LoadState.Pending)
    val state: StateFlow<LoadState<List<Notice>>> = _state.asStateFlow()
    init { viewModelScope.loadInto(_state) { support.notices() } }
}

@HiltViewModel
class FaqViewModel @Inject constructor(private val support: SupportRepository) : ViewModel() {
    private val _state = MutableStateFlow<LoadState<List<Faq>>>(LoadState.Pending)
    val state: StateFlow<LoadState<List<Faq>>> = _state.asStateFlow()
    init { viewModelScope.loadInto(_state) { support.faqs() } }
}

@HiltViewModel
class MyReportsViewModel @Inject constructor(private val support: SupportRepository) : ViewModel() {
    private val _state = MutableStateFlow<LoadState<List<MyReport>>>(LoadState.Pending)
    val state: StateFlow<LoadState<List<MyReport>>> = _state.asStateFlow()
    init { viewModelScope.loadInto(_state) { support.myReports() } }
}

/** 내 신고 상세: 목록에서 누른 신고 한 건을 찾아 보여 준다. 없으면(null) '찾을 수 없어요'. */
@HiltViewModel
class MyReportDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val support: SupportRepository,
) : ViewModel() {
    private val id: String = savedStateHandle[CommonRoutes.ARG_ID] ?: ""
    private val _state = MutableStateFlow<LoadState<MyReport?>>(LoadState.Pending)
    val state: StateFlow<LoadState<MyReport?>> = _state.asStateFlow()
    init { viewModelScope.loadInto(_state) { support.myReports().firstOrNull { it.id == id } } }
}

@HiltViewModel
class BlockedUsersViewModel @Inject constructor(private val support: SupportRepository) : ViewModel() {
    private val _state = MutableStateFlow<LoadState<List<BlockedUser>>>(LoadState.Pending)
    val state: StateFlow<LoadState<List<BlockedUser>>> = _state.asStateFlow()
    init { reload() }
    private fun reload() = viewModelScope.loadInto(_state) { support.blockedUsers() }
    fun unblock(id: String) = viewModelScope.launch {
        runCatching { support.unblock(id) }
        reload()
    }
}

@HiltViewModel
class InquiryViewModel @Inject constructor(private val support: SupportRepository) : ViewModel() {
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    fun send(type: String, content: String, photoCount: Int, onSent: () -> Unit, onFailed: () -> Unit) = viewModelScope.launch {
        _busy.value = true
        val ok = runCatching { support.sendInquiry(type, content.trim(), photoCount) }.isSuccess
        _busy.value = false
        if (ok) onSent() else onFailed()
    }
}

// ── COM-07 통합 신고 센터 ───────────────────────────────────

enum class ReportPhase { Editing, Sending, Done, Failed }

data class ReportState(
    val reasonIndex: Int = 0,
    val detail: String = "",
    val phase: ReportPhase = ReportPhase.Editing,
) {
    val canSubmit get() = detail.isNotBlank() && phase == ReportPhase.Editing
}

const val REPORT_DETAIL_MAX = 1000

@HiltViewModel
class ReportViewModel @Inject constructor(
    private val support: SupportRepository,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    val target = ReportTarget(
        kind = savedStateHandle.get<String>(CommonRoutes.ARG_KIND) ?: "space",
        id = savedStateHandle.get<String>(CommonRoutes.ARG_ID) ?: "",
        title = savedStateHandle.get<String>(CommonRoutes.ARG_TITLE) ?: "",
    )
    val reasons = support.reportReasons(target.kind)
    private val _state = MutableStateFlow(ReportState())
    val state: StateFlow<ReportState> = _state.asStateFlow()

    fun selectReason(i: Int) = _state.update { it.copy(reasonIndex = i) }
    fun onDetail(v: String) = _state.update { it.copy(detail = v.take(REPORT_DETAIL_MAX)) }

    fun submit() = viewModelScope.launch {
        _state.update { it.copy(phase = ReportPhase.Sending) }
        val s = _state.value
        val ok = runCatching { support.report(target, reasons[s.reasonIndex].title, s.detail.trim()) }.isSuccess
        _state.update { it.copy(phase = if (ok) ReportPhase.Done else ReportPhase.Failed) }
    }

    /** 실패 화면의 '내용 확인': 입력한 내용은 그대로 두고 작성 화면으로 돌아간다. */
    fun backToEditing() = _state.update { it.copy(phase = ReportPhase.Editing) }
}

// ── COM-04 전후 사진 기록 ───────────────────────────────────

enum class PhotoPhase { Editing, Saving, Saved, Failed }

const val PHOTO_MAX = 10

data class PhotoRecordState(
    val tab: Int = 0,
    val before: List<String> = emptyList(),
    val after: List<String> = emptyList(),
    val phase: PhotoPhase = PhotoPhase.Editing,
) {
    val current get() = if (tab == 0) before else after
}

@HiltViewModel
class PhotoRecordViewModel @Inject constructor(
    private val photos: PhotoRecordRepository,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    private val applicationId = savedStateHandle.get<String>(CommonRoutes.ARG_ID) ?: ""
    private val _state = MutableStateFlow(PhotoRecordState())
    val state: StateFlow<PhotoRecordState> = _state.asStateFlow()

    fun selectTab(i: Int) = _state.update { it.copy(tab = i) }

    fun add(uris: List<String>) = _state.update {
        if (it.tab == 0) it.copy(before = (it.before + uris).take(PHOTO_MAX))
        else it.copy(after = (it.after + uris).take(PHOTO_MAX))
    }

    fun remove(uri: String) = _state.update {
        if (it.tab == 0) it.copy(before = it.before - uri) else it.copy(after = it.after - uri)
    }

    fun save() = viewModelScope.launch {
        _state.update { it.copy(phase = PhotoPhase.Saving) }
        val s = _state.value
        val ok = runCatching { photos.save(applicationId, s.before.size, s.after.size) }.isSuccess
        _state.update { it.copy(phase = if (ok) PhotoPhase.Saved else PhotoPhase.Failed) }
    }

    fun backToEditing() = _state.update { it.copy(phase = PhotoPhase.Editing) }
}

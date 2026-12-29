package com.dasisiheung.android.feature.common

import com.dasisiheung.android.core.ui.DsSubScreen
import com.dasisiheung.android.core.ui.DsToastTone
import com.dasisiheung.android.core.ui.rememberDsToastState
import android.content.Intent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dasisiheung.android.core.data.ThemeMode
import com.dasisiheung.android.core.data.common.AccountRole
import com.dasisiheung.android.core.data.common.LegalConfig
import com.dasisiheung.android.core.data.common.MyProfile
import com.dasisiheung.android.core.data.common.NotificationSettings
import com.dasisiheung.android.core.ui.Ds
import com.dasisiheung.android.core.ui.DsDialog
import com.dasisiheung.android.core.ui.DsListRow
import com.dasisiheung.android.core.ui.DsSectionLabel
import com.dasisiheung.android.core.ui.DsPillSegmented
import com.dasisiheung.android.core.ui.DsSwitch
import com.dasisiheung.android.core.ui.DsType
import com.dasisiheung.android.core.ui.dsClickable

/** 설정 화면에서 나가는 길. 설정은 창작자 마이·제공자 마이에서 함께 쓴다(뒤로 = 들어온 화면). */
data class SettingsActions(
    val onBack: () -> Unit,
    val onProfile: () -> Unit,
    val onAccountInfo: () -> Unit,
    val onPhone: (() -> Unit)? = null,
    val onDnd: () -> Unit,
    val onAppPermissions: () -> Unit,
    val onBlocked: () -> Unit,
    val onMyReports: () -> Unit,
    val onNotices: () -> Unit,
    val onFaq: () -> Unit,
    val onInquiry: () -> Unit,
    val onDocument: (CommonDoc) -> Unit,
    val onLicenses: () -> Unit,
    val onWithdraw: () -> Unit,
    /** 로그아웃을 마친 뒤. 호스트가 로그인 화면으로 보낸다. */
    val onLoggedOut: () -> Unit,
    /** 계정 전환: 로그아웃한 뒤 [AccountRole] 계정의 로그인 화면으로 간다. */
    val onSwitchAccount: (AccountRole) -> Unit,
)

private val themeOptions = listOf(ThemeMode.SYSTEM to "시스템", ThemeMode.LIGHT to "라이트", ThemeMode.DARK to "다크")

private fun themeDescription(mode: ThemeMode) = when (mode) {
    ThemeMode.SYSTEM -> "기기의 다크 모드 설정을 따라 자동으로 바뀌어요"
    ThemeMode.LIGHT -> "기기 설정과 관계없이 항상 라이트 모드로 보여요"
    ThemeMode.DARK -> "기기 설정과 관계없이 항상 다크 모드로 보여요"
}

private fun hour(h: Int) = "%02d:00".format(h)

/**
 * COM-08 설정 (+ COM-08 시스템 모드, SETTINGS 로그아웃 확인, SETTINGS 계정 전환 확인, TOAST 캐시 삭제).
 * 화면 모드를 바꿔도 화면은 그대로 두고 테마만 바뀐다(스크롤 위치 유지).
 */
@Composable
fun SettingsScreen(actions: SettingsActions, appVersion: String, viewModel: SettingsViewModel = hiltViewModel()) {
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val s by viewModel.settings.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val cache by viewModel.cacheBytes.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val notice by viewModel.message.collectAsStateWithLifecycle()
    SettingsContent(
        actions = actions,
        appVersion = appVersion,
        profile = profile,
        s = s,
        themeMode = themeMode,
        cacheBytes = cache,
        busy = busy,
        phoneChangeAvailable = viewModel.phoneChangeAvailable,
        onUpdate = { transform -> viewModel.update(transform) },
        onThemeMode = { mode -> viewModel.setThemeMode(mode) },
        onClearCache = { onDone -> viewModel.clearCache(onDone) },
        onLogout = { onDone, onUnavailable -> viewModel.logout(onDone, onUnavailable) },
        notice = notice,
        onNoticeShown = viewModel::consumeMessage,
    )
}

/** [SettingsScreen]의 UI. [onClearCache]·[onLogout]은 작업을 마치면 넘겨받은 함수(onDone)를 부른다. */
@Composable
internal fun SettingsContent(
    actions: SettingsActions,
    appVersion: String,
    profile: MyProfile,
    s: NotificationSettings,
    themeMode: ThemeMode,
    cacheBytes: Long,
    busy: Boolean,
    phoneChangeAvailable: Boolean = false,
    onUpdate: ((NotificationSettings) -> NotificationSettings) -> Unit,
    onThemeMode: (ThemeMode) -> Unit,
    onClearCache: (onDone: () -> Unit) -> Unit,
    onLogout: (onDone: () -> Unit, onUnavailable: () -> Unit) -> Unit,
    initialDialog: String? = null,
    initialToast: String? = null,
    notice: String? = null,
    onNoticeShown: () -> Unit = {},
) {
    val cache = cacheBytes
    val context = LocalContext.current
    val supportEmail = LegalConfig.supportEmail
    var dialog by rememberSaveable { mutableStateOf(initialDialog) }
    val toast = rememberDsToastState(initialToast)
    androidx.compose.runtime.LaunchedEffect(notice) { notice?.let { toast.show(it, DsToastTone.Error); onNoticeShown() } }
    val other = switchTarget(profile.role)
    val logoutUnavailable = { toast.show("지금은 로그아웃할 수 없어요. 잠시 뒤 다시 시도해 주세요", DsToastTone.Error) }

    DsSubScreen(title = "설정", onBack = actions.onBack, toast = toast) {
        Spacer(Modifier.height(16.dp))
        Group("계정") {
            DsListRow("프로필 관리", subtitle = "사진·닉네임·소개", onClick = actions.onProfile)
            DsListRow("계정 정보", subtitle = "로그인 계정·비밀번호", onClick = actions.onAccountInfo)
            if (isPhoneChangeEnabled(phoneChangeAvailable, actions.onPhone)) {
                DsListRow("휴대폰 번호", value = profile.maskedPhone, divider = other != null, onClick = actions.onPhone)
            } else {
                // ProfileScreen의 닉네임·소개와 마찬가지로 서버 번호 변경 API 연동 전까지는 읽기 전용 안내로 둔다.
                DsListRow(
                    "휴대폰 번호",
                    subtitle = PHONE_CHANGE_UNAVAILABLE_SUBTITLE,
                    value = profile.maskedPhone,
                    divider = other != null,
                    onClick = null,
                    trailing = null,
                )
            }
            if (other != null) DsListRow(
                "계정 전환",
                subtitle = if (other == AccountRole.PROVIDER) "공간 제공자 계정으로 로그인해요" else "창작자 계정으로 로그인해요",
                divider = false,
                onClick = { dialog = DIALOG_SWITCH },
            )
        }
        Group("알림") {
            DsListRow("푸시 알림", subtitle = "끄면 아래 알림이 모두 꺼져요",
                trailing = { DsSwitch(s.push, { v -> onUpdate { it.copy(push = v) } }) })
            // 푸시를 끄면 아래 알림은 꺼진 상태로 보이고 바꿀 수 없다(각 값은 기억해 둔다).
            // 마케팅은 알림 종류가 아니라 서버에 기록되는 수신 동의라서, 푸시와 상관없이 실제 값을 보여 주고 언제든 철회할 수 있다.
            NotificationRow("채팅 알림", "1:1 대화 새 메시지", s.push && s.chat, s.push) { v -> onUpdate { it.copy(chat = v) } }
            NotificationRow("활동 알림", "신청·검수 결과·후기 요청", s.push && s.activity, s.push) { v -> onUpdate { it.copy(activity = v) } }
            NotificationRow("관심 공간 알림", "찜한 공간의 일정·가격 변경", s.push && s.favoriteSpace, s.push) { v -> onUpdate { it.copy(favoriteSpace = v) } }
            NotificationRow("마케팅 정보 수신", "이벤트·혜택 소식 (선택)", s.marketing, enabled = true) { v -> onUpdate { it.copy(marketing = v) } }
            DsListRow(
                "방해금지 시간",
                subtitle = if (s.dndEnabled) "${hour(s.dndStartHour)} ~ ${hour(s.dndEndHour)}" else "사용 안 함",
                divider = false,
                onClick = actions.onDnd,
            )
        }
        Group("앱 설정") {
            DsPillSegmented(
                options = themeOptions.map { it.second },
                selectedIndex = themeOptions.indexOfFirst { it.first == themeMode },
                onSelect = { onThemeMode(themeOptions[it].first) },
            )
            Spacer(Modifier.height(6.dp))
            Text(themeDescription(themeMode), style = DsType.caption, color = Ds.colors.textSub)
            DsListRow(
                "캐시 데이터 삭제",
                subtitle = "이미지·지도 임시 파일",
                value = formatBytes(cache),
                divider = false,
                onClick = { dialog = DIALOG_CACHE },
            )
        }
        Group("개인정보·보안") {
            DsListRow("앱 권한", subtitle = "알림·위치 (사진은 선택 시에만 접근)", onClick = actions.onAppPermissions)
            DsListRow("차단한 사용자", onClick = actions.onBlocked)
            DsListRow("내 신고 내역", divider = false, onClick = actions.onMyReports)
        }
        Group("고객 지원") {
            DsListRow("공지사항", onClick = actions.onNotices)
            DsListRow("자주 묻는 질문", onClick = actions.onFaq)
            DsListRow("1:1 문의", subtitle = "평일 10:00~18:00 답변", divider = false, onClick = actions.onInquiry)
        }
        Group("앱 정보") {
            CommonDoc.entries.forEach { doc -> DsListRow(doc.title, onClick = { actions.onDocument(doc) }) }
            DsListRow("오픈소스 라이선스", onClick = actions.onLicenses)
            DsListRow("앱 버전", value = appVersion, divider = supportEmail != null, trailing = null)
            if (supportEmail != null) {
                DsListRow(
                    "문의 이메일",
                    value = supportEmail,
                    divider = false,
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_SENDTO, "mailto:$supportEmail".toUri()))
                        }
                    },
                )
            }
        }
        DsListRow("로그아웃", divider = false, trailing = null, onClick = { dialog = DIALOG_LOGOUT })
        Box(
            Modifier.fillMaxWidth().padding(vertical = 8.dp).heightIn(min = 48.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(
                "회원 탈퇴",
                style = DsType.caption.copy(textDecoration = TextDecoration.Underline),
                color = Ds.colors.textSub,
                modifier = Modifier.dsClickable(onClick = actions.onWithdraw).padding(vertical = 14.dp),
            )
        }
        Spacer(Modifier.height(24.dp))
    }

    when (dialog) {
        DIALOG_LOGOUT -> DsDialog(
            title = "로그아웃할까요?",
            message = "이 기기에서 로그아웃돼요. 다시 쓰려면 이메일과 비밀번호로 로그인해야 해요.",
            confirmLabel = "로그아웃",
            onConfirm = { dialog = null; onLogout(actions.onLoggedOut, logoutUnavailable) },
            onDismiss = { dialog = null },
        )
        DIALOG_CACHE -> DsDialog(
            title = "캐시 데이터를 삭제할까요?",
            message = "저장된 이미지·임시 파일 ${formatBytes(cache)}가 지워져요. 로그인 정보와 내 데이터는 그대로예요.",
            confirmLabel = "삭제",
            destructive = true,
            onConfirm = { dialog = null; onClearCache { toast.show("캐시 데이터를 삭제했어요") } },
            onDismiss = { dialog = null },
        )
        DIALOG_SWITCH -> if (other != null) DsDialog(
            title = if (other == AccountRole.PROVIDER) "공간 제공자 계정으로 전환할까요?" else "창작자 계정으로 전환할까요?",
            message = "지금 계정에서 로그아웃되고 ${if (other == AccountRole.PROVIDER) "공간 제공자" else "창작자"} 로그인 화면으로 이동해요. " +
                "${other.label} 계정이 없으면 바로 가입할 수 있어요.",
            confirmLabel = "전환하기",
            onConfirm = { dialog = null; onLogout({ actions.onSwitchAccount(other) }, logoutUnavailable) },
            onDismiss = { dialog = null },
        )
    }
    SubmittingOverlay(busy)
}

internal const val DIALOG_LOGOUT = "logout"
internal const val DIALOG_SWITCH = "switch"
internal const val DIALOG_CACHE = "cache"
internal const val PHONE_CHANGE_UNAVAILABLE_SUBTITLE = "지금은 휴대폰 번호를 바꿀 수 없어요"

internal fun isPhoneChangeEnabled(phoneChangeAvailable: Boolean, onPhone: (() -> Unit)?): Boolean =
    phoneChangeAvailable && onPhone != null

@Composable
private fun Group(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(bottom = 20.dp)) {
        DsSectionLabel(title)
        content()
    }
}

@Composable
private fun NotificationRow(title: String, subtitle: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    DsListRow(title, subtitle = subtitle, trailing = { DsSwitch(checked, onChange, enabled = enabled) })
}

// ── Preview ─────────────────────────────────────────────────
// 함수마다 Light·Dark 두 장이 나온다. 이름 옆 [ ]는 피그마 화면 이름이다.

private val previewSettingsActions = SettingsActions(
    onBack = {}, onProfile = {}, onAccountInfo = {}, onPhone = null, onDnd = {}, onAppPermissions = {},
    onBlocked = {}, onMyReports = {}, onNotices = {}, onFaq = {}, onInquiry = {}, onDocument = {},
    onLicenses = {}, onWithdraw = {}, onLoggedOut = {}, onSwitchAccount = {},
)

/**
 * [themeMode]를 넘기지 않으면 Preview의 라이트·다크에 맞춰 '라이트'·'다크'가 선택된 것으로 그린다.
 */
@Composable
private fun SettingsPreview(
    s: NotificationSettings = NotificationSettings(),
    themeMode: ThemeMode? = null,
    profile: MyProfile = previewProfile,
    initialDialog: String? = null,
    initialToast: String? = null,
) = PreviewTheme {
    SettingsContent(
        actions = previewSettingsActions,
        appVersion = "1.0.0",
        profile = profile,
        s = s,
        themeMode = themeMode ?: if (isSystemInDarkTheme()) ThemeMode.DARK else ThemeMode.LIGHT,
        cacheBytes = 12_345_678L,
        busy = false,
        onUpdate = {},
        onThemeMode = {},
        onClearCache = {},
        onLogout = { _, _ -> },
        initialDialog = initialDialog,
        initialToast = initialToast,
    )
}

/** [COM-08 설정] */
@LightDarkPreview
@Composable
private fun SettingsDefaultPreview() = SettingsPreview()

/** [COM-08 설정 (시스템 모드)] */
@LightDarkPreview
@Composable
private fun SettingsSystemModePreview() = SettingsPreview(themeMode = ThemeMode.SYSTEM)

/** 설정 - 푸시 끔 (피그마에 없음, 꺼진 알림 스위치 확인용) */
@LightDarkPreview
@Composable
private fun SettingsPushOffPreview() = SettingsPreview(s = NotificationSettings(push = false, dndEnabled = false))

/** [SETTINGS 로그아웃 확인] 팝업 */
@LightDarkPreview
@Composable
private fun SettingsLogoutDialogPreview() = SettingsPreview(initialDialog = DIALOG_LOGOUT)

/** [SETTINGS 계정 전환 확인] 팝업 */
@LightDarkPreview
@Composable
private fun SettingsSwitchDialogPreview() = SettingsPreview(initialDialog = DIALOG_SWITCH)

/** [TOAST 캐시 삭제] */
@LightDarkPreview
@Composable
private fun SettingsCacheToastPreview() = SettingsPreview(initialToast = "캐시 데이터를 삭제했어요")

/** 설정 - 제공자 계정 (피그마에 없음, 계정 전환 문구 확인용) */
@LightDarkPreview
@Composable
private fun SettingsProviderPreview() = SettingsPreview(profile = previewProfile.copy(role = AccountRole.PROVIDER))

package com.dasisiheung.android.feature.common

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dasisiheung.android.core.data.common.AccountRole
import com.dasisiheung.android.core.data.common.MyProfile
import com.dasisiheung.android.core.ui.Ds
import com.dasisiheung.android.core.ui.DsAvatar
import com.dasisiheung.android.core.ui.DsButton
import com.dasisiheung.android.core.ui.DsButtonStyle
import com.dasisiheung.android.core.ui.DsIcon
import com.dasisiheung.android.core.ui.DsIconButton
import com.dasisiheung.android.core.ui.DsInfoBox
import com.dasisiheung.android.core.ui.DsSpace
import com.dasisiheung.android.core.ui.DsTabHeader
import com.dasisiheung.android.core.ui.DsType
import com.dasisiheung.android.core.ui.dsClickable
import com.dasisiheung.android.core.ui.R as UiR

/** COM-05 마이페이지. 마이에는 프로필·계정 정보만 두고 설정은 오른쪽 위 톱니에서 연다. */
@Composable
fun MyScreen(
    onSettings: () -> Unit,
    onAccountInfo: () -> Unit,
    onProfile: () -> Unit,
    onNotices: () -> Unit,
    onFaq: () -> Unit,
    onInquiry: () -> Unit,
    onApplications: () -> Unit,
    onFavorites: (() -> Unit)?,
    onReviews: (() -> Unit)?,
    onChats: () -> Unit,
    viewModel: MyViewModel = hiltViewModel(),
) {
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val loadFailed by viewModel.loadFailed.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) {
        if (profile.name.isBlank() || loadFailed) viewModel.refresh()
        onPauseOrDispose {}
    }
    MyContent(
        profile = profile,
        loadFailed = loadFailed,
        onRetry = viewModel::refresh,
        onSettings = onSettings,
        onAccountInfo = onAccountInfo,
        onProfile = onProfile,
        onNotices = onNotices,
        onFaq = onFaq,
        onInquiry = onInquiry,
        onApplications = onApplications,
        onFavorites = onFavorites,
        onReviews = onReviews,
        onChats = onChats,
    )
}

/** [MyScreen]의 UI. ViewModel 없이 [profile]만 받으므로 Preview에서 바로 그릴 수 있다. */
@Composable
internal fun MyContent(
    profile: MyProfile,
    onSettings: () -> Unit,
    onAccountInfo: () -> Unit,
    onProfile: () -> Unit,
    onNotices: () -> Unit,
    onFaq: () -> Unit,
    onInquiry: () -> Unit,
    onApplications: () -> Unit,
    onFavorites: (() -> Unit)?,
    onReviews: (() -> Unit)?,
    onChats: () -> Unit,
    loadFailed: Boolean = false,
    onRetry: () -> Unit = {},
) {
    Column(Modifier.fillMaxSize().background(Ds.colors.bg)) {
        DsTabHeader("마이") {
            DsIconButton(UiR.drawable.ic_gear, contentDescription = "설정", onClick = onSettings)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            ProfileHeader(profile, onAccountInfo)
            if (loadFailed && profile.name.isBlank()) {
                DsInfoBox(Modifier.padding(horizontal = DsSpace.gutter).padding(bottom = 16.dp)) {
                    Text("프로필 정보를 불러오지 못했어요", style = DsType.labelBold, color = Ds.colors.text)
                    Text("연결 상태를 확인한 뒤 다시 시도해 주세요.", style = DsType.caption, color = Ds.colors.textSub)
                    Box(Modifier.padding(top = 8.dp)) {
                        DsButton("다시 시도", onRetry, style = DsButtonStyle.Secondary)
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = DsSpace.gutter),
                horizontalArrangement = Arrangement.spacedBy(DsSpace.sm),
            ) {
                quickTiles(profile.role, hasFavorites = onFavorites != null, hasReviews = onReviews != null).forEach { tile ->
                    when (tile.kind) {
                        QuickTileKind.Applications -> QuickTile(UiR.drawable.ic_doc, tile.label, onApplications, Modifier.weight(1f))
                        QuickTileKind.Favorites -> QuickTile(UiR.drawable.ic_heart, tile.label, onFavorites ?: {}, Modifier.weight(1f))
                        QuickTileKind.Reviews -> QuickTile(UiR.drawable.ic_star, tile.label, onReviews ?: {}, Modifier.weight(1f))
                        QuickTileKind.Chats -> QuickTile(UiR.drawable.ic_chat, tile.label, onChats, Modifier.weight(1f))
                    }
                }
            }
            Box(Modifier.padding(top = 16.dp).fillMaxWidth().height(8.dp).background(Ds.colors.surface))
            Column(Modifier.padding(top = 4.dp)) {
                MenuRow(UiR.drawable.ic_user, "프로필 관리", onProfile)
                MenuRow(UiR.drawable.ic_mega, "공지사항", onNotices)
                MenuRow(UiR.drawable.ic_help, "자주 묻는 질문", onFaq)
                // '1:1 문의'는 운영자 문의 전용이다. 제공자와의 대화는 '채팅'으로 부른다.
                MenuRow(UiR.drawable.ic_chat, "1:1 문의", onInquiry)
            }
        }
    }
}

@Composable
private fun ProfileHeader(profile: MyProfile, onAccountInfo: () -> Unit) {
    val c = Ds.colors
    Row(
        Modifier.fillMaxWidth().padding(start = DsSpace.gutter, end = DsSpace.gutter, top = 4.dp, bottom = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        DsAvatar(profile.name.take(1), size = 60.dp, photoUrl = profile.photoUrl)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(profile.name, style = DsType.headingL, color = c.text)
                profile.role?.let { role ->
                    Box(Modifier.clip(CircleShape).background(c.pointTint).padding(horizontal = 10.dp, vertical = 4.dp)) {
                        Text(role.label, style = DsType.captionBold, color = c.pointText)
                    }
                }
            }
            val subtitle = listOfNotNull(
                profile.region.takeIf { it.isNotBlank() },
                profile.joinedAt.takeIf { it.isNotBlank() }?.let { "가입일 $it" },
            ).joinToString(" · ")
            if (subtitle.isNotBlank()) {
                Text(subtitle, style = DsType.caption, color = c.textSub)
            }
        }
        Row(
            Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(8.dp)).dsClickable(onClick = onAccountInfo).padding(start = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("계정 정보", style = DsType.captionStrong, color = c.textSub)
            DsIcon(UiR.drawable.ic_right_14, tint = c.textSub, size = 14.dp)
        }
    }
}

/** 바로가기 타일. 각각 해당 탭/화면으로 바로 이동한다. */
@Composable
private fun QuickTile(@DrawableRes icon: Int, label: String, onClick: () -> Unit, modifier: Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).background(Ds.colors.surface).dsClickable(onClick = onClick).padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        DsIcon(icon, tint = Ds.colors.text)
        Text(label, style = DsType.captionStrong, color = Ds.colors.text)
    }
}

@Composable
private fun MenuRow(@DrawableRes icon: Int, label: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).dsClickable(onClick = onClick).padding(horizontal = DsSpace.gutter, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        DsIcon(icon, tint = Ds.colors.textSub, size = 20.dp)
        Text(label, style = DsType.label, color = Ds.colors.text, modifier = Modifier.weight(1f))
        DsIcon(UiR.drawable.ic_right_16, tint = Ds.colors.lineStrong, size = 16.dp)
    }
}

// ── Preview ─────────────────────────────────────────────────
// 함수마다 Light·Dark 두 장이 나온다. 이름 옆 [ ]는 피그마 화면 이름이다.

@Composable
private fun MyPreview(profile: MyProfile = previewProfile) = PreviewTheme {
    MyContent(profile, {}, {}, {}, {}, {}, {}, {}, {}, {}, {})
}

/** [COM-05 마이페이지] */
@LightDarkPreview
@Composable
private fun MyCreatorPreview() = MyPreview()

/** 마이 - 제공자 계정 (피그마에 없음, 역할 배지 확인용) */
@LightDarkPreview
@Composable
private fun MyProviderPreview() = MyPreview(profile = previewProfile.copy(name = "김제공", role = AccountRole.PROVIDER))

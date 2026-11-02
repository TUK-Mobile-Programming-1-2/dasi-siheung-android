package com.dasisiheung.android.feature.common

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.dasisiheung.android.core.ui.Ds
import com.dasisiheung.android.core.ui.DsButton
import com.dasisiheung.android.core.ui.DsButtonStyle
import com.dasisiheung.android.core.ui.DsIconButton
import com.dasisiheung.android.core.ui.DsInfoBox
import com.dasisiheung.android.core.ui.DsRadius
import com.dasisiheung.android.core.ui.DsSegmented
import com.dasisiheung.android.core.ui.DsSelectOption
import com.dasisiheung.android.core.ui.DsTextField
import com.dasisiheung.android.core.ui.DsType
import com.dasisiheung.android.core.ui.R as UiR

// ── COM-07 통합 신고 센터 ───────────────────────────────────

/** COM-07 통합 신고 센터 (+ 입력 완료, 신고 접수 완료, 신고 전송 실패). 실패해도 입력한 내용은 남는다. */
@Composable
fun ReportScreen(onBack: () -> Unit, onMyReports: () -> Unit, viewModel: ReportViewModel = hiltViewModel()) {
    val s by viewModel.state.collectAsStateWithLifecycle()
    when (s.phase) {
        ReportPhase.Done -> {
            StatusScreen(
                topTitle = "신고하기", icon = UiR.drawable.ic_check, tone = StatusTone.Positive,
                title = "신고를 접수했어요", message = "운영팀이 내용을 확인한 뒤\n필요한 조치를 진행해요.",
                primaryLabel = "확인", onPrimary = onBack, onBack = onBack,
                secondaryLabel = "내 신고 내역 보기", onSecondary = onMyReports,
            )
            return
        }
        ReportPhase.Failed -> {
            StatusScreen(
                topTitle = "신고하기", icon = UiR.drawable.ic_close, tone = StatusTone.Negative,
                title = "신고를 보내지 못했어요", message = "입력한 내용은 그대로 남아 있어요.\n연결 상태를 확인하고 다시 시도해 주세요.",
                primaryLabel = "다시 보내기", onPrimary = viewModel::submit, onBack = viewModel::backToEditing,
                secondaryLabel = "내용 확인", onSecondary = viewModel::backToEditing,
            )
            return
        }
        else -> Unit
    }

    val target = viewModel.target
    SubScreen(
        title = "신고하기",
        onBack = onBack,
        bottomBar = { DsButton("신고 제출", enabled = s.canSubmit, onClick = viewModel::submit) },
    ) {
        Spacer(Modifier.height(16.dp))
        DsInfoBox {
            Text("신고 대상 · ${targetKindLabel(target.kind)} 번호 ${target.id}", style = DsType.caption, color = Ds.colors.textSub)
            Text(target.title, style = DsType.headingL, color = Ds.colors.text)
        }
        Spacer(Modifier.height(16.dp))
        Text("신고 사유 (필수)", style = DsType.captionStrong, color = Ds.colors.textSub)
        Spacer(Modifier.height(16.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            viewModel.reasons.forEachIndexed { i, r ->
                DsSelectOption(r.title, selected = s.reasonIndex == i, onClick = { viewModel.selectReason(i) }, description = r.description)
            }
        }
        Spacer(Modifier.height(16.dp))
        DsTextField(
            s.detail, viewModel::onDetail,
            label = "자세한 내용 (최대 1,000자)",
            placeholder = "실제와 다르거나 부적절한 내용을 적어 주세요.",
            singleLine = false,
            minHeight = 96.dp,
            helper = if (s.detail.isBlank()) "내용을 입력하면 제출할 수 있어요" else "✓ 필수 항목을 모두 입력했어요",
            helperColor = if (s.detail.isBlank()) Ds.colors.textSub else Ds.colors.text,
        )
        Spacer(Modifier.height(16.dp))
        Text("허위 신고는 운영 규정에 따라 이용이 제한될 수 있어요.", style = DsType.caption, color = Ds.colors.textSub)
        Spacer(Modifier.height(16.dp))
    }
    SubmittingOverlay(s.phase == ReportPhase.Sending)
}

private fun targetKindLabel(kind: String) = when (kind) {
    "post" -> "게시글"
    "chat" -> "채팅"
    "user" -> "사용자"
    else -> "공간"
}

// ── COM-04 전후 사진 기록 ───────────────────────────────────

/**
 * COM-04 전후 사진 기록 (+ PHOTO 저장 완료, 사진 업로드 실패).
 * [spaceName]·[period]는 신청 상세에서 넘겨받는다.
 */
@Composable
fun PhotoRecordScreen(
    spaceName: String,
    period: String,
    onBack: () -> Unit,
    onApplicationDetail: () -> Unit,
    viewModel: PhotoRecordViewModel = hiltViewModel(),
) {
    val s by viewModel.state.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(PHOTO_MAX)) { uris ->
        viewModel.add(uris.map(Uri::toString))
    }
    when (s.phase) {
        PhotoPhase.Saved -> {
            StatusScreen(
                topTitle = "사진 기록", icon = UiR.drawable.ic_check, tone = StatusTone.Positive,
                title = "사진 기록을 저장했어요", message = "이용 전후 상태를 기록했어요.\n제공자와 운영자가 확인할 수 있어요.",
                primaryLabel = "신청 상세 보기", onPrimary = onApplicationDetail, onBack = viewModel::backToEditing,
                secondaryLabel = "사진 기록으로", onSecondary = viewModel::backToEditing,
            )
            return
        }
        PhotoPhase.Failed -> {
            StatusScreen(
                topTitle = "사진 업로드", icon = UiR.drawable.ic_image, tone = StatusTone.Negative,
                title = "사진을 올리지 못했어요", message = "실패한 사진은 다시 올릴 수 있어요.\n원본 사진은 지우지 말고 다시 시도해 주세요.",
                primaryLabel = "다시 올리기", onPrimary = viewModel::save, onBack = viewModel::backToEditing,
            )
            return
        }
        else -> Unit
    }

    SubScreen(
        title = "사진 기록",
        onBack = onBack,
        bottomBar = { DsButton("사진 기록 저장", enabled = (s.before.size + s.after.size) > 0 && s.phase == PhotoPhase.Editing, onClick = viewModel::save) },
    ) {
        Spacer(Modifier.height(16.dp))
        DsInfoBox {
            Text("신청 공간", style = DsType.caption, color = Ds.colors.textSub)
            Text(spaceName, style = DsType.headingL, color = Ds.colors.text)
            Text(period, style = DsType.caption, color = Ds.colors.textSub)
        }
        Spacer(Modifier.height(16.dp))
        DsSegmented(listOf("사용 전", "사용 후 원상복구"), s.tab, viewModel::selectTab)
        Spacer(Modifier.height(16.dp))
        val items = listOf<String?>(null) + s.current
        // 3열 그리드. 높이는 행 수에 맞춰 정해 바깥 스크롤과 겹치지 않게 한다.
        val rows = (items.size + 2) / 3
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier.fillMaxWidth().height((104 * rows + 8 * (rows - 1)).dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            userScrollEnabled = false,
        ) {
            items(items) { uri ->
                if (uri == null) {
                    if (s.current.size < PHOTO_MAX) DashedAddTile(UiR.drawable.ic_plus, "${s.current.size}/$PHOTO_MAX", 104) {
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                } else {
                    PhotoThumb(uri, size = 104, onRemove = { viewModel.remove(uri) })
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Text("업로드 중인 사진은 끝나면 목록에 보여요. 실패한 사진은 다시 올릴 수 있어요.", style = DsType.caption, color = Ds.colors.textSub)
        Spacer(Modifier.height(16.dp))
        DsInfoBox {
            Text("퇴실 전 사용 후 사진을 꼭 올려 주세요", style = DsType.labelBold, color = Ds.colors.text)
            Text("원상복구 분쟁을 막기 위해 제공자와 운영자가 확인해요.", style = DsType.caption, color = Ds.colors.textSub)
        }
        Spacer(Modifier.height(16.dp))
    }
    SubmittingOverlay(s.phase == PhotoPhase.Saving)
}

/** 고른 사진 썸네일. 이미지는 화면에 들어올 때만 받는다(Coil 지연 로딩). */
@Composable
internal fun PhotoThumb(uri: String, size: Int, onRemove: () -> Unit) {
    Box(Modifier.size(size.dp).clip(RoundedCornerShape(DsRadius.sm)).background(Ds.colors.skeleton)) {
        AsyncImage(model = uri, contentDescription = "첨부한 사진", contentScale = ContentScale.Crop, modifier = Modifier.size(size.dp))
        Box(Modifier.align(Alignment.TopEnd), contentAlignment = Alignment.Center) {
            Box(Modifier.size(22.dp).clip(CircleShape).background(Ds.colors.shade))
            DsIconButton(UiR.drawable.ic_close, contentDescription = "사진 빼기", onClick = onRemove, tint = Ds.colors.onMedia, iconSize = 14.dp)
        }
    }
}

// ── COM-03 접근 권한 안내 ───────────────────────────────────

/** COM-03 접근 권한 안내. 위치 권한이 꺼져 있을 때. 권한 없이도 지역 칩·지도로 둘러볼 수 있다. */
@Composable
fun PermissionGuideScreen(onBack: () -> Unit, onBrowseWithout: () -> Unit) {
    val context = LocalContext.current
    SubScreen(
        title = "권한 설정 안내",
        onBack = onBack,
        bottomBar = {
            DsButton("설정으로 이동", onClick = { context.openAppSettings() })
            DsButton("권한 없이 둘러보기", onClick = onBrowseWithout, style = DsButtonStyle.Ghost)
        },
    ) {
        Spacer(Modifier.height(24.dp))
        Text("위치 권한이 꺼져 있어요", style = DsType.titleL, color = Ds.colors.text)
        Spacer(Modifier.height(8.dp))
        Text("가까운 공간을 찾으려면 기기 설정에서 위치 권한을 허용해 주세요.", style = DsType.body, color = Ds.colors.textSub)
        Spacer(Modifier.height(24.dp))
        DsInfoBox {
            Text("권한을 켜지 않아도 괜찮아요", style = DsType.captionStrong, color = Ds.colors.text)
            Text("지역 선택·지도 이동으로 둘러보기", style = DsType.headingL, color = Ds.colors.text)
            Text("지역 칩이나 지도를 움직여 시흥시 전역의 공간을 찾아볼 수 있어요.", style = DsType.body, color = Ds.colors.textSub)
        }
    }
}

/** 기기 설정 > 앱 > 다시, 시흥(SYS 앱 권한). 이 화면은 Android 설정 앱이라 직접 그리지 않는다. */
fun android.content.Context.openAppSettings() {
    runCatching {
        startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

// ── SYS 세션 ────────────────────────────────────────────────

/** SYS 로그인 만료(SYS-SessionExpired). */
@Composable
fun SessionExpiredScreen(onLogin: () -> Unit) {
    StatusScreen(
        topTitle = "로그인 필요", icon = UiR.drawable.ic_lock, tone = StatusTone.Positive,
        title = "로그인이 만료됐어요", message = "계정 보호를 위해 다시 로그인해 주세요.",
        primaryLabel = "다시 로그인", onPrimary = onLogin, onBack = onLogin,
    )
}

/** SYS 다른 기기 로그인(SYS-OtherDevice). 본인이 아니면 비밀번호 변경을 권한다. */
@Composable
fun OtherDeviceLoginScreen(onLogin: () -> Unit) {
    StatusScreen(
        topTitle = "로그아웃됨", icon = UiR.drawable.ic_device, tone = StatusTone.Negative,
        title = "다른 기기에서 로그인했어요",
        message = "한 계정은 한 기기에서만 쓸 수 있어서\n이 기기는 로그아웃됐어요. 본인이 아니라면\n다시 로그인한 뒤 비밀번호를 바꿔 주세요.",
        primaryLabel = "다시 로그인", onPrimary = onLogin, onBack = onLogin,
    )
}

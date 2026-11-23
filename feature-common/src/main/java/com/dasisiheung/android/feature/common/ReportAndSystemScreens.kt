package com.dasisiheung.android.feature.common

import com.dasisiheung.android.core.ui.DsSubScreen
import com.dasisiheung.android.core.ui.DsStatusScreen
import com.dasisiheung.android.core.ui.DsStatusTone
import com.dasisiheung.android.core.ui.DsToastTone
import com.dasisiheung.android.core.ui.rememberDsToastState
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
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.withPermit
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dasisiheung.android.core.data.common.RecordedPhoto
import com.dasisiheung.android.core.data.common.ReportReason
import com.dasisiheung.android.core.data.common.ReportTarget
import com.dasisiheung.android.core.ui.Ds
import com.dasisiheung.android.core.ui.DsButton
import com.dasisiheung.android.core.ui.DsButtonStyle
import com.dasisiheung.android.core.ui.DsIconButton
import com.dasisiheung.android.core.ui.DsImage
import com.dasisiheung.android.core.ui.DsInfoBox
import com.dasisiheung.android.core.ui.DsRadius
import com.dasisiheung.android.core.ui.DsPillSegmented
import com.dasisiheung.android.core.ui.DsSelectOption
import com.dasisiheung.android.core.ui.DsInputField
import com.dasisiheung.android.core.ui.DsType
import com.dasisiheung.android.core.ui.R as UiR

// ── COM-07 통합 신고 센터 ───────────────────────────────────

/** COM-07 통합 신고 센터 (+ 입력 완료, 신고 접수 완료, 신고 전송 실패). 실패해도 입력한 내용은 남는다. */
@Composable
fun ReportScreen(onBack: () -> Unit, onMyReports: () -> Unit, viewModel: ReportViewModel = hiltViewModel()) {
    val s by viewModel.state.collectAsStateWithLifecycle()
    ReportContent(
        target = viewModel.target,
        reasons = viewModel.reasons,
        s = s,
        onBack = onBack,
        onMyReports = onMyReports,
        onSelectReason = { i -> viewModel.selectReason(i) },
        onDetail = { v -> viewModel.onDetail(v) },
        onSubmit = { viewModel.submit() },
        onBackToEditing = { viewModel.backToEditing() },
    )
}

/** [ReportScreen]의 UI. 신고 대상·사유 목록·입력 상태를 받는다. */
@Composable
internal fun ReportContent(
    target: ReportTarget,
    reasons: List<ReportReason>,
    s: ReportState,
    onBack: () -> Unit,
    onMyReports: () -> Unit,
    onSelectReason: (Int) -> Unit,
    onDetail: (String) -> Unit,
    onSubmit: () -> Unit,
    onBackToEditing: () -> Unit,
) {
    when (s.phase) {
        ReportPhase.Done -> {
            DsStatusScreen(
                topTitle = "신고하기", icon = UiR.drawable.ic_check, tone = DsStatusTone.Positive,
                title = "신고를 접수했어요", message = "운영팀이 내용을 확인한 뒤\n필요한 조치를 진행해요.",
                primaryLabel = "확인", onPrimary = onBack, onBack = onBack,
                secondaryLabel = "내 신고 내역 보기", onSecondary = onMyReports,
            )
            return
        }
        ReportPhase.Failed -> {
            DsStatusScreen(
                topTitle = "신고하기", icon = UiR.drawable.ic_close, tone = DsStatusTone.Negative,
                title = "신고를 보내지 못했어요", message = "입력한 내용은 그대로 남아 있어요.\n연결 상태를 확인하고 다시 시도해 주세요.",
                primaryLabel = "다시 보내기", onPrimary = onSubmit, onBack = onBackToEditing,
                secondaryLabel = "내용 확인", onSecondary = onBackToEditing,
            )
            return
        }
        else -> Unit
    }

    DsSubScreen(
        title = "신고하기",
        onBack = onBack,
        bottomBar = { DsButton("신고 제출", enabled = s.canSubmit, onClick = onSubmit) },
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
            reasons.forEachIndexed { i, r ->
                DsSelectOption(r.title, selected = s.reasonIndex == i, onClick = { onSelectReason(i) }, description = r.description.ifBlank { null })
            }
        }
        Spacer(Modifier.height(16.dp))
        DsInputField(
            s.detail, onDetail,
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
    "comment" -> "댓글"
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
    PhotoRecordContent(
        spaceName = spaceName,
        period = period,
        s = s,
        onBack = onBack,
        onApplicationDetail = onApplicationDetail,
        onSelectTab = { i -> viewModel.selectTab(i) },
        onAddPhoto = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        onRemovePhoto = { uri -> viewModel.remove(uri) },
        onSave = { viewModel.save() },
        onBackToEditing = { viewModel.backToEditing() },
        onDeleteUploaded = viewModel::deleteUploaded,
        onConsumeError = viewModel::consumeError,
    )
}

private sealed interface PhotoGridSlot {
    data object Add : PhotoGridSlot
    data class Uploaded(val photo: RecordedPhoto) : PhotoGridSlot
    data class Local(val uri: String) : PhotoGridSlot
}

/**
 * [PhotoRecordScreen]의 UI. 사진 고르기 창(picker)은 Preview에서 열 수 없어 바깥 함수가 맡고,
 * 여기서는 [onAddPhoto]만 부른다.
 */
@Composable
internal fun PhotoRecordContent(
    spaceName: String,
    period: String,
    s: PhotoRecordState,
    onBack: () -> Unit,
    onApplicationDetail: () -> Unit,
    onSelectTab: (Int) -> Unit,
    onAddPhoto: () -> Unit,
    onRemovePhoto: (String) -> Unit,
    onSave: () -> Unit,
    onBackToEditing: () -> Unit,
    onDeleteUploaded: (Long) -> Unit = {},
    onConsumeError: () -> Unit = {},
) {
    when (s.phase) {
        PhotoPhase.Saved -> {
            DsStatusScreen(
                topTitle = "사진 기록", icon = UiR.drawable.ic_check, tone = DsStatusTone.Positive,
                title = "사진 기록을 저장했어요", message = "이용 전후 상태를 기록했어요.\n제공자와 운영자가 확인할 수 있어요.",
                primaryLabel = "신청 상세 보기", onPrimary = onApplicationDetail, onBack = onBackToEditing,
                secondaryLabel = "사진 기록으로", onSecondary = onBackToEditing,
            )
            return
        }
        PhotoPhase.Failed -> {
            DsStatusScreen(
                topTitle = "사진 업로드", icon = UiR.drawable.ic_image, tone = DsStatusTone.Negative,
                title = "사진을 올리지 못했어요",
                message = s.errorMessage ?: "실패한 사진은 다시 올릴 수 있어요.\n원본 사진은 지우지 말고 다시 시도해 주세요.",
                primaryLabel = "다시 올리기", onPrimary = onSave, onBack = onBackToEditing,
                secondaryLabel = "사진 기록으로", onSecondary = onBackToEditing,
            )
            return
        }
        else -> Unit
    }

    val toast = rememberDsToastState()
    LaunchedEffect(s.phase, s.errorMessage) {
        if (s.phase == PhotoPhase.Editing && s.errorMessage != null) {
            toast.show(s.errorMessage, DsToastTone.Error)
            onConsumeError()
        }
    }

    DsSubScreen(
        title = "사진 기록",
        onBack = onBack,
        toast = toast,
        bottomBar = { DsButton("사진 기록 저장", enabled = (s.before.size + s.after.size) > 0 && s.phase == PhotoPhase.Editing, onClick = onSave) },
    ) {
        Spacer(Modifier.height(16.dp))
        DsInfoBox {
            Text("신청 공간", style = DsType.caption, color = Ds.colors.textSub)
            Text(spaceName, style = DsType.headingL, color = Ds.colors.text)
            Text(period, style = DsType.caption, color = Ds.colors.textSub)
        }
        Spacer(Modifier.height(16.dp))
        DsPillSegmented(listOf("사용 전", "사용 후 원상복구"), s.tab, onSelectTab)
        Spacer(Modifier.height(16.dp))
        val gridItems = buildList {
            if (s.currentTotalCount < PHOTO_MAX) add(PhotoGridSlot.Add)
            s.currentUploaded.forEach { add(PhotoGridSlot.Uploaded(it)) }
            s.current.forEach { add(PhotoGridSlot.Local(it)) }
        }
        // 3열 그리드. 높이는 행 수에 맞춰 정해 바깥 스크롤과 겹치지 않게 한다.
        val rows = ((gridItems.size + 2) / 3).coerceAtLeast(1)
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier.fillMaxWidth().height((104 * rows + 8 * (rows - 1)).dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            userScrollEnabled = false,
        ) {
            items(gridItems) { slot ->
                when (slot) {
                    PhotoGridSlot.Add -> DashedAddTile(UiR.drawable.ic_plus, "${s.currentTotalCount}/$PHOTO_MAX", 104) {
                        onAddPhoto()
                    }
                    is PhotoGridSlot.Uploaded -> UploadedPhotoThumb(slot.photo, size = 104, onDelete = { onDeleteUploaded(slot.photo.id) })
                    is PhotoGridSlot.Local -> PhotoThumb(slot.uri, size = 104, onRemove = { onRemovePhoto(slot.uri) })
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Text("업로드 중인 사진은 끝나면 목록에 보여요. 실패한 사진은 다시 올릴 수 있어요.", style = DsType.caption, color = Ds.colors.textSub)
        Spacer(Modifier.height(16.dp))
        DsInfoBox {
            Text("퇴실 전 사용 후 사진을 꼭 올려 주세요", style = DsType.labelBold, color = Ds.colors.text)
            Text("원상복구 분쟁을 막기 위해 제공자와 운영자가 확인해요.", style = DsType.caption, color = Ds.colors.textSub)
            Text("이용 전 사진은 시작 하루 전~종료일, 이용 후 사진은 시작일~종료 7일 뒤까지 올릴 수 있어요.", style = DsType.caption, color = Ds.colors.textSub)
        }
        Spacer(Modifier.height(16.dp))
    }
    SubmittingOverlay(s.phase == PhotoPhase.Saving)
}

/** 이미 서버에 저장된 사진 썸네일. 서명 URL을 그대로 렌더링하고 삭제 버튼을 제공한다. */
@Composable
private fun UploadedPhotoThumb(photo: RecordedPhoto, size: Int, onDelete: () -> Unit) {
    Box(Modifier.size(size.dp).clip(RoundedCornerShape(DsRadius.sm)).background(Ds.colors.skeleton)) {
        DsImage(photo.url, Modifier.fillMaxSize(), contentDescription = "저장된 활동 사진", corner = DsRadius.sm)
        Box(
            Modifier.align(Alignment.BottomStart).padding(4.dp)
                .clip(RoundedCornerShape(6.dp)).background(Ds.colors.shade).padding(horizontal = 6.dp, vertical = 2.dp),
        ) {
            Text("저장됨", style = DsType.caption, color = Ds.colors.onMedia)
        }
        Box(Modifier.align(Alignment.TopEnd), contentAlignment = Alignment.Center) {
            Box(Modifier.size(22.dp).clip(CircleShape).background(Ds.colors.shade))
            DsIconButton(UiR.drawable.ic_close, contentDescription = "저장된 사진 삭제", onClick = onDelete, tint = Ds.colors.onMedia, iconSize = 14.dp)
        }
    }
}

/** 고른 사진 썸네일. 이미지는 화면에 들어올 때만 받는다(Coil 지연 로딩). */
@Composable
internal fun PhotoThumb(uri: String, size: Int, onRemove: () -> Unit) {
    Box(Modifier.size(size.dp).clip(RoundedCornerShape(DsRadius.sm)).background(Ds.colors.skeleton)) {
        PickedPhoto(uri, size)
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
    DsSubScreen(
        title = "권한 설정 안내",
        onBack = onBack,
        bottomBar = {
            DsButton("설정으로 이동", onClick = { context.openAppSettings() })
            DsButton("권한 없이 둘러보기", onClick = onBrowseWithout, style = DsButtonStyle.Ghost)
        },
    ) {
        Spacer(Modifier.height(24.dp))
        Text("앱에서 사용하는 접근 권한", style = DsType.titleL, color = Ds.colors.text)
        Spacer(Modifier.height(8.dp))
        Text("다시, 시흥은 꼭 필요한 선택 권한만 요청해요. 기기 설정에서 언제든 바꿀 수 있어요.", style = DsType.body, color = Ds.colors.textSub)
        Spacer(Modifier.height(20.dp))
        DsInfoBox {
            Text("위치 (선택)", style = DsType.labelBold, color = Ds.colors.text)
            Text("내 주변 빈 상가를 지도에 표시할 때 사용해요. 켜지 않아도 지역 칩과 지도 이동으로 시흥시 공간을 찾아볼 수 있어요.", style = DsType.body, color = Ds.colors.textSub)
        }
        Spacer(Modifier.height(12.dp))
        DsInfoBox {
            Text("알림 (선택)", style = DsType.labelBold, color = Ds.colors.text)
            Text("새 채팅 메시지, 이용 신청·협상, 문의 답변 알림을 받을 때 사용해요.", style = DsType.body, color = Ds.colors.textSub)
        }
        Spacer(Modifier.height(12.dp))
        DsInfoBox {
            Text("사진·파일 (전체 보관함 권한 없음)", style = DsType.labelBold, color = Ds.colors.text)
            Text("전체 갤러리 접근 권한을 요청하지 않아요. 프로필, 문의, 커뮤니티 글쓰기, 증빙 첨부 시 시스템 선택기에서 고른 항목만 불러와요.", style = DsType.body, color = Ds.colors.textSub)
        }
        Spacer(Modifier.height(16.dp))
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
    DsStatusScreen(
        topTitle = "로그인 필요", icon = UiR.drawable.ic_lock, tone = DsStatusTone.Positive,
        title = "로그인이 만료됐어요", message = "계정 보호를 위해 다시 로그인해 주세요.",
        primaryLabel = "다시 로그인", onPrimary = onLogin, onBack = onLogin,
    )
}

/** SYS 다른 기기 로그인(SYS-OtherDevice). 본인이 아니면 비밀번호 변경을 권한다. */
@Composable
fun OtherDeviceLoginScreen(onLogin: () -> Unit) {
    DsStatusScreen(
        topTitle = "로그아웃됨", icon = UiR.drawable.ic_device, tone = DsStatusTone.Negative,
        title = "다른 기기에서 로그인했어요",
        message = "한 계정은 한 기기에서만 쓸 수 있어서\n이 기기는 로그아웃됐어요. 본인이 아니라면\n다시 로그인한 뒤 비밀번호를 바꿔 주세요.",
        primaryLabel = "다시 로그인", onPrimary = onLogin, onBack = onLogin,
    )
}

// ── Preview ─────────────────────────────────────────────────
// 함수마다 Light·Dark 두 장이 나온다. 이름 옆 [ ]는 피그마 화면 이름이다.

@Composable
private fun ReportPreview(s: ReportState) = PreviewTheme {
    ReportContent(
        target = previewReportTarget,
        reasons = previewReportReasons,
        s = s,
        onBack = {}, onMyReports = {}, onSelectReason = {}, onDetail = {}, onSubmit = {}, onBackToEditing = {},
    )
}

/** [COM-07 통합 신고 센터] */
@LightDarkPreview
@Composable
private fun ReportEmptyPreview() = ReportPreview(ReportState())

/** [REPORT 신고 내용 입력 완료] */
@LightDarkPreview
@Composable
private fun ReportFilledPreview() = ReportPreview(ReportState(reasonIndex = 0, detail = "사진에 있는 프로젝터가 실제로는 없었어요."))

/** [REPORT 신고 접수 완료] */
@LightDarkPreview
@Composable
private fun ReportDonePreview() = ReportPreview(ReportState(phase = ReportPhase.Done))

/** [REPORT 신고 전송 실패] */
@LightDarkPreview
@Composable
private fun ReportFailedPreview() = ReportPreview(ReportState(phase = ReportPhase.Failed))

@Composable
private fun PhotoRecordPreview(s: PhotoRecordState) = PreviewTheme {
    PhotoRecordContent(
        spaceName = "배곧 아브뉴프랑 팝업A",
        period = "2026.11.07(토) ~ 11.08(일)",
        s = s,
        onBack = {}, onApplicationDetail = {}, onSelectTab = {}, onAddPhoto = {},
        onRemovePhoto = {}, onSave = {}, onBackToEditing = {},
    )
}

/** [COM-04 전후 사진 기록] Preview에서는 실제 사진을 불러오지 않아 썸네일 자리가 회색 칸으로 보인다. */
@LightDarkPreview
@Composable
private fun PhotoRecordFilledPreview() =
    PhotoRecordPreview(PhotoRecordState(before = listOf("preview://1", "preview://2", "preview://3")))

/** 사진 기록 - 사진 없음 (피그마에 없음) */
@LightDarkPreview
@Composable
private fun PhotoRecordEmptyPreview() = PhotoRecordPreview(PhotoRecordState())

/** [PHOTO 사진 기록 저장 완료] */
@LightDarkPreview
@Composable
private fun PhotoRecordSavedPreview() = PhotoRecordPreview(PhotoRecordState(phase = PhotoPhase.Saved))

/** [PHOTO 사진 업로드 실패] */
@LightDarkPreview
@Composable
private fun PhotoRecordFailedPreview() = PhotoRecordPreview(PhotoRecordState(phase = PhotoPhase.Failed))

/** [COM-03 접근 권한 안내] */
@LightDarkPreview
@Composable
private fun PermissionGuidePreview() = PreviewTheme { PermissionGuideScreen(onBack = {}, onBrowseWithout = {}) }

/** [SYS 로그인 만료] */
@LightDarkPreview
@Composable
private fun SessionExpiredPreview() = PreviewTheme { SessionExpiredScreen(onLogin = {}) }

/** [SYS 다른 기기 로그인] */
@LightDarkPreview
@Composable
private fun OtherDeviceLoginPreview() = PreviewTheme { OtherDeviceLoginScreen(onLogin = {}) }

/** At most this many thumbnails are decoded at the same time (a tab can hold ten photos). */
private val decodeGate = kotlinx.coroutines.sync.Semaphore(2)

/**
 * Decodes a picked-photo URI within the [thumbnailSampleSize] budget on the IO dispatcher. Returns null for an
 * unreadable URI or invalid bounds. Cancellation is checked between the stream steps and never swallowed.
 */
private suspend fun decodeThumbnail(context: android.content.Context, uri: String, px: Int): android.graphics.Bitmap? = decodeGate.withPermit {
    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        try {
            val target = android.net.Uri.parse(uri)
            val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(target)?.use { android.graphics.BitmapFactory.decodeStream(it, null, bounds) }
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            val sample = thumbnailSampleSize(bounds.outWidth, bounds.outHeight, px) ?: return@withContext null
            val options = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            val bitmap = context.contentResolver.openInputStream(target)?.use { android.graphics.BitmapFactory.decodeStream(it, null, options) }
            // Verify what the decoder really produced before it is retained or shown; an over-budget bitmap is dropped.
            if (bitmap != null && !decodedWithinBudget(bitmap.width, bitmap.height)) { bitmap.recycle(); return@withContext null }
            bitmap
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        } catch (_: OutOfMemoryError) {
            null
        }
    }
}

@Composable
private fun PickedPhoto(uri: String, sizeDp: Int) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val px = with(androidx.compose.ui.platform.LocalDensity.current) { sizeDp.dp.roundToPx() }
    val bitmap by androidx.compose.runtime.produceState<android.graphics.Bitmap?>(null, uri, px) {
        value = decodeThumbnail(context, uri, px)
    }
    bitmap?.let {
        androidx.compose.foundation.Image(
            it.asImageBitmap(), contentDescription = "첨부한 사진", contentScale = ContentScale.Crop, modifier = Modifier.size(sizeDp.dp),
        )
    }
}

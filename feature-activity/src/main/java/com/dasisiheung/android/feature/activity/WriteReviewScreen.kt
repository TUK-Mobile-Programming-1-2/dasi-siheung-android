package com.dasisiheung.android.feature.activity

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dasisiheung.android.core.data.LoadState
import com.dasisiheung.android.core.data.activity.ReviewDraft
import com.dasisiheung.android.core.data.activity.ReviewPhoto
import com.dasisiheung.android.core.data.activity.ReviewRules
import com.dasisiheung.android.core.data.activity.isLocalReviewPhotoUri
import com.dasisiheung.android.core.data.activity.isRemoteReviewPhotoUrl
import com.dasisiheung.android.core.data.explore.Application
import com.dasisiheung.android.core.ui.Ds
import com.dasisiheung.android.core.ui.DsButton
import com.dasisiheung.android.core.ui.DsIcon
import com.dasisiheung.android.core.ui.DsIconButton
import com.dasisiheung.android.core.ui.DsImage
import com.dasisiheung.android.core.ui.DsRadius
import com.dasisiheung.android.core.ui.DsSkeleton
import com.dasisiheung.android.core.ui.DsErrorState
import com.dasisiheung.android.core.ui.DsStatusScreen
import com.dasisiheung.android.core.ui.DsStatusTone
import com.dasisiheung.android.core.ui.DsSubScreen
import com.dasisiheung.android.core.ui.DsSubmittingOverlay
import com.dasisiheung.android.core.ui.DsInputField
import com.dasisiheung.android.core.ui.DsType
import com.dasisiheung.android.core.ui.LightDarkPreview
import com.dasisiheung.android.core.ui.PreviewTheme
import com.dasisiheung.android.core.ui.dsClickable
import com.dasisiheung.android.core.ui.dsLoadingSemantics
import com.dasisiheung.android.core.ui.R as UiR
import java.text.NumberFormat
import java.util.Locale

/*
 * ACT-02 후기 쓰기. Figma 화면:
 * - ACT-02 후기 쓰기(빈 상태, '후기 등록' 비활성) · ACT-02 후기 입력 완료(별점 + 10자 이상)
 * - REVIEW 후기 등록 완료 · REVIEW 후기 등록 실패(입력한 내용은 그대로 남는다)
 * 내 후기(ACT-04)의 '수정'도 같은 화면을 쓴다(제목만 '후기 수정').
 */

/** 후기 쓰기 밖으로 나가는 길. */
data class WriteReviewActions(
    val onBack: () -> Unit,
    /** 등록 완료 '이용 후기 보기': 그 공간의 이용 후기(03 USR-08). */
    val onSpaceReviews: (spaceId: String) -> Unit,
    /** 등록 완료 '신청 내역 보기': 내 활동 > 신청 내역. */
    val onApplications: () -> Unit,
)

/** 화면 안에서 상태를 바꾸는 동작(ViewModel로 간다). */
internal data class WriteReviewHandlers(
    val onRating: (Int) -> Unit,
    val onText: (String) -> Unit,
    val onAddPhoto: () -> Unit,
    val onRemovePhoto: (String) -> Unit,
    val onImportRecorded: () -> Unit,
    val onSubmit: () -> Unit,
    val onBackToEditing: () -> Unit,
    val onRetryApplication: (() -> Unit)? = null,
)

@Composable
fun WriteReviewScreen(actions: WriteReviewActions, viewModel: WriteReviewViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(ReviewRules.PHOTO_MAX)) { uris ->
        viewModel.addPhotos(uris.map(Uri::toString))
    }
    WriteReviewContent(
        s = state,
        actions = actions,
        h = WriteReviewHandlers(
            onRating = { viewModel.setRating(it) },
            onText = { viewModel.setText(it) },
            onAddPhoto = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            onRemovePhoto = { viewModel.removePhoto(it) },
            onImportRecorded = { viewModel.importRecordedPhotos() },
            onSubmit = viewModel::submit,
            onBackToEditing = { viewModel.backToEditing() },
            onRetryApplication = viewModel::retryApplication,
        ),
    )
}

/** 별점 문구(5점 · 아주 좋았어요). */
private val ratingWords = mapOf(1 to "별로였어요", 2 to "아쉬웠어요", 3 to "보통이에요", 4 to "좋았어요", 5 to "아주 좋았어요")

private val count = NumberFormat.getIntegerInstance(Locale.KOREA)

@Composable
internal fun WriteReviewContent(s: WriteReviewState, actions: WriteReviewActions, h: WriteReviewHandlers) {
    val app = (s.application as? LoadState.Loaded)?.data
    when (s.phase) {
        // REVIEW 후기 등록 완료
        ReviewPhase.Done -> {
            DsStatusScreen(
                topTitle = "후기 등록", icon = UiR.drawable.ic_check, tone = DsStatusTone.Positive,
                title = if (s.isEdit) "후기를 수정했어요" else "후기를 등록했어요",
                message = "남겨 주신 경험이 다음 창작자의\n공간 선택에 도움이 돼요.",
                primaryLabel = "이용 후기 보기", onPrimary = { app?.let { actions.onSpaceReviews(it.spaceId) } },
                onBack = actions.onBack,
                secondaryLabel = "신청 내역 보기", onSecondary = actions.onApplications,
            )
            return
        }
        // REVIEW 후기 등록 실패: 뒤로·'후기 수정하기'는 작성 화면으로 돌아간다(입력 내용 유지).
        ReviewPhase.Failed -> {
            BackHandler(onBack = h.onBackToEditing)
            DsStatusScreen(
                topTitle = "후기 등록", icon = UiR.drawable.ic_wifi_off, tone = DsStatusTone.Negative,
                title = "후기를 등록하지 못했어요",
                message = "입력한 내용은 그대로 남아 있어요.\n연결 상태를 확인하고 다시 시도해 주세요.",
                primaryLabel = "다시 등록하기", onPrimary = h.onSubmit, onBack = h.onBackToEditing,
                secondaryLabel = "후기 수정하기", onSecondary = h.onBackToEditing,
            )
            return
        }
        else -> Unit
    }

    val d = s.draft
    Box(Modifier.fillMaxSize()) {
        DsSubScreen(
            title = if (s.isEdit) "후기 수정" else "후기 쓰기",
            onBack = actions.onBack,
            bottomBar = {
                DsButton(
                    if (s.isEdit) "수정 완료" else "후기 등록",
                    h.onSubmit,
                    enabled = d.canSubmit && app != null && (!s.isEdit || s.existingReview is LoadState.Loaded),
                )
                Text(
                    if (d.canSubmit) "이용 완료 확인 · 바로 등록할 수 있어요" else "별점과 10자 이상 후기를 써 주세요",
                    style = DsType.caption, color = Ds.colors.textSub, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
                )
            },
        ) {
            if (s.application == LoadState.Failed || (s.isEdit && s.existingReview == LoadState.Failed)) {
                DsErrorState(
                    title = "이용 정보를 불러오지 못했어요",
                    message = "연결 상태를 확인하고 다시 시도해 주세요.",
                    onRetry = h.onRetryApplication,
                )
            } else {
                Spacer(Modifier.height(8.dp))
                SpaceBox(app, loading = s.application == LoadState.Skeleton)
                Spacer(Modifier.height(20.dp))
                RatingPicker(d.rating, h.onRating)
                Spacer(Modifier.height(20.dp))
                DsInputField(
                    value = d.text,
                    onValueChange = h.onText,
                    label = "후기 (필수)",
                    placeholder = "설비, 채광, 주변 유동 인구처럼 다음 창작자에게 도움이 될 이야기를 들려주세요.",
                    singleLine = false,
                    minHeight = 120.dp,
                )
                Spacer(Modifier.height(6.dp))
                val n = count.format(d.text.length)
                val max = count.format(ReviewRules.MAX_LENGTH)
                Text(
                    if (d.text.trim().length >= ReviewRules.MIN_LENGTH) "✓ $n / ${max}자" else "$n / ${max}자 · ${ReviewRules.MIN_LENGTH}자 이상",
                    style = DsType.caption,
                    color = if (d.text.trim().length >= ReviewRules.MIN_LENGTH) Ds.colors.text else Ds.colors.textSub,
                    textAlign = TextAlign.End,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(20.dp))
                PhotoSection(d, s.recordedPhotoCount, h)
                Spacer(Modifier.height(20.dp))
                // tips
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(DsRadius.sm)).background(Ds.colors.surface)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text("이런 내용이 특히 도움돼요", style = DsType.captionStrong, color = Ds.colors.text)
                    Text("실제 크기와 동선, 테이블 배치 · 채광·소음·주차 · 제공자 응대", style = DsType.caption, color = Ds.colors.textSub)
                }
                Spacer(Modifier.height(16.dp))
            }
        }
        DsSubmittingOverlay(s.phase == ReviewPhase.Submitting)
    }
}

/** space: 이용 완료 확인됨 + 공간 이름 + 이용일. */
@Composable
private fun SpaceBox(app: Application?, loading: Boolean) {
    val c = Ds.colors
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(DsRadius.card)).background(c.surface)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .then(if (app == null) Modifier.dsLoadingSemantics() else Modifier),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        when {
            app != null -> {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    DsIcon(UiR.drawable.ic_shield, tint = c.text, size = 16.dp)
                    Text("이용 완료 확인됨", style = DsType.captionStrong, color = c.text)
                }
                Text(app.spaceName, style = DsType.heading, color = c.text)
                Text("${app.start.ymd()} · ${app.days}일 이용", style = DsType.caption, color = c.textSub)
            }
            loading -> {
                DsSkeleton(Modifier.width(100.dp).height(12.dp))
                DsSkeleton(Modifier.fillMaxWidth(0.7f).height(16.dp))
                DsSkeleton(Modifier.width(120.dp).height(12.dp))
            }
            else -> Spacer(Modifier.height(64.dp))
        }
    }
}

/** rating: '공간은 어떠셨나요?' + 별 5개(각 48 터치, 아이콘 32) + 별점 문구. */
@Composable
private fun RatingPicker(rating: Int, onRating: (Int) -> Unit) {
    val c = Ds.colors
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("공간은 어떠셨나요?", style = DsType.title, color = c.text, textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() })
        Row {
            (1..5).forEach { i ->
                Box(
                    Modifier.size(48.dp).clip(CircleShape)
                        .selectable(selected = rating == i, onClick = { onRating(i) }, role = Role.RadioButton)
                        .semantics { contentDescription = "별 ${i}점" },
                    contentAlignment = Alignment.Center,
                ) {
                    DsIcon(if (i <= rating) UiR.drawable.ic_star_fill else UiR.drawable.ic_star, tint = if (i <= rating) c.star else c.line, size = 32.dp)
                }
            }
        }
        Text(
            if (rating > 0) "${rating}점 · ${ratingWords[rating]}" else "별점을 골라 주세요",
            style = DsType.label, color = if (rating > 0) c.text else c.textSub,
        )
    }
}

/** photos: 사진 추가(점선 80) + 전후 사진 기록에서 불러오기 + 고른 사진. */
@Composable
private fun PhotoSection(d: ReviewDraft, recordedCount: Int?, h: WriteReviewHandlers) {
    val c = Ds.colors
    val full = d.photos.size >= ReviewRules.PHOTO_MAX
    Text("사진 (선택, 최대 ${ReviewRules.PHOTO_MAX}장)", style = DsType.label, color = c.text)
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AddPhotoTile("${d.photos.size}/${ReviewRules.PHOTO_MAX}", enabled = !full, onClick = h.onAddPhoto)
        val canImport = !full && (recordedCount ?: 0) > 0
        Row(
            Modifier.weight(1f).height(80.dp).clip(RoundedCornerShape(DsRadius.sm)).background(c.surface)
                .dsClickable(enabled = canImport, onClick = h.onImportRecorded)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            DsIcon(UiR.drawable.ic_image, tint = c.text, size = 22.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("전후 사진 기록에서 불러오기", style = DsType.captionStrong, color = c.text)
                Text(
                    when {
                        recordedCount == null -> "사진 기록을 확인하는 중"
                        recordedCount == 0 -> "등록한 사진이 없어요"
                        else -> "등록한 사진 ${recordedCount}장"
                    },
                    style = DsType.caption, color = c.textSub,
                )
            }
        }
    }
    val photos = d.photoItems
    if (photos.isNotEmpty()) {
        Spacer(Modifier.height(8.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            photos.forEachIndexed { i, photo ->
                val description = "첨부한 사진 ${i + 1}/${photos.size}"
                when (photo) {
                    is ReviewPhoto.Existing -> ExistingPhotoThumb(photo, description) { h.onRemovePhoto(photo.uri) }
                    is ReviewPhoto.Local -> LocalPhotoThumb(photo, description) { h.onRemovePhoto(photo.uri) }
                }
            }
        }
    }
}

/** photo · add: 점선(1.5, color/line) 80 칸 + 카메라 + 'n/5'. */
@Composable
private fun AddPhotoTile(label: String, enabled: Boolean, onClick: () -> Unit) {
    val line = Ds.colors.line
    Column(
        Modifier.size(80.dp).clip(RoundedCornerShape(DsRadius.sm))
            .drawBehind {
                val w = 1.5.dp.toPx()
                drawRoundRect(
                    color = line,
                    topLeft = androidx.compose.ui.geometry.Offset(w / 2, w / 2),
                    size = androidx.compose.ui.geometry.Size(size.width - w, size.height - w),
                    style = Stroke(width = w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))),
                    cornerRadius = CornerRadius(DsRadius.sm.toPx()),
                )
            }
            .dsClickable(enabled = enabled, onClickLabel = "사진 추가", onClick = onClick)
            .semantics { contentDescription = "사진 추가, $label" },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        DsIcon(UiR.drawable.ic_camera, tint = Ds.colors.textSub, size = 22.dp)
        Spacer(Modifier.height(4.dp))
        Text(label, style = DsType.caption, color = Ds.colors.textSub)
    }
}

internal fun ReviewPhoto.renderModel(): String? = when (this) {
    is ReviewPhoto.Existing -> uri.takeIf { it.isRemoteReviewPhotoUrl() || it.isLocalReviewPhotoUri() }
    is ReviewPhoto.Local -> uri.takeIf { it.isLocalReviewPhotoUri() }
}

/** 기존에 올린 후기 사진(80). 유효한 주소는 Coil로 불러오고, 없거나 실패하면 DsImage 자리표시자를 보인다. */
@Composable
private fun ExistingPhotoThumb(photo: ReviewPhoto.Existing, description: String, onRemove: () -> Unit) {
    ReviewPhotoThumb(model = photo.renderModel(), description = description, onRemove = onRemove)
}

/** 새로 고른 로컬 후기 사진(80). */
@Composable
private fun LocalPhotoThumb(photo: ReviewPhoto.Local, description: String, onRemove: () -> Unit) {
    ReviewPhotoThumb(model = photo.renderModel(), description = description, onRemove = onRemove)
}

/** 고른 사진(80). 받기 전/없음은 DsImage가 처리하고, 오른쪽 위 × 로 뺀다. */
@Composable
private fun ReviewPhotoThumb(model: String?, description: String, onRemove: () -> Unit) {
    Box(Modifier.size(80.dp).clip(RoundedCornerShape(DsRadius.sm))) {
        DsImage(model, Modifier.fillMaxSize(), contentDescription = description, corner = DsRadius.sm)
        Box(Modifier.align(Alignment.TopEnd), contentAlignment = Alignment.Center) {
            Box(Modifier.size(22.dp).clip(CircleShape).background(Ds.colors.shade))
            DsIconButton(UiR.drawable.ic_close, contentDescription = "사진 빼기", onClick = onRemove, tint = Ds.colors.onMedia, iconSize = 14.dp)
        }
    }
}

// ── Preview ─────────────────────────────────────────────────
// 함수마다 Light·Dark 두 장이 나온다. 이름 옆 [ ]는 피그마 화면 이름이다.

private val previewWriteActions = WriteReviewActions({}, {}, {})
private val previewWriteHandlers = WriteReviewHandlers({}, {}, {}, {}, {}, {}, {})

/** Figma ACT-02의 이용: 정왕역 인근 공방 갤러리 · 2026.10.10 · 1일 이용. */
private val previewReviewApp = previewCompletedApp.copy(
    start = java.time.LocalDate.of(2026, 10, 10), end = java.time.LocalDate.of(2026, 10, 10),
)

private val previewWriteState = WriteReviewState(
    application = LoadState.Loaded(previewReviewApp),
    draft = ReviewDraft(applicationId = previewReviewApp.id),
    recordedPhotoCount = 6,
)

private val previewFilledDraft = ReviewDraft(
    applicationId = previewReviewApp.id,
    rating = 5,
    text = "조명이 좋고 공간이 넓어서 팝업 전시를 편하게 진행했어요. 제공자 안내도 친절했어요.",
)

@Composable
private fun WritePreview(s: WriteReviewState) = PreviewTheme { WriteReviewContent(s, previewWriteActions, previewWriteHandlers) }

/** [ACT-02 후기 쓰기] */
@LightDarkPreview
@Composable
private fun WriteReviewEmptyPreview() = WritePreview(previewWriteState)

/** [ACT-02 후기 입력 완료] */
@LightDarkPreview
@Composable
private fun WriteReviewFilledPreview() = WritePreview(previewWriteState.copy(draft = previewFilledDraft))

/** [REVIEW 후기 등록 완료] */
@LightDarkPreview
@Composable
private fun WriteReviewDonePreview() = WritePreview(previewWriteState.copy(draft = previewFilledDraft, phase = ReviewPhase.Done))

/** [REVIEW 후기 등록 실패] */
@LightDarkPreview
@Composable
private fun WriteReviewFailedPreview() = WritePreview(previewWriteState.copy(draft = previewFilledDraft, phase = ReviewPhase.Failed))

/** 후기 쓰기 - 등록 중 스피너 (피그마에 없음) */
@LightDarkPreview
@Composable
private fun WriteReviewSubmittingPreview() = WritePreview(previewWriteState.copy(draft = previewFilledDraft, phase = ReviewPhase.Submitting))

/** 후기 쓰기 - 사진을 고른 상태 (피그마에 없음) */
@LightDarkPreview
@Composable
private fun WriteReviewPhotosPreview() = WritePreview(
    previewWriteState.copy(draft = previewFilledDraft.copy(photos = listOf("preview://1", "preview://2", "preview://3"))),
)

/** 후기 수정 - 내 후기 '수정'으로 들어온 상태 (피그마에 없음) */
@LightDarkPreview
@Composable
private fun WriteReviewEditPreview() = WritePreview(previewWriteState.copy(draft = previewFilledDraft.copy(reviewId = "mr1"), isEdit = true))

/** 후기 쓰기 - 이용 정보 불러오는 중 (피그마에 없음) */
@LightDarkPreview
@Composable
private fun WriteReviewLoadingPreview() = WritePreview(previewWriteState.copy(application = LoadState.Skeleton))

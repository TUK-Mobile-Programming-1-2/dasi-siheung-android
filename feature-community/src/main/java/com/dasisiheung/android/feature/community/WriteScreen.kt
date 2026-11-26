package com.dasisiheung.android.feature.community

import android.content.ClipData
import android.content.ClipboardManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.dasisiheung.android.core.data.LoadState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.dasisiheung.android.core.data.community.PostCategory
import com.dasisiheung.android.core.data.community.PostDraft
import com.dasisiheung.android.core.ui.Ds
import com.dasisiheung.android.core.ui.DsButton
import com.dasisiheung.android.core.ui.DsChip
import com.dasisiheung.android.core.ui.DsDialog
import com.dasisiheung.android.core.ui.DsIcon
import com.dasisiheung.android.core.ui.DsIconButton
import com.dasisiheung.android.core.ui.DsRadius
import com.dasisiheung.android.core.ui.DsPillSegmented
import com.dasisiheung.android.core.ui.DsStatusScreen
import com.dasisiheung.android.core.ui.DsStatusTone
import com.dasisiheung.android.core.ui.DsSubScreen
import com.dasisiheung.android.core.ui.DsSubmittingOverlay
import com.dasisiheung.android.core.ui.DsInputField
import com.dasisiheung.android.core.ui.DsType
import com.dasisiheung.android.core.ui.LightDarkPreview
import com.dasisiheung.android.core.ui.PreviewTheme
import com.dasisiheung.android.core.ui.WonVisualTransformation
import com.dasisiheung.android.core.ui.dsClickable
import java.text.NumberFormat
import java.util.Locale
import com.dasisiheung.android.core.ui.R as UiR

/** 글쓰기에서 나가는 길. */
data class WriteActions(
    val onBack: () -> Unit,
    /** 올리기(수정)가 끝나면 그 글 번호와 함께 부른다. */
    val onPosted: (postId: String) -> Unit,
    val onViewSavedPost: (postId: String) -> Unit = onPosted,
)

/**
 * COMM-03 글쓰기 (+ 글쓰기 입력 완료, POST 작성 취소 확인, POST 게시글 등록 실패).
 * 내 글 메뉴 > 수정하기도 같은 화면을 쓴다(값을 채워 연다). 하단 고정 버튼이 있어 탭바를 숨긴다.
 */
@Composable
fun WriteScreen(actions: WriteActions, viewModel: WriteViewModel = hiltViewModel()) {
    val draft by viewModel.draft.collectAsStateWithLifecycle()
    val phase by viewModel.phase.collectAsStateWithLifecycle()
    val editLoad by viewModel.editLoad.collectAsStateWithLifecycle()
    // 사진 첨부(최대 5장). 시스템 사진 선택기를 쓰므로 저장소 권한이 필요 없다.
    val remaining = (PostDraft.PHOTO_MAX - draft.photoCount).coerceAtLeast(2)
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(remaining)) { uris ->
        if (uris.isNotEmpty()) viewModel.update { d -> d.copy(photos = d.photos + uris.map { it.toString() }) }
    }
    WriteContent(
        draft = draft, phase = phase, isEdit = viewModel.isEdit,
        onChange = viewModel::update,
        onSubmit = { viewModel.submit(actions.onPosted) },
        onBack = actions.onBack,
        needsLeaveConfirm = { viewModel.needsLeaveConfirm },
        onAddPhoto = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        onBackToEditing = viewModel::backToEditing,
        editLoad = editLoad, onRetryOriginal = viewModel::reloadOriginal,
        onViewSavedPost = actions.onViewSavedPost,
    )
}

@Composable
internal fun WriteContent(
    draft: PostDraft,
    phase: SubmitPhase,
    isEdit: Boolean,
    onChange: ((PostDraft) -> PostDraft) -> Unit,
    onSubmit: () -> Unit,
    onBack: () -> Unit,
    needsLeaveConfirm: () -> Boolean,
    onAddPhoto: () -> Unit,
    onBackToEditing: () -> Unit,
    initialLeaveDialog: Boolean = false,
    editLoad: LoadState<Unit> = LoadState.Loaded(Unit),
    onRetryOriginal: () -> Unit = {},
    onViewSavedPost: (String) -> Unit = {},
) {
    var leaveDialog by rememberSaveable { mutableStateOf(initialLeaveDialog) }

    if (editLoad == LoadState.Failed) {
        BackHandler(onBack = onBack)
        DsStatusScreen(
            topTitle = "게시글 수정", icon = UiR.drawable.ic_wifi_off, tone = DsStatusTone.Negative,
            title = "게시글을 불러오지 못했어요", message = "연결을 확인하고 다시 시도해 주세요.",
            primaryLabel = "다시 시도", onPrimary = onRetryOriginal, onBack = onBack,
        )
        return
    }

    if (phase == SubmitPhase.CreationUnconfirmed || phase == SubmitPhase.PhotosUnconfirmed) {
        val clipboard = LocalContext.current.getSystemService(ClipboardManager::class.java)
        var copied by rememberSaveable { mutableStateOf(false) }
        val savedId = draft.savedWrite?.post?.id
        val open = { if (savedId == null) onBack() else onViewSavedPost(savedId) }
        BackHandler(onBack = onBack)
        DsStatusScreen(
            topTitle = if (isEdit) "게시글 수정" else "게시글 등록",
            icon = UiR.drawable.ic_wifi_off, tone = DsStatusTone.Neutral,
            title = if (savedId == null) "등록 결과를 확인하지 못했어요" else "사진 변경 결과를 확인해 주세요",
            message = if (savedId == null) "동네생활 목록에서 글이 올라갔는지 확인해 주세요." else "사진이 이미 반영됐을 수 있어요. 저장된 글에서 확인해 주세요.",
            primaryLabel = if (savedId == null) "동네생활 목록 보기" else "저장된 글 보기",
            onPrimary = open, onBack = onBack,
            secondaryLabel = if (copied) "작성 내용 복사됨" else "작성 내용 복사",
            onSecondary = {
                clipboard?.let {
                    it.setPrimaryClip(ClipData.newPlainText("게시글", "${draft.title}\n\n${draft.body}"))
                    copied = true
                }
            },
        )
        return
    }

    // POST 게시글 등록 실패: 작성 내용은 그대로 두고 다시 올리거나 쓰던 화면으로 돌아간다.
    if (phase == SubmitPhase.Failed) {
        BackHandler(onBack = onBackToEditing)
        DsStatusScreen(
            topTitle = if (isEdit) "게시글 수정" else "게시글 등록",
            icon = UiR.drawable.ic_wifi_off,
            tone = DsStatusTone.Negative,
            title = when {
                draft.savedWrite != null -> "본문은 저장됐어요"
                isEdit -> "게시글을 고치지 못했어요"
                else -> "게시글을 올리지 못했어요"
            },
            message = if (draft.savedWrite != null) "사진 변경을 완료하지 못했어요. 연결을 확인하고 다시 시도해 주세요."
                else "작성한 내용은 그대로 남아 있어요.\n연결을 확인한 뒤 다시 올려 주세요.",
            primaryLabel = "다시 시도",
            onPrimary = onSubmit,
            onBack = onBackToEditing,
            secondaryLabel = "작성 내용 확인",
            onSecondary = onBackToEditing,
        )
        return
    }

    val tryLeave: () -> Unit = { if (needsLeaveConfirm()) { leaveDialog = true } else { onBack() } }
    BackHandler(onBack = tryLeave)

    Box {
        DsSubScreen(
            title = if (isEdit) "게시글 수정" else "글쓰기",
            onBack = tryLeave,
            bottomBar = {
                DsButton(if (isEdit) "수정 완료" else "등록하기", onSubmit, enabled = editLoad is LoadState.Loaded && draft.isComplete && phase == SubmitPhase.Editing)
            },
        ) {
            if (editLoad is LoadState.Loaded) WriteForm(draft, onChange, onAddPhoto)
        }
        DsSubmittingOverlay(phase == SubmitPhase.Submitting || editLoad !is LoadState.Loaded)
    }

    if (leaveDialog) {
        DsDialog(
            title = if (isEdit) "수정을 그만둘까요?" else "작성을 그만둘까요?",
            message = if (isEdit) "고친 내용이 사라져요." else "지금까지 쓴 내용이 사라져요.",
            confirmLabel = "그만두기",
            onConfirm = { leaveDialog = false; onBack() },
            onDismiss = { leaveDialog = false },
            dismissLabel = "계속 쓰기",
            destructive = true,
        )
    }
}

private val count = NumberFormat.getIntegerInstance(Locale.KOREA)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WriteForm(draft: PostDraft, onChange: ((PostDraft) -> PostDraft) -> Unit, onAddPhoto: () -> Unit) {
    val c = Ds.colors
    Column(Modifier.padding(top = 8.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        // 게시글 분류(필수): 줄바꿈되는 칩 묶음
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("게시글 분류 (필수)", style = DsType.label, color = c.text)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // 공지는 관리자만 쓸 수 있다(서버: NOTICE_ADMIN_ONLY, openapi3.yaml).
                PostCategory.entries.filter { it != PostCategory.NOTICE }.forEach { cat ->
                    DsChip(cat.label, draft.category == cat, { onChange { it.copy(category = cat) } })
                }
            }
        }
        // 제목 + 글자 수
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            DsInputField(
                value = draft.title, onValueChange = { v -> onChange { it.copy(title = v) } },
                label = "제목", placeholder = "제목을 입력해 주세요 (${PostDraft.TITLE_MIN}자 이상)",
            )
            Counter("${draft.title.length} / ${PostDraft.TITLE_MAX}")
        }
        // 내용 + 글자 수
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            DsInputField(
                value = draft.body, onValueChange = { v -> onChange { it.copy(body = v) } },
                label = "내용", placeholder = "동네 창작자·제공자와 나누고 싶은 소식을 적어 주세요.",
                singleLine = false, minHeight = 120.dp,
            )
            Counter("${count.format(draft.body.length)} / ${count.format(PostDraft.BODY_MAX)}")
        }
        // 사진(최대 5장)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (draft.photoCount < PostDraft.PHOTO_MAX) AddPhotoBox(draft.photoCount, onAddPhoto)
            var viewing by rememberSaveable { mutableStateOf<Int?>(null) }
            val urls = draft.existingPhotos.map { it.url } + draft.photos
            viewing?.let { PhotoViewer(urls, it) { viewing = null } }
            draft.existingPhotos.forEachIndexed { index, photo ->
                AttachedPhoto(photo.url, onOpen = { viewing = index }) {
                    onChange { d -> d.copy(existingPhotos = d.existingPhotos - photo, removedPhotoIds = d.removedPhotoIds + photo.id) }
                }
            }
            draft.photos.forEachIndexed { index, uri ->
                AttachedPhoto(uri, onOpen = { viewing = draft.existingPhotos.size + index }) {
                    onChange { d -> d.copy(photos = d.photos - uri) }
                }
            }
        }
        if (draft.isComplete) {
            Text("✓ 필수 항목을 모두 입력했어요", style = DsType.caption, color = c.text)
        } else {
            Text("결제·배송 기능은 없어요. 불법·위험 물품은 올릴 수 없어요.", style = DsType.caption, color = c.textSub)
        }
    }
}

@Composable
private fun Counter(text: String) {
    Text(text, style = DsType.caption, color = Ds.colors.textSub, textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth())
}

/** photo · add: 점선 테두리 80 상자 + 카메라 아이콘 + n/5. */
@Composable
private fun AddPhotoBox(count: Int, onClick: () -> Unit) {
    val c = Ds.colors
    Column(
        Modifier.size(80.dp).clip(RoundedCornerShape(DsRadius.sm))
            .drawBehind {
                val w = 1.5.dp.toPx()
                drawRoundRect(
                    color = c.line,
                    topLeft = androidx.compose.ui.geometry.Offset(w / 2, w / 2),
                    size = androidx.compose.ui.geometry.Size(size.width - w, size.height - w),
                    cornerRadius = CornerRadius(DsRadius.sm.toPx()),
                    style = Stroke(width = w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))),
                )
            }
            .dsClickable(onClick = onClick, onClickLabel = "사진 추가")
            .semantics(mergeDescendants = true) { contentDescription = "사진 추가 $count/${PostDraft.PHOTO_MAX}" },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
    ) {
        DsIcon(UiR.drawable.ic_camera, tint = c.textSub, size = 22.dp)
        Text("$count/${PostDraft.PHOTO_MAX}", style = DsType.caption, color = c.textSub)
    }
}

/** 첨부한 사진(80) + 오른쪽 위 빼기 버튼. */
@Composable
private fun AttachedPhoto(uri: String?, onOpen: () -> Unit, onRemove: () -> Unit) {
    Box(Modifier.size(80.dp).clip(RoundedCornerShape(DsRadius.sm)).background(Ds.colors.skeleton).dsClickable(onClickLabel = "사진 크게 보기", onClick = onOpen)) {
        AsyncImage(model = uri, contentDescription = "첨부한 사진", contentScale = ContentScale.Crop, modifier = Modifier.size(80.dp))
        Box(Modifier.align(Alignment.TopEnd), contentAlignment = Alignment.Center) {
            Box(Modifier.size(22.dp).clip(CircleShape).background(Ds.colors.shade))
            DsIconButton(UiR.drawable.ic_close, contentDescription = "사진 빼기", onClick = onRemove, tint = Ds.colors.onMedia, iconSize = 14.dp)
        }
    }
}

// ── POST 게시글 등록 완료 ───────────────────────────────────

/** POST 게시글 등록 완료. 게시글 보기 → 내 글 상세, 동네생활로 → 피드. */
@Composable
fun PostedScreen(onViewPost: () -> Unit, onFeed: () -> Unit) {
    BackHandler(onBack = onFeed)
    DsStatusScreen(
        topTitle = "게시글 등록",
        icon = UiR.drawable.ic_check,
        tone = DsStatusTone.Positive,
        title = "게시글을 올렸어요",
        message = "동네생활 피드에서 다른 창작자들이\n글을 볼 수 있어요.",
        primaryLabel = "게시글 보기",
        onPrimary = onViewPost,
        onBack = onFeed,
        secondaryLabel = "동네생활로",
        onSecondary = onFeed,
    )
}

// ── Preview ─────────────────────────────────────────────────
// 함수마다 Light·Dark 두 장이 나온다. 이름 옆 [ ]는 피그마 화면 이름이다.

@Composable
private fun WritePreview(
    draft: PostDraft,
    phase: SubmitPhase = SubmitPhase.Editing,
    leaveDialog: Boolean = false,
    isEdit: Boolean = false,
) = PreviewTheme {
    WriteContent(
        draft = draft, phase = phase, isEdit = isEdit, onChange = {}, onSubmit = {}, onBack = {},
        needsLeaveConfirm = { true }, onAddPhoto = {}, onBackToEditing = {}, initialLeaveDialog = leaveDialog,
    )
}

/** [COMM-03 글쓰기] */
@LightDarkPreview
@Composable
private fun WriteEmptyPreview() = WritePreview(previewDraftEmpty)

/** [COMM-03 글쓰기 입력 완료] */
@LightDarkPreview
@Composable
private fun WriteFilledPreview() = WritePreview(previewDraftFilled)

/** [POST 작성 취소 확인] */
@LightDarkPreview
@Composable
private fun WriteLeaveConfirmPreview() = WritePreview(previewDraftEmpty, leaveDialog = true)

/** [POST 게시글 등록 실패] */
@LightDarkPreview
@Composable
private fun WriteFailedPreview() = WritePreview(previewDraftFilled, phase = SubmitPhase.Failed)

/** 게시글 올리는 중(제출 중 스피너). 시안에는 따로 없다. */
@LightDarkPreview
@Composable
private fun WriteSubmittingPreview() = WritePreview(previewDraftFilled, phase = SubmitPhase.Submitting)

/** 내 글 메뉴 > 수정하기: 값이 채워진 글쓰기. 시안에는 따로 없다. */
@LightDarkPreview
@Composable
private fun WriteEditPreview() = WritePreview(previewDraftFilled.copy(editingId = "mine1"), isEdit = true)

/** [POST 게시글 등록 완료] */
@LightDarkPreview
@Composable
private fun PostedPreview() = PreviewTheme { PostedScreen(onViewPost = {}, onFeed = {}) }

package com.dasisiheung.android.feature.community

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dasisiheung.android.core.data.LoadState
import com.dasisiheung.android.core.data.community.Comment
import com.dasisiheung.android.core.data.community.PostDetail
import com.dasisiheung.android.core.ui.Ds
import com.dasisiheung.android.core.ui.DsBottomSheet
import com.dasisiheung.android.core.ui.DsButton
import com.dasisiheung.android.core.ui.DsButtonStyle
import com.dasisiheung.android.core.ui.DsDialog
import com.dasisiheung.android.core.ui.DsIcon
import com.dasisiheung.android.core.ui.DsIconButton
import com.dasisiheung.android.core.ui.DsSkeleton
import com.dasisiheung.android.core.ui.DsSkeletonShape
import com.dasisiheung.android.core.ui.DsSpace
import com.dasisiheung.android.core.ui.DsStatusBody
import com.dasisiheung.android.core.ui.DsSubmittingOverlay
import com.dasisiheung.android.core.ui.DsToastHost
import com.dasisiheung.android.core.ui.rememberDsToastState
import com.dasisiheung.android.core.ui.DsTopBar
import com.dasisiheung.android.core.ui.DsType
import com.dasisiheung.android.core.ui.LightDarkPreview
import com.dasisiheung.android.core.ui.PreviewTheme
import com.dasisiheung.android.core.ui.dsClickable
import com.dasisiheung.android.core.ui.dsLoadingSemantics
import com.dasisiheung.android.core.ui.R as UiR

/** 글 상세에서 나가는 길. */
data class PostDetailActions(
    val onBack: () -> Unit,
    /** 남의 글 ⋯(신고) → 통합 신고 센터(02 공통 COM-07). */
    val onReport: (id: String, title: String) -> Unit,
    /** 내 글 메뉴 > 수정하기 → 글쓰기(COMM-03) 수정 모드. */
    val onEdit: (id: String) -> Unit,
    /** 내 글 삭제가 끝나면 피드로 돌아간다. */
    val onDeleted: () -> Unit,
    /** 남의 댓글을 꾹 눌러 신고하기 → 통합 신고 센터(kind=comment). */
    val onReportComment: (id: String, text: String) -> Unit = { _, _ -> },
)

/** 내 글 ⋯ 메뉴에서 뜨는 것: POST 내 게시글 메뉴(하단 시트) → POST 게시글 삭제 확인(가운데 확인창). */
enum class DetailOverlay { Menu, ReportMenu, DeleteConfirm }

/** 서버 기준 댓글 최대 글자 수. */
private const val COMMENT_MAX = 1_000

/**
 * COMM-02 커뮤니티 글 상세 (+ 댓글 등록 후, 내 게시글 상세, POST 내 게시글 메뉴, POST 게시글 삭제 확인).
 * 하단 댓글 입력창이 있어 탭바를 숨긴다.
 */
@Composable
fun PostDetailScreen(actions: PostDetailActions, viewModel: PostDetailViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val commentPageLoad by viewModel.commentPageLoad.collectAsStateWithLifecycle()
    val sending by viewModel.sending.collectAsStateWithLifecycle()
    val deleting by viewModel.deleting.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    var input by rememberSaveable { mutableStateOf("") }
    // 수정 중인 내 댓글 번호. 있으면 입력창이 수정 모드가 되고 등록 대신 수정이 간다.
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    PostDetailContent(
        state = state, input = input, sending = sending, deleting = deleting, actions = actions,
        onInput = { input = it.take(COMMENT_MAX) }, // 서버 기준 댓글은 최대 1000자(openapi3.yaml)
        onSend = {
            val id = editingId
            if (id == null) viewModel.sendComment(input) { input = "" }
            else viewModel.editComment(id, input) { input = ""; editingId = null }
        },
        editing = editingId != null,
        onEditComment = { editingId = it.id; input = it.text },
        onCancelEdit = { editingId = null; input = "" },
        message = message, onMessageShown = viewModel::consumeMessage,
        onDelete = { viewModel.delete(actions.onDeleted) },
        onReload = { viewModel.reload() },
        commentPageLoad = commentPageLoad, onLoadMoreComments = viewModel::loadMoreComments,
    )
}

@Composable
internal fun PostDetailContent(
    state: LoadState<PostDetail>,
    input: String,
    sending: Boolean,
    deleting: Boolean,
    actions: PostDetailActions,
    onInput: (String) -> Unit,
    onSend: () -> Unit,
    onDelete: () -> Unit,
    onReload: () -> Unit,
    initialOverlay: DetailOverlay? = null,
    editing: Boolean = false,
    onEditComment: (Comment) -> Unit = {},
    onCancelEdit: () -> Unit = {},
    message: String? = null,
    onMessageShown: () -> Unit = {},
    commentPageLoad: CommentPageLoadState = CommentPageLoadState.Idle,
    onLoadMoreComments: () -> Unit = {},
) {
    val c = Ds.colors
    var overlay by rememberSaveable { mutableStateOf(initialOverlay) }
    // 꾹 누른 댓글 번호. 내 댓글이면 수정하기, 남의 댓글이면 신고하기 메뉴가 뜬다.
    var commentMenuId by rememberSaveable { mutableStateOf<String?>(null) }
    val toast = rememberDsToastState()
    androidx.compose.runtime.LaunchedEffect(message) { message?.let { toast.show(it); onMessageShown() } }
    val detail = (state as? LoadState.Loaded)?.data

    Box(Modifier.fillMaxSize().background(c.bg)) {
        Column(Modifier.fillMaxSize().imePadding()) {
            DsTopBar(title = "게시글", onBack = actions.onBack) {
                if (detail != null) {
                    val mine = detail.post.mine
                    DsIconButton(
                        UiR.drawable.ic_more,
                        contentDescription = "게시글 메뉴",
                        // 내 글이면 수정·삭제, 남의 글이면 신고하기 메뉴가 먼저 뜬다(바로 신고 화면으로 가지 않는다).
                        onClick = { overlay = if (mine) DetailOverlay.Menu else DetailOverlay.ReportMenu },
                    )
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (state) {
                    LoadState.Pending -> Unit
                    LoadState.Skeleton -> DetailSkeleton()
                    LoadState.Failed -> DsStatusBody(
                        UiR.drawable.ic_wifi_off, c.danger, c.surface,
                        "게시글을 불러오지 못했어요", "삭제된 글이거나 연결이 불안정해요.\n잠시 뒤 다시 시도해 주세요.",
                        Modifier.fillMaxSize().padding(horizontal = DsSpace.gutter),
                    ) { DsButton("다시 불러오기", onReload, Modifier.widthIn(max = 200.dp)) }
                    is LoadState.Loaded -> DetailBody(
                        state.data,
                        commentPageLoad = commentPageLoad,
                        onLoadMoreComments = onLoadMoreComments,
                        onCommentLongPress = { commentMenuId = it.id },
                    )
                }
            }
            if (detail != null) CommentComposer(input, onInput, onSend, sending, editing, onCancelEdit)
        }
        DsToastHost(toast, bottomPadding = 84.dp)
        DsSubmittingOverlay(deleting)
    }

    val menuComment = detail?.comments?.firstOrNull { it.id == commentMenuId }
    if (menuComment != null) {
        DsBottomSheet(onDismiss = { commentMenuId = null }, title = null) {
            if (menuComment.mine) {
                MenuOption(UiR.drawable.ic_edit, "수정하기", c.text) { commentMenuId = null; onEditComment(menuComment) }
            } else {
                MenuOption(UiR.drawable.ic_flag, "신고하기", c.danger) {
                    commentMenuId = null
                    actions.onReportComment(menuComment.id, menuComment.text.take(40))
                }
            }
            Box(Modifier.height(8.dp))
            DsButton("닫기", { commentMenuId = null }, style = DsButtonStyle.Secondary)
        }
    }

    when (overlay) {
        DetailOverlay.Menu -> DsBottomSheet(onDismiss = { overlay = null }, title = null) {
            MenuOption(UiR.drawable.ic_edit, "수정하기", c.text) {
                overlay = null
                detail?.let { actions.onEdit(it.post.id) }
            }
            MenuOption(UiR.drawable.ic_trash, "삭제하기", c.danger) { overlay = DetailOverlay.DeleteConfirm }
            Box(Modifier.height(8.dp))
            DsButton("닫기", { overlay = null }, style = DsButtonStyle.Secondary)
        }
        DetailOverlay.ReportMenu -> DsBottomSheet(onDismiss = { overlay = null }, title = null) {
            MenuOption(UiR.drawable.ic_flag, "신고하기", c.danger) {
                overlay = null
                detail?.let { actions.onReport(it.post.id, it.post.title) }
            }
            Box(Modifier.height(8.dp))
            DsButton("닫기", { overlay = null }, style = DsButtonStyle.Secondary)
        }
        DetailOverlay.DeleteConfirm -> DsDialog(
            title = "게시글을 삭제할까요?",
            message = "삭제한 글과 댓글은 되돌릴 수 없어요.",
            confirmLabel = "삭제",
            onConfirm = { overlay = null; onDelete() },
            onDismiss = { overlay = null },
            destructive = true,
        )
        null -> Unit
    }
}

/** 본문: 꼬리표 → 제목 → 글쓴이 → 본문 → 사진 → 구분 → 댓글 n → 댓글들. 간격 12. */
@Composable
private fun DetailBody(
    detail: PostDetail,
    commentPageLoad: CommentPageLoadState,
    onLoadMoreComments: () -> Unit,
    onCommentLongPress: (Comment) -> Unit,
) {
    val c = Ds.colors
    val post = detail.post
    var viewing by rememberSaveable { mutableStateOf<Int?>(null) }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = DsSpace.gutter, end = DsSpace.gutter, top = 8.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PostTag(post.subLabel)
                    post.region?.let { PostTag(it.label) }
                }
                Text(post.title, style = DsType.title, color = c.text)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    InitialAvatar(post.author, 36.dp, highlighted = true)
                    Column {
                        Text(post.author, style = DsType.bodyStrong, color = c.text)
                        Text(post.postedAgo, style = DsType.caption, color = c.textSub)
                    }
                }
                Text(post.body, style = DsType.body, color = c.text)
                repeat(post.photoCount) { i ->
                    PhotoBox("게시글 사진 ${i + 1}/${post.photoCount}", url = post.photoUrls.getOrNull(i), onClick = { viewing = i })
                }
                Box(Modifier.fillMaxWidth().height(8.dp).background(c.surface))
                Text("댓글 ${post.commentCount}", style = DsType.heading, color = c.text)
            }
        }
        if (detail.comments.isEmpty() && !detail.hasMoreComments) {
            item { Text("아직 댓글이 없어요. 문의가 오면 여기에 보여요.", style = DsType.body, color = c.textSub) }
        }
        items(detail.comments, key = Comment::id) { CommentRow(it, onLongPress = onCommentLongPress) }
        if (detail.hasMoreComments) item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when (commentPageLoad) {
                    CommentPageLoadState.Loading -> Text("다음 댓글을 불러오는 중…", style = DsType.caption, color = c.textSub)
                    CommentPageLoadState.Failed -> {
                        Text("다음 댓글을 불러오지 못했어요", style = DsType.caption, color = c.textSub)
                        DsButton("다시 시도", onLoadMoreComments, style = DsButtonStyle.Secondary)
                    }
                    CommentPageLoadState.Idle -> DsButton("댓글 더 보기", onLoadMoreComments, style = DsButtonStyle.Secondary)
                }
            }
        }
    }
    viewing?.let { PhotoViewer(post.photoUrls, it) { viewing = null } }
}

/** 댓글 한 줄. 방금 단 내 댓글은 color/point-tint 면으로 강조한다(COMM-02 댓글 등록 후). */
@Composable
private fun CommentRow(comment: Comment, onLongPress: (Comment) -> Unit) {
    val c = Ds.colors
    Row(
        Modifier.fillMaxWidth()
            // 꾹 누르면 내 댓글은 수정하기, 남의 댓글은 신고하기 메뉴.
            .combinedClickable(
                onClick = {}, onLongClick = { onLongPress(comment) },
                onLongClickLabel = if (comment.mine) "댓글 수정" else "댓글 신고",
            )
            .then(if (comment.mine) Modifier.clip(RoundedCornerShape(14.dp)).background(c.pointTint).padding(10.dp) else Modifier),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        InitialAvatar(comment.author, 32.dp, highlighted = false)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(comment.author, style = DsType.captionStrong, color = c.text)
                if (comment.byPostAuthor) PostTag("작성자")
            }
            Text(comment.text, style = DsType.body, color = c.text)
            if (comment.edited) Text("(수정됨)", style = DsType.caption, color = c.textSub)
        }
    }
}

/** 하단 댓글 입력(composer): 회색 알약 입력란(44) + 주황 등록 버튼(48). */
@Composable
private fun CommentComposer(
    input: String, onInput: (String) -> Unit, onSend: () -> Unit, sending: Boolean,
    editing: Boolean = false, onCancelEdit: () -> Unit = {},
) {
    val c = Ds.colors
    Column(Modifier.fillMaxWidth().background(c.bg).navigationBarsPadding()) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
        if (editing) {
            Row(
                Modifier.fillMaxWidth().background(c.pointTint).padding(horizontal = DsSpace.gutter, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("댓글 수정 중", style = DsType.captionStrong, color = c.text, modifier = Modifier.weight(1f))
                Text("취소", style = DsType.captionStrong, color = c.textSub, modifier = Modifier.dsClickable(onClick = onCancelEdit, onClickLabel = "댓글 수정 취소").padding(4.dp))
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(start = DsSpace.gutter, end = 8.dp, top = 8.dp, bottom = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicTextField(
                value = input,
                onValueChange = onInput,
                textStyle = DsType.body.copy(color = c.text),
                cursorBrush = SolidColor(c.point),
                maxLines = 4,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { onSend() }),
                modifier = Modifier.weight(1f).semantics { contentDescription = "댓글 입력" },
                decorationBox = { inner ->
                    Box(
                        // 높이 44, 글이 길어지면 4줄까지 늘어난다.
                        Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(RoundedCornerShape(22.dp)).background(c.surface)
                            .padding(horizontal = 16.dp, vertical = 11.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (input.isEmpty()) Text(if (editing) "수정할 내용을 입력해 주세요" else "댓글을 입력해 주세요", style = DsType.body, color = c.textSub, maxLines = 1)
                        inner()
                    }
                },
            )
            Box(
                Modifier.size(48.dp).clip(CircleShape).background(c.point)
                    .dsClickable(enabled = input.isNotBlank() && !sending, onClick = onSend, onClickLabel = if (editing) "댓글 수정 완료" else "댓글 등록")
                    .semantics { contentDescription = if (editing) "댓글 수정 완료" else "댓글 등록" },
                contentAlignment = Alignment.Center,
            ) { DsIcon(UiR.drawable.ic_send, tint = c.onPoint, size = 20.dp) }
        }
    }
}

/** 내 게시글 메뉴 한 줄(option · 수정하기/삭제하기): 높이 56, 아이콘 22 + Body Strong. */
@Composable
private fun MenuOption(icon: Int, label: String, color: androidx.compose.ui.graphics.Color, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(14.dp)).dsClickable(onClick = onClick).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        DsIcon(icon, tint = color, size = 22.dp)
        Text(label, style = DsType.bodyStrong, color = color)
    }
}

/** 글 상세 불러오는 중. */
@Composable
private fun DetailSkeleton() {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = DsSpace.gutter).padding(top = 8.dp).dsLoadingSemantics(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        DsSkeleton(Modifier.size(width = 120.dp, height = 22.dp), DsSkeletonShape.Box)
        DsSkeleton(Modifier.fillMaxWidth(0.85f).height(24.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            DsSkeleton(Modifier.size(36.dp), DsSkeletonShape.Circle)
            DsSkeleton(Modifier.size(width = 80.dp, height = 14.dp))
        }
        DsSkeleton(Modifier.fillMaxWidth().height(14.dp))
        DsSkeleton(Modifier.fillMaxWidth(0.7f).height(14.dp))
        DsSkeleton(Modifier.fillMaxWidth().height(180.dp), DsSkeletonShape.Box)
    }
}

// ── Preview ─────────────────────────────────────────────────
// 함수마다 Light·Dark 두 장이 나온다. 이름 옆 [ ]는 피그마 화면 이름이다.

private val previewDetailActions = PostDetailActions({}, { _, _ -> }, {}, {})

@Composable
private fun DetailPreview(state: LoadState<PostDetail>, overlay: DetailOverlay? = null, input: String = "") = PreviewTheme {
    PostDetailContent(
        state = state, input = input, sending = false, deleting = false, actions = previewDetailActions,
        onInput = {}, onSend = {}, onDelete = {}, onReload = {}, initialOverlay = overlay,
    )
}

/** [COMM-02 커뮤니티 글 상세] */
@LightDarkPreview
@Composable
private fun PostDetailPreview() = DetailPreview(LoadState.Loaded(previewDetail))

/** [COMM-02 댓글 등록 후] */
@LightDarkPreview
@Composable
private fun PostDetailCommentedPreview() = DetailPreview(LoadState.Loaded(previewDetailCommented))

/** [COMM-02 내 게시글 상세] */
@LightDarkPreview
@Composable
private fun MyPostDetailPreview() = DetailPreview(LoadState.Loaded(previewMyDetail))

/** 남의 글 ⋯ 메뉴(신고하기) 하단 시트 */
@LightDarkPreview
@Composable
private fun OthersPostMenuPreview() = DetailPreview(LoadState.Loaded(previewDetail), overlay = DetailOverlay.ReportMenu)

/** [POST 내 게시글 메뉴] 하단 시트 */
@LightDarkPreview
@Composable
private fun MyPostMenuPreview() = DetailPreview(LoadState.Loaded(previewMyDetail), overlay = DetailOverlay.Menu)

/** [POST 게시글 삭제 확인] */
@LightDarkPreview
@Composable
private fun MyPostDeleteConfirmPreview() = DetailPreview(LoadState.Loaded(previewMyDetail), overlay = DetailOverlay.DeleteConfirm)

/** 글 상세 불러오는 중(스켈레톤). 시안에는 따로 없다. */
@LightDarkPreview
@Composable
private fun PostDetailSkeletonPreview() = DetailPreview(LoadState.Skeleton)

/** 글 상세 불러오기 실패(삭제된 글 등). 시안에는 따로 없다. */
@LightDarkPreview
@Composable
private fun PostDetailFailedPreview() = DetailPreview(LoadState.Failed)

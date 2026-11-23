package com.dasisiheung.android.feature.common

import com.dasisiheung.android.core.ui.DsSubScreen
import com.dasisiheung.android.core.ui.DsStatusBody
import com.dasisiheung.android.core.ui.DsErrorState
import com.dasisiheung.android.core.ui.DsToastTone
import com.dasisiheung.android.core.ui.rememberDsToastState
import com.dasisiheung.android.core.data.LoadState
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dasisiheung.android.core.data.common.BlockedUser
import com.dasisiheung.android.core.data.common.Faq
import com.dasisiheung.android.core.data.common.InquiryTypes
import com.dasisiheung.android.core.data.common.LegalConfig
import com.dasisiheung.android.core.data.common.MyReport
import com.dasisiheung.android.core.data.common.Notice
import com.dasisiheung.android.core.ui.Ds
import com.dasisiheung.android.core.ui.DsBadge
import com.dasisiheung.android.core.ui.DsButton
import com.dasisiheung.android.core.ui.DsButtonStyle
import com.dasisiheung.android.core.ui.DsDivider
import com.dasisiheung.android.core.ui.DsIcon
import com.dasisiheung.android.core.ui.DsInfoBox
import com.dasisiheung.android.core.ui.DsListRow
import com.dasisiheung.android.core.ui.DsRadius
import com.dasisiheung.android.core.ui.DsSkeleton
import com.dasisiheung.android.core.ui.DsSkeletonShape
import com.dasisiheung.android.core.ui.DsInputField
import com.dasisiheung.android.core.ui.DsType
import com.dasisiheung.android.core.ui.dsClickable
import com.dasisiheung.android.core.ui.dsLoadingSemantics
import com.dasisiheung.android.core.ui.R as UiR

/** 목록 상태 공통 처리: 스켈레톤·실패·내용. */
@Composable
internal fun <T> LoadContent(
    state: LoadState<T>,
    failedTitle: String,
    onRetry: (() -> Unit)?,
    content: @Composable (T) -> Unit,
) {
    when (state) {
        LoadState.Pending -> Unit
        LoadState.Skeleton -> Column(Modifier.padding(vertical = 16.dp).dsLoadingSemantics(), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            repeat(4) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DsSkeleton(Modifier.size(width = 40.dp, height = 20.dp))
                    DsSkeleton(Modifier.fillMaxWidth(0.8f).height(14.dp))
                    DsSkeleton(Modifier.fillMaxWidth(0.3f).height(12.dp))
                }
            }
        }
        LoadState.Failed -> DsErrorState(
            title = failedTitle,
            message = "잠시 뒤 다시 시도해 주세요.",
            onRetry = onRetry,
        )
        is LoadState.Loaded -> content(state.data)
    }
}

// ── SET-04 차단한 사용자 ────────────────────────────────────

@Composable
fun BlockedUsersScreen(onBack: () -> Unit, viewModel: BlockedUsersViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    BlockedUsersContent(state = state, onBack = onBack, onUnblock = { id -> viewModel.unblock(id) }, onRetry = viewModel::retry)
}

/** [BlockedUsersScreen]의 UI. */
@Composable
internal fun BlockedUsersContent(
    state: LoadState<List<BlockedUser>>,
    onBack: () -> Unit,
    onUnblock: (String) -> Unit,
    onRetry: (() -> Unit)? = null,
) {
    DsSubScreen(title = "차단한 사용자", onBack = onBack, scroll = false) {
        val s = state
        if (s is LoadState.Loaded && s.data.isEmpty()) {
            DsStatusBody(
                icon = UiR.drawable.ic_block,
                tint = Ds.colors.textSub,
                background = Ds.colors.surface,
                title = "차단한 사용자가 없어요",
                message = "채팅이나 게시글에서 차단하면 여기에 보여요.\n차단을 풀면 다시 메시지를 받을 수 있어요.",
                modifier = Modifier.weight(1f),
            )
        } else {
            Column(Modifier.weight(1f)) {
                LoadContent(s, "차단한 사용자를 불러오지 못했어요", onRetry) { list ->
                    list.forEach { user ->
                        DsListRow(
                            user.nickname,
                            subtitle = "${user.blockedAt} 차단",
                            trailing = { DsButton("차단 해제", { onUnblock(user.id) }, Modifier.size(width = 96.dp, height = 40.dp), style = DsButtonStyle.Secondary) },
                        )
                    }
                }
            }
        }
    }
}

// ── SET-05 공지사항 ─────────────────────────────────────────

@Composable
fun NoticesScreen(onBack: () -> Unit, onOpen: (String) -> Unit, viewModel: NoticesViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    NoticesContent(state = state, onBack = onBack, onOpen = onOpen, onRetry = viewModel::retry)
}

/** [NoticesScreen]의 UI. */
@Composable
internal fun NoticesContent(
    state: LoadState<List<Notice>>,
    onBack: () -> Unit,
    onOpen: (String) -> Unit,
    onRetry: (() -> Unit)? = null,
) {
    DsSubScreen(title = "공지사항", onBack = onBack) {
        Spacer(Modifier.height(8.dp))
        LoadContent(state, "공지사항을 불러오지 못했어요", onRetry) { list ->
            if (list.isEmpty()) Text("등록된 공지가 없어요.", style = DsType.body, color = Ds.colors.textSub)
            list.forEach { n ->
                Row(
                    Modifier.fillMaxWidth().dsClickable(onClick = { onOpen(n.id) }).padding(vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        DsBadge(n.tag)
                        Text(n.title, style = DsType.bodyStrong, color = Ds.colors.text)
                        Text(n.date, style = DsType.caption, color = Ds.colors.textSub)
                    }
                    DsIcon(UiR.drawable.ic_chevron_right, tint = Ds.colors.textSub, size = 20.dp)
                }
                DsDivider()
            }
        }
    }
}

/** SET-05-n 공지 상세. 본문은 서버에서 받는다(시안 문구는 예시). */
@Composable
fun NoticeDetailScreen(noticeId: String, onBack: () -> Unit, viewModel: NoticeDetailViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    NoticeDetailContent(state = state.onlyNotice(noticeId), onBack = onBack, onRetry = viewModel::retry)
}

/** 불러온 공지가 요청한 [noticeId]의 것이 아니면 없는 공지(null)로 본다. */
internal fun LoadState<Notice?>.onlyNotice(noticeId: String): LoadState<Notice?> =
    if (this is LoadState.Loaded && data?.id != noticeId) LoadState.Loaded(null) else this

/** [NoticeDetailScreen]의 UI. */
@Composable
internal fun NoticeDetailContent(state: LoadState<Notice?>, onBack: () -> Unit, onRetry: (() -> Unit)? = null) {
    DsSubScreen(title = "공지사항", onBack = onBack) {
        Spacer(Modifier.height(16.dp))
        LoadContent(state, "공지를 불러오지 못했어요", onRetry) { n ->
            if (n == null) {
                Text("삭제되었거나 없는 공지예요.", style = DsType.body, color = Ds.colors.textSub)
            } else {
                DsBadge(n.tag)
                Spacer(Modifier.height(8.dp))
                Text(n.title, style = DsType.titleL, color = Ds.colors.text)
                Spacer(Modifier.height(12.dp))
                Text(n.date, style = DsType.caption, color = Ds.colors.textSub)
                Spacer(Modifier.height(12.dp))
                DsDivider()
                Spacer(Modifier.height(16.dp))
                n.body.forEach { p ->
                    Text(p, style = DsType.body, color = Ds.colors.text)
                    Spacer(Modifier.height(12.dp))
                }
            }
        }
    }
}

// ── SET-06 자주 묻는 질문 ───────────────────────────────────

/** 펼침 상태 화면은 시안에 없어 토글로 구현한다(정의서 결정 기록). */
@Composable
fun FaqScreen(onBack: () -> Unit, viewModel: FaqViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    FaqContent(state = state, onBack = onBack, onRetry = viewModel::reload)
}

/** 등록된 질문이 없으면 준비 중이라고 알린다. */
internal const val FAQ_PREPARING = "자주 묻는 질문은 아직 준비 중이에요."

/** [FaqScreen]의 UI. [initialExpanded]번째 질문을 펼친 채로 시작한다(-1이면 모두 접힘). */
@Composable
internal fun FaqContent(
    state: LoadState<List<Faq>>,
    onBack: () -> Unit,
    onRetry: (() -> Unit)? = null,
    initialExpanded: Int = 0,
) {
    var expanded by rememberSaveable { mutableIntStateOf(initialExpanded) }
    DsSubScreen(title = "자주 묻는 질문", onBack = onBack) {
        Spacer(Modifier.height(8.dp))
        LoadContent(state, "자주 묻는 질문을 불러오지 못했어요", onRetry) { list ->
            if (list.isEmpty()) Text(FAQ_PREPARING, Modifier.padding(vertical = 24.dp), style = DsType.body, color = Ds.colors.textSub)
            list.forEachIndexed { i, faq ->
                val open = expanded == i
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 54.dp)
                        .dsClickable(role = Role.Button, onClick = { expanded = if (open) -1 else i })
                        .semantics { stateDescription = if (open) "펼쳐짐" else "접힘" }
                        .padding(vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text("Q. ${faq.question}", style = DsType.bodyStrong, color = Ds.colors.text, modifier = Modifier.weight(1f))
                    DsIcon(if (open) UiR.drawable.ic_minus else UiR.drawable.ic_plus_20, tint = Ds.colors.textSub, size = 20.dp)
                }
                if (open) {
                    DsInfoBox(shape = RoundedCornerShape(DsRadius.sm)) {
                        Text(faq.answer, style = DsType.body, color = Ds.colors.textSub)
                    }
                    Spacer(Modifier.height(16.dp))
                }
                DsDivider()
            }
        }
    }
}

// ── SET-07 1:1 문의 ─────────────────────────────────────────

const val INQUIRY_MAX = 1000
const val INQUIRY_PHOTO_MAX = 3

/** SET-07 1:1 문의 (+ TOAST 문의 전송). 평일 10:00~18:00 답변, 사진은 3장까지. */
@Composable
fun InquiryScreen(onBack: () -> Unit, onOpenHistory: () -> Unit, viewModel: InquiryViewModel = hiltViewModel()) {
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val pending by viewModel.pending.collectAsStateWithLifecycle()
    var photos by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
    // Grants this screen took itself. A URI that was already persisted (e.g. by another feature) is never ours to release.
    var owned by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val resolver = remember(context) { (context.applicationContext ?: context).contentResolver }
    fun release(uris: Collection<String>) {
        val remaining = releasePersistableReadGrants(uris, owned.toSet()) { uri ->
            resolver.releasePersistableUriPermission(uri.toUri(), Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        owned = owned.filter { it in remaining }
    }
    // Rotation and process death keep these grants for the retry; back and an account change (the draft is dropped) release them.
    fun releaseAll() { release(owned.toList()); photos = emptyList() }
    var hadPending by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(pending) {
        if (pending != null) hadPending = true
        else if (hadPending && !busy) { hadPending = false; releaseAll() }
    }
    val latestOwned by rememberUpdatedState(owned)
    DisposableEffect(viewModel, resolver, context) {
        onDispose {
            val changingConfigurations = context.findActivity()?.isChangingConfigurations == true
            val remaining = latestOwned
            if (shouldReleaseInquiryGrantsOnDispose(changingConfigurations) && remaining.isNotEmpty()) {
                val releaseOnStop = {
                    releasePersistableReadGrants(remaining, remaining.toSet()) { uri ->
                        resolver.releasePersistableUriPermission(uri.toUri(), Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    Unit
                }
                if (!viewModel.runWhenSendEnds(releaseOnStop)) releaseOnStop()
            }
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(INQUIRY_PHOTO_MAX)) { uris ->
        if (pending == null && !busy) {
            val persisted = resolver.persistedUriPermissions.map { it.uri }.toSet()
            val newlyOwned = mutableListOf<String>()
            val selected = uris.filter { it.toString() !in photos }.take(INQUIRY_PHOTO_MAX - photos.size).map { uri ->
                val alreadyPersisted = uri in persisted
                try {
                    resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    if (!alreadyPersisted) newlyOwned += uri.toString()
                } catch (_: SecurityException) { /* Temporary picker grant still permits this submission. */ }
                uri.toString()
            }
            owned = owned + newlyOwned
            photos = (photos + selected).distinct().take(INQUIRY_PHOTO_MAX)
        }
    }
    InquiryContent(
        busy = busy,
        photos = pending?.uris ?: photos,
        submitted = pending != null,
        submittedType = pending?.type,
        submittedContent = pending?.content,
        onBack = { if (!busy) releaseAll(); onBack() },
        onOpenHistory = {
            focus.clearFocus()
            onOpenHistory()
        },
        onAddPhoto = { if (!busy && pending == null) picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        onRemovePhoto = { uri -> if (!busy && pending == null) {
            release(listOf(uri))
            photos = photos.filterNot { it == uri }
        } },
        onSend = { type, content, onSent, onFailed ->
            viewModel.send(type, content, photos, onSent = { releaseAll(); onSent() }, onFailed = onFailed)
        },
        onFinishAcceptedInquiry = { onDone ->
            viewModel.finishAcceptedInquiry { releaseAll(); onDone() }
        },
    )
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

internal fun shouldReleaseInquiryGrantsOnDispose(changingConfigurations: Boolean): Boolean =
    !changingConfigurations

internal fun releasePersistableReadGrants(
    uris: Collection<String>,
    owned: Set<String>,
    releaseUri: (String) -> Unit,
): Set<String> {
    if (owned.isEmpty() || uris.isEmpty()) return owned
    val targets = uris.filterTo(LinkedHashSet()) { it in owned }
    targets.forEach { uri ->
        try {
            releaseUri(uri)
        } catch (_: SecurityException) {
        }
    }
    return owned - targets
}

/**
 * [InquiryScreen]의 UI. 사진 고르기 창(picker)과 사진 목록은 바깥 함수가 맡는다.
 * [onSend]는 보내기가 끝나면 onSent(성공)나 onFailed(실패)를 부른다.
 */
@Composable
internal fun InquiryContent(
    busy: Boolean,
    photos: List<String>,
    onBack: () -> Unit,
    onAddPhoto: () -> Unit,
    onRemovePhoto: (String) -> Unit,
    onSend: (type: String, content: String, onSent: () -> Unit, onFailed: (message: String) -> Unit) -> Unit,
    initialToast: String? = null,
    submitted: Boolean = false,
    submittedType: String? = null,
    submittedContent: String? = null,
    onFinishAcceptedInquiry: ((onDone: () -> Unit) -> Unit)? = null,
    onOpenHistory: (() -> Unit)? = null,
) {
    var type by rememberSaveable { mutableStateOf(submittedType ?: InquiryTypes.first()) }
    var content by rememberSaveable { mutableStateOf(submittedContent ?: "") }
    var menuOpen by remember { mutableStateOf(false) }
    val toast = rememberDsToastState(initialToast)

    DsSubScreen(
        title = "1:1 문의",
        onBack = onBack,
        toast = toast,
        bottomBar = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DsButton(if (submitted) "사진 다시 보내기" else "문의 보내기", enabled = (submitted || content.isNotBlank()) && !busy, onClick = {
                    onSend(type, content,
                        { content = ""; toast.show("문의를 보냈어요. 답변이 오면 알려 드릴게요") },
                        { message -> toast.show(message, DsToastTone.Error) })
                })
                if (submitted && onFinishAcceptedInquiry != null) DsButton("접수된 문의로 마치기", style = DsButtonStyle.Ghost, enabled = !busy, onClick = {
                    onFinishAcceptedInquiry { content = ""; toast.show("접수된 문의를 확인했어요") }
                })
            }
        },
    ) {
        Spacer(Modifier.height(16.dp))
        if (onOpenHistory != null) {
            DsButton("내 문의 내역", onOpenHistory, enabled = !busy, style = DsButtonStyle.Secondary)
            Spacer(Modifier.height(16.dp))
        }
        Text("문의 유형", style = DsType.labelBold, color = Ds.colors.text)
        Spacer(Modifier.height(8.dp))
        Box {
            Row(
                Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(DsRadius.sm))
                    .border(1.dp, Ds.colors.lineStrong, RoundedCornerShape(DsRadius.sm))
                    .dsClickable(enabled = !submitted && !busy, onClick = { menuOpen = true }, onClickLabel = "문의 유형 고르기")
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("$type ▾", style = DsType.body, color = Ds.colors.text)
            }
            DropdownMenu(menuOpen, onDismissRequest = { menuOpen = false }, containerColor = Ds.colors.surfaceRaised) {
                InquiryTypes.forEach { t ->
                    DropdownMenuItem(text = { Text(t, style = DsType.body, color = Ds.colors.text) }, onClick = { type = t; menuOpen = false })
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        DsInputField(
            content, { content = it.take(INQUIRY_MAX) },
            enabled = !submitted && !busy,
            label = "문의 내용",
            placeholder = "내용을 자세히 적어 주시면 더 빨리 도와드릴 수 있어요. (최대 1,000자)",
            singleLine = false,
            minHeight = 140.dp,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        )
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!submitted && photos.size < INQUIRY_PHOTO_MAX) {
                DashedAddTile(
                    icon = UiR.drawable.ic_camera,
                    label = "사진 ${photos.size}/$INQUIRY_PHOTO_MAX",
                    size = 88,
                    onClick = onAddPhoto,
                )
            }
            photos.forEach { uri ->
                if (submitted) com.dasisiheung.android.core.ui.DsImage(uri, Modifier.size(88.dp), contentDescription = "첨부한 사진", corner = DsRadius.sm)
                else PhotoThumb(uri, size = 88, onRemove = { onRemovePhoto(uri) })
            }
        }
        Spacer(Modifier.height(16.dp))
        if (submitted) Text("문의 내용은 접수됐어요. 선택한 사진의 전송을 다시 확인해 주세요.", style = DsType.caption, color = Ds.colors.textSub)
        Text("평일 10:00~18:00에 순서대로 답변해요. 답변이 오면 알림으로 알려 드려요.", style = DsType.caption, color = Ds.colors.textSub)
    }
    SubmittingOverlay(busy)
}

/** 점선 테두리 추가 칸(사진 추가). */
@Composable
internal fun DashedAddTile(icon: Int, label: String, size: Int, onClick: () -> Unit) {
    val line = Ds.colors.inactive
    Column(
        Modifier.size(size.dp).clip(RoundedCornerShape(DsRadius.sm))
            .drawBehind {
                drawRoundRect(
                    color = line,
                    style = Stroke(width = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))),
                    cornerRadius = CornerRadius(DsRadius.sm.toPx()),
                )
            }
            .dsClickable(onClick = onClick, onClickLabel = "사진 추가")
            .semantics { contentDescription = "사진 추가, $label" },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        DsIcon(icon, tint = Ds.colors.textSub)
        Spacer(Modifier.height(6.dp))
        Text(label, style = DsType.caption, color = Ds.colors.textSub)
    }
}

// ── SET-08 내 신고 내역 ─────────────────────────────────────

@Composable
fun MyReportsScreen(onBack: () -> Unit, onOpen: (String) -> Unit = {}, viewModel: MyReportsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    MyReportsContent(state = state, onBack = onBack, onRetry = viewModel::reload, onOpen = onOpen)
}

/** [MyReportsScreen]의 UI. */
@Composable
internal fun MyReportsContent(state: LoadState<List<MyReport>>, onBack: () -> Unit, onRetry: (() -> Unit)? = null, onOpen: (String) -> Unit = {}) {
    DsSubScreen(title = "내 신고 내역", onBack = onBack) {
        Spacer(Modifier.height(16.dp))
        LoadContent(state, "신고 내역을 불러오지 못했어요", onRetry) { list ->
            if (list.isEmpty()) Text("신고한 내역이 없어요.", style = DsType.body, color = Ds.colors.textSub)
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                list.forEach { r ->
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(DsRadius.card)).background(Ds.colors.surfaceRaised)
                            .border(1.dp, Ds.colors.line, RoundedCornerShape(DsRadius.card))
                            .dsClickable(onClick = { onOpen(r.id) }, onClickLabel = "신고 상세 보기")
                            .padding(16.dp)
                            .semantics(mergeDescendants = true) {},
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${r.date} 신고", style = DsType.caption, color = Ds.colors.textSub, modifier = Modifier.weight(1f))
                            if (r.status.label.isNotEmpty()) DsBadge(r.status.label) // an unrecognised server status shows no badge rather than a wrong one
                        }
                        Text(r.title, style = DsType.headingL, color = Ds.colors.text)
                        Text(r.result, style = DsType.body, color = Ds.colors.textSub)
                    }
                }
            }
        }
    }
}

/** 내 신고 상세. 신고한 대상·사유·자세한 내용과 처리 상태를 보여 준다. */
@Composable
fun MyReportDetailScreen(onBack: () -> Unit, viewModel: MyReportDetailViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    MyReportDetailContent(state = state, onBack = onBack, onRetry = viewModel::reload)
}

@Composable
internal fun MyReportDetailContent(state: LoadState<MyReport?>, onBack: () -> Unit, onRetry: (() -> Unit)? = null) {
    val c = Ds.colors
    DsSubScreen(title = "신고 상세", onBack = onBack) {
        Spacer(Modifier.height(16.dp))
        LoadContent(state, "신고 상세를 불러오지 못했어요", onRetry) { r ->
            if (r == null) {
                Text("신고 내역을 찾을 수 없어요.", style = DsType.body, color = c.textSub)
                return@LoadContent
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(r.reportedAt.ifBlank { "${r.date} 접수" }, style = DsType.caption, color = c.textSub, modifier = Modifier.weight(1f))
                if (r.status.label.isNotEmpty()) DsBadge(r.status.label)
            }
            Spacer(Modifier.height(8.dp))
            Text(r.title, style = DsType.title, color = c.text)
            Spacer(Modifier.height(16.dp))
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(DsRadius.card)).background(c.surface).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (r.targetKind.isNotBlank() || r.targetTitle.isNotBlank()) {
                    ReportInfoRow("신고 대상", listOf(r.targetKind, r.targetTitle).filter { it.isNotBlank() }.joinToString(" · "))
                }
                if (r.reason.isNotBlank()) ReportInfoRow("신고 사유", r.reason)
                ReportInfoRow("자세한 내용", r.detail.ifBlank { "작성한 내용이 없어요." })
                ReportInfoRow("신고 번호", r.id)
            }
            if (r.result.isNotBlank()) {
                Spacer(Modifier.height(24.dp))
                Text("처리 상태", style = DsType.headingL, color = c.text)
                Spacer(Modifier.height(6.dp))
                Text(r.result, style = DsType.body, color = c.textSub)
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** 신고 상세의 한 줄: 작은 제목 + 내용. */
@Composable
private fun ReportInfoRow(label: String, value: String) {
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = DsType.caption, color = Ds.colors.textSub)
        Text(value, style = DsType.body, color = Ds.colors.text)
    }
}

// ── SET-09~11 약관 · SET-12 오픈소스 라이선스 ───────────────

internal const val DOCUMENT_UNAVAILABLE_NOTICE = "아직 승인된 문서가 연결되지 않았어요. 운영에서 승인한 본문이 확정되면 이곳에 보여 드려요."

/**
 * 앱 정보 및 회원가입/로그인의 약관 문서.
 * 외부 공개 웹 URL([LegalConfig])이 연결되어 있으면 상단에 공식 웹 문서 링크 카드를 함께 표시하고,
 * 앱 내에서도 즉시 전체 약관 조항([sections])을 열람할 수 있도록 제공한다.
 */
enum class CommonDoc(val route: String, val title: String, val sections: List<Pair<String, String>> = emptyList()) {
    Terms(
        route = "terms",
        title = "이용약관",
        sections = listOf(
            "제1조 (목적)" to "본 약관은 시흥시 유휴 상가 활성화 플랫폼 「다시, 시흥」(이하 \"서비스\")의 이용과 관련하여 서비스와 회원(창작자 및 공간 제공자) 간의 권리·의무 및 책임사항을 규정함을 목적으로 합니다.",
            "제2조 (회원 가입 및 역할)" to "회원 가입은 만 14세 이상부터 가능하며, 가입 시 창작자(공간 이용자) 또는 공간 제공자 중 하나의 역할을 선택합니다. 선택한 역할은 가입 후 변경되지 않으며, 다른 역할로 활동하려면 별도 이메일 계정으로 가입해야 합니다.",
            "제3조 (공간 등록, 이용 신청 및 가격 협의)" to "공간 제공자는 시흥시(정왕·배곧·거북섬 등) 내 실제 제공 권한이 있는 상가 정보와 증빙 자료를 등록하며, 관리자 검수 승인 후 지도에 공개됩니다. 창작자는 공개된 공간의 이용 가능 날짜와 수용 인원을 확인하여 이용 신청 및 가격 제안을 할 수 있으며, 같은 기간에 여러 신청이 접수된 경우 제공자가 한 건을 승인하면 나머지 겹치는 신청은 자동 취소됩니다. 서비스는 공간 탐색·신청·협의 및 1:1 채팅 중개 기능을 제공하며, 앱 내 전자결제나 배송을 대행하지 않습니다.",
            "제4조 (커뮤니티 운영 및 신고·차단)" to "회원은 동네생활 커뮤니티 및 1:1 채팅에서 허위 매물, 사기, 욕설·비방, 광고·도배, 불법·위험 물품 게시 행위를 해서는 안 됩니다. 부적절한 게시글·댓글·공간·회원은 앱 내 [신고하기] 및 [차단하기] 기능을 통해 즉시 신고하거나 차단할 수 있으며, 운영자는 검수 후 게시물 숨김 및 계정 이용 정지 조치를 취할 수 있습니다.",
            "제5조 (이용계약 해지 및 회원 탈퇴)" to "회원은 언제든지 앱 내 [마이 → 설정 → 계정 정보 → 회원 탈퇴]에서 이용계약을 해지할 수 있습니다. 단, 진행 중인 신청이나 확정된 예약이 있는 경우 정리 후 탈퇴가 가능합니다.",
        ),
    ),
    Privacy(
        route = "privacy",
        title = "개인정보 처리방침",
        sections = listOf(
            "1. 수집하는 개인정보 항목 및 목적" to "• 회원가입 및 계정 관리(필수): 이메일 주소, 비밀번호(암호화 처리), 이름(닉네임), 휴대폰 번호, 이용 역할(창작자/공간 제공자) — 본인 식별, 로그인·인증, 역할별 서비스 제공\n• 공간 등록·이용 신청·활동(해당 시): 공간 정보(주소·면적·요금·사진·권한 증빙 서류), 이용 신청서(희망 기간·인원·활동 계획·제안 금액), 활동 전·후 사진, 이용 후기 — 공간 검수·공개, 대관 신청·가격 협의, 이용 이력 관리\n• 커뮤니티·채팅·고객지원(해당 시): 동네생활 게시글·댓글·첨부 사진, 1:1 채팅 메시지, 1:1 문의 내용·첨부 이미지, 신고·차단 내역 — 이용자 소통, 신고 처리 및 고객 문의 응대\n• 기기·앱 이용 정보(선택/자동): 기기 위치 정보(지도 주변 탐색 시 선택 동의), FCM 푸시 알림 토큰, 광고 ID가 제외된 앱 안정성·이용 통계",
            "2. 기기 권한 및 사진·파일 접근 원칙" to "• 사진·파일(전체 보관함 권한 없음): 서비스는 전체 갤러리 접근 권한(READ_MEDIA_IMAGES 등)을 요청하지 않으며, Android 시스템 선택기에서 사용자가 직접 고른 항목만 일회성으로 전송합니다.\n• 광고 ID 미수집: 앱 내 광고를 포함하지 않으며 Google 광고 ID(AD_ID)를 수집하지 않습니다.\n• 로컬 보안 및 백업 제한: 인증 토큰은 Android Keystore 기반 AES-GCM으로 암호화 저장되며 자동 백업에서 제외됩니다.",
            "3. 제3자 서비스(SDK) 이용 안내" to "• Google Firebase (Cloud Messaging · Analytics): 푸시 알림 전송 및 앱 안정성·품질 분석 (광고 ID 미수집)\n• Kakao Corp. (Kakao Map SDK): 시흥시 공간 지도 타일 및 마커 렌더링",
            "4. 개인정보의 보유 및 파기 (계정 삭제)" to "회원이 앱 내 [마이 → 설정 → 계정 정보 → 회원 탈퇴]를 통해 탈퇴를 신청하면 이메일·이름·연락처 및 기기 내 로그인 세션·캐시·푸시 토큰을 즉시 삭제·무효화합니다. 단, 진행 중인 신청이나 확정된 예약이 있으면 정리 후 탈퇴할 수 있습니다.",
            "5. 이용자의 권리와 문의처" to "이용자는 언제든지 앱 내 프로필 관리·계정 정보·앱 권한 설정에서 자신의 개인정보를 열람·수정·삭제하거나 권한 동의를 철회할 수 있으며, 문의 사항은 [마이 → 설정 → 1:1 문의]로 접수할 수 있습니다.",
        ),
    ),
    Location(
        route = "location",
        title = "위치기반서비스 이용약관",
        sections = listOf(
            "제1조 (목적 및 적용)" to "본 약관은 「다시, 시흥」이 제공하는 시흥시 공간 지도 탐색 기능과 관련하여 개인위치정보의 처리 기준과 이용자의 권리를 규정합니다.",
            "제2조 (위치정보 이용 목적 및 보유 원칙)" to "• 이용 목적: 공간 지도 화면에서 이용자의 현재 위치를 중심으로 주변 빈 상가를 지도에 표시하고 내 위치로 카메라를 이동하기 위해 사용합니다.\n• 선택적 권한: 위치 권한(ACCESS_FINE_LOCATION, ACCESS_COARSE_LOCATION)은 선택 권한이며, 동의하지 않아도 시흥시 지역 필터(정왕·배곧·거북섬)와 지도 이동으로 모든 공간을 탐색할 수 있습니다.\n• 백그라운드 미수집 및 서버 미보관: 앱 사용 중에만 일시적으로 기기 좌표를 참조하며, 백그라운드 위치 추적을 수행하지 않고 실시간 위치 좌표를 서버에 별도 저장하지 않습니다.",
            "제3조 (동의 철회 방법)" to "이용자는 언제든지 Android 기기 설정 또는 앱 내 [마이 → 설정 → 앱 권한 → 설정으로 이동]에서 위치 권한을 해제하여 동의를 철회할 수 있습니다.",
        ),
    ),
}

@Composable
fun DocumentScreen(
    doc: CommonDoc,
    onBack: () -> Unit,
    externalUrl: String? = LegalConfig.urlForDocRoute(doc.route),
) {
    val context = LocalContext.current
    DsSubScreen(title = doc.title, onBack = onBack) {
        Spacer(Modifier.height(16.dp))
        if (externalUrl != null) {
            Text(
                "운영에서 승인한 공식 ${doc.title} 웹 문서로 이동해요.",
                style = DsType.body,
                color = Ds.colors.text,
            )
            Spacer(Modifier.height(16.dp))
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(DsRadius.sm)).background(Ds.colors.surface)
                    .dsClickable(role = Role.Button, onClickLabel = "웹에서 전문 보기") {
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, externalUrl.toUri())) }
                    }
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text("웹에서 전문 보기", style = DsType.caption, color = Ds.colors.textSub)
                Text(externalUrl, style = DsType.bodyBold, color = Ds.colors.pointText)
            }
        } else if (doc.sections.isEmpty()) {
            Text(DOCUMENT_UNAVAILABLE_NOTICE, style = DsType.body, color = Ds.colors.textSub)
        }
        doc.sections.forEach { (h, body) ->
            Spacer(Modifier.height(20.dp))
            Text(h, style = DsType.headingL, color = Ds.colors.text)
            Spacer(Modifier.height(6.dp))
            Text(body, style = DsType.body, color = Ds.colors.textSub)
        }
        Spacer(Modifier.height(24.dp))
    }
}

enum class LicenseKind(val route: String, val title: String, val intro: String, val label: String, val url: String) {
    Apache("apache", "Apache License 2.0", "이 라이브러리는 Apache License 2.0에 따라 배포돼요.\n출처와 라이선스 고지를 함께 표시해요.",
        "apache.org/licenses/LICENSE-2.0", "https://www.apache.org/licenses/LICENSE-2.0"),
    Kakao("kakao", "카카오 개발자 약관", "Kakao Map SDK는 카카오 개발자 사이트의 이용약관과\n운영정책에 따라 사용해요.",
        "developers.kakao.com", "https://developers.kakao.com"),
}

private val libraries = listOf(
    "Jetpack Compose" to LicenseKind.Apache,
    "AndroidX (DataStore · Navigation · Lifecycle)" to LicenseKind.Apache,
    "Kotlin Coroutines · Serialization" to LicenseKind.Apache,
    "Hilt" to LicenseKind.Apache,
    "Retrofit · OkHttp" to LicenseKind.Apache,
    "Coil" to LicenseKind.Apache,
    "Firebase (Messaging · Analytics)" to LicenseKind.Apache,
    "Kakao Map SDK" to LicenseKind.Kakao,
)

@Composable
fun LicensesScreen(onBack: () -> Unit, onOpen: (LicenseKind) -> Unit) {
    DsSubScreen(title = "오픈소스 라이선스", onBack = onBack) {
        Spacer(Modifier.height(8.dp))
        libraries.forEach { (name, kind) -> DsListRow(name, subtitle = kind.title, onClick = { onOpen(kind) }) }
    }
}

@Composable
fun LicenseDetailScreen(kind: LicenseKind, onBack: () -> Unit) {
    val context = LocalContext.current
    DsSubScreen(title = kind.title, onBack = onBack) {
        Spacer(Modifier.height(16.dp))
        Text(kind.intro, style = DsType.body, color = Ds.colors.text)
        Spacer(Modifier.height(16.dp))
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(DsRadius.sm)).background(Ds.colors.surface)
                .dsClickable(role = Role.Button, onClickLabel = "전문 보기") {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, kind.url.toUri())) }
                }
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text("전문 보기", style = DsType.caption, color = Ds.colors.textSub)
            Text(kind.label, style = DsType.bodyBold, color = Ds.colors.pointText)
        }
    }
}

// ── Preview ─────────────────────────────────────────────────
// 함수마다 Light·Dark 두 장이 나온다. 이름 옆 [ ]는 피그마 화면 이름이다.

/** [SET-04 차단한 사용자] 피그마 시안은 빈 목록 화면이다. */
@LightDarkPreview
@Composable
private fun BlockedUsersEmptyPreview() = PreviewTheme {
    BlockedUsersContent(LoadState.Loaded(emptyList()), onBack = {}, onUnblock = {})
}

/** 차단한 사용자 - 목록 (피그마에 없음) */
@LightDarkPreview
@Composable
private fun BlockedUsersPreview() = PreviewTheme {
    BlockedUsersContent(LoadState.Loaded(previewBlockedUsers), onBack = {}, onUnblock = {})
}

/** [SET-05 공지사항] */
@LightDarkPreview
@Composable
private fun NoticesPreview() = PreviewTheme {
    NoticesContent(LoadState.Loaded(previewNotices), onBack = {}, onOpen = {})
}

/** 공지사항 - 불러오는 중 (피그마에 없음) */
@LightDarkPreview
@Composable
private fun NoticesSkeletonPreview() = PreviewTheme {
    NoticesContent(LoadState.Skeleton, onBack = {}, onOpen = {})
}

/** 공지사항 - 불러오기 실패 (피그마에 없음) */
@LightDarkPreview
@Composable
private fun NoticesFailedPreview() = PreviewTheme {
    NoticesContent(LoadState.Failed, onBack = {}, onOpen = {})
}

@Composable
private fun NoticeDetailPreview(id: String) = PreviewTheme {
    NoticeDetailContent(state = LoadState.Loaded(previewNotices.firstOrNull { it.id == id }), onBack = {})
}

/** [SET-05-1 공지 상세 · 정기 점검] */
@LightDarkPreview
@Composable
private fun NoticeDetailMaintenancePreview() = NoticeDetailPreview("n1")

/** [SET-05-2 공지 상세 · 캘린더] */
@LightDarkPreview
@Composable
private fun NoticeDetailCalendarPreview() = NoticeDetailPreview("n2")

/** [SET-05-3 공지 상세 · 약관 개정] */
@LightDarkPreview
@Composable
private fun NoticeDetailPolicyPreview() = NoticeDetailPreview("n3")

/** [SET-05-4 공지 상세 · 이벤트] */
@LightDarkPreview
@Composable
private fun NoticeDetailEventPreview() = NoticeDetailPreview("n4")

/** 공지 상세 - 없는 공지 (피그마에 없음) */
@LightDarkPreview
@Composable
private fun NoticeDetailMissingPreview() = NoticeDetailPreview("deleted")

/** [SET-06 자주 묻는 질문] */
@LightDarkPreview
@Composable
private fun FaqPreview() = PreviewTheme {
    FaqContent(LoadState.Loaded(previewFaqs), onBack = {})
}

/** 자주 묻는 질문 - 모두 접힘 (피그마에 없음) */
@LightDarkPreview
@Composable
private fun FaqCollapsedPreview() = PreviewTheme {
    FaqContent(LoadState.Loaded(previewFaqs), onBack = {}, initialExpanded = -1)
}

@Composable
private fun InquiryPreview(photos: List<String> = emptyList(), initialToast: String? = null) = PreviewTheme {
    InquiryContent(
        busy = false, photos = photos,
        onBack = {}, onAddPhoto = {}, onRemovePhoto = {}, onSend = { _, _, _, _ -> },
        initialToast = initialToast,
    )
}

/** [SET-07 1:1 문의] */
@LightDarkPreview
@Composable
private fun InquiryEmptyPreview() = InquiryPreview()

/** 1:1 문의 - 사진 2장 (피그마에 없음) Preview에서는 실제 사진을 불러오지 않아 회색 칸으로 보인다. */
@LightDarkPreview
@Composable
private fun InquiryPhotosPreview() = InquiryPreview(photos = listOf("preview://1", "preview://2"))

/** [TOAST 문의 전송] */
@LightDarkPreview
@Composable
private fun InquirySentToastPreview() = InquiryPreview(initialToast = "문의를 보냈어요. 답변이 오면 알려 드릴게요")

/** [SET-08 내 신고 내역] */
@LightDarkPreview
@Composable
private fun MyReportsPreview() = PreviewTheme {
    MyReportsContent(LoadState.Loaded(previewMyReports), onBack = {})
}

/** 내 신고 내역 - 없음 (피그마에 없음) */
@LightDarkPreview
@Composable
private fun MyReportsEmptyPreview() = PreviewTheme {
    MyReportsContent(LoadState.Loaded(emptyList()), onBack = {})
}

/** [SET-09 이용약관] */
@LightDarkPreview
@Composable
private fun TermsPreview() = PreviewTheme { DocumentScreen(CommonDoc.Terms, onBack = {}) }

/** [SET-10 개인정보 처리방침] */
@LightDarkPreview
@Composable
private fun PrivacyPreview() = PreviewTheme { DocumentScreen(CommonDoc.Privacy, onBack = {}) }

/** [SET-11 위치기반서비스 이용약관] */
@LightDarkPreview
@Composable
private fun LocationTermsPreview() = PreviewTheme { DocumentScreen(CommonDoc.Location, onBack = {}) }

/** [SET-12 오픈소스 라이선스] */
@LightDarkPreview
@Composable
private fun LicensesPreview() = PreviewTheme { LicensesScreen(onBack = {}, onOpen = {}) }

/** [SET-12-Apache Apache License 2.0] */
@LightDarkPreview
@Composable
private fun ApacheLicensePreview() = PreviewTheme { LicenseDetailScreen(LicenseKind.Apache, onBack = {}) }

/** [SET-12-Kakao 카카오 개발자 약관] */
@LightDarkPreview
@Composable
private fun KakaoLicensePreview() = PreviewTheme { LicenseDetailScreen(LicenseKind.Kakao, onBack = {}) }

package com.dasisiheung.android.feature.common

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
    state: LoadState<T>, onRetry: (() -> Unit)? = null,
    failedText: String = "불러오지 못했어요. 잠시 뒤 다시 시도해 주세요.", content: @Composable (T) -> Unit,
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
        LoadState.Failed -> Column(Modifier.padding(vertical = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(failedText, style = DsType.body, color = Ds.colors.textSub)
            if (onRetry != null) DsButton("다시 시도", onRetry, style = DsButtonStyle.Secondary)
        }
        is LoadState.Loaded -> content(state.data)
    }
}

// ── SET-04 차단한 사용자 ────────────────────────────────────

@Composable
fun BlockedUsersScreen(onBack: () -> Unit, viewModel: BlockedUsersViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    BlockedUsersContent(state = state, onBack = onBack, onUnblock = { id -> viewModel.unblock(id) })
}

/** [BlockedUsersScreen]의 UI. */
@Composable
internal fun BlockedUsersContent(state: LoadState<List<BlockedUser>>, onBack: () -> Unit, onUnblock: (String) -> Unit) {
    SubScreen(title = "차단한 사용자", onBack = onBack, scroll = false) {
        val s = state
        if (s is LoadState.Loaded && s.data.isEmpty()) {
            StatusBody(
                icon = UiR.drawable.ic_block,
                tint = Ds.colors.textSub,
                background = Ds.colors.surface,
                title = "차단한 사용자가 없어요",
                message = "채팅이나 게시글에서 차단하면 여기에 보여요.\n차단을 풀면 다시 메시지를 받을 수 있어요.",
                modifier = Modifier.weight(1f),
            )
        } else {
            Column(Modifier.weight(1f)) {
                LoadContent(s) { list ->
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
    NoticesContent(state = state, onBack = onBack, onOpen = onOpen)
}

/** [NoticesScreen]의 UI. */
@Composable
internal fun NoticesContent(state: LoadState<List<Notice>>, onBack: () -> Unit, onOpen: (String) -> Unit) {
    SubScreen(title = "공지사항", onBack = onBack) {
        Spacer(Modifier.height(8.dp))
        LoadContent(state) { list ->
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
    NoticeDetailContent(noticeId = noticeId, state = state, onBack = onBack)
}

/** [NoticeDetailScreen]의 UI. */
@Composable
internal fun NoticeDetailContent(noticeId: String, state: LoadState<List<Notice>>, onBack: () -> Unit) {
    SubScreen(title = "공지사항", onBack = onBack) {
        Spacer(Modifier.height(16.dp))
        LoadContent(state) { list ->
            val n: Notice? = list.firstOrNull { it.id == noticeId }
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
    SubScreen(title = "자주 묻는 질문", onBack = onBack) {
        Spacer(Modifier.height(8.dp))
        LoadContent(state, onRetry = onRetry) { list ->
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
    val toast = rememberToastState(initialToast)

    SubScreen(
        title = "1:1 문의",
        onBack = onBack,
        toast = toast,
        bottomBar = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DsButton(if (submitted) "사진 다시 보내기" else "문의 보내기", enabled = (submitted || content.isNotBlank()) && !busy, onClick = {
                    onSend(type, content,
                        { content = ""; toast.show("문의를 보냈어요. 답변이 오면 알려 드릴게요") },
                        { message -> toast.show(message) })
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
    SubScreen(title = "내 신고 내역", onBack = onBack) {
        Spacer(Modifier.height(16.dp))
        LoadContent(state, onRetry) { list ->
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
    SubScreen(title = "신고 상세", onBack = onBack) {
        Spacer(Modifier.height(16.dp))
        LoadContent(state, onRetry) { r ->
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
 * 앱 정보의 약관 문서. 본문은 운영에서 승인한 문서(같은 URL의 웹 문서)에서 받는다.
 * 승인된 본문과 버전이 연결되기 전에는 어떤 정책 문구도 싣지 않는다([sections]가 비어 있으면 안내만 보인다).
 */
enum class CommonDoc(val route: String, val title: String, val sections: List<Pair<String, String>> = emptyList()) {
    Terms("terms", "이용약관"),
    Privacy("privacy", "개인정보 처리방침"),
    Location("location", "위치기반서비스 이용약관"),
}

@Composable
fun DocumentScreen(
    doc: CommonDoc,
    onBack: () -> Unit,
    externalUrl: String? = LegalConfig.urlForDocRoute(doc.route),
) {
    val context = LocalContext.current
    SubScreen(title = doc.title, onBack = onBack) {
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
    SubScreen(title = "오픈소스 라이선스", onBack = onBack) {
        Spacer(Modifier.height(8.dp))
        libraries.forEach { (name, kind) -> DsListRow(name, subtitle = kind.title, onClick = { onOpen(kind) }) }
    }
}

@Composable
fun LicenseDetailScreen(kind: LicenseKind, onBack: () -> Unit) {
    val context = LocalContext.current
    SubScreen(title = kind.title, onBack = onBack) {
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
    NoticeDetailContent(noticeId = id, state = LoadState.Loaded(previewNotices), onBack = {})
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

package com.dasisiheung.android.feature.explore

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.repeatOnLifecycle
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dasisiheung.android.core.data.LoadState
import com.dasisiheung.android.core.data.explore.Application
import com.dasisiheung.android.core.data.explore.ApplicationStatus
import com.dasisiheung.android.core.data.explore.ChatMessage
import com.dasisiheung.android.core.data.explore.ChatRoom
import com.dasisiheung.android.core.data.explore.PriceAgreement
import com.dasisiheung.android.core.ui.Ds
import com.dasisiheung.android.core.ui.DsBottomSheet
import com.dasisiheung.android.core.ui.DsButton
import com.dasisiheung.android.core.ui.DsButtonStyle
import com.dasisiheung.android.core.ui.DsDialog
import com.dasisiheung.android.core.ui.DsDivider
import com.dasisiheung.android.core.ui.DsIcon
import com.dasisiheung.android.core.ui.DsIconButton
import com.dasisiheung.android.core.ui.DsSkeleton
import com.dasisiheung.android.core.ui.DsSkeletonShape
import com.dasisiheung.android.core.ui.DsImage
import com.dasisiheung.android.core.ui.DsRadius
import com.dasisiheung.android.core.ui.DsSpace
import com.dasisiheung.android.core.ui.DsStatusBody
import com.dasisiheung.android.core.ui.DsInputField
import com.dasisiheung.android.core.ui.DsToastHost
import com.dasisiheung.android.core.ui.DsTopBar
import com.dasisiheung.android.core.ui.DsType
import com.dasisiheung.android.core.ui.LightDarkPreview
import com.dasisiheung.android.core.ui.PreviewTheme
import com.dasisiheung.android.core.ui.dsClickable
import com.dasisiheung.android.core.ui.dsLoadingSemantics
import com.dasisiheung.android.core.ui.rememberDsToastState
import com.dasisiheung.android.core.ui.R as UiR
import com.dasisiheung.android.core.ui.WonVisualTransformation

/*
 * USR-06 1:1 대화·가격 협의 (+ USR-06 메시지 보낸 뒤, CHAT 가격 제안 보내기, CHAT 대화 메뉴,
 * BLOCK 차단 확인, TOAST 가격 제안 전송, TOAST 차단 완료).
 * '제안 동의하고 신청서 고치기'를 누르면 결과 화면(CHAT 가격 합의 반영)으로 간다.
 */

/** 대화방 밖으로 나가는 길. 신고(02 공통 COM-07)는 호스트가 연결한다. */
data class ChatRoomActions(
    val onBack: () -> Unit,
    /** 신고 대상은 대화 상대(사용자). 서버 신고에 '채팅' 종류가 없어서 상대 회원을 신고한다. */
    val onReport: (memberId: String, name: String) -> Unit,
    val onAgreementApplied: (applicationId: String, agreement: PriceAgreement) -> Unit,
    /** 대화방 위쪽 공간 배너를 누르면 그 공간의 상세로 간다. */
    val onOpenSpace: (spaceId: String) -> Unit = {},
)

/** 대화방 위에 뜨는 시트·확인창. */
internal enum class ChatOverlay { Menu, Proposal, Block }

@Composable
fun ChatRoomScreen(actions: ChatRoomActions, viewModel: ChatRoomViewModel = hiltViewModel()) {
    val room by viewModel.room.collectAsStateWithLifecycle()
    val input by viewModel.input.collectAsStateWithLifecycle()
    val application by viewModel.application.collectAsStateWithLifecycle()
    val blocked by viewModel.blocked.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    // 화면이 보이는 동안만 5초마다 새 메시지를 묻는다.
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(viewModel, lifecycle) {
        lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            while (true) {
                kotlinx.coroutines.delay(CHAT_POLL_MS)
                viewModel.pollNewMessages()
            }
        }
    }
    ChatRoomContent(
        room = room,
        input = input,
        application = application,
        blocked = blocked,
        actions = actions,
        onInput = viewModel::onInput,
        onSend = viewModel::send,
        onAccept = { viewModel.acceptAgreement(actions.onAgreementApplied) },
        onPropose = { price, note, sent -> viewModel.proposePrice(price, note, sent) },
        onBlock = { done -> viewModel.block(done) },
        error = error,
        onErrorShown = viewModel::consumeError,
    )
}

@Composable
internal fun ChatRoomContent(
    room: LoadState<ChatRoom>,
    input: String,
    application: Application?,
    blocked: Boolean,
    actions: ChatRoomActions,
    onInput: (String) -> Unit,
    onSend: () -> Unit,
    onAccept: () -> Unit,
    onPropose: (price: Int, note: String, onSent: () -> Unit) -> Unit,
    onBlock: (onBlocked: () -> Unit) -> Unit,
    initialOverlay: ChatOverlay? = null,
    initialToast: String? = null,
    error: String? = null,
    onErrorShown: () -> Unit = {},
) {
    val c = Ds.colors
    val toast = rememberDsToastState(initialToast)
    LaunchedEffect(error) {
        if (error != null) {
            toast.show(error)
            onErrorShown()
        }
    }
    var overlay by rememberSaveable { mutableStateOf(initialOverlay) }
    val r = (room as? LoadState.Loaded)?.data

    Box(Modifier.fillMaxSize().background(c.bg)) {
        Column(Modifier.fillMaxSize().imePadding()) {
            DsTopBar(
                title = r?.title ?: "대화",
                onBack = actions.onBack,
                actions = { if (r != null) DsIconButton(UiR.drawable.ic_more, contentDescription = "대화 메뉴", onClick = { overlay = ChatOverlay.Menu }) },
            )
            when (room) {
                is LoadState.Loaded -> {
                    val data = room.data
                    // 이 대화가 어느 공간에 대한 것인지 보이고, 누르면 공간 상세로 간다.
                    data.spaceId?.let { id -> SpaceBanner(data.spaceTitle, data.spaceThumbnailUrl, onClick = { actions.onOpenSpace(id) }) }
                    // 합의안은 승인 전(검토 중) 신청에만 반영할 수 있다. 취소·확정된 신청이면 띠를 숨긴다.
                    val editable = application == null || application.status == ApplicationStatus.REVIEWING
                    if (data.agreement != null && data.applicationId != null && editable) AgreementBand(data.agreement!!, onAccept)
                    Messages(data, Modifier.weight(1f))
                    Composer(
                        input, onInput, onSend, blocked,
                        canPropose = data.negotiable,
                        onPropose = { overlay = ChatOverlay.Proposal },
                    )
                }
                LoadState.Skeleton -> ChatSkeleton(Modifier.weight(1f))
                LoadState.Failed -> DsStatusBody(
                    UiR.drawable.ic_wifi_off, c.danger, c.surface,
                    "대화를 불러오지 못했어요", "연결 상태를 확인하고 다시 들어와 주세요.", Modifier.weight(1f),
                )
                LoadState.Pending -> Spacer(Modifier.weight(1f))
            }
        }
        DsToastHost(toast, bottomPadding = 84.dp)
    }

    when (overlay) {
        // CHAT 대화 메뉴: 신고하기 · 차단하기 · 닫기.
        ChatOverlay.Menu -> DsBottomSheet(onDismiss = { overlay = null }, title = null) {
            SheetActionRow(UiR.drawable.ic_flag, "신고하기") {
                overlay = null
                val memberId = r?.counterpartId
                if (r != null && memberId != null) actions.onReport(memberId, r.counterpartName.ifBlank { r.title })
                else toast.show("신고할 대상을 확인하지 못했어요. 잠시 뒤 다시 시도해 주세요")
            }
            SheetActionRow(UiR.drawable.ic_block, "차단하기", danger = true) { overlay = ChatOverlay.Block }
            Spacer(Modifier.height(12.dp))
            DsButton("닫기", { overlay = null }, style = DsButtonStyle.Secondary)
        }
        ChatOverlay.Proposal -> ProposalSheet(
            initialPrice = r?.agreement?.price ?: application?.proposedPrice,
            application = application,
            onDismiss = { overlay = null },
            onSend = { price, note ->
                overlay = null
                onPropose(price, note) { toast.show("가격 제안을 보냈어요") }
            },
        )
        // BLOCK 차단 확인.
        ChatOverlay.Block -> DsDialog(
            title = "이 사용자를 차단할까요?",
            message = "서로 메시지를 보낼 수 없고 상대의 게시글이 보이지 않아요. 설정 > 차단한 사용자에서 풀 수 있어요.",
            confirmLabel = "차단하기",
            onConfirm = {
                overlay = null
                onBlock { toast.show("차단했어요. 이제 메시지를 받지 않아요") }
            },
            onDismiss = { overlay = null },
            destructive = true,
        )
        null -> Unit
    }
}

/** 상단 '최종 합의안' 띠(color/point-tint). */
@Composable
private fun AgreementBand(agreement: PriceAgreement, onAccept: () -> Unit) {
    val c = Ds.colors
    Column(
        Modifier.fillMaxWidth().background(c.pointTint).padding(horizontal = DsSpace.gutter, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DsIcon(UiR.drawable.ic_tag, tint = c.pointText, size = 18.dp)
            Text("최종 합의안 · ${formatWon(agreement.price)}", style = DsType.heading, color = c.text)
        }
        Text(agreement.note, style = DsType.caption, color = c.textSub)
        DsButton("제안 동의하고 신청서 고치기", onAccept, Modifier.height(44.dp))
    }
}

/**
 * 말풍선 목록. 아래부터 쌓는 역방향 목록이라 키보드가 열리고 닫혀도, 새 메시지가 와도 맨 아래(최신)에 붙어 있다.
 */
@Composable
private fun Messages(room: ChatRoom, modifier: Modifier) {
    val list = rememberLazyListState()
    // 내가 보낸 메시지가 붙으면 위로 올려 봤던 중이라도 최신으로 내린다.
    LaunchedEffect(room.messages.lastOrNull()?.id) { if (room.messages.lastOrNull()?.mine == true) list.animateScrollToItem(0) }
    LazyColumn(
        modifier.fillMaxWidth(),
        state = list,
        reverseLayout = true,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(DsSpace.gutter),
        // 메시지가 적어도 입력줄 바로 위에 붙도록 아래 정렬.
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.Bottom),
    ) {
        val reversed = room.messages.asReversed()
        reversed.forEachIndexed { i, m ->
            item(key = m.id) {
                Bubble(m, read = m.mine && (m.id.toLongOrNull() ?: Long.MAX_VALUE) <= (room.counterpartLastReadMessageId ?: -1L))
            }
            // 역방향 목록이라 이 메시지 '다음'(더 오래된 것)이 다른 날이면 이 메시지 위에 그날 날짜를 붙인다.
            val older = reversed.getOrNull(i + 1)
            if (m.date.isNotEmpty() && (older == null || older.date != m.date)) {
                item(key = "date-${m.id}") { DateDivider(m.date) }
            }
        }
        // 날짜 없는 메시지만 있거나 비어 있을 때는 방 날짜를 맨 위에 보인다.
        if (room.messages.none { it.date.isNotEmpty() }) item(key = "date") { DateDivider(room.date) }
    }
}

@Composable
private fun DateDivider(date: String) {
    Text(date, style = DsType.caption, color = Ds.colors.textSub, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp))
}

/** 말풍선 하나. 내 메시지는 오른쪽 주황, 상대 메시지는 왼쪽 회색. 시간은 말풍선 바깥 아래. */
@Composable
private fun Bubble(m: ChatMessage, read: Boolean = false) {
    val c = Ds.colors
    val shape = if (m.mine) RoundedCornerShape(18.dp, 18.dp, 4.dp, 18.dp) else RoundedCornerShape(18.dp, 18.dp, 18.dp, 4.dp)
    Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {
            contentDescription = "${if (m.mine) "내 메시지" else "상대 메시지"}, ${m.text}, ${m.time}${if (read) ", 읽음" else ""}"
        },
        horizontalArrangement = Arrangement.spacedBy(6.dp, if (m.mine) Alignment.End else Alignment.Start),
        verticalAlignment = Alignment.Bottom,
    ) {
        if (m.mine) Column(horizontalAlignment = Alignment.End) {
            // 상대가 읽은 내 메시지에는 시간 위에 "읽음"을 붙인다(카톡의 숫자 1 대신).
            if (read) Text("읽음", style = DsType.caption, color = c.point)
            Text(m.time, style = DsType.caption, color = c.textSub)
        }
        Box(
            Modifier.widthIn(max = 256.dp).weight(1f, fill = false).clip(shape)
                .background(if (m.mine) c.point else c.surface).padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Text(m.text, style = DsType.body, color = if (m.mine) c.onPoint else c.text)
        }
        if (!m.mine) Text(m.time, style = DsType.caption, color = c.textSub)
    }
}

/** 대화방 위쪽 '이 공간에 대한 대화' 배너: 대표 사진 + 공간 이름 + 공간 보기. */
@Composable
private fun SpaceBanner(title: String, thumbnailUrl: String?, onClick: () -> Unit) {
    val c = Ds.colors
    Row(
        Modifier.fillMaxWidth().padding(horizontal = DsSpace.gutter, vertical = 8.dp)
            .clip(RoundedCornerShape(DsRadius.sm)).background(c.surface)
            .dsClickable(onClickLabel = "공간 상세 보기", onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        DsImage(thumbnailUrl, Modifier.size(40.dp), corner = 8.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("이 공간에 대한 대화", style = DsType.caption, color = c.textSub)
            Text(title, style = DsType.labelBold, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text("공간 보기", style = DsType.captionStrong, color = c.pointText)
        DsIcon(UiR.drawable.ic_chevron_right, tint = c.textSub, size = 16.dp)
    }
}

/** 입력줄: 가격 제안(+) · 메시지 입력 · 보내기. 차단한 뒤에는 막힌다. */
@Composable
private fun Composer(input: String, onInput: (String) -> Unit, onSend: () -> Unit, blocked: Boolean, canPropose: Boolean = true, onPropose: () -> Unit) {
    val c = Ds.colors
    val canSend = input.isNotBlank() && !blocked
    DsDivider()
    // 차단한 상대: 입력줄 대신 안내를 보여 준다. 설정 > 차단한 사용자에서 풀면 다시 쓸 수 있다.
    if (blocked) {
        Box(
            Modifier.fillMaxWidth().background(c.surface).navigationBarsPadding().padding(horizontal = DsSpace.gutter, vertical = 18.dp)
                .semantics { contentDescription = "차단하여 메시지를 주고받을 수 없어요" },
            contentAlignment = Alignment.Center,
        ) {
            Text("차단하여 메시지를 주고받을 수 없어요", style = DsType.captionStrong, color = c.textSub, textAlign = TextAlign.Center)
        }
        return
    }
    Row(
        Modifier.fillMaxWidth().background(c.bg).navigationBarsPadding().padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // 가격 협의를 받지 않는 공간이면 가격 제안(+)을 두지 않는다.
        if (canPropose) {
            DsIconButton(
                UiR.drawable.ic_plus, contentDescription = "가격 제안", onClick = { if (!blocked) onPropose() },
                tint = if (blocked) c.inactive else c.text, iconSize = 22.dp,
            )
        }
        Box(
            Modifier.weight(1f).heightIn(min = 44.dp).clip(CircleShape).background(c.surface).padding(horizontal = 16.dp, vertical = 11.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            BasicTextField(
                value = input,
                onValueChange = onInput,
                enabled = !blocked,
                textStyle = DsType.body.copy(color = c.text),
                cursorBrush = SolidColor(c.point),
                maxLines = 4,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { onSend() }),
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "메시지 입력" },
                decorationBox = { inner ->
                    if (input.isEmpty()) {
                        Text(if (blocked) "차단한 사용자예요" else "메시지 입력", style = DsType.body, color = c.textSub)
                    }
                    inner()
                },
            )
        }
        Box(
            Modifier.size(48.dp).clip(CircleShape).background(if (canSend) c.point else c.point.copy(alpha = 0.4f))
                .dsClickable(enabled = canSend, onClick = onSend).semantics { contentDescription = "보내기" },
            contentAlignment = Alignment.Center,
        ) { DsIcon(UiR.drawable.ic_send, tint = c.onPoint, size = 20.dp) }
    }
}

/** CHAT 가격 제안 보내기: 제안 금액(천 단위 콤마) + 포함 조건 + 이용 기간. */
@Composable
internal fun ProposalSheet(initialPrice: Int?, application: Application?, onDismiss: () -> Unit, onSend: (Int, String) -> Unit) {
    val c = Ds.colors
    var price by rememberSaveable { mutableStateOf(initialPrice?.toString().orEmpty()) }
    var note by rememberSaveable { mutableStateOf("") }
    DsBottomSheet(onDismiss = onDismiss, title = "가격 제안") {
        DsInputField(
            price, { v -> price = v.filter(Char::isDigit).trimStart('0').take(9) },
            label = application?.let { "제안 금액 (${it.days}일 전체)" } ?: "제안 금액",
            placeholder = "금액을 적어 주세요",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            visualTransformation = WonVisualTransformation,
        )
        Spacer(Modifier.height(12.dp))
        DsInputField(note, { note = it.take(100) }, label = "포함 조건", placeholder = "예: 빔 프로젝터 무료 사용, 퇴실 시 원상복구 사진")
        if (application != null) {
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
                Text("이용 기간", style = DsType.caption, color = c.textSub, modifier = Modifier.weight(1f))
                Text(formatApplyRange(application.start, application.end), style = DsType.bodyStrong, color = c.text)
            }
        }
        Spacer(Modifier.height(12.dp))
        Text("창작자가 동의하면 신청서의 금액과 조건이 바로 바뀌어요.", style = DsType.caption, color = c.textSub)
        Spacer(Modifier.height(12.dp))
        DsButton("제안 보내기", { price.toIntOrNull()?.let { onSend(it, note.trim()) } }, enabled = price.toIntOrNull() != null)
    }
}

@Composable
private fun ChatSkeleton(modifier: Modifier) {
    Column(
        modifier.fillMaxWidth().padding(DsSpace.gutter).dsLoadingSemantics(),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.Bottom),
    ) {
        DsSkeleton(Modifier.fillMaxWidth(0.7f).height(64.dp), DsSkeletonShape.Box)
        DsSkeleton(Modifier.fillMaxWidth(0.6f).height(44.dp).align(Alignment.End), DsSkeletonShape.Box)
        DsSkeleton(Modifier.fillMaxWidth(0.7f).height(64.dp), DsSkeletonShape.Box)
    }
}

// ── Preview ─────────────────────────────────────────────────
// 함수마다 Light·Dark 두 장이 나온다. 이름 옆 [ ]는 피그마 화면 이름이다.
// 시트(대화 메뉴 · 가격 제안)는 Interactive 모드에서 열려 보인다.

private val previewChatActions = ChatRoomActions({}, { _, _ -> }, { _, _ -> })

@Composable
private fun ChatPreview(
    room: ChatRoom = previewChatRoom,
    blocked: Boolean = false,
    overlay: ChatOverlay? = null,
    toast: String? = null,
) = PreviewTheme {
    ChatRoomContent(
        LoadState.Loaded(room), "", previewReviewing, blocked, previewChatActions,
        {}, {}, {}, { _, _, _ -> }, {}, initialOverlay = overlay, initialToast = toast,
    )
}

/** [USR-06 1:1 대화·가격 협의] */
@LightDarkPreview
@Composable
private fun ChatRoomPreview() = ChatPreview()

/** [USR-06 메시지 보낸 뒤] */
@LightDarkPreview
@Composable
private fun ChatRoomSentPreview() = ChatPreview(
    room = previewChatRoom.copy(messages = previewChatRoom.messages.drop(1) + ChatMessage("m5", true, "좋아요, 신청서도 85,000원으로 고쳐서 다시 보낼게요.", "10:43")),
)

/** [CHAT 가격 제안 보내기] */
@LightDarkPreview
@Composable
private fun ChatProposalPreview() = ChatPreview(overlay = ChatOverlay.Proposal)

/** [CHAT 대화 메뉴] */
@LightDarkPreview
@Composable
private fun ChatMenuPreview() = ChatPreview(overlay = ChatOverlay.Menu)

/** [BLOCK 차단 확인] */
@LightDarkPreview
@Composable
private fun ChatBlockPreview() = ChatPreview(overlay = ChatOverlay.Block)

/** [TOAST 가격 제안 전송] */
@LightDarkPreview
@Composable
private fun ChatProposalToastPreview() = ChatPreview(toast = "가격 제안을 보냈어요")

/** [TOAST 차단 완료] */
@LightDarkPreview
@Composable
private fun ChatBlockedToastPreview() = ChatPreview(blocked = true, toast = "차단했어요. 이제 메시지를 받지 않아요")

/** 대화방 - 불러오는 중 (피그마에 없음) */
@LightDarkPreview
@Composable
private fun ChatSkeletonPreview() = PreviewTheme {
    ChatRoomContent(LoadState.Skeleton, "", null, false, previewChatActions, {}, {}, {}, { _, _, _ -> }, {})
}

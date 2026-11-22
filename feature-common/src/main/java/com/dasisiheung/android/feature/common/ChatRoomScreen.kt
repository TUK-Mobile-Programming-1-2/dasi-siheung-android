package com.dasisiheung.android.feature.common

import com.dasisiheung.android.core.data.LoadState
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.dasisiheung.android.core.data.common.ChatMessage
import com.dasisiheung.android.core.data.common.Conversation
import com.dasisiheung.android.core.ui.Ds
import com.dasisiheung.android.core.ui.DsBottomSheet
import com.dasisiheung.android.core.ui.DsButton
import com.dasisiheung.android.core.ui.DsButtonStyle
import com.dasisiheung.android.core.ui.DsDialog
import com.dasisiheung.android.core.ui.DsDivider
import com.dasisiheung.android.core.ui.DsIcon
import com.dasisiheung.android.core.ui.DsIconButton
import com.dasisiheung.android.core.ui.DsImage
import com.dasisiheung.android.core.ui.DsRadius
import com.dasisiheung.android.core.ui.DsSkeleton
import com.dasisiheung.android.core.ui.DsSkeletonShape
import com.dasisiheung.android.core.ui.DsSpace
import com.dasisiheung.android.core.ui.DsToastHost
import com.dasisiheung.android.core.ui.DsTopBar
import com.dasisiheung.android.core.ui.DsType
import com.dasisiheung.android.core.ui.dsClickable
import com.dasisiheung.android.core.ui.dsLoadingSemantics
import com.dasisiheung.android.core.ui.rememberDsToastState
import com.dasisiheung.android.core.ui.rememberReduceMotion
import com.dasisiheung.android.core.ui.R as UiR
import kotlinx.coroutines.delay

/** 대화방 밖으로 나가는 길. 신고(02 공통 COM-07)는 호스트가 연결한다. */
data class ChatRoomActions(
    val onBack: () -> Unit,
    val onReport: (kind: String, id: String, title: String) -> Unit,
    /** 대화방 위쪽 공간 배너를 누르면 그 공간의 상세로 간다. null이면 배너만 보이고 누를 수 없다. */
    val onOpenSpace: ((spaceId: String) -> Unit)? = null,
)

internal enum class ChatRoomOverlay { Menu, Block }

@Composable
fun ChatRoomScreen(
    actions: ChatRoomActions,
    viewModel: ChatRoomViewModel = hiltViewModel(),
) {
    val conversation by viewModel.conversation.collectAsStateWithLifecycle()
    val messagesState by viewModel.messages.collectAsStateWithLifecycle()
    val input by viewModel.input.collectAsStateWithLifecycle()
    val sending by viewModel.sending.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val hasOlder by viewModel.hasOlder.collectAsStateWithLifecycle()
    val loadingOlder by viewModel.loadingOlder.collectAsStateWithLifecycle()
    val olderFailed by viewModel.olderFailed.collectAsStateWithLifecycle()

    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(viewModel, lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                delay(CHAT_POLL_MS)
                viewModel.pollNewMessages()
            }
        }
    }

    ChatRoomContent(
        conversation = conversation,
        messagesState = messagesState,
        input = input,
        sending = sending,
        actions = actions,
        onInput = viewModel::onInput,
        onSend = viewModel::send,
        onBlock = viewModel::block,
        onReload = {
            viewModel.loadConversation()
            viewModel.loadMessages()
        },
        error = error,
        onErrorShown = viewModel::consumeError,
        onVisibleMessages = viewModel::visibleMessagesChanged,
        hasOlder = hasOlder,
        loadingOlder = loadingOlder,
        olderFailed = olderFailed,
        onLoadOlder = { viewModel.loadOlder() },
        onAutoLoadOlder = { viewModel.loadOlder(auto = true) },
    )
}

@Composable
internal fun ChatRoomContent(
    conversation: Conversation?,
    messagesState: LoadState<List<ChatMessage>>,
    input: String,
    sending: Boolean,
    actions: ChatRoomActions,
    onInput: (String) -> Unit,
    onSend: () -> Unit,
    onBlock: (onBlocked: () -> Unit) -> Unit = {},
    onReload: () -> Unit = {},
    error: String? = null,
    onErrorShown: () -> Unit = {},
    onVisibleMessages: suspend (Long?) -> Unit = {},
    hasOlder: Boolean = false,
    loadingOlder: Boolean = false,
    olderFailed: Boolean = false,
    onLoadOlder: () -> Unit = {},
    onAutoLoadOlder: () -> Unit = onLoadOlder,
) {
    val c = Ds.colors
    val toast = rememberDsToastState()
    LaunchedEffect(error) {
        if (error != null) {
            toast.show(error)
            onErrorShown()
        }
    }
    var overlay by rememberSaveable { mutableStateOf<ChatRoomOverlay?>(null) }

    Box(Modifier.fillMaxSize().background(c.bg)) {
        Column(Modifier.fillMaxSize().imePadding()) {
            DsTopBar(
                title = conversation?.title ?: "1:1 대화",
                onBack = actions.onBack,
                actions = {
                    // 대화 정보를 받기 전에는 신고·차단할 대상이 없어 메뉴를 두지 않는다(창작자 대화방과 같다).
                    if (conversation != null) DsIconButton(
                        UiR.drawable.ic_more,
                        contentDescription = "대화 메뉴",
                        onClick = { overlay = ChatRoomOverlay.Menu },
                    )
                },
            )
            val contextDesc = conversation?.context
            val spaceId = conversation?.spaceId
            // 이 대화가 어느 공간에 대한 것인지 보이고, 누르면 공간 상세로 간다(창작자 대화방과 같다).
            if (spaceId != null) {
                SpaceBanner(contextDesc?.ifBlank { null } ?: "공간", conversation.spaceThumbnailUrl, actions.onOpenSpace?.let { open -> { open(spaceId) } })
            } else if (!contextDesc.isNullOrBlank()) {
                Row(
                    Modifier.fillMaxWidth().background(c.surface).padding(horizontal = DsSpace.gutter, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(contextDesc, style = DsType.caption, color = c.textSub)
                }
                DsDivider()
            }
            when (messagesState) {
                is LoadState.Loaded -> {
                    val messages = messagesState.data
                    if (messages.isEmpty()) {
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Text("대화를 시작해 보세요", style = DsType.body, color = c.textSub)
                        }
                    } else {
                        MessagesList(
                            messages = messages,
                            counterpartLastRead = conversation?.counterpartLastReadMessageId ?: 0L,
                            onVisibleMessages = onVisibleMessages,
                            hasOlder = hasOlder,
                            loadingOlder = loadingOlder,
                            olderFailed = olderFailed,
                            onLoadOlder = onLoadOlder,
                            onAutoLoadOlder = onAutoLoadOlder,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Composer(
                        input = input,
                        onInput = onInput,
                        onSend = onSend,
                        sending = sending,
                        blocked = conversation?.blocked == true,
                    )
                }
                LoadState.Skeleton, LoadState.Pending -> {
                    ChatRoomSkeleton(Modifier.weight(1f))
                    Composer(
                        input = input,
                        onInput = onInput,
                        onSend = onSend,
                        sending = sending,
                        blocked = conversation?.blocked == true,
                    )
                }
                LoadState.Failed -> {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(DsSpace.gutter).semantics { liveRegion = LiveRegionMode.Polite },
                        ) {
                            Text("대화를 불러오지 못했어요", style = DsType.heading, color = c.text)
                            Text("연결 상태를 확인하고 다시 들어와 주세요.", style = DsType.caption, color = c.textSub)
                            Spacer(Modifier.height(4.dp))
                            DsButton("다시 시도", onReload, Modifier.widthIn(max = 200.dp), style = DsButtonStyle.Secondary)
                        }
                    }
                }
            }
        }
        DsToastHost(toast, bottomPadding = 84.dp)
    }

    when (overlay) {
        ChatRoomOverlay.Menu -> DsBottomSheet(onDismiss = { overlay = null }, title = null) {
            SheetActionRow(UiR.drawable.ic_flag, "신고하기") {
                overlay = null
                // 서버 신고 대상에 '채팅' 종류가 없어서 대화 상대 회원을 신고한다(창작자 대화방과 같다).
                val memberId = conversation?.counterpartId
                if (conversation != null && memberId != null) actions.onReport(ReportKinds.USER, memberId, conversation.title)
                else toast.show("신고할 대상을 확인하지 못했어요. 잠시 뒤 다시 시도해 주세요")
            }
            SheetActionRow(UiR.drawable.ic_block, "차단하기", danger = true) {
                if (conversation?.counterpartId != null) overlay = ChatRoomOverlay.Block
                else { overlay = null; toast.show("차단할 상대를 확인하지 못했어요. 잠시 뒤 다시 시도해 주세요") }
            }
            Spacer(Modifier.height(12.dp))
            DsButton("닫기", { overlay = null }, style = DsButtonStyle.Secondary)
        }
        ChatRoomOverlay.Block -> DsDialog(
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

@Composable
private fun SheetActionRow(icon: Int, label: String, danger: Boolean = false, onClick: () -> Unit) {
    val c = Ds.colors
    val tint = if (danger) c.danger else c.text
    Row(
        Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(8.dp))
            .dsClickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        DsIcon(icon, tint = tint, size = 22.dp)
        Text(label, style = DsType.bodyStrong, color = tint)
    }
}

@Composable
private fun MessagesList(
    messages: List<ChatMessage>,
    counterpartLastRead: Long,
    onVisibleMessages: suspend (Long?) -> Unit,
    hasOlder: Boolean,
    loadingOlder: Boolean,
    olderFailed: Boolean,
    onLoadOlder: () -> Unit,
    onAutoLoadOlder: () -> Unit,
    modifier: Modifier,
) {
    val listState = rememberLazyListState()
    val owner = LocalLifecycleOwner.current
    val visibleCallback by androidx.compose.runtime.rememberUpdatedState(onVisibleMessages)
    LaunchedEffect(listState, owner) {
        owner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            try {
                snapshotFlow {
                    val layout = listState.layoutInfo
                    layout.visibleItemsInfo.filter {
                        it.size > 0 && it.offset < layout.viewportEndOffset && it.offset + it.size > layout.viewportStartOffset
                    }.mapNotNull { it.key.toString().toLongOrNull() }.maxOrNull()
                }.distinctUntilChanged().collect { visibleCallback(it) }
            } finally {
                visibleCallback(null)
            }
        }
    }
    val reduceMotion = rememberReduceMotion()
    val reversed = remember(messages) { messages.asReversed() }
    val latestId = messages.lastOrNull()?.id
    LaunchedEffect(latestId) {
        if (messages.isNotEmpty()) {
            if (reduceMotion) listState.scrollToItem(0) else listState.animateScrollToItem(0)
        }
    }
    // 역방향 목록이라 맨 끝이 가장 오래된 쪽이다. 그 근처에 닿으면 지난 메시지를 한 페이지 더 부른다.
    val nearOldest by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            info.totalItemsCount > 0 && (info.visibleItemsInfo.lastOrNull()?.index ?: 0) >= info.totalItemsCount - 3
        }
    }
    // 실패한 뒤에는 자동으로 다시 부르지 않는다(ViewModel도 막는다). 위쪽 줄을 눌러 다시 시도한다.
    LaunchedEffect(nearOldest, hasOlder, loadingOlder, olderFailed) {
        if (nearOldest && hasOlder && !loadingOlder && !olderFailed) onAutoLoadOlder()
    }
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        state = listState,
        reverseLayout = true,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(DsSpace.gutter),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.Bottom),
    ) {
        reversed.forEachIndexed { i, message ->
            item(key = message.id, contentType = if (message.mine) "mine" else "theirs") {
                MessageBubble(message, read = message.readBy(counterpartLastRead))
            }
            // 역방향 목록이라 '다음'(더 오래된) 메시지가 다른 날이면 이 메시지 위에 그날 날짜를 붙인다.
            val older = reversed.getOrNull(i + 1)
            if (message.date.isNotEmpty() && (older == null || older.date != message.date)) {
                item(key = "date-${message.id}", contentType = "date") { DateDivider(message.date) }
            }
        }
        if (hasOlder) item(key = "older-messages", contentType = "loader") {
            OlderMessagesLoader(loading = loadingOlder, failed = olderFailed, onClick = onLoadOlder)
        }
    }
}

@Composable
private fun OlderMessagesLoader(loading: Boolean, failed: Boolean, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
        Text(
            when {
                loading -> "이전 메시지를 불러오는 중…"
                failed -> "이전 메시지를 불러오지 못했어요 · 다시 시도"
                else -> "이전 메시지 더 보기"
            },
            style = DsType.caption,
            color = Ds.colors.textSub,
            modifier = if (loading) Modifier else Modifier.dsClickable(onClick = onClick, onClickLabel = "이전 메시지 더 보기"),
        )
    }
}

@Composable
private fun DateDivider(date: String) {
    Text(
        date, style = DsType.caption, color = Ds.colors.textSub, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
    )
}

@Composable
private fun MessageBubble(m: ChatMessage, read: Boolean = false) {
    val c = Ds.colors
    val shape = if (m.mine) {
        RoundedCornerShape(18.dp, 18.dp, 4.dp, 18.dp)
    } else {
        RoundedCornerShape(18.dp, 18.dp, 18.dp, 4.dp)
    }
    Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {
            contentDescription = "${if (m.mine) "내 메시지" else "상대 메시지"}, ${m.content}, ${m.time}${if (read) ", 읽음" else ""}"
        },
        horizontalArrangement = Arrangement.spacedBy(6.dp, if (m.mine) Alignment.End else Alignment.Start),
        verticalAlignment = Alignment.Bottom,
    ) {
        if (m.mine) Column(horizontalAlignment = Alignment.End) {
            // 상대가 읽은 내 메시지에는 시간 위에 "읽음"을 붙인다(창작자 대화방과 같은 모양).
            if (read) Text("읽음", style = DsType.caption, color = c.point)
            if (m.time.isNotBlank()) Text(m.time, style = DsType.caption, color = c.textSub)
        }
        Box(
            Modifier.widthIn(max = 256.dp).weight(1f, fill = false).clip(shape)
                .background(if (m.mine) c.point else c.surface)
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Text(m.content, style = DsType.body, color = if (m.mine) c.onPoint else c.text)
        }
        if (!m.mine && m.time.isNotBlank()) {
            Text(m.time, style = DsType.caption, color = c.textSub)
        }
    }
}

/** 대화 중인 공간. [onClick]이 null이면 누를 수 없는 안내 줄이다. */
@Composable
private fun SpaceBanner(title: String, thumbnailUrl: String?, onClick: (() -> Unit)?) {
    val c = Ds.colors
    Row(
        Modifier.fillMaxWidth().padding(horizontal = DsSpace.gutter, vertical = 8.dp)
            .clip(RoundedCornerShape(DsRadius.sm)).background(c.surface)
            .then(if (onClick != null) Modifier.dsClickable(onClickLabel = "공간 상세 보기", onClick = onClick) else Modifier)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        DsImage(thumbnailUrl, Modifier.size(40.dp), corner = 8.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("이 공간에 대한 대화", style = DsType.caption, color = c.textSub)
            Text(title, style = DsType.labelBold, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (onClick != null) {
            Text("공간 보기", style = DsType.captionStrong, color = c.pointText)
            DsIcon(UiR.drawable.ic_chevron_right, tint = c.textSub, size = 16.dp)
        }
    }
}

@Composable
private fun Composer(
    input: String,
    onInput: (String) -> Unit,
    onSend: () -> Unit,
    sending: Boolean,
    blocked: Boolean = false,
) {
    val c = Ds.colors
    val canSend = input.isNotBlank() && !sending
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
        Modifier.fillMaxWidth().background(c.bg).navigationBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier.weight(1f).heightIn(min = 48.dp).clip(CircleShape).background(c.surface).padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            BasicTextField(
                value = input,
                onValueChange = onInput,
                textStyle = DsType.body.copy(color = c.text),
                cursorBrush = SolidColor(c.point),
                maxLines = 4,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { if (canSend) onSend() }),
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "메시지 입력" },
                decorationBox = { inner ->
                    if (input.isEmpty()) {
                        Text("메시지 입력", style = DsType.body, color = c.textSub)
                    }
                    inner()
                },
            )
        }
        Box(
            Modifier.size(48.dp).clip(CircleShape).background(if (canSend) c.point else c.point.copy(alpha = 0.4f))
                .dsClickable(enabled = canSend, onClick = onSend).semantics { contentDescription = "보내기" },
            contentAlignment = Alignment.Center,
        ) {
            DsIcon(UiR.drawable.ic_send, tint = c.onPoint, size = 20.dp)
        }
    }
}

@Composable
private fun ChatRoomSkeleton(modifier: Modifier) {
    Column(
        modifier.fillMaxWidth().padding(DsSpace.gutter).dsLoadingSemantics(),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.Bottom),
    ) {
        DsSkeleton(Modifier.fillMaxWidth(0.7f).height(64.dp), DsSkeletonShape.Box)
        DsSkeleton(Modifier.fillMaxWidth(0.6f).height(44.dp).align(Alignment.End), DsSkeletonShape.Box)
        DsSkeleton(Modifier.fillMaxWidth(0.7f).height(64.dp), DsSkeletonShape.Box)
    }
}

package com.dasisiheung.android.feature.common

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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import com.dasisiheung.android.core.ui.DsDivider
import com.dasisiheung.android.core.ui.DsIcon
import com.dasisiheung.android.core.ui.DsIconButton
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
)

internal enum class ChatRoomOverlay { Menu }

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
        onReload = {
            viewModel.loadConversation()
            viewModel.loadMessages()
        },
        error = error,
        onErrorShown = viewModel::consumeError,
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
    onReload: () -> Unit = {},
    error: String? = null,
    onErrorShown: () -> Unit = {},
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
                    DsIconButton(
                        UiR.drawable.ic_more,
                        contentDescription = "대화 메뉴",
                        onClick = { overlay = ChatRoomOverlay.Menu },
                    )
                },
            )
            val contextDesc = conversation?.context
            if (!contextDesc.isNullOrBlank()) {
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
                        MessagesList(messages = messages, modifier = Modifier.weight(1f))
                    }
                    Composer(
                        input = input,
                        onInput = onInput,
                        onSend = onSend,
                        sending = sending,
                    )
                }
                LoadState.Skeleton, LoadState.Pending -> {
                    ChatRoomSkeleton(Modifier.weight(1f))
                    Composer(
                        input = input,
                        onInput = onInput,
                        onSend = onSend,
                        sending = sending,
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
        ChatRoomOverlay.Menu -> DsBottomSheet(onDismiss = { overlay = null }, title = "대화 메뉴") {
            SheetActionRow(UiR.drawable.ic_flag, "신고하기") {
                overlay = null
                val targetId = conversation?.id.orEmpty()
                val targetTitle = conversation?.title ?: "대화 상대"
                actions.onReport(ReportKinds.CHAT, targetId, targetTitle)
            }
            Spacer(Modifier.height(12.dp))
            DsButton("닫기", { overlay = null }, style = DsButtonStyle.Secondary)
        }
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
private fun MessagesList(messages: List<ChatMessage>, modifier: Modifier) {
    val listState = rememberLazyListState()
    val reduceMotion = rememberReduceMotion()
    val reversed = remember(messages) { messages.asReversed() }
    val latestId = messages.lastOrNull()?.id
    LaunchedEffect(latestId) {
        if (messages.isNotEmpty()) {
            if (reduceMotion) listState.scrollToItem(0) else listState.animateScrollToItem(0)
        }
    }
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        state = listState,
        reverseLayout = true,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(DsSpace.gutter),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.Bottom),
    ) {
        items(
            items = reversed,
            key = { it.id },
            contentType = { if (it.mine) "mine" else "theirs" },
        ) { message ->
            MessageBubble(message)
        }
    }
}

@Composable
private fun MessageBubble(m: ChatMessage) {
    val c = Ds.colors
    val shape = if (m.mine) {
        RoundedCornerShape(18.dp, 18.dp, 4.dp, 18.dp)
    } else {
        RoundedCornerShape(18.dp, 18.dp, 18.dp, 4.dp)
    }
    Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {
            contentDescription = "${if (m.mine) "내 메시지" else "상대 메시지"}, ${m.content}, ${m.time}"
        },
        horizontalArrangement = Arrangement.spacedBy(6.dp, if (m.mine) Alignment.End else Alignment.Start),
        verticalAlignment = Alignment.Bottom,
    ) {
        if (m.mine && m.time.isNotBlank()) {
            Text(m.time, style = DsType.caption, color = c.textSub)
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

@Composable
private fun Composer(
    input: String,
    onInput: (String) -> Unit,
    onSend: () -> Unit,
    sending: Boolean,
) {
    val c = Ds.colors
    val canSend = input.isNotBlank() && !sending
    DsDivider()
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

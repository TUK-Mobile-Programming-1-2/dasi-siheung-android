package com.dasisiheung.android.feature.common

import com.dasisiheung.android.core.ui.DsStatusBody
import com.dasisiheung.android.core.ui.DsErrorState
import com.dasisiheung.android.core.data.LoadState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.dasisiheung.android.core.ui.DsSearchBar
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.dasisiheung.android.core.data.common.AccountRole
import com.dasisiheung.android.core.data.common.Conversation
import com.dasisiheung.android.core.ui.Ds
import com.dasisiheung.android.core.ui.DsButton
import com.dasisiheung.android.core.ui.DsButtonStyle
import com.dasisiheung.android.core.ui.DsChip
import com.dasisiheung.android.core.ui.DsIconButton
import com.dasisiheung.android.core.ui.DsSkeletonListRow
import com.dasisiheung.android.core.ui.DsSpace
import com.dasisiheung.android.core.ui.DsTabHeader
import com.dasisiheung.android.core.ui.DsType
import com.dasisiheung.android.core.ui.dsClickable
import com.dasisiheung.android.core.ui.dsLoadingSemantics
import com.dasisiheung.android.core.ui.R as UiR

/**
 * COM-06 1:1 대화 목록 (+ CONV 불러오는 중, COM-06 대화 없음).
 * 창작자·제공자가 같은 목록 화면을 쓴다. 대화방(USR-06·HST-06)은 각 기능 모듈이 연다.
 */
@Composable
fun ChatListScreen(
    onOpenConversation: (String) -> Unit,
    onBrowseSpaces: () -> Unit,
    viewModel: ChatListViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val role by viewModel.role.collectAsStateWithLifecycle()
    // 화면이 보이는 동안(대화방에서 돌아온 직후 포함) 목록을 주기적으로 새로 맞춘다.
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    androidx.compose.runtime.LaunchedEffect(viewModel, lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                viewModel.refreshQuietly()
                kotlinx.coroutines.delay(CHAT_LIST_POLL_MS)
            }
        }
    }
    ChatListContent(
        role = role,
        state = state,
        filter = filter,
        onFilter = viewModel::setFilter,
        onReload = { viewModel.reload() },
        onOpenConversation = onOpenConversation,
        onBrowseSpaces = onBrowseSpaces,
    )
}

/** [ChatListScreen]의 UI. 불러오기 상태([state])와 필터만 받는다. */
@Composable
internal fun ChatListContent(
    role: AccountRole?,
    state: LoadState<List<Conversation>>,
    filter: ChatFilter,
    onFilter: (ChatFilter) -> Unit,
    onReload: () -> Unit,
    onOpenConversation: (String) -> Unit,
    onBrowseSpaces: () -> Unit,
) {
    // 검색: 대화 상대·공간 이름·마지막 메시지에서 찾는다. 불러온 목록 안에서 바로 걸러 보인다.
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    Column(Modifier.fillMaxSize().background(Ds.colors.bg)) {
        if (searching) {
            DsSearchBar(
                value = query,
                onValueChange = { query = it },
                onSearch = {},
                onClose = { searching = false; query = "" },
                placeholder = "상대 이름·공간·메시지 검색",
            )
        } else {
            DsTabHeader("채팅") {
                DsIconButton(UiR.drawable.ic_search, contentDescription = "검색", onClick = { searching = true }, iconSize = 22.dp)
            }
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = DsSpace.gutter).padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(DsSpace.sm),
        ) {
            ChatFilter.entries.forEach { f -> DsChip(f.label, selected = f == filter, onClick = { onFilter(f) }) }
        }
        when (val s = state) {
            LoadState.Pending -> Unit
            LoadState.Skeleton -> Column(
                Modifier.padding(horizontal = DsSpace.gutter, vertical = 8.dp).dsLoadingSemantics(),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) { repeat(5) { DsSkeletonListRow() } }
            LoadState.Failed -> DsErrorState(
                title = "대화 목록을 불러오지 못했어요",
                message = "연결 상태를 확인하고 다시 시도해 주세요.",
                modifier = Modifier.fillMaxSize().padding(horizontal = DsSpace.gutter),
                onRetry = onReload,
            )
            is LoadState.Loaded -> {
                val list = s.data.filteredBy(filter).matching(query)
                if (list.isEmpty() && query.isNotBlank()) {
                    EmptyChats(
                        title = "'${query.trim()}' 검색 결과가 없어요",
                        message = "상대 이름, 공간 이름, 메시지 내용으로\n찾을 수 있어요.",
                        action = "검색어 지우기",
                        onAction = { query = "" },
                    )
                } else if (list.isEmpty()) {
                    val text = emptyChatText(role)
                    EmptyChats(title = text.title, message = text.message, action = text.action, onAction = onBrowseSpaces)
                } else {
                    LazyColumn(Modifier.fillMaxSize()) {
                        items(list, key = { it.id }) { ConversationRow(it, onClick = { onOpenConversation(it.id) }) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConversationRow(conv: Conversation, onClick: () -> Unit) {
    val c = Ds.colors
    val unread = conv.unread > 0
    Row(
        Modifier.fillMaxWidth().dsClickable(onClick = onClick).padding(horizontal = DsSpace.gutter, vertical = 12.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 사진 자리(placeholder). 실제 데이터는 공간 대표 사진을 Coil로 지연 로딩한다.
        Box(
            Modifier.size(52.dp).clip(RoundedCornerShape(16.dp))
                .background(Brush.linearGradient(listOf(Color(conv.placeholder.first), Color(conv.placeholder.second))))
                .clearAndSetSemantics {},
            contentAlignment = Alignment.Center,
        ) { Text(conv.emoji, fontSize = 20.sp, color = c.onMediaSub) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(conv.title, style = DsType.labelBold, color = c.text, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(conv.time, style = DsType.caption, color = c.textSub)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    conv.lastMessage,
                    style = if (unread) DsType.captionStrong else DsType.caption,
                    color = if (unread) c.text else c.textSub,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (unread) {
                    Box(
                        Modifier.height(20.dp).widthIn(min = 20.dp).clip(CircleShape).background(c.point).padding(horizontal = 5.dp)
                            .semantics { contentDescription = "안읽은 메시지 ${conv.unread}개" },
                        contentAlignment = Alignment.Center,
                    ) { Text(unreadLabel(conv.unread), style = DsType.captionBold, color = c.onPoint) }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                conv.counterpartRole?.let { role ->
                    Box(Modifier.clip(CircleShape).background(c.surface).padding(horizontal = 6.dp, vertical = 2.dp)) {
                        Text(role.label, style = DsType.captionStrong, color = c.toastSub)
                    }
                }
                Text(conv.context, style = DsType.caption, color = c.textSub, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun EmptyChats(title: String, message: String, action: String?, onAction: () -> Unit) {
    DsStatusBody(
        icon = UiR.drawable.ic_nav_chat,
        tint = Ds.colors.point,
        background = Ds.colors.pointTint,
        title = title,
        message = message,
        modifier = Modifier.fillMaxSize().padding(horizontal = DsSpace.gutter),
        action = action?.let { label -> { DsButton(label, onAction, Modifier.widthIn(max = 200.dp), style = DsButtonStyle.Secondary) } },
    )
}

// ── Preview ─────────────────────────────────────────────────
// 함수마다 Light·Dark 두 장이 나온다. 이름 옆 [ ]는 피그마 화면 이름이다.

@Composable
private fun ChatListPreview(state: LoadState<List<Conversation>>, filter: ChatFilter = ChatFilter.ALL) = PreviewTheme {
    ChatListContent(AccountRole.CREATOR, state, filter, onFilter = {}, onReload = {}, onOpenConversation = {}, onBrowseSpaces = {})
}

/** [COM-06 채팅 목록] */
@LightDarkPreview
@Composable
private fun ChatListLoadedPreview() = ChatListPreview(LoadState.Loaded(previewConversations))

/** 채팅 목록 - 창작자 필터 (피그마에 없음) */
@LightDarkPreview
@Composable
private fun ChatListCreatorFilterPreview() = ChatListPreview(LoadState.Loaded(previewConversations), filter = ChatFilter.CREATOR)

/** [CONV 대화 목록 불러오는 중] */
@LightDarkPreview
@Composable
private fun ChatListSkeletonPreview() = ChatListPreview(LoadState.Skeleton)

/** [COM-06 대화 없음] */
@LightDarkPreview
@Composable
private fun ChatListEmptyPreview() = ChatListPreview(LoadState.Loaded(emptyList()))

/** 채팅 목록 - 불러오기 실패 (피그마에 없음) */
@LightDarkPreview
@Composable
private fun ChatListFailedPreview() = ChatListPreview(LoadState.Failed)

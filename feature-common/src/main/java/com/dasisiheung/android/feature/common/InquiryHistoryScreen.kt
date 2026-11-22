package com.dasisiheung.android.feature.common

import com.dasisiheung.android.core.ui.DsSubScreen
import com.dasisiheung.android.core.data.LoadState
import com.dasisiheung.android.core.data.loadInto
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.dasisiheung.android.core.data.common.AuthenticatedSession
import com.dasisiheung.android.core.data.common.InquiryTypes
import com.dasisiheung.android.core.data.common.SupportRepository
import com.dasisiheung.android.core.data.common.inquiryCategory
import com.dasisiheung.android.core.data.remote.InquiryResponse
import com.dasisiheung.android.core.ui.Ds
import com.dasisiheung.android.core.ui.DsBadge
import com.dasisiheung.android.core.ui.DsListRow
import com.dasisiheung.android.core.ui.DsType
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

internal class InquiryHistoryEntry(
    val id: Long,
    val category: String,
    val content: String,
    val status: String?,
    val createdDate: String?,
    val answer: String?,
    val answeredDate: String?,
    val photoCount: Int?,
)

internal sealed interface InquiryHistoryPage {
    data class History(val entries: List<InquiryHistoryEntry>) : InquiryHistoryPage
    data class Detail(val entry: InquiryHistoryEntry?) : InquiryHistoryPage
}

private val inquiryCategoryLabels = InquiryTypes.associateBy(::inquiryCategory)

private fun InquiryResponse.toEntry(id: Long) = InquiryHistoryEntry(
    id = id,
    category = inquiryCategoryLabels[category] ?: "문의",
    content = content.orEmpty(),
    status = when (status) {
        "WAITING" -> "답변 대기"
        "ANSWERED" -> "답변 완료"
        else -> null
    },
    createdDate = createdAt?.takeIf(String::isNotBlank)?.take(10)?.replace('-', '.'),
    answer = answer?.takeIf(String::isNotBlank),
    answeredDate = answeredAt?.takeIf(String::isNotBlank)?.take(10)?.replace('-', '.'),
    photoCount = photoCount?.takeIf { it > 0 },
)

@HiltViewModel
internal class InquiryHistoryViewModel @Inject constructor(
    private val support: SupportRepository,
    private val session: AuthenticatedSession,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    private val detailId = savedStateHandle.get<Long>(CommonRoutes.ARG_ID)
    private val identity = session.snapshot.value
    private val result = MutableStateFlow<LoadState<InquiryHistoryPage>>(LoadState.Pending)
    val isDetail = detailId != null
    val state = combine(result, session.snapshot) { value, current ->
        if (current == identity) value else LoadState.Pending
    }.stateIn(viewModelScope, SharingStarted.Eagerly, LoadState.Pending)

    init { load() }

    fun retry() {
        if (result.value == LoadState.Failed) load()
    }

    private fun load() {
        if (identity.role == null || session.snapshot.value != identity) return
        viewModelScope.loadInto(result) {
            val page = when {
                detailId == null -> InquiryHistoryPage.History(support.myInquiries().mapNotNull { response ->
                    response.id?.takeIf { it > 0 }?.let(response::toEntry)
                }.distinctBy(InquiryHistoryEntry::id))
                detailId <= 0 -> InquiryHistoryPage.Detail(null)
                else -> InquiryHistoryPage.Detail(support.inquiry(detailId)?.let { response ->
                    check(response.id == detailId)
                    response.toEntry(detailId)
                })
            }
            check(session.snapshot.value == identity)
            page
        }
    }
}

@Composable
internal fun InquiryHistoryScreen(
    onBack: () -> Unit,
    onOpen: (Long) -> Unit = {},
    viewModel: InquiryHistoryViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    DsSubScreen(
        title = if (viewModel.isDetail) "문의 상세" else "내 문의 내역",
        onBack = onBack,
        scroll = viewModel.isDetail,
    ) {
        Spacer(Modifier.height(16.dp))
        LoadContent(state, "문의 내역을 불러오지 못했어요", onRetry = viewModel::retry) { page ->
            when (page) {
                is InquiryHistoryPage.History -> InquiryHistoryList(page.entries, onOpen)
                is InquiryHistoryPage.Detail -> InquiryDetail(page.entry)
            }
        }
    }
}

@Composable
private fun InquiryHistoryList(entries: List<InquiryHistoryEntry>, onOpen: (Long) -> Unit) {
    if (entries.isEmpty()) {
        Text("아직 보낸 문의가 없어요.", style = DsType.body, color = Ds.colors.textSub)
        return
    }
    LazyColumn(Modifier.fillMaxSize()) {
        items(entries, key = InquiryHistoryEntry::id) { inquiry ->
            val firstLine = inquiry.content.lineSequence().firstOrNull(String::isNotBlank)?.trim().orEmpty()
            val preview = if (firstLine.length > 60) firstLine.take(60) + "…" else firstLine
            DsListRow(
                title = preview.ifBlank { inquiry.category },
                subtitle = listOfNotNull(inquiry.category, inquiry.createdDate, inquiry.status).joinToString(" · "),
                onClick = { onOpen(inquiry.id) },
            )
        }
    }
}

@Composable
private fun InquiryDetail(inquiry: InquiryHistoryEntry?) {
    if (inquiry == null) {
        Text("문의 내역을 찾을 수 없어요.", style = DsType.body, color = Ds.colors.textSub)
        return
    }
    Column(Modifier.padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        inquiry.status?.let { DsBadge(it) }
        Text(listOfNotNull(inquiry.category, inquiry.createdDate).joinToString(" · "), style = DsType.caption, color = Ds.colors.textSub)
        Text("문의 내용", style = DsType.headingL, color = Ds.colors.text)
        Text(inquiry.content, style = DsType.body, color = Ds.colors.text)
        inquiry.photoCount?.let { Text("첨부 사진 ${it}장", style = DsType.caption, color = Ds.colors.textSub) }
        if (inquiry.answer != null) {
            Spacer(Modifier.height(4.dp))
            Text("답변", style = DsType.headingL, color = Ds.colors.text)
            inquiry.answeredDate?.let { Text(it, style = DsType.caption, color = Ds.colors.textSub) }
            Text(inquiry.answer, style = DsType.body, color = Ds.colors.text)
        }
    }
}

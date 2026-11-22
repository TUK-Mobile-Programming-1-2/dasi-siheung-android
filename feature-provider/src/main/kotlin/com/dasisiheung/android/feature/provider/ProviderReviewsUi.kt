package com.dasisiheung.android.feature.provider

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dasisiheung.android.core.ui.Ds
import com.dasisiheung.android.core.ui.DsErrorState
import com.dasisiheung.android.core.ui.DsType

/** Functional extension using existing tokens; no Figma parity claim for the new inbox/reply screens. */
@Composable
private fun ReviewsHeader(title: String, busy: Boolean, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = onBack, enabled = !busy, modifier = Modifier.heightIn(min = 48.dp)) { Text("뒤로") }
        Text(title, style = DsType.heading, color = Ds.colors.text, modifier = Modifier.semantics { heading() })
    }
}

internal data class ProviderReviewsActions(
    val back: () -> Unit,
    val showAllSpaceReviews: () -> Unit,
    val loadReviews: () -> Unit,
    val filterReviews: (ReviewsFilter) -> Unit,
    val openReply: (String) -> Unit,
)

@Composable
internal fun ProviderReviewsScreen(state: ProviderUiState, actions: ProviderReviewsActions) {
    val c = Ds.colors
    Column(Modifier.fillMaxSize()) {
        ReviewsHeader("받은 후기", state.submitting, actions.back)
        if (!state.serverBacked) Text("기기 안의 모의 후기", color = c.textSub, style = DsType.captionMedium, modifier = Modifier.padding(16.dp))
        val filter = state.reviewsFilter
        if (filter.spaceId != null) Row(Modifier.padding(horizontal = 16.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val name = state.spaces.firstOrNull { it.id == filter.spaceId }?.name
                ?: state.reviewSpaceChoices.firstOrNull { it.first == filter.spaceId }?.second ?: "선택한 공간"
            Text("${name}의 후기만 보고 있어요", Modifier.weight(1f), style = DsType.caption, color = c.textSub)
            TextButton(actions.showAllSpaceReviews) { Text("전체 후기 보기") }
        }
        when {
            state.reviewsLoading -> Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) { CircularProgressIndicator(color = c.point) }
            // Announced when it appears, as before; the retry button stays its own focus stop.
            state.reviewsError != null -> DsErrorState(
                title = state.reviewsError,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                onRetry = actions.loadReviews,
            )
            state.reviews.isEmpty() -> Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(16.dp)) {
                    Text(if (filter.spaceId != null) "이 공간에 받은 후기가 없어요" else "아직 받은 후기가 없어요", style = DsType.body, color = c.textSub)
                    TextButton(onClick = actions.loadReviews, modifier = Modifier.heightIn(min = 48.dp)) { Text("새로고침") }
                }
            }
            else -> {
                TextButton(onClick = actions.loadReviews, modifier = Modifier.align(Alignment.End)) { Text("새로고침") }
                val shown = state.reviews.filteredBy(filter)
                ReviewsFilterRow(state.reviewSpaceChoices, filter, actions.filterReviews)
                if (shown.isEmpty()) {
                    Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) {
                        Text(if (filter.pinned && state.reviews.none { it.spaceId == filter.spaceId }) "이 공간에 받은 후기가 없어요" else "조건에 맞는 후기가 없어요", style = DsType.body, color = c.textSub, modifier = Modifier.padding(16.dp))
                    }
                } else {
                    LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(shown, key = { it.id }) { review ->
                            Column(Modifier.fillMaxWidth().background(c.surface).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(review.spaceTitle, style = DsType.heading, color = c.text)
                                Text(review.reviewerName, color = c.textSub)
                                Text(review.rating?.takeIf { it in 1..5 }?.let { "평점 $it / 5" } ?: "평점 정보 없음", color = c.textSub)
                                Text(review.content, color = c.text)
                                review.reply?.let { Text("내 답글\n$it", color = c.textSub) }
                                TextButton(onClick = { actions.openReply(review.id) }) { Text(if (review.reply == null) "답글 쓰기" else "답글 수정") }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Space chips show only when there is more than one space to choose between. */
@Composable
private fun ReviewsFilterRow(spaces: List<Pair<String, String>>, filter: ReviewsFilter, onFilter: (ReviewsFilter) -> Unit) {
    val space = filter.spaceId
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(filter.unrepliedOnly, { onFilter(filter.copy(unrepliedOnly = !filter.unrepliedOnly)) }, { Text("답글 대기만") })
        if (spaces.size > 1 && !filter.pinned) {
            FilterChip(space == null, { onFilter(filter.copy(spaceId = null)) }, { Text("전체 공간") })
            spaces.forEach { (id, title) ->
                key(id) {
                    FilterChip(space == id, { onFilter(filter.copy(spaceId = if (space == id) null else id)) },
                        { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 160.dp)) })
                }
            }
        }
    }
}

internal data class ProviderReplyActions(
    val back: () -> Unit,
    val editReply: (String) -> Unit,
    val refreshReviewsAfterReply: () -> Unit,
    val sendReply: () -> Unit,
)

@Composable
internal fun ProviderReplyScreen(state: ProviderUiState, id: String, actions: ProviderReplyActions) {
    val c = Ds.colors
    val review = state.reviews.firstOrNull { it.id == id }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding()) {
        ReviewsHeader("후기 답글", state.submitting, actions.back)
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (review == null) {
                Text("후기를 다시 불러와 주세요", color = c.text)
            } else {
                Text(review.spaceTitle, style = DsType.heading, color = c.text)
                Text(review.content, color = c.textSub)
                if (!state.serverBacked) Text("기기 안에서만 모의 저장해요", color = c.textSub)
                OutlinedTextField(
                    value = state.replyText, onValueChange = actions.editReply,
                    enabled = !state.submitting && !state.replyOutcomeUnknown,
                    label = { Text("답글") }, supportingText = { Text("${state.replyText.length} / $MAX_REVIEW_REPLY") },
                    isError = state.replyError != null, modifier = Modifier.fillMaxWidth(), minLines = 4,
                )
                state.replyError?.let { Text(it, color = c.danger, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
                if (state.replyOutcomeUnknown) {
                    Button(onClick = actions.refreshReviewsAfterReply) { Text("목록에서 결과 확인") }
                } else {
                    Button(onClick = actions.sendReply, enabled = !state.submitting, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text(if (state.submitting) "저장 중…" else "답글 저장")
                    }
                }
            }
        }
    }
}

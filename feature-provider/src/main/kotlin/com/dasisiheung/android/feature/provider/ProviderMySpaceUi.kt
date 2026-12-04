package com.dasisiheung.android.feature.provider

import com.dasisiheung.android.core.ui.Ds
import com.dasisiheung.android.core.ui.DsIcon
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.dasisiheung.android.core.ui.DsColors
import com.dasisiheung.android.core.ui.DsErrorState
import com.dasisiheung.android.core.ui.DsImage
import com.dasisiheung.android.core.ui.DsType
import java.text.NumberFormat
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Home-only grouped view. The received-request screen and its remembered filter remain independent. */
internal fun LazyListScope.pendingSpaceItems(
    state: ProviderUiState,
    c: DsColors,
    onReload: () -> Unit,
    onOpenSpace: (String) -> Unit,
    onOpenRequest: (String) -> Unit,
) {
    if (state.mySpaceRequestsLoading) item {
        Text("신청 인원을 확인하고 있어요", Modifier.padding(16.dp), style = DsType.caption, color = c.textSub)
    }
    if (state.mySpaceRequestsFailed) item {
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("일부 신청 정보를 불러오지 못했어요", Modifier.weight(1f), style = DsType.caption, color = c.danger)
            TextButton(onReload, enabled = !state.mySpaceRequestsLoading) { Text("다시 시도", color = c.pointText) }
        }
    }
    state.requests.pendingBySpace(state.today).forEach { (spaceId, requests) ->
        val space = state.spaces.firstOrNull { it.id == spaceId }
        item(key = "pending-space-$spaceId") {
            Row(Modifier.padding(16.dp, 12.dp, 16.dp, 4.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp))
                .background(c.surface).clickable(role = Role.Button, onClickLabel = "공간 상세 보기") { onOpenSpace(spaceId) }
                .padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                DsImage(space?.thumbnailUrl, Modifier.size(64.dp), corner = 8.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(space?.name ?: "공간 정보 확인", style = DsType.bodyMedium, color = c.text, modifier = Modifier.semantics { heading() })
                    Text("대기 신청 ${requests.size}건", style = DsType.captionMedium, color = c.pointText)
                }
                DsIcon(R.drawable.provider_ic_right, tint = Ds.colors.textSub, size = 20.dp)
            }
        }
        items(requests, key = { "pending-request-${it.id}" }) { row ->
            val detail = state.mySpaceRequestDetails[row.id]
            Column(Modifier.padding(16.dp, 4.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.surfaceRaised)
                .clickable(role = Role.Button, onClickLabel = "신청 상세 보기") { onOpenRequest(row.id) }
                .padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("${row.applicant} · 창작자", style = DsType.bodyMedium, color = c.text)
                Text(row.activity, style = DsType.captionMedium, color = c.text)
                val dates = DateTimeFormatter.ofPattern("yyyy.MM.dd")
                Text("${dates.format(row.start)} ~ ${dates.format(row.end)}", style = DsType.caption, color = c.textSub)
                Text(detail?.headcount?.let { "신청 인원 ${it}명" } ?: if (state.mySpaceRequestsLoading) "신청 인원 확인 중" else "신청 인원 정보 없음",
                    style = DsType.caption, color = c.textSub)
                Text("신청 금액 ${NumberFormat.getInstance(Locale.KOREA).format(row.agreedPrice)}원 · 기간 전체",
                    style = DsType.caption, color = c.textSub)
                if (detail != null && detail.status != RequestStatus.Pending) Text("신청 상태가 변경됐어요. 목록을 새로 불러와 주세요", style = DsType.caption, color = c.warning)
            }
        }
    }
}

/** Uses the provider detail endpoint so unpublished spaces can also be inspected by their owner. */
@Composable
internal fun ProviderSpaceDetailScreen(
    state: ProviderUiState,
    c: DsColors,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onOpenReviews: (String) -> Unit,
) = Column(Modifier.fillMaxSize()) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onBack) { Text("뒤로", color = c.text) }
        Text("공간 상세", style = DsType.heading, color = c.text, modifier = Modifier.semantics { heading() })
    }
    when {
        state.spaceInfoLoading -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator(color = c.point) }
        state.spaceInfoError != null -> DsErrorState(title = state.spaceInfoError, modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp), onRetry = onRetry)
        state.spaceInfo != null -> {
            val detail = state.spaceInfo
            val d = detail.draft
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                val photos = detail.photos.ifEmpty { listOf(ServerPhoto("empty", 0)) }
                val pager = rememberPagerState { photos.size }
                var viewerIndex by rememberSaveable { mutableStateOf<Int?>(null) }
                Box(Modifier.fillMaxWidth().height(260.dp)) {
                    HorizontalPager(pager, Modifier.fillMaxSize()) { i ->
                        DsImage(photos[i].url, Modifier.fillMaxSize().then(if (viewerPhotoUrl(photos[i].url) == null) Modifier else
                            Modifier.clickable(role = Role.Button, onClickLabel = "사진 크게 보기") { viewerIndex = i }),
                            contentDescription = "${d.name} 사진 ${i + 1}/${photos.size}")
                    }
                    if (detail.photos.isNotEmpty()) Text("${pager.currentPage + 1} / ${photos.size}", style = DsType.captionMedium,
                        color = c.text, modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp).clip(RoundedCornerShape(12.dp)).background(c.surface).padding(8.dp))
                }
                // A photo without an openable (https) URL is skipped, so the viewer's index counts only the ones that have one.
                viewerIndex?.let { i -> ProviderPhotoViewer(detail.photos.mapNotNull { viewerPhotoUrl(it.url) }, detail.photos.take(i).count { viewerPhotoUrl(it.url) != null }, d.name) { viewerIndex = null } }
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(d.name, style = DsType.title, color = c.text)
                    val shownId = (state.screen as? ProviderScreen.SpaceInfo)?.spaceId
                    if (shownId != null && (detail.status == SpaceStatus.Published || detail.status == SpaceStatus.Paused)) {
                        TextButton({ onOpenReviews(shownId) }, enabled = !state.submitting) { Text("이 공간 받은 후기 보기", color = c.pointText) }
                    }
                    DetailField("검수·공개 상태", detail.status?.label ?: "상태 확인 필요", c)
                    detail.reviewComment?.takeIf { it.isNotBlank() }?.let { DetailField("검수 안내", it, c) }
                    DetailField("주소", listOf(d.address, d.buildingName, d.unitNumber).filter { it.isNotBlank() }.joinToString(" "), c)
                    DetailField("건축물 용도", describeBuildingUse(d.buildingUseCode, d.buildingUseEtc, state.choiceState(state.options?.buildingUses)), c)
                    DetailField("면적 · 수용 인원", "${d.area}㎡ · ${d.capacity.takeIf { it.isNotBlank() }?.let { "최대 ${it}명" } ?: "인원 제한 없음"}", c)
                    DetailField("공간 소개", d.description, c)
                    DetailField("기본 요금", "${d.pricePerDay.toIntOrNull()?.let { NumberFormat.getInstance(Locale.KOREA).format(it) } ?: "-"}원 / 일 · ${if (d.negotiable) "가격 협의 가능" else "정가로만 신청"}", c)
                    DetailField("이용 가능 날짜 (${d.availableDates.size}일)", availableDateRanges(d.availableDates).joinToString("\n").ifEmpty { "등록된 날짜 없음" }, c)
                    fun labels(codes: Set<String>, options: List<ProviderChoice>?) = codes.joinToString(" · ") { code -> options?.firstOrNull { it.code == code }?.label ?: code }
                    DetailField("허용 활동", labels(d.activityCodes, state.options?.activityTypes).ifEmpty { "등록된 활동 없음" }, c)
                    DetailField("시설", labels(d.facilityCodes, state.options?.facilities).ifEmpty { "등록된 시설 없음" }, c)
                    DetailField("비품", d.equipment.joinToString(" · ") { "${it.name} ${it.quantity}개" }.ifEmpty { "등록된 비품 없음" }, c)
                    DetailField("이용 수칙", d.rules.ifBlank { "등록된 이용 수칙 없음" }, c)
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
private fun DetailField(label: String, value: String, c: DsColors) = Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Text(label, style = DsType.bodyMedium, color = c.text, modifier = Modifier.semantics { heading() })
    Text(value, style = DsType.body, color = c.textSub)
}

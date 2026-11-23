package com.dasisiheung.android.feature.explore

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dasisiheung.android.core.data.LoadState
import com.dasisiheung.android.core.data.explore.ApplicationDraft
import com.dasisiheung.android.core.data.explore.submittedPlanText
import com.dasisiheung.android.core.ui.DsErrorState
import com.dasisiheung.android.core.ui.DsNotFoundScreen
import com.dasisiheung.android.core.ui.DsSkeletonListRow
import com.dasisiheung.android.core.ui.dsLoadingSemantics
import com.dasisiheung.android.core.data.explore.Space
import com.dasisiheung.android.core.ui.Ds
import com.dasisiheung.android.core.ui.DsButton
import com.dasisiheung.android.core.ui.DsButtonStyle
import com.dasisiheung.android.core.ui.DsCheckbox
import com.dasisiheung.android.core.ui.DsChip
import com.dasisiheung.android.core.ui.DsDivider
import com.dasisiheung.android.core.ui.DsIcon
import com.dasisiheung.android.core.ui.DsRadius
import com.dasisiheung.android.core.ui.DsStatusScreen
import com.dasisiheung.android.core.ui.DsStatusTone
import com.dasisiheung.android.core.ui.DsSubScreen
import com.dasisiheung.android.core.ui.DsToastTone
import com.dasisiheung.android.core.ui.DsInputField
import com.dasisiheung.android.core.ui.DsType
import com.dasisiheung.android.core.ui.LightDarkPreview
import com.dasisiheung.android.core.ui.PreviewTheme
import com.dasisiheung.android.core.ui.dsClickable
import com.dasisiheung.android.core.ui.rememberDsToastState
import com.dasisiheung.android.core.ui.R as UiR
import com.dasisiheung.android.core.ui.WonVisualTransformation
import java.time.LocalDate

/*
 * 이용 신청 3단계. 정의서 신청 흐름: 날짜 선택(APP-01) → 신청서 작성(APP-02) → 최종 확인(APP-03)
 * → 보내는 중(APP 신청서 보내는 중) → 신청 상세(USR-05). 실패(APP 신청 실패)는 분기다.
 * 화면 문구는 '신청'으로 통일하고 '접수'라는 말은 쓰지 않는다(Figma 구현 메모).
 */

// ── APP-01 이용 날짜·인원 선택 ──────────────────────────────

/**
 * 세 단계 화면 공통: 공간 정보를 불러온 뒤에만 신청서를 보여 준다.
 * 불러오는 중이면 로딩, 못 불러왔으면 '다시 시도'(없는 공간이면 없는 페이지)를 보이고 입력·'다음'·'신청하기'를 막는다.
 */
@Composable
private fun ApplySpaceGate(
    state: LoadState<Space>,
    notFound: Boolean,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    content: @Composable () -> Unit,
) {
    when (state) {
        is LoadState.Loaded -> content()
        LoadState.Failed -> if (notFound) DsNotFoundScreen(
            topTitle = "이용 신청", onBack = onBack,
            title = "신청할 수 없는 공간이에요", message = "삭제되었거나 비공개된 공간이라 신청을 받을 수 없어요.",
        ) else DsSubScreen(title = "이용 신청", onBack = onBack, scroll = false) {
            DsErrorState(
                title = "공간 정보를 불러오지 못했어요",
                message = "네트워크 상태를 확인한 뒤 다시 시도해 주세요.\n작성한 내용은 그대로 남아 있어요.",
                modifier = Modifier.weight(1f),
                onRetry = onRetry,
                secondaryAction = {
                    DsButton("이전 화면으로", onBack, Modifier.widthIn(max = 200.dp), style = DsButtonStyle.Ghost)
                },
            )
        }
        // 300ms 안에 불러오면 스켈레톤 없이 바로 그린다(로딩 정책, LoadState.Skeleton).
        LoadState.Pending -> Box(Modifier.fillMaxSize())
        LoadState.Skeleton -> DsSubScreen(title = "이용 신청", onBack = onBack) {
            Column(Modifier.padding(top = 16.dp).dsLoadingSemantics(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                repeat(5) { DsSkeletonListRow() }
            }
        }
    }
}

@Composable
fun ApplyDateScreen(onBack: () -> Unit, onNext: () -> Unit, viewModel: ApplyViewModel = hiltViewModel()) {
    val space by viewModel.space.collectAsStateWithLifecycle()
    val spaceState by viewModel.spaceState.collectAsStateWithLifecycle()
    val notFound by viewModel.notFound.collectAsStateWithLifecycle()
    val draft by viewModel.draft.collectAsStateWithLifecycle()
    val booked by viewModel.booked.collectAsStateWithLifecycle()
    val d = draft ?: return
    ApplySpaceGate(spaceState, notFound, onBack, viewModel::retryLoadSpace) {
        ApplyDateContent(space, d, booked, onBack, onNext, onChange = { viewModel.update(it) })
    }
}

@Composable
internal fun ApplyDateContent(
    space: Space?,
    draft: ApplicationDraft,
    booked: Set<LocalDate>,
    onBack: () -> Unit,
    onNext: () -> Unit,
    onChange: ((ApplicationDraft) -> ApplicationDraft) -> Unit,
    initialPicker: Boolean = false,
) {
    val c = Ds.colors
    var picking by rememberSaveable { mutableStateOf(initialPicker) }
    // 수용 인원 정보가 없으면(0) 서버가 허용하는 최대(200명)까지 고를 수 있게 한다.
    val knownCapacity = space?.capacity?.takeIf { it > 0 }
    // 서버 기준 예상 운영 인원은 1~200명이다(openapi3.yaml).
    val capacity = (knownCapacity ?: 200).coerceAtMost(200)
    val rangeValid = isDateRangeValid(draft.start, draft.end, booked)
    val bookedMessage = if (draft.start != null && draft.end != null && !rangeValid) {
        if (rangeContainsBooked(draft.start!!, draft.end!!, booked)) "고른 기간에 예약할 수 없는 날짜가 있어요. 기간을 다시 골라 주세요."
        else "이용 희망 기간을 다시 확인해 주세요."
    } else null
    DsSubScreen(
        title = "이용 신청",
        onBack = onBack,
        bottomBar = {
            DsButton("다음", onNext, enabled = rangeValid)
            DsButton("공간 상세로", onBack, style = DsButtonStyle.Ghost)
        },
    ) {
        StepProgress("날짜와 인원", 1)
        StepTitle("언제, 몇 명이\n이용하나요?", "보내기만 해서는 예약이 확정되지 않아요.")
        SpaceBox("신청 공간", space?.name.orEmpty())
        Spacer(Modifier.height(24.dp))
        FieldLabel("이용 희망 기간")
        // 기간 칸: 누르면 DateRangePicker(예약 확정일은 회색·선택 불가). 이 단계의 주 입력이라 Figma처럼 주황 테두리로 강조한다.
        val shape = RoundedCornerShape(DsRadius.sm)
        Row(
            Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(shape)
                .border(1.5.dp, c.point, shape)
                .dsClickable(onClick = { picking = true }, onClickLabel = "이용 기간 고르기")
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (draft.start != null && draft.end != null) "${draft.start!!.year}.${formatShortRange(draft.start!!, draft.end!!)}" else "기간을 골라 주세요",
                style = DsType.body, color = if (draft.start != null) c.text else c.textSub, modifier = Modifier.weight(1f),
            )
            DsIcon(UiR.drawable.ic_calendar, tint = c.textSub, size = 20.dp)
        }
        Spacer(Modifier.height(6.dp))
        Text("회색 날짜는 이미 예약이 확정돼 고를 수 없어요", style = DsType.caption, color = c.textSub)
        if (bookedMessage != null) {
            Spacer(Modifier.height(4.dp))
            Text(bookedMessage, style = DsType.caption, color = c.danger)
        }
        Spacer(Modifier.height(16.dp))
        FieldLabel("동시 이용 인원")
        PeopleStepper(draft.people, capacity, { n -> onChange { it.copy(people = n) } })
        Spacer(Modifier.height(6.dp))
        if (knownCapacity != null) Text("공간 최대 수용 인원은 ${knownCapacity}명이에요", style = DsType.caption, color = c.textSub)
        Spacer(Modifier.height(24.dp))
    }
    if (picking) {
        DateRangeDialog(draft.start, draft.end, booked, onDismiss = { picking = false }, onConfirm = { s, e ->
            onChange { it.copy(start = s, end = e) }
            picking = false
        })
    }
}

// ── APP-02 신청서 작성 ──────────────────────────────────────

@Composable
fun ApplyFormScreen(onBack: () -> Unit, onNext: () -> Unit, viewModel: ApplyViewModel = hiltViewModel()) {
    val space by viewModel.space.collectAsStateWithLifecycle()
    val spaceState by viewModel.spaceState.collectAsStateWithLifecycle()
    val notFound by viewModel.notFound.collectAsStateWithLifecycle()
    val draft by viewModel.draft.collectAsStateWithLifecycle()
    val showErrors by viewModel.showErrors.collectAsStateWithLifecycle()
    val d = draft ?: return
    ApplySpaceGate(spaceState, notFound, onBack, viewModel::retryLoadSpace) {
        ApplyFormContent(
            space, d, showErrors, onBack,
            onNext = { if (viewModel.validateForm()) onNext() },
            onChange = { viewModel.update(it) },
            onSaveDraft = { done -> viewModel.saveDraft(done) },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ApplyFormContent(
    space: Space?,
    draft: ApplicationDraft,
    showErrors: Boolean,
    onBack: () -> Unit,
    onNext: () -> Unit,
    onChange: ((ApplicationDraft) -> ApplicationDraft) -> Unit,
    onSaveDraft: (onResult: (Boolean) -> Unit) -> Unit,
    initialToast: String? = null,
) {
    val c = Ds.colors
    val toast = rememberDsToastState(initialToast)
    val unitPrice = space?.pricePerUnit?.takeIf { it > 0 }
    val negotiable = space?.let { it.negotiable && unitPrice != null } ?: true
    val total = unitPrice?.let { it * draft.days.coerceAtLeast(1) }
    val errors = if (showErrors) formErrors(draft, negotiable, total) else emptyMap()
    val complete = formErrors(draft, negotiable, total).isEmpty()
    DsSubScreen(
        title = "신청서 작성",
        onBack = onBack,
        toast = toast,
        // 임시저장: Figma 'TOAST 임시저장' 화면을 띄우는 동작. 시안에 버튼 위치가 없어 상단바 오른쪽 글자 버튼으로 둔다.
        actions = {
            Text(
                "임시저장", style = DsType.labelBold, color = c.textSub,
                modifier = Modifier.heightIn(min = 48.dp).dsClickable(onClick = { onSaveDraft { saved -> if (saved) toast.show("이 기기에 임시저장했어요") else toast.show("임시저장하지 못했어요. 다시 시도해 주세요", DsToastTone.Error) } }).padding(horizontal = 12.dp, vertical = 15.dp),
            )
        },
        bottomBar = { DsButton("다음", onNext) },
    ) {
        StepProgress("이용 계획과 가격 제안", 2)
        Spacer(Modifier.height(20.dp))
        // notice: 같은 기간 신청 안내 + 확인 체크
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(DsRadius.card)).background(c.surface).padding(16.dp)) {
            Text("같은 기간에 여러 신청이 들어올 수 있어요", style = DsType.heading, color = c.text)
            Spacer(Modifier.height(8.dp))
            Text("보내기만 해서는 일정이 잡히지 않아요. 제공자가 승인하면 겹치는 다른 신청은 자동으로 취소돼요.", style = DsType.body, color = c.textSub)
            DsCheckbox(draft.noticeChecked, { v -> onChange { it.copy(noticeChecked = v) } }, label = "안내를 확인했어요", required = true)
            errors["notice"]?.let { Text(it, style = DsType.caption, color = c.danger) }
        }
        Spacer(Modifier.height(20.dp))
        SpaceBox("신청 공간 · 등록가 ${space?.pricePerUnit?.let { formatWon(it) + "/" + space.priceUnit } ?: "가격 문의"}", space?.name.orEmpty())
        Spacer(Modifier.height(20.dp))
        DsInputField(
            value = if (draft.start != null && draft.end != null) formatApplyRange(draft.start!!, draft.end!!) else "",
            onValueChange = {}, label = "이용 희망 기간", enabled = false,
        )
        Spacer(Modifier.height(20.dp))
        if (space != null && space.activities.isNotEmpty()) {
            FieldLabel("허용 활동 유형")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                space.activities.forEach { a ->
                    DsChip(a.label, draft.activityType == a, {
                        onChange { it.copy(activityType = a) }
                    })
                }
            }
            Spacer(Modifier.height(20.dp))
        }
        DsInputField(draft.purpose, { v -> onChange { it.copy(purpose = v.take(40)) } }, label = "활동 분류·목적", placeholder = "예: 팝업 판매 · 공예품",
            isError = "purpose" in errors, helper = errors["purpose"])
        Spacer(Modifier.height(20.dp))
        DsInputField(draft.visitors, { v -> onChange { it.copy(visitors = v.take(40)) } }, label = "예상 방문 인원", placeholder = "예: 하루 평균 50명")
        Spacer(Modifier.height(20.dp))
        val planLength = submittedPlanText(draft, negotiable).length
        val remaining = (PLAN_MAX - planLength).coerceAtLeast(0)
        val planCount = "전송 기준 ${planLength} / 2,000자"
        val planError = errors["plan"]
        DsInputField(
            draft.plan, { v -> onChange { it.copy(plan = v) } },
            label = "활동 계획서", placeholder = "어떤 활동을 하는지, 공간을 어떻게 쓰는지 적어 주세요",
            singleLine = false, minHeight = 124.dp,
            isError = planError != null,
            helper = planError?.let { "$it\n$planCount" } ?: "$planCount · ${remaining}자 남음",
        )
        Spacer(Modifier.height(20.dp))
        if (negotiable) {
            // 희망 대관료: 숫자 키보드 + 천 단위 콤마(VisualTransformation).
            val price = draft.price.toIntOrNull()
            DsInputField(
                draft.price, { v -> onChange { it.copy(price = v.filter(Char::isDigit).trimStart('0').take(9)) } },
                label = "희망 대관료 (${draft.days}일 전체)", placeholder = "금액을 적어 주세요",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                visualTransformation = WonVisualTransformation,
                isError = "price" in errors,
                helper = errors["price"] ?: priceHint(total, price, draft.days),
            )
        } else if (space.negotiable) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(DsRadius.sm)).background(c.surface).padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("등록된 요금이 없는 공간은 가격 제안 없이 신청할 수 있어요", style = DsType.labelBold, color = c.text)
                Text("제공자와 대화로 대관료를 조율할 수 있어요", style = DsType.caption, color = c.textSub)
            }
        } else {
            // 가격 협의 불가: 정가로만 신청한다.
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(DsRadius.sm)).background(c.surface).padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("정가로만 신청할 수 있어요", style = DsType.labelBold, color = c.text)
                Text(
                    total?.let { "${draft.days}일 합계 ${formatWon(it)} · 제공자가 가격 제안을 받지 않아요" } ?: "제공자가 가격 제안을 받지 않아요",
                    style = DsType.caption, color = c.textSub,
                )
            }
        }
        Spacer(Modifier.height(20.dp))
        DsInputField(draft.equipment, { v -> onChange { it.copy(equipment = v.take(100)) } }, label = "추가 비품", placeholder = "필요한 비품이 없으면 '없음'")
        Spacer(Modifier.height(20.dp))
        if (complete) Text("✓ 필수 항목을 모두 입력했어요", style = DsType.caption, color = c.text)
        Spacer(Modifier.height(16.dp))
    }
}

/** 등록가와 비교한 안내: '등록가 기준 3일 90,000원보다 10,000원 낮게 제안해요'. */
private fun priceHint(total: Int?, price: Int?, days: Int): String? {
    if (total == null || price == null) return null
    val diff = total - price
    return when {
        diff > 0 -> "등록가 기준 ${days}일 ${formatWon(total)}보다 ${formatWon(diff)} 낮게 제안해요"
        diff < 0 -> "등록가 기준 ${days}일 ${formatWon(total)}보다 ${formatWon(-diff)} 높게 제안해요"
        else -> "등록가 기준 ${days}일 ${formatWon(total)}과 같아요"
    }
}

// ── APP-03 신청 최종 확인 · 보내는 중 · 실패 ─────────────────

@Composable
fun ApplyConfirmScreen(onBack: () -> Unit, onSubmitted: (applicationId: String) -> Unit, viewModel: ApplyViewModel = hiltViewModel()) {
    val space by viewModel.space.collectAsStateWithLifecycle()
    val spaceState by viewModel.spaceState.collectAsStateWithLifecycle()
    val notFound by viewModel.notFound.collectAsStateWithLifecycle()
    val draft by viewModel.draft.collectAsStateWithLifecycle()
    val phase by viewModel.phase.collectAsStateWithLifecycle()
    val errorMessage by viewModel.errorMessage.collectAsStateWithLifecycle()
    val d = draft ?: return
    ApplySpaceGate(spaceState, notFound, onBack, viewModel::retryLoadSpace) {
        ApplyConfirmContent(
            space, d, phase, onBack,
            onSubmit = { viewModel.submit(onSubmitted) },
            onBackToEditing = viewModel::backToEditing,
            errorMessage = errorMessage,
        )
    }
}

internal fun applyConfirmAttendanceRows(
    draft: ApplicationDraft,
    capacity: Int?,
): List<Pair<String, String>> = buildList {
    // Same cap as the submission (RemoteApplicationRepository) and the stepper (ApplyViewModel): an unknown capacity is still 200.
    val maxCapacity = capacity?.takeIf { it > 0 }?.coerceAtMost(200) ?: 200
    val people = draft.people.coerceIn(1, maxCapacity)
    add("동시 이용 인원" to "${people}명")
    val visitors = draft.visitors.trim()
    if (visitors.isNotEmpty()) {
        add("예상 방문 인원" to visitors)
    }
}

@Composable
internal fun ApplyConfirmContent(
    space: Space?,
    draft: ApplicationDraft,
    phase: SubmitPhase,
    onBack: () -> Unit,
    onSubmit: () -> Unit,
    onBackToEditing: () -> Unit,
    errorMessage: String? = null,
) {
    when (phase) {
        // APP 신청서 보내는 중: 사용자가 누른 동작의 결과를 기다릴 때만 스피너를 쓴다(로딩 정책).
        SubmitPhase.Sending -> {
            DsSubScreen(title = "신청하기", onBack = {}, scroll = false) { SendingBody(Modifier.weight(1f)) }
            return
        }
        // APP 신청 실패: 입력한 내용은 그대로 남는다.
        SubmitPhase.Failed -> {
            val isNetworkError = errorMessage.isNullOrBlank() || errorMessage.startsWith("연결이 끊어졌어요")
            DsStatusScreen(
                topTitle = "신청하기",
                icon = if (isNetworkError) UiR.drawable.ic_wifi_off else UiR.drawable.ic_info,
                tone = DsStatusTone.Negative,
                title = "신청서를 보내지 못했어요",
                message = errorMessage ?: "연결이 끊어졌어요.\n입력한 내용은 그대로 남아 있어요.",
                primaryLabel = "다시 보내기", onPrimary = onSubmit, onBack = onBackToEditing,
                secondaryLabel = "신청 내용 확인", onSecondary = onBackToEditing,
            )
            return
        }
        SubmitPhase.Editing -> Unit
    }
    val c = Ds.colors
    DsSubScreen(
        title = "신청 확인",
        onBack = onBack,
        bottomBar = {
            DsButton("신청하기", onSubmit)
            DsButton("내용 수정", onBack, style = DsButtonStyle.Ghost)
        },
    ) {
        StepProgress("최종 확인", 3)
        StepTitle("신청 내용을\n확인해 주세요", "보낸 뒤에는 제공자가 일정과 가격을 검토해요.")
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(DsRadius.card)).background(c.surface).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            KeyValueRow("공간", space?.name.orEmpty())
            if (draft.start != null && draft.end != null) KeyValueRow("이용 기간", formatShortRange(draft.start!!, draft.end!!))
            applyConfirmAttendanceRows(draft, space?.capacity).forEach { (label, value) ->
                KeyValueRow(label, value)
            }
            KeyValueRow("목적", draft.purpose)
            KeyValueRow("활동 계획", draft.plan.lineSequence().firstOrNull().orEmpty().take(24))
            KeyValueRow("추가 비품", draft.equipment.ifBlank { "없음" })
            DsDivider()
            val unitPrice = space?.pricePerUnit?.takeIf { it > 0 }
            val negotiable = space?.let { it.negotiable && unitPrice != null } ?: true
            val isPriceInquiryOnly = space != null && unitPrice == null
            if (!negotiable) {
                KeyValueRow(
                    if (isPriceInquiryOnly) "신청 금액" else "신청 금액(정가)",
                    unitPrice?.let { formatWon(it * draft.days.coerceAtLeast(1)) } ?: "가격 문의",
                    strong = true,
                )
            } else {
                KeyValueRow(
                    "제안 금액",
                    draft.price.trim().replace(",", "").toIntOrNull()?.takeIf { it > 0 }?.let(::formatWon) ?: "-",
                    strong = true,
                )
            }
        }
        Spacer(Modifier.height(20.dp))
        InfoNote("겹치는 기간의 다른 신청이 먼저 승인되면 이 신청은 자동으로 취소될 수 있어요.")
        Spacer(Modifier.height(24.dp))
    }
}

/** 보내는 중 본문: 주황 연한 원 안 스피너 + 안내. */
@Composable
private fun SendingBody(modifier: Modifier) {
    val c = Ds.colors
    Column(modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = "신청서를 보내고 있어요" }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Box(Modifier.size(80.dp).clip(CircleShape).background(c.pointTint), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = c.point, strokeWidth = 3.dp, modifier = Modifier.size(40.dp))
        }
        Spacer(Modifier.height(16.dp))
        Text("신청서를 보내고 있어요", style = DsType.title, color = c.text)
        Spacer(Modifier.height(8.dp))
        Text("끝날 때까지 잠시만 기다려 주세요.", style = DsType.body, color = c.textSub, textAlign = TextAlign.Center)
    }
}

// ── 단계 공통 조각 ──────────────────────────────────────────

@Composable
private fun StepTitle(title: String, subtitle: String) {
    Spacer(Modifier.height(24.dp))
    Text(title, style = DsType.display, color = Ds.colors.text)
    Spacer(Modifier.height(8.dp))
    Text(subtitle, style = DsType.body, color = Ds.colors.textSub)
    Spacer(Modifier.height(24.dp))
}

/** 회색 '신청 공간' 상자. */
@Composable
private fun SpaceBox(caption: String, name: String) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(DsRadius.card)).background(Ds.colors.surface).padding(16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(caption, style = DsType.caption, color = Ds.colors.textSub)
        Text(name, style = DsType.heading, color = Ds.colors.text)
    }
}

@Composable
private fun FieldLabel(text: String) {
    Text(text, style = DsType.labelBold, color = Ds.colors.text)
    Spacer(Modifier.height(8.dp))
}

// ── Preview ─────────────────────────────────────────────────
// 함수마다 Light·Dark 두 장이 나온다. 이름 옆 [ ]는 피그마 화면 이름이다.

/** [APP-01 이용 날짜·인원 선택] */
@LightDarkPreview
@Composable
private fun ApplyDatePreview() = PreviewTheme { ApplyDateContent(previewSpace, previewDraftDates, emptySet(), {}, {}, {}) }

/** [APP-02 신청서 작성 완료] */
@LightDarkPreview
@Composable
private fun ApplyFormFilledPreview() = PreviewTheme { ApplyFormContent(previewSpace, previewDraftFilled, false, {}, {}, {}, {}) }

/** 신청서 작성 - 필수 항목 오류 ('다음'을 누른 뒤에만 보인다, 피그마에 없음) */
@LightDarkPreview
@Composable
private fun ApplyFormErrorPreview() = PreviewTheme { ApplyFormContent(previewSpace, previewDraftDates, true, {}, {}, {}, {}) }

/** [TOAST 임시저장] */
@LightDarkPreview
@Composable
private fun ApplyFormDraftToastPreview() = PreviewTheme { ApplyFormContent(previewSpace, previewDraftFilled, false, {}, {}, {}, {}, initialToast = "임시저장했어요") }

/** [APP-03 신청 최종 확인] */
@LightDarkPreview
@Composable
private fun ApplyConfirmPreview() = PreviewTheme { ApplyConfirmContent(previewSpace, previewDraftFilled, SubmitPhase.Editing, {}, {}, {}) }

/** [APP 신청서 보내는 중] */
@LightDarkPreview
@Composable
private fun ApplySendingPreview() = PreviewTheme { ApplyConfirmContent(previewSpace, previewDraftFilled, SubmitPhase.Sending, {}, {}, {}) }

/** [APP 신청 실패] */
@LightDarkPreview
@Composable
private fun ApplyFailedPreview() = PreviewTheme { ApplyConfirmContent(previewSpace, previewDraftFilled, SubmitPhase.Failed, {}, {}, {}) }

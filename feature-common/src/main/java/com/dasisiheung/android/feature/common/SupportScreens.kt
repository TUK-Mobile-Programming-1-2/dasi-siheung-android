package com.dasisiheung.android.feature.common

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dasisiheung.android.core.data.common.InquiryTypes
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
import com.dasisiheung.android.core.ui.DsTextField
import com.dasisiheung.android.core.ui.DsType
import com.dasisiheung.android.core.ui.dsClickable
import com.dasisiheung.android.core.ui.dsLoadingSemantics
import com.dasisiheung.android.core.ui.rememberDsToastState
import com.dasisiheung.android.core.ui.R as UiR

/** 목록 상태 공통 처리: 스켈레톤·실패·내용. */
@Composable
private fun <T> LoadContent(state: LoadState<T>, content: @Composable (T) -> Unit) {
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
        LoadState.Failed -> Text("불러오지 못했어요. 잠시 뒤 다시 시도해 주세요.", style = DsType.body, color = Ds.colors.textSub, modifier = Modifier.padding(vertical = 24.dp))
        is LoadState.Loaded -> content(state.data)
    }
}

// ── SET-04 차단한 사용자 ────────────────────────────────────

@Composable
fun BlockedUsersScreen(onBack: () -> Unit, viewModel: BlockedUsersViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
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
                            trailing = { DsButton("차단 해제", { viewModel.unblock(user.id) }, Modifier.size(width = 96.dp, height = 40.dp), style = DsButtonStyle.Secondary) },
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
    SubScreen(title = "공지사항", onBack = onBack) {
        Spacer(Modifier.height(8.dp))
        LoadContent(state) { list ->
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
fun NoticeDetailScreen(noticeId: String, onBack: () -> Unit, viewModel: NoticesViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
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
    var expanded by rememberSaveable { mutableIntStateOf(0) }
    SubScreen(title = "자주 묻는 질문", onBack = onBack) {
        Spacer(Modifier.height(8.dp))
        LoadContent(state) { list ->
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
fun InquiryScreen(onBack: () -> Unit, viewModel: InquiryViewModel = hiltViewModel()) {
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    var type by rememberSaveable { mutableStateOf(InquiryTypes.first()) }
    var content by rememberSaveable { mutableStateOf("") }
    var menuOpen by remember { mutableStateOf(false) }
    val photos = remember { mutableStateListOf<String>() }
    val toast = rememberDsToastState()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(INQUIRY_PHOTO_MAX)) { uris ->
        photos.addAll(uris.map { it.toString() }.take(INQUIRY_PHOTO_MAX - photos.size))
    }

    SubScreen(
        title = "1:1 문의",
        onBack = onBack,
        toast = toast,
        bottomBar = {
            DsButton("문의 보내기", enabled = content.isNotBlank() && !busy, onClick = {
                viewModel.send(type, content, photos.size,
                    onSent = { content = ""; photos.clear(); toast.show("문의를 보냈어요. 답변이 오면 알려 드릴게요") },
                    onFailed = { toast.show("문의를 보내지 못했어요. 다시 시도해 주세요") })
            })
        },
    ) {
        Spacer(Modifier.height(16.dp))
        Text("문의 유형", style = DsType.labelBold, color = Ds.colors.text)
        Spacer(Modifier.height(8.dp))
        Box {
            Row(
                Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(DsRadius.sm))
                    .border(1.dp, Ds.colors.lineStrong, RoundedCornerShape(DsRadius.sm))
                    .dsClickable(onClick = { menuOpen = true }, onClickLabel = "문의 유형 고르기")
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
        DsTextField(
            content, { content = it.take(INQUIRY_MAX) },
            label = "문의 내용",
            placeholder = "내용을 자세히 적어 주시면 더 빨리 도와드릴 수 있어요. (최대 1,000자)",
            singleLine = false,
            minHeight = 140.dp,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        )
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (photos.size < INQUIRY_PHOTO_MAX) {
                DashedAddTile(
                    icon = UiR.drawable.ic_camera,
                    label = "사진 ${photos.size}/$INQUIRY_PHOTO_MAX",
                    size = 88,
                    onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                )
            }
            photos.forEach { uri -> PhotoThumb(uri, size = 88, onRemove = { photos.remove(uri) }) }
        }
        Spacer(Modifier.height(16.dp))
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
fun MyReportsScreen(onBack: () -> Unit, viewModel: MyReportsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    SubScreen(title = "내 신고 내역", onBack = onBack) {
        Spacer(Modifier.height(16.dp))
        LoadContent(state) { list ->
            if (list.isEmpty()) Text("신고한 내역이 없어요.", style = DsType.body, color = Ds.colors.textSub)
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                list.forEach { r ->
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(DsRadius.card)).background(Ds.colors.surfaceRaised)
                            .border(1.dp, Ds.colors.line, RoundedCornerShape(DsRadius.card)).padding(16.dp)
                            .semantics(mergeDescendants = true) {},
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${r.date} 신고", style = DsType.caption, color = Ds.colors.textSub, modifier = Modifier.weight(1f))
                            DsBadge(r.status.label)
                        }
                        Text(r.title, style = DsType.headingL, color = Ds.colors.text)
                        Text(r.result, style = DsType.body, color = Ds.colors.textSub)
                    }
                }
            }
        }
    }
}

// ── SET-09~11 약관 · SET-12 오픈소스 라이선스 ───────────────

/** 앱 정보의 약관 문서. 실제 문구는 운영 문서(같은 URL의 웹 문서)에서 받는다. 아래는 시안 예시다. */
enum class CommonDoc(val route: String, val title: String, val effective: String, val sections: List<Pair<String, String>>) {
    Terms("terms", "이용약관", "2026.10.01", listOf(
        "제1조 (목적)" to "이 약관은 다시, 시흥(이하 서비스)이 제공하는 빈 상가 공간 연결 서비스의 이용 조건과 절차를 정해요.",
        "제2조 (회원 가입)" to "만 14세 이상이면 휴대폰 본인 인증을 거쳐 창작자 또는 제공자 계정으로 가입할 수 있어요.",
        "제3조 (신청과 확정)" to "신청은 제공자가 승인한 때에 확정돼요. 이용일 3일 전까지는 무료로 취소할 수 있어요.",
        "제4조 (후기)" to "이용을 마친 뒤 14일 안에 후기를 남길 수 있어요.",
    )),
    Privacy("privacy", "개인정보 처리방침", "2026.10.01", listOf(
        "1. 수집하는 항목" to "휴대폰 번호, 아이디, 닉네임, 신청 내역, 공간 권한 증빙 서류(제공자)",
        "2. 이용 목적" to "본인 확인, 신청·승인 처리, 분쟁 대응, 고객 문의 답변",
        "3. 보관 기간" to "회원 탈퇴 후 30일 동안 보관한 뒤 파기해요. 법령에 따라 보관해야 하는 정보는 정해진 기간 동안 보관해요.",
    )),
    Location("location", "위치기반서비스 이용약관", "2026.10.01", listOf(
        "제1조 (목적)" to "현재 위치를 기준으로 가까운 공간을 보여 주기 위해 위치 정보를 이용해요.",
        "제2조 (보관)" to "위치정보는 검색할 때만 쓰고 서버에 저장하지 않아요.",
        "제3조 (동의 철회)" to "설정 > 앱 권한에서 언제든 위치 권한을 끌 수 있어요.",
    )),
}

@Composable
fun DocumentScreen(doc: CommonDoc, onBack: () -> Unit) {
    SubScreen(title = doc.title, onBack = onBack) {
        Spacer(Modifier.height(16.dp))
        Text("시행일 ${doc.effective}", style = DsType.caption, color = Ds.colors.textSub)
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
    "Kotlin Coroutines" to LicenseKind.Apache,
    "Hilt" to LicenseKind.Apache,
    "Retrofit · OkHttp" to LicenseKind.Apache,
    "Coil" to LicenseKind.Apache,
    "Kakao Map SDK" to LicenseKind.Kakao,
    "Firebase Messaging" to LicenseKind.Apache,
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

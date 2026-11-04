package com.dasisiheung.android.feature.common

import android.content.res.Configuration
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.dasisiheung.android.core.data.common.AccountRole
import com.dasisiheung.android.core.data.common.BlockedUser
import com.dasisiheung.android.core.data.common.Conversation
import com.dasisiheung.android.core.data.common.Faq
import com.dasisiheung.android.core.data.common.MyProfile
import com.dasisiheung.android.core.data.common.MyReport
import com.dasisiheung.android.core.data.common.Notice
import com.dasisiheung.android.core.data.common.ReportReason
import com.dasisiheung.android.core.data.common.ReportStatus
import com.dasisiheung.android.core.data.common.ReportTarget
import com.dasisiheung.android.core.ui.DasiTheme

/*
 * Compose @Preview 전용 예시 데이터. 앱 실행 중에는 쓰지 않는다.
 * 문구는 core-data의 Fake*Repository(Figma 시안 예시)와 맞춰 둔다.
 */

/**
 * 화면 하나를 라이트·다크 두 장으로 그린다. 크기는 피그마 프레임(360×780)과 같다.
 * 피그마 '02 공통' 페이지의 모든 화면이 Light/Dark 한 쌍이라 Preview도 항상 둘 다 본다.
 */
@Preview(name = "Light", group = "Light", showBackground = true, widthDp = 360, heightDp = 780)
@Preview(
    name = "Dark", group = "Dark", showBackground = true, widthDp = 360, heightDp = 780,
    uiMode = Configuration.UI_MODE_NIGHT_YES or Configuration.UI_MODE_TYPE_NORMAL,
)
internal annotation class LightDarkPreview

/** Preview를 앱과 같은 테마(색·글꼴)로 감싼다. 라이트·다크는 [LightDarkPreview]의 uiMode를 따른다. */
@Composable
internal fun PreviewTheme(content: @Composable () -> Unit) {
    DasiTheme(darkTheme = isSystemInDarkTheme(), content = content)
}

internal val previewProfile = MyProfile(
    name = "홍길동",
    nickname = "시흥 창작자 홍길동",
    intro = "배곧에서 핸드메이드 소품을 만들어요",
    role = AccountRole.CREATOR,
    loginId = "creator_siheung",
    region = "시흥",
    joinedAt = "2026.10.01",
    maskedPhone = "010-****-4321",
    hasConfirmedReservation = false,
)

internal val previewConversations = listOf(
    Conversation("c1", "배곧 아브뉴프랑 제공자", "네, 프로젝터 포함 조건 좋아요! 합의안에 동의할게요.", "10:35", 2,
        AccountRole.PROVIDER, "배곧 아브뉴프랑 팝업A", "🏬", 0xFFF7D9C2 to 0xFFE7A47C),
    Conversation("c2", "오이도 빨강등대 스튜디오", "이용 신청서 검토 완료되었습니다. 승인 처리합니다.", "어제", 0,
        AccountRole.PROVIDER, "오이도 바다뷰 2층", "🌊", 0xFFC9DEF2 to 0xFF7AA6D3),
    Conversation("c3", "정왕역 공방 갤러리 제공자", "토요일 오후 4시간 대관 가능해요. 테이블 6개 있어요.", "월요일", 120,
        AccountRole.PROVIDER, "정왕역 인근 공방 갤러리", "🎨", 0xFFD7E8DA to 0xFF93BFA0),
    Conversation("c5", "조명공방", "주말 대여 가능해요. 직접 수령 부탁드려요.", "10.10", 0,
        AccountRole.CREATOR, "거래·대여 · LED 레일등 세트", "💡", 0xFFF3E3B5 to 0xFFD6B25C),
)

internal val previewNotices = listOf(
    Notice("n1", "안내", "11월 정기 점검 (11.05 02:00~04:00)", "2026.10.20", listOf(
        "11월 5일(목) 새벽 2시부터 4시까지 서버 점검이 있어요.",
        "점검 중에는 앱 접속과 채팅이 잠시 멈춰요. 진행 중인 신청과 예약 내역은 그대로 유지돼요.",
    )),
    Notice("n2", "신규", "예약 가능 날짜 캘린더가 생겼어요", "2026.10.14", listOf(
        "공간 상세에서 예약 가능한 날짜를 달력으로 바로 볼 수 있어요.",
        "회색 날짜는 이미 예약이 확정된 날이라 신청할 수 없어요.",
    )),
    Notice("n3", "정책", "위치기반서비스 이용약관 개정 안내", "2026.10.01", listOf(
        "위치정보를 서버에 저장하지 않는다는 내용을 약관에 명확히 넣었어요.",
        "개정 약관은 설정 > 위치기반서비스 이용약관에서 볼 수 있어요.",
    )),
    Notice("n4", "이벤트", "첫 팝업 신청 수수료 무료", "2026.09.25", listOf(
        "12월 31일까지 처음 승인된 신청 1건은 수수료가 없어요.",
        "혜택은 승인 시점에 자동으로 적용돼요.",
    )),
)

internal val previewFaqs = listOf(
    Faq("신청 후 언제 확정되나요?", "제공자가 승인하는 순간 확정돼요. 같은 기간에 겹치는 다른 신청은 자동으로 취소돼요."),
    Faq("취소는 언제까지 할 수 있나요?", "승인 전에는 언제든 취소할 수 있어요. 확정된 예약은 이용 3일 전까지 무료로 취소돼요."),
    Faq("가격 협의는 어떻게 하나요?", "공간 상세에서 제공자에게 채팅으로 문의하면 대화방에서 제공자가 가격을 제안할 수 있어요."),
)

internal val previewMyReports = listOf(
    MyReport("r1", "2026.10.17", "게시글 · 외부 결제를 유도하는 거래", "신고한 게시글이 삭제되고 작성자에게 경고가 갔어요.", ReportStatus.DONE),
    MyReport("r2", "2026.10.09", "채팅 · 욕설·비방", "관리자가 확인하고 있어요. 결과는 알림으로 알려 드려요.", ReportStatus.REVIEWING),
)

internal val previewBlockedUsers = listOf(
    BlockedUser("u1", "시흥러버", "2026.10.15"),
    BlockedUser("u2", "배곧주민", "2026.09.30"),
)

internal val previewReportTarget = ReportTarget(kind = "space", id = "1024", title = "배곧 아브뉴프랑 팝업A")

internal val previewReportReasons = listOf(
    ReportReason("허위 매물·비품 정보 불일치", "사진·비품 정보가 실제와 달라요"),
    ReportReason("불법·부적절한 이용 안내", "허가되지 않은 용도나 위험한 이용을 유도해요"),
    ReportReason("기타", "위 사유에 해당하지 않아요"),
)

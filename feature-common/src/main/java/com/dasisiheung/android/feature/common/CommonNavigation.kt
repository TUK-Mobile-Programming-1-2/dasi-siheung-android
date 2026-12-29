package com.dasisiheung.android.feature.common

import android.net.Uri
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.window.DialogProperties
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.compose.dialog
import androidx.navigation.navArgument
import com.dasisiheung.android.core.data.common.AccountRole

/** 02 공통 화면 경로. 탭 루트(마이·채팅)는 [MY]·[CHAT_LIST]. */
object CommonRoutes {
    const val MY = "common/my"
    const val CHAT_LIST = "common/chats"
    const val CONVERSATION = "common/chats/{id}"
    const val SETTINGS = "common/settings"
    const val ACCOUNT = "common/account?withdraw={withdraw}"
    const val PROFILE = "common/profile"
    const val PHONE = "common/phone"
    const val DND = "common/dnd"
    const val BLOCKED = "common/blocked"
    const val NOTICES = "common/notices"
    const val NOTICE = "common/notices/{id}"
    const val FAQ = "common/faq"
    const val INQUIRY = "common/inquiry"
    internal const val INQUIRY_HISTORY = "common/inquiry/history"
    internal const val INQUIRY_DETAIL = "$INQUIRY_HISTORY/{id}"
    const val MY_REPORTS = "common/reports"
    const val MY_REPORT = "common/reports/{id}"
    const val DOC = "common/doc/{doc}"
    const val LICENSES = "common/licenses"
    const val LICENSE = "common/licenses/{kind}"
    const val PERMISSION = "common/permission"
    const val REPORT = "common/report/{kind}/{id}?title={title}"
    const val PHOTO_RECORD = "common/photo/{id}?space={space}&period={period}"
    const val SESSION_EXPIRED = "common/sys/expired"
    const val OTHER_DEVICE = "common/sys/other-device"

    internal const val ARG_KIND = "kind"
    internal const val ARG_ID = "id"
    internal const val ARG_TITLE = "title"

    fun account(withdraw: Boolean = false) = "common/account?withdraw=$withdraw"
    fun conversation(id: String) = "common/chats/${Uri.encode(id)}"
    fun notice(id: String) = "common/notices/$id"
    fun myReport(id: String) = "common/reports/${Uri.encode(id)}"
    fun doc(doc: CommonDoc) = "common/doc/${doc.route}"
    fun license(kind: LicenseKind) = "common/licenses/${kind.route}"

    /** 통합 신고 센터. [kind]는 space·post·chat·user. */
    fun report(kind: String, id: String, title: String) = "common/report/$kind/${Uri.encode(id)}?title=${Uri.encode(title)}"

    /** 전후 사진 기록. 신청 상세(내 활동)에서 연다. */
    fun photoRecord(applicationId: String, space: String, period: String) =
        "common/photo/${Uri.encode(applicationId)}?space=${Uri.encode(space)}&period=${Uri.encode(period)}"
}

/** [CommonRoutes.report]의 대상 종류. 신고 화면이 사유 목록을 고르는 기준이다. */
object ReportKinds {
    const val SPACE = "space"
    const val POST = "post"
    const val COMMENT = "comment"
    const val CHAT = "chat"
    const val USER = "user"
}

/** 다른 화면(공간 상세·대화방·글 상세)의 "신고하기"가 통합 신고 센터를 여는 단 하나의 입구. */
fun NavController.openReport(kind: String, id: String, title: String) = navigate(CommonRoutes.report(kind, id, title))

/**
 * 02 공통 밖으로 나가는 길. 다른 모듈(홈·내 활동·대화방·로그인)은 호스트가 연결한다.
 */
data class CommonNavigator(
    val openApplications: () -> Unit,
    val openChatTab: () -> Unit,
    val browseSpaces: () -> Unit,
    /**
     * 로그아웃·탈퇴·세션 만료 뒤 로그인 화면으로. [role]이 있으면 그 유형의 로그인 화면(계정 전환).
     * 자격 증명이 실제로 지워진 뒤(또는 만료 안내 화면에서)만 불린다. 인증 성공을 만들어 내지 않는다.
     */
    val toLogin: (role: AccountRole?) -> Unit,
    val appVersion: String,
    /** 창작자 전용. null이면 마이 타일을 숨긴다(제공자 호스트는 null). */
    val openFavorites: (() -> Unit)? = null,
    val openReviews: (() -> Unit)? = null,
    /** 대화방은 아직 호스트가 없을 수 있다. null이면 "아직 연결되지 않았어요"를 보여 주고 이동하지 않는다. */
    val openConversation: ((String) -> Unit)? = null,
    val openChatSearch: (() -> Unit)? = null,
    val openApplicationDetail: ((String) -> Unit)? = null,
    /** 대화방 위쪽 공간 배너 → 공간 상세. null이면 배너를 누를 수 없다. */
    val openSpace: ((spaceId: String) -> Unit)? = null,
    /** 백엔드 번호 변경 API 연동 전까지 기본 false로 두어 릴리스에서 미구현 화면 진입을 막는다. */
    val allowPhoneChange: Boolean = false,
)

/** 02 공통 화면 전체를 그래프에 넣는다. 창작자·제공자 호스트가 같이 쓴다. */
fun NavGraphBuilder.commonGraph(nav: NavController, out: CommonNavigator) {
    val back: () -> Unit = { nav.popBackStack() }

    composable(CommonRoutes.MY) {
        MyScreen(
            onSettings = { nav.navigate(CommonRoutes.SETTINGS) },
            onAccountInfo = { nav.navigate(CommonRoutes.account()) },
            onProfile = { nav.navigate(CommonRoutes.PROFILE) },
            onNotices = { nav.navigate(CommonRoutes.NOTICES) },
            onFaq = { nav.navigate(CommonRoutes.FAQ) },
            onInquiry = { nav.navigate(CommonRoutes.INQUIRY) },
            onApplications = out.openApplications,
            onFavorites = out.openFavorites,
            onReviews = out.openReviews,
            onChats = out.openChatTab,
        )
    }
    composable(CommonRoutes.CHAT_LIST) {
        val context = LocalContext.current
        val notConnected = { what: String -> Toast.makeText(context, "$what 아직 연결되지 않았어요", Toast.LENGTH_SHORT).show() }
        ChatListScreen(
            onOpenConversation = out.openConversation ?: { nav.navigate(CommonRoutes.conversation(it)) },
            onBrowseSpaces = out.browseSpaces,
        )
    }
    composable(
        CommonRoutes.CONVERSATION,
        arguments = listOf(navArgument(CommonRoutes.ARG_ID) { type = NavType.StringType }),
    ) {
        ChatRoomScreen(
            actions = ChatRoomActions(
                onBack = back,
                onReport = { kind, id, title -> nav.openReport(kind, id, title) },
                onOpenSpace = out.openSpace,
            ),
        )
    }
    composable(CommonRoutes.SETTINGS) {
        SettingsScreen(
            appVersion = out.appVersion,
            actions = SettingsActions(
                onBack = back,
                onProfile = { nav.navigate(CommonRoutes.PROFILE) },
                onAccountInfo = { nav.navigate(CommonRoutes.account()) },
                onPhone = if (out.allowPhoneChange) ({ nav.navigate(CommonRoutes.PHONE) }) else null,
                onDnd = { nav.navigate(CommonRoutes.DND) },
                onAppPermissions = { nav.navigate(CommonRoutes.PERMISSION) },
                onBlocked = { nav.navigate(CommonRoutes.BLOCKED) },
                onMyReports = { nav.navigate(CommonRoutes.MY_REPORTS) },
                onNotices = { nav.navigate(CommonRoutes.NOTICES) },
                onFaq = { nav.navigate(CommonRoutes.FAQ) },
                onInquiry = { nav.navigate(CommonRoutes.INQUIRY) },
                onDocument = { nav.navigate(CommonRoutes.doc(it)) },
                onLicenses = { nav.navigate(CommonRoutes.LICENSES) },
                onWithdraw = { nav.navigate(CommonRoutes.account(withdraw = true)) },
                onLoggedOut = { out.toLogin(null) },
                onSwitchAccount = { out.toLogin(it) },
            ),
        )
    }
    composable(
        CommonRoutes.ACCOUNT,
        arguments = listOf(navArgument("withdraw") { type = NavType.BoolType; defaultValue = false }),
    ) { entry ->
        AccountInfoScreen(
            onBack = back,
            onWithdrawn = { out.toLogin(null) },
            openWithdrawOnStart = entry.arguments?.getBoolean("withdraw") == true,
        )
    }
    composable(CommonRoutes.PROFILE) { ProfileScreen(onBack = back) }
    if (out.allowPhoneChange) {
        composable(CommonRoutes.PHONE) { PhoneChangeScreen(onBack = back, onChanged = back) }
    }
    composable(CommonRoutes.DND) { DndScreen(onBack = back) }
    composable(CommonRoutes.BLOCKED) { BlockedUsersScreen(onBack = back) }
    composable(CommonRoutes.NOTICES) { NoticesScreen(onBack = back, onOpen = { nav.navigate(CommonRoutes.notice(it)) }) }
    composable(CommonRoutes.NOTICE) { entry -> NoticeDetailScreen(entry.arguments?.getString("id").orEmpty(), onBack = back) }
    composable(CommonRoutes.FAQ) { FaqScreen(onBack = back) }
    composable(CommonRoutes.INQUIRY) {
        InquiryScreen(onBack = back, onOpenHistory = { nav.navigate(CommonRoutes.INQUIRY_HISTORY) { launchSingleTop = true } })
    }
    // Floating destinations retain the form's composition and its unsent photo grants.
    val inquiryWindow = DialogProperties(usePlatformDefaultWidth = false)
    dialog(CommonRoutes.INQUIRY_HISTORY, dialogProperties = inquiryWindow) {
        InquiryHistoryScreen(onBack = back, onOpen = { id ->
            nav.navigate("${CommonRoutes.INQUIRY_HISTORY}/$id") { launchSingleTop = true }
        })
    }
    dialog(
        CommonRoutes.INQUIRY_DETAIL,
        arguments = listOf(navArgument(CommonRoutes.ARG_ID) { type = NavType.LongType }),
        dialogProperties = inquiryWindow,
    ) {
        InquiryHistoryScreen(onBack = back)
    }
    composable(CommonRoutes.MY_REPORTS) { MyReportsScreen(onBack = back, onOpen = { nav.navigate(CommonRoutes.myReport(it)) }) }
    composable(CommonRoutes.MY_REPORT) { MyReportDetailScreen(onBack = back) }
    composable(CommonRoutes.DOC) { entry ->
        val doc = CommonDoc.entries.firstOrNull { it.route == entry.arguments?.getString("doc") } ?: CommonDoc.Terms
        DocumentScreen(doc, onBack = back)
    }
    composable(CommonRoutes.LICENSES) { LicensesScreen(onBack = back, onOpen = { nav.navigate(CommonRoutes.license(it)) }) }
    composable(CommonRoutes.LICENSE) { entry ->
        val kind = LicenseKind.entries.firstOrNull { it.route == entry.arguments?.getString("kind") } ?: LicenseKind.Apache
        LicenseDetailScreen(kind, onBack = back)
    }
    composable(CommonRoutes.PERMISSION) { PermissionGuideScreen(onBack = back, onBrowseWithout = back) }
    composable(
        CommonRoutes.REPORT,
        arguments = listOf(navArgument(CommonRoutes.ARG_TITLE) { type = NavType.StringType; defaultValue = "" }),
    ) {
        ReportScreen(onBack = back, onMyReports = {
            nav.navigate(CommonRoutes.MY_REPORTS) { popUpTo(CommonRoutes.REPORT) { inclusive = true } }
        })
    }
    composable(
        CommonRoutes.PHOTO_RECORD,
        arguments = listOf(
            navArgument("space") { type = NavType.StringType; defaultValue = "" },
            navArgument("period") { type = NavType.StringType; defaultValue = "" },
        ),
    ) { entry ->
        val id = entry.arguments?.getString(CommonRoutes.ARG_ID).orEmpty()
        PhotoRecordScreen(
            spaceName = entry.arguments?.getString("space").orEmpty(),
            period = entry.arguments?.getString("period").orEmpty(),
            onBack = back,
            onApplicationDetail = out.openApplicationDetail?.let { open -> { open(id) } } ?: {},
        )
    }
    composable(CommonRoutes.SESSION_EXPIRED) { SessionExpiredScreen(onLogin = { out.toLogin(null) }) }
    composable(CommonRoutes.OTHER_DEVICE) { OtherDeviceLoginScreen(onLogin = { out.toLogin(null) }) }
}

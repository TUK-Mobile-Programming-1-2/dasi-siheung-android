package com.dasisiheung.android.feature.explore

import android.net.Uri
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.dasisiheung.android.core.data.explore.Application
import com.dasisiheung.android.core.data.explore.InboxItem
import com.dasisiheung.android.core.data.explore.InboxKind

/** 03 탐색·신청 화면 경로. 탭 루트는 [HOME](창작자 '홈' 탭). */
object ExploreRoutes {
    const val HOME = "explore/home"
    const val SEARCH = "explore/search"
    const val LIST = "explore/list"
    const val FILTER = "explore/filter"
    const val MAP = "explore/map"
    const val SPACE = "explore/space/{id}"
    const val REVIEWS = "explore/space/{id}/reviews"
    const val EQUIPMENT = "explore/space/{id}/equipment"
    const val THEMES = "explore/themes"
    const val INBOX = "explore/inbox"
    const val APPLY_DATE = "explore/apply/{id}/date"
    const val APPLY_FORM = "explore/apply/{id}/form"
    const val APPLY_CONFIRM = "explore/apply/{id}/confirm"
    const val APPLICATION = "explore/application/{id}"
    const val DONE = "explore/done/{kind}?id={id}&summary={summary}"
    const val CHAT = "explore/chat/{id}"

    const val ARG_ID = "id"
    internal const val ARG_KIND = "kind"
    internal const val ARG_SUMMARY = "summary"

    /** 탭바를 보이는 화면(홈 탭 안의 목록·지도 포함). Figma에서 탭바가 그려진 프레임이 기준이다. */
    val tabRoutes = setOf(HOME, LIST, MAP)

    fun space(id: String) = "explore/space/${Uri.encode(id)}"
    fun reviews(id: String) = "explore/space/${Uri.encode(id)}/reviews"
    fun equipment(id: String) = "explore/space/${Uri.encode(id)}/equipment"
    fun applyDate(spaceId: String) = "explore/apply/${Uri.encode(spaceId)}/date"
    fun applyForm(spaceId: String) = "explore/apply/${Uri.encode(spaceId)}/form"
    fun applyConfirm(spaceId: String) = "explore/apply/${Uri.encode(spaceId)}/confirm"
    fun application(id: String) = "explore/application/${Uri.encode(id)}"
    fun done(kind: DoneKind, applicationId: String = "", summary: String = "") =
        "explore/done/${kind.name}?id=${Uri.encode(applicationId)}&summary=${Uri.encode(summary)}"
    fun chat(id: String) = "explore/chat/${Uri.encode(id)}"
}

/** 결과 화면 종류(CHAT 가격 합의 반영 · CANCEL 신청 취소 완료 · CANCEL 예약 취소 완료). */
enum class DoneKind { PriceAgreed, ApplicationCanceled, ReservationCanceled }

/** 알림함 항목을 눌렀을 때 이동할 목적지. 대상 번호가 없으면 이동하지 않는다. */
internal sealed interface InboxDestination {
    data class Chat(val conversationId: String) : InboxDestination
    data class Space(val spaceId: String) : InboxDestination
    data class Application(val applicationId: String) : InboxDestination
}

internal fun inboxDestinationOf(item: InboxItem): InboxDestination? {
    val targetId = item.targetId.trim().takeIf { it.isNotEmpty() } ?: return null
    return when (item.kind) {
        InboxKind.MESSAGE -> InboxDestination.Chat(targetId)
        InboxKind.PRICE_CHANGED -> InboxDestination.Space(targetId)
        else -> InboxDestination.Application(targetId)
    }
}

/**
 * 03 탐색·신청 밖으로 나가는 길. 내 활동(05)·02 공통(신고·전후 사진)은 호스트가 연결한다.
 */
data class ExploreNavigator(
    /** 내 신청 내역(05 내 활동). */
    val openApplications: () -> Unit,
    /** 후기 쓰기(05 내 활동). */
    val openWriteReview: (Application) -> Unit,
    /** 전후 사진 기록(02 공통 COM-04). */
    val openPhotoRecord: (Application) -> Unit,
    /** 통합 신고 센터(02 공통 COM-07). [kind]는 space·chat. */
    val openReport: (kind: String, id: String, title: String) -> Unit,
    /** 접근 권한 안내(02 공통 COM-03). */
    val openPermissionGuide: () -> Unit = {},
)

/** 03 탐색·신청 화면 전체를 그래프에 넣는다. */
fun NavGraphBuilder.exploreGraph(nav: NavController, out: ExploreNavigator) {
    val back: () -> Unit = { nav.popBackStack() }
    val openSpace: (String) -> Unit = { nav.navigate(ExploreRoutes.space(it)) }
    val openList: () -> Unit = { nav.navigate(ExploreRoutes.LIST) { launchSingleTop = true } }
    val openMap: () -> Unit = { nav.navigate(ExploreRoutes.MAP) { launchSingleTop = true } }

    composable(ExploreRoutes.HOME) {
        HomeScreen(
            HomeActions(
                onNotifications = { nav.navigate(ExploreRoutes.INBOX) },
                onSearch = { nav.navigate(ExploreRoutes.SEARCH) { launchSingleTop = true } },
                onCategory = { openList() },
                onMap = openMap,
                onSpace = openSpace,
                onSeeAll = openList,
                onFilter = { nav.navigate(ExploreRoutes.FILTER) },
            ),
        )
    }
    composable(ExploreRoutes.SEARCH) {
        ExploreSearchScreen(
            onBack = back,
            onMap = openMap,
            onFilter = { nav.navigate(ExploreRoutes.FILTER) },
            onSpace = openSpace,
        )
    }
    composable(ExploreRoutes.LIST) {
        ExploreListScreen(
            ExploreListActions(
                onNotifications = { nav.navigate(ExploreRoutes.INBOX) },
                onMap = { nav.navigate(ExploreRoutes.MAP) { popUpTo(ExploreRoutes.LIST) { inclusive = true } } },
                onFilter = { nav.navigate(ExploreRoutes.FILTER) },
                onSpace = openSpace,
            ),
        )
    }
    composable(ExploreRoutes.FILTER) { FilterScreen(onBack = back, onApplied = back) }
    composable(ExploreRoutes.MAP) {
        MapScreen(
            MapActions(
                onBack = back,
                onList = { nav.navigate(ExploreRoutes.LIST) { popUpTo(ExploreRoutes.MAP) { inclusive = true } } },
                onSearch = { nav.navigate(ExploreRoutes.SEARCH) { launchSingleTop = true } },
                onSpace = openSpace,
                onFilter = { nav.navigate(ExploreRoutes.FILTER) },
                onPermissionGuide = out.openPermissionGuide,
            ),
        )
    }
    composable(ExploreRoutes.SPACE) { entry ->
        val id = entry.arguments?.getString(ExploreRoutes.ARG_ID).orEmpty()
        SpaceDetailScreen(
            SpaceDetailActions(
                onBack = back,
                onReviews = { nav.navigate(ExploreRoutes.reviews(id)) },
                onMap = openMap,
                onChat = { nav.navigate(ExploreRoutes.chat(it)) },
                onApply = { nav.navigate(ExploreRoutes.applyDate(id)) },
                onEquipment = { nav.navigate(ExploreRoutes.equipment(id)) },
                onReport = { spaceId, title -> out.openReport("space", spaceId, title) },
            ),
        )
    }
    composable(ExploreRoutes.EQUIPMENT) { SpaceEquipmentScreen(onBack = back) }
    composable(ExploreRoutes.REVIEWS) { ReviewsScreen(onBack = back) }
    composable(ExploreRoutes.THEMES) { ThemeScreen(onBack = back, onOpenArea = { openList() }) }
    composable(ExploreRoutes.INBOX) {
        InboxScreen(onBack = back, onOpen = { item ->
            when (val destination = inboxDestinationOf(item)) {
                is InboxDestination.Chat -> nav.navigate(ExploreRoutes.chat(destination.conversationId))
                is InboxDestination.Space -> openSpace(destination.spaceId)
                is InboxDestination.Application -> nav.navigate(ExploreRoutes.application(destination.applicationId))
                null -> Unit
            }
        })
    }

    // 신청 3단계는 같은 ApplyViewModel 상태(저장소의 작성 중 신청서)를 이어 쓴다.
    composable(ExploreRoutes.APPLY_DATE) { entry ->
        val id = entry.arguments?.getString(ExploreRoutes.ARG_ID).orEmpty()
        ApplyDateScreen(onBack = back, onNext = { nav.navigate(ExploreRoutes.applyForm(id)) })
    }
    composable(ExploreRoutes.APPLY_FORM) { entry ->
        val id = entry.arguments?.getString(ExploreRoutes.ARG_ID).orEmpty()
        ApplyFormScreen(onBack = back, onNext = { nav.navigate(ExploreRoutes.applyConfirm(id)) })
    }
    composable(ExploreRoutes.APPLY_CONFIRM) {
        ApplyConfirmScreen(onBack = back, onSubmitted = { appId ->
            // 보낸 뒤에는 신청 단계로 돌아가지 않게 신청 화면들을 스택에서 뺀다(뒤로 → 공간 상세).
            nav.navigate(ExploreRoutes.application(appId)) { popUpTo(ExploreRoutes.APPLY_DATE) { inclusive = true } }
        })
    }

    composable(ExploreRoutes.APPLICATION) {
        ApplicationStatusScreen(
            ApplicationStatusActions(
                onBack = back,
                onChat = { nav.navigate(ExploreRoutes.chat(it)) },
                onPhotoRecord = out.openPhotoRecord,
                onWriteReview = out.openWriteReview,
                onApplications = out.openApplications,
                onBrowseSpaces = openList,
                onReapply = { nav.navigate(ExploreRoutes.applyDate(it)) },
                onSpace = openSpace,
                onCanceled = { kind ->
                    nav.navigate(ExploreRoutes.done(kind)) { popUpTo(ExploreRoutes.APPLICATION) { inclusive = true } }
                },
            ),
        )
    }
    composable(
        ExploreRoutes.DONE,
        arguments = listOf(
            navArgument(ExploreRoutes.ARG_ID) { type = NavType.StringType; defaultValue = "" },
            navArgument(ExploreRoutes.ARG_SUMMARY) { type = NavType.StringType; defaultValue = "" },
        ),
    ) { entry ->
        val kind = DoneKind.entries.firstOrNull { it.name == entry.arguments?.getString(ExploreRoutes.ARG_KIND) } ?: DoneKind.ApplicationCanceled
        val appId = entry.arguments?.getString(ExploreRoutes.ARG_ID).orEmpty()
        ExploreDoneScreen(
            kind = kind,
            summary = entry.arguments?.getString(ExploreRoutes.ARG_SUMMARY).orEmpty(),
            onBack = back,
            onPrimary = {
                if (kind == DoneKind.PriceAgreed && appId.isNotEmpty()) {
                    nav.navigate(ExploreRoutes.application(appId)) { popUpTo(ExploreRoutes.DONE) { inclusive = true } }
                } else {
                    nav.popBackStack()
                    out.openApplications()
                }
            },
            onSecondary = back,
        )
    }
    composable(ExploreRoutes.CHAT) {
        ChatRoomScreen(
            ChatRoomActions(
                onBack = back,
                onReport = { memberId, name -> out.openReport("user", memberId, name) },
                onAgreementApplied = { appId, agreement ->
                    nav.navigate(ExploreRoutes.done(DoneKind.PriceAgreed, appId, agreementSummary(agreement.price, agreement.condition)))
                },
                onOpenSpace = { nav.navigate(ExploreRoutes.space(it)) },
            ),
        )
    }
}

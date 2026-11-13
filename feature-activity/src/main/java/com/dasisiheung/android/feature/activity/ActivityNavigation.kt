package com.dasisiheung.android.feature.activity

import android.net.Uri
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.dasisiheung.android.core.data.explore.ActivityType
import com.dasisiheung.android.core.data.explore.Region
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** 05 내 활동 화면 경로. 탭 루트는 [HOME](창작자 '내 활동' 탭). */
object ActivityRoutes {
    const val HOME = "activity/home"
    const val WRITE_REVIEW = "activity/review/{applicationId}?reviewId={reviewId}"

    internal const val ARG_APPLICATION_ID = "applicationId"
    internal const val ARG_REVIEW_ID = "reviewId"

    /** 후기 쓰기(ACT-02). [reviewId]가 있으면 그 후기를 고친다. */
    fun writeReview(applicationId: String, reviewId: String? = null) =
        "activity/review/${Uri.encode(applicationId)}" + (reviewId?.let { "?reviewId=${Uri.encode(it)}" } ?: "")
}

/** 내 활동 안의 세 탭(정의서: 신청 내역·찜한 공간·내 후기). */
enum class ActivityTab(val label: String) { Applications("신청 내역"), Favorites("찜한 공간"), Reviews("내 후기") }

/**
 * 다른 화면에서 내 활동의 특정 탭을 열어 달라는 요청(마이의 '신청 내역·찜한 공간·내 후기' 바로가기,
 * 신청 취소 뒤 '내 신청 내역으로'). 호스트가 [select]를 부르고 [ActivityRoutes.HOME]으로 탭을 바꾸면
 * 내 활동 화면이 요청을 받아 그 탭을 보인다. 탭 루트 화면은 탭 전환 때 상태가 복원되므로 앱 전체에 하나만 둔다.
 */
@Singleton
class ActivityTabSelector @Inject constructor() {
    private val _requested = MutableStateFlow<ActivityTab?>(null)
    internal val requested: StateFlow<ActivityTab?> = _requested.asStateFlow()

    fun select(tab: ActivityTab) { _requested.value = tab }
    internal fun consume() { _requested.value = null }
}

/** '찜한 공간과 비슷한 곳' 조건: 찜한 공간들의 생활권과 가장 많이 겹치는 활동 분류. */
data class SimilarSuggestion(val regions: List<Region>, val activity: ActivityType, val count: Int)

/**
 * 05 내 활동 밖으로 나가는 길. 03 탐색·신청 화면(신청 상세·공간·알림함)은 호스트가 연결한다.
 */
data class ActivityNavigator(
    /** 내 활동 탭으로 가서 [ActivityTab]을 고른다(후기 등록 완료 '신청 내역 보기'). */
    val openTab: (ActivityTab) -> Unit,
    /** 알림함(03 NOTI-01). */
    val openNotifications: () -> Unit,
    /** 신청 상세(03 USR-05). */
    val openApplication: (applicationId: String) -> Unit,
    /** 다른 날짜로 다시 신청(03 APP-01). */
    val openReapply: (spaceId: String) -> Unit,
    /** 공간 상세(03 USR-03). */
    val openSpace: (spaceId: String) -> Unit,
    /** 공간 이용 후기(03 USR-08). */
    val openSpaceReviews: (spaceId: String) -> Unit,
    /** 공간 둘러보기(03 탐색 목록). */
    val browseSpaces: () -> Unit,
    /** '찜한 공간과 비슷한 곳': 그 조건으로 탐색 목록을 연다. */
    val openSimilar: (SimilarSuggestion) -> Unit,
)

/** 05 내 활동 화면 전체를 그래프에 넣는다. */
fun NavGraphBuilder.activityGraph(nav: NavController, out: ActivityNavigator) {
    val back: () -> Unit = { nav.popBackStack() }

    composable(ActivityRoutes.HOME) {
        ActivityScreen(
            ActivityActions(
                onNotifications = out.openNotifications,
                onApplication = out.openApplication,
                onWriteReview = { nav.navigate(ActivityRoutes.writeReview(it)) },
                onEditReview = { nav.navigate(ActivityRoutes.writeReview(it.applicationId, it.id)) },
                onReapply = out.openReapply,
                onSpace = out.openSpace,
                onBrowseSpaces = out.browseSpaces,
                onSimilar = out.openSimilar,
            ),
        )
    }
    composable(
        ActivityRoutes.WRITE_REVIEW,
        arguments = listOf(
            navArgument(ActivityRoutes.ARG_REVIEW_ID) { type = NavType.StringType; nullable = true; defaultValue = null },
        ),
    ) {
        WriteReviewScreen(
            WriteReviewActions(
                onBack = back,
                // 등록을 마친 뒤에는 후기 쓰기 화면으로 돌아오지 않게 스택에서 뺀다.
                onSpaceReviews = { spaceId -> nav.popBackStack(); out.openSpaceReviews(spaceId) },
                onApplications = { nav.popBackStack(); out.openTab(ActivityTab.Applications) },
            ),
        )
    }
}

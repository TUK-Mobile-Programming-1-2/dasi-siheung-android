package com.dasisiheung.android.feature.community

import android.net.Uri
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.dasisiheung.android.core.data.community.PostCategory

/** 04 커뮤니티 화면 경로. 탭 루트는 [FEED](창작자 '동네생활' 탭). */
object CommunityRoutes {
    const val FEED = "community/feed"
    const val POST = "community/post/{id}"
    const val WRITE = "community/write?id={id}&category={category}"
    const val POSTED = "community/posted/{id}"

    internal const val ARG_ID = "id"
    internal const val ARG_CATEGORY = "category"

    /** 탭바를 보이는 화면. Figma에서 탭바가 그려진 프레임(COMM-01)이 기준이다. */
    val tabRoutes = setOf(FEED)

    fun post(id: String) = "community/post/${Uri.encode(id)}"
    /** 글쓰기. [category]는 피드에서 고른 분류(전체면 null), [editId]가 있으면 그 글 수정. */
    fun write(category: PostCategory? = null, editId: String? = null) =
        "community/write?id=${Uri.encode(editId.orEmpty())}&category=${category?.name.orEmpty()}"
    fun posted(id: String) = "community/posted/${Uri.encode(id)}"
}

/**
 * 04 커뮤니티 밖으로 나가는 길. 알림함(03)·통합 신고 센터(02)는 호스트가 연결한다.
 */
data class CommunityNavigator(
    /** 알림함(03 탐색·신청 NOTI-01). */
    val openNotifications: () -> Unit,
    /** 통합 신고 센터(02 공통 COM-07). kind는 post·comment. */
    val openReport: (kind: String, id: String, title: String) -> Unit,
)

/** 04 커뮤니티 화면 전체를 그래프에 넣는다. */
fun NavGraphBuilder.communityGraph(nav: NavController, out: CommunityNavigator) {
    val back: () -> Unit = { nav.popBackStack() }
    val toFeed: () -> Unit = { if (!nav.popBackStack(CommunityRoutes.FEED, inclusive = false)) nav.navigate(CommunityRoutes.FEED) }

    composable(CommunityRoutes.FEED) {
        FeedScreen(
            FeedActions(
                onNotifications = out.openNotifications,
                onPost = { nav.navigate(CommunityRoutes.post(it)) },
                onWrite = { nav.navigate(CommunityRoutes.write(it)) },
            ),
        )
    }
    composable(CommunityRoutes.POST) {
        PostDetailScreen(
            PostDetailActions(
                onBack = back,
                onReport = { id, title -> out.openReport("post", id, title) },
                onReportComment = { id, title -> out.openReport("comment", id, title) },
                onEdit = { nav.navigate(CommunityRoutes.write(editId = it)) },
                onDeleted = back,
            ),
        )
    }
    composable(
        CommunityRoutes.WRITE,
        arguments = listOf(
            navArgument(CommunityRoutes.ARG_ID) { type = NavType.StringType; defaultValue = "" },
            navArgument(CommunityRoutes.ARG_CATEGORY) { type = NavType.StringType; defaultValue = "" },
        ),
    ) { entry ->
        val editing = !entry.arguments?.getString(CommunityRoutes.ARG_ID).isNullOrEmpty()
        WriteScreen(
            WriteActions(
                onBack = back,
                onViewSavedPost = { id ->
                    if (editing) nav.popBackStack()
                    else nav.navigate(CommunityRoutes.post(id)) { popUpTo(CommunityRoutes.WRITE) { inclusive = true } }
                },
                onPosted = { id ->
                    if (editing) {
                        // 수정은 결과 화면 없이 글 상세로 돌아간다(상세는 저장소 변경을 보고 다시 그린다).
                        nav.popBackStack()
                    } else {
                        // 올린 뒤에는 글쓰기로 돌아가지 않게 스택에서 뺀다(POST 게시글 등록 완료).
                        nav.navigate(CommunityRoutes.posted(id)) { popUpTo(CommunityRoutes.WRITE) { inclusive = true } }
                    }
                },
            ),
        )
    }
    composable(CommunityRoutes.POSTED) { entry ->
        val id = entry.arguments?.getString(CommunityRoutes.ARG_ID).orEmpty()
        PostedScreen(
            onViewPost = { nav.navigate(CommunityRoutes.post(id)) { popUpTo(CommunityRoutes.POSTED) { inclusive = true } } },
            onFeed = toFeed,
        )
    }
}

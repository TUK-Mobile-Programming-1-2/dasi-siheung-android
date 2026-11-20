package com.dasisiheung.android

import android.content.Context
import coil3.SingletonImageLoader
import com.dasisiheung.android.core.data.auth.AuthRepository
import com.dasisiheung.android.core.data.auth.SessionState
import com.dasisiheung.android.core.data.explore.AccountScoped
import com.dasisiheung.android.core.data.explore.ApplicationRepository
import com.dasisiheung.android.core.data.explore.ChatRoomRepository
import com.dasisiheung.android.core.data.explore.SpaceRepository
import com.dasisiheung.android.feature.explore.SearchConditions
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * 로그아웃·탈퇴하거나 다른 계정으로 바뀌면, 메모리에 남은 이전 계정의 상태와 디스크 캐시를 비운다.
 * 저장소(@Singleton)가 들고 있는 대화방 번호·신청서 초안·찜 요약·최근 검색, 검색 조건, 떠 있는 채팅 알림,
 * 이미지/지도 임시 캐시 디렉터리가 대상이다.
 * 로그인 직후(이전 계정이 없을 때)는 비우지 않는다. 로그인과 동시에 불러온 데이터를 지우지 않게 하려는 것이다.
 * 알림에서 들어온 이동 대상은 알림을 띄운 계정에 묶여 있어 MainActivity가 직접 버린다([NotificationTap.ownedBy]).
 */
@Singleton
class AccountStateCleaner @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val auth: AuthRepository,
    private val spaces: SpaceRepository,
    private val applications: ApplicationRepository,
    private val rooms: ChatRoomRepository,
    private val blocks: com.dasisiheung.android.core.data.remote.ServerBlockList,
    private val searchConditions: SearchConditions,
    private val chatNotifications: ChatNotificationCenter,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    fun start() {
        scope.launch {
            observeAccountChanges(auth.session) { clear() }
        }
    }

    private fun clear() {
        listOf<Any>(spaces, applications, rooms, blocks).forEach { (it as? AccountScoped)?.clearAccountState() }
        searchConditions.reset()
        chatNotifications.clearAll()
        val imageLoader = SingletonImageLoader.get(context)
        imageLoader.memoryCache?.clear()
        scope.launch(Dispatchers.IO) {
            runCatching { imageLoader.diskCache?.clear() }
            runCatching { clearDirectoryContents(context.cacheDir, except = IMAGE_CACHE_DIR) }
        }
    }
}

internal suspend fun observeAccountChanges(
    session: Flow<SessionState>,
    onClear: () -> Unit,
) {
    var previous: Long? = null
    session.map { (it as? SessionState.LoggedIn)?.memberId }.collect { current ->
        if (previous != null && current != previous) onClear()
        previous = current
    }
}

internal fun clearDirectoryContents(dir: File?, except: String? = null) {
    if (dir == null || !dir.isDirectory) return
    dir.listFiles()?.filterNot { it.name == except }?.forEach { it.deleteRecursively() }
}

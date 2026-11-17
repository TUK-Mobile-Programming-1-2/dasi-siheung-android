package com.dasisiheung.android

import com.dasisiheung.android.core.data.auth.AuthRepository
import com.dasisiheung.android.core.data.auth.SessionState
import com.dasisiheung.android.core.data.explore.AccountScoped
import com.dasisiheung.android.core.data.explore.ApplicationRepository
import com.dasisiheung.android.core.data.explore.ChatRoomRepository
import com.dasisiheung.android.core.data.explore.SpaceRepository
import com.dasisiheung.android.feature.explore.SearchConditions
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * 로그아웃하거나 다른 계정으로 바뀌면, 메모리에 남은 이전 계정의 상태를 비운다.
 * 저장소(@Singleton)가 들고 있는 대화방 번호·신청서 초안·찜 요약·최근 검색, 검색 조건, 떠 있는 채팅 알림이 대상이다.
 * 로그인 직후(이전 계정이 없을 때)는 비우지 않는다. 로그인과 동시에 불러온 데이터를 지우지 않게 하려는 것이다.
 */
@Singleton
class AccountStateCleaner @Inject constructor(
    private val auth: AuthRepository,
    private val spaces: SpaceRepository,
    private val applications: ApplicationRepository,
    private val rooms: ChatRoomRepository,
    private val blocks: com.dasisiheung.android.core.data.remote.ServerBlockList,
    private val searchConditions: SearchConditions,
    private val chatNotifications: ChatNotificationCenter,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _changed = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** 계정이 바뀌어 상태를 비웠다. 화면이 들고 있는 계정별 상태(알림에서 들어온 대화방 등)를 비울 때 듣는다. */
    val changed: SharedFlow<Unit> = _changed

    fun start() {
        scope.launch {
            var previous: Long? = null
            auth.session.map { (it as? SessionState.LoggedIn)?.memberId }.collect { current ->
                if (previous != null && current != previous) clear()
                previous = current
            }
        }
    }

    private fun clear() {
        listOf<Any>(spaces, applications, rooms, blocks).forEach { (it as? AccountScoped)?.clearAccountState() }
        searchConditions.reset()
        chatNotifications.clearAll()
        _changed.tryEmit(Unit)
    }
}

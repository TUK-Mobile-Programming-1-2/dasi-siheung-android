package com.dasisiheung.android.core.data.remote

import com.dasisiheung.android.core.data.tryOrNull
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 모든 대화의 안읽은 메시지 수 합계. 하단 탭 '채팅' 아이콘의 숫자 배지에 쓴다.
 *
 * 값은 세 곳에서 바뀐다: 서버의 탭 배지용 API(`GET /conversations/unread-count`, [refresh]),
 * 대화 목록을 불러올 때([set], 목록의 안읽음 합계), 대화방에서 읽음 처리한 직후([refresh]).
 * 로그아웃하면 [clear]로 비운다.
 */
class UnreadBadge(private val api: DasiApi) {
    private val _count = MutableStateFlow(0)
    val count: StateFlow<Int> = _count.asStateFlow()

    /** 서버에서 합계를 받아 온다. 실패하면 지금 값을 그대로 둔다. */
    suspend fun refresh() {
        val n = tryOrNull { ApiCall.call { api.unreadCount() }.count } ?: return
        _count.value = n.coerceIn(0, Int.MAX_VALUE.toLong()).toInt()
    }

    fun set(n: Int) { _count.value = n.coerceAtLeast(0) }

    fun clear() { _count.value = 0 }
}

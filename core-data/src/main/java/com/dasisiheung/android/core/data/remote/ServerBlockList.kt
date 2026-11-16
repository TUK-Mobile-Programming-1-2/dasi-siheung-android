package com.dasisiheung.android.core.data.remote

import com.dasisiheung.android.core.data.common.BlockedUser
import com.dasisiheung.android.core.data.explore.AccountScoped

/**
 * 차단한 사용자 목록(서버: `/members/me/blocks`). 서버가 차단 여부를 정하므로 이 클래스는 호출만 하고,
 * 글·댓글을 앱에서 걸러 낼 때 쓰도록 마지막으로 받은 번호만 기억한다([blockedIds]).
 */
class ServerBlockList(private val api: DasiApi) : AccountScoped {
    @Volatile private var ids: Set<String> = emptySet()

    /** 마지막으로 서버에서 받은 차단 회원 번호. 계정이 바뀌면 비운다. */
    fun blockedIds(): Set<String> = ids

    /** 최근 차단 순. 목록 전체를 받아 번호 캐시도 맞춘다. */
    suspend fun all(): List<BlockedUser> {
        val rows = ArrayList<BlockedMemberDto>()
        var page = 0
        do {
            val res = ApiCall.call { api.blocks(page = page, size = PAGE) }
            rows += res.content
            page++
        } while (res.hasNext && page < MAX_PAGES)
        ids = rows.map { it.id.toString() }.toSet()
        return rows.map { BlockedUser(it.id.toString(), it.name, it.blockedAt?.take(10)?.replace('-', '.').orEmpty()) }
    }

    /** 걸러 내기용 번호만 새로 받는다. 실패하면 지금 값을 그대로 둔다. */
    suspend fun refreshIds(): Set<String> {
        runCatching { all() }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
        return ids
    }

    suspend fun block(memberId: Long) {
        ApiCall.call { api.block(memberId) }
        ids = ids + memberId.toString()
    }

    suspend fun unblock(memberId: Long) {
        ApiCall.callUnit { api.unblock(memberId) }
        ids = ids - memberId.toString()
    }

    override fun clearAccountState() { ids = emptySet() }

    private companion object {
        const val PAGE = 100
        const val MAX_PAGES = 20
    }
}

package com.dasisiheung.android.core.data.remote

import com.dasisiheung.android.core.data.common.BlockedUser
import com.dasisiheung.android.core.data.common.StaleSessionException
import com.dasisiheung.android.core.data.explore.AccountScoped
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 차단한 사용자 목록(서버: `/members/me/blocks`). 서버가 차단 여부를 정하므로 이 클래스는 호출만 하고,
 * 글·댓글을 앱에서 걸러 낼 때 쓰도록 마지막으로 받은 번호만 기억한다([blockedIds]).
 */
class ServerBlockList(
    private val api: DasiApi,
    private val sessionScope: () -> Long = { 0L },
    private val nanoTime: () -> Long = System::nanoTime,
) : AccountScoped {
    private class AccountCache(val scope: Long) {
        val requests = Mutex()
        var ids: Set<String> = emptySet()
        var refreshedAt: Long? = null
        var refreshFailures = 0L
    }

    private var cache = AccountCache(sessionScope())

    /** 마지막으로 서버에서 받은 차단 회원 번호. 계정이 바뀌면 비운다. */
    fun blockedIds(): Set<String> = synchronized(this) { activeCache().ids }

    /** 최근 차단 순. 목록 전체를 받아 번호 캐시도 맞춘다. */
    suspend fun all(): List<BlockedUser> {
        val account = synchronized(this) { activeCache() }
        return account.requests.withLock {
            load(account).map { BlockedUser(it.id.toString(), it.name, it.blockedAt?.take(10)?.replace('-', '.').orEmpty()) }
        }
    }

    private suspend fun load(account: AccountCache): List<BlockedMemberDto> {
        val rows = ArrayList<BlockedMemberDto>()
        var page = 0
        do {
            synchronized(this) { requireCurrent(account) }
            val res = ApiCall.call { api.blocks(page = page, size = PAGE) }
            rows += res.content
            page++
        } while (res.hasNext && page < MAX_PAGES)
        synchronized(this) {
            requireCurrent(account)
            account.ids = rows.map { it.id.toString() }.toSet()
            account.refreshedAt = nanoTime()
        }
        return rows
    }

    /** 걸러 내기용 번호는 짧게 재사용한다. 조회에 실패하면 지금 값을 그대로 둔다. */
    suspend fun refreshIds(): Set<String> {
        val (account, failuresAtStart) = synchronized(this) {
            val active = activeCache()
            active to active.refreshFailures
        }
        return account.requests.withLock {
            val cachedIds = synchronized(this) {
                requireCurrent(account)
                val fresh = account.refreshedAt?.let { nanoTime() - it < TTL_NANOS } == true
                // Waiters share the failed attempt's fallback. A later caller can retry immediately.
                account.ids.takeIf { fresh || account.refreshFailures != failuresAtStart }
            }
            if (cachedIds != null) return@withLock cachedIds
            try {
                load(account)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                synchronized(this) {
                    requireCurrent(account)
                    account.refreshFailures++
                }
            }
            synchronized(this) {
                requireCurrent(account)
                account.ids
            }
        }
    }

    suspend fun block(memberId: Long) {
        update(memberId, blocked = true)
    }

    suspend fun unblock(memberId: Long) {
        update(memberId, blocked = false)
    }

    private suspend fun update(memberId: Long, blocked: Boolean) {
        val account = synchronized(this) { activeCache() }
        account.requests.withLock {
            synchronized(this) { requireCurrent(account) }
            if (blocked) ApiCall.call { api.block(memberId) } else ApiCall.callUnit { api.unblock(memberId) }
            synchronized(this) {
                // 서버에는 이미 반영됐다. 그 사이 계정이 바뀌었으면 이전 계정 캐시만 건너뛰고 실패로 알리지 않는다.
                if (activeCache() !== account) return@withLock
                val id = memberId.toString()
                account.ids = if (blocked) account.ids + id else account.ids - id
            }
        }
    }

    override fun clearAccountState() {
        synchronized(this) { cache = AccountCache(sessionScope()) }
    }

    // Called under the state monitor. A new cache also gets its own request mutex.
    private fun activeCache(): AccountCache {
        val scope = sessionScope()
        if (cache.scope != scope) cache = AccountCache(scope)
        return cache
    }

    private fun requireCurrent(account: AccountCache) {
        // 코루틴 취소가 아니라 일반 실패로 알린다. CancellationException이면 호출한 화면이 실패 처리를 건너뛰어
        // 로딩 상태로 멈춘다(예: 게시글 상세 댓글).
        if (activeCache() !== account) throw StaleSessionException()
    }

    private companion object {
        const val PAGE = 100
        const val MAX_PAGES = 20
        const val TTL_NANOS = 60_000_000_000L
    }
}

package com.dasisiheung.android.core.data.common

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/**
 * 차단한 사용자 목록. 서버에 차단 API가 없어서(docs/openapi3.yaml에 없음) 이 기기에만 저장한다.
 * 계정마다 따로 보관하고(로그아웃해도 그 계정의 목록은 남는다), 상대에게 실제로 막히는 것이 아니라
 * 이 앱에서 메시지를 주고받는 입력을 막는 것이다. 서버 API가 생기면 이 클래스를 서버 호출로 바꾼다.
 */
class LocalBlockList(context: Context, private val memberId: () -> Long) {
    private val prefs = context.applicationContext.getSharedPreferences("blocked_users", Context.MODE_PRIVATE)
    private val key get() = "member_${memberId()}"

    @Synchronized fun all(): List<BlockedUser> = read()

    @Synchronized fun isBlocked(userId: String): Boolean = read().any { it.id == userId }

    @Synchronized fun block(userId: String, nickname: String) {
        if (userId.isBlank()) return
        val rows = read().filterNot { it.id == userId }
        write(listOf(BlockedUser(userId, nickname, LocalDate.now().toString().replace('-', '.'))) + rows)
    }

    @Synchronized fun unblock(userId: String) = write(read().filterNot { it.id == userId })

    private fun read(): List<BlockedUser> = runCatching {
        val arr = JSONArray(prefs.getString(key, null) ?: return emptyList())
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            BlockedUser(o.getString("id"), o.optString("nickname"), o.optString("blockedAt"))
        }
    }.getOrDefault(emptyList())

    private fun write(rows: List<BlockedUser>) {
        val arr = JSONArray()
        rows.forEach { arr.put(JSONObject().put("id", it.id).put("nickname", it.nickname).put("blockedAt", it.blockedAt)) }
        prefs.edit().putString(key, arr.toString()).apply()
    }
}

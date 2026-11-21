package com.dasisiheung.android.core.data.remote

import android.content.SharedPreferences
import com.dasisiheung.android.core.data.explore.ActivityType
import com.dasisiheung.android.core.data.explore.ApplicationDraft
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.LocalDate

/** Private device storage. Keys contain only numeric server IDs, never user-entered content. */
interface ApplicationDraftStore {
    fun read(memberId: Long, spaceId: String): ApplicationDraft?
    fun write(memberId: Long, draft: ApplicationDraft)
    fun remove(memberId: Long, spaceId: String)
    /** 한 회원의 초안을 모두 지운다(로그아웃·계정 전환·탈퇴). */
    fun removeAll(memberId: Long)
    /** [memberId] 말고 다른 회원의 초안과, 보관 기간이 지난 초안을 모두 지운다(로그인할 때). */
    fun removeOthersAndExpired(memberId: Long)
}

/**
 * 초안에는 사용자가 쓴 글(목적·방문객·계획·비품)이 들어 있다. 공용 기기에서 무기한 남지 않도록
 * 마지막 저장 뒤 [DRAFT_TTL_MILLIS]가 지난 초안은 읽을 때 지우고 없는 것으로 본다.
 */
class PreferencesApplicationDraftStore(
    private val preferences: SharedPreferences,
    private val now: () -> Long = System::currentTimeMillis,
) : ApplicationDraftStore {
    private fun key(memberId: Long, spaceId: String): String {
        require(memberId > 0 && spaceId.matches(Regex("[1-9][0-9]*")))
        return "draft_${memberId}_$spaceId"
    }
    override fun read(memberId: Long, spaceId: String): ApplicationDraft? {
        val record = preferences.getString(key(memberId, spaceId), null)?.let { Json.decodeFromString<DraftRecord>(it) } ?: return null
        val savedAt = record.savedAt
        if (savedAt != null && now() - savedAt > DRAFT_TTL_MILLIS) {
            preferences.edit().remove(key(memberId, spaceId)).apply() // 화면 스레드를 막지 않게 비동기로 지운다
            return null
        }
        return record.toDraft(spaceId)
    }

    override fun write(memberId: Long, draft: ApplicationDraft) {
        val record = DraftRecord.from(draft).copy(savedAt = now())
        check(preferences.edit().putString(key(memberId, draft.spaceId), Json.encodeToString(record)).commit()) { "draft write failed" }
    }

    override fun removeOthersAndExpired(memberId: Long) {
        val own = "draft_${memberId}_"
        val stale = preferences.all.filter { (key, value) ->
            key.startsWith("draft_") && (!key.startsWith(own) || isExpired(value as? String))
        }.keys
        if (stale.isEmpty()) return
        val editor = preferences.edit()
        stale.forEach { editor.remove(it) }
        check(editor.commit()) { "draft removal failed" }
    }

    private fun isExpired(json: String?): Boolean {
        val savedAt = json?.let { runCatching { Json.decodeFromString<DraftRecord>(it).savedAt }.getOrNull() } ?: return false
        return now() - savedAt > DRAFT_TTL_MILLIS
    }

    override fun removeAll(memberId: Long) {
        val prefix = "draft_${memberId}_"
        val keys = preferences.all.keys.filter { it.startsWith(prefix) }
        if (keys.isEmpty()) return
        val editor = preferences.edit()
        keys.forEach { editor.remove(it) }
        check(editor.commit()) { "draft removal failed" }
    }

    companion object {
        /** 초안 보관 기간: 마지막 저장 뒤 30일. */
        const val DRAFT_TTL_MILLIS = 30L * 24 * 60 * 60 * 1000
    }
    override fun remove(memberId: Long, spaceId: String) {
        check(preferences.edit().remove(key(memberId, spaceId)).commit()) { "draft removal failed" }
    }
}

@Serializable
private data class DraftRecord(
    val start: String? = null, val end: String? = null, val people: Int = 1, val noticeChecked: Boolean = false,
    val activityType: String? = null, val purpose: String = "", val visitors: String = "", val plan: String = "",
    val price: String = "", val equipment: String = "",
    /** 마지막 저장 시각(epoch ms). 이 필드가 없던 기록은 null이고 만료로 보지 않는다. */
    val savedAt: Long? = null,
) {
    fun toDraft(spaceId: String) = ApplicationDraft(spaceId, start?.let(LocalDate::parse), end?.let(LocalDate::parse), people,
        noticeChecked, activityType?.let { ActivityType.valueOf(it) }, purpose, visitors, plan, price, equipment)
    companion object {
        fun from(d: ApplicationDraft) = DraftRecord(d.start?.toString(), d.end?.toString(), d.people, d.noticeChecked,
            d.activityType?.name, d.purpose, d.visitors, d.plan, d.price, d.equipment)
    }
}

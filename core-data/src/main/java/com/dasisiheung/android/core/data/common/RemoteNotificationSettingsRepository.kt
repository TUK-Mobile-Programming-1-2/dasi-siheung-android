package com.dasisiheung.android.core.data.common

import com.dasisiheung.android.core.data.ApiResult
import com.dasisiheung.android.core.data.AuthorizedCalls
import com.dasisiheung.android.core.data.NotificationSettingsBody
import com.dasisiheung.android.core.data.RemoteMemberApi
import com.dasisiheung.android.core.data.apiCall
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Backend #53: the member's notification settings, kept on the server. They show only for the identity they were read
 * for, and are read again whenever a settings screen opens ([refresh]): a PUT replaces all eight, so it must never carry
 * values another device has since changed (a withdrawn marketing consent above all).
 * A change shows at once, goes as a full replace, and then the saved reply shows. A 4xx refusal puts the old values back;
 * any other failure (no reply, 5xx, cancelled) may have been saved, so the old values stay on screen marked stale and are
 * read again; a stale or never-read value refuses changes (and starts a read) instead of sending a guess.
 * Writes go one at a time, so a quick second switch builds on the first. Every finished write is counted, and a read that
 * began before the last one finished is dropped: it may predate it. So is a read older than one that already landed; a later
 * read that failed voids nothing, so the freshest value actually read is what a full replace builds on.
 * ponytail: until the first read lands the screen shows the defaults; add a loading state to the interface if that shows.
 */
class RemoteNotificationSettingsRepository(
    private val calls: AuthorizedCalls,
    private val members: RemoteMemberApi,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) : NotificationSettingsRepository {
    private class Loaded(val scope: Long, val settings: NotificationSettings, val fresh: Boolean = true)
    private val loaded = MutableStateFlow<Loaded?>(null)
    private val writes = Mutex()
    /** Finished writes, changed under [writes]. */
    @Volatile private var written = 0L
    /** Started reads, numbered. */
    private val reads = java.util.concurrent.atomic.AtomicLong()
    /** The newest read that landed, changed under [writes]. */
    private var landed = 0L

    override val settings: StateFlow<NotificationSettings> = combineState(calls.snapshot, loaded) { snap, l ->
        if (l?.scope == snap.scope) l.settings else NotificationSettings()
    }

    init { scope.launch { calls.snapshot.collectLatest { load(it) } } }

    override suspend fun refresh() = load(calls.snapshot.value)

    private suspend fun load(origin: SessionSnapshot) {
        if (origin.role == null) return
        val readAt = written
        val read = reads.incrementAndGet()
        val body = try {
            (calls.read(origin) { auth -> apiCall { members.notificationSettings(auth) } } as? ApiResult.Success)?.data
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null // what is shown stays, and a change is refused until a read lands
        } ?: return
        writes.withLock {
            if (calls.snapshot.value == origin && readAt == written && read > landed) {
                landed = read
                loaded.value = Loaded(origin.scope, body.toSettings())
            }
        }
    }

    override suspend fun update(settings: NotificationSettings) = writes.withLock {
        val origin = calls.identity()
        val previous = loaded.value?.takeIf { it.scope == origin.scope && it.fresh }
            ?: run { scope.launch { load(origin) }; throw PendingBackendException("notification settings not read yet") }
        loaded.value = Loaded(origin.scope, settings)
        val saved = try {
            calls.mutateOnce(origin) { auth -> apiCall { members.updateNotificationSettings(auth, settings.toBody()) } }.dataOrThrow()
        } catch (e: Throwable) { // any way out of an unconfirmed write is counted and marked
            written++
            val refused = (e as? RemoteCallException)?.failure?.status?.let { it in 400..499 } == true
            if (loaded.value?.scope == origin.scope) loaded.value = if (refused) previous else Loaded(origin.scope, previous.settings, fresh = false)
            if (!refused) scope.launch { load(origin) }
            throw e
        }
        written++
        if (loaded.value?.scope == origin.scope) loaded.value = Loaded(origin.scope, saved.toSettings())
    }

    private fun NotificationSettingsBody.toSettings() =
        NotificationSettings(push, chat, activity, favoriteSpace, marketing, dndEnabled, dndStartHour, dndEndHour)

    private fun NotificationSettings.toBody() =
        NotificationSettingsBody(push, chat, activity, favoriteSpace, marketing, dndEnabled, dndStartHour, dndEndHour)
}

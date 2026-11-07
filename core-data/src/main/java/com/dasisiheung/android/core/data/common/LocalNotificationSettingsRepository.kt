package com.dasisiheung.android.core.data.common

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import com.dasisiheung.android.core.data.settingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException

/**
 * The server has no notification settings yet (backend#52), so they stay on this device: a switch is saved and
 * honoured at once instead of failing as pending. They belong to the device, not to the signed-in account, except
 * [NotificationSettings.marketing]: consent is a person's, so it is never stored and starts off on every run.
 * Only this class writes these keys, so the stored file is read once and [settings] is then the truth. A change shows
 * in [settings] before it is written, so the next switch builds on it; a failed write puts the old value back.
 * An unreadable file means everything off rather than the defaults: a saved "off" is never silently turned on.
 * ponytail: a switch made before the first read finishes still starts from the defaults (a startup instant only), and
 * this whole class goes once backend#52 ships.
 */
class LocalNotificationSettingsRepository(private val store: DataStore<Preferences>, scope: CoroutineScope) : NotificationSettingsRepository {
    private val state = MutableStateFlow(NotificationSettings())
    override val settings: StateFlow<NotificationSettings> = state.asStateFlow()
    private val writes = Mutex()
    private val loaded = scope.async {
        state.value = try { store.data.first().toSettings() } catch (_: IOException) { ALL_OFF }
    }

    override suspend fun update(settings: NotificationSettings) {
        loaded.await()
        writes.withLock {
            val previous = state.value
            state.value = settings
            try {
                store.edit { it.write(settings) }
            } catch (e: Exception) {
                state.value = previous
                throw e
            }
        }
    }

    private fun Preferences.toSettings() = NotificationSettings().let { d ->
        NotificationSettings(
            push = this[PUSH] ?: d.push, chat = this[CHAT] ?: d.chat, activity = this[ACTIVITY] ?: d.activity,
            favoriteSpace = this[FAVORITE_SPACE] ?: d.favoriteSpace, marketing = false,
            dndEnabled = this[DND] ?: d.dndEnabled, dndStartHour = this[DND_START] ?: d.dndStartHour, dndEndHour = this[DND_END] ?: d.dndEndHour,
        )
    }

    private fun androidx.datastore.preferences.core.MutablePreferences.write(s: NotificationSettings) {
        this[PUSH] = s.push; this[CHAT] = s.chat; this[ACTIVITY] = s.activity; this[FAVORITE_SPACE] = s.favoriteSpace
        this[DND] = s.dndEnabled; this[DND_START] = s.dndStartHour; this[DND_END] = s.dndEndHour
    }

    private companion object {
        val ALL_OFF = NotificationSettings(push = false, chat = false, activity = false, favoriteSpace = false, marketing = false)
        val PUSH = booleanPreferencesKey("notification_push")
        val CHAT = booleanPreferencesKey("notification_chat")
        val ACTIVITY = booleanPreferencesKey("notification_activity")
        val FAVORITE_SPACE = booleanPreferencesKey("notification_favorite_space")
        val DND = booleanPreferencesKey("notification_dnd")
        val DND_START = intPreferencesKey("notification_dnd_start_hour")
        val DND_END = intPreferencesKey("notification_dnd_end_hour")
    }
}

fun localNotificationSettings(context: Context): NotificationSettingsRepository =
    LocalNotificationSettingsRepository(context.settingsStore, CoroutineScope(SupervisorJob() + Dispatchers.IO))

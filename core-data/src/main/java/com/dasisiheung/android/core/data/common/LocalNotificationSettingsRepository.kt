package com.dasisiheung.android.core.data.common

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import com.dasisiheung.android.core.data.settingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.io.IOException

/**
 * The server has no notification settings yet (backend#52), so they stay on this device: a switch is saved and
 * honoured at once instead of failing as pending. The settings belong to the device, not to the signed-in account.
 * ponytail: device-only, replace with the server API once backend#52 ships.
 */
class LocalNotificationSettingsRepository(private val store: DataStore<Preferences>, scope: CoroutineScope) : NotificationSettingsRepository {
    override val settings: StateFlow<NotificationSettings> = store.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it } // unreadable file: defaults, never a crash
        .map { it.toSettings() }
        .stateIn(scope, SharingStarted.Eagerly, NotificationSettings())

    override suspend fun update(settings: NotificationSettings) {
        store.edit { prefs ->
            prefs[PUSH] = settings.push; prefs[CHAT] = settings.chat; prefs[ACTIVITY] = settings.activity
            prefs[FAVORITE_SPACE] = settings.favoriteSpace; prefs[MARKETING] = settings.marketing
            prefs[DND] = settings.dndEnabled; prefs[DND_START] = settings.dndStartHour; prefs[DND_END] = settings.dndEndHour
        }
    }

    private fun Preferences.toSettings() = NotificationSettings().let { d ->
        NotificationSettings(
            push = this[PUSH] ?: d.push, chat = this[CHAT] ?: d.chat, activity = this[ACTIVITY] ?: d.activity,
            favoriteSpace = this[FAVORITE_SPACE] ?: d.favoriteSpace, marketing = this[MARKETING] ?: d.marketing,
            dndEnabled = this[DND] ?: d.dndEnabled, dndStartHour = this[DND_START] ?: d.dndStartHour, dndEndHour = this[DND_END] ?: d.dndEndHour,
        )
    }

    private companion object {
        val PUSH = booleanPreferencesKey("notification_push")
        val CHAT = booleanPreferencesKey("notification_chat")
        val ACTIVITY = booleanPreferencesKey("notification_activity")
        val FAVORITE_SPACE = booleanPreferencesKey("notification_favorite_space")
        val MARKETING = booleanPreferencesKey("notification_marketing")
        val DND = booleanPreferencesKey("notification_dnd")
        val DND_START = intPreferencesKey("notification_dnd_start_hour")
        val DND_END = intPreferencesKey("notification_dnd_end_hour")
    }
}

fun localNotificationSettings(context: Context): NotificationSettingsRepository =
    LocalNotificationSettingsRepository(context.settingsStore, CoroutineScope(SupervisorJob() + Dispatchers.IO))

package com.dasisiheung.android.core.data.common

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LocalNotificationSettingsRepositoryTest {
    @get:Rule val folder = TemporaryFolder()

    /** A fresh store and scope over the same file stands for an app restart. */
    private fun <T> withRepo(block: suspend (LocalNotificationSettingsRepository) -> T): T {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val store = PreferenceDataStoreFactory.create(scope = scope) { folder.root.resolve("settings.preferences_pb") }
            return runBlocking { block(LocalNotificationSettingsRepository(store, scope)) }
        } finally { runBlocking { scope.coroutineContext.job.cancelAndJoin() } } // DataStore allows one live instance per file
    }

    private val changed = NotificationSettings(push = false, chat = false, marketing = true, dndEnabled = false, dndStartHour = 23, dndEndHour = 7)

    @Test fun nothingSavedMeansTheDefaults() {
        assertEquals(NotificationSettings(), withRepo { it.settings.value })
    }

    @Test fun anUpdateIsSeenAtOnceAndSurvivesARestart() {
        withRepo { repo ->
            repo.update(changed)
            withTimeout(5_000) { repo.settings.first { it == changed } } // what ChatNotifier reads follows the switch
        }
        assertEquals(changed, withRepo { repo -> withTimeout(5_000) { repo.settings.first { it == changed } } })
    }
}

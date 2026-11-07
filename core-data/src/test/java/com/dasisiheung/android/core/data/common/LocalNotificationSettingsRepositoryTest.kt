package com.dasisiheung.android.core.data.common

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException

class LocalNotificationSettingsRepositoryTest {
    @get:Rule val folder = TemporaryFolder()

    /** A fresh store and scope over the same file stands for an app restart. */
    private fun <T> withRepo(store: ((CoroutineScope) -> DataStore<Preferences>)? = null, block: suspend (LocalNotificationSettingsRepository) -> T): T {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val s = store?.invoke(scope) ?: PreferenceDataStoreFactory.create(scope = scope) { folder.root.resolve("settings.preferences_pb") }
            return runBlocking { block(LocalNotificationSettingsRepository(s, scope)) }
        } finally { runBlocking { scope.coroutineContext.job.cancelAndJoin() } } // DataStore allows one live instance per file
    }

    /** Every field differs from the defaults, so a key that is not saved or not read back shows. */
    private val changed = NotificationSettings(
        push = false, chat = false, activity = false, favoriteSpace = true, marketing = true, dndEnabled = false, dndStartHour = 23, dndEndHour = 7,
    )

    @Test fun nothingSavedMeansTheDefaults() {
        assertEquals(NotificationSettings(), withRepo { repo -> repo.update(repo.settings.value); repo.settings.value })
    }

    @Test fun aChangeShowsAtOnceAndSurvivesARestartExceptMarketingConsent() {
        withRepo { repo -> repo.update(changed); assertEquals(changed, repo.settings.value) }
        val restored = withRepo { repo -> withTimeout(5_000) { repo.settings.first { it.favoriteSpace } } }
        assertEquals(changed.copy(marketing = false), restored) // consent is never inherited by the next run or account
    }

    @Test fun twoQuickSwitchesBothStay() {
        withRepo { repo ->
            repo.update(repo.settings.value) // the stored file has been read
            coroutineScope { // as two taps: each builds on what the screen sees right then
                launch { repo.update(repo.settings.value.copy(push = false)) }
                launch { repo.update(repo.settings.value.copy(chat = false)) }
            }
        }
        val restored = withRepo { repo -> withTimeout(5_000) { repo.settings.first { !it.push } } }
        assertEquals(false, restored.chat)
    }

    @Test fun anUnreadableFileMeansEverythingOffAndAFailedWriteKeepsTheOldValue() {
        val broken: (CoroutineScope) -> DataStore<Preferences> = {
            object : DataStore<Preferences> {
                override val data: Flow<Preferences> = flow { throw IOException("unreadable") }
                override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences = throw IOException("read-only")
            }
        }
        withRepo(broken) { repo ->
            val off = withTimeout(5_000) { repo.settings.first { !it.push } }
            assertEquals(listOf(false, false, false, false, false), listOf(off.push, off.chat, off.activity, off.favoriteSpace, off.marketing))
            assertThrows(IOException::class.java) { runBlocking { repo.update(off.copy(push = true)) } }
            assertEquals(off, repo.settings.value)
        }
    }
}

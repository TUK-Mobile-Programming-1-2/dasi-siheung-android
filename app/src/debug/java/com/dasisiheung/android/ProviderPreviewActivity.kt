package com.dasisiheung.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dasisiheung.android.core.data.ThemeMode
import com.dasisiheung.android.core.data.ThemeModeRepository
import com.dasisiheung.android.core.data.common.FixtureAuthenticatedSession
import com.dasisiheung.android.core.ui.DasiTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.runBlocking

/**
 * DEBUG PREVIEW ONLY (debug source set; also the target of the phone ProviderTestLauncher alias). Starts a labelled
 * fixture provider session and hosts provider + common screens ([ProviderCombinedHost]). This is not a login and not a
 * production auth bypass: the release build binds PendingAuthenticatedSession and has no provider host at all.
 *
 * The fixture is a process-wide singleton shared by every preview instance, so this activity owns exactly the snapshot
 * it started ([PreviewOwnership]): the token survives rotation, is replaced when this activity starts a new fixture, and
 * on finish only that snapshot is cleared (atomic compare-and-clear). A newer identity is never signed out.
 */
@AndroidEntryPoint
class ProviderPreviewActivity : ComponentActivity() {
    @Inject lateinit var session: FixtureAuthenticatedSession
    @Inject lateinit var themeModeRepository: ThemeModeRepository
    @Inject lateinit var receipts: SignOutReceipts
    private lateinit var ownership: PreviewOwnership

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        ownership = PreviewOwnership(session)
        if (savedInstanceState == null) ownership.acquire()
        else ownership.restore(
            savedInstanceState.takeIf { it.containsKey(KEY_SCOPE) }?.getLong(KEY_SCOPE),
            savedInstanceState.takeIf { it.containsKey(KEY_EPOCH) }?.getLong(KEY_EPOCH),
        )
        setContent {
            val mode by themeModeRepository.themeMode.collectAsStateWithLifecycle(ThemeMode.SYSTEM)
            val snapshot = session.snapshot.collectAsStateWithLifecycle()
            DasiTheme(darkTheme = mode.isDark(isSystemInDarkTheme())) {
                ProviderCombinedHost(
                    session = snapshot,
                    currentSession = { session.snapshot.value }, // delivery-time check, not lifecycle-delayed
                    receipts = receipts,
                    onStartFixture = { ownership.acquire() },
                    onExit = { finish() },
                )
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        ownership.savedScope()?.let { outState.putLong(KEY_SCOPE, it); outState.putLong(KEY_EPOCH, ProcessEpoch.id) }
    }

    override fun onDestroy() {
        // ponytail: runBlocking is fine here, the fixture's compare-and-clear never suspends.
        if (isFinishing) runBlocking { ownership.release() }
        super.onDestroy()
    }

    private companion object { const val KEY_SCOPE = "ownedScope"; const val KEY_EPOCH = "ownedEpoch" }
}

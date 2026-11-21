package com.dasisiheung.android.core.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assume.assumeFalse
import org.junit.Test
import java.io.File
import java.io.IOException

class OnboardingRepositoryTest {
    /** F1/R3: through the production store construction, a corrupt file reads as "no role" and does not block saving. */
    @Test fun corruptFileReadsAsNoRoleThenSavedRoleArrives() = runBlocking {
        // DataStore's JVM FileStorage cannot rename a replacement over an existing file on Windows.
        assumeFalse("DataStore FileStorage replacement requires a non-Windows JVM", File.separatorChar == '\\')
        // Keep the file inside the worktree (.cache/tmp); the JVM ignores TMPDIR on macOS.
        val dir = File(System.getProperty("user.dir"), "../.cache/tmp").apply { mkdirs() }
        val file = File.createTempFile("onboarding", ".preferences_pb", dir).apply { writeBytes("garbage".toByteArray()) }
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        try {
            val repo = OnboardingRepository(onboardingStore(scope) { file }) // the production construction (audit R3)
            val seen = Channel<UserRole?>(Channel.UNLIMITED)
            val job = launch(Dispatchers.IO) { repo.role.collect { seen.send(it) } }
            assertNull(withTimeout(5_000) { seen.receive() })
            repo.setRole(UserRole.PROVIDER)
            assertEquals(UserRole.PROVIDER, withTimeout(5_000) { seen.receive() })
            job.cancel()
        } finally {
            scope.cancel()
            file.delete()
        }
    }

    /** Each read is scripted: a queued Preferences is emitted, a queued IOException is thrown. Writes queue the new value. */
    private class ScriptedStore : DataStore<Preferences> {
        val reads = Channel<Any>(Channel.UNLIMITED)
        private var current = emptyPreferences()
        override val data = flow { for (r in reads) { if (r is IOException) throw r; emit(r as Preferences) } }
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences) =
            transform(current).also { current = it; reads.send(it) }
    }

    /** F1/R1: a read error is "unknown", not "no role"; the stream keeps going and a later save is observed. */
    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun transientReadErrorDoesNotEndTheRoleStream() = runTest {
        val store = ScriptedStore(); val repo = OnboardingRepository(store)
        val seen = mutableListOf<UserRole?>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { repo.role.collect { seen += it } }
        store.reads.send(IOException("read failed"))
        assertEquals(emptyList<UserRole?>(), seen)
        advanceTimeBy(5_000)
        repo.setRole(UserRole.PROVIDER)
        advanceTimeBy(5_000)
        assertEquals(listOf<UserRole?>(UserRole.PROVIDER), seen)
    }

    /** R1: PROVIDER saved before the first retry delay expires is never preceded by a fake "no role". */
    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun providerSavedDuringRetryDelayIsNeverReportedAsNoRole() = runTest {
        val store = ScriptedStore(); val repo = OnboardingRepository(store)
        val seen = mutableListOf<UserRole?>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { repo.role.collect { seen += it } }
        store.reads.send(IOException("read failed"))
        advanceTimeBy(100)
        repo.setRole(UserRole.PROVIDER) // still inside the first retry delay
        assertEquals(emptyList<UserRole?>(), seen) // nothing authoritative yet: no successful read
        advanceTimeBy(5_000)
        assertEquals(listOf<UserRole?>(UserRole.PROVIDER), seen)
    }

    /** R1: an IO failure after PROVIDER was observed must not replace it with "no role". */
    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun readFailureAfterProviderKeepsProvider() = runTest {
        val store = ScriptedStore(); val repo = OnboardingRepository(store)
        val seen = mutableListOf<UserRole?>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { repo.role.collect { seen += it } }
        repo.setRole(UserRole.PROVIDER)
        assertEquals(listOf<UserRole?>(UserRole.PROVIDER), seen)
        store.reads.send(IOException("read failed"))
        advanceTimeBy(500)
        assertEquals(listOf<UserRole?>(UserRole.PROVIDER), seen)
    }
}

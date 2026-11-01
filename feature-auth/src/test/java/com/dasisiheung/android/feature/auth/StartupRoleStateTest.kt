package com.dasisiheung.android.feature.auth

import com.dasisiheung.android.core.data.UserRole
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Audit S1: startup must not stay blank when the stored role cannot be read. The host renders the
 * collected value with [StartupRole.Loading] as its initial value, so "nothing emitted" = loading frame.
 * A role flow that never emits stands for reads that keep failing (OnboardingRepository emits nothing on IOException).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class StartupRoleStateTest {
    private fun TestScope.collect(state: StartupRoleState, into: MutableList<StartupRole>): Job =
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { state.events.collect { into += it } }

    @Test fun loadingForThreeSecondsThenVisibleError() = runTest {
        val seen = mutableListOf<StartupRole>()
        collect(StartupRoleState(flow { awaitCancellation() }), seen)
        advanceTimeBy(2_999); runCurrent()
        assertEquals(emptyList<StartupRole>(), seen) // still the loading frame
        advanceTimeBy(2); runCurrent()
        assertEquals(listOf<StartupRole>(StartupRole.Unavailable), seen)
    }

    @Test fun laterSuccessfulReadResumesAfterTheError() = runTest {
        val reads = MutableSharedFlow<UserRole?>()
        val seen = mutableListOf<StartupRole>()
        collect(StartupRoleState(reads), seen)
        advanceTimeBy(3_001); runCurrent()
        reads.emit(UserRole.PROVIDER)
        assertEquals(listOf(StartupRole.Unavailable, StartupRole.Known(UserRole.PROVIDER)), seen)
    }

    @Test fun successfulEmptyReadIsKnownNullNeverUnavailableOrCreator() = runTest {
        val seen = mutableListOf<StartupRole>()
        collect(StartupRoleState(flowOf(null)), seen)
        advanceTimeBy(10_000); runCurrent()
        assertEquals(listOf<StartupRole>(StartupRole.Known(null)), seen)
    }

    /** Lifecycle restart (collectAsStateWithLifecycle re-collects the same holder): a known role is kept, no timeout. */
    @Test fun onceKnownARestartedCollectionNeverTimesOut() = runTest {
        val reads = MutableSharedFlow<UserRole?>()
        val state = StartupRoleState(reads)
        val first = mutableListOf<StartupRole>()
        val job = collect(state, first)
        reads.emit(UserRole.PROVIDER)
        job.cancel()
        val restarted = mutableListOf<StartupRole>()
        collect(state, restarted) // reads now fail: nothing is emitted
        advanceTimeBy(10_000); runCurrent()
        assertEquals(listOf<StartupRole>(StartupRole.Known(UserRole.PROVIDER)), first)
        assertEquals(emptyList<StartupRole>(), restarted) // the host keeps showing Known(PROVIDER)
    }

    /** "다시 시도" creates a fresh holder: the read is subscribed again and the 3 s window restarts. */
    @Test fun retryResubscribesTheRead() = runTest {
        var subscriptions = 0
        val reads = flow<UserRole?> { subscriptions++; if (subscriptions >= 2) emit(UserRole.PROVIDER); awaitCancellation() }
        val firstTry = mutableListOf<StartupRole>()
        collect(StartupRoleState(reads), firstTry)
        advanceTimeBy(3_001); runCurrent()
        assertEquals(listOf<StartupRole>(StartupRole.Unavailable), firstTry)
        val retry = mutableListOf<StartupRole>()
        collect(StartupRoleState(reads), retry)
        runCurrent()
        assertEquals(2, subscriptions)
        assertEquals(listOf<StartupRole>(StartupRole.Known(UserRole.PROVIDER)), retry)
    }

    /**
     * T1: the upstream read succeeds, but the collection is cancelled before the host receives Known (the element is
     * lost at the channel boundary). The cancel is issued from inside the upstream, right after its emit returns,
     * while the collector's resume is still queued on the StandardTestDispatcher.
     */
    @Test fun roleReadButNotDeliveredIsReplayedOnRecollection() = runTest {
        var subscriptions = 0
        lateinit var first: Job
        val reads = flow<UserRole?> { if (++subscriptions == 1) { emit(UserRole.PROVIDER); first.cancel() }; awaitCancellation() }
        val state = StartupRoleState(reads)
        val firstSeen = mutableListOf<StartupRole>()
        first = backgroundScope.launch(StandardTestDispatcher(testScheduler)) { state.events.collect { firstSeen += it } }
        runCurrent()
        assertEquals(emptyList<StartupRole>(), firstSeen); assertTrue(first.isCancelled)
        val restarted = mutableListOf<StartupRole>()
        collect(state, restarted) // later reads are silent (ongoing IO failure)
        advanceTimeBy(10_000); runCurrent()
        assertEquals(2, subscriptions)
        assertEquals(listOf<StartupRole>(StartupRole.Known(UserRole.PROVIDER)), restarted)
    }

    @Test fun knownNullReadButNotDeliveredIsReplayedAsKnownNull() = runTest {
        var subscriptions = 0
        lateinit var first: Job
        val reads = flow<UserRole?> { if (++subscriptions == 1) { emit(null); first.cancel() }; awaitCancellation() }
        val state = StartupRoleState(reads)
        val firstSeen = mutableListOf<StartupRole>()
        first = backgroundScope.launch(StandardTestDispatcher(testScheduler)) { state.events.collect { firstSeen += it } }
        runCurrent()
        assertEquals(emptyList<StartupRole>(), firstSeen); assertTrue(first.isCancelled)
        val restarted = mutableListOf<StartupRole>()
        collect(state, restarted)
        advanceTimeBy(10_000); runCurrent()
        assertEquals(listOf<StartupRole>(StartupRole.Known(null)), restarted) // not Unavailable, not CREATOR
    }

    @Test fun cancelledBeforeAnyReadStillTimesOutOnRecollection() = runTest {
        val state = StartupRoleState(flow { awaitCancellation() })
        val first = collect(state, mutableListOf())
        advanceTimeBy(1_000); runCurrent()
        first.cancel() // e.g. lifecycle stop before anything was read
        val restarted = mutableListOf<StartupRole>()
        collect(state, restarted)
        advanceTimeBy(2_999); runCurrent()
        assertEquals(emptyList<StartupRole>(), restarted)
        advanceTimeBy(2); runCurrent()
        assertEquals(listOf<StartupRole>(StartupRole.Unavailable), restarted)
    }
}

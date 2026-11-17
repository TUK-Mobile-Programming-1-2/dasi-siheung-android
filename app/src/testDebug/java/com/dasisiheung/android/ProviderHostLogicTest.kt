package com.dasisiheung.android

import com.dasisiheung.android.core.data.common.AccountRole
import com.dasisiheung.android.core.data.common.FakeAccountRepository
import com.dasisiheung.android.core.data.common.FixtureAuthenticatedSession
import com.dasisiheung.android.core.data.common.SessionSnapshot
import com.dasisiheung.android.core.data.common.SignOutOutcome
import com.dasisiheung.android.core.ui.ProviderTabItem
import com.dasisiheung.android.feature.common.CommonRoutes
import com.dasisiheung.android.feature.provider.ProviderCommonExits
import com.dasisiheung.android.feature.provider.ProviderTab
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderHostLogicTest {
    private val provider = AccountRole.PROVIDER

    // ---- mappings -------------------------------------------------------------------------------------------

    @Test fun onlyAProviderIdentityMountsTheHost() {
        assertEquals(HostGate.Provider(4), gateFor(SessionSnapshot(provider, 4, memberId = 1L)))
        assertEquals(HostGate.SignedOut, gateFor(SessionSnapshot(null, 4)))
        assertEquals(HostGate.Mismatch(AccountRole.CREATOR), gateFor(SessionSnapshot(AccountRole.CREATOR, 4)))
    }

    @Test fun theBarSelectionFollowsTheCommonTabRootAndNothingElse() {
        assertEquals(ProviderTabItem.My, hostBarTab(CommonRoutes.MY))
        assertEquals(ProviderTabItem.Chat, hostBarTab(CommonRoutes.CHAT_LIST))
        listOf(CommonRoutes.SETTINGS, CommonRoutes.ACCOUNT, CommonRoutes.PROFILE, CommonRoutes.NOTICE, CommonRoutes.DOC, HostRoutes.PROVIDER, null)
            .forEach { assertNull("bar must be hidden on $it", hostBarTab(it)) }
    }

    @Test fun hostActiveTabMapsProviderRootsAndCommonTabsCorrectly() {
        assertEquals(ProviderTabItem.MySpace, hostActiveTab(HostRoutes.PROVIDER, ProviderTab.MySpace, showsProviderBar = true))
        assertEquals(ProviderTabItem.Requests, hostActiveTab(HostRoutes.PROVIDER, ProviderTab.Requests, showsProviderBar = true))
        assertEquals(ProviderTabItem.MySpace, hostActiveTab(HostRoutes.PROVIDER, null, showsProviderBar = true))
        assertNull(hostActiveTab(HostRoutes.PROVIDER, ProviderTab.MySpace, showsProviderBar = false))
        assertEquals(ProviderTabItem.Chat, hostActiveTab(CommonRoutes.CHAT_LIST, ProviderTab.MySpace, showsProviderBar = false))
        assertEquals(ProviderTabItem.My, hostActiveTab(CommonRoutes.MY, ProviderTab.Requests, showsProviderBar = false))
        assertNull(hostActiveTab(CommonRoutes.SETTINGS, ProviderTab.MySpace, showsProviderBar = true))
    }

    @Test fun tabNamesMapBothWaysAndCommonTabsAreOnlyChatAndMy() {
        ProviderTab.entries.forEach { assertEquals(it, it.toItem().toProviderTab()) }
        assertEquals(CommonRoutes.CHAT_LIST, commonRouteFor(ProviderTab.Chat))
        assertEquals(CommonRoutes.MY, commonRouteFor(ProviderTab.My))
        assertNull(commonRouteFor(ProviderTab.MySpace)); assertNull(commonRouteFor(ProviderTab.Requests))
    }

    @Test fun hostBarTapsGoToCommonTabsOrBackToAProviderRoot() {
        assertEquals(TabAction.ShowCommon(CommonRoutes.MY), tabAction(ProviderTabItem.My))
        assertEquals(TabAction.ShowCommon(CommonRoutes.CHAT_LIST), tabAction(ProviderTabItem.Chat))
        assertEquals(TabAction.ShowProviderRoot(ProviderTab.MySpace), tabAction(ProviderTabItem.MySpace))
        assertEquals(TabAction.ShowProviderRoot(ProviderTab.Requests), tabAction(ProviderTabItem.Requests))
    }

    @Test fun anAlreadyShownScopeDoesNothingAndAnotherScopeNeverReusesTheOldEntry() {
        val g = HostGate.Provider(2)
        assertNull(destinationFor(g, CommonRoutes.MY, providerScope = 2))
        assertEquals(HostRoutes.provider(2), destinationFor(g, HostRoutes.ENTRY, providerScope = null))
        assertEquals(HostRoutes.provider(2), destinationFor(g, HostRoutes.PROVIDER, providerScope = 1))
        assertEquals(HostRoutes.SIGNED_OUT, destinationFor(HostGate.SignedOut, HostRoutes.PROVIDER, providerScope = 2))
        assertNull(destinationFor(HostGate.SignedOut, HostRoutes.SIGNED_OUT, providerScope = null))
        assertEquals(HostRoutes.MISMATCH, destinationFor(HostGate.Mismatch(AccountRole.CREATOR), CommonRoutes.MY, providerScope = 2))
    }

    @Test fun rotationWaitsForTheRestoredProviderEntryInsteadOfReplacingItsViewModelOwner() = runBlocking {
        val s = FixtureAuthenticatedSession(null)
        val activity = PreviewOwnership(s).also { it.acquire() }
        val rotated = PreviewOwnership(s).also { it.restore(activity.savedScope(), ProcessEpoch.id) }
        assertEquals(activity.owned, rotated.owned)
        val gate = gateFor(s.snapshot.value)
        // Actual host startup: currentBackStackEntryAsState starts at null before NavHost installs the saved graph.
        // Navigating here with popUpTo(0) would destroy the restored provider entry and its VM/draft, even at the same scope.
        assertNull(destinationFor(gate, topRoute = null, providerScope = null))
        val live = Live().apply { entryId = "restored-provider-entry" }
        val guard = port(s, live).guardFor(rotated.owned!!, live.entryId)
        listOf(HostRoutes.PROVIDER, CommonRoutes.MY, CommonRoutes.CHAT_LIST, CommonRoutes.SETTINGS).forEach { restoredTop ->
            assertNull("keep the provider VM owner beneath $restoredTop", destinationFor(gate, restoredTop, rotated.savedScope()))
        }
        assertTrue("entry-bound actions remain live when no replacement was requested", guard.isLive())
        assertEquals(SignOutOutcome.Done, rotated.release())
    }

    @Test fun waitingForNavigationRestoreStillClearsAnEntryFromAReplacedAccount() {
        val s = FixtureAuthenticatedSession(null)
        val activity = PreviewOwnership(s).also { it.acquire() }
        val oldScope = activity.savedScope()!!
        val live = Live().apply { entryId = "old-provider-entry" }
        val oldGuard = port(s, live).guardFor(activity.owned!!, live.entryId)
        PreviewOwnership(s).acquire() // another activity replaces A while its saved navigation is waiting to restore
        val gate = gateFor(s.snapshot.value)
        assertNull(destinationFor(gate, null, null))
        assertFalse("old actions stay inert even before the restored stack is cleared", oldGuard.isLive())
        assertFalse(renderable(gate, CommonRoutes.SETTINGS, oldScope))
        assertEquals(HostRoutes.provider(s.snapshot.value.scope), destinationFor(gate, CommonRoutes.SETTINGS, oldScope))
    }

    @Test fun processDeathWaitsForNavigationThenRejectsTheRestoredProviderStack() = runBlocking {
        val processSession = FixtureAuthenticatedSession(null) // no persisted fixture credentials
        val activity = PreviewOwnership(processSession).also { it.restore(1, ProcessEpoch.id - 1) }
        assertNull(activity.owned)
        val gate = gateFor(processSession.snapshot.value)
        assertNull(destinationFor(gate, null, null))
        assertFalse(renderable(gate, CommonRoutes.MY, providerScope = 1))
        assertEquals(HostRoutes.SIGNED_OUT, destinationFor(gate, CommonRoutes.MY, providerScope = 1))
        assertNull(activity.release())
    }

    @Test fun aColdGraphStillLeavesTheBlankEntryForEverySessionGate() {
        listOf(
            HostGate.Provider(4) to HostRoutes.provider(4),
            HostGate.SignedOut to HostRoutes.SIGNED_OUT,
            HostGate.Mismatch(AccountRole.CREATOR) to HostRoutes.MISMATCH,
        ).forEach { (gate, destination) ->
            assertNull(destinationFor(gate, null, null))
            assertEquals(destination, destinationFor(gate, HostRoutes.ENTRY, null))
        }
    }

    @Test fun nothingActionableIsRenderedWhileTheGateAndTheStackDisagree() {
        val p2 = HostGate.Provider(2)
        assertTrue(renderable(p2, null, null)); assertTrue(renderable(p2, HostRoutes.ENTRY, null))
        assertTrue(renderable(p2, CommonRoutes.MY, providerScope = 2))
        assertFalse("A's stack under B's gate", renderable(p2, CommonRoutes.MY, providerScope = 1))
        assertFalse("signed-out screen under a provider gate", renderable(p2, HostRoutes.SIGNED_OUT, null))
        assertFalse("provider stack after sign-out", renderable(HostGate.SignedOut, CommonRoutes.SETTINGS, 2))
        assertTrue(renderable(HostGate.SignedOut, HostRoutes.SIGNED_OUT, null))
        assertFalse("provider stack under a creator role", renderable(HostGate.Mismatch(AccountRole.CREATOR), HostRoutes.PROVIDER, 2))
        assertTrue(renderable(HostGate.Mismatch(AccountRole.CREATOR), HostRoutes.MISMATCH, null))
    }

    // ---- H1: ownership of the shared fixture -------------------------------------------------------------------

    @Test fun anOwnedFinishClearsTheOwnedIdentityOnly() = runBlocking {
        val s = FixtureAuthenticatedSession(null)
        val a = PreviewOwnership(s).also { it.acquire() }
        assertEquals(SessionSnapshot(provider, 1, memberId = 1L), s.snapshot.value)
        assertEquals(SignOutOutcome.Done, a.release())
        assertNull(s.snapshot.value.role)
        assertNull("released once", a.release())
    }

    @Test fun anOldActivityFinishingAfterANewerFixtureLeavesTheNewerIdentity() = runBlocking {
        val s = FixtureAuthenticatedSession(null)
        val a = PreviewOwnership(s).also { it.acquire() }          // A owns scope 1
        val b = PreviewOwnership(s).also { it.acquire() }          // B replaces it: PROVIDER scope 2
        assertEquals(SessionSnapshot(provider, 2, memberId = 1L), s.snapshot.value)
        assertEquals(SignOutOutcome.Stale, a.release())            // A finishes
        assertEquals("B must stay signed in", SessionSnapshot(provider, 2, memberId = 1L), s.snapshot.value)
        assertEquals(SignOutOutcome.Done, b.release())
    }

    @Test fun rotationKeepsOwnershipAndAReplacementAfterRotationStillWins() = runBlocking {
        val s = FixtureAuthenticatedSession(null)
        val a = PreviewOwnership(s).also { it.acquire() }
        val saved = a.savedScope()
        val rotated = PreviewOwnership(s).also { it.restore(saved, ProcessEpoch.id) }
        assertEquals(a.owned, rotated.owned)
        val b = PreviewOwnership(s).also { it.acquire() }
        assertEquals(SignOutOutcome.Stale, rotated.release())
        assertEquals(SessionSnapshot(provider, 2, memberId = 1L), s.snapshot.value)
        assertEquals(SignOutOutcome.Done, b.release())
        val again = PreviewOwnership(s).also { it.acquire() }
        val rot2 = PreviewOwnership(s).also { it.restore(again.savedScope(), ProcessEpoch.id) }
        assertEquals(SignOutOutcome.Done, rot2.release()) // plain rotation then finish clears its own
    }

    @Test fun aTokenFromAnotherProcessOrWithoutOwnershipClearsNothing() = runBlocking {
        val s = FixtureAuthenticatedSession(null)
        PreviewOwnership(s).acquire()
        val restored = PreviewOwnership(s).also { it.restore(1, ProcessEpoch.id + 1) }
        assertNull(restored.owned); assertNull(restored.release())
        assertNull(PreviewOwnership(s).also { it.restore(null, null) }.release())
        assertEquals(SessionSnapshot(provider, 1, memberId = 1L), s.snapshot.value)
    }

    @Test fun aFixtureStartedLaterByTheSameActivityReplacesItsOwnershipToken() = runBlocking {
        val s = FixtureAuthenticatedSession(null)
        val a = PreviewOwnership(s).also { it.acquire() }
        s.signOut(a.owned!!)                                        // signed out in settings
        a.acquire()                                                 // "새 제공자 미리보기 시작"
        assertEquals(SessionSnapshot(provider, 3, memberId = 1L), a.owned)
        assertEquals(SignOutOutcome.Done, a.release())
        assertNull(s.snapshot.value.role)
    }

    @Test fun aSignOutDoneElsewhereMakesTheLaterFinishAHarmlessNoOp() = runBlocking {
        val s = FixtureAuthenticatedSession(null)
        val a = PreviewOwnership(s).also { it.acquire() }
        s.signOut()                                                 // e.g. settings logout
        val before = s.snapshot.value
        assertEquals(SignOutOutcome.Stale, a.release())
        assertEquals(before, s.snapshot.value)
    }

    // ---- H2: callbacks belong to one origin ----------------------------------------------------------------------

    private class Exits(val log: MutableList<String>, val name: String) {
        val value = ProviderCommonExits(
            openApplications = { log += "$name:apps" }, openApplicationDetail = { log += "$name:detail:$it" },
            browseSpaces = { log += "$name:spaces" },
            openFavorites = { log += "$name:fav" }, openReviews = { log += "$name:rev" }, openConversation = { log += "$name:conv:$it" },
        )
    }

    /** One provider "entry" as the host builds it: guard over (session, live entry id), navigator and tabs. */
    private class Bound(
        val s: FixtureAuthenticatedSession, val live: Live, scope: Long, val entryId: String, val log: MutableList<String>, name: String,
        val receipts: SignOutReceipts = SignOutReceipts(),
    ) {
        val guard = SessionPort({ s.snapshot.value }, { live.entryId }).guardFor(SessionSnapshot(AccountRole.PROVIDER, scope, memberId = 1L), entryId)
        val exits = Exits(log, name)
        val navigator = providerNavigator(guard, exits.value, openChatTab = { log += "$name:chatTab" }, receipts = receipts, toLogin = { log += "$name:login:$it" }, appVersion = "v")
        val tabs = HostTabs(guard, showCommon = { log += "$name:show:$it" }, toProvider = { log += "$name:toProvider" }, showProviderRoot = { log += "$name:root:$it" })
        fun poke() {
            navigator.openApplications(); navigator.browseSpaces(); navigator.openApplicationDetail!!("r1"); navigator.openChatTab()
            tabs.onBarTap(ProviderTabItem.My); tabs.onBarTap(ProviderTabItem.Requests); tabs.onProviderTab(ProviderTab.Chat)
        }
    }
    private class Live { var entryId: String? = null }

    private fun startA(): Triple<FixtureAuthenticatedSession, Live, Pair<MutableList<String>, Bound>> {
        val s = FixtureAuthenticatedSession(null); val live = Live(); val log = mutableListOf<String>()
        s.setRole(AccountRole.PROVIDER); live.entryId = "eA"
        return Triple(s, live, log to Bound(s, live, scope = 1, entryId = "eA", log = log, name = "A"))
    }

    @Test fun aLiveOriginDeliversEveryCallback() {
        val (_, _, lb) = startA(); val (log, a) = lb
        a.poke()
        assertEquals(
            listOf("A:apps", "A:spaces", "A:detail:r1", "A:chatTab", "A:show:common/my", "A:toProvider", "A:root:Requests", "A:show:common/chats"),
            log,
        )
    }

    @Test fun retainedCallbacksAreInertAfterSignOut() = runBlocking {
        val (s, _, lb) = startA(); val (log, a) = lb
        s.signOut()
        a.poke(); assertEquals(emptyList<String>(), log)
    }

    @Test fun retainedCallbacksAreInertAfterARoleMismatch() {
        val (s, _, lb) = startA(); val (log, a) = lb
        s.setRole(AccountRole.CREATOR)
        a.poke(); assertEquals(emptyList<String>(), log)
    }

    @Test fun retainedCallbacksNeverReachTheNextAccountsExitsAndFreshOnesStillWork() {
        val (s, live, lb) = startA(); val (log, a) = lb
        s.setRole(AccountRole.PROVIDER); live.entryId = "eB"       // provider B: same role, new identity and entry
        val b = Bound(s, live, scope = 2, entryId = "eB", log = log, name = "B")
        a.poke()
        assertEquals("A's callbacks must be inert, not rebound to B", emptyList<String>(), log)
        b.navigator.openApplicationDetail!!("r9"); b.tabs.onBarTap(ProviderTabItem.Chat)
        assertEquals(listOf("B:detail:r9", "B:show:common/chats"), log)
    }

    @Test fun aSameIdentityWithAReplacedEntryIsNotTheOriginEither() {
        val (_, live, lb) = startA(); val (log, a) = lb
        live.entryId = "eA2"                                        // entry popped and recreated under the same snapshot
        a.poke(); assertEquals(emptyList<String>(), log)
        live.entryId = null
        a.poke(); assertEquals(emptyList<String>(), log)
    }

    // ---- H3: the gate buttons follow the RENDERED snapshot ------------------------------------------------------------

    private fun port(s: FixtureAuthenticatedSession, live: Live = Live()) = SessionPort({ s.snapshot.value }, { live.entryId })

    @Test fun anOldSignedOutScreenCannotRestartTheFixtureAfterANewAccountExists() = runBlocking {
        val s = FixtureAuthenticatedSession(null); val p = port(s)
        s.setRole(AccountRole.PROVIDER); s.signOut()                // signed-out #1 (scope 2)
        var starts = 0
        val g1 = p.guardFor(s.snapshot.value, null)
        g1.run { starts++ }; assertEquals(1, starts)
        s.setRole(AccountRole.PROVIDER)                             // provider B
        g1.run { starts++ }; assertEquals("stale signed-out button is inert after B", 1, starts)
        s.signOut()                                                 // signed-out #2 is a different origin too
        g1.run { starts++ }; assertEquals(1, starts)
        p.guardFor(s.snapshot.value, null).run { starts++ }; assertEquals(2, starts)
    }

    @Test fun theSameSignedOutEntryAfterAConflatedIdentityChangeGetsWorkingCurrentButtonsAndInertOldOnes() = runBlocking {
        val s = FixtureAuthenticatedSession(null); val p = port(s)
        s.setRole(AccountRole.PROVIDER); s.signOut()                // rendered: (null, 2)
        val rendered1 = s.snapshot.value
        val old = p.guardFor(rendered1, null)
        s.setRole(AccountRole.PROVIDER); s.signOut()                // stopped screen resumes at (null, 4), route unchanged
        val rendered2 = s.snapshot.value
        assertEquals(SessionSnapshot(null, 4), rendered2)
        assertNull("same route: no navigation, the entry is kept", destinationFor(gateFor(rendered2), HostRoutes.SIGNED_OUT, null))
        assertTrue(renderable(gateFor(rendered2), HostRoutes.SIGNED_OUT, null))
        var n = 0
        old.run { n++ }; assertEquals("old callbacks stay inert", 0, n)
        p.guardFor(rendered2, null).run { n++ }; assertEquals("current screen is usable", 1, n)
    }

    @Test fun aMismatchScreenAfterCreatorXBecomesCreatorYKeepsWorkingCurrentButtons() {
        val s = FixtureAuthenticatedSession(null); val p = port(s)
        s.setRole(AccountRole.CREATOR); val x = s.snapshot.value
        val old = p.guardFor(x, null)
        s.setRole(AccountRole.CREATOR); val y = s.snapshot.value
        assertTrue(x != y)
        assertNull(destinationFor(gateFor(y), HostRoutes.MISMATCH, null))
        var n = 0
        old.run { n++ }; assertEquals(0, n)
        p.guardFor(y, null).run { n++ }; assertEquals(1, n)
    }

    // ---- H4: account-switch completion happens AFTER the atomic sign-out ---------------------------------------------

    @Test fun aSuccessfulSwitchKeepsItsTargetEvenThoughTheSessionAlreadyLeftTheProviderSnapshot() = runBlocking {
        val receipts = SignOutReceipts(); val fixture = FixtureAuthenticatedSession(null)
        val session = ReceiptingSession(fixture, receipts)
        fixture.setRole(AccountRole.PROVIDER)
        val live = Live().apply { entryId = "eA" }; val log = mutableListOf<String>()
        val a = Bound(fixture, live, scope = 1, entryId = "eA", log = log, name = "A", receipts = receipts)
        // the real common path: logout captures the snapshot, signs out, returns Done, and only then calls toLogin
        val outcome = FakeAccountRepository(session).logout()
        assertEquals(SignOutOutcome.Done, outcome)
        assertEquals("the provider snapshot is already gone", SessionSnapshot(null, 2), fixture.snapshot.value)
        assertFalse("so the plain origin guard alone would reject it", a.guard.isLive())
        a.navigator.toLogin(AccountRole.CREATOR)
        assertEquals(listOf("A:login:CREATOR"), log)
    }

    @Test fun aStaleSignOutRecordsNoReceiptSoNothingIsDelivered() = runBlocking {
        val receipts = SignOutReceipts(); val fixture = FixtureAuthenticatedSession(null)
        val session = ReceiptingSession(fixture, receipts)
        fixture.setRole(AccountRole.PROVIDER)
        val live = Live().apply { entryId = "eA" }; val log = mutableListOf<String>()
        val a = Bound(fixture, live, scope = 1, entryId = "eA", log = log, name = "A", receipts = receipts)
        val pending = async { FakeAccountRepository(session).logout() } // A's logout is in flight (fixture latency)
        delay(5)
        fixture.setRole(AccountRole.PROVIDER)                        // provider B replaces A before it completes
        assertEquals(SignOutOutcome.Stale, pending.await())
        assertEquals("B untouched", SessionSnapshot(AccountRole.PROVIDER, 2, memberId = 1L), fixture.snapshot.value)
        a.navigator.toLogin(AccountRole.CREATOR)                     // even if something still calls it
        assertEquals(emptyList<String>(), log)
    }

    @Test fun aLaterAccountBlocksAnEarlierCompletion() = runBlocking {
        val receipts = SignOutReceipts(); val fixture = FixtureAuthenticatedSession(null)
        val session = ReceiptingSession(fixture, receipts)
        fixture.setRole(AccountRole.PROVIDER)
        val live = Live().apply { entryId = "eA" }; val log = mutableListOf<String>()
        val a = Bound(fixture, live, scope = 1, entryId = "eA", log = log, name = "A", receipts = receipts)
        assertEquals(SignOutOutcome.Done, session.signOut(SessionSnapshot(AccountRole.PROVIDER, 1, memberId = 1L)))
        fixture.setRole(AccountRole.PROVIDER); live.entryId = "eB"   // B signs in before A's completion is delivered
        a.navigator.toLogin(AccountRole.CREATOR)
        assertEquals("A's late completion must not touch B", emptyList<String>(), log)
        fixture.signOut()                                            // even B signing out (other path, no receipt for A) does not revive A
        a.navigator.toLogin(null)
        assertEquals(emptyList<String>(), log)
    }

    @Test fun aSignedOutSessionWithoutAReceiptDoesNotAuthorizeAnOldCompletion() = runBlocking {
        val receipts = SignOutReceipts(); val fixture = FixtureAuthenticatedSession(null)
        fixture.setRole(AccountRole.PROVIDER)
        val live = Live().apply { entryId = "eA" }; val log = mutableListOf<String>()
        val a = Bound(fixture, live, scope = 1, entryId = "eA", log = log, name = "A", receipts = receipts)
        fixture.signOut()                                            // signed out by someone else, directly on the fixture
        a.navigator.toLogin(AccountRole.CREATOR)
        assertEquals(emptyList<String>(), log)
    }

    @Test fun aCompletedWithdrawAlsoCarriesItsReceipt() = runBlocking {
        val receipts = SignOutReceipts(); val fixture = FixtureAuthenticatedSession(null)
        val session = ReceiptingSession(fixture, receipts)
        fixture.setRole(AccountRole.PROVIDER)
        val live = Live().apply { entryId = "eA" }; val log = mutableListOf<String>()
        val a = Bound(fixture, live, scope = 1, entryId = "eA", log = log, name = "A", receipts = receipts)
        FakeAccountRepository(session).withdraw("fixture")                    // fixture withdraw ends the session via signOut(expected)
        a.navigator.toLogin(null)
        assertEquals(listOf("A:login:null"), log)
    }

    @Test fun theNavigatorHidesCreatorTilesAndNeverMapsARequestToAConversation() {
        val (_, _, lb) = startA(); val n = lb.second.navigator
        assertNull(n.openFavorites); assertNull(n.openReviews); assertNull(n.openConversation); assertNull(n.openChatSearch)
        assertEquals("v", n.appVersion)
    }

    @Test fun theNeverGuardMakesAHostWithoutAnEntryInert() {
        val log = mutableListOf<String>()
        val n = providerNavigator(OriginGuard.never(), Exits(log, "X").value, { log += "chat" }, SignOutReceipts(), { log += "login" }, "v")
        n.openApplications(); n.browseSpaces(); n.openApplicationDetail!!("x"); n.openChatTab(); n.toLogin(null); n.toLogin(AccountRole.CREATOR)
        assertEquals(emptyList<String>(), log)
    }
}

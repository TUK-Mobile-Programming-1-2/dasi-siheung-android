package com.dasisiheung.android.feature.provider

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The seam a host with the shared common screens (마이, 채팅, settings…) drives; see ProviderHost.kt. */
@OptIn(ExperimentalCoroutinesApi::class)
class ProviderHostTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    /** A host maps to core-ui ProviderTabItem by name, so these names are a public contract. */
    @Test fun tabNamesMatchTheSharedProviderTabItem() {
        assertEquals(listOf("MySpace", "Requests", "Chat", "My"), ProviderTab.entries.map { it.name })
        assertEquals(listOf("내 공간", "받은 신청", "채팅", "마이"), ProviderTab.entries.map { it.label })
    }

    /** 마이 → (host) → 내 공간 again: the provider is where it was, with the draft the user left. */
    @Test fun returningFromAHostTabKeepsTheDraftAndRoot() = runTest(dispatcher) {
        val hostTabs = mutableListOf<ProviderTab>()
        val vm = ProviderViewModel(FakeProviderRepository(0)); advanceUntilIdle()
        vm.open(ProviderScreen.Register()); vm.editDraft { it.copy(name = "정왕 팝업", area = "33.06") }
        vm.saveDraftAndExit(); vm.toastShown()
        vm.onBottomTab(ProviderTab.My) { hostTabs += it }
        assertEquals(listOf(ProviderTab.My), hostTabs)
        assertEquals(listOf(ProviderScreen.Home), vm.state.value.stack) // the host shows 마이; provider state is untouched

        assertTrue(vm.showRoot(ProviderTab.MySpace))
        assertEquals(listOf(ProviderScreen.Home), vm.state.value.stack)
        vm.open(ProviderScreen.Register())
        assertEquals("정왕 팝업", vm.state.value.draft.name); assertEquals("33.06", vm.state.value.draft.area)

        vm.saveDraftAndExit()
        assertTrue(vm.showRoot(ProviderTab.Requests))
        assertEquals(listOf(ProviderScreen.Requests()), vm.state.value.stack)
        assertTrue(vm.state.value.showsTabBar)
        assertEquals("정왕 팝업", vm.state.value.draft.name)
    }

    /** A host command never drops an open registration, review dialog or submit, and host-owned tabs are refused. */
    @Test fun showRootKeepsOpenFlowsAndRefusesHostTabs() = runTest(dispatcher) {
        val vm = ProviderViewModel(FakeProviderRepository(0)); advanceUntilIdle()
        assertFalse(vm.showRoot(ProviderTab.Chat)); assertFalse(vm.showRoot(ProviderTab.My))
        assertEquals(listOf(ProviderScreen.Home), vm.state.value.stack)

        vm.open(ProviderScreen.Register(0)); vm.editDraft { it.copy(name = "작성 중") }
        assertTrue("same root keeps its stack", vm.showRoot(ProviderTab.MySpace))
        assertEquals(ProviderScreen.Register(0), vm.state.value.screen)
        assertFalse(vm.showRoot(ProviderTab.Requests))
        assertFalse(vm.openRequest("r1"))
        assertEquals(listOf(ProviderScreen.Home, ProviderScreen.Register(0)), vm.state.value.stack)
        assertEquals("작성 중", vm.state.value.draft.name)

        vm.saveDraftAndExit(); vm.showRoot(ProviderTab.Requests); vm.open(ProviderScreen.Review("r1")); vm.askApprove()
        assertFalse(vm.showRoot(ProviderTab.MySpace))
        assertEquals(ProviderScreen.Review("r1", ReviewConfirm.Approve), vm.state.value.screen)
    }

    @Test fun showRootIsRefusedWhileSubmitting() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val inner = FakeProviderRepository(0)
        val vm = ProviderViewModel(object : ProviderRepository by inner {
            override suspend fun approve(id: String): SpaceRequest { gate.await(); return inner.approve(id) }
        }); advanceUntilIdle()
        vm.showRoot(ProviderTab.Requests); vm.open(ProviderScreen.Review("r1")); vm.askApprove(); vm.confirmApprove(); runCurrent()
        assertTrue(vm.state.value.submitting)
        assertFalse(vm.showRoot(ProviderTab.MySpace)); assertFalse(vm.openRequest("r2"))
        gate.complete(Unit); advanceUntilIdle()
        assertEquals(listOf(ProviderScreen.Requests()), vm.state.value.stack)
    }

    @Test fun openRequestOpensThePendingReviewFromAnyRoot() = runTest(dispatcher) {
        val vm = ProviderViewModel(FakeProviderRepository(0)); advanceUntilIdle()
        assertTrue(vm.openRequest("r2"))
        assertEquals(listOf(ProviderScreen.Requests(), ProviderScreen.Review("r2")), vm.state.value.stack)
        assertFalse(vm.state.value.showsTabBar)
        assertFalse("another review is already open", vm.openRequest("r3"))
        assertEquals(ProviderScreen.Review("r2"), vm.state.value.screen)
    }

    @Test fun openRequestForAGoneOrDecidedRequestSaysSo() = runTest(dispatcher) {
        val repo = FakeProviderRepository(0)
        val vm = ProviderViewModel(repo); advanceUntilIdle()
        assertFalse(vm.openRequest("missing"))
        assertEquals("신청을 찾을 수 없어요", vm.state.value.toast)
        assertEquals(listOf(ProviderScreen.Requests()), vm.state.value.stack)
        vm.toastShown()
        vm.openRequest("r1"); vm.askApprove(); vm.confirmApprove(); advanceUntilIdle(); vm.toastShown()
        assertFalse(vm.openRequest("r1"))
        assertEquals("신청을 찾을 수 없어요", vm.state.value.toast)
        assertEquals(listOf(ProviderScreen.Requests()), vm.state.value.stack)
    }

    /** CommonNavigator exits in provider terms: back to the provider first, then the provider root; creator-only exits stay null. */
    @Test fun commonExitsMapToProviderScreensAndLeaveCreatorExitsUnavailable() = runTest(dispatcher) {
        val vm = ProviderViewModel(FakeProviderRepository(0)); advanceUntilIdle()
        var toProvider = 0
        val exits = vm.commonExits { toProvider++ }
        assertNull(exits.openFavorites); assertNull(exits.openReviews); assertNull(exits.openConversation)

        exits.openApplications()
        assertEquals(1, toProvider); assertEquals(listOf(ProviderScreen.Requests()), vm.state.value.stack)
        exits.browseSpaces()
        assertEquals(2, toProvider); assertEquals(listOf(ProviderScreen.Home), vm.state.value.stack)
        exits.openApplicationDetail("r1")
        assertEquals(3, toProvider)
        assertEquals(listOf(ProviderScreen.Requests(), ProviderScreen.Review("r1")), vm.state.value.stack)
    }

    /** The review's 채팅 hands the host the request id, not a conversation id; without a host it says so and stays. */
    @Test fun reviewChatEmitsTheRequestIdOnly() = runTest(dispatcher) {
        val vm = ProviderViewModel(FakeProviderRepository(0)); advanceUntilIdle()
        val sent = mutableListOf<String>()
        vm.openRequest("r1")
        vm.openChat("r1") { sent += it }
        assertEquals(listOf("r1"), sent)
        vm.openChat("r1", null)
        assertEquals("채팅 화면은 아직 연결되지 않았어요", vm.state.value.toast)
        assertEquals(ProviderScreen.Review("r1"), vm.state.value.screen)
    }

    /** Holds each read until released; a read with no gate left passes. Failing a gate fails that read. */
    private class GatedRepo(val inner: FakeProviderRepository = FakeProviderRepository(0)) : ProviderRepository by inner {
        val spaceGates = ArrayDeque<CompletableDeferred<Unit>>()
        val requestGates = ArrayDeque<CompletableDeferred<Unit>>()
        override suspend fun spaces(): List<Space> { spaceGates.removeFirstOrNull()?.await(); return inner.spaces() }
        override suspend fun requests(): List<SpaceRequest> { requestGates.removeFirstOrNull()?.await(); return inner.requests() }
    }

    private fun gatedSpaces() = CompletableDeferred<Unit>().let { gate -> gate to GatedRepo().apply { spaceGates += gate } }

    /** The reviewer's scenario: a valid link through the host exit before the first load finishes. */
    @Test fun aLinkBeforeTheFirstLoadOpensItsReviewOnceLoaded() = runTest(dispatcher) {
        val (gate, repo) = gatedSpaces()
        val vm = ProviderViewModel(repo); runCurrent()
        var toProvider = 0
        vm.commonExits { toProvider++ }.openApplicationDetail("r1"); runCurrent()
        assertEquals(1, toProvider)
        assertEquals(listOf(ProviderScreen.Requests()), vm.state.value.stack)
        assertNull("still loading: nothing says it is missing", vm.state.value.toast)
        assertFalse(vm.openRequest("r1"))
        gate.complete(Unit); advanceUntilIdle()
        assertEquals(listOf(ProviderScreen.Requests(), ProviderScreen.Review("r1")), vm.state.value.stack)
        assertNull(vm.state.value.toast)
    }

    @Test fun aLinkBeforeTheFirstLoadStillReportsATrulyMissingOrDecidedRequest() = runTest(dispatcher) {
        val (gate, repo) = gatedSpaces()
        repo.inner.approve("r1")
        val vm = ProviderViewModel(repo); runCurrent()
        assertFalse(vm.openRequest("missing")); runCurrent()
        assertNull(vm.state.value.toast)
        gate.complete(Unit); advanceUntilIdle()
        assertEquals("신청을 찾을 수 없어요", vm.state.value.toast)
        assertEquals(listOf(ProviderScreen.Requests()), vm.state.value.stack)
        vm.toastShown()
        vm.load(); advanceUntilIdle()
        assertNull("the settled link is not reported again by a later load", vm.state.value.toast)

        val (decidedGate, decidedRepo) = gatedSpaces()
        decidedRepo.inner.approve("r1")
        val decided = ProviderViewModel(decidedRepo); runCurrent()
        decided.openRequest("r1")
        decidedGate.complete(Unit); advanceUntilIdle()
        assertEquals("신청을 찾을 수 없어요", decided.state.value.toast)
        assertEquals(listOf(ProviderScreen.Requests()), decided.state.value.stack)
    }

    /** A failed load is not a missing request: the error screen shows, and the retry still takes the user there. */
    @Test fun aFailedLoadKeepsTheLinkForTheRetryInsteadOfCallingItMissing() = runTest(dispatcher) {
        listOf<(GatedRepo, CompletableDeferred<Unit>) -> Unit>({ r, g -> r.spaceGates += g }, { r, g -> r.requestGates += g }).forEach { hold ->
            val gate = CompletableDeferred<Unit>()
            val repo = GatedRepo().also { hold(it, gate) }
            val vm = ProviderViewModel(repo); runCurrent()
            vm.openRequest("r1")
            gate.completeExceptionally(IllegalStateException("offline")); advanceUntilIdle()
            assertEquals("내 공간을 불러오지 못했어요", vm.state.value.error)
            assertNull(vm.state.value.toast)
            assertEquals(listOf(ProviderScreen.Requests()), vm.state.value.stack)
            assertFalse("the list cannot answer during the error either", vm.openRequest("r2")); advanceUntilIdle()
            assertNull(vm.state.value.toast)
            vm.load(); advanceUntilIdle()
            assertEquals(listOf(ProviderScreen.Requests(), ProviderScreen.Review("r2")), vm.state.value.stack)
            assertNull(vm.state.value.toast)
        }
    }

    /** Anything the user does after the link wins over it; the delayed load must not pull them into a review. */
    @Test fun laterNavigationDropsAWaitingLink() = runTest(dispatcher) {
        val actions = mapOf<String, (ProviderViewModel) -> Unit>(
            "bar 내 공간" to { it.onBottomTab(ProviderTab.MySpace, null) },
            "bar 마이" to { it.onBottomTab(ProviderTab.My) {} },
            "back" to { it.back() },
            "filter" to { it.selectRequestTab(RequestStatus.Approved) },
            "host 받은 신청" to { it.commonExits {}.openApplications() },
            "host 내 공간" to { it.commonExits {}.browseSpaces() },
            "registration" to { it.open(ProviderScreen.Register()) },
        )
        actions.forEach { (name, act) ->
            val (gate, repo) = gatedSpaces()
            val vm = ProviderViewModel(repo); runCurrent()
            vm.openRequest("r1"); act(vm)
            val after = vm.state.value.stack
            gate.complete(Unit); advanceUntilIdle()
            assertEquals(name, after, vm.state.value.stack)
            assertNull(name, vm.state.value.toast)
        }
    }

    /** With no host screen the My tap goes nowhere, so the user is still waiting for the link. */
    @Test fun anUnavailableHostTabDoesNotDropTheLink() = runTest(dispatcher) {
        val (gate, repo) = gatedSpaces()
        val vm = ProviderViewModel(repo); runCurrent()
        vm.openRequest("r1"); vm.onBottomTab(ProviderTab.My, null); vm.toastShown()
        gate.complete(Unit); advanceUntilIdle()
        assertEquals(ProviderScreen.Review("r1"), vm.state.value.screen)
    }

    @Test fun theNewestWaitingLinkWinsAndARefusedLinkCannotReplaceAnOpenFlow() = runTest(dispatcher) {
        val (gate, repo) = gatedSpaces()
        val vm = ProviderViewModel(repo); runCurrent()
        vm.openRequest("r1"); vm.openRequest("r2")
        gate.complete(Unit); advanceUntilIdle()
        assertEquals(listOf(ProviderScreen.Requests(), ProviderScreen.Review("r2")), vm.state.value.stack)
        assertFalse(vm.openRequest("r3")); advanceUntilIdle()
        assertEquals(ProviderScreen.Review("r2"), vm.state.value.screen)
        vm.load(); advanceUntilIdle()
        assertEquals("a refused link never waits", ProviderScreen.Review("r2"), vm.state.value.screen)
    }

    /** A reload replaces the held load; the cancelled one never settles the link, the replacement does, exactly once. */
    @Test fun aReloadCancellingTheFirstLoadStillSettlesTheLinkOnce() = runTest(dispatcher) {
        val first = CompletableDeferred<Unit>()
        val second = CompletableDeferred<Unit>()
        val repo = GatedRepo().apply { spaceGates += first; spaceGates += second }
        val vm = ProviderViewModel(repo); runCurrent()
        vm.openRequest("r1")
        vm.load(); runCurrent()
        first.complete(Unit); runCurrent()
        assertEquals("the cancelled load settles nothing", listOf(ProviderScreen.Requests()), vm.state.value.stack)
        second.complete(Unit); advanceUntilIdle()
        assertEquals(listOf(ProviderScreen.Requests(), ProviderScreen.Review("r1")), vm.state.value.stack)
        assertNull(vm.state.value.toast)
    }

    /** During a reload the old list may simply not have the request yet, so it is not asked. */
    @Test fun aLinkDuringAReloadIsJudgedByTheNewList() = runTest(dispatcher) {
        val repo = GatedRepo()
        val vm = ProviderViewModel(repo); advanceUntilIdle()
        val gate = CompletableDeferred<Unit>()
        repo.spaceGates += gate
        vm.load(); runCurrent()
        repo.inner.requests = repo.inner.requests + repo.inner.requests.first().copy(id = "new")
        assertFalse(vm.openRequest("new")); runCurrent()
        assertNull(vm.state.value.toast)
        gate.complete(Unit); advanceUntilIdle()
        assertEquals(ProviderScreen.Review("new"), vm.state.value.screen)
        assertNull(vm.state.value.toast)
    }

    /** The held load's read fails after a newer read already succeeded: no error appears, so the link settles on that list. */
    @Test fun anOutdatedLoadFailureStillSettlesTheLinkOnTheNewerList() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val repo = GatedRepo().apply { requestGates += gate }
        val vm = ProviderViewModel(repo); runCurrent()
        vm.openRequest("r1")
        vm.retryRequests(); runCurrent()
        assertEquals("the refresh alone does not settle a running load", listOf(ProviderScreen.Requests()), vm.state.value.stack)
        gate.completeExceptionally(IllegalStateException("offline")); advanceUntilIdle()
        assertNull(vm.state.value.error)
        assertEquals(listOf(ProviderScreen.Requests(), ProviderScreen.Review("r1")), vm.state.value.stack)
    }
}

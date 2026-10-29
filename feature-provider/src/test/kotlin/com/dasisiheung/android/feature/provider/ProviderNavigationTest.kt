package com.dasisiheung.android.feature.provider

import androidx.lifecycle.SavedStateHandle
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

@OptIn(ExperimentalCoroutinesApi::class)
class ProviderNavigationTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun tabsSwitchRootsWithoutStackingAndRepeatedTapsAreNoOps() = runTest(dispatcher) {
        val vm = ProviderViewModel(FakeProviderRepository(0)); advanceUntilIdle()
        assertEquals(ProviderTab.MySpace, vm.state.value.rootTab)
        assertTrue(vm.state.value.showsTabBar)
        vm.onBottomTab(ProviderTab.Requests, null); vm.onBottomTab(ProviderTab.Requests, null)
        assertEquals(listOf(ProviderScreen.Requests()), vm.state.value.stack)
        assertEquals(ProviderTab.Requests, vm.state.value.rootTab)
        vm.onBottomTab(ProviderTab.MySpace, null); vm.onBottomTab(ProviderTab.MySpace, null)
        assertEquals(listOf(ProviderScreen.Home), vm.state.value.stack)
    }

    @Test fun backFromRequestsRootReturnsToMySpaceThenExits() = runTest(dispatcher) {
        val vm = ProviderViewModel(FakeProviderRepository(0)); advanceUntilIdle()
        vm.selectTab(ProviderTab.Requests)
        vm.open(ProviderScreen.Review("r1"))
        assertFalse(vm.state.value.showsTabBar)
        assertTrue(vm.back())
        assertEquals(listOf(ProviderScreen.Requests()), vm.state.value.stack)
        assertTrue(vm.state.value.showsTabBar)
        assertTrue(vm.back())
        assertEquals(listOf(ProviderScreen.Home), vm.state.value.stack)
        assertFalse(vm.back())
    }

    @Test fun requestsFilterIsKeptAcrossTabSwitches() = runTest(dispatcher) {
        val approveGate = CompletableDeferred<Unit>()
        val inner = FakeProviderRepository(0)
        val repo = object : ProviderRepository by inner {
            override suspend fun approve(id: String): List<SpaceRequest> { approveGate.await(); return inner.approve(id) }
        }
        val vm = ProviderViewModel(repo); advanceUntilIdle()
        // Off-Requests and submitting calls must not overwrite the top screen or the remembered filter.
        vm.selectRequestTab(RequestStatus.Confirmed)
        assertEquals(listOf(ProviderScreen.Home), vm.state.value.stack)
        vm.selectTab(ProviderTab.Requests)
        assertEquals(ProviderScreen.Requests(RequestStatus.Pending), vm.state.value.screen)

        vm.selectRequestTab(RequestStatus.Confirmed)
        vm.selectTab(ProviderTab.MySpace); vm.selectTab(ProviderTab.Requests)
        assertEquals(ProviderScreen.Requests(RequestStatus.Confirmed), vm.state.value.screen)

        vm.selectRequestTab(RequestStatus.Pending); vm.open(ProviderScreen.Review("r1"))
        vm.selectRequestTab(RequestStatus.AutoCancelled)
        assertEquals(listOf(ProviderScreen.Requests(RequestStatus.Pending), ProviderScreen.Review("r1")), vm.state.value.stack)
        vm.askApprove(); vm.confirmApprove(); runCurrent()
        vm.selectRequestTab(RequestStatus.AutoCancelled)
        approveGate.complete(Unit); advanceUntilIdle()
        assertEquals(listOf(ProviderScreen.Requests(RequestStatus.Pending)), vm.state.value.stack)
    }

    @Test fun tabSelectionOffRootKeepsRegistrationDraftAndReviewDialog() = runTest(dispatcher) {
        val vm = ProviderViewModel(FakeProviderRepository(0)); advanceUntilIdle()
        vm.open(ProviderScreen.Register()); vm.editDraft { it.copy(name = "정왕 팝업", buildingUseCode = "use-a") }
        assertFalse(vm.state.value.showsTabBar)
        vm.selectTab(ProviderTab.Requests)
        assertEquals(ProviderScreen.Register(0), vm.state.value.screen)
        assertEquals("use-a", vm.state.value.draft.buildingUseCode)
        vm.saveDraftAndExit(); vm.toastShown()

        vm.selectTab(ProviderTab.Requests); vm.open(ProviderScreen.Review("r1")); vm.askApprove()
        vm.selectTab(ProviderTab.MySpace)
        assertEquals(ProviderScreen.Review("r1", ReviewConfirm.Approve), vm.state.value.screen)
        assertEquals("정왕 팝업", vm.state.value.draft.name)
    }

    @Test fun hostOwnedTabsWithoutHostReportUnavailableAndStay() = runTest(dispatcher) {
        val vm = ProviderViewModel(FakeProviderRepository(0)); advanceUntilIdle()
        vm.selectTab(ProviderTab.Requests); vm.open(ProviderScreen.Review("r1"))
        // Off-root Chat/My taps are ignored rather than surfacing an unavailable toast.
        vm.onBottomTab(ProviderTab.Chat, null); vm.selectTab(ProviderTab.Chat)
        assertNull(vm.state.value.toast)
        assertEquals(ProviderScreen.Review("r1"), vm.state.value.screen)
        vm.back()
        vm.selectTab(ProviderTab.Chat) // root-only API: host-owned tabs never toast here, only via onBottomTab
        assertNull(vm.state.value.toast)
        vm.onBottomTab(ProviderTab.Chat, null)
        assertEquals("채팅 화면은 아직 연결되지 않았어요", vm.state.value.toast)
        assertEquals(listOf(ProviderScreen.Requests()), vm.state.value.stack)
        vm.toastShown()
        vm.onBottomTab(ProviderTab.My, null)
        assertEquals("마이 화면은 아직 연결되지 않았어요", vm.state.value.toast)
        assertEquals(listOf(ProviderScreen.Requests()), vm.state.value.stack)
    }

    @Test fun approvalReturnsToRequestsRootWithBar() = runTest(dispatcher) {
        val vm = ProviderViewModel(FakeProviderRepository(0)); advanceUntilIdle()
        vm.selectTab(ProviderTab.Requests); vm.open(ProviderScreen.Review("r1")); vm.askApprove(); vm.confirmApprove()
        advanceUntilIdle()
        assertEquals(listOf(ProviderScreen.Requests()), vm.state.value.stack)
        assertTrue(vm.state.value.showsTabBar)
    }

    /** Copies the saved values into a fresh handle, as a process-death restore would, without the old collector. */
    private fun snapshot(saved: SavedStateHandle) = SavedStateHandle(saved.keys().associateWith { saved.get<Any?>(it) })

    @Test fun rootTabSurvivesSavedStateRecreation() = runTest(dispatcher) {
        val saved = SavedStateHandle()
        val vm = ProviderViewModel(FakeProviderRepository(0), saved); advanceUntilIdle()
        vm.selectTab(ProviderTab.Requests); advanceUntilIdle()
        assertEquals(listOf(ProviderScreen.Requests()), ProviderViewModel(FakeProviderRepository(0), snapshot(saved)).state.value.stack)
        vm.selectTab(ProviderTab.MySpace); vm.open(ProviderScreen.Register()); vm.goToStep(2); advanceUntilIdle()
        val restored = ProviderViewModel(FakeProviderRepository(0), snapshot(saved)).state.value
        assertEquals(listOf(ProviderScreen.Home, ProviderScreen.Register(2)), restored.stack)
        assertNull(restored.toast)
    }

    @Test fun requestsFilterSurvivesSavedStateRecreation() = runTest(dispatcher) {
        val saved = SavedStateHandle()
        val vm = ProviderViewModel(FakeProviderRepository(0), saved); advanceUntilIdle()
        vm.selectTab(ProviderTab.Requests); vm.selectRequestTab(RequestStatus.Confirmed); advanceUntilIdle()
        assertEquals(listOf(ProviderScreen.Requests(RequestStatus.Confirmed)), ProviderViewModel(FakeProviderRepository(0), snapshot(saved)).state.value.stack)
        vm.selectTab(ProviderTab.MySpace); advanceUntilIdle()
        val restored = ProviderViewModel(FakeProviderRepository(0), snapshot(saved))
        restored.selectTab(ProviderTab.Requests)
        assertEquals(ProviderScreen.Requests(RequestStatus.Confirmed), restored.state.value.screen)
    }

    @Test fun unknownOrMistypedSavedRootFallsBackToMySpace() = runTest(dispatcher) {
        listOf<Any?>("Chat", "bogus", 42, null).forEach { value ->
            val vm = ProviderViewModel(FakeProviderRepository(0), SavedStateHandle(mapOf("provider_root_tab" to value)))
            assertEquals(listOf(ProviderScreen.Home), vm.state.value.stack)
        }
    }

    /** Drives taps through [ProviderViewModel.onBottomTab], the exact callback ProviderRoute hands to the bar slot. */
    @Test fun retainedBarCallbackCannotReachHostOrSwitchTabsOffRoot() = runTest(dispatcher) {
        val readGate = CompletableDeferred<Unit>()
        val approveGate = CompletableDeferred<Unit>()
        val inner = FakeProviderRepository(0)
        val repo = object : ProviderRepository by inner {
            override suspend fun approve(id: String): List<SpaceRequest> { approveGate.await(); return inner.approve(id) }
        }
        val vm = ProviderViewModel(repo, attachmentReader = { uri, kind -> readGate.await(); attachmentFixture(kind, uri) })
        advanceUntilIdle()
        val hostCalls = mutableListOf<ProviderTab>()
        val onSelect: (ProviderTab) -> Unit = { vm.onBottomTab(it, hostCalls::add) } // retained from the root screen
        fun tapAll() = ProviderTab.entries.forEach(onSelect)

        onSelect(ProviderTab.Chat)
        assertEquals(listOf(ProviderTab.Chat), hostCalls)
        assertEquals(listOf(ProviderScreen.Home), vm.state.value.stack)

        // Registration with choices and an attachment read in flight.
        vm.open(ProviderScreen.Register()); vm.editDraft { it.copy(name = "정왕 팝업", facilityCodes = setOf("f1")) }
        vm.selectAttachments(AttachmentKind.Proof, listOf("content://fixture/proof")); runCurrent()
        assertTrue(vm.state.value.attachmentBusy)
        tapAll()
        assertEquals(listOf(ProviderTab.Chat), hostCalls)
        assertEquals(listOf(ProviderScreen.Home, ProviderScreen.Register(0)), vm.state.value.stack)
        assertTrue(vm.state.value.attachmentBusy)
        readGate.complete(Unit); advanceUntilIdle()
        assertEquals("content://fixture/proof", vm.state.value.draft.proof?.uri)
        assertEquals(setOf("f1"), vm.state.value.draft.facilityCodes)
        vm.saveDraftAndExit(); vm.toastShown()

        // Review with the reject dialog open, then an approval in flight.
        onSelect(ProviderTab.Requests); vm.open(ProviderScreen.Review("r1")); vm.askReject()
        tapAll()
        assertEquals(ProviderScreen.Review("r1", ReviewConfirm.Reject), vm.state.value.screen)
        vm.cancelConfirm(); vm.askApprove(); vm.confirmApprove(); runCurrent()
        assertTrue(vm.state.value.submitting)
        tapAll()
        assertEquals(listOf(ProviderTab.Chat), hostCalls)
        assertEquals(listOf(ProviderScreen.Requests(), ProviderScreen.Review("r1")), vm.state.value.stack)

        approveGate.complete(Unit); advanceUntilIdle()
        assertEquals(listOf(ProviderScreen.Requests()), vm.state.value.stack)
        onSelect(ProviderTab.My)
        assertEquals(listOf(ProviderTab.Chat, ProviderTab.My), hostCalls)
        assertEquals("정왕 팝업", vm.state.value.draft.name)
    }

    @Test fun reviewChatGoesToHostOrSaysUnavailable() = runTest(dispatcher) {
        val approveGate = CompletableDeferred<Unit>()
        val inner = FakeProviderRepository(0)
        val repo = object : ProviderRepository by inner {
            override suspend fun approve(id: String): List<SpaceRequest> { approveGate.await(); return inner.approve(id) }
        }
        val vm = ProviderViewModel(repo); advanceUntilIdle()
        val opened = mutableListOf<String>()
        vm.selectTab(ProviderTab.Requests)
        // Ignored off Review.
        vm.openChat("r1", opened::add); vm.openChat("r1", null)
        assertTrue(opened.isEmpty()); assertNull(vm.state.value.toast)

        vm.open(ProviderScreen.Review("r1"))
        // Ignored for a different requestId.
        vm.openChat("r2", opened::add)
        assertTrue(opened.isEmpty())

        vm.openChat("r1", opened::add)
        assertEquals(listOf("r1"), opened)
        assertNull(vm.state.value.toast)
        vm.openChat("r1", null)
        assertEquals("채팅 화면은 아직 연결되지 않았어요", vm.state.value.toast)
        assertEquals(ProviderScreen.Review("r1"), vm.state.value.screen)
        vm.toastShown()

        // Ignored while a confirmation dialog is open or an approval/rejection is in flight.
        vm.askApprove()
        vm.openChat("r1", opened::add); vm.openChat("r1", null)
        assertEquals(listOf("r1"), opened); assertNull(vm.state.value.toast)
        vm.confirmApprove(); runCurrent()
        assertTrue(vm.state.value.submitting)
        vm.openChat("r1", opened::add); vm.openChat("r1", null)
        assertEquals(listOf("r1"), opened); assertNull(vm.state.value.toast)
        approveGate.complete(Unit); advanceUntilIdle()
    }
}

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
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProviderChoiceStateTest {
    private val dispatcher = StandardTestDispatcher()
    private val choices = ProviderChoiceState.Content(listOf(ProviderChoice("fixture-a", "라벨 A"), ProviderChoice("fixture-b", "라벨 B")))
    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun codesSurviveBackNavigationAndSavedStateHandleRecreation() = runTest(dispatcher) {
        val saved = SavedStateHandle()
        val vm = ProviderViewModel(FakeProviderRepository(0), saved)
        advanceUntilIdle(); vm.open(ProviderScreen.Register())
        vm.editDraft { it.copy(proof = attachmentFixture(AttachmentKind.Proof), equipment = mapOf(Equip.Bring to "의자")) }
        vm.selectRegion("fixture-a", choices); vm.selectBuildingUse("fixture-b", choices)
        vm.setFacilitySelected("fixture-a", true, choices); vm.setFacilitySelected("fixture-b", true, choices)
        vm.goToStep(1); vm.back(); advanceUntilIdle()
        val restored = ProviderViewModel(FakeProviderRepository(0), saved).state.value
        assertEquals(ProviderScreen.Register(0), restored.screen)
        assertEquals("fixture-a", restored.draft.regionCode)
        assertEquals("fixture-b", restored.draft.buildingUseCode)
        assertEquals(setOf("fixture-a", "fixture-b"), restored.draft.facilityCodes)
        assertEquals(mapOf(Equip.Bring to "의자"), restored.draft.equipment)
        assertEquals(AttachmentAccess.NeedsCheck, restored.draft.proof!!.access)
    }

    @Test fun restoredUnknownCodesAreKeptAndCanBeClearedDuringFetchFailure() = runTest(dispatcher) {
        val saved = SavedStateHandle(mapOf("provider_draft" to SpaceDraft(regionCode = "old-region",
            facilityCodes = setOf("old-facility"), buildingUseCode = "old-use"), "provider_register_step" to 1))
        val vm = ProviderViewModel(FakeProviderRepository(0), saved)
        advanceUntilIdle()
        vm.selectRegion("fixture-a", ProviderChoiceState.Loading)
        assertEquals("old-region", vm.state.value.draft.regionCode)
        vm.selectRegion(null, ProviderChoiceState.Empty)
        vm.setFacilitySelected("old-facility", false, ProviderChoiceState.Error("unavailable"))
        assertNull(vm.state.value.draft.regionCode)
        assertEquals(emptySet<String>(), vm.state.value.draft.facilityCodes)
        assertEquals("old-use", vm.state.value.draft.buildingUseCode)
    }

    @Test fun optionEditsCannotChangeAnInFlightLocalSubmissionSnapshot() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        var submitted: SpaceDraft? = null
        val inner = FakeProviderRepository(0)
        val repo = object : ProviderRepository by inner {
            override suspend fun submit(draft: SpaceDraft): List<Space> {
                submitted = draft; gate.await(); return inner.submit(draft)
            }
        }
        val vm = ProviderViewModel(repo, attachmentReader = fixtureAttachmentReader)
        advanceUntilIdle(); vm.open(ProviderScreen.Register(4))
        vm.editDraft { SpaceDraft("공간", "주소", "10", "2", mapOf(Equip.Included to "의자"), "100", "기간",
            proof = attachmentFixture(AttachmentKind.Proof)) }
        vm.selectRegion("fixture-a", choices); vm.setFacilitySelected("fixture-a", true, choices)
        vm.nextStep(); runCurrent()
        vm.selectRegion("fixture-b", choices); vm.clearFacilities(); vm.selectBuildingUse("fixture-b", choices)
        assertEquals("fixture-a", vm.state.value.draft.regionCode)
        assertEquals(setOf("fixture-a"), vm.state.value.draft.facilityCodes)
        assertNull(vm.state.value.draft.buildingUseCode)
        gate.complete(Unit); advanceUntilIdle()
        assertEquals("fixture-a", submitted!!.regionCode)
        assertEquals(setOf("fixture-a"), submitted!!.facilityCodes)
        assertFalse(vm.state.value.submitting)
    }
}

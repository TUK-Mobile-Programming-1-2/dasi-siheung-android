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
        vm.editDraft { it.copy(proof = attachmentFixture(AttachmentKind.Proof), equipment = listOf(EquipmentRow("의자", "1"))) }
        vm.selectBuildingUse("fixture-b", choices)
        vm.setFacilitySelected("fixture-a", true, choices); vm.setFacilitySelected("fixture-b", true, choices)
        vm.goToStep(1); vm.back(); advanceUntilIdle()
        val restored = ProviderViewModel(FakeProviderRepository(0), saved).state.value
        assertEquals(ProviderScreen.Register(0), restored.screen)
        assertEquals("fixture-b", restored.draft.buildingUseCode)
        assertEquals(setOf("fixture-a", "fixture-b"), restored.draft.facilityCodes)
        assertEquals(listOf(EquipmentRow("의자", "1")), restored.draft.equipment)
        assertEquals(AttachmentAccess.NeedsCheck, restored.draft.proof!!.access)
    }

    @Test fun restoredUnknownCodesAreKeptAndCanBeClearedDuringFetchFailure() = runTest(dispatcher) {
        val saved = SavedStateHandle(mapOf("provider_draft" to SpaceDraft(
            facilityCodes = setOf("old-facility"), buildingUseCode = "old-use"), "provider_register_step" to 1))
        val vm = ProviderViewModel(FakeProviderRepository(0), saved)
        advanceUntilIdle()
        vm.selectBuildingUse("fixture-a", ProviderChoiceState.Loading)
        assertEquals("old-use", vm.state.value.draft.buildingUseCode)
        vm.setFacilitySelected("old-facility", false, ProviderChoiceState.Error("unavailable"))
        assertEquals(emptySet<String>(), vm.state.value.draft.facilityCodes)
        vm.selectBuildingUse(null, ProviderChoiceState.Empty)
        assertNull(vm.state.value.draft.buildingUseCode)
    }

    @Test fun optionEditsCannotChangeAnInFlightLocalSubmissionSnapshot() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        var submitted: SpaceDraft? = null
        val inner = FakeProviderRepository(0)
        val repo = object : ProviderRepository by inner {
            override suspend fun submit(draft: SpaceDraft): String {
                submitted = draft; gate.await(); return inner.submit(draft)
            }
        }
        val vm = ProviderViewModel(repo, attachmentReader = fixtureAttachmentReader)
        advanceUntilIdle(); vm.open(ProviderScreen.Register(4))
        vm.editDraft { SpaceDraft("공간", "주소", "10", "2", listOf(EquipmentRow("의자", "1")), "100",
            availableDates = listOf("2026-11-06"), proof = attachmentFixture(AttachmentKind.Proof), description = "소개", latitude = "37.3", longitude = "126.7", activityCodes = setOf("POPUP_STORE"), proofTypeCode = "LEASE_CONTRACT") }
        vm.selectBuildingUse("fixture-a", choices); vm.setFacilitySelected("fixture-a", true, choices)
        vm.nextStep(); runCurrent()
        vm.clearFacilities(); vm.selectBuildingUse("fixture-b", choices)
        assertEquals(setOf("fixture-a"), vm.state.value.draft.facilityCodes)
        assertEquals("fixture-a", vm.state.value.draft.buildingUseCode)
        gate.complete(Unit); advanceUntilIdle()
        assertEquals("fixture-a", submitted!!.buildingUseCode)
        assertEquals(setOf("fixture-a"), submitted!!.facilityCodes)
        assertFalse(vm.state.value.submitting)
    }
}

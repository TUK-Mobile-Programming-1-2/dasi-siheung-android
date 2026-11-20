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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProviderRegistrationImprovementsTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private class ScriptedGeocoder(
        var handler: suspend (String) -> GeocodeResult = { GeocodeResult.Unavailable },
    ) : SpaceGeocoder {
        var calls = 0
        var lastAddress: String? = null
        override suspend fun geocode(address: String): GeocodeResult {
            calls++
            lastAddress = address
            return handler(address)
        }
    }

    private fun choicesState() = ProviderChoiceState.Content(
        listOf(
            ProviderChoice("SALES", "판매시설"),
            ProviderChoice("OFFICE", "업무시설"),
            ProviderChoice(BUILDING_USE_ETC, "기타"),
        ),
    )

    private fun fillStep0WithoutCoords(vm: ProviderViewModel, useCode: String = "SALES") {
        vm.selectBuildingUse(useCode, choicesState())
        vm.editDraft {
            it.copy(
                name = "정왕 스튜디오",
                description = "깨끗한 공간입니다",
                address = "시흥시 정왕동 1",
                area = "42.5",
            )
        }
    }

    @Test fun geocodeFoundUpdatesCoordinatesAndClearsWhenAddressChanges() = runTest(dispatcher) {
        val geocoder = ScriptedGeocoder { GeocodeResult.Found(GeoCoordinate(37.38, 126.803)) }
        val vm = ProviderViewModel(FakeProviderRepository(0), geocoder = geocoder)
        advanceUntilIdle()

        vm.open(ProviderScreen.Register())
        fillStep0WithoutCoords(vm)
        vm.geocodeAddress()
        advanceUntilIdle()

        val s = vm.state.value
        assertEquals(1, geocoder.calls)
        assertFalse(s.geocoding)
        assertNull(s.geocodeError)
        assertEquals("37.38", s.draft.latitude)
        assertEquals("126.803", s.draft.longitude)
        assertEquals("시흥시 정왕동 1", s.lastGeocodedAddress)

        // Changing the address invalidates previously auto-geocoded coordinates.
        vm.editDraft { it.copy(address = "시흥시 배곧동 2") }
        val afterAddrEdit = vm.state.value
        assertEquals("", afterAddrEdit.draft.latitude)
        assertEquals("", afterAddrEdit.draft.longitude)
        assertNull(afterAddrEdit.lastGeocodedAddress)
    }

    @Test fun manualCoordinateEditSurvivesSubsequentAddressEdit() = runTest(dispatcher) {
        val geocoder = ScriptedGeocoder { GeocodeResult.Found(GeoCoordinate(37.38, 126.803)) }
        val vm = ProviderViewModel(FakeProviderRepository(0), geocoder = geocoder)
        advanceUntilIdle()

        vm.open(ProviderScreen.Register())
        fillStep0WithoutCoords(vm)
        vm.geocodeAddress()
        advanceUntilIdle()

        // Provider overrides latitude manually -> clears lastGeocodedAddress ownership.
        vm.editDraft { it.copy(latitude = "37.41") }
        assertNull(vm.state.value.lastGeocodedAddress)

        // Later address change keeps manually entered coordinates.
        vm.editDraft { it.copy(address = "시흥시 배곧동 2") }
        assertEquals("37.41", vm.state.value.draft.latitude)
        assertEquals("126.803", vm.state.value.draft.longitude)
    }

    @Test fun combinedAddressAndCoordinateEditPreservesNewCoordinates() = runTest(dispatcher) {
        val geocoder = ScriptedGeocoder { GeocodeResult.Found(GeoCoordinate(37.38, 126.803)) }
        val vm = ProviderViewModel(FakeProviderRepository(0), geocoder = geocoder)
        advanceUntilIdle()

        vm.open(ProviderScreen.Register())
        fillStep0WithoutCoords(vm)
        vm.geocodeAddress()
        advanceUntilIdle()
        assertEquals("시흥시 정왕동 1", vm.state.value.lastGeocodedAddress)

        // Updating address and coordinates in the same transform keeps the supplied coordinates.
        vm.editDraft { it.copy(address = "시흥시 은계동 7", latitude = "37.445", longitude = "126.799") }
        val s = vm.state.value
        assertEquals("시흥시 은계동 7", s.draft.address)
        assertEquals("37.445", s.draft.latitude)
        assertEquals("126.799", s.draft.longitude)
        assertNull(s.lastGeocodedAddress)
    }

    @Test fun geocodeFailuresOpenManualCoordinatesWithReason() = runTest(dispatcher) {
        for (failure in listOf(GeocodeResult.NotFound, GeocodeResult.Unavailable, GeocodeResult.Failed)) {
            val geocoder = ScriptedGeocoder { failure }
            val vm = ProviderViewModel(FakeProviderRepository(0), geocoder = geocoder)
            advanceUntilIdle()

            vm.open(ProviderScreen.Register())
            fillStep0WithoutCoords(vm)
            vm.geocodeAddress()
            advanceUntilIdle()

            val s = vm.state.value
            assertFalse(s.geocoding)
            assertTrue("Expected manual coordinates to open for $failure", s.manualCoordinatesOpen)
            assertNotNull("Expected geocodeError for $failure", s.geocodeError)
        }
    }

    @Test fun nextStepValidatesNonCoordinateFieldsBeforeGeocoding() = runTest(dispatcher) {
        val geocoder = ScriptedGeocoder { GeocodeResult.Found(GeoCoordinate(37.38, 126.8)) }
        val vm = ProviderViewModel(FakeProviderRepository(0), geocoder = geocoder)
        advanceUntilIdle()

        vm.open(ProviderScreen.Register())
        vm.editDraft { it.copy(address = "시흥시 정왕동 1") } // name, description, area, buildingUse missing
        vm.nextStep()
        advanceUntilIdle()

        assertEquals(0, geocoder.calls)
        assertEquals("공간명을 입력해 주세요", vm.state.value.draftError)
        assertEquals(ProviderScreen.Register(0), vm.state.value.screen)
    }

    @Test fun nextStepAutoGeocodesAndAdvancesOnFound() = runTest(dispatcher) {
        val geocoder = ScriptedGeocoder { GeocodeResult.Found(GeoCoordinate(37.38, 126.8)) }
        val vm = ProviderViewModel(FakeProviderRepository(0), geocoder = geocoder)
        advanceUntilIdle()

        vm.open(ProviderScreen.Register())
        fillStep0WithoutCoords(vm)
        vm.nextStep()
        advanceUntilIdle()

        val s = vm.state.value
        assertEquals(1, geocoder.calls)
        assertEquals("37.38", s.draft.latitude)
        assertEquals("126.8", s.draft.longitude)
        assertEquals(ProviderScreen.Register(1), s.screen)
    }

    @Test fun nextStepFallsBackToManualInputOnGeocodeFailureAndAcceptsManualEntry() = runTest(dispatcher) {
        val geocoder = ScriptedGeocoder { GeocodeResult.NotFound }
        val vm = ProviderViewModel(FakeProviderRepository(0), geocoder = geocoder)
        advanceUntilIdle()

        vm.open(ProviderScreen.Register())
        fillStep0WithoutCoords(vm)
        vm.nextStep()
        advanceUntilIdle()

        val failedState = vm.state.value
        assertEquals(1, geocoder.calls)
        assertEquals(ProviderScreen.Register(0), failedState.screen)
        assertTrue(failedState.manualCoordinatesOpen)
        assertNotNull(failedState.geocodeError)

        // Manual entry allows advancing without another geocoding attempt.
        vm.editDraft { it.copy(latitude = "37.38", longitude = "126.8") }
        vm.nextStep()
        advanceUntilIdle()

        assertEquals(1, geocoder.calls)
        assertEquals(ProviderScreen.Register(1), vm.state.value.screen)
    }

    @Test fun staleGeocodeResultIsIgnoredWhenAddressChangesOrScreenCloses() = runTest(dispatcher) {
        val gate = CompletableDeferred<GeocodeResult>()
        val geocoder = ScriptedGeocoder { gate.await() }
        val vm = ProviderViewModel(FakeProviderRepository(0), geocoder = geocoder)
        advanceUntilIdle()

        vm.open(ProviderScreen.Register())
        fillStep0WithoutCoords(vm)
        vm.geocodeAddress(advanceOnSuccess = true)
        runCurrent()
        assertTrue(vm.state.value.geocoding)

        // Address changes mid-flight -> cancels & invalidates ticket
        vm.editDraft { it.copy(address = "시흥시 대야동 5") }
        assertFalse(vm.state.value.geocoding)
        gate.complete(GeocodeResult.Found(GeoCoordinate(37.1, 126.1)))
        advanceUntilIdle()

        assertEquals("", vm.state.value.draft.latitude)
        assertEquals("", vm.state.value.draft.longitude)
        assertEquals(ProviderScreen.Register(0), vm.state.value.screen)

        // Leaving registration mid-flight also prevents late results from applying
        val gate2 = CompletableDeferred<GeocodeResult>()
        geocoder.handler = { gate2.await() }
        vm.geocodeAddress(advanceOnSuccess = true)
        runCurrent()
        assertTrue(vm.state.value.geocoding)
        assertTrue(vm.back())
        gate2.complete(GeocodeResult.Found(GeoCoordinate(37.2, 126.2)))
        advanceUntilIdle()

        assertEquals(ProviderScreen.Home, vm.state.value.screen)
        assertEquals("", vm.state.value.draft.latitude)
    }

    @Test fun editSpaceTracksAddressOwnershipAndClearsStaleCoordinatesOnlyOnAddressChange() = runTest(dispatcher) {
        val fake = FakeProviderRepository(0)
        val vm = ProviderViewModel(fake)
        advanceUntilIdle()

        val targetId = fake.spaces().first().id
        val expectedDetail = fake.space(targetId).draft
        val expectedAddress = expectedDetail.address.trim()
        val expectedLat = expectedDetail.latitude
        val expectedLng = expectedDetail.longitude

        vm.editSpace(targetId)
        advanceUntilIdle()

        assertTrue(vm.state.value.editing)
        assertFalse(vm.state.value.manualCoordinatesOpen)
        assertEquals(expectedAddress, vm.state.value.lastGeocodedAddress)

        // Non-address edits retain saved coordinates.
        vm.editDraft { it.copy(name = "변경된 이름") }
        assertEquals(expectedLat, vm.state.value.draft.latitude)
        assertEquals(expectedLng, vm.state.value.draft.longitude)

        // Address edit clears stale coordinates from the loaded space.
        vm.editDraft { it.copy(address = "시흥시 월곶동 99") }
        assertEquals("", vm.state.value.draft.latitude)
        assertEquals("", vm.state.value.draft.longitude)
        assertNull(vm.state.value.lastGeocodedAddress)
    }

    @Test fun buildingUseEtcValidationLimitAndClearOnSwitch() = runTest(dispatcher) {
        val vm = ProviderViewModel(FakeProviderRepository(0))
        advanceUntilIdle()

        vm.open(ProviderScreen.Register())
        fillStep0WithoutCoords(vm, useCode = BUILDING_USE_ETC)
        vm.editDraft { it.copy(latitude = "37.3", longitude = "126.8") }

        assertEquals("기타 건축물 용도를 직접 입력해 주세요", vm.state.value.draft.stepError(0))

        // Growing past 50 characters is rejected in editDraft.
        vm.editDraft { it.copy(buildingUseEtc = "가".repeat(MAX_BUILDING_USE_ETC + 1)) }
        assertEquals("기타 건축물 용도는 50자까지 쓸 수 있어요", vm.state.value.draftError)
        assertEquals("", vm.state.value.draft.buildingUseEtc)

        // Combined description + prefix + buildingUseEtc must stay within MAX_SPACE_DESCRIPTION.
        vm.editDraft {
            it.copy(
                buildingUseEtc = "팝업 공간",
                description = "가".repeat(MAX_SPACE_DESCRIPTION),
            )
        }
        assertEquals(
            "공간 소개와 기타 건축물 용도를 합쳐 ${MAX_SPACE_DESCRIPTION}자까지 쓸 수 있어요",
            vm.state.value.draft.stepError(0),
        )

        // Valid custom building use passes Step 0.
        vm.editDraft { it.copy(description = "소개입니다", buildingUseEtc = "복합 문화 공간") }
        assertNull(vm.state.value.draft.stepError(0))

        // Switching away from ETC clears buildingUseEtc.
        vm.selectBuildingUse("SALES", choicesState())
        assertEquals("SALES", vm.state.value.draft.buildingUseCode)
        assertEquals("", vm.state.value.draft.buildingUseEtc)
    }

    @Test fun buildingUseEtcFormatAndExtractRoundTripAndEdgeCases() {
        val formatted = formatDescriptionWithBuildingUseEtc(
            description = "  넓은 공간입니다\n주차 가능  ",
            buildingUseCode = BUILDING_USE_ETC,
            buildingUseEtc = "  팝업 [단기]\r\n전용  ",
        )
        assertEquals("[건축물 용도(기타): 팝업 [단기]  전용]\n넓은 공간입니다\n주차 가능", formatted)

        val (etc, clean) = extractBuildingUseEtc(BUILDING_USE_ETC, formatted)
        assertEquals("팝업 [단기]  전용", etc)
        assertEquals("넓은 공간입니다\n주차 가능", clean)

        // Unprefixed legacy ETC space stays untouched.
        assertEquals("" to "기존 설명", extractBuildingUseEtc(BUILDING_USE_ETC, "기존 설명"))

        // Non-ETC code never strips a bracketed prefix.
        assertEquals("" to formatted, extractBuildingUseEtc("SALES", formatted))
    }

    @Test fun describeBuildingUseShowsCustomLabelAcrossChoiceStates() {
        assertEquals("기타 (공유 주방)", describeBuildingUse(BUILDING_USE_ETC, " 공유 주방 ", choicesState()))
        assertEquals("기타 (공유 주방)", describeBuildingUse(BUILDING_USE_ETC, "공유 주방", ProviderChoiceState.Loading))
        assertEquals("판매시설", describeBuildingUse("SALES", "무시됨", choicesState()))
        assertEquals("기타", describeBuildingUse(BUILDING_USE_ETC, "   ", choicesState()))
    }

    @Test fun toStringRedactsCoordinatesAddressAndCustomBuildingUse() {
        val coord = GeoCoordinate(37.381234, 126.801234)
        assertFalse(coord.toString().contains("37.381234"))
        assertFalse(coord.toString().contains("126.801234"))

        val draft = SpaceDraft(
            name = "비밀공간",
            address = "비밀주소 123",
            description = "비밀소개",
            latitude = "37.381234",
            longitude = "126.801234",
            buildingUseCode = BUILDING_USE_ETC,
            buildingUseEtc = "비밀용도",
        )
        val draftStr = draft.toString()
        listOf("비밀공간", "비밀주소", "비밀소개", "37.381234", "126.801234", "비밀용도").forEach { secret ->
            assertFalse(secret, draftStr.contains(secret))
        }

        val uiState = ProviderUiState(
            draft = draft,
            lastGeocodedAddress = "비밀주소 123",
            geocodeError = "상세 오류",
        )
        val stateStr = uiState.toString()
        listOf("비밀주소", "비밀용도", "상세 오류", "37.381234").forEach { secret ->
            assertFalse(secret, stateStr.contains(secret))
        }
    }
}

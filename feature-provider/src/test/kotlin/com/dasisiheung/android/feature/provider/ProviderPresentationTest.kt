package com.dasisiheung.android.feature.provider

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.ObjectInputStream
import java.io.ObjectOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Injected fixtures only, not production enums or evidence of deployed options. */
class ProviderPresentationTest {
    private val uses = ProviderChoiceState.Content(listOf(ProviderChoice("fixture-use", "용도 라벨"), ProviderChoice("fixture-use-2", "용도 2")))
    private val facilities = ProviderChoiceState.Content(listOf(ProviderChoice("fixture-a", "시설 A"), ProviderChoice("fixture-b", "시설 B")))

    @Test fun singleChoiceIsOptionalAndDoesNotPickFirstImplicitly() {
        val empty = SpaceDraft()
        assertNull(empty.buildingUseCode)
        val selected = empty.withBuildingUse("fixture-use-2", uses)
        assertEquals("fixture-use-2", selected.buildingUseCode)
        assertEquals(selected, selected.withBuildingUse("missing", uses))
        assertNull(selected.withBuildingUse(null, ProviderChoiceState.Loading).buildingUseCode)
        assertEquals("fixture-use-2", selected.withFacility("fixture-a", true, facilities).buildingUseCode)
    }

    @Test fun facilitiesAreAnIndependentSetWithNoInventedMaximum() {
        val many = ProviderChoiceState.Content((1..100).map { ProviderChoice("fixture-$it", "시설 $it") })
        var draft = SpaceDraft(equipment = mapOf(Equip.Extra to "이용 비용"))
        many.choices.forEach { draft = draft.withFacility(it.code, true, many) }
        assertEquals(100, draft.facilityCodes.size)
        draft = draft.withFacility("fixture-1", true, many)
        assertEquals(100, draft.facilityCodes.size)
        draft = draft.withFacility("fixture-1", false, ProviderChoiceState.Error("retry"))
        assertEquals(99, draft.facilityCodes.size)
        assertEquals(mapOf(Equip.Extra to "이용 비용"), draft.equipment)
        assertNull(draft.buildingUseCode)
    }

    @Test fun failureLoadingEmptyOrUnconnectedCannotAddCodesButCanClearStaleOnes() {
        val selected = SpaceDraft(facilityCodes = setOf("old-facility"), buildingUseCode = "old-use")
        listOf(ProviderChoiceState.NotRequested, ProviderChoiceState.Loading, ProviderChoiceState.Empty,
            ProviderChoiceState.Error("unavailable"), ProviderChoiceState.Content(emptyList())).forEach { state ->
            assertEquals(selected, selected.withBuildingUse("new-use", state))
            assertEquals(selected, selected.withFacility("new-facility", true, state))
            assertTrue(selected.withFacility("old-facility", false, state).facilityCodes.isEmpty())
            assertNull(selected.withBuildingUse(null, state).buildingUseCode)
        }
    }

    @Test fun usersSeeLabelsNotCodesAndStaleCodesStayIdentifiable() {
        val draft = SpaceDraft().withBuildingUse("fixture-use", uses)
        val renamed = ProviderChoiceState.Content(listOf(ProviderChoice("fixture-use", "새 용도 라벨")))
        assertEquals("새 용도 라벨", describeProviderChoice(draft.buildingUseCode, renamed))
        assertEquals("fixture-use", draft.buildingUseCode)
        // A loaded list that lacks the code proves it stale: keep the code visible so it can be removed.
        assertTrue(describeProviderChoice("restored-unknown", uses).contains("restored-unknown"))
        // A list that is not loaded proves nothing: never call a valid code unknown, never show raw codes.
        listOf(ProviderChoiceState.Loading, ProviderChoiceState.NotRequested, ProviderChoiceState.Error("x")).forEach {
            val text = describeProviderChoice(draft.buildingUseCode, it)
            assertFalse(text.contains("fixture-use"))
            assertFalse(text.contains("목록에 없는"))
        }
        assertEquals(draft, draft.withBuildingUse("FIXTURE-USE", uses))
    }

    @Test fun emptyAndAmbiguousPayloadsNeverBecomeUsableLoadedChoices() {
        assertEquals(ProviderChoiceState.Empty, ProviderChoiceState.Content(emptyList()).forDisplay())
        val duplicate = ProviderChoiceState.Content(listOf(ProviderChoice("same", "first"), ProviderChoice("same", "second")))
        assertTrue(duplicate.forDisplay() is ProviderChoiceState.Error)
        assertNull(duplicate.choice("same"))
        assertEquals(SpaceDraft(), SpaceDraft().withBuildingUse("same", duplicate))
        assertTrue(ProviderChoiceState.Content(listOf(ProviderChoice("", "label"))).forDisplay() is ProviderChoiceState.Error)
        assertTrue(ProviderChoiceState.Content(listOf(ProviderChoice("code", ""))).forDisplay() is ProviderChoiceState.Error)
    }

    @Test fun serializedDraftRestoresCodesAndAttachmentsWithoutPersistingServerLabels() {
        val proof = LocalAttachment("content://fixture/proof", "proof.pdf", "application/pdf", 12, AttachmentKind.Proof)
        val serverLabels = ProviderChoiceState.Content(listOf(ProviderChoice("fixture-use", "fixture-label-never-stored")))
        val draft = SpaceDraft(proof = proof, equipment = mapOf(Equip.Included to "의자"))
            .withBuildingUse("fixture-use", serverLabels)
            .withFacility("fixture-a", true, facilities).withFacility("fixture-b", true, facilities)
        val bytes = ByteArrayOutputStream().apply { ObjectOutputStream(this).use { it.writeObject(draft) } }.toByteArray()
        val restored = ObjectInputStream(ByteArrayInputStream(bytes)).use { it.readObject() as SpaceDraft }.forRestore()
        assertEquals(draft.buildingUseCode, restored.buildingUseCode)
        assertEquals(draft.facilityCodes, restored.facilityCodes)
        assertEquals(draft.equipment, restored.equipment)
        assertEquals(proof.uri, restored.proof!!.uri)
        assertEquals(AttachmentAccess.NeedsCheck, restored.proof.access)
        // The only display labels live in the separately injected state, not serialized draft fields.
        assertFalse(String(bytes, Charsets.ISO_8859_1).contains("fixture-label-never-stored"))
    }

    @Test fun requiredContractFieldsAreValidatedWithoutImplicitDefaults() {
        val proof = LocalAttachment("content://fixture/proof", "proof.pdf", "application/pdf", 12, AttachmentKind.Proof)
        val draft = SpaceDraft("공간", "주소", "10", "2", mapOf(Equip.Included to "의자"), "100", proof = proof, availableDates = listOf("2026-11-06"),
            description = "소개", latitude = "0", longitude = "0", buildingUseCode = "SALES", activityCodes = setOf("POPUP_STORE"), proofTypeCode = "LEASE_CONTRACT")
        (0..4).forEach { assertNull(draft.stepError(it)) }
        assertEquals("건축물 용도를 선택해 주세요", draft.copy(buildingUseCode = null).stepError(0))
        assertEquals("허용 활동을 한 개 이상 선택해 주세요", draft.copy(activityCodes = emptySet()).stepError(1))
        assertEquals("증빙 종류를 선택해 주세요", draft.copy(proofTypeCode = null).stepError(3))
    }
}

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
    private val regions = ProviderChoiceState.Content(listOf(ProviderChoice("fixture-region", "지역 라벨")))
    private val uses = ProviderChoiceState.Content(listOf(ProviderChoice("fixture-use", "용도 라벨")))
    private val facilities = ProviderChoiceState.Content(listOf(ProviderChoice("fixture-a", "시설 A"), ProviderChoice("fixture-b", "시설 B")))

    @Test fun singleChoicesAreIndependentOptionalAndDoNotPickFirstImplicitly() {
        val empty = SpaceDraft()
        assertNull(empty.regionCode)
        assertNull(empty.buildingUseCode)
        val selected = empty.withRegion("fixture-region", regions).withBuildingUse("fixture-use", uses)
        assertEquals("fixture-region", selected.regionCode)
        assertEquals("fixture-use", selected.buildingUseCode)
        assertEquals(selected, selected.withRegion("fixture-use", regions))
        assertEquals(selected, selected.withBuildingUse("missing", uses))
        assertNull(selected.withRegion(null, ProviderChoiceState.Error("offline")).regionCode)
        assertNull(selected.withBuildingUse(null, ProviderChoiceState.Loading).buildingUseCode)
        assertEquals("fixture-use", selected.withRegion(null, regions).buildingUseCode)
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
        assertNull(draft.regionCode)
        assertNull(draft.buildingUseCode)
    }

    @Test fun failureLoadingEmptyOrUnconnectedCannotAddCodesButCanClearStaleOnes() {
        val selected = SpaceDraft(regionCode = "old-region", facilityCodes = setOf("old-facility"), buildingUseCode = "old-use")
        listOf(ProviderChoiceState.NotRequested, ProviderChoiceState.Loading, ProviderChoiceState.Empty,
            ProviderChoiceState.Error("unavailable"), ProviderChoiceState.Content(emptyList())).forEach { state ->
            assertEquals(selected, selected.withRegion("new-region", state))
            assertEquals(selected, selected.withBuildingUse("new-use", state))
            assertEquals(selected, selected.withFacility("new-facility", true, state))
            assertTrue(selected.withFacility("old-facility", false, state).facilityCodes.isEmpty())
            assertNull(selected.withRegion(null, state).regionCode)
        }
    }

    @Test fun currentLabelsCanChangeButCodesRemainExactAndUnknownValuesRemainVisible() {
        val draft = SpaceDraft().withRegion("fixture-region", regions)
        val renamed = ProviderChoiceState.Content(listOf(ProviderChoice("fixture-region", "새 지역 라벨")))
        assertEquals("새 지역 라벨 (fixture-region)", describeProviderChoice(draft.regionCode, renamed))
        assertEquals("fixture-region", draft.regionCode)
        assertTrue(describeProviderChoice("restored-unknown", regions).contains("restored-unknown"))
        assertFalse(describeProviderChoice("restored-unknown", regions).contains("지역 라벨"))
        assertTrue(describeProviderChoice(draft.regionCode, ProviderChoiceState.Loading).contains("fixture-region"))
        assertEquals(draft, draft.withRegion("FIXTURE-REGION", regions))
    }

    @Test fun emptyAndAmbiguousPayloadsNeverBecomeUsableLoadedChoices() {
        assertEquals(ProviderChoiceState.Empty, ProviderChoiceState.Content(emptyList()).forDisplay())
        val duplicate = ProviderChoiceState.Content(listOf(ProviderChoice("same", "first"), ProviderChoice("same", "second")))
        assertTrue(duplicate.forDisplay() is ProviderChoiceState.Error)
        assertNull(duplicate.choice("same"))
        assertEquals(SpaceDraft(), SpaceDraft().withRegion("same", duplicate))
        assertTrue(ProviderChoiceState.Content(listOf(ProviderChoice("", "label"))).forDisplay() is ProviderChoiceState.Error)
        assertTrue(ProviderChoiceState.Content(listOf(ProviderChoice("code", ""))).forDisplay() is ProviderChoiceState.Error)
    }

    @Test fun serializedDraftRestoresCodesAndAttachmentsWithoutPersistingServerLabels() {
        val proof = LocalAttachment("content://fixture/proof", "proof.pdf", "application/pdf", 12, AttachmentKind.Proof)
        val serverLabels = ProviderChoiceState.Content(listOf(ProviderChoice("fixture-region", "fixture-label-never-stored")))
        val draft = SpaceDraft(proof = proof, equipment = mapOf(Equip.Included to "의자"))
            .withRegion("fixture-region", serverLabels).withBuildingUse("fixture-use", uses)
            .withFacility("fixture-a", true, facilities).withFacility("fixture-b", true, facilities)
        val bytes = ByteArrayOutputStream().apply { ObjectOutputStream(this).use { it.writeObject(draft) } }.toByteArray()
        val restored = ObjectInputStream(ByteArrayInputStream(bytes)).use { it.readObject() as SpaceDraft }.forRestore()
        assertEquals(draft.regionCode, restored.regionCode)
        assertEquals(draft.buildingUseCode, restored.buildingUseCode)
        assertEquals(draft.facilityCodes, restored.facilityCodes)
        assertEquals(draft.equipment, restored.equipment)
        assertEquals(proof.uri, restored.proof!!.uri)
        assertEquals(AttachmentAccess.NeedsCheck, restored.proof!!.access)
        // The only display labels live in the separately injected state, not serialized draft fields.
        assertFalse(String(bytes, Charsets.ISO_8859_1).contains("fixture-label-never-stored"))
    }

    @Test fun optionsDoNotIntroduceRequirednessOrChangeExistingStepValidation() {
        val proof = LocalAttachment("content://fixture/proof", "proof.pdf", "application/pdf", 12, AttachmentKind.Proof)
        val draft = SpaceDraft("공간", "주소", "10", "2", mapOf(Equip.Included to "의자"), "100", "기간", proof = proof)
        (0..4).forEach { assertNull(draft.stepError(it)) }
        val stale = draft.copy(regionCode = "unknown", facilityCodes = setOf("unknown"), buildingUseCode = "unknown")
        (0..4).forEach { assertEquals(draft.stepError(it), stale.stepError(it)) }
    }
}

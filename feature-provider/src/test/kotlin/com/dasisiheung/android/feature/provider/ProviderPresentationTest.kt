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
        var draft = SpaceDraft(equipment = listOf(EquipmentRow("이용 비용", "1")))
        many.choices.forEach { draft = draft.withFacility(it.code, true, many) }
        assertEquals(100, draft.facilityCodes.size)
        draft = draft.withFacility("fixture-1", true, many)
        assertEquals(100, draft.facilityCodes.size)
        draft = draft.withFacility("fixture-1", false, ProviderChoiceState.Error("retry"))
        assertEquals(99, draft.facilityCodes.size)
        assertEquals(listOf(EquipmentRow("이용 비용", "1")), draft.equipment)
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
        val draft = SpaceDraft(proof = proof, equipment = listOf(EquipmentRow("의자", "1")))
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

    /** Backend #48 bounds, judged like the server: names stripped, duplicates case-insensitive, order irrelevant to validity. */
    @Test fun capacityAndEquipmentFollowTheServerLimits() {
        val base = SpaceDraft("공간", "주소", "10", "", emptyList(), "100", description = "소개", latitude = "0", longitude = "0",
            buildingUseCode = "SALES", activityCodes = setOf("POPUP_STORE"))
        assertNull(base.stepError(0)); assertNull(base.stepError(1)) // all three are optional
        listOf("1", "500").forEach { assertNull(it, base.copy(capacity = it).stepError(0)) }
        listOf("0", "501", "abc").forEach { assertEquals(it, "최대 수용 인원은 1~500명으로 입력하거나 비워 두세요", base.copy(capacity = it).stepError(0)) }

        fun rows(vararg r: Pair<String, String>) = base.copy(equipment = r.map { EquipmentRow(it.first, it.second) }).stepError(1)
        assertNull(rows("a".repeat(MAX_EQUIPMENT_NAME) to "1", " 의자 " to "999"))
        assertEquals("1번째 비품 이름을 입력하거나 그 줄을 지워 주세요", rows("  " to "1"))
        assertEquals("비품 이름은 40자까지 쓸 수 있어요", rows("a".repeat(MAX_EQUIPMENT_NAME + 1) to "1"))
        listOf("", "0", "1000").forEach { assertEquals(it, "2번째 비품 수량을 1~999 사이 숫자로 입력해 주세요", rows("의자" to "1", "책상" to it)) }
        assertEquals("같은 이름의 비품이 있어요. 수량으로 합쳐 주세요", rows("Table" to "1", " table " to "2"))
        assertEquals("비품은 20줄까지 적을 수 있어요", base.copy(equipment = (1..21).map { EquipmentRow("비품 $it", "1") }).stepError(1))
        assertNull(base.copy(equipment = (1..20).map { EquipmentRow("비품 $it", "1") }).stepError(1))
        // Activities are still checked first.
        assertEquals("허용 활동을 한 개 이상 선택해 주세요", base.copy(activityCodes = emptySet(), equipment = listOf(EquipmentRow())).stepError(1))
    }

    @Test fun summaryShowsCountsAsTheServerStoresThem() {
        assertEquals("7", countText("007")); assertEquals("10", countText("010")); assertEquals("", countText("")); assertEquals("x", countText("x"))
    }

    /** Review Low-6: a draft an older build saved cannot be unmarshalled; it is dropped instead of crashing the screen. */
    @Test fun anUnreadableSavedStateIsDroppedNotThrown() {
        val dropped = restoredOrEmpty { throw RuntimeException("ClassNotFoundException when unmarshalling: Equip") }
        assertTrue(dropped.keys().isEmpty())
        val kept = androidx.lifecycle.SavedStateHandle(mapOf("provider_draft" to SpaceDraft(name = "공간")))
        assertTrue(kept === restoredOrEmpty { kept })
    }

    @Test fun requiredContractFieldsAreValidatedWithoutImplicitDefaults() {
        val proof = LocalAttachment("content://fixture/proof", "proof.pdf", "application/pdf", 12, AttachmentKind.Proof)
        val draft = SpaceDraft("공간", "주소", "10", "2", listOf(EquipmentRow("의자", "1")), "100", proof = proof, availableDates = listOf("2026-11-06"),
            description = "소개", latitude = "0", longitude = "0", buildingUseCode = "SALES", activityCodes = setOf("POPUP_STORE"), proofTypeCode = "LEASE_CONTRACT")
        (0..4).forEach { assertNull(draft.stepError(it)) }
        assertEquals("건축물 용도를 선택해 주세요", draft.copy(buildingUseCode = null).stepError(0))
        assertEquals("허용 활동을 한 개 이상 선택해 주세요", draft.copy(activityCodes = emptySet()).stepError(1))
        assertEquals("증빙 종류를 선택해 주세요", draft.copy(proofTypeCode = null).stepError(3))
    }
}

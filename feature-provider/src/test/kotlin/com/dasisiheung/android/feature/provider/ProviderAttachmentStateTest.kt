package com.dasisiheung.android.feature.provider

import androidx.lifecycle.SavedStateHandle
import java.io.ByteArrayOutputStream
import java.io.ObjectOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

// These URIs are local test fixtures, never evidence of a real provider, upload or live integration.
internal fun attachmentFixture(kind: AttachmentKind, uri: String = "content://fixture/${kind.name}") =
    LocalAttachment(uri, if (kind == AttachmentKind.Proof) "proof.pdf" else "photo.jpg",
        if (kind == AttachmentKind.Proof) "application/pdf" else "image/jpeg", 1024, kind)
internal val fixtureAttachmentReader = ProviderAttachmentReader { uri, kind -> attachmentFixture(kind, uri) }

@OptIn(ExperimentalCoroutinesApi::class)
class ProviderAttachmentStateTest {
    private val dispatcher = StandardTestDispatcher()
    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private class Reader : ProviderAttachmentReader {
        var error: Exception? = null
        var gate: CompletableDeferred<Unit>? = null
        var ignoreCancellation = false
        override suspend fun inspect(uri: String, kind: AttachmentKind): LocalAttachment {
            if (ignoreCancellation) withContext(NonCancellable) { gate?.await() } else gate?.await()
            error?.let { throw it }
            return attachmentFixture(kind, uri)
        }
    }

    private fun validDraft() = SpaceDraft(name = "공간", address = "시흥시", area = "40", capacity = "10",
        equipment = listOf(EquipmentRow("의자", "1")), pricePerDay = "30000", availableDates = listOf("2026-11-06"),
        proof = attachmentFixture(AttachmentKind.Proof), description = "소개", latitude = "37.3", longitude = "126.7",
        buildingUseCode = "SALES", activityCodes = setOf("POPUP_STORE"), proofTypeCode = "LEASE_CONTRACT")

    @Test fun pickerCancellationAndReadFailureLeaveExistingDraftIntact() = runTest(dispatcher) {
        val reader = Reader()
        val vm = ProviderViewModel(FakeProviderRepository(0), attachmentReader = reader)
        advanceUntilIdle(); vm.open(ProviderScreen.Register(3)); vm.editDraft { validDraft() }
        vm.selectAttachments(AttachmentKind.Proof, emptyList())
        assertEquals(validDraft(), vm.state.value.draft)
        reader.error = LocalAttachmentException("fixture failure")
        vm.selectAttachments(AttachmentKind.Proof, listOf("content://fixture/replacement")); advanceUntilIdle()
        assertEquals(validDraft(), vm.state.value.draft)
        assertNotNull(vm.state.value.attachmentError)
        assertFalse(vm.state.value.attachmentBusy)
    }

    @Test fun cancellingAnInFlightReadDoesNotReportFailureOrReplaceTheDraft() = runTest(dispatcher) {
        val reader = Reader().apply { gate = CompletableDeferred() }
        val vm = ProviderViewModel(FakeProviderRepository(0), attachmentReader = reader)
        advanceUntilIdle(); vm.open(ProviderScreen.Register(3)); vm.editDraft { validDraft() }
        vm.selectAttachments(AttachmentKind.Photo, listOf("content://fixture/new")); runCurrent()
        assertTrue(vm.state.value.attachmentBusy)
        vm.cancelAttachmentSelection(); advanceUntilIdle()
        assertFalse(vm.state.value.attachmentBusy)
        assertNull(vm.state.value.attachmentError)
        assertEquals(validDraft(), vm.state.value.draft)
    }

    @Test fun removalAndExitCannotBeUndoneByALateReaderResult() = runTest(dispatcher) {
        val reader = Reader().apply { gate = CompletableDeferred(); ignoreCancellation = true }
        val vm = ProviderViewModel(FakeProviderRepository(0), attachmentReader = reader)
        advanceUntilIdle(); vm.open(ProviderScreen.Register(3)); vm.editDraft { validDraft() }
        vm.selectAttachments(AttachmentKind.Proof, listOf("content://fixture/new")); runCurrent()
        vm.removeAttachment(validDraft().proof!!)
        vm.saveDraftAndExit()
        reader.gate!!.complete(Unit); advanceUntilIdle()
        assertNull(vm.state.value.draft.proof)
        assertEquals(ProviderScreen.Home, vm.state.value.screen)
        assertFalse(vm.state.value.attachmentBusy)
    }

    @Test fun mixedPhotoBatchIsAtomicAndDuplicateReselectionRepairsUnavailableReference() = runTest(dispatcher) {
        val reader = ProviderAttachmentReader { uri, kind ->
            if (uri.endsWith("bad")) throw LocalAttachmentException("fixture rejected")
            attachmentFixture(kind, uri)
        }
        val vm = ProviderViewModel(FakeProviderRepository(0), attachmentReader = reader)
        advanceUntilIdle(); vm.open(ProviderScreen.Register(3)); vm.editDraft { validDraft() }
        vm.selectAttachments(AttachmentKind.Photo, listOf("content://fixture/good", "content://fixture/bad")); advanceUntilIdle()
        assertTrue(vm.state.value.draft.photos.isEmpty())
        val old = attachmentFixture(AttachmentKind.Photo).copy(access = AttachmentAccess.Unavailable)
        vm.editDraft { it.copy(photos = listOf(old)) }
        vm.selectAttachments(AttachmentKind.Photo, listOf(old.uri, old.uri)); advanceUntilIdle()
        assertEquals(listOf(old.copy(access = AttachmentAccess.LocalSelected)), vm.state.value.draft.photos)
    }

    @Test fun restorationRequiresRecheckAndRevocationKeepsMetadataButBlocksAdvance() = runTest(dispatcher) {
        val handle = SavedStateHandle()
        val reader = Reader()
        val first = ProviderViewModel(FakeProviderRepository(0), handle, reader)
        advanceUntilIdle(); first.open(ProviderScreen.Register(3)); first.editDraft { validDraft() }; advanceUntilIdle()
        val restored = ProviderViewModel(FakeProviderRepository(0), handle, reader)
        assertEquals(AttachmentAccess.NeedsCheck, restored.state.value.draft.proof!!.access)
        restored.recheckAttachments(); advanceUntilIdle()
        assertEquals(AttachmentAccess.LocalSelected, restored.state.value.draft.proof!!.access)
        reader.error = SecurityException("fixture access revoked")
        restored.recheckAttachments(); advanceUntilIdle(); restored.nextStep()
        assertEquals(AttachmentAccess.Unavailable, restored.state.value.draft.proof!!.access)
        assertEquals(validDraft().proof!!.name, restored.state.value.draft.proof!!.name)
        assertEquals(ProviderScreen.Register(3), restored.state.value.screen)
        assertNotNull(restored.state.value.draftError)
        // Metadata remains a small serializable object even if the selected source is 20MiB.
        val bytes = ByteArrayOutputStream().apply {
            ObjectOutputStream(this).use { it.writeObject(restored.state.value.draft) }
        }.toByteArray()
        assertTrue(bytes.size < 10_000)
    }

    @Test fun finalSimulationRechecksAccessBeforeCallingRepository() = runTest(dispatcher) {
        var submits = 0
        val inner = FakeProviderRepository(0)
        val repo = object : ProviderRepository by inner {
            override suspend fun submit(draft: SpaceDraft): String { submits++; return inner.submit(draft) }
        }
        val reader = Reader().apply { error = SecurityException("fixture revoked") }
        val vm = ProviderViewModel(repo, attachmentReader = reader)
        advanceUntilIdle(); vm.open(ProviderScreen.Register(4)); vm.editDraft { validDraft() }
        vm.nextStep(); advanceUntilIdle()
        assertEquals(0, submits)
        assertFalse(vm.state.value.submitting)
        assertEquals(ProviderScreen.Register(3), vm.state.value.screen)
        assertEquals(AttachmentAccess.Unavailable, vm.state.value.draft.proof!!.access)
    }

    @Test fun cancellationDuringRecheckLeavesSelectionAndClearsBusy() = runTest(dispatcher) {
        val reader = Reader().apply { error = CancellationException("fixture cancel") }
        val vm = ProviderViewModel(FakeProviderRepository(0), attachmentReader = reader)
        advanceUntilIdle(); vm.open(ProviderScreen.Register(3)); vm.editDraft { validDraft() }
        vm.recheckAttachments(); advanceUntilIdle()
        assertEquals(validDraft(), vm.state.value.draft)
        assertFalse(vm.state.value.attachmentBusy)
        assertNull(vm.state.value.attachmentError)
    }

    @Test fun removingProofDoesNotRemoveAPhotoWithTheSameUri() = runTest(dispatcher) {
        val proof = attachmentFixture(AttachmentKind.Proof, "content://fixture/shared").copy(mimeType = "image/jpeg")
        val photo = attachmentFixture(AttachmentKind.Photo, proof.uri)
        val vm = ProviderViewModel(FakeProviderRepository(0), attachmentReader = fixtureAttachmentReader)
        advanceUntilIdle(); vm.open(ProviderScreen.Register(3))
        vm.editDraft { validDraft().copy(proof = proof, photos = listOf(photo)) }
        vm.removeAttachment(proof)
        assertNull(vm.state.value.draft.proof)
        assertEquals(listOf(photo), vm.state.value.draft.photos)
        vm.removeAttachment(photo)
        assertTrue(vm.state.value.draft.photos.isEmpty())
    }

    @Test fun backgroundFileCheckDoesNotBlockStepsThatDoNotUseAttachments() = runTest(dispatcher) {
        val reader = Reader().apply { gate = CompletableDeferred() }
        val vm = ProviderViewModel(FakeProviderRepository(0), attachmentReader = reader)
        advanceUntilIdle(); vm.open(ProviderScreen.Register(0)); vm.editDraft { validDraft() }
        vm.recheckAttachments(); runCurrent()
        assertTrue(vm.state.value.attachmentBusy)
        vm.nextStep()
        assertEquals(ProviderScreen.Register(1), vm.state.value.screen)
        vm.goToStep(ProviderViewModel.ATTACHMENT_STEP); vm.nextStep()
        assertEquals(ProviderScreen.Register(3), vm.state.value.screen)
        reader.gate!!.complete(Unit); advanceUntilIdle()
        vm.nextStep()
        assertEquals(ProviderScreen.Register(4), vm.state.value.screen)
    }

    @Test fun photosAreCappedAtTheApiLimitWithoutReadingRejectedBatches() = runTest(dispatcher) {
        var reads = 0
        val reader = ProviderAttachmentReader { uri, kind -> reads++; attachmentFixture(kind, uri) }
        val vm = ProviderViewModel(FakeProviderRepository(0), attachmentReader = reader)
        advanceUntilIdle(); vm.open(ProviderScreen.Register(3))
        val nine = (1..9).map { attachmentFixture(AttachmentKind.Photo, "content://fixture/p$it") }
        vm.editDraft { validDraft().copy(photos = nine) }
        vm.selectAttachments(AttachmentKind.Photo, listOf("content://fixture/new1", "content://fixture/new2")); advanceUntilIdle()
        assertEquals(0, reads)
        assertEquals(9, vm.state.value.draft.photos.size)
        assertNotNull(vm.state.value.attachmentError)
        // Reselecting already chosen photos does not count against the limit.
        vm.selectAttachments(AttachmentKind.Photo, listOf(nine[0].uri, "content://fixture/new1")); advanceUntilIdle()
        assertEquals(MAX_PHOTOS, vm.state.value.draft.photos.size)
        assertNull(vm.state.value.attachmentError)
    }

    @Test fun resumeRecheckReadsFilesOnlyWhenSomethingNeedsCheck() = runTest(dispatcher) {
        var reads = 0
        val reader = ProviderAttachmentReader { uri, kind -> reads++; attachmentFixture(kind, uri) }
        val vm = ProviderViewModel(FakeProviderRepository(0), attachmentReader = reader)
        advanceUntilIdle(); vm.open(ProviderScreen.Register(3))
        vm.editDraft { validDraft().copy(photos = listOf(attachmentFixture(AttachmentKind.Photo))) }
        vm.recheckAttachments(onlyIfNeeded = true); advanceUntilIdle()
        assertEquals(0, reads)
        assertFalse(vm.state.value.attachmentBusy)
        vm.editDraft { it.copy(photos = it.photos.map { p -> p.copy(access = AttachmentAccess.NeedsCheck) }) }
        vm.recheckAttachments(onlyIfNeeded = true); advanceUntilIdle()
        assertEquals(2, reads)
        assertEquals(AttachmentAccess.LocalSelected, vm.state.value.draft.photos.single().access)
        vm.recheckAttachments(); advanceUntilIdle()
        assertEquals(4, reads) // Explicit retry still re-reads every file.
    }

    @Test fun previewRefreshTokenChangesOnlyForReselectedOrRecheckedPhotos() = runTest(dispatcher) {
        val vm = ProviderViewModel(FakeProviderRepository(0), attachmentReader = fixtureAttachmentReader); advanceUntilIdle()
        vm.open(ProviderScreen.Register()); vm.goToStep(3)
        val a = "content://fixture/a"; val b = "content://fixture/b"
        vm.selectAttachments(AttachmentKind.Photo, listOf(a)); advanceUntilIdle()
        val afterA = vm.state.value.previewTokens.getValue(a)
        vm.selectAttachments(AttachmentKind.Photo, listOf(b)); advanceUntilIdle()
        vm.selectAttachments(AttachmentKind.Proof, listOf("content://fixture/proof")); advanceUntilIdle()
        assertEquals("adding another file leaves A's thumbnail alone", afterA, vm.state.value.previewTokens.getValue(a))
        val beforeReselect = vm.state.value.previewTokens.getValue(b)
        vm.selectAttachments(AttachmentKind.Photo, listOf(a)); advanceUntilIdle() // equal metadata, maybe new bytes
        assertTrue(vm.state.value.previewTokens.getValue(a) != afterA)
        assertEquals(beforeReselect, vm.state.value.previewTokens.getValue(b))
        val beforeRecheck = vm.state.value.previewTokens
        vm.recheckAttachments(); advanceUntilIdle()
        assertTrue(listOf(a, b).all { vm.state.value.previewTokens.getValue(it) != beforeRecheck.getValue(it) })
        vm.removeAttachment(vm.state.value.draft.photos.first { it.uri == a })
        assertEquals(setOf(b), vm.state.value.previewTokens.keys)
    }

    @Test fun proofSelectionRefreshesOnlyAPhotoSharingItsUri() = runTest(dispatcher) {
        val vm = ProviderViewModel(FakeProviderRepository(0), attachmentReader = fixtureAttachmentReader); advanceUntilIdle()
        vm.open(ProviderScreen.Register()); vm.goToStep(3)
        val x = "content://fixture/x"; val y = "content://fixture/y"
        vm.selectAttachments(AttachmentKind.Photo, listOf(x, y)); advanceUntilIdle()
        val before = vm.state.value.previewTokens
        vm.selectAttachments(AttachmentKind.Proof, listOf("content://fixture/unrelated")); advanceUntilIdle()
        assertEquals("unrelated proof leaves every photo token alone", before, vm.state.value.previewTokens)
        vm.selectAttachments(AttachmentKind.Proof, listOf(x)); advanceUntilIdle() // same JPEG used in both roles
        assertTrue(vm.state.value.previewTokens.getValue(x) != before.getValue(x))
        assertEquals(before.getValue(y), vm.state.value.previewTokens.getValue(y))
        assertEquals(setOf(x, y), vm.state.value.previewTokens.keys)
    }

    @Test fun previewTokensAreClearedOnlyWhenASubmissionResetsTheDraft() = runTest(dispatcher) {
        val inner = FakeProviderRepository(0)
        var fail = true
        val repo = object : ProviderRepository by inner {
            override suspend fun submit(draft: SpaceDraft): String { if (fail) error("fixture failure"); return inner.submit(draft) }
        }
        val vm = ProviderViewModel(repo, attachmentReader = fixtureAttachmentReader); advanceUntilIdle()
        vm.open(ProviderScreen.Register(3)); vm.editDraft { validDraft() }
        vm.selectAttachments(AttachmentKind.Photo, listOf("content://fixture/a")); advanceUntilIdle()
        vm.saveDraftAndExit(); vm.open(ProviderScreen.Register(4))
        assertEquals("leaving registration keeps tokens", setOf("content://fixture/a"), vm.state.value.previewTokens.keys)
        vm.nextStep(); advanceUntilIdle()
        assertEquals("failed submission keeps tokens", setOf("content://fixture/a"), vm.state.value.previewTokens.keys)
        fail = false; vm.nextStep(); advanceUntilIdle()
        assertEquals(listOf(ProviderScreen.Home), vm.state.value.stack)
        assertEquals(SpaceDraft(), vm.state.value.draft)
        assertTrue(vm.state.value.previewTokens.isEmpty())
        vm.open(ProviderScreen.Register()); assertTrue(vm.state.value.previewTokens.isEmpty())
    }
}

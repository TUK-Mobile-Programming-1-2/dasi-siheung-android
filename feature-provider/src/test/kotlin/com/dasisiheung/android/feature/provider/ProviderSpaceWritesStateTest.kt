package com.dasisiheung.android.feature.provider

import androidx.lifecycle.SavedStateHandle
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.Assert.*

/** State-machine tests with explicit local fixtures; these never contact the deployed backend. */
@OptIn(ExperimentalCoroutinesApi::class)
class ProviderSpaceWritesStateTest {
    private val dispatcher = StandardTestDispatcher()
    @Before fun before() = Dispatchers.setMain(dispatcher)
    @After fun after() = Dispatchers.resetMain()

    private fun draft() = SpaceDraft(name = "공간", address = "시흥시", description = "소개", latitude = "0", longitude = "-180",
        area = "33.06", pricePerDay = "0", buildingUseCode = "SALES", activityCodes = setOf("POPUP_STORE"),
        proofTypeCode = "LEASE_CONTRACT", proof = attachmentFixture(AttachmentKind.Proof), photos = listOf(attachmentFixture(AttachmentKind.Photo)),
        availableDates = listOf("2026-11-06", "2026-11-08"))

    private class Spy(val inner: FakeProviderRepository = FakeProviderRepository(0)) : ProviderRepository by inner {
        override val serverBacked = true // The synthetic fixture uses the remote-result state rules.
        val ended = MutableSharedFlow<Unit>()
        override val sessionEnded = ended
        var creates = 0; var proofUploads = 0; var photoUploads = 0; var updates = 0; var calendars = 0; var pauses = 0
        var createFailure: Exception? = null; var photoFailure: Exception? = null
        var gate: CompletableDeferred<Unit>? = null
        var detailGate: CompletableDeferred<Unit>? = null
        val order = mutableListOf<String>()
        override suspend fun submit(draft: SpaceDraft): String {
            creates++; order += "create"; gate?.await(); createFailure?.let { throw it }; return inner.submit(draft)
        }
        override suspend fun addProof(id: String, typeCode: String, file: LocalAttachment, open: (LocalAttachment) -> java.io.InputStream): ServerProof {
            proofUploads++; order += "proof"; return inner.addProof(id, typeCode, file, open)
        }
        override suspend fun addPhotos(id: String, files: List<LocalAttachment>, open: (LocalAttachment) -> java.io.InputStream): List<ServerPhoto> {
            photoUploads++; order += "photos"; photoFailure?.let { throw it }; return inner.addPhotos(id, files, open)
        }
        override suspend fun space(id: String): SpaceDetail {
            val result = inner.space(id)
            withContext(NonCancellable) { detailGate?.await() }
            return result
        }
        override suspend fun update(id: String, draft: SpaceDraft, sendDates: Boolean) { updates++; inner.update(id, draft, sendDates) }
        override suspend fun changeAvailableDates(id: String, dates: List<String>) { calendars++; inner.changeAvailableDates(id, dates) }
        override suspend fun pause(id: String) { pauses++; gate?.await(); inner.pause(id) }
    }

    private fun form(repo: Spy, saved: SavedStateHandle = SavedStateHandle()) =
        ProviderViewModel(repo, saved, fixtureAttachmentReader).apply { open(ProviderScreen.Register(4)); editDraft { draft() } }

    @Test fun successfulRegistrationCreatesOnceThenUploadsProofAndPhotos() = runTest(dispatcher) {
        val repo = Spy(); val vm = form(repo); advanceUntilIdle()
        vm.nextStep(); vm.nextStep(); advanceUntilIdle()
        assertEquals(listOf("create", "proof", "photos"), repo.order)
        assertEquals(1, repo.creates)
        assertEquals(ProviderScreen.Home, vm.state.value.screen)
        assertEquals(SpaceDraft(), vm.state.value.draft)
        assertTrue(vm.state.value.toast!!.contains("저장"))
        assertFalse(vm.state.value.toast!!.contains("모의"))
    }

    @Test fun refusedPhotosRetryOnlyRemainingFilesWithoutAnotherSpaceOrProof() = runTest(dispatcher) {
        val repo = Spy().apply { photoFailure = SpaceRefusedException("저장소를 확인해 주세요") }
        val vm = form(repo); advanceUntilIdle(); vm.nextStep(); advanceUntilIdle()
        assertEquals("s3", vm.state.value.draft.spaceId)
        assertNull(vm.state.value.draft.proof)
        assertEquals(1, vm.state.value.draft.photos.size)
        assertFalse(vm.state.value.draft.outcomeUnknown)
        repo.photoFailure = null; vm.nextStep(); advanceUntilIdle()
        assertEquals(1, repo.creates); assertEquals(1, repo.proofUploads); assertEquals(2, repo.photoUploads)
        assertEquals(ProviderScreen.Home, vm.state.value.screen)
    }

    @Test fun lostCreateAnswerBlocksReplayAcrossSavedStateRestoration() = runTest(dispatcher) {
        val repo = Spy().apply { createFailure = DecisionOutcomeUnknownException("확인 필요") }
        val saved = SavedStateHandle(); val vm = form(repo, saved); advanceUntilIdle()
        vm.nextStep(); advanceUntilIdle()
        assertTrue(vm.state.value.draft.outcomeUnknown)
        vm.nextStep(); advanceUntilIdle(); assertEquals(1, repo.creates)
        val restored = ProviderViewModel(repo, SavedStateHandle(saved.keys().associateWith { saved.get<Any?>(it) }), fixtureAttachmentReader)
        advanceUntilIdle(); restored.recheckAttachments(); advanceUntilIdle()
        restored.goToStep(4); restored.nextStep(); advanceUntilIdle()
        assertEquals(1, repo.creates)
        assertNotNull(restored.state.value.draftError)
    }

    @Test fun lostUploadAnswerDoesNotUploadTheSameFileAgain() = runTest(dispatcher) {
        val repo = Spy().apply { photoFailure = DecisionOutcomeUnknownException("확인 필요") }
        val vm = form(repo); advanceUntilIdle(); vm.nextStep(); advanceUntilIdle()
        assertTrue(vm.state.value.draft.outcomeUnknown)
        vm.nextStep(); advanceUntilIdle()
        assertEquals(1, repo.creates); assertEquals(1, repo.proofUploads); assertEquals(1, repo.photoUploads)
    }

    @Test fun cancelledCreateRetainsTheConservativeUnknownMarker() = runTest(dispatcher) {
        val repo = Spy().apply { createFailure = CancellationException() }
        val vm = form(repo); advanceUntilIdle(); vm.nextStep(); advanceUntilIdle()
        assertTrue(vm.state.value.draft.outcomeUnknown)
        assertFalse(vm.state.value.submitting); assertNull(vm.state.value.toast)
        vm.nextStep(); advanceUntilIdle(); assertEquals(1, repo.creates)
    }

    @Test fun definiteValidationRefusalKeepsFormAndCanBeExplicitlyRetried() = runTest(dispatcher) {
        val repo = Spy().apply { createFailure = SpaceRefusedException("주소를 확인해 주세요") }
        val vm = form(repo); advanceUntilIdle(); vm.nextStep(); advanceUntilIdle()
        assertEquals(draft(), vm.state.value.draft)
        assertFalse(vm.state.value.draft.outcomeUnknown)
        repo.createFailure = null; vm.nextStep(); advanceUntilIdle()
        assertEquals(2, repo.creates); assertEquals(ProviderScreen.Home, vm.state.value.screen)
    }

    @Test fun editingKeepsAnIrregularCalendarAndUpdatesTheExistingSpace() = runTest(dispatcher) {
        val repo = Spy()
        repo.inner.details["s1"] = SpaceDetail(SpaceStatus.Published, draft().copy(spaceId = "s1", proof = null, photos = emptyList()), emptyList(), emptyList())
        val vm = ProviderViewModel(repo); advanceUntilIdle(); vm.editSpace("s1"); advanceUntilIdle()
        assertEquals(listOf("2026-11-06", "2026-11-08"), vm.state.value.draft.availableDates)
        vm.editDraft { it.copy(description = "수정 소개") }; vm.goToStep(4); vm.nextStep(); advanceUntilIdle()
        assertEquals(1, repo.updates); assertEquals(0, repo.creates); assertEquals(0, repo.calendars)
        assertEquals(listOf("2026-11-06", "2026-11-08"), repo.inner.space("s1").draft.availableDates)
    }

    @Test fun changingOnlyTheCalendarUsesTheDedicatedEndpointAndCanClearIt() = runTest(dispatcher) {
        val repo = Spy()
        val vm = ProviderViewModel(repo); advanceUntilIdle(); vm.editSpace("s1"); advanceUntilIdle()
        vm.editDraft { it.copy(availableDates = emptyList()) }; vm.goToStep(4); vm.nextStep(); advanceUntilIdle()
        assertEquals(0, repo.updates); assertEquals(1, repo.calendars); assertEquals(0, repo.creates)
        assertTrue(repo.inner.space("s1").draft.availableDates.isEmpty())
    }

    @Test fun cancelledDetailCannotOverwriteTheUsersLaterNavigation() = runTest(dispatcher) {
        val repo = Spy().apply { detailGate = CompletableDeferred() }
        val vm = ProviderViewModel(repo); advanceUntilIdle(); vm.editSpace("s1"); runCurrent()
        assertTrue(vm.state.value.detailLoading)
        vm.back(); vm.onBottomTab(ProviderTab.Requests, null)
        repo.detailGate!!.complete(Unit); advanceUntilIdle()
        assertEquals(ProviderScreen.Requests(), vm.state.value.screen)
        assertEquals(SpaceDraft(), vm.state.value.draft)
    }

    @Test fun duplicateLifecycleConfirmationSendsOnlyOneCommand() = runTest(dispatcher) {
        val repo = Spy().apply { gate = CompletableDeferred() }
        val vm = ProviderViewModel(repo); advanceUntilIdle()
        vm.askSpaceAction("s1", SpaceAction.Pause); vm.confirmSpaceAction(); vm.confirmSpaceAction(); runCurrent()
        vm.askSpaceAction("s1", SpaceAction.Pause); vm.confirmSpaceAction()
        assertTrue(vm.state.value.submitting)
        repo.gate!!.complete(Unit); advanceUntilIdle()
        assertEquals(1, repo.pauses)
        assertEquals(SpaceStatus.Paused, vm.state.value.spaces.first { it.id == "s1" }.status)
        vm.askSpaceAction("s1", SpaceAction.Pause)
        assertNull(vm.state.value.spaceConfirmation)
    }

    @Test fun accountEndClearsDraftAndOldCallbacksCannotEditIt() = runTest(dispatcher) {
        val repo = Spy(); val saved = SavedStateHandle(); val vm = form(repo, saved); advanceUntilIdle()
        repo.ended.emit(Unit); advanceUntilIdle()
        assertEquals(SpaceDraft(), vm.state.value.draft); assertTrue(saved.keys().isEmpty())
        vm.editDraft { draft() }; vm.nextStep(); advanceUntilIdle()
        assertEquals(SpaceDraft(), vm.state.value.draft); assertEquals(0, repo.creates)
    }

    @Test fun accountEndDuringCreateDoesNotRepopulateSavedStateFromCleanup() = runTest(dispatcher) {
        val repo = Spy().apply { gate = CompletableDeferred() }
        val saved = SavedStateHandle(); val vm = form(repo, saved); advanceUntilIdle()
        vm.nextStep(); runCurrent(); assertTrue(vm.state.value.submitting)
        repo.ended.emit(Unit); advanceUntilIdle()
        repo.gate!!.complete(Unit); advanceUntilIdle()
        assertEquals(SpaceDraft(), vm.state.value.draft)
        assertTrue(saved.keys().isEmpty())
        assertTrue(vm.state.value.spaces.isEmpty())
        assertEquals(0, repo.proofUploads); assertEquals(0, repo.photoUploads)
    }

    @Test fun coordinatesUsePlainFiniteDecimalsAndAcceptZeroAndBothBoundaries() {
        for ((text, max) in listOf("0" to 90.0, "-90" to 90.0, "90" to 90.0, "-180" to 180.0, "180" to 180.0)) assertNotNull(text, coordinateOf(text, max))
        for (text in listOf("", "NaN", "Infinity", "1,5", "1e2", "181", "-181", "37.1x")) assertNull(text, coordinateOf(text, 180.0))
        assertEquals("0.0000001", coordinateText(0.0000001))
    }

    @Test fun invalidDatesAndSchemaLimitsNeverPassFinalValidation() {
        assertNotNull(draft().copy(availableDates = listOf("2026-02-30")).stepError(2))
        assertNotNull(draft().copy(description = "x".repeat(MAX_SPACE_DESCRIPTION + 1)).stepError(0))
        assertNotNull(draft().copy(rules = "x".repeat(MAX_SPACE_RULES + 1)).stepError(2))
        assertEquals(367, datesBetween(LocalDate.of(2026,1,1), LocalDate.of(2027,1,2)).size)
    }

    @Test fun leavingAnEditDoesNotLeakIntoANewRegistration() = runTest(dispatcher) {
        val repo = Spy(); val vm = ProviderViewModel(repo, SavedStateHandle(), fixtureAttachmentReader); advanceUntilIdle()
        vm.editSpace("s1"); advanceUntilIdle()
        assertEquals("s1", vm.state.value.draft.spaceId)
        vm.back(); advanceUntilIdle()
        assertEquals(ProviderScreen.Home, vm.state.value.screen)
        assertNull(vm.state.value.draft.spaceId)
        vm.open(ProviderScreen.Register(4)); vm.editDraft { draft() }; advanceUntilIdle()
        vm.nextStep(); advanceUntilIdle()
        assertEquals(1, repo.creates) // a new registration really creates; it must not upload into s1
    }

    @Test fun anEditReturnsTheNewSpaceDraftItInterrupted() = runTest(dispatcher) {
        val repo = Spy(); val vm = ProviderViewModel(repo); advanceUntilIdle()
        vm.open(ProviderScreen.Register()); vm.editDraft { it.copy(name = "작성 중") }; vm.saveDraftAndExit()
        vm.editSpace("s1"); advanceUntilIdle()
        assertNotEquals("작성 중", vm.state.value.draft.name)
        vm.back(); advanceUntilIdle()
        assertEquals("작성 중", vm.state.value.draft.name)
    }

    @Test fun anInterruptedDraftSurvivesProcessDeathDuringAnEdit() = runTest(dispatcher) {
        val repo = Spy(); val saved = SavedStateHandle(); val vm = ProviderViewModel(repo, saved); advanceUntilIdle()
        vm.open(ProviderScreen.Register()); vm.editDraft { it.copy(name = "작성 중") }; vm.saveDraftAndExit()
        vm.editSpace("s1"); advanceUntilIdle()
        val restored = ProviderViewModel(repo, SavedStateHandle(saved.keys().associateWith { saved.get<Any?>(it) })); advanceUntilIdle()
        assertTrue(restored.state.value.editing)
        assertNotNull(restored.state.value.detail) // the saved-file rows are read again
        restored.saveDraftAndExit(); advanceUntilIdle()
        assertEquals("작성 중", restored.state.value.draft.name)
        assertNull(restored.state.value.draft.spaceId)
    }

    @Test fun aFinishedEditAlsoReturnsTheInterruptedDraft() = runTest(dispatcher) {
        val repo = Spy(); val vm = ProviderViewModel(repo); advanceUntilIdle()
        vm.open(ProviderScreen.Register()); vm.editDraft { it.copy(name = "작성 중") }; vm.saveDraftAndExit()
        vm.editSpace("s1"); advanceUntilIdle()
        vm.editDraft { it.copy(description = "수정") }; vm.goToStep(4); vm.nextStep(); advanceUntilIdle()
        assertEquals(1, repo.updates)
        assertEquals("작성 중", vm.state.value.draft.name)
        assertFalse(vm.state.value.editing); assertNull(vm.state.value.detail)
    }

    @Test fun aLostCreateAnswerIsOnlyResentAfterTheUserSaysSo() = runTest(dispatcher) {
        val repo = Spy().apply { createFailure = DecisionOutcomeUnknownException("확인 필요") }
        val vm = form(repo); advanceUntilIdle(); vm.nextStep(); advanceUntilIdle()
        assertTrue(vm.state.value.draft.outcomeUnknown)
        repo.createFailure = null
        vm.nextStep(); advanceUntilIdle(); assertEquals(1, repo.creates) // no tap of the primary button resends it
        vm.retryAfterUnknownOutcome(); assertEquals(1, repo.creates) // deciding is not sending
        vm.nextStep(); advanceUntilIdle()
        assertEquals(2, repo.creates); assertEquals(ProviderScreen.Home, vm.state.value.screen)
    }

    @Test fun aLostCreateAnswerCanBeResolvedAsLandedWithoutSendingAnything() = runTest(dispatcher) {
        val repo = Spy().apply { createFailure = DecisionOutcomeUnknownException("확인 필요") }
        val vm = form(repo); advanceUntilIdle(); vm.nextStep(); advanceUntilIdle()
        vm.discardAfterUnknownOutcome(); advanceUntilIdle()
        assertEquals(1, repo.creates); assertEquals(SpaceDraft(), vm.state.value.draft); assertEquals(ProviderScreen.Home, vm.state.value.screen)
        vm.open(ProviderScreen.Register()); assertEquals(ProviderScreen.Register(0), vm.state.value.screen) // the form is free again
    }

    @Test fun aFormWithAnUnknownOutcomeReopensWhereItCanBeResolved() = runTest(dispatcher) {
        val repo = Spy().apply { createFailure = DecisionOutcomeUnknownException("확인 필요") }
        val vm = form(repo); advanceUntilIdle(); vm.nextStep(); advanceUntilIdle()
        vm.saveDraftAndExit(); vm.open(ProviderScreen.Register())
        assertEquals(ProviderScreen.Register(ProviderViewModel.LAST_STEP), vm.state.value.screen)
    }

    private val a = attachmentFixture(AttachmentKind.Photo, "content://fixture/a")
    private val b = attachmentFixture(AttachmentKind.Photo, "content://fixture/b")

    @Test fun photosGoOneRequestEachAndALandedOneIsNotOfferedAgain() = runTest(dispatcher) {
        var calls = 0
        val repo = object : ProviderRepository by Spy() {
            override val serverBacked = true
            val sent = ArrayList<List<LocalAttachment>>()
            override suspend fun addPhotos(id: String, files: List<LocalAttachment>, open: (LocalAttachment) -> java.io.InputStream): List<ServerPhoto> {
                sent += files
                if (++calls == 2) throw SpaceRefusedException("용량을 확인해 주세요")
                return listOf(ServerPhoto("p$calls", calls - 1))
            }
        }
        val vm = ProviderViewModel(repo, SavedStateHandle(), fixtureAttachmentReader); advanceUntilIdle()
        vm.open(ProviderScreen.Register(4)); vm.editDraft { draft().copy(photos = listOf(a, b)) }; advanceUntilIdle()
        vm.nextStep(); advanceUntilIdle()
        assertEquals(listOf(listOf(a), listOf(b)), repo.sent)
        assertEquals(listOf(b), vm.state.value.draft.photos)
        assertEquals(listOf(ServerPhoto("p1", 0)), vm.state.value.detail?.photos)
        assertNull(vm.state.value.uploadProgress); assertFalse(vm.state.value.submitting)
    }

    private class Files(val inner: FakeProviderRepository = FakeProviderRepository(0)) : ProviderRepository by inner {
        override val serverBacked = true
        var deletes = 0; var proofReads = 0; var refuse: Exception? = null; var proofReadFailure: Exception? = null
        var spaceFailure: Exception? = null; var spaceGate: CompletableDeferred<Unit>? = null
        var orders = ArrayList<List<String>>(); var gate: CompletableDeferred<Unit>? = null
        override suspend fun deletePhoto(id: String, photoId: String) { deletes++; gate?.await(); refuse?.let { throw it }; inner.deletePhoto(id, photoId) }
        override suspend fun deleteProof(id: String, proofId: String) { deletes++; refuse?.let { throw it }; inner.deleteProof(id, proofId) }
        override suspend fun proofs(id: String): List<ServerProof> { proofReads++; proofReadFailure?.let { throw it }; return inner.proofs(id) }
        override suspend fun space(id: String): SpaceDetail {
            spaceGate?.await()
            spaceFailure?.let { throw it }
            return inner.space(id)
        }
        override suspend fun reorderPhotos(id: String, photoIds: List<String>): List<ServerPhoto> {
            orders.add(photoIds)
            val result = inner.reorderPhotos(id, photoIds) // applied on the server even when the answer is lost
            refuse?.let { throw it }
            return result
        }
    }

    @Test fun savedFilesCanBeDeletedAfterConfirmingOnceAndTheListIsReadAgain() = runTest(dispatcher) {
        val repo = Files(); val vm = ProviderViewModel(repo); advanceUntilIdle(); vm.editSpace("s1"); advanceUntilIdle()
        val proof = vm.state.value.detail!!.proofs.single().id
        vm.askDeleteFile(ServerFileKind.Proof, proof); assertEquals(0, repo.deletes)
        vm.confirmDeleteFile(); vm.confirmDeleteFile(); advanceUntilIdle()
        assertEquals(1, repo.deletes); assertEquals(1, repo.proofReads) // GET proofs is the source of the new rows
        assertTrue(vm.state.value.detail!!.proofs.isEmpty())
        val photo = vm.state.value.detail!!.photos.first().id
        vm.askDeleteFile(ServerFileKind.Photo, photo); vm.cancelDeleteFile(); vm.confirmDeleteFile(); advanceUntilIdle()
        assertEquals(1, repo.deletes) // cancelled: nothing sent
        vm.askDeleteFile(ServerFileKind.Photo, photo); vm.confirmDeleteFile(); advanceUntilIdle()
        assertEquals(2, repo.deletes); assertEquals(1, vm.state.value.detail!!.photos.size)
    }

    @Test fun anAnsweredProofDeleteStaysDeletedWhenTheReReadFails() = runTest(dispatcher) {
        val repo = Files().apply { proofReadFailure = java.io.IOException("offline") }
        val vm = ProviderViewModel(repo); advanceUntilIdle(); vm.editSpace("s1"); advanceUntilIdle()
        vm.askDeleteFile(ServerFileKind.Proof, vm.state.value.detail!!.proofs.single().id); vm.confirmDeleteFile(); advanceUntilIdle()
        assertTrue(vm.state.value.detail!!.proofs.isEmpty()); assertEquals(1, repo.deletes)
    }

    @Test fun movingAPhotoSendsTheWholeOrderAndEdgesSendNothing() = runTest(dispatcher) {
        val repo = Files(); val vm = ProviderViewModel(repo); advanceUntilIdle(); vm.editSpace("s1"); advanceUntilIdle()
        val (first, second) = vm.state.value.detail!!.photos.map { it.id }
        vm.movePhoto(first, -1); vm.movePhoto(second, 1); advanceUntilIdle()
        assertTrue(repo.orders.isEmpty())
        vm.movePhoto(second, -1); advanceUntilIdle()
        assertEquals(listOf(listOf(second, first)), repo.orders)
        assertEquals(listOf(second, first), vm.state.value.detail!!.photos.map { it.id })
    }

    @Test fun aRefusedOrLostFileChangeReReadsAndIsNotResent() = runTest(dispatcher) {
        val repo = Files().apply { refuse = DecisionOutcomeUnknownException("확인 필요") }
        val vm = ProviderViewModel(repo); advanceUntilIdle(); vm.editSpace("s1"); advanceUntilIdle()
        val (first, second) = vm.state.value.detail!!.photos.map { it.id }
        vm.movePhoto(second, -1); advanceUntilIdle()
        assertEquals(1, repo.orders.size) // not resent
        assertEquals(listOf(second, first), vm.state.value.detail!!.photos.map { it.id }) // what the server holds, read again
        assertEquals("확인 필요", vm.state.value.toast); assertFalse(vm.state.value.submitting)
    }

    @Test fun fileChangesAreSerializedWithEverythingElse() = runTest(dispatcher) {
        val repo = Files().apply { gate = CompletableDeferred() }
        val vm = ProviderViewModel(repo); advanceUntilIdle(); vm.editSpace("s1"); advanceUntilIdle()
        val (first, second) = vm.state.value.detail!!.photos.map { it.id }
        vm.askDeleteFile(ServerFileKind.Photo, first); vm.confirmDeleteFile(); runCurrent()
        assertTrue(vm.state.value.submitting)
        vm.movePhoto(second, -1); vm.askDeleteFile(ServerFileKind.Photo, second); vm.confirmDeleteFile(); runCurrent()
        assertEquals(1, repo.deletes); assertTrue(repo.orders.isEmpty()); assertTrue(vm.back())
        repo.gate!!.complete(Unit); advanceUntilIdle()
        assertEquals(1, repo.deletes)
    }

    @Test fun leavingAnEditAfterAFileChangeReadsTheListAgain() = runTest(dispatcher) {
        var reads = 0
        val inner = Files()
        val repo = object : ProviderRepository by inner {
            override suspend fun spaces(): List<Space> { reads++; return inner.spaces() }
        }
        val vm = ProviderViewModel(repo); advanceUntilIdle(); vm.editSpace("s1"); advanceUntilIdle()
        val before = reads
        vm.back(); advanceUntilIdle(); assertEquals(before, reads) // nothing changed, nothing re-read
        vm.editSpace("s1"); advanceUntilIdle()
        vm.askDeleteFile(ServerFileKind.Photo, vm.state.value.detail!!.photos.first().id); vm.confirmDeleteFile(); advanceUntilIdle()
        vm.back(); advanceUntilIdle()
        assertEquals(before + 1, reads)
    }

    @Test fun resubmitIsOfferedFromReviewOutcomesEvenWithoutAComment() {
        val allowed = SpaceStatus.entries.filter { SpaceAction.Resubmit.allowedFrom(it) }
        assertEquals(listOf(SpaceStatus.RevisionRequested, SpaceStatus.OnHold), allowed)
        assertEquals(listOf(SpaceStatus.Published), SpaceStatus.entries.filter { SpaceAction.Pause.allowedFrom(it) })
        assertEquals(listOf(SpaceStatus.Paused), SpaceStatus.entries.filter { SpaceAction.Resume.allowedFrom(it) })
        for (action in SpaceAction.entries) assertFalse(action.allowedFrom(null)) // an unknown server status offers nothing
    }

    @Test fun aNewRegistrationNeedsDatesButAnEditMayCloseTheCalendar() {
        assertNotNull(draft().copy(availableDates = emptyList()).stepError(2))
        assertNull(draft().copy(availableDates = emptyList(), spaceId = "s1").stepError(2))
    }

    /** The list is how the user finds out whether it landed, so it must be fresh by the time they are asked. */
    @Test fun aLostAnswerReadsTheListAgainAndARefusalDoesNot() = runTest(dispatcher) {
        var reads = 0
        val spy = Spy().apply { createFailure = DecisionOutcomeUnknownException("확인 필요") }
        val repo = object : ProviderRepository by spy {
            override suspend fun spaces(): List<Space> { reads++; return spy.spaces() }
        }
        val vm = ProviderViewModel(repo, SavedStateHandle(), fixtureAttachmentReader); advanceUntilIdle()
        vm.open(ProviderScreen.Register(4)); vm.editDraft { draft() }; advanceUntilIdle()
        val before = reads
        vm.nextStep(); advanceUntilIdle()
        assertEquals(before + 1, reads)
        vm.discardAfterUnknownOutcome(); advanceUntilIdle()
        val settled = reads
        vm.open(ProviderScreen.Register(4)); vm.editDraft { draft() }; advanceUntilIdle()
        spy.createFailure = SpaceRefusedException("주소를 확인해 주세요")
        vm.nextStep(); advanceUntilIdle()
        assertEquals(settled, reads)
    }

    @Test fun deletePhotoAccessDenialClearsProtectedEditAndShowsRootError() = runTest(dispatcher) {
        val repo = Files().apply { refuse = ProviderAccessException("접근 권한이 없습니다") }
        val vm = ProviderViewModel(repo); advanceUntilIdle()
        vm.editDraft { draft().copy(name = "parked user draft") }
        vm.editSpace("s1"); advanceUntilIdle()
        assertTrue(vm.state.value.editing); assertNotNull(vm.state.value.detail)
        val photo = vm.state.value.detail!!.photos.first().id
        vm.askDeleteFile(ServerFileKind.Photo, photo)
        vm.confirmDeleteFile(); advanceUntilIdle()
        assertEquals(ProviderScreen.Home, vm.state.value.screen)
        assertEquals("접근 권한이 없습니다", vm.state.value.error)
        assertFalse(vm.state.value.editing)
        assertNull(vm.state.value.detail)
        assertNull(vm.state.value.draft.spaceId)
        assertEquals("parked user draft", vm.state.value.draft.name)
        assertFalse(vm.state.value.submitting)
        assertNull(vm.state.value.fileDeletion)
    }

    @Test fun deleteProofAccessDenialClearsProtectedEditAndShowsRootError() = runTest(dispatcher) {
        val repo = Files().apply { refuse = ProviderAccessException("접근 권한이 없습니다") }
        val vm = ProviderViewModel(repo); advanceUntilIdle()
        vm.editDraft { draft().copy(name = "parked user draft") }
        vm.editSpace("s1"); advanceUntilIdle()
        val proof = vm.state.value.detail!!.proofs.single().id
        vm.askDeleteFile(ServerFileKind.Proof, proof)
        vm.confirmDeleteFile(); advanceUntilIdle()
        assertEquals(ProviderScreen.Home, vm.state.value.screen)
        assertEquals("접근 권한이 없습니다", vm.state.value.error)
        assertFalse(vm.state.value.editing)
        assertNull(vm.state.value.detail)
        assertNull(vm.state.value.draft.spaceId)
        assertEquals("parked user draft", vm.state.value.draft.name)
        assertFalse(vm.state.value.submitting)
        assertNull(vm.state.value.fileDeletion)
    }

    @Test fun reorderPhotosAccessDenialClearsProtectedEditAndShowsRootError() = runTest(dispatcher) {
        val repo = Files().apply { refuse = ProviderAccessException("접근 권한이 없습니다") }
        val vm = ProviderViewModel(repo); advanceUntilIdle()
        vm.editDraft { draft().copy(name = "parked user draft") }
        vm.editSpace("s1"); advanceUntilIdle()
        val (_, second) = vm.state.value.detail!!.photos.map { it.id }
        vm.movePhoto(second, -1); advanceUntilIdle()
        assertEquals(ProviderScreen.Home, vm.state.value.screen)
        assertEquals("접근 권한이 없습니다", vm.state.value.error)
        assertFalse(vm.state.value.editing)
        assertNull(vm.state.value.detail)
        assertNull(vm.state.value.draft.spaceId)
        assertEquals("parked user draft", vm.state.value.draft.name)
        assertFalse(vm.state.value.submitting)
    }

    @Test fun deleteProofSuccessFollowedByForbiddenProofsReadClearsProtectedEdit() = runTest(dispatcher) {
        val repo = Files().apply { proofReadFailure = ProviderAccessException("증빙 목록 조회 권한이 없습니다") }
        val vm = ProviderViewModel(repo); advanceUntilIdle()
        vm.editDraft { draft().copy(name = "parked user draft") }
        vm.editSpace("s1"); advanceUntilIdle()
        val proof = vm.state.value.detail!!.proofs.single().id
        vm.askDeleteFile(ServerFileKind.Proof, proof)
        vm.confirmDeleteFile(); advanceUntilIdle()
        assertEquals(1, repo.deletes)
        assertEquals(ProviderScreen.Home, vm.state.value.screen)
        assertEquals("증빙 목록 조회 권한이 없습니다", vm.state.value.error)
        assertFalse(vm.state.value.editing)
        assertNull(vm.state.value.detail)
        assertNull(vm.state.value.draft.spaceId)
        assertEquals("parked user draft", vm.state.value.draft.name)
        assertFalse(vm.state.value.submitting)
    }

    @Test fun lostReorderOutcomeFollowedByForbiddenDetailReadBackClearsProtectedEdit() = runTest(dispatcher) {
        val repo = Files().apply {
            refuse = DecisionOutcomeUnknownException("확인 필요")
        }
        val vm = ProviderViewModel(repo); advanceUntilIdle()
        vm.editDraft { draft().copy(name = "parked user draft") }
        vm.editSpace("s1"); advanceUntilIdle()
        repo.spaceFailure = ProviderAccessException("공간 접근 권한이 없습니다")
        val (_, second) = vm.state.value.detail!!.photos.map { it.id }
        vm.movePhoto(second, -1); advanceUntilIdle()
        assertEquals(ProviderScreen.Home, vm.state.value.screen)
        assertEquals("공간 접근 권한이 없습니다", vm.state.value.error)
        assertFalse(vm.state.value.editing)
        assertNull(vm.state.value.detail)
        assertNull(vm.state.value.draft.spaceId)
        assertEquals("parked user draft", vm.state.value.draft.name)
        assertFalse(vm.state.value.submitting)
    }

    @Test fun delayedDetailReadCannotResurrectEditAfterAccessDenialOrClose() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val repo = Files().apply { spaceGate = gate }
        val vm = ProviderViewModel(repo); advanceUntilIdle()
        vm.editDraft { draft().copy(name = "parked user draft") }
        vm.editSpace("s1"); runCurrent()
        assertTrue(vm.state.value.detailLoading)
        vm.back(); runCurrent()
        assertFalse(vm.state.value.editing)
        assertNull(vm.state.value.detail)
        gate.complete(Unit); advanceUntilIdle()
        assertFalse(vm.state.value.editing)
        assertNull(vm.state.value.detail)
        assertEquals("parked user draft", vm.state.value.draft.name)
    }

    @Test fun delayedFileActionCannotResurrectEditAfterConcurrentAccessDenial() = runTest(dispatcher) {
        val loadGate = CompletableDeferred<Unit>()
        val fileGate = CompletableDeferred<Unit>()
        val inner = FakeProviderRepository(0)
        var shouldFailSpaces = false
        val repo = object : ProviderRepository by inner {
            override val serverBacked = true
            override suspend fun spaces(): List<Space> {
                if (shouldFailSpaces) { loadGate.await(); throw ProviderAccessException("denied") }
                return inner.spaces()
            }
            override suspend fun deletePhoto(id: String, photoId: String) {
                fileGate.await()
                inner.deletePhoto(id, photoId)
            }
        }
        val vm = ProviderViewModel(repo); advanceUntilIdle()
        vm.editDraft { draft().copy(name = "parked user draft") }
        vm.editSpace("s1"); advanceUntilIdle()
        val photo = vm.state.value.detail!!.photos.first().id
        vm.askDeleteFile(ServerFileKind.Photo, photo)
        vm.confirmDeleteFile(); runCurrent()
        assertTrue(vm.state.value.submitting)
        // A concurrent load triggers access denial while delete is waiting on fileGate
        shouldFailSpaces = true
        vm.load(); runCurrent()
        loadGate.complete(Unit); runCurrent()
        assertEquals(listOf(ProviderScreen.Home), vm.state.value.stack)
        assertEquals("denied", vm.state.value.error)
        assertFalse(vm.state.value.editing)
        assertNull(vm.state.value.detail)
        // Now fileGate completes late
        fileGate.complete(Unit); advanceUntilIdle()
        assertFalse(vm.state.value.editing)
        assertNull(vm.state.value.detail)
        assertEquals("parked user draft", vm.state.value.draft.name)
        assertFalse(vm.state.value.submitting)
    }
}

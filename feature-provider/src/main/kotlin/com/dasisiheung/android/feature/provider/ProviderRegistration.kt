package com.dasisiheung.android.feature.provider

import com.dasisiheung.android.feature.provider.ProviderViewModel.Companion.ATTACHMENT_STEP
import com.dasisiheung.android.feature.provider.ProviderViewModel.Companion.KEY_DRAFT
import com.dasisiheung.android.feature.provider.ProviderViewModel.Companion.LAST_STEP
import com.dasisiheung.android.feature.provider.ProviderViewModel.Companion.MAX_TEXT
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The registration and edit form: the draft and its limits, attachment picks and checks, the address lookup, the
 * wizard steps and the submit with its uploads. Owns the attachment revision and the geocode ticket.
 */
internal class ProviderRegistration(
    store: ProviderStore,
    vm: ProviderCoordinator,
    private val attachmentReader: ProviderAttachmentReader,
    private val geocoder: SpaceGeocoder,
) : ProviderPart(store, vm) {
    private var attachmentJob: Job? = null
    private var geocodeJob: Job? = null
    private var optionsJob: Job? = null
    private var geocodeTicket = 0
    private var attachmentRevision = 0

    /** Session end: a running lookup must not land. The state is replaced whole there, so it is not touched here. */
    fun stopGeocoding() {
        geocodeTicket++
        geocodeJob?.cancel()
    }

    /**
     * Ignored while a submit is in flight: the submitted snapshot is final and the draft is reset on success.
     * An edit that makes a field over-limit is refused with an error, so neither saved state nor the price formatter
     * sees unbounded text; only the fields the edit changed are judged.
     */
    fun editDraft(transform: (SpaceDraft) -> SpaceDraft) {
        if (!active || _state.value.submitting) return
        var cancelGeocode = false
        _state.update { state ->
            val prev = state.draft
            val next = transform(prev)
            val error = next.inputLimitError(prev)
            if (error != null) {
                state.copy(draftError = error)
            } else {
                val addrChanged = next.address.trim() != prev.address.trim()
                val coordsChanged = next.latitude != prev.latitude || next.longitude != prev.longitude
                val clearAutoCoords = addrChanged && !coordsChanged && state.lastGeocodedAddress != null && next.address.trim() != state.lastGeocodedAddress
                if (addrChanged || coordsChanged) cancelGeocode = true
                val adjustedDraft = if (clearAutoCoords) next.copy(latitude = "", longitude = "") else next
                state.copy(
                    draft = adjustedDraft,
                    draftError = null,
                    geocoding = if (addrChanged || coordsChanged) false else state.geocoding,
                    geocodeError = if (addrChanged || coordsChanged) null else state.geocodeError,
                    lastGeocodedAddress = when {
                        clearAutoCoords -> null
                        coordsChanged -> null
                        else -> state.lastGeocodedAddress
                    },
                )
            }
        }
        if (cancelGeocode) {
            geocodeTicket++
            geocodeJob?.cancel()
        }
    }

    fun loadOptions() {
        if (optionsJob?.isActive == true) return
        _state.update { it.copy(optionsLoading = true, optionsError = false) }
        optionsJob = viewModelScope.launch {
            try { val choices = repo.options(); _state.update { it.copy(options = choices) } }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { _state.update { it.copy(optionsError = true) } }
            finally { _state.update { it.copy(optionsLoading = false) } }
        }
    }

    /** The user checked the list and decided the last send did not land: the next tap sends it. Never automatic. */
    fun retryAfterUnknownOutcome() {
        if (!_state.value.submitting) _state.update { it.copy(draft = it.draft.copy(outcomeUnknown = false), draftError = null) }
    }

    /** The user checked the list and decided it did land: the form goes away and nothing is sent. */
    fun discardAfterUnknownOutcome() {
        val s = _state.value
        if (s.submitting || !s.draft.outcomeUnknown) return
        cancelAttachmentWork()
        cancelGeocoding()
        if (s.editing) vm.closeEditing() else _state.update {
            it.copy(draft = SpaceDraft(), previewTokens = emptyMap(), lastGeocodedAddress = null, manualCoordinatesOpen = false)
        }
        _state.update { it.copy(stack = it.stack.filterNot { screen -> screen is ProviderScreen.Register }, draftError = null, geocodeError = null) }
        vm.load()
    }

    fun selectActivity(code: String, selected: Boolean) = editDraft {
        if (!selected) it.copy(activityCodes = it.activityCodes - code)
        else if (_state.value.options?.activityTypes?.any { c -> c.code == code } == true) it.copy(activityCodes = it.activityCodes + code) else it
    }

    fun selectTheme(code: String?) = editDraft {
        if (code == null || _state.value.options?.commercialThemes?.any { c -> c.code == code } == true) it.copy(commercialThemeCode = code) else it
    }

    fun selectBuildingUse(code: String?, choices: ProviderChoiceState) = editDraft { it.withBuildingUse(code, choices) }

    fun setFacilitySelected(code: String, selected: Boolean, choices: ProviderChoiceState) =
        editDraft { it.withFacility(code, selected, choices) }

    fun clearFacilities() = editDraft { it.copy(facilityCodes = emptySet()) }

    /** Empty/cancelled picker results leave the whole draft, including the old selection, intact. */
    fun selectAttachments(kind: AttachmentKind, uris: List<String>) {
        if (uris.isEmpty() || _state.value.submitting || _state.value.screen !is ProviderScreen.Register) return
        if (kind == AttachmentKind.Photo) {
            val existing = _state.value.draft.photos.map { it.uri }.toSet()
            if (existing.size + (_state.value.detail?.photos?.size ?: 0) + uris.distinct().count { it !in existing } > MAX_PHOTOS) {
                return _state.update { it.copy(attachmentError = "사진은 공간당 최대 ${MAX_PHOTOS}장까지 선택할 수 있어요") }
            }
        }
        if (kind == AttachmentKind.Proof && (_state.value.detail?.proofs?.size ?: 0) >= MAX_PROOFS) {
            return _state.update { it.copy(attachmentError = "증빙은 공간당 최대 ${MAX_PROOFS}개까지 올릴 수 있어요") }
        }
        cancelAttachmentWork()
        val revision = attachmentRevision
        _state.update { it.copy(attachmentBusy = true, attachmentError = null) }
        attachmentJob = viewModelScope.launch {
            try {
                // A batch is applied only after every item passes; cancellation/failure keeps the old draft.
                val selected = uris.distinct().map { inspectAttachment(it, kind) }
                val selectedUris = selected.map { it.uri }.toHashSet()
                if (revision != attachmentRevision) return@launch
                _state.update { state ->
                    val draft = if (kind == AttachmentKind.Proof) state.draft.copy(proof = selected.single())
                        else state.draft.copy(photos = state.draft.photos.filterNot { it.uri in selectedUris } + selected)
                    // Any photo just re-read (also as the proof, when one file plays both roles) re-decodes; others don't.
                    state.copy(draft = draft, draftError = null,
                        previewTokens = state.previewTokens.bump(selectedUris.filter { u -> draft.photos.any { it.uri == u } }))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (revision == attachmentRevision) _state.update {
                    it.copy(attachmentError = (e as? LocalAttachmentException)?.message ?: "파일을 읽지 못했어요. 다시 선택해 주세요")
                }
            } finally {
                if (revision == attachmentRevision) _state.update { it.copy(attachmentBusy = false) }
            }
        }
    }

    fun removeAttachment(file: LocalAttachment) {
        if (_state.value.submitting) return
        cancelAttachmentWork()
        _state.update { it.copy(draft = if (file.kind == AttachmentKind.Proof)
            it.draft.copy(proof = it.draft.proof?.takeUnless { proof -> proof.uri == file.uri })
            else it.draft.copy(photos = it.draft.photos.filterNot { photo -> photo.uri == file.uri }),
            previewTokens = if (file.kind == AttachmentKind.Photo) it.previewTokens - file.uri else it.previewTokens,
            attachmentError = null, draftError = null) }
    }

    fun cancelAttachmentSelection() {
        cancelAttachmentWork()
        _state.update { it.copy(attachmentError = null) }
    }

    fun attachmentPickerUnavailable() = _state.update {
        it.copy(attachmentError = "파일 선택기를 열지 못했어요. 잠시 후 다시 시도해 주세요")
    }

    /**
     * Explicit retry re-reads everything. Host resume passes [onlyIfNeeded] so routine resumes do not re-read
     * already validated files; the final local submission still re-reads every file before submitting.
     */
    fun recheckAttachments(onlyIfNeeded: Boolean = false) {
        val snapshot = _state.value.draft
        if (_state.value.submitting || _state.value.attachmentBusy || (snapshot.proof == null && snapshot.photos.isEmpty())) return
        if (onlyIfNeeded && snapshot.proof?.access != AttachmentAccess.NeedsCheck &&
            snapshot.photos.none { it.access == AttachmentAccess.NeedsCheck }) return
        cancelAttachmentWork()
        val revision = attachmentRevision
        _state.update { it.copy(attachmentBusy = true, attachmentError = null) }
        attachmentJob = viewModelScope.launch {
            try {
                val checked = checkedAttachments(snapshot)
                if (revision == attachmentRevision) _state.update {
                    it.copy(draft = it.draft.copy(proof = checked.proof, photos = checked.photos),
                        previewTokens = it.previewTokens.bump(checked.photos.map { p -> p.uri }))
                }
            } finally {
                if (revision == attachmentRevision) _state.update { it.copy(attachmentBusy = false) }
            }
        }
    }

    private suspend fun inspectAttachment(uri: String, kind: AttachmentKind): LocalAttachment {
        requireContentUri(uri)
        val file = attachmentReader.inspect(uri, kind)
        if (file.uri != uri || file.kind != kind || file.sizeBytes !in 1..kind.maxBytes || file.mimeType !in kind.mimeTypes) {
            throw LocalAttachmentException("파일 정보를 다시 확인해 주세요")
        }
        return file.copy(access = AttachmentAccess.LocalSelected)
    }

    private suspend fun checkedAttachments(draft: SpaceDraft): SpaceDraft {
        suspend fun check(file: LocalAttachment, kind: AttachmentKind): LocalAttachment = try {
            inspectAttachment(file.uri, kind)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            file.copy(access = AttachmentAccess.Unavailable)
        }
        return draft.copy(proof = draft.proof?.let { check(it, AttachmentKind.Proof) },
            photos = draft.photos.map { check(it, AttachmentKind.Photo) })
    }

    fun cancelAttachmentWork() {
        attachmentRevision++
        attachmentJob?.cancel()
        _state.update { it.copy(attachmentBusy = false) }
    }

    fun cancelGeocoding() {
        geocodeTicket++
        geocodeJob?.cancel()
        _state.update { it.copy(geocoding = false) }
    }

    fun toggleManualCoordinates() {
        val s = _state.value
        if (!active || s.submitting || s.geocoding || s.screen !is ProviderScreen.Register) return
        _state.update { it.copy(manualCoordinatesOpen = !it.manualCoordinatesOpen, draftError = null) }
    }

    fun geocodeAddress(advanceOnSuccess: Boolean = false) {
        val s = _state.value
        val step = (s.screen as? ProviderScreen.Register)?.step ?: return
        if (!active || s.submitting || s.geocoding || step != 0) return
        val trimmedAddress = s.draft.address.trim()
        if (trimmedAddress.isEmpty()) {
            _state.update { it.copy(geocodeError = "도로명 주소를 먼저 입력해 주세요", draftError = null) }
            return
        }
        if (trimmedAddress.length > MAX_SPACE_ADDRESS) {
            _state.update { it.copy(geocodeError = "도로명 주소는 ${MAX_SPACE_ADDRESS}자까지 쓸 수 있어요", draftError = null) }
            return
        }
        geocodeJob?.cancel()
        val ticket = ++geocodeTicket
        _state.update { it.copy(geocoding = true, geocodeError = null, draftError = null) }
        geocodeJob = viewModelScope.launch {
            val result = try {
                geocoder.geocode(trimmedAddress)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                GeocodeResult.Failed
            }
            if (!active || ticket != geocodeTicket) return@launch
            val current = _state.value
            val currentScreen = current.screen as? ProviderScreen.Register
            if (currentScreen?.step != 0 || current.draft.address.trim() != trimmedAddress) {
                _state.update { it.copy(geocoding = false) }
                return@launch
            }
            when (result) {
                is GeocodeResult.Found -> {
                    val latText = coordinateText(result.coordinate.latitude)
                    val lngText = coordinateText(result.coordinate.longitude)
                    val nextDraft = current.draft.copy(latitude = latText, longitude = lngText)
                    val stepError = if (advanceOnSuccess) nextDraft.stepError(0) else null
                    _state.update {
                        it.copy(
                            draft = nextDraft,
                            geocoding = false,
                            geocodeError = null,
                            lastGeocodedAddress = trimmedAddress,
                            draftError = stepError,
                            stack = if (advanceOnSuccess && stepError == null) {
                                it.stack.dropLast(1) + ProviderScreen.Register(1)
                            } else {
                                it.stack
                            },
                        )
                    }
                }
                GeocodeResult.NotFound -> _state.update {
                    it.copy(
                        geocoding = false,
                        manualCoordinatesOpen = true,
                        geocodeError = "입력한 주소의 좌표를 찾지 못했어요. 주소를 확인하거나 아래에서 좌표를 직접 입력해 주세요.",
                    )
                }
                GeocodeResult.Unavailable -> _state.update {
                    it.copy(
                        geocoding = false,
                        manualCoordinatesOpen = true,
                        geocodeError = "이 기기에서는 주소 자동 변환을 사용할 수 없어요. 아래에서 좌표를 직접 입력해 주세요.",
                    )
                }
                GeocodeResult.Failed -> _state.update {
                    it.copy(
                        geocoding = false,
                        manualCoordinatesOpen = true,
                        geocodeError = "주소를 좌표로 변환하지 못했어요. 잠시 후 다시 시도하거나 아래에서 좌표를 직접 입력해 주세요.",
                    )
                }
            }
        }
    }

    fun goToStep(step: Int) {
        if (_state.value.screen is ProviderScreen.Register && !_state.value.submitting) {
            cancelGeocoding()
            replaceTop(ProviderScreen.Register(step.coerceIn(0, LAST_STEP)))
        }
    }

    fun nextStep() {
        val s = _state.value
        val step = (s.screen as? ProviderScreen.Register)?.step ?: return
        // Steps 0-2 never read attachments, so a background file check must not block them.
        if (s.submitting || (step == 0 && s.geocoding) || (s.attachmentBusy && step >= ATTACHMENT_STEP)) return
        // Restore and editDraft keep the draft bounded; never advance or submit if that invariant were broken.
        if (s.draft.bounded() != s.draft) return _state.update { it.copy(draftError = "한 칸에 ${MAX_TEXT}자까지 입력할 수 있어요") }
        if (step == 0) {
            s.draft.nonCoordinateStep0Error()?.let { error ->
                return _state.update { it.copy(draftError = error) }
            }
            val hasCoords = coordinateOf(s.draft.latitude, MAX_LATITUDE) != null &&
                coordinateOf(s.draft.longitude, MAX_LONGITUDE) != null
            if (!hasCoords && !s.manualCoordinatesOpen) {
                geocodeAddress(advanceOnSuccess = true)
                return
            }
        }
        val error = s.draft.stepError(step)
        if (error != null) return _state.update { it.copy(draftError = error) }
        if (step < LAST_STEP) return replaceTop(ProviderScreen.Register(step + 1))
        // Final gate: every step must still be valid (earlier steps may have been skipped or edited since).
        val firstInvalid = (0 until LAST_STEP).firstOrNull { s.draft.stepError(it) != null }
        if (firstInvalid != null) {
            return _state.update { it.copy(stack = it.stack.dropLast(1) + ProviderScreen.Register(firstInvalid), draftError = it.draft.stepError(firstInvalid)) }
        }
        if (s.draft.outcomeUnknown) return _state.update { it.copy(draftError = "이전 요청 결과를 확인하지 못했어요. 내 공간 목록에서 등록·첨부 내역을 먼저 확인해 주세요") }
        val snapshot = s.draft
        _state.update { it.copy(submitting = true) }
        viewModelScope.launch {
            try {
                var draft = checkedAttachments(snapshot)
                draft.stepError(3)?.let { error ->
                    _state.update { it.copy(draft = draft, stack = it.stack.dropLast(1) + ProviderScreen.Register(3), draftError = error) }
                    return@launch
                }
                suspend fun mutate(block: suspend () -> Unit) {
                    if (repo.serverBacked) _state.update { it.copy(draft = it.draft.copy(outcomeUnknown = true)) }
                    // Save synchronously before suspending: process death must not permit an automatic replay.
                    store.saved[KEY_DRAFT] = _state.value.draft
                    try { block(); currentCoroutineContext().ensureActive() }
                    catch (e: SpaceRefusedException) { _state.update { it.copy(draft = it.draft.copy(outcomeUnknown = false)) }; throw e }
                    catch (e: ProviderAccessException) { _state.update { it.copy(draft = it.draft.copy(outcomeUnknown = false)) }; throw e }
                    _state.update { it.copy(draft = it.draft.copy(outcomeUnknown = false)) }
                }
                var id = draft.spaceId
                if (id == null) {
                    mutate {
                        id = repo.submit(draft)
                        currentCoroutineContext().ensureActive()
                        draft = draft.copy(spaceId = id)
                        store.initialDraft = draft.serverFields(); store.initialDates = draft.availableDates
                        _state.update { it.copy(draft = draft, editing = true, detail = SpaceDetail(null, draft, emptyList(), emptyList())) }
                    }
                    store.spacesRevision++
                } else if (_state.value.editing && draft.serverFields() != store.initialDraft) {
                    val target = id
                    val datesChanged = draft.availableDates != store.initialDates
                    val fieldsChanged = draft.serverFields().copy(availableDates = store.initialDates) != store.initialDraft
                    mutate {
                        if (fieldsChanged) repo.update(target, draft, sendDates = datesChanged)
                        else repo.changeAvailableDates(target, draft.availableDates)
                        store.initialDraft = draft.serverFields(); store.initialDates = draft.availableDates
                    }
                    store.spacesRevision++
                }
                val target = checkNotNull(id)
                // One request per file: the server caps a request at 100MB, and a file that landed is never offered again.
                val total = listOfNotNull(draft.proof).size + draft.photos.size
                var sent = 0
                fun progress() = _state.update { it.copy(uploadProgress = "${++sent}/$total") }
                draft.proof?.let { file ->
                    progress()
                    lateinit var proof: ServerProof
                    mutate { proof = repo.addProof(target, checkNotNull(draft.proofTypeCode), file) { attachmentReader.openForUpload(it.uri) } }
                    draft = draft.copy(proof = null, proofTypeCode = null)
                    _state.update { it.copy(draft = draft, detail = it.detail?.run { copy(proofs = proofs + proof) }) }
                }
                for (photo in draft.photos) {
                    progress()
                    var photos = emptyList<ServerPhoto>()
                    mutate { photos = repo.addPhotos(target, listOf(photo)) { attachmentReader.openForUpload(it.uri) } }
                    draft = draft.copy(photos = draft.photos - photo)
                    _state.update { it.copy(draft = draft, detail = it.detail?.copy(photos = photos), previewTokens = it.previewTokens - photo.uri) }
                }
                vm.closeEditing()
                _state.update { it.copy(stack = listOf(ProviderScreen.Home),
                    toast = if (repo.serverBacked) "공간 정보를 저장했어요. 검수 상태는 내 공간에서 확인해 주세요" else "검수 요청을 기기 안에서만 모의로 처리했어요") }
                vm.load()
            } catch (e: CancellationException) { throw e }
            catch (e: ProviderAccessException) { vm.denied(e.message) }
            catch (e: Exception) {
                _state.update { it.copy(draftError = spaceError(e), toast = spaceError(e)) }
                if (e is DecisionOutcomeUnknownException) vm.load() // The list is how the user finds out what landed.
            }
            finally { _state.update { it.copy(submitting = false, uploadProgress = null) }; if (active) store.saved[KEY_DRAFT] = _state.value.draft }
        }
    }

    /** Leaves the wizard with local saved-state metadata only; no server draft endpoint exists. */
    fun saveDraftAndExit() {
        val s = _state.value
        if (s.submitting) return
        cancelAttachmentWork()
        cancelGeocoding()
        val toast = when {
            !repo.serverBacked -> "서버에 저장하지 않은 로컬 모의 내용이에요"
            s.draft.outcomeUnknown -> "요청 결과를 확인하지 못했어요. 내 공간에서 등록·첨부 내역을 확인해 주세요"
            s.draft.spaceId != null -> "이미 저장된 내용은 그대로예요. 나머지는 공간 수정에서 이어서 할 수 있어요"
            else -> "작성 내용은 서버에 저장하지 않았어요. 나중에 다시 입력해야 할 수 있어요"
        }
        if (s.editing) vm.closeEditing()
        _state.update { it.copy(stack = it.stack.filterNot { screen -> screen is ProviderScreen.Register }, draftError = null, geocodeError = null, toast = toast) }
    }

    private fun Map<String, Int>.bump(uris: Collection<String>) = this + uris.associateWith { (this[it] ?: 0) + 1 }
}

package com.dasisiheung.android.feature.provider

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Pending-request detail reads in flight at once on the home pending filter. */
private const val MY_SPACE_DETAIL_READS = 4

/**
 * My spaces: the home filter and its pending-request details, the space detail, pause/resume/resubmit, opening and
 * closing an edit, and the edit's saved photos and proofs. Owns the detail ticket shared by the detail screen and edits.
 */
internal class ProviderMySpace(store: ProviderStore, vm: ProviderCoordinator) : ProviderPart(store, vm) {
    private var detailJob: Job? = null
    private var filesJob: Job? = null
    private var mySpaceRequestsJob: Job? = null
    private var detailTicket = 0
    private var mySpaceRequestsTicket = 0
    /** Saved photos/proofs changed during this edit, so the list's counts and status must be read again. */
    var filesChanged = false

    /** A running space-detail read (the detail screen's or an edit's) must not land any more. */
    fun invalidateDetail() {
        detailTicket++
    }

    fun cancelDetail() {
        detailTicket++
        detailJob?.cancel()
    }

    fun cancelRequestDetails() {
        mySpaceRequestsTicket++
        mySpaceRequestsJob?.cancel()
    }

    fun selectMySpaceFilter(filter: MySpaceFilter) {
        val s = _state.value
        if (!active || s.screen != ProviderScreen.Home || s.submitting || s.detailLoading || filter == s.mySpaceFilter) return
        mySpaceRequestsTicket++
        mySpaceRequestsJob?.cancel()
        _state.update { it.copy(mySpaceFilter = filter, mySpaceRequestsLoading = false) }
        if (filter == MySpaceFilter.PendingRequests) loadMySpaceRequestDetails()
    }

    /** Headcount exists only in application detail; this read never changes the received-request screen's state. */
    fun loadMySpaceRequestDetails() {
        val s = _state.value
        if (!active || s.screen != ProviderScreen.Home || s.mySpaceFilter != MySpaceFilter.PendingRequests) return
        val currentDay = today()
        val pending = s.requests.filter { it.displayStatus(currentDay) == RequestStatus.Pending }.associateBy { it.id }
        val cached = s.mySpaceRequestDetails.filter { (id, detail) -> pending[id]?.spaceId == detail.spaceId }
        _state.update { it.copy(mySpaceRequestDetails = cached) }
        // The running loop picks up new IDs itself; a list refresh must not cancel/restart its current read.
        if (mySpaceRequestsJob?.isActive == true) return
        val missing = pending.keys.any { it !in cached }
        _state.update { it.copy(mySpaceRequestsLoading = missing, mySpaceRequestsFailed = false) }
        if (!missing) return
        val ticket = ++mySpaceRequestsTicket
        fun current() = active && ticket == mySpaceRequestsTicket && _state.value.screen == ProviderScreen.Home &&
            _state.value.mySpaceFilter == MySpaceFilter.PendingRequests
        mySpaceRequestsJob = viewModelScope.launch {
            val attempted = mutableSetOf<String>()
            // Each reader takes the next unread row in list order from the latest state. Readers share [attempted]
            // safely because they all run on the main thread and only pick a row between suspensions.
            suspend fun readNext() {
                while (current()) {
                    val latest = _state.value
                    val readDay = today()
                    val row = latest.requests.firstOrNull { it.displayStatus(readDay) == RequestStatus.Pending && it.id !in attempted &&
                        it.id !in latest.mySpaceRequestDetails } ?: break
                    attempted += row.id
                    try {
                        val detail = repo.request(row.id)
                        check(detail.id == row.id && detail.spaceId == row.spaceId)
                        if (current()) _state.update { state ->
                            if (state.requests.any { it.id == row.id && it.spaceId == row.spaceId && it.displayStatus(today()) == RequestStatus.Pending })
                                state.copy(mySpaceRequestDetails = state.mySpaceRequestDetails + (row.id to detail)) else state
                        }
                    } catch (e: CancellationException) { throw e }
                    catch (e: ProviderAccessException) { vm.denied(e.message); return }
                    catch (_: Exception) { if (current()) _state.update { it.copy(mySpaceRequestsFailed = true) } }
                }
            }
            try {
                // ponytail: no list-level headcount in the contract, so one detail read per pending row, a few at a time.
                coroutineScope { repeat(MY_SPACE_DETAIL_READS) { launch { readNext() } } }
            } finally {
                if (ticket == mySpaceRequestsTicket) _state.update { it.copy(mySpaceRequestsLoading = false) }
            }
        }
    }

    fun openSpaceDetail(id: String) {
        val s = _state.value
        if (!active || s.screen != ProviderScreen.Home || s.loading || s.error != null || s.submitting || s.detailLoading) return
        deferredLink = null
        _state.update { it.copy(stack = it.stack + ProviderScreen.SpaceInfo(id), spaceInfo = null, spaceInfoError = null) }
        retrySpaceDetail()
    }

    fun retrySpaceDetail() {
        val id = (_state.value.screen as? ProviderScreen.SpaceInfo)?.spaceId ?: return
        if (!active || _state.value.spaceInfoLoading) return
        detailJob?.cancel()
        val ticket = ++detailTicket
        _state.update { it.copy(spaceInfoLoading = true, spaceInfoError = null) }
        detailJob = viewModelScope.launch {
            try {
                val detail = repo.space(id)
                check(detail.draft.spaceId == id)
                if (ticket == detailTicket) _state.update { it.copy(spaceInfo = detail) }
            } catch (e: CancellationException) { throw e }
            catch (e: ProviderAccessException) { vm.denied(e.message) }
            catch (_: Exception) {
                if (ticket == detailTicket) _state.update { it.copy(spaceInfoError = "공간 정보를 불러오지 못했어요. 다시 시도해 주세요") }
            } finally {
                if (ticket == detailTicket) _state.update { it.copy(spaceInfoLoading = false) }
            }
        }
    }

    fun editSpace(id: String) {
        val s = _state.value
        if (!active || s.loading || s.error != null || s.submitting || s.detailLoading || !s.showsTabBar) return
        deferredLink = null
        val ticket = ++detailTicket
        _state.update { it.copy(detailLoading = true) }
        detailJob = viewModelScope.launch {
            try {
                val detail = repo.space(id)
                if (ticket != detailTicket) return@launch
                store.initialDraft = detail.draft.serverFields()
                store.initialDates = detail.draft.availableDates
                store.parkedDraft = _state.value.draft
                vm.cancelAttachmentWork()
                vm.cancelGeocoding()
                val d = detail.draft
                val hasValidCoords = d.address.trim().isNotEmpty() &&
                    coordinateOf(d.latitude, MAX_LATITUDE) != null &&
                    coordinateOf(d.longitude, MAX_LONGITUDE) != null
                _state.update { it.copy(draft = d, detail = detail, editing = true,
                    stack = it.stack + ProviderScreen.Register(), draftError = null, previewTokens = emptyMap(),
                    geocoding = false, geocodeError = null, manualCoordinatesOpen = false,
                    lastGeocodedAddress = if (hasValidCoords) d.address.trim() else null) }
            } catch (e: CancellationException) { throw e }
            catch (e: ProviderAccessException) { vm.denied(e.message) }
            catch (_: Exception) { if (ticket == detailTicket) _state.update { it.copy(toast = "공간 정보를 불러오지 못했어요. 다시 시도해 주세요") } }
            finally { if (ticket == detailTicket) _state.update { it.copy(detailLoading = false) } }
        }
    }

    fun askSpaceAction(id: String, action: SpaceAction) {
        val s = _state.value
        if (!active || s.loading || s.error != null || s.submitting || s.detailLoading || !s.showsTabBar) return
        val status = s.spaces.firstOrNull { it.id == id }?.status ?: return
        if (action.allowedFrom(status)) _state.update { it.copy(spaceConfirmation = SpaceConfirmation(id, action)) }
    }

    fun cancelSpaceAction() { if (!_state.value.submitting) _state.update { it.copy(spaceConfirmation = null) } }

    fun confirmSpaceAction() {
        val s = _state.value
        val confirmation = s.spaceConfirmation ?: return
        if (s.submitting) return
        _state.update { it.copy(submitting = true, spaceConfirmation = null) }
        viewModelScope.launch {
            try {
                when (confirmation.action) {
                    SpaceAction.Pause -> repo.pause(confirmation.id)
                    SpaceAction.Resume -> repo.resume(confirmation.id)
                    SpaceAction.Resubmit -> repo.resubmit(confirmation.id)
                }
                store.spacesRevision++
                _state.update { it.copy(toast = if (repo.serverBacked) "${confirmation.action.label} 요청을 처리했어요" else "기기 안에서만 모의로 처리했어요") }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { _state.update { it.copy(toast = spaceError(e)) } }
            finally { _state.update { it.copy(submitting = false) } }
            vm.load() // Read only, including after a lost answer; never replay the command.
        }
    }

    /** Ends an edit: the form that names a server space goes away, so it can never reach a new registration. */
    fun closeEditing() {
        vm.cancelGeocoding()
        detailTicket++
        detailJob?.cancel()
        filesJob?.cancel()
        val back = store.parkedDraft ?: SpaceDraft()
        store.parkedDraft = null
        store.initialDraft = null
        store.initialDates = emptyList()
        _state.update { it.copy(editing = false, detail = null, draft = back, previewTokens = emptyMap(), fileDeletion = null, uploadProgress = null,
            geocoding = false, geocodeError = null, lastGeocodedAddress = null, manualCoordinatesOpen = false) }
        if (filesChanged) { filesChanged = false; vm.load() }
    }

    suspend fun refreshDetail(id: String) {
        val ticket = detailTicket
        val fresh = try {
            repo.space(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: ProviderAccessException) {
            vm.denied(e.message)
            return
        } catch (_: Exception) {
            return // The rows stay as they are; the server still judges every change.
        }
        if (ticket == detailTicket && _state.value.editing && _state.value.draft.spaceId == id) _state.update { it.copy(detail = fresh) }
    }

    fun askDeleteFile(kind: ServerFileKind, fileId: String) {
        val s = _state.value
        if (!s.submitting && s.editing && s.detail != null) _state.update { it.copy(fileDeletion = FileDeletion(kind, fileId)) }
    }

    fun cancelDeleteFile() { if (!_state.value.submitting) _state.update { it.copy(fileDeletion = null) } }

    fun confirmDeleteFile() {
        val deletion = _state.value.fileDeletion ?: return
        changeFiles("삭제했어요") { id, detail ->
            when (deletion.kind) {
                ServerFileKind.Photo -> {
                    repo.deletePhoto(id, deletion.fileId)
                    detail.copy(photos = detail.photos.filterNot { it.id == deletion.fileId })
                }
                ServerFileKind.Proof -> {
                    repo.deleteProof(id, deletion.fileId)
                    val fresh = try {
                        repo.proofs(id)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: ProviderAccessException) {
                        throw e
                    } catch (_: Exception) {
                        detail.proofs.filterNot { it.id == deletion.fileId } // The delete itself was answered.
                    }
                    detail.copy(proofs = fresh)
                }
            }
        }
    }

    /** The first photo is the main one. The server takes the whole order, so a stale list is refused rather than half applied. */
    fun movePhoto(photoId: String, delta: Int) {
        val photos = _state.value.detail?.photos ?: return
        val from = photos.indexOfFirst { it.id == photoId }
        val to = from + delta
        if (from < 0 || to !in photos.indices) return
        val order = photos.map { it.id }.toMutableList().apply { add(to, removeAt(from)) }
        changeFiles(null) { id, detail -> detail.copy(photos = repo.reorderPhotos(id, order)) }
    }

    /** One file action at a time, never resent; anything but a clean answer re-reads what the server holds. */
    private fun changeFiles(done: String?, block: suspend (String, SpaceDetail) -> SpaceDetail) {
        val s = _state.value
        val id = s.draft.spaceId
        val detail = s.detail
        if (id == null || detail == null || !s.editing || s.submitting || s.draft.outcomeUnknown) return
        _state.update { it.copy(submitting = true, fileDeletion = null) }
        val ticket = detailTicket
        filesJob?.cancel()
        filesJob = viewModelScope.launch {
            try {
                val next = block(id, detail)
                if (ticket != detailTicket) return@launch
                filesChanged = true
                _state.update { it.copy(detail = next, toast = done ?: it.toast) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ProviderAccessException) {
                vm.denied(e.message)
            } catch (e: Exception) {
                if (ticket != detailTicket) return@launch
                filesChanged = true
                _state.update { it.copy(toast = spaceError(e)) }
                refreshDetail(id)
            } finally {
                if (ticket == detailTicket) _state.update { it.copy(submitting = false) }
            }
        }
    }
}

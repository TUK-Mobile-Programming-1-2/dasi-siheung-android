package com.dasisiheung.android.feature.common

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dasisiheung.android.core.data.common.PhotoRecordRepository
import com.dasisiheung.android.core.data.common.RecordedPhoto
import com.dasisiheung.android.core.data.common.RemoteCallException
import com.dasisiheung.android.core.data.common.ReportTarget
import com.dasisiheung.android.core.data.common.SupportRepository
import com.dasisiheung.android.core.data.remote.ActivityPhotoPhase
import com.dasisiheung.android.core.data.remote.UploadRejectedException
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

// ── COM-07 통합 신고 센터 ───────────────────────────────────

enum class ReportPhase { Editing, Sending, Done, Failed }

data class ReportState(
    val reasonIndex: Int = 0,
    val detail: String = "",
    val phase: ReportPhase = ReportPhase.Editing,
    /** False when the repository offers no reason to pick (pending backend): nothing can be submitted. */
    val reasonsAvailable: Boolean = true,
) {
    val canSubmit get() = reasonsAvailable && detail.isNotBlank() && phase == ReportPhase.Editing
}

const val REPORT_DETAIL_MAX = 1000

@HiltViewModel
class ReportViewModel @Inject constructor(
    private val support: SupportRepository,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    val target = ReportTarget(
        kind = savedStateHandle.get<String>(CommonRoutes.ARG_KIND) ?: "space",
        id = savedStateHandle.get<String>(CommonRoutes.ARG_ID) ?: "",
        title = savedStateHandle.get<String>(CommonRoutes.ARG_TITLE) ?: "",
    )
    val reasons = support.reportReasons(target.kind)
    private val _state = MutableStateFlow(ReportState(reasonsAvailable = reasons.isNotEmpty()))
    val state: StateFlow<ReportState> = _state.asStateFlow()

    fun selectReason(i: Int) = _state.update { it.copy(reasonIndex = i) }
    fun onDetail(v: String) = _state.update { it.copy(detail = v.take(REPORT_DETAIL_MAX)) }

    fun submit() = viewModelScope.launch {
        val s = _state.value
        if (s.phase == ReportPhase.Sending) return@launch // a second tap before recomposition would end on a false 409 failure
        val reason = reasons.getOrNull(s.reasonIndex)
        if (reason == null) { // never fall back to the first reason (or index an empty list)
            _state.update { it.copy(phase = ReportPhase.Failed) }
            return@launch
        }
        _state.update { it.copy(phase = ReportPhase.Sending) }
        val ok = try {
            attempt { support.report(target, reason.code, s.detail.trim()) }.isSuccess
        } catch (e: kotlinx.coroutines.CancellationException) {
            _state.update { it.copy(phase = ReportPhase.Editing) } // cancelled: back to editing, not "sent" or "failed"
            throw e
        }
        _state.update { it.copy(phase = if (ok) ReportPhase.Done else ReportPhase.Failed) }
    }

    /** 실패 화면의 '내용 확인': 입력한 내용은 그대로 두고 작성 화면으로 돌아간다. */
    fun backToEditing() = _state.update { it.copy(phase = ReportPhase.Editing) }
}

// ── COM-04 전후 사진 기록 ───────────────────────────────────

enum class PhotoPhase { Editing, Saving, Saved, Failed }

const val PHOTO_MAX = 10

data class PhotoRecordState(
    val tab: Int = 0,
    val before: List<String> = emptyList(),
    val after: List<String> = emptyList(),
    val phase: PhotoPhase = PhotoPhase.Editing,
    val uploadedBefore: List<RecordedPhoto> = emptyList(),
    val uploadedAfter: List<RecordedPhoto> = emptyList(),
    val loadingUploaded: Boolean = false,
    val errorMessage: String? = null,
) {
    val current get() = if (tab == 0) before else after
    val currentUploaded get() = if (tab == 0) uploadedBefore else uploadedAfter
    val currentTotalCount get() = currentUploaded.size + current.size
}

@HiltViewModel
class PhotoRecordViewModel @Inject constructor(
    private val photos: PhotoRecordRepository,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    private val applicationId = savedStateHandle.get<String>(CommonRoutes.ARG_ID) ?: ""
    private val _state = MutableStateFlow(PhotoRecordState())
    val state: StateFlow<PhotoRecordState> = _state.asStateFlow()

    init {
        if (applicationId.isNotBlank()) loadUploaded()
    }

    fun loadUploaded() = viewModelScope.launch {
        if (applicationId.isBlank()) return@launch
        _state.update { it.copy(loadingUploaded = true) }
        val result = attempt { photos.list(applicationId) }
        result.onSuccess { list ->
            _state.update {
                it.copy(
                    uploadedBefore = list.filter { p -> p.phase == ActivityPhotoPhase.BEFORE },
                    uploadedAfter = list.filter { p -> p.phase == ActivityPhotoPhase.AFTER },
                    loadingUploaded = false,
                )
            }
        }.onFailure {
            _state.update { it.copy(loadingUploaded = false) }
        }
    }

    fun selectTab(i: Int) = _state.update { it.copy(tab = i) }

    fun add(uris: List<String>) = _state.update {
        if (it.phase == PhotoPhase.Saving) it
        else if (it.tab == 0) {
            val room = (PHOTO_MAX - it.uploadedBefore.size).coerceAtLeast(0)
            it.copy(before = (it.before + uris).distinct().take(room))
        } else {
            val room = (PHOTO_MAX - it.uploadedAfter.size).coerceAtLeast(0)
            it.copy(after = (it.after + uris).distinct().take(room))
        }
    }

    fun remove(uri: String) = _state.update {
        if (it.phase == PhotoPhase.Saving) it
        else if (it.tab == 0) it.copy(before = it.before - uri) else it.copy(after = it.after - uri)
    }

    fun deleteUploaded(photoId: Long) = viewModelScope.launch {
        if (applicationId.isBlank() || _state.value.phase == PhotoPhase.Saving) return@launch
        val result = attempt { photos.delete(applicationId, photoId) }
        result.onSuccess {
            refreshUploadedQuietly()
        }.onFailure { e ->
            val msg = when {
                e is RemoteCallException && (e.failure.status == 403 || e.failure.error?.code == "NOT_PHOTO_UPLOADER") ->
                    "본인이 올린 사진만 삭제할 수 있어요."
                else -> "사진을 삭제하지 못했어요. 잠시 뒤 다시 시도해 주세요."
            }
            _state.update { it.copy(errorMessage = msg) }
        }
    }

    fun consumeError() = _state.update { it.copy(errorMessage = null) }

    /** A phase that arrived leaves the state at once, so "다시 올리기" only sends what is still missing. */
    fun save() = viewModelScope.launch {
        val batch = _state.value
        if (batch.phase == PhotoPhase.Saving || (batch.before.isEmpty() && batch.after.isEmpty())) return@launch
        _state.update { it.copy(phase = PhotoPhase.Saving, errorMessage = null) }
        val result = try {
            attempt {
                batch.before.takeIf { it.isNotEmpty() }?.let { photos.upload(applicationId, ActivityPhotoPhase.BEFORE, it); _state.update { s -> s.copy(before = emptyList()) } }
                batch.after.takeIf { it.isNotEmpty() }?.let { photos.upload(applicationId, ActivityPhotoPhase.AFTER, it); _state.update { s -> s.copy(after = emptyList()) } }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            _state.update { it.copy(phase = PhotoPhase.Editing) }
            throw e
        }
        refreshUploadedQuietly()
        _state.update {
            if (result.isSuccess) it.copy(phase = PhotoPhase.Saved, errorMessage = null)
            else it.copy(phase = PhotoPhase.Failed, errorMessage = photoUploadErrorMessage(result.exceptionOrNull()))
        }
    }

    private suspend fun refreshUploadedQuietly() {
        if (applicationId.isBlank()) return
        attempt { photos.list(applicationId) }.onSuccess { list ->
            _state.update {
                it.copy(
                    uploadedBefore = list.filter { p -> p.phase == ActivityPhotoPhase.BEFORE },
                    uploadedAfter = list.filter { p -> p.phase == ActivityPhotoPhase.AFTER },
                )
            }
        }
    }

    fun backToEditing() = _state.update { it.copy(phase = PhotoPhase.Editing, errorMessage = null) }
}

internal fun photoUploadErrorMessage(failure: Throwable?): String {
    val remote = failure as? RemoteCallException
    val code = remote?.failure?.error?.code
    val serverMessage = remote?.failure?.error?.message?.takeIf { it.isNotBlank() }
    return when {
        code == "ACTIVITY_PHOTO_NOT_ALLOWED" ->
            serverMessage ?: "이용 전 사진은 시작 하루 전~종료일, 이용 후 사진은 시작일~종료 7일 뒤에만 올릴 수 있어요."
        code == "ACTIVITY_PHOTO_LIMIT_EXCEEDED" ->
            serverMessage ?: "이용 전·후 사진은 각각 최대 ${PHOTO_MAX}장까지 올릴 수 있어요."
        remote != null && (remote.failure.status == 413 || code in setOf("FILE_TOO_LARGE", "UNSUPPORTED_FILE_TYPE", "FILE_REQUIRED")) ->
            "사진은 JPG·PNG·WEBP 형식으로 한 장당 10MB 이하만 올릴 수 있어요."
        remote?.failure?.status == 401 ->
            "로그인 상태를 갱신했어요. '다시 올리기'를 한 번 더 눌러 주세요."
        serverMessage != null -> serverMessage
        failure is UploadRejectedException ->
            "지원하지 않는 형식이거나 10MB를 넘는 사진이에요. JPG·PNG·WEBP 사진을 골라 주세요."
        else -> "실패한 사진은 다시 올릴 수 있어요.\n원본 사진은 지우지 말고 다시 시도해 주세요."
    }
}

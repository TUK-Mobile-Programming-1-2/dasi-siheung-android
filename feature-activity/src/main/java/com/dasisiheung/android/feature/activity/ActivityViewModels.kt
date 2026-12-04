package com.dasisiheung.android.feature.activity

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dasisiheung.android.core.data.LoadState
import com.dasisiheung.android.core.data.dataOrNull
import com.dasisiheung.android.core.data.launchSkeletonTimer
import com.dasisiheung.android.core.data.activity.MyReview
import com.dasisiheung.android.core.data.activity.ReviewDraft
import com.dasisiheung.android.core.data.activity.ReviewRepository
import com.dasisiheung.android.core.data.activity.ReviewRules
import com.dasisiheung.android.core.data.activity.isLocalReviewPhotoUri
import com.dasisiheung.android.core.data.activity.reviewDaysLeft
import com.dasisiheung.android.core.data.explore.Application
import com.dasisiheung.android.core.data.explore.ApplicationRepository
import com.dasisiheung.android.core.data.explore.ApplicationStatus
import com.dasisiheung.android.core.data.explore.Space
import com.dasisiheung.android.core.data.explore.SpaceFilter
import com.dasisiheung.android.core.data.explore.SpaceRepository
import com.dasisiheung.android.core.data.explore.SpaceSort
import com.dasisiheung.android.core.data.loadInto
import com.dasisiheung.android.core.data.remote.ApiException
import com.dasisiheung.android.core.data.tryOrNull
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

/*
 * 05 내 활동 ViewModel. 화면(…Content)은 여기서 만든 상태만 받아 그린다.
 */

// ── 내 활동 탭(ACT-01·03·04) ────────────────────────────────

/**
 * ACT-01 상태 칩. Figma 순서: 전체 · 신청·대기 · 예약 확정 · 이용 완료 · 자동 취소. 뒤에 '거절'을 붙인다:
 * 서버가 거절 알림을 주지 않아도 신청자가 거절된 신청과 사유를 찾을 수 있어야 한다(정의서 보류 항목).
 */
enum class ApplicationFilter(val label: String, private val status: ApplicationStatus?) {
    All("전체", null),
    Waiting("신청·대기", ApplicationStatus.REVIEWING),
    Confirmed("예약 확정", ApplicationStatus.CONFIRMED),
    Completed("이용 완료", ApplicationStatus.COMPLETED),
    AutoClosed("자동 취소", ApplicationStatus.AUTO_CLOSED),
    Rejected("거절", ApplicationStatus.REJECTED),
    ;

    fun matches(a: Application) = status == null || a.status == status
}

data class ActivityState(
    val tab: ActivityTab = ActivityTab.Applications,
    val filter: ApplicationFilter = ApplicationFilter.All,
    val applications: LoadState<List<Application>> = LoadState.Pending,
    /** 최근 찜한 순. */
    val favorites: LoadState<List<Space>> = LoadState.Pending,
    val similar: SimilarSuggestion? = null,
    /** 찜한 공간 '편집' 중이면 하트 대신 체크박스로 여러 곳을 한 번에 해제한다. */
    val editingFavorites: Boolean = false,
    val selectedFavorites: Set<String> = emptySet(),
    val reviews: List<MyReview> = emptyList(),
    /** REVIEW 후기 삭제 확인 창에 띄울 후기. */
    val deleteTarget: MyReview? = null,
    /** 후기 작성 기한 계산 기준일(Figma 구현 메모: 이용일 기준 실시간 계산). */
    val today: LocalDate = LocalDate.now(),
    /** 내 후기 목록을 받지 못했다. 후기 탭은 '다시 불러오기'를 보여 준다. */
    val reviewsFailed: Boolean = false,
) {
    private val loadedApplications: List<Application> get() = applications.dataOrNull.orEmpty()

    fun count(filter: ApplicationFilter) = loadedApplications.count(filter::matches)

    val visibleApplications: List<Application> get() = loadedApplications.filter(filter::matches)

    fun reviewOf(applicationId: String): MyReview? = reviews.firstOrNull { it.applicationId == applicationId }

    /** 지금 후기를 쓸 수 있는 이용: 이용 완료 후 14일 안이고 아직 후기를 안 쓴 신청. */
    val writable: List<Application>
        get() = loadedApplications.filter { (it.reviewDaysLeft(today) ?: -1) >= 0 && reviewOf(it.id) == null }
}

private data class FavoriteEdit(val on: Boolean = false, val selected: Set<String> = emptySet())

@HiltViewModel
class ActivityViewModel internal constructor(
    private val applicationRepository: ApplicationRepository,
    private val spaces: SpaceRepository,
    private val reviews: ReviewRepository,
    private val tabSelector: ActivityTabSelector,
    private val today: () -> LocalDate = { LocalDate.now(ZoneId.of("Asia/Seoul")) },
) : ViewModel() {
    @Inject constructor(
        applicationRepository: ApplicationRepository,
        spaces: SpaceRepository,
        reviews: ReviewRepository,
        tabSelector: ActivityTabSelector,
    ) : this(applicationRepository, spaces, reviews, tabSelector, { LocalDate.now(ZoneId.of("Asia/Seoul")) })
    private val tab = MutableStateFlow(ActivityTab.Applications)
    private val filter = MutableStateFlow(ApplicationFilter.All)
    private val applications = MutableStateFlow<LoadState<List<Application>>>(LoadState.Pending)
    private val favorites = MutableStateFlow<LoadState<List<Space>>>(LoadState.Pending)
    private val similar = MutableStateFlow<SimilarSuggestion?>(null)
    private val edit = MutableStateFlow(FavoriteEdit())
    private val deleteTarget = MutableStateFlow<MyReview?>(null)
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()
    fun consumeError() { _error.value = null }
    private var deletingReview = false
    /** 찜한 공간 상세를 한 번 받으면 다시 받지 않는다. */
    private val spaceCache = mutableMapOf<String, Space>()
    private var favoritesObserver: Job? = null

    val state: StateFlow<ActivityState> = combine(
        combine(tab, filter, applications, ::Triple),
        combine(favorites, similar, edit, ::Triple),
        combine(reviews.myReviews, reviews.myReviewsLoadFailed, ::Pair),
        deleteTarget,
    ) { (t, f, apps), (favs, sim, ed), (myReviews, reviewsFailed), del ->
        ActivityState(t, f, apps, favs, sim, ed.on, ed.selected, myReviews, del, today(), reviewsFailed)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, ActivityState(today = today()))

    init {
        viewModelScope.launch {
            tabSelector.requested.filterNotNull().collect {
                tab.value = it
                tabSelector.consume()
            }
        }
        loadApplications()
        observeFavorites()
    }

    fun selectTab(t: ActivityTab) { tab.value = t }
    fun selectFilter(f: ApplicationFilter) { filter.value = f }

    private fun loadApplications() = viewModelScope.loadInto(applications) { applicationRepository.myApplications() }

    fun retryApplications() {
        if (applications.value == LoadState.Failed) loadApplications()
    }

    /**
     * 화면에 다시 들어올 때(신청 취소·후기 등록 뒤) 목록을 새로 받는다.
     * 이미 그린 목록이 있으면 스켈레톤 없이 조용히 바꾼다.
     */
    fun refreshApplications() {
        if (applications.value !is LoadState.Loaded) return
        viewModelScope.launch {
            tryOrNull { applicationRepository.myApplications() }?.let { applications.value = LoadState.Loaded(it) }
        }
    }

    // ── 찜한 공간 ──

    private fun observeFavorites() {
        favoritesObserver?.cancel()
        favoritesObserver = viewModelScope.launch { spaces.favorites.collectLatest(::resolveFavorites) }
    }

    fun retryFavorites() {
        if (favorites.value != LoadState.Failed) return
        favorites.value = LoadState.Pending
        observeFavorites()
    }

    private suspend fun resolveFavorites(ids: Set<String>) = coroutineScope {
        val ordered = ids.reversed() // Set 마지막이 가장 최근에 찜한 공간이다.
        val missing = ordered.filter { it !in spaceCache }
        if (missing.isNotEmpty()) {
            if (favorites.value !is LoadState.Loaded) favorites.value = LoadState.Pending
            val skeleton = launchSkeletonTimer {
                if (favorites.value == LoadState.Pending) favorites.value = LoadState.Skeleton
            }
            try {
                val loaded = missing.map { id -> async { id to tryOrNull { spaces.space(id) } } }.awaitAll()
                loaded.forEach { (id, space) -> if (space != null) spaceCache[id] = space }
            } finally {
                skeleton.cancel()
            }
        }
        val list = ordered.mapNotNull { spaceCache[it] ?: spaces.favoriteSummary(it) }
        favorites.value = if (ordered.isNotEmpty() && list.isEmpty()) LoadState.Failed else LoadState.Loaded(list)
        edit.update { it.copy(selected = it.selected intersect ids) }
        similar.value = tryOrNull { similarTo(list) }
    }

    /** 찜한 공개 공간들의 생활권 + 가장 많이 겹치는 활동 분류로 아직 찜하지 않은 빈 상가 수를 센다. */
    private suspend fun similarTo(list: List<Space>): SimilarSuggestion? {
        val open = list.filterNot { it.paused }
        if (open.isEmpty()) return null
        val regions = open.map { it.region }.distinct()
        val activity = open.flatMap { it.activities }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: return null
        val ids = list.map { it.id }.toSet()
        val page = spaces.search(SpaceFilter(regions = regions.toSet(), activities = setOf(activity)), SpaceSort.LATEST, 0, 100)
        val count = page.items.count { it.id !in ids }
        return if (count > 0) SimilarSuggestion(regions, activity, count) else null
    }

    /** 하트를 눌러 찜을 해제한다(TOAST 찜 해제). */
    fun unfavorite(spaceId: String, onDone: () -> Unit) = viewModelScope.launch {
        if (spaceId !in spaces.favorites.value) {
            onDone()
            return@launch
        }
        try {
            if (spaces.toggleFavorite(spaceId)) {
                _error.value = "찜을 해제하지 못했어요. 잠시 뒤 다시 시도해 주세요."
            } else {
                onDone()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiException) {
            _error.value = e.message.ifBlank { "찜을 해제하지 못했어요. 잠시 뒤 다시 시도해 주세요." }
        } catch (_: Exception) {
            _error.value = "찜을 해제하지 못했어요. 잠시 뒤 다시 시도해 주세요."
        }
    }

    fun toggleEditFavorites() = edit.update { FavoriteEdit(on = !it.on) }

    fun toggleFavoriteSelection(spaceId: String) = edit.update {
        it.copy(selected = if (spaceId in it.selected) it.selected - spaceId else it.selected + spaceId)
    }

    /** 편집에서 고른 공간을 한 번에 해제한다. */
    fun removeSelectedFavorites(onDone: () -> Unit) = viewModelScope.launch {
        val selected = edit.value.selected
        if (selected.isEmpty()) return@launch
        val failed = mutableSetOf<String>()
        var errorMessage: String? = null
        for (id in selected) {
            if (id !in spaces.favorites.value) continue
            try {
                if (spaces.toggleFavorite(id)) {
                    failed += id
                    if (errorMessage == null) errorMessage = "찜을 해제하지 못했어요. 잠시 뒤 다시 시도해 주세요."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                failed += id
                if (errorMessage == null) errorMessage = e.message.ifBlank { "찜을 해제하지 못했어요. 잠시 뒤 다시 시도해 주세요." }
            } catch (_: Exception) {
                failed += id
                if (errorMessage == null) errorMessage = "찜을 해제하지 못했어요. 잠시 뒤 다시 시도해 주세요."
            }
        }
        if (failed.isEmpty()) {
            edit.value = FavoriteEdit()
            onDone()
        } else {
            edit.update { it.copy(on = true, selected = failed) }
            _error.value = errorMessage
        }
    }

    // ── 내 후기 ──

    fun requestDelete(review: MyReview?) { deleteTarget.value = review }

    /** 후기 목록 받기가 실패했을 때의 '다시 불러오기'. 실패하면 실패 상태가 그대로 남는다. */
    fun retryReviews() = viewModelScope.launch {
        try {
            reviews.reloadMyReviews()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    /** REVIEW 후기 삭제 확인 → 삭제(TOAST 후기 삭제). */
    fun confirmDelete(onDone: () -> Unit) {
        if (deletingReview) return
        val target = deleteTarget.value ?: return
        deleteTarget.value = null
        deletingReview = true
        viewModelScope.launch {
            try {
                reviews.delete(target.id)
                onDone()
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                _error.value = e.message.ifBlank { "후기를 삭제하지 못했어요. 잠시 뒤 다시 시도해 주세요." }
            } catch (_: Exception) {
                _error.value = "후기를 삭제하지 못했어요. 잠시 뒤 다시 시도해 주세요."
            } finally {
                deletingReview = false
            }
        }
    }
}

// ── ACT-02 후기 쓰기 ────────────────────────────────────────

/** 후기 쓰기 화면 단계: 작성 → 보내는 중 → REVIEW 후기 등록 완료 / 등록 실패. */
enum class ReviewPhase { Editing, Submitting, Done, Failed }

data class WriteReviewState(
    val application: LoadState<Application> = LoadState.Pending,
    val draft: ReviewDraft = ReviewDraft(applicationId = ""),
    /** 전후 사진 기록에 올린 사진 수. 모르면 null(불러오기 칸을 '불러오는 중'으로 둔다). */
    val recordedPhotoCount: Int? = null,
    val phase: ReviewPhase = ReviewPhase.Editing,
    /** 이미 쓴 후기를 고치는 중이면 true. */
    val isEdit: Boolean = false,
    val existingReview: LoadState<Unit> = LoadState.Loaded(Unit),
)

private fun MyReview.toEditDraft(fallbackApplicationId: String): ReviewDraft {
    val existing = photos.map(String::trim).filter(String::isNotEmpty).distinct().take(ReviewRules.PHOTO_MAX)
    return ReviewDraft(
        applicationId = fallbackApplicationId.ifBlank { applicationId },
        reviewId = id,
        rating = rating.coerceIn(0, 5),
        text = text.take(ReviewRules.MAX_LENGTH),
        photos = existing,
        existingPhotos = existing,
    )
}

@HiltViewModel
class WriteReviewViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val applications: ApplicationRepository,
    private val reviews: ReviewRepository,
) : ViewModel() {
    private val applicationId: String = savedStateHandle[ActivityRoutes.ARG_APPLICATION_ID] ?: ""
    private val reviewId: String? = savedStateHandle.get<String>(ActivityRoutes.ARG_REVIEW_ID)?.takeIf { it.isNotBlank() }

    private val application = MutableStateFlow<LoadState<Application>>(LoadState.Pending)
    private val initialReview = reviewId?.let { id -> reviews.myReviews.value.firstOrNull { it.id == id } }
    private var existingReviewSeeded = reviewId == null || initialReview != null
    private var userEdited = false
    private val existingReviewLoad = MutableStateFlow<LoadState<Unit>>(
        if (existingReviewSeeded) LoadState.Loaded(Unit) else LoadState.Pending,
    )
    private val form = MutableStateFlow(
        WriteReviewState(
            draft = initialReview?.toEditDraft(applicationId) ?: ReviewDraft(applicationId, reviewId = reviewId),
            isEdit = reviewId != null,
            existingReview = existingReviewLoad.value,
        ),
    )

    val state: StateFlow<WriteReviewState> = combine(application, existingReviewLoad, form) { app, existing, f ->
        f.copy(application = app, existingReview = existing)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, form.value)

    init {
        loadApplication()
        if (reviewId != null && !existingReviewSeeded) {
            viewModelScope.launch {
                reviews.myReviews.collect { list ->
                    list.firstOrNull { it.id == reviewId }?.let(::seedExistingReview)
                }
            }
            loadExistingReview()
        }
    }

    private fun loadApplication() = viewModelScope.loadInto(application) { checkNotNull(applications.application(applicationId)) }

    private fun loadExistingReview() {
        val id = reviewId ?: return
        if (existingReviewSeeded) return
        existingReviewLoad.value = LoadState.Pending
        viewModelScope.launch {
            val skeleton = launchSkeletonTimer {
                if (existingReviewLoad.value == LoadState.Pending) existingReviewLoad.value = LoadState.Skeleton
            }
            try {
                reviews.reloadMyReviews()
                val found = reviews.myReviews.value.firstOrNull { it.id == id }
                if (found != null) {
                    seedExistingReview(found)
                } else if (!existingReviewSeeded) {
                    existingReviewLoad.value = LoadState.Failed
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (!existingReviewSeeded) existingReviewLoad.value = LoadState.Failed
            } finally {
                skeleton.cancel()
            }
        }
    }

    private fun seedExistingReview(found: MyReview) {
        if (existingReviewSeeded) return
        existingReviewSeeded = true
        existingReviewLoad.value = LoadState.Loaded(Unit)
        if (!userEdited) {
            form.update { it.copy(draft = found.toEditDraft(applicationId)) }
        }
    }

    fun retryApplication() {
        if (application.value == LoadState.Failed) loadApplication()
        if (reviewId != null && existingReviewLoad.value == LoadState.Failed) loadExistingReview()
    }

    private fun updateDraft(transform: (ReviewDraft) -> ReviewDraft) = form.update { it.copy(draft = transform(it.draft)) }

    fun setRating(rating: Int) {
        userEdited = true
        updateDraft { it.copy(rating = rating.coerceIn(1, 5)) }
    }

    fun setText(text: String) {
        userEdited = true
        updateDraft { it.copy(text = text.take(ReviewRules.MAX_LENGTH)) }
    }

    fun addPhotos(uris: List<String>) {
        val cleaned = uris.map(String::trim).filter(String::isNotEmpty)
        if (cleaned.isEmpty()) return
        userEdited = true
        updateDraft { it.copy(photos = (it.photos + cleaned).distinct().take(ReviewRules.PHOTO_MAX)) }
    }

    fun removePhoto(uri: String) {
        userEdited = true
        updateDraft { it.copy(photos = it.photos - uri, existingPhotos = it.existingPhotos - uri) }
    }

    /** '전후 사진 기록에서 불러오기': 기록한 사진을 남은 칸만큼 붙인다. */
    fun importRecordedPhotos() = viewModelScope.launch {
        val raw = tryOrNull { reviews.recordedPhotos(applicationId) } ?: return@launch
        val recorded = raw.map(String::trim).filter(String::isNotEmpty)
        form.update { it.copy(recordedPhotoCount = recorded.size) }
        if (recorded.isEmpty()) return@launch
        userEdited = true
        updateDraft { draft ->
            val merged = (draft.photos + recorded).distinct().take(ReviewRules.PHOTO_MAX)
            val keptRecordedExisting = recorded.filter { it in merged && !it.isLocalReviewPhotoUri() }
            draft.copy(
                photos = merged,
                existingPhotos = (draft.existingPhotos + keptRecordedExisting).distinct().take(ReviewRules.PHOTO_MAX),
            )
        }
    }

    /** '후기 등록' · '다시 등록하기'. 실패해도 작성한 내용은 그대로 남는다. */
    fun submit() {
        val app = application.value.dataOrNull ?: return
        if (reviewId != null && existingReviewLoad.value !is LoadState.Loaded) return
        val draft = form.value.draft
        val previous = form.value.phase
        if (!draft.canSubmit || previous == ReviewPhase.Submitting) return
        form.update { it.copy(phase = ReviewPhase.Submitting) }
        viewModelScope.launch {
            val ok = try {
                tryOrNull { reviews.submit(app, draft) } != null
            } catch (e: CancellationException) {
                form.update { if (it.phase == ReviewPhase.Submitting) it.copy(phase = previous) else it }
                throw e
            }
            form.update { it.copy(phase = if (ok) ReviewPhase.Done else ReviewPhase.Failed) }
        }
    }

    /** 등록 실패 화면의 '후기 수정하기'·뒤로: 작성 화면으로 돌아간다. */
    fun backToEditing() = form.update { it.copy(phase = ReviewPhase.Editing) }
}

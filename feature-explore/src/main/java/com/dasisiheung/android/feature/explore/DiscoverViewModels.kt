package com.dasisiheung.android.feature.explore

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dasisiheung.android.core.data.LoadState
import com.dasisiheung.android.core.data.dataOrNull
import com.dasisiheung.android.core.data.updateLoaded
import com.dasisiheung.android.core.data.explore.ActivityType
import com.dasisiheung.android.core.data.explore.InboxItem
import com.dasisiheung.android.core.data.explore.InboxRepository
import com.dasisiheung.android.core.data.explore.Region
import com.dasisiheung.android.core.data.explore.Review
import com.dasisiheung.android.core.data.explore.ReviewSort
import com.dasisiheung.android.core.data.explore.ReviewSummary
import com.dasisiheung.android.core.data.explore.Space
import com.dasisiheung.android.core.data.explore.SpaceRepository
import com.dasisiheung.android.core.data.explore.ThemeArea
import com.dasisiheung.android.core.data.loadInto
import com.dasisiheung.android.core.data.tryOrNull
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

// ── USR-07 상권 테마 · USR-08 후기 · NOTI-01 알림 ───────────

@HiltViewModel
class ThemeViewModel @Inject constructor(
    private val spaces: SpaceRepository,
    private val conditions: SearchConditions,
) : ViewModel() {
    private val _activity = MutableStateFlow(ActivityType.POPUP)
    val activity: StateFlow<ActivityType> = _activity.asStateFlow()
    private val _themes = MutableStateFlow<LoadState<List<ThemeArea>>>(LoadState.Pending)
    val themes: StateFlow<LoadState<List<ThemeArea>>> = _themes.asStateFlow()

    init { select(ActivityType.POPUP) }

    fun select(a: ActivityType) {
        _activity.value = a
        viewModelScope.loadInto(_themes) { spaces.themes(a) }
    }

    fun retry() {
        if (_themes.value == LoadState.Failed) select(_activity.value)
    }

    /** 상권 카드 → 그 생활권·활동 분류로 공간 탐색 목록을 연다. 검색어는 비운다. */
    fun openArea(region: Region) = conditions.filter.update {
        it.copy(keyword = "", regions = setOf(region), activities = setOf(_activity.value))
    }
}

@HiltViewModel
class ReviewsViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val spaces: SpaceRepository,
) : ViewModel() {
    private val id: String = savedStateHandle[ExploreRoutes.ARG_ID] ?: ""
    private val _space = MutableStateFlow<Space?>(null)
    val space: StateFlow<Space?> = _space.asStateFlow()
    private val _summary = MutableStateFlow<ReviewSummary?>(null)
    val summary: StateFlow<ReviewSummary?> = _summary.asStateFlow()
    private val _sort = MutableStateFlow(ReviewSort.LATEST)
    val sort: StateFlow<ReviewSort> = _sort.asStateFlow()
    private val _reviews = MutableStateFlow<LoadState<List<Review>>>(LoadState.Pending)
    val reviews: StateFlow<LoadState<List<Review>>> = _reviews.asStateFlow()

    init {
        viewModelScope.launch { _space.value = tryOrNull { spaces.space(id) } }
        viewModelScope.launch { _summary.value = tryOrNull { spaces.reviewSummary(id) } }
        loadReviews()
    }

    fun setSort(s: ReviewSort) {
        _sort.value = s
    }

    fun retry() {
        if (_reviews.value == LoadState.Failed) loadReviews()
    }

    private fun loadReviews() {
        viewModelScope.loadInto(_reviews) { spaces.reviews(id, ReviewSort.LATEST) }
    }
}

internal fun visibleSpaceReviews(
    reviews: List<Review>,
    activity: ActivityType?,
    keyword: String,
    sort: ReviewSort,
): List<Review> {
    val query = keyword.trim()
    val matching = reviews.filter {
        (activity == null || it.activity == activity) && it.text.contains(query, ignoreCase = true)
    }
    return when (sort) {
        ReviewSort.LATEST -> matching
        ReviewSort.RATING -> matching.sortedByDescending { it.rating }
        ReviewSort.PHOTO_ONLY -> matching.filter { it.hasPhotoRecord }
    }
}

@HiltViewModel
class InboxViewModel @Inject constructor(private val inbox: InboxRepository) : ViewModel() {
    private val _items = MutableStateFlow<LoadState<List<InboxItem>>>(LoadState.Pending)
    val items: StateFlow<LoadState<List<InboxItem>>> = _items.asStateFlow()

    init { reload() }

    fun reload() {
        viewModelScope.loadInto(_items) { inbox.items() }
    }

    private val _notice = MutableStateFlow<String?>(null)
    /** 사용자에게 알릴 실패 문구. 화면이 토스트로 보여 준 뒤 [noticeShown]을 부른다. */
    val notice: StateFlow<String?> = _notice.asStateFlow()

    fun noticeShown() { _notice.value = null }

    private fun setUnread(id: String, unread: Boolean) {
        _items.updateLoaded { list -> list.map { if (it.id == id) it.copy(unread = unread) else it } }
    }

    /** 알림을 읽음으로 바꾼다. 서버가 받지 못하면 안 읽음으로 되돌리고 실패를 알린다. */
    fun markRead(item: InboxItem) {
        if (!item.unread) return
        setUnread(item.id, unread = false)
        viewModelScope.launch {
            try {
                inbox.markRead(item.id)
                confirmedRead += item.id
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // 그 사이 '모두 읽음'이 서버에 반영됐으면 되돌리지 않는다.
                if (item.id !in confirmedRead) setUnread(item.id, unread = true)
                _notice.value = "알림을 읽음으로 바꾸지 못했어요. 다시 시도해 주세요."
            }
        }
    }

    /** 서버가 읽음으로 받은 알림. '모두 읽음'이 실패해도 이 알림들은 안 읽음으로 되돌리지 않는다. */
    private val confirmedRead = mutableSetOf<String>()

    /**
     * 모두 읽음. 서버가 받지 못하면 이번에 바꾼 알림만 안 읽음으로 되돌리고 실패를 알린다.
     * 누르기 전 목록 통째로 되돌리면 그 사이 새로 받은 목록이나 따로 읽은 알림까지 덮는다.
     */
    fun markAllRead() {
        val loaded = _items.value.dataOrNull ?: return
        val allLoaded = loaded.map { it.id }.toSet()
        val changed = loaded.filter { it.unread }.map { it.id }.toSet()
        if (changed.isEmpty()) return
        _items.updateLoaded { list -> list.map { if (it.id in changed) it.copy(unread = false) else it } }
        viewModelScope.launch {
            try {
                inbox.markAllRead()
                // 진행 중이던 개별 읽기가 뒤늦게 실패해도 안 읽음으로 되돌리지 않게 당시 불러온 전체를 확정한다.
                confirmedRead += allLoaded
                _items.updateLoaded { list -> list.map { if (it.id in allLoaded) it.copy(unread = false) else it } }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                val restore = changed - confirmedRead
                _items.updateLoaded { list -> list.map { if (it.id in restore) it.copy(unread = true) else it } }
                _notice.value = "모두 읽음으로 바꾸지 못했어요. 다시 시도해 주세요."
            }
        }
    }
}

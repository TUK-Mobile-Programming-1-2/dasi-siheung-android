package com.dasisiheung.android.feature.explore

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dasisiheung.android.core.data.LoadState
import com.dasisiheung.android.core.data.dataOrNull
import com.dasisiheung.android.core.data.explore.ApplicationDraft
import com.dasisiheung.android.core.data.explore.ApplicationRepository
import com.dasisiheung.android.core.data.explore.Review
import com.dasisiheung.android.core.data.explore.Space
import com.dasisiheung.android.core.data.explore.SpaceRepository
import com.dasisiheung.android.core.data.loadInto
import com.dasisiheung.android.core.data.remote.ApiException
import com.dasisiheung.android.core.data.tryOrNull
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

internal sealed interface FavoriteToggleOutcome {
    data object Added : FavoriteToggleOutcome
    data object Removed : FavoriteToggleOutcome
    data class Failed(val message: String) : FavoriteToggleOutcome
}

internal suspend fun SpaceRepository.toggleFavoriteResult(spaceId: String): FavoriteToggleOutcome {
    val wasFavorite = spaceId in favorites.value
    val fallbackError = if (wasFavorite) {
        "찜을 해제하지 못했어요. 잠시 뒤 다시 시도해 주세요."
    } else {
        "찜한 공간에 추가하지 못했어요. 잠시 뒤 다시 시도해 주세요."
    }
    return try {
        val nowFavorite = toggleFavorite(spaceId)
        when {
            nowFavorite == wasFavorite -> FavoriteToggleOutcome.Failed(fallbackError)
            nowFavorite -> FavoriteToggleOutcome.Added
            else -> FavoriteToggleOutcome.Removed
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: ApiException) {
        FavoriteToggleOutcome.Failed(e.message.ifBlank { fallbackError })
    } catch (_: Exception) {
        FavoriteToggleOutcome.Failed(fallbackError)
    }
}

// ── USR-03 공간 상세 ────────────────────────────────────────

@HiltViewModel
class SpaceDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val spaces: SpaceRepository,
    private val applications: ApplicationRepository,
    private val conditions: SearchConditions,
) : ViewModel() {
    private val id: String = savedStateHandle[ExploreRoutes.ARG_ID] ?: ""
    private val _space = MutableStateFlow<LoadState<Space>>(LoadState.Pending)
    val space: StateFlow<LoadState<Space>> = _space.asStateFlow()
    val favorites = spaces.favorites
    val dates = conditions.dates.asStateFlow()
    private val _booked = MutableStateFlow(emptySet<LocalDate>())
    val booked: StateFlow<Set<LocalDate>> = _booked.asStateFlow()
    private val _recentReviews = MutableStateFlow<LoadState<List<Review>>>(LoadState.Pending)
    val recentReviews: StateFlow<LoadState<List<Review>>> = _recentReviews.asStateFlow()

    /** 서버가 '없는 공간'이라고 답했는지. true면 다시 불러와도 같으므로 없는 페이지를, false인 실패는 '다시 시도'를 보여 준다. */
    private val _notFound = MutableStateFlow(false)
    val notFound: StateFlow<Boolean> = _notFound.asStateFlow()

    /** 찜 추가/해제 결과를 화면에 한 번 알릴 토스트 문구. */
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    private val _messageIsError = MutableStateFlow(false)
    val messageIsError: StateFlow<Boolean> = _messageIsError.asStateFlow()
    fun consumeMessage() { _message.value = null }

    init {
        load()
    }

    /** 불러오기 실패(네트워크 등) 뒤 '다시 시도'. 불러오는 중이면 무시한다. */
    fun retry() {
        if (_space.value == LoadState.Failed) load()
    }

    private fun load() {
        _notFound.value = false
        viewModelScope.loadInto(_space) {
            val detail = spaces.space(id) ?: run { _notFound.value = true; throw NoSuchElementException("space $id") }
            loadRecentReviews()
            detail
        }
        viewModelScope.launch { tryOrNull { spaces.bookedDates(id) }?.let { _booked.value = it } }
    }

    fun loadRecentReviews() {
        viewModelScope.loadInto(_recentReviews) { spaces.recentReviews(id) }
    }

    /**
     * 이 공간 신청에 쓸 날짜. 이용 날짜 표시(홈·신청)만 바꾸고 검색 조건은 건드리지 않는다.
     * 바꾸면 뒤에 있는 탐색 목록이 처음부터 다시 불러와, 돌아갔을 때 보던 위치·목록이 사라진다.
     */
    fun setDates(start: LocalDate, end: LocalDate) {
        conditions.dates.value = start to end
        datesPicked = true
    }

    /** 이 화면에서 사용자가 날짜를 직접 골랐는지. 골랐으면 신청서에 저장된 예전 날짜보다 우선한다. */
    private var datesPicked = false
    private var togglingFavorite = false

    fun toggleFavorite() {
        if (togglingFavorite) return
        togglingFavorite = true
        viewModelScope.launch {
            try {
                when (val outcome = spaces.toggleFavoriteResult(id)) {
                    FavoriteToggleOutcome.Added -> {
                        _messageIsError.value = false
                        _message.value = "찜한 공간에 추가했어요"
                    }
                    FavoriteToggleOutcome.Removed -> Unit
                    is FavoriteToggleOutcome.Failed -> {
                        _messageIsError.value = true
                        _message.value = outcome.message
                    }
                }
            } finally {
                togglingFavorite = false
            }
        }
    }

    fun focusOnMap() {
        conditions.mapFocusSpaceId.value = id
    }

    /** '신청하기': 작성 중 신청서를 열고 고른 날짜·인원을 미리 채운다. */
    fun startApply() {
        applications.startDraft(id)
        val loaded = _space.value.dataOrNull
        val maxCap = loaded?.capacity?.takeIf { it > 0 }?.coerceAtMost(200) ?: 200
        val defaultActivity = loaded?.activities?.firstOrNull()
        val (s, e) = conditions.dates.value
        applications.updateDraft {
            // 기기에 저장된 초안이 있으면 그 내용을 지킨다. 날짜만은 이 화면에서 방금 고른 것이 우선이다.
            // 아무것도 안 쓴 초안(날짜 말고는 기본값)일 때만 홈의 인원을 채운다. 지난 날짜로 비워진 초안의 인원은 그대로 둔다.
            val pristine = it.copy(start = null, end = null) == ApplicationDraft(it.spaceId)
            val useScreenDates = datesPicked || it.start == null
            it.copy(
                start = if (useScreenDates) s else it.start,
                end = if (useScreenDates) e else it.end,
                people = if (pristine) conditions.people.value.coerceIn(1, maxCap) else it.people,
                activityType = it.activityType ?: defaultActivity,
            )
        }
    }
}

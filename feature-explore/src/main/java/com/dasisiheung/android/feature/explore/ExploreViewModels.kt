package com.dasisiheung.android.feature.explore

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dasisiheung.android.core.data.LoadState
import com.dasisiheung.android.core.data.explore.ActivityType
import com.dasisiheung.android.core.data.explore.Application
import com.dasisiheung.android.core.data.explore.ApplicationDraft
import com.dasisiheung.android.core.data.explore.ApplicationRepository
import com.dasisiheung.android.core.data.explore.BeforeAfter
import com.dasisiheung.android.core.data.explore.CancelResult
import com.dasisiheung.android.core.data.explore.ChatMessage
import com.dasisiheung.android.core.data.explore.ChatRoom
import com.dasisiheung.android.core.data.explore.ChatRoomRepository
import com.dasisiheung.android.core.data.explore.InboxItem
import com.dasisiheung.android.core.data.explore.InboxRepository
import com.dasisiheung.android.core.data.explore.PriceAgreement
import com.dasisiheung.android.core.data.explore.Region
import com.dasisiheung.android.core.data.explore.Review
import com.dasisiheung.android.core.data.explore.ReviewSort
import com.dasisiheung.android.core.data.explore.ReviewSummary
import com.dasisiheung.android.core.data.explore.Space
import com.dasisiheung.android.core.data.explore.SpaceFilter
import com.dasisiheung.android.core.data.explore.SpaceRepository
import com.dasisiheung.android.core.data.explore.SpaceSort
import com.dasisiheung.android.core.data.explore.ThemeArea
import com.dasisiheung.android.core.data.loadInto
import com.dasisiheung.android.core.data.remote.ApiException
import com.dasisiheung.android.core.data.tryOrNull
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import javax.inject.Inject
import javax.inject.Singleton

/*
 * 03 탐색·신청 ViewModel 모음. 화면(…Content)은 여기서 만든 상태만 받아 그린다.
 */

// ── 공통: 검색 조건 ─────────────────────────────────────────

/**
 * 홈·탐색 목록·필터·지도가 함께 보는 검색 조건(필터·정렬·이용 날짜·인원).
 * 화면을 오가도 조건이 그대로 남도록 앱 전체에 하나만 둔다.
 */
@Singleton
class SearchConditions @Inject constructor() {
    val filter = MutableStateFlow(SpaceFilter())
    val sort = MutableStateFlow(SpaceSort.LATEST)
    /** 홈 검색 블록·공간 상세의 이용 날짜. 기본은 가장 가까운 토~월 3일. */
    val dates = MutableStateFlow(defaultDates())
    val people = MutableStateFlow(20)

    /** 로그아웃·계정 전환 때 이전 계정의 검색 조건을 비운다. */
    fun reset() {
        filter.value = SpaceFilter()
        sort.value = SpaceSort.LATEST
        dates.value = defaultDates()
        people.value = 20
    }

    private fun defaultDates(): Pair<LocalDate, LocalDate> {
        val sat = LocalDate.now().with(TemporalAdjusters.next(DayOfWeek.SATURDAY))
        return sat to sat.plusDays(2)
    }
}

// ── USR-01 홈 ───────────────────────────────────────────────

data class HomeState(
    val popular: LoadState<List<Space>> = LoadState.Pending,
    val nearby: List<Space> = emptyList(),
    val beforeAfter: List<BeforeAfter> = emptyList(),
    val region: Region? = null,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val spaces: SpaceRepository,
    private val conditions: SearchConditions,
) : ViewModel() {
    private val popular = MutableStateFlow<LoadState<List<Space>>>(LoadState.Pending)
    private val _state = MutableStateFlow(HomeState())
    val state: StateFlow<HomeState> = _state.asStateFlow()
    val favorites = spaces.favorites
    val dates = conditions.dates.asStateFlow()
    val people = conditions.people.asStateFlow()

    init {
        viewModelScope.loadInto(popular) { spaces.popular() }
        viewModelScope.launch { popular.collect { p -> _state.update { it.copy(popular = p) } } }
        viewModelScope.launch { _state.update { it.copy(beforeAfter = spaces.beforeAfter()) } }
        selectRegion(null)
    }

    /** '우리 동네 공간' 지역 칩. */
    fun selectRegion(region: Region?) = viewModelScope.launch {
        _state.update { it.copy(region = region) }
        tryOrNull { spaces.nearby(region) }?.let { list -> _state.update { it.copy(nearby = list) } }
    }

    fun setDates(start: LocalDate, end: LocalDate) { conditions.dates.value = start to end }
    /** 고른 인원은 검색 조건(수용 인원)으로도 쓴다. */
    fun setPeople(n: Int) {
        conditions.people.value = n
        conditions.filter.update { it.copy(headcount = n) }
    }

    /** 찜을 켜고 끈다. 켜졌으면 [onAdded](TOAST 찜 추가). */
    fun toggleFavorite(id: String, onAdded: () -> Unit) = viewModelScope.launch { if (spaces.toggleFavorite(id)) onAdded() }

    /** 카테고리·검색창으로 탐색 목록에 들어갈 때 조건을 정한다. */
    fun searchKeyword(keyword: String) = conditions.filter.update { it.copy(keyword = keyword) }
}

// ── USR-01 공간 탐색 목록 ───────────────────────────────────

data class ExploreListState(
    val first: LoadState<Unit> = LoadState.Pending,
    val items: List<Space> = emptyList(),
    val total: Int = 0,
    val hasMore: Boolean = false,
    /** 다음 페이지를 불러오는 중이면 목록 끝에 스켈레톤 카드 1개(USR-01 목록 · 지연 로딩). */
    val loadingMore: Boolean = false,
)

@HiltViewModel
class ExploreListViewModel @Inject constructor(
    private val spaces: SpaceRepository,
    private val conditions: SearchConditions,
) : ViewModel() {
    private val _state = MutableStateFlow(ExploreListState())
    val state: StateFlow<ExploreListState> = _state.asStateFlow()
    val filter = conditions.filter.asStateFlow()
    val sort = conditions.sort.asStateFlow()
    val favorites = spaces.favorites
    val recentSearches = spaces.recentSearches
    private var page = 0
    private var job: Job? = null

    init {
        // 조건(필터·정렬)이 바뀌면 첫 페이지부터 다시 불러온다.
        viewModelScope.launch { combine(conditions.filter, conditions.sort) { f, s -> f to s }.collect { reload() } }
    }

    fun reload() {
        job?.cancel()
        page = 0
        val first = MutableStateFlow<LoadState<Unit>>(LoadState.Pending)
        job = viewModelScope.launch {
            launch { first.collect { f -> _state.update { it.copy(first = f) } } }
            loadInto(first) {
                val p = spaces.search(conditions.filter.value, conditions.sort.value, 0)
                _state.update { it.copy(items = p.items, total = p.total, hasMore = p.hasMore, loadingMore = false) }
            }
        }
    }

    /** 끝에서 3개 남았을 때 부른다(정의서 로딩 정책). */
    fun loadMore() {
        val s = _state.value
        if (!s.hasMore || s.loadingMore || s.first !is LoadState.Loaded) return
        _state.update { it.copy(loadingMore = true) }
        viewModelScope.launch {
            runCatching { spaces.search(conditions.filter.value, conditions.sort.value, page + 1) }
                .onSuccess { p ->
                    page++
                    _state.update { it.copy(items = it.items + p.items, hasMore = p.hasMore, loadingMore = false) }
                }
                .onFailure { _state.update { it.copy(loadingMore = false) } }
        }
    }

    fun search(keyword: String) {
        spaces.addRecentSearch(keyword)
        conditions.filter.update { it.copy(keyword = keyword.trim()) }
    }

    fun updateFilter(transform: (SpaceFilter) -> SpaceFilter) = conditions.filter.update(transform)
    fun setSort(sort: SpaceSort) { conditions.sort.value = sort }
    fun removeRecent(keyword: String) = spaces.removeRecentSearch(keyword)
    fun clearRecent() = spaces.clearRecentSearches()
    fun toggleFavorite(id: String, onAdded: () -> Unit) = viewModelScope.launch { if (spaces.toggleFavorite(id)) onAdded() }
}

// ── USR-01-FILTER 다면 필터 ─────────────────────────────────

@HiltViewModel
class FilterViewModel @Inject constructor(
    private val spaces: SpaceRepository,
    private val conditions: SearchConditions,
) : ViewModel() {
    /** 화면 안에서 고치는 사본. '공간 n곳 보기'를 눌러야 목록에 반영된다. */
    private val _draft = MutableStateFlow(conditions.filter.value)
    val draft: StateFlow<SpaceFilter> = _draft.asStateFlow()
    private val _count = MutableStateFlow<Int?>(null)
    /** 지금 조건에 맞는 공간 수(하단 버튼 '공간 n곳 보기'). */
    val count: StateFlow<Int?> = _count.asStateFlow()
    private var countJob: Job? = null

    init { recount() }

    fun update(transform: (SpaceFilter) -> SpaceFilter) {
        _draft.update(transform)
        recount()
    }

    /** 초기화(USR-01-FILTER 필터 초기화). 검색어는 남긴다. */
    fun reset() = update { SpaceFilter(keyword = it.keyword, headcount = it.headcount) }

    fun apply() { conditions.filter.value = _draft.value }

    private fun recount() {
        countJob?.cancel()
        countJob = viewModelScope.launch { tryOrNull { spaces.search(_draft.value, SpaceSort.LATEST, 0).total }?.let { _count.value = it } }
    }
}

// ── USR-02 지도 ─────────────────────────────────────────────

data class MapState(val spaces: List<Space> = emptyList(), val region: Region? = null, val selectedId: String? = null) {
    val selected: Space? get() = spaces.firstOrNull { it.id == selectedId }
}

@HiltViewModel
class MapViewModel @Inject constructor(
    private val spaces: SpaceRepository,
    private val conditions: SearchConditions,
) : ViewModel() {
    private val _state = MutableStateFlow(MapState())
    val state: StateFlow<MapState> = _state.asStateFlow()

    init { selectRegion(null) }

    /** 지역 칩. '시흥시 전체'는 null. */
    fun selectRegion(region: Region?) = viewModelScope.launch {
        val filter = conditions.filter.value.copy(regions = setOfNotNull(region))
        val list = tryOrNull { spaces.search(filter, SpaceSort.LATEST, 0, pageSize = 50).items } ?: return@launch
        _state.value = MapState(list, region, list.firstOrNull()?.id)
    }

    /** 마커를 누르면 아래 미리보기 카드가 그 공간으로 바뀐다. */
    fun select(id: String) = _state.update { it.copy(selectedId = id) }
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

    init {
        viewModelScope.loadInto(_space) { checkNotNull(spaces.space(id)) }
        viewModelScope.launch { tryOrNull { spaces.bookedDates(id) }?.let { _booked.value = it } }
    }

    fun setDates(start: LocalDate, end: LocalDate) { conditions.dates.value = start to end }
    fun toggleFavorite(onAdded: () -> Unit) = viewModelScope.launch { if (spaces.toggleFavorite(id)) onAdded() }

    /** '신청하기': 작성 중 신청서를 열고 고른 날짜·인원을 미리 채운다. */
    fun startApply() {
        applications.startDraft(id)
        val (s, e) = conditions.dates.value
        applications.updateDraft { if (it.start == null) it.copy(start = s, end = e, people = conditions.people.value) else it }
    }
}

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
        setSort(ReviewSort.LATEST)
    }

    fun setSort(s: ReviewSort) {
        _sort.value = s
        viewModelScope.loadInto(_reviews) { spaces.reviews(id, s) }
    }
}

@HiltViewModel
class InboxViewModel @Inject constructor(private val inbox: InboxRepository) : ViewModel() {
    private val _items = MutableStateFlow<LoadState<List<InboxItem>>>(LoadState.Pending)
    val items: StateFlow<LoadState<List<InboxItem>>> = _items.asStateFlow()

    init { viewModelScope.loadInto(_items) { inbox.items() } }
}

// ── APP-01~03 이용 신청 ─────────────────────────────────────

/** 신청서 보내기 단계(APP 신청서 보내는 중 · APP 신청 실패). */
enum class SubmitPhase { Editing, Sending, Failed }

/** 활동 계획서 최대 글자 수. */
/** 서버 기준: 활동 계획은 최대 2000자(openapi3.yaml). */
const val PLAN_MAX = 2_000

/**
 * 신청 3단계가 함께 쓴다. 작성 중 내용은 [ApplicationRepository.draft]에 있어 단계를 오가도 남는다.
 */
@HiltViewModel
class ApplyViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val spaces: SpaceRepository,
    private val applications: ApplicationRepository,
) : ViewModel() {
    private val spaceId: String = savedStateHandle[ExploreRoutes.ARG_ID] ?: ""
    private val _space = MutableStateFlow<Space?>(null)
    val space: StateFlow<Space?> = _space.asStateFlow()
    private val _booked = MutableStateFlow(emptySet<LocalDate>())
    val booked: StateFlow<Set<LocalDate>> = _booked.asStateFlow()
    val draft: StateFlow<ApplicationDraft?> = applications.draft
    private val _phase = MutableStateFlow(SubmitPhase.Editing)
    val phase: StateFlow<SubmitPhase> = _phase.asStateFlow()
    /** 신청서 오류는 '다음'을 누른 뒤에만 보인다(Figma 구현 메모). */
    private val _showErrors = MutableStateFlow(false)
    val showErrors: StateFlow<Boolean> = _showErrors.asStateFlow()

    init {
        applications.startDraft(spaceId)
        viewModelScope.launch { _space.value = tryOrNull { spaces.space(spaceId) } }
        viewModelScope.launch { tryOrNull { spaces.bookedDates(spaceId) }?.let { _booked.value = it } }
    }

    fun update(transform: (ApplicationDraft) -> ApplicationDraft) = applications.updateDraft(transform)

    /** APP-02 '다음': 필수 항목이 비면 오류를 켜고 false. */
    fun validateForm(): Boolean {
        val ok = draft.value?.let { formErrors(it, _space.value?.negotiable != false).isEmpty() } == true
        _showErrors.value = !ok
        return ok
    }

    fun saveDraft(onSaved: () -> Unit) = viewModelScope.launch { applications.saveDraft(); onSaved() }

    /** APP-03 '신청하기'. 성공하면 [onDone](신청 id), 실패하면 APP 신청 실패 화면(입력은 남는다). */
    fun submit(onDone: (String) -> Unit) = viewModelScope.launch {
        _phase.value = SubmitPhase.Sending
        runCatching { applications.submit() }
            .onSuccess { _phase.value = SubmitPhase.Editing; onDone(it.id) }
            .onFailure { _phase.value = SubmitPhase.Failed }
    }

    fun backToEditing() { _phase.value = SubmitPhase.Editing }
}

/** 신청서 필수 항목 오류. 키는 항목 이름. */
internal fun formErrors(d: ApplicationDraft, negotiable: Boolean = true): Map<String, String> = buildMap {
    if (!d.noticeChecked) put("notice", "안내를 확인해 주세요")
    if (d.purpose.isBlank()) put("purpose", "활동 분류와 목적을 적어 주세요")
    if (d.plan.isBlank()) put("plan", "활동 계획서를 적어 주세요")
    // 가격 협의를 받지 않는 공간은 정가로만 신청하므로 희망 대관료를 받지 않는다.
    if (negotiable && d.price.isBlank()) put("price", "희망 대관료를 적어 주세요")
}

// ── USR-05 신청 상태 · CANCEL ───────────────────────────────

/** 신청 상세에서 띄우는 확인창. */
enum class StatusDialog { CancelApplication, CancelReservation, NeedsNegotiation, AcceptOffer, CounterOffer }

@HiltViewModel
class ApplicationStatusViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val applications: ApplicationRepository,
) : ViewModel() {
    private val id: String = savedStateHandle[ExploreRoutes.ARG_ID] ?: ""
    private val _app = MutableStateFlow<LoadState<Application>>(LoadState.Pending)
    val app: StateFlow<LoadState<Application>> = _app.asStateFlow()
    private val _dialog = MutableStateFlow<StatusDialog?>(null)
    val dialog: StateFlow<StatusDialog?> = _dialog.asStateFlow()
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    init { viewModelScope.loadInto(_app) { checkNotNull(applications.application(id)) } }

    fun showDialog(d: StatusDialog?) { _dialog.value = d }

    /** 제안을 수락·역제안했는데 서버가 거절했을 때 화면에 한 번 알릴 문구. */
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    fun consumeMessage() { _message.value = null }

    /** 제공자가 보낸 제안 수락. 성공하면 신청을 다시 받아 합의 상태를 보여 준다. */
    fun acceptOffer() = respond("제안을 수락했어요. 합의한 금액으로 진행돼요.") { applications.acceptOffer(id) }

    /** 제공자의 제안에 다시 제안(역제안). */
    fun counterOffer(amount: Int, note: String) = respond("다시 제안을 보냈어요. 제공자의 답변을 기다려요.") { applications.counterOffer(id, amount, note) }

    private fun respond(success: String, call: suspend () -> Application) = viewModelScope.launch {
        if (_busy.value) return@launch
        _busy.value = true
        try {
            call()
            // 제안 내역·협상 상태는 서버 값으로 다시 받는다.
            applications.application(id)?.let { _app.value = LoadState.Loaded(it) }
            _message.value = success
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiException) {
            _message.value = e.message
        } catch (e: Exception) {
            _message.value = "처리하지 못했어요. 잠시 뒤 다시 시도해 주세요."
        } finally {
            _busy.value = false
        }
    }

    /** '신청 취소하기' → 확인창 → 취소(CANCEL 신청 취소 완료). */
    fun cancelApplication(onDone: () -> Unit) = viewModelScope.launch {
        _dialog.value = null
        _busy.value = true
        runCatching { applications.cancelApplication(id) }.onSuccess { onDone() }
        _busy.value = false
    }

    /** '예약 취소하기' → 확인창 → 3일 전이면 취소, 지났으면 '제공자와 협의가 필요해요'. */
    fun cancelReservation(onDone: () -> Unit) = viewModelScope.launch {
        _dialog.value = null
        _busy.value = true
        val result = runCatching { applications.cancelReservation(id) }.getOrNull()
        _busy.value = false
        when (result) {
            CancelResult.CANCELED -> onDone()
            CancelResult.NEEDS_NEGOTIATION -> _dialog.value = StatusDialog.NeedsNegotiation
            null -> Unit
        }
    }
}

/** 대화방이 열려 있는 동안 새 메시지를 묻는 간격(서버 안내: 5초). */
const val CHAT_POLL_MS = 5_000L

// ── USR-06 1:1 대화방 ───────────────────────────────────────

@HiltViewModel
class ChatRoomViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val rooms: ChatRoomRepository,
    private val applications: ApplicationRepository,
) : ViewModel() {
    private val id: String = savedStateHandle[ExploreRoutes.ARG_ID] ?: ""
    private val _room = MutableStateFlow<LoadState<ChatRoom>>(LoadState.Pending)
    val room: StateFlow<LoadState<ChatRoom>> = _room.asStateFlow()
    private val _input = MutableStateFlow("")
    val input: StateFlow<String> = _input.asStateFlow()
    /** 대화에 묶인 신청. 가격 제안 시트의 '이용 기간'에 쓴다. */
    private val _application = MutableStateFlow<Application?>(null)
    val application: StateFlow<Application?> = _application.asStateFlow()
    /** 차단하면 서로 메시지를 보낼 수 없다(BLOCK 차단 확인). */
    private val _blocked = MutableStateFlow(false)
    val blocked: StateFlow<Boolean> = _blocked.asStateFlow()

    /** 보내기·가격 제안이 실패했을 때 화면에 한 번 알릴 문구. */
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()
    fun consumeError() { _error.value = null }

    init {
        viewModelScope.loadInto(_room) { rooms.room(id) }
        viewModelScope.launch {
            room.collect { s ->
                // 이전에 차단한 상대면 들어오자마자 입력을 막는다.
                if ((s as? LoadState.Loaded)?.data?.blocked == true) _blocked.value = true
                val appId = (s as? LoadState.Loaded)?.data?.applicationId ?: return@collect
                if (_application.value?.id != appId) _application.value = tryOrNull { applications.application(appId) }
            }
        }
    }

    /** 새 메시지를 한 번 물어본다. 화면이 보이는 동안 [CHAT_POLL_MS]마다 화면이 부른다(서버는 웹소켓 없이 5초 폴링을 안내한다). */
    suspend fun pollNewMessages() {
        val loaded = (_room.value as? LoadState.Loaded)?.data ?: return
        val fresh = tryOrNull { rooms.newMessages(id, loaded.messages.lastOrNull()?.id) }.orEmpty()
        if (fresh.isNotEmpty()) appendMessages(fresh)
        // 내 메시지가 있을 때만 상대의 읽음 위치를 다시 확인한다(서버가 안 주면 null이라 아무 일도 없다).
        if (loaded.messages.any { it.mine } || fresh.any { it.mine }) {
            val read = tryOrNull { rooms.counterpartLastRead(id) }
            if (read != null) _room.update { s ->
                if (s is LoadState.Loaded && s.data.counterpartLastReadMessageId != read) LoadState.Loaded(s.data.copy(counterpartLastReadMessageId = read)) else s
            }
        }
    }

    private fun appendMessages(list: List<ChatMessage>) = _room.update { s ->
        if (s !is LoadState.Loaded) s else {
            val known = s.data.messages.map { it.id }.toSet()
            LoadState.Loaded(s.data.copy(messages = s.data.messages + list.filter { it.id !in known }))
        }
    }

    fun onInput(v: String) { _input.value = v.take(1_000) }

    /** 보내기(USR-06 메시지 보낸 뒤). */
    fun send() {
        val text = _input.value.trim()
        if (text.isEmpty() || _blocked.value) return
        _input.value = ""
        viewModelScope.launch {
            var blockedMessage: String? = null
            val msg = try {
                rooms.send(id, text)
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                // 한 사람이라도 차단했으면 서버가 403 BLOCKED_MEMBER로 막는다(누가 차단했는지는 알려 주지 않는다).
                if (e.code == "BLOCKED_MEMBER") blockedMessage = e.message
                null
            } catch (e: Exception) {
                null
            }
            if (msg != null) appendMessages(listOf(msg)) else {
                // 보내지 못했다: 쓰던 글을 돌려 놓는다.
                if (_input.value.isEmpty()) _input.value = text
                _error.value = blockedMessage ?: "메시지를 보내지 못했어요. 잠시 뒤 다시 시도해 주세요."
            }
        }
    }

    /** 가격 제안 보내기 → TOAST 가격 제안 전송. */
    fun proposePrice(price: Int, note: String, onSent: () -> Unit) = viewModelScope.launch {
        try {
            rooms.proposePrice(id, price, note)
            onSent()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _error.value = (e as? ApiException)?.message ?: "가격 제안을 보내지 못했어요. 잠시 뒤 다시 시도해 주세요."
        }
    }

    /** 차단하기 → TOAST 차단 완료. */
    fun block(onBlocked: () -> Unit) = viewModelScope.launch {
        if (tryOrNull { rooms.block(id) } == null) {
            _error.value = "차단하지 못했어요. 잠시 뒤 다시 시도해 주세요."
            return@launch
        }
        _blocked.value = true
        _input.value = ""
        onBlocked()
    }

    /** '제안 동의하고 신청서 고치기' → CHAT 가격 합의 반영. */
    fun acceptAgreement(onApplied: (applicationId: String, agreement: PriceAgreement) -> Unit) = viewModelScope.launch {
        val r = (_room.value as? LoadState.Loaded)?.data ?: return@launch
        val appId = r.applicationId ?: return@launch
        val agreement = r.agreement ?: return@launch
        if (tryOrNull { applications.applyAgreement(appId, agreement) } == null) {
            _error.value = "제안을 반영하지 못했어요. 잠시 뒤 다시 시도해 주세요."
            return@launch
        }
        onApplied(appId, agreement)
    }
}
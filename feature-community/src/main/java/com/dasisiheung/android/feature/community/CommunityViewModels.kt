package com.dasisiheung.android.feature.community

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dasisiheung.android.core.data.LoadState
import com.dasisiheung.android.core.data.dataOrNull
import com.dasisiheung.android.core.data.updateLoaded
import com.dasisiheung.android.core.data.community.Comment
import com.dasisiheung.android.core.data.community.CommunityRepository
import com.dasisiheung.android.core.data.community.FeedFilter
import com.dasisiheung.android.core.data.community.Post
import com.dasisiheung.android.core.data.community.PostCategory
import com.dasisiheung.android.core.data.community.PostDetail
import com.dasisiheung.android.core.data.community.PostCreationUnconfirmed
import com.dasisiheung.android.core.data.community.PostDraft
import com.dasisiheung.android.core.data.community.PostPhotosIncomplete
import com.dasisiheung.android.core.data.launchSkeletonTimer
import com.dasisiheung.android.core.data.tryOrNull
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject

/*
 * 04 커뮤니티 ViewModel 모음. 화면(…Content)은 여기서 만든 상태만 받아 그린다.
 */

// ── COMM-01 동네생활 피드 ───────────────────────────────────

data class FeedState(
    val first: LoadState<Unit> = LoadState.Pending,
    val items: List<Post> = emptyList(),
    val hasMore: Boolean = false,
    /** 다음 글을 불러오는 중이면 목록 끝에 '다음 게시글을 불러오는 중…'. */
    val loadingMore: Boolean = false,
    /** 다음 글 불러오기에 실패하면 목록 끝에 '다시 시도' 버튼. */
    val moreFailed: Boolean = false,
)

@HiltViewModel
class FeedViewModel @Inject constructor(private val repo: CommunityRepository) : ViewModel() {
    private val _filter = MutableStateFlow(FeedFilter())
    val filter: StateFlow<FeedFilter> = _filter.asStateFlow()
    private val _state = MutableStateFlow(FeedState())
    val state: StateFlow<FeedState> = _state.asStateFlow()
    val neighborhood: String = repo.neighborhood

    private var page = 0
    private var job: Job? = null

    init {
        reload()
        // 글을 올리거나 지운 뒤 피드로 돌아오면 새로 불러온다.
        viewModelScope.launch { repo.revision.drop(1).collect { reload() } }
    }

    /** 분류 칩. 분류를 바꾸면 거래 방식 하위 필터는 '전체'로 돌아간다. */
    fun selectCategory(category: PostCategory?) {
        if (_filter.value.category == category) return
        _filter.update { it.copy(category = category) }
        reload()
    }

    /** 제목·본문 검색. 빈 검색어면 검색을 풀고 전체 피드로 돌아간다. */
    fun search(keyword: String) {
        val k = keyword.trim().take(50)
        if (_filter.value.keyword == k) return
        _filter.update { it.copy(keyword = k) }
        reload()
    }

    fun reload() {
        job?.cancel()
        page = 0
        val f = _filter.value
        _state.update { it.copy(first = LoadState.Pending, loadingMore = false, moreFailed = false) }
        job = viewModelScope.launch {
            // 정의서 로딩 정책: 300ms 안에 오면 스켈레톤 없이 바로 그린다(깜빡임 방지).
            val skeleton = launchSkeletonTimer {
                _state.update { if (it.first == LoadState.Pending) it.copy(first = LoadState.Skeleton) else it }
            }
            try {
                val p = repo.feed(f, 0)
                _state.update { it.copy(first = LoadState.Loaded(Unit), items = p.items, hasMore = p.hasMore) }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _state.update { it.copy(first = LoadState.Failed) }
            }
            skeleton.cancel()
        }
    }

    /** 목록 끝에 닿으면 부른다(페이징). 실패하면 '다시 시도' 버튼이 뜨고, 그 버튼도 이 함수를 부른다. */
    fun loadMore() {
        val s = _state.value
        if (s.first !is LoadState.Loaded || !s.hasMore || s.loadingMore) return
        _state.update { it.copy(loadingMore = true, moreFailed = false) }
        val f = _filter.value
        job = viewModelScope.launch {
            try {
                val p = repo.feed(f, page + 1)
                page++
                _state.update { it.copy(items = it.items + p.items, hasMore = p.hasMore, loadingMore = false) }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _state.update { it.copy(loadingMore = false, moreFailed = true) }
            }
        }
    }
}

// ── COMM-02 글 상세(내 글 포함) ─────────────────────────────

enum class CommentPageLoadState { Idle, Loading, Failed }

@HiltViewModel
class PostDetailViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val repo: CommunityRepository,
) : ViewModel() {
    private val id: String = checkNotNull(savedState[CommunityRoutes.ARG_ID])
    private val _state = MutableStateFlow<LoadState<PostDetail>>(LoadState.Pending)
    val state: StateFlow<LoadState<PostDetail>> = _state.asStateFlow()
    private val _commentPageLoad = MutableStateFlow(CommentPageLoadState.Idle)
    val commentPageLoad: StateFlow<CommentPageLoadState> = _commentPageLoad.asStateFlow()
    private val _sending = MutableStateFlow(false)
    val sending: StateFlow<Boolean> = _sending.asStateFlow()
    private val _deleting = MutableStateFlow(false)
    val deleting: StateFlow<Boolean> = _deleting.asStateFlow()

    private val detailRequests = Mutex()
    private var nextCommentPage = 1
    // Keep successful submissions visible until their server page has been loaded.
    private var submittedComments = emptyList<Comment>()

    init {
        reload()
        // 내 글을 고치고 돌아오면 스켈레톤 없이 새 내용으로 바꾼다. 지운 글이면 그대로 둔다(곧 화면을 떠난다).
        viewModelScope.launch {
            repo.revision.drop(1).collect {
                detailRequests.withLock {
                    if (_state.value is LoadState.Loaded) tryOrNull { refreshDetail(nextCommentPage) }
                }
            }
        }
    }

    fun reload() {
        viewModelScope.launch {
            detailRequests.withLock {
                _state.value = LoadState.Pending
                if (_commentPageLoad.value == CommentPageLoadState.Failed) {
                    _commentPageLoad.value = CommentPageLoadState.Idle
                }
                val skeleton = launchSkeletonTimer { _state.value = LoadState.Skeleton }
                try {
                    refreshDetail(pagesToLoad = 1)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    _state.value = LoadState.Failed
                } finally {
                    skeleton.cancel()
                }
            }
        }
    }

    private suspend fun refreshDetail(pagesToLoad: Int) {
        val detail = checkNotNull(repo.post(id)) { "not found" }
        val comments = detail.comments.toMutableList()
        var page = 1
        var hasMore = detail.hasMoreComments
        while (page < pagesToLoad && hasMore) {
            val result = repo.comments(detail.post, page)
            comments += result.items
            hasMore = result.hasMore
            page++
        }
        if (_commentPageLoad.value == CommentPageLoadState.Failed && (!hasMore || page != nextCommentPage)) {
            _commentPageLoad.value = CommentPageLoadState.Idle
        }
        nextCommentPage = page
        _state.value = LoadState.Loaded(detail.copy(comments = mergeComments(comments), hasMoreComments = hasMore))
    }

    fun loadMoreComments() {
        val detail = _state.value.dataOrNull ?: return
        if (!detail.hasMoreComments || _commentPageLoad.value == CommentPageLoadState.Loading) return
        _commentPageLoad.value = CommentPageLoadState.Loading
        viewModelScope.launch {
            detailRequests.withLock {
                try {
                    val current = _state.value.dataOrNull ?: return@withLock
                    if (!current.hasMoreComments) return@withLock
                    // 서버는 페이지 번호로만 자른다. 그 사이 앞쪽 댓글이 지워지면 뒤 댓글이 한 칸씩 당겨져 다음 페이지 첫 댓글이
                    // 이전 페이지 끝으로 들어가 빠진다. 이전 페이지도 다시 받아 합치면(같은 id는 한 번) 빠지는 댓글이 없다.
                    val overlapPage = if (nextCommentPage > 0) repo.comments(current.post, nextCommentPage - 1) else null
                    val overlap = overlapPage?.items.orEmpty()
                    // 앞쪽 댓글 삭제로 이전 페이지가 이미 마지막이 됐다면 다음 페이지를 불필요하게 요청하지 않는다.
                    val hasNextPage = overlapPage == null || overlapPage.hasMore
                    val result = if (hasNextPage) repo.comments(current.post, nextCommentPage) else null
                    val submittedIds = submittedComments.mapTo(mutableSetOf(), Comment::id)
                    val pagedComments = current.comments.filterNot { it.id in submittedIds }
                    if (hasNextPage) nextCommentPage++
                    _state.value = LoadState.Loaded(current.copy(
                        comments = mergeComments(pagedComments + overlap + result?.items.orEmpty()),
                        hasMoreComments = result?.hasMore ?: false,
                    ))
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    _commentPageLoad.value = CommentPageLoadState.Failed
                } finally {
                    if (_commentPageLoad.value == CommentPageLoadState.Loading) {
                        _commentPageLoad.value = CommentPageLoadState.Idle
                    }
                }
            }
        }
    }

    private fun mergeComments(pagedComments: List<Comment>): List<Comment> {
        val uniqueComments = pagedComments.distinctBy(Comment::id)
        val loadedIds = uniqueComments.mapTo(mutableSetOf(), Comment::id)
        submittedComments = submittedComments.filterNot { it.id in loadedIds }
        return uniqueComments + submittedComments
    }

    /** 댓글 등록(COMM-02 댓글 등록 후). 성공하면 [onSent]로 입력창을 비운다. */
    fun sendComment(text: String, onSent: () -> Unit) {
        if (_state.value !is LoadState.Loaded || text.isBlank() || _sending.value) return
        _sending.value = true
        viewModelScope.launch {
            try {
                val sent = detailRequests.withLock {
                    val detail = _state.value.dataOrNull ?: return@withLock false
                    val comment = tryOrNull { repo.addComment(id, text.trim()) } ?: return@withLock false
                    if (detail.comments.none { it.id == comment.id }) {
                        submittedComments = submittedComments + comment
                        _state.value = LoadState.Loaded(detail.copy(
                            post = detail.post.copy(commentCount = detail.post.commentCount + 1),
                            comments = detail.comments + comment,
                        ))
                    }
                    true
                }
                if (sent) onSent()
            } finally {
                _sending.value = false
            }
        }
    }

    /** 댓글을 고쳤는데 서버가 거절했을 때 화면에 한 번 알릴 문구. */
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    fun consumeMessage() { _message.value = null }

    /** 내 댓글 수정. 성공하면 목록의 그 댓글만 바꾸고 [onDone]으로 입력창을 비운다. */
    fun editComment(commentId: String, text: String, onDone: () -> Unit) {
        if (text.isBlank() || _sending.value) return
        _sending.value = true
        viewModelScope.launch {
            try {
                detailRequests.withLock {
                    val edited = repo.editComment(commentId, text.trim())
                    val applyEdit: (Comment) -> Comment = { comment ->
                        if (comment.id == commentId) comment.copy(text = edited.text, edited = true) else comment
                    }
                    submittedComments = submittedComments.map(applyEdit)
                    _state.updateLoaded { it.copy(comments = it.comments.map(applyEdit)) }
                }
                onDone()
            } catch (e: CancellationException) {
                throw e
            } catch (e: com.dasisiheung.android.core.data.remote.ApiException) {
                _message.value = e.message
            } catch (e: Exception) {
                _message.value = "댓글을 수정하지 못했어요. 잠시 뒤 다시 시도해 주세요."
            } finally {
                _sending.value = false
            }
        }
    }

    /** 내 글 삭제(POST 게시글 삭제 확인 → 삭제). */
    fun delete(onDeleted: () -> Unit) {
        if (_deleting.value) return
        _deleting.value = true
        viewModelScope.launch {
            try {
                repo.delete(id)
                onDeleted()
            } catch (e: CancellationException) {
                throw e
            } catch (e: com.dasisiheung.android.core.data.remote.ApiException) {
                _message.value = e.message.ifBlank { "게시글을 삭제하지 못했어요. 잠시 뒤 다시 시도해 주세요." }
            } catch (_: Exception) {
                _message.value = "게시글을 삭제하지 못했어요. 잠시 뒤 다시 시도해 주세요."
            } finally {
                _deleting.value = false
            }
        }
    }
}

// ── COMM-03 글쓰기·수정 ─────────────────────────────────────

/** 글쓰기 제출 단계: 쓰는 중 → 올리는 중 → (실패하면) POST 게시글 등록 실패. 성공하면 완료 화면으로 넘어간다. */
enum class SubmitPhase { Editing, Submitting, Failed, CreationUnconfirmed, PhotosUnconfirmed }

@HiltViewModel
class WriteViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val repo: CommunityRepository,
) : ViewModel() {
    private val editId: String? = savedState.get<String>(CommunityRoutes.ARG_ID)?.takeIf { it.isNotEmpty() }
    private val startCategory: PostCategory? =
        PostCategory.entries.firstOrNull { it.name == savedState.get<String>(CommunityRoutes.ARG_CATEGORY) }

    private val _draft = MutableStateFlow(PostDraft(category = startCategory ?: PostCategory.LOCAL_NEWS, editingId = editId))
    val draft: StateFlow<PostDraft> = _draft.asStateFlow()
    private val _phase = MutableStateFlow(SubmitPhase.Editing)
    val phase: StateFlow<SubmitPhase> = _phase.asStateFlow()

    private var original: PostDraft? = null
    val isEdit: Boolean get() = editId != null

    private val _editLoad = MutableStateFlow<LoadState<Unit>>(if (isEdit) LoadState.Pending else LoadState.Loaded(Unit))
    val editLoad = _editLoad.asStateFlow()
    private var editLoadJob: Job? = null

    init { reloadOriginal() }

    fun reloadOriginal() {
        val id = editId ?: return
        if (original != null || editLoadJob?.isActive == true) return
        _editLoad.value = LoadState.Pending
        editLoadJob = viewModelScope.launch {
            val post = tryOrNull { repo.postContent(id) }
            if (post == null) {
                _editLoad.value = LoadState.Failed
                return@launch
            }
            val initial = PostDraft(
                category = post.category, title = post.title, body = post.body,
                editingId = post.id, existingPhotos = post.photoAttachments,
            )
            original = initial
            _draft.value = initial
            _editLoad.value = LoadState.Loaded(Unit)
        }
    }

    fun update(transform: (PostDraft) -> PostDraft) = _draft.update { d ->
        transform(d).let { n ->
            n.copy(
                title = n.title.take(PostDraft.TITLE_MAX),
                body = n.body.take(PostDraft.BODY_MAX),
                photos = n.photos.take((PostDraft.PHOTO_MAX - n.existingPhotos.size).coerceAtLeast(0)),
            )
        }
    }

    /** 뒤로 갈 때 '작성을 그만둘까요?'를 물을지. */
    val needsLeaveConfirm: Boolean
        get() = if (isEdit) original?.let { _draft.value != it } == true else !_draft.value.isEmpty

    fun submit(onDone: (postId: String) -> Unit) {
        val previous = _phase.value
        val snapshot = _draft.value
        if (!snapshot.isComplete || (isEdit && original == null) ||
            (previous != SubmitPhase.Editing && previous != SubmitPhase.Failed)
        ) return
        _phase.value = SubmitPhase.Submitting
        viewModelScope.launch {
            try {
                val post = repo.submit(snapshot)
                _phase.value = SubmitPhase.Editing
                onDone(post.id)
            } catch (e: PostCreationUnconfirmed) {
                _phase.value = SubmitPhase.CreationUnconfirmed
            } catch (e: PostPhotosIncomplete) {
                _draft.value = e.draft
                _phase.value = if (e.needsReview) SubmitPhase.PhotosUnconfirmed else SubmitPhase.Failed
            } catch (e: CancellationException) {
                _phase.compareAndSet(SubmitPhase.Submitting, previous)
                throw e
            } catch (e: Exception) {
                _phase.value = SubmitPhase.Failed
            }
        }
    }

    fun backToEditing() { _phase.compareAndSet(SubmitPhase.Failed, SubmitPhase.Editing) }
}

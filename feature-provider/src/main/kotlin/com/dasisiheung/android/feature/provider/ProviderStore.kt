package com.dasisiheung.android.feature.provider

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import java.time.LocalDate

/**
 * What the parts of [ProviderViewModel] share: one state, one scope, one repository and the session gate. Each part
 * owns its own jobs and tickets. Work that crosses parts (a denial, the session end, navigation) is ordered by the
 * ViewModel alone, which the parts reach through [ProviderCoordinator].
 */
internal class ProviderStore(
    val repo: ProviderRepository,
    val saved: SavedStateHandle,
    /** The ViewModel's scope: ending the session cancels it, and with it every part's work. */
    val scope: CoroutineScope,
    val state: MutableStateFlow<ProviderUiState>,
    val today: () -> LocalDate = ::providerToday,
) {
    /** False once the identity is gone: this ViewModel never works again. */
    var active = true

    /**
     * Request link waiting for a load to settle, so it is judged against a real list. Dropped by any later user
     * navigation; not saved, since a link is a one-shot host event that a recreated host delivers again.
     */
    var deferredLink: String? = null

    /** Bumped per dataset by every completed mutation, so an earlier load cannot overwrite that dataset only. */
    var spacesRevision = 0

    /** Server fields and dates of the space being edited as last read or saved, so a save sends only what changed. */
    var initialDraft: SpaceDraft? = null
    var initialDates: List<String> = emptyList()

    /** The new-space form an edit interrupted; it comes back when the edit ends. */
    var parkedDraft: SpaceDraft? = null

    /** Validation errors belong to the step that raised them, so any in-place screen change clears them. */
    fun replaceTop(screen: ProviderScreen) =
        state.update { it.copy(stack = it.stack.dropLast(1) + screen, draftError = null) }

    /** A host-owned destination (Chat/My) has no host screen wired; the current screen and drafts stay as they are. */
    fun hostUnavailable(tab: ProviderTab) = state.update { it.copy(toast = "${tab.label} 화면은 아직 연결되지 않았어요") }
}

/** The calls a part makes into work that crosses parts. Only the ViewModel knows their order, so it answers them. */
internal interface ProviderCoordinator {
    /** 401/403 on a read: what this account saw must not stay on screen. */
    fun denied(message: String?)
    fun load()
    fun open(screen: ProviderScreen)
    fun back(): Boolean
    /** Drops a running attachment read; the draft keeps what it had. */
    fun cancelAttachmentWork()
    /** Drops a running address lookup. */
    fun cancelGeocoding()
    /** Ends an edit: the form that names a server space goes away, so it can never reach a new registration. */
    fun closeEditing()
}

/**
 * One part of [ProviderViewModel]'s work. It reads the shared store under the ViewModel's own names, so code moved out
 * of the ViewModel reads the same; every call into another part goes through [vm].
 */
internal abstract class ProviderPart(protected val store: ProviderStore, protected val vm: ProviderCoordinator) {
    protected val _state: MutableStateFlow<ProviderUiState> get() = store.state
    protected val repo: ProviderRepository get() = store.repo
    protected val viewModelScope: CoroutineScope get() = store.scope
    protected val active: Boolean get() = store.active
    protected val today: () -> LocalDate get() = store.today
    protected var deferredLink: String?
        get() = store.deferredLink
        set(value) { store.deferredLink = value }

    protected fun replaceTop(screen: ProviderScreen) = store.replaceTop(screen)
    protected fun hostUnavailable(tab: ProviderTab) = store.hostUnavailable(tab)
}

/** What a refused or failed space write tells the user. */
internal fun spaceError(e: Exception) = when (e) {
    is SpaceRefusedException, is ProviderAccessException, is DecisionOutcomeUnknownException -> e.message
    else -> "처리하지 못했어요. 입력한 내용은 그대로 있어요"
}

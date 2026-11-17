package com.dasisiheung.android

import com.dasisiheung.android.core.data.common.AccountRole
import com.dasisiheung.android.core.data.common.FixtureAuthenticatedSession
import com.dasisiheung.android.core.data.common.SessionSnapshot
import com.dasisiheung.android.core.data.common.SignOutOutcome
import com.dasisiheung.android.core.ui.ProviderTabItem
import com.dasisiheung.android.feature.common.CommonNavigator
import com.dasisiheung.android.feature.common.CommonRoutes
import com.dasisiheung.android.feature.provider.ProviderCommonExits
import com.dasisiheung.android.feature.provider.ProviderTab

// DEBUG PREVIEW ONLY. Pure routing/state mapping of the combined provider host; no Android or Compose types so it is
// unit-tested on the JVM. The session is read only as a coherent [SessionSnapshot] (role + scope in one emission).

internal object HostRoutes {
    const val ENTRY = "preview/entry"
    const val PROVIDER = "preview/provider/{scope}"
    const val SIGNED_OUT = "preview/signed-out"
    const val MISMATCH = "preview/wrong-role"
    const val ARG_SCOPE = "scope"
    fun provider(scope: Long) = "preview/provider/$scope"
}

/** What the host may show for the current fixture identity. Anything but [Provider] never mounts provider or common screens. */
internal sealed interface HostGate {
    data class Provider(val scope: Long) : HostGate
    data object SignedOut : HostGate
    data class Mismatch(val role: AccountRole) : HostGate
}

internal fun gateFor(session: SessionSnapshot): HostGate = when (session.role) {
    AccountRole.PROVIDER -> HostGate.Provider(session.scope)
    null -> HostGate.SignedOut
    AccountRole.CREATOR -> HostGate.Mismatch(AccountRole.CREATOR)
}

/**
 * The route to navigate to (clearing the whole back stack, so the previous account's entries and ViewModels are
 * dropped) or null when the right screen is already shown. [providerScope] is the scope of the provider entry that is
 * currently in the stack, if any; a different scope is a different account and is never reused.
 * A null [topRoute] is not an empty stack: currentBackStackEntryAsState initially emits null while NavHost restores
 * its graph. Wait for a real route before deciding to replace the stack and destroy its ViewModel owners.
 */
internal fun destinationFor(gate: HostGate, topRoute: String?, providerScope: Long?): String? = if (topRoute == null) null else when (gate) {
    is HostGate.Provider -> if (providerScope == gate.scope) null else HostRoutes.provider(gate.scope)
    HostGate.SignedOut -> if (topRoute == HostRoutes.SIGNED_OUT) null else HostRoutes.SIGNED_OUT
    is HostGate.Mismatch -> if (topRoute == HostRoutes.MISMATCH) null else HostRoutes.MISMATCH
}

/**
 * Whether the current stack may be composed at all. While the gate and the stack disagree (cleanup by the host's
 * LaunchedEffect is still pending) nothing actionable is composed: no provider route, common graph, bar or gate button.
 * A null/ENTRY route is the blank start destination and is always safe.
 */
internal fun renderable(gate: HostGate, topRoute: String?, providerScope: Long?): Boolean {
    if (topRoute == null || topRoute == HostRoutes.ENTRY) return true
    return when (gate) {
        is HostGate.Provider -> providerScope == gate.scope
        HostGate.SignedOut -> topRoute == HostRoutes.SIGNED_OUT
        is HostGate.Mismatch -> topRoute == HostRoutes.MISMATCH
    }
}

/**
 * The identity a callback was created for, fixed at creation: the exact session snapshot (role AND scope, so a second
 * sign-out or a new same-role account is a different origin) and, for provider-bound callbacks, the id of the provider
 * back-stack entry. Nothing here is ever re-read.
 */
internal data class Origin(val session: SessionSnapshot, val entryId: String?)

/**
 * Delivery-time check for one [Origin]: the callback runs only while the coherent current session AND the live
 * provider entry are still exactly the origin's. Otherwise it is inert — it is never redirected to a newer account.
 */
internal class OriginGuard(
    val origin: Origin,
    val currentSession: () -> SessionSnapshot,
    private val liveEntryId: () -> String?,
) {
    fun isLive() = currentSession() == origin.session && liveEntryId() == origin.entryId
    fun run(action: () -> Unit) { if (isLive()) action() }
    fun <T> run(arg: T, action: (T) -> Unit) { if (isLive()) action(arg) }

    /**
     * For the completion of a sign-out that this origin itself performed (common's `toLogin`): the session has already
     * left the origin snapshot, so liveness is proven by the sign-out receipt instead, and only while the session is
     * still the snapshot that sign-out produced.
     */
    fun <T> runAfterSignOut(arg: T, receipts: SignOutReceipts, action: (T) -> Unit) {
        if (receipts.confirms(origin.session, currentSession())) action(arg)
    }

    companion object {
        /** A guard that is never live: callbacks of a host that has no provider entry yet are inert. */
        fun never() = OriginGuard(
            Origin(SessionSnapshot(null, Long.MAX_VALUE), "none"), { SessionSnapshot(null, Long.MIN_VALUE) }, { null },
        )
    }
}

/**
 * Creates guards for what is RENDERED: [rendered] is the snapshot the screen was composed for, so when the identity
 * changes under an unchanged route (null scope 2 -> 4, CREATOR X -> Y) the host asks for a new guard keyed by it, the
 * old callbacks stay inert and the new screen's callbacks work.
 */
internal class SessionPort(private val currentSession: () -> SessionSnapshot, private val liveEntryId: () -> String?) {
    fun guardFor(rendered: SessionSnapshot, entryId: String?) = OriginGuard(Origin(rendered, entryId), currentSession, liveEntryId)
}

/** The shared bar is drawn by the host only on the two common tab roots; provider roots draw it inside ProviderRoute. */
internal fun hostBarTab(route: String?): ProviderTabItem? = when (route) {
    CommonRoutes.MY -> ProviderTabItem.My
    CommonRoutes.CHAT_LIST -> ProviderTabItem.Chat
    else -> null
}

/** Resolves which bottom navigation tab the host should highlight, or null if the bar should be hidden. */
internal fun hostActiveTab(route: String?, providerTab: ProviderTab?, showsProviderBar: Boolean): ProviderTabItem? = when (route) {
    CommonRoutes.MY -> ProviderTabItem.My
    CommonRoutes.CHAT_LIST -> ProviderTabItem.Chat
    HostRoutes.PROVIDER -> if (showsProviderBar) {
        when (providerTab) {
            ProviderTab.Requests -> ProviderTabItem.Requests
            else -> ProviderTabItem.MySpace
        }
    } else null
    else -> null
}

internal fun ProviderTab.toItem() = ProviderTabItem.valueOf(name)
internal fun ProviderTabItem.toProviderTab() = ProviderTab.valueOf(name)

/** Common tab a provider tab hands over to; null for the provider-owned roots. */
internal fun commonRouteFor(tab: ProviderTab): String? = when (tab) {
    ProviderTab.Chat -> CommonRoutes.CHAT_LIST
    ProviderTab.My -> CommonRoutes.MY
    ProviderTab.MySpace, ProviderTab.Requests -> null
}

/** A tap on the host-drawn bar: stay on a common tab or go back to a provider root. */
internal sealed interface TabAction {
    data class ShowCommon(val route: String) : TabAction
    data class ShowProviderRoot(val tab: ProviderTab) : TabAction
}

internal fun tabAction(item: ProviderTabItem): TabAction {
    val tab = item.toProviderTab()
    return commonRouteFor(tab)?.let { TabAction.ShowCommon(it) } ?: TabAction.ShowProviderRoot(tab)
}

/** What the host-drawn common bar and the provider's Chat/My hand-over do; every effect is behind the origin guard. */
internal class HostTabs(
    private val guard: OriginGuard,
    private val showCommon: (route: String) -> Unit,
    private val toProvider: () -> Unit,
    private val showProviderRoot: (ProviderTab) -> Unit,
) {
    fun onBarTap(item: ProviderTabItem) = guard.run {
        when (val action = tabAction(item)) {
            is TabAction.ShowCommon -> showCommon(action.route)
            is TabAction.ShowProviderRoot -> { toProvider(); showProviderRoot(action.tab) }
        }
    }

    /** ProviderRoute's `onTabSelected` (Chat/My only; the provider owns the other two). */
    fun onProviderTab(tab: ProviderTab) = guard.run { commonRouteFor(tab)?.let(showCommon) }
}

/**
 * Provider's exits for the common screens, bound to ONE origin: [exits] belong to that origin's ViewModel and are
 * immutable, and every callback is guarded. Creator-only tiles stay null (hidden by common); conversation and chat
 * search stay null (explicit "not connected" toast): a provider request id is never a conversation id.
 */
internal fun providerNavigator(
    guard: OriginGuard,
    exits: ProviderCommonExits,
    openChatTab: () -> Unit,
    receipts: SignOutReceipts,
    toLogin: (AccountRole?) -> Unit,
    appVersion: String,
) = CommonNavigator(
    openApplications = { guard.run(exits.openApplications) },
    openChatTab = { guard.run(openChatTab) },
    browseSpaces = { guard.run(exits.browseSpaces) },
    toLogin = { role -> guard.runAfterSignOut(role, receipts, toLogin) }, // called only after a completed sign-out
    appVersion = appVersion,
    openFavorites = null,
    openReviews = null,
    openConversation = null,
    openChatSearch = null,
    openApplicationDetail = { id -> guard.run(id, exits.openApplicationDetail) },
    openSpace = exits.openSpace?.let { open -> { id -> guard.run(id, open) } },
)

/** Stable per-process id so an ownership token saved before process death is never matched against a new process. */
internal object ProcessEpoch { val id: Long = System.nanoTime() }

/**
 * Which fixture identity ONE preview activity owns (H1). The singleton fixture is shared by every preview instance, so
 * an activity may clear it only if it still holds exactly the snapshot this activity started. The token is saved across
 * rotation, replaced when the activity starts a new fixture, and released with one atomic compare-and-clear.
 */
internal class PreviewOwnership(private val session: FixtureAuthenticatedSession) {
    var owned: SessionSnapshot? = null
        private set

    /** Starts a fresh fixture provider identity and takes ownership of exactly that snapshot (main thread only). */
    fun acquire() {
        session.setRole(AccountRole.PROVIDER)
        owned = session.snapshot.value.takeIf { it.role == AccountRole.PROVIDER }
    }

    /** Scope to save in onSaveInstanceState. */
    fun savedScope(): Long? = owned?.scope

    fun restore(savedScope: Long?, savedEpoch: Long?, currentEpoch: Long = ProcessEpoch.id) {
        owned = if (savedScope != null && savedEpoch == currentEpoch) SessionSnapshot(AccountRole.PROVIDER, savedScope, memberId = 1L) else null
    }

    /** On finish: signs out only the owned identity. Stale (replaced by a newer one, or already signed out) changes nothing. */
    suspend fun release(): SignOutOutcome? = owned?.let { token -> owned = null; session.signOut(token) }
}

package com.dasisiheung.android.feature.provider

import android.os.Bundle
import androidx.compose.runtime.Composable
import androidx.lifecycle.DEFAULT_ARGS_KEY
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.MutableCreationExtras
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel

// Host seam for the shared (02 common) screens, kept dependency-free: this module does not import feature-common or
// the shared core-ui bar. [ProviderTab] names equal core-ui ProviderTabItem names (MySpace, Requests, Chat, My), so a
// host maps with `ProviderTabItem.valueOf(tab.name)` / `ProviderTab.valueOf(item.name)`.

/**
 * The provider VM for [owner]. A host that renders common screens beside [ProviderRoute] (마이, 채팅, settings…) passes
 * the same owner here and to ProviderRoute's `viewModel`, so returning to the provider keeps its stack and draft.
 */
@Composable
fun providerViewModel(
    owner: ViewModelStoreOwner = checkNotNull(LocalViewModelStoreOwner.current),
    key: String? = null,
    repository: () -> ProviderRepository,
): ProviderViewModel {
    val attachments = rememberProviderAttachments()
    val geocoder = rememberSpaceGeocoder()
    // Empty DEFAULT_ARGS: host intent extras must not seed provider state; registry state still restores.
    return viewModel(owner, key = key) {
        ProviderViewModel(
            repository(),
            saved = restoredOrEmpty { MutableCreationExtras(this).apply { set(DEFAULT_ARGS_KEY, Bundle()) }.createSavedStateHandle() },
            attachmentReader = attachments,
            geocoder = geocoder,
        )
    }
}

/**
 * Restoring the handle unmarshals every saved value. A draft saved by an older build whose classes changed (the REG-02
 * Equip map, any field change without a serialVersionUID) throws there, so it is dropped and the provider starts clean.
 * The fallback handle is not registered, so this run's state is not saved again: only an already-broken restore pays that.
 */
internal fun restoredOrEmpty(create: () -> SavedStateHandle): SavedStateHandle =
    try { create() } catch (_: RuntimeException) { SavedStateHandle(emptyMap()) }

/**
 * What the provider means by each exit of the user-branch CommonNavigator. Null = the provider has no such screen:
 * the host must show the entry as unavailable or hide it, never wire it to a no-op that looks like it worked.
 */
data class ProviderCommonExits(
    /** 마이 "신청 내역": for a provider, the received requests (받은 신청). */
    val openApplications: () -> Unit,
    /** An application link from a common screen: that request's review, when it is still pending. */
    val openApplicationDetail: (requestId: String) -> Unit,
    /** Chat list empty state "browse spaces": for a provider, 내 공간. */
    val browseSpaces: () -> Unit,
    /** 찜한 공간 is creator-owned. For a provider, openReviews opens received reviews. */
    val openFavorites: (() -> Unit)? = null,
    val openReviews: (() -> Unit)? = null,
    /** Host-owned conversation screen; receives only a server conversation id. */
    val openConversation: ((conversationId: String) -> Unit)? = null,
    /** Chat space banner: that space's detail under 내 공간. */
    val openSpace: ((spaceId: String) -> Unit)? = null,
)

/**
 * Provider exits for a host showing common screens. [toProvider] navigates the host back to the provider destination
 * (same VM owner); the VM then picks the root itself, or keeps an open flow when switching would drop it.
 */
fun ProviderViewModel.commonExits(toProvider: () -> Unit) = ProviderCommonExits(
    openApplications = { toProvider(); showRoot(ProviderTab.Requests) },
    openApplicationDetail = { id -> toProvider(); openRequest(id) },
    browseSpaces = { toProvider(); showRoot(ProviderTab.MySpace) },
    openReviews = { toProvider(); openReviews() },
    // Another space's detail on top is swapped for this one; an open registration/edit flow stays as it is (its draft is
    // never dropped from a chat link) and is what the provider lands on.
    openSpace = { id ->
        toProvider()
        if (showRoot(ProviderTab.MySpace)) {
            if ((state.value.screen as? ProviderScreen.SpaceInfo)?.spaceId.let { it != null && it != id }) back()
            openSpaceDetail(id)
        }
    },
)

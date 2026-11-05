package com.dasisiheung.android.feature.provider

import android.os.Bundle
import androidx.compose.runtime.Composable
import androidx.lifecycle.DEFAULT_ARGS_KEY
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
    repository: () -> ProviderRepository,
): ProviderViewModel {
    val attachments = rememberProviderAttachments()
    // Empty DEFAULT_ARGS: host intent extras must not seed provider state; registry state still restores.
    return viewModel(owner) {
        ProviderViewModel(repository(), saved = MutableCreationExtras(this).apply { set(DEFAULT_ARGS_KEY, Bundle()) }.createSavedStateHandle(),
            attachmentReader = attachments)
    }
}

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
)

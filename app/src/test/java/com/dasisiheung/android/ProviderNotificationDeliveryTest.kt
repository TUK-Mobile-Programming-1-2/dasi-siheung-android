package com.dasisiheung.android

import com.dasisiheung.android.feature.provider.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProviderNotificationDeliveryTest {
    @Test fun realViewModelRefusalDuringRegistrationRetainsAndThenOpensTarget() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val model = ProviderViewModel(FakeProviderRepository(0))
            advanceUntilIdle()
            var target: String? = model.state.value.requests.first { it.status == RequestStatus.Pending }.id
            val expected = target
            model.open(ProviderScreen.Register(0))
            deliverProviderApplication(target, model::openRequest) { target = null }
            assertEquals(expected, target)
            assertTrue(model.state.value.screen is ProviderScreen.Register)
            model.back(); advanceUntilIdle()
            deliverProviderApplication(target, model::openRequest) { target = null }
            advanceUntilIdle()
            assertNull(target)
            assertEquals(expected, (model.state.value.screen as ProviderScreen.Review).requestId)
        } finally { Dispatchers.resetMain() }
    }
    @Test fun terminalMissingTargetIsHandledOnceButBusyOrStaleStateRetainsIt() {
        var calls = 0
        val ready = ProviderUiState(loading = false)
        assertFalse(deliverReadyProviderTarget("gone", ready.copy(submitting = true)) { calls++; false })
        assertFalse(deliverReadyProviderTarget("gone", ready.copy(requestsStale = true)) { calls++; false })
        assertEquals(0, calls)
        var target: String? = "gone"
        deliverProviderApplication(target, { deliverReadyProviderTarget(it, ready) { calls++; false } }) { target = null }
        deliverProviderApplication(target, { calls++; false }) { target = null }
        assertNull(target); assertEquals(1, calls)
    }

    @Test fun restoredGenerationKeepsItsKeyWhileLiveReloginReplacesViewModel() {
        val savedGeneration = nextProviderGeneration(0, 1, 3)
        assertEquals(1L, savedGeneration)
        // A new process initializes liveScope from its restored session; it does not compare persisted scope 3 to 1.
        assertEquals(savedGeneration, nextProviderGeneration(savedGeneration, 1, 1))
        assertEquals(savedGeneration + 1, nextProviderGeneration(savedGeneration, 1, 3))
    }

    @Test fun hostAndRenderedRouteShareStoreInstanceAndGenerationReplacesBoth() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val store = androidx.lifecycle.ViewModelStore()
        try {
            val provider = androidx.lifecycle.ViewModelProvider(store, object : androidx.lifecycle.ViewModelProvider.Factory {
                override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                    @Suppress("UNCHECKED_CAST")
                    return ProviderViewModel(FakeProviderRepository(0)) as T
                }
            })
            val renderedFirst = provider.get(providerModelKey(0), ProviderViewModel::class.java)
            val host = provider.get(providerModelKey(0), ProviderViewModel::class.java)
            assertSame(renderedFirst, host)
            val freshHost = provider.get(providerModelKey(1), ProviderViewModel::class.java)
            val freshRendered = provider.get(providerModelKey(1), ProviderViewModel::class.java)
            assertSame(freshHost, freshRendered)
            assertNotSame(host, freshHost)
            advanceUntilIdle()
            val target = host.state.value.requests.first { it.status == RequestStatus.Pending }.id
            assertTrue(host.openRequest(target)); advanceUntilIdle()
            assertEquals(target, (renderedFirst.state.value.screen as ProviderScreen.Review).requestId)
            assertTrue(freshRendered.state.value.screen !is ProviderScreen.Review)
        } finally { store.clear(); Dispatchers.resetMain() }
    }

    @Test fun configurationRecreationWithRetainedStoreReplacesEndedGenerationButProcessDeathKeepsSavedNamespace() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val store = androidx.lifecycle.ViewModelStore()
        try {
            val provider = androidx.lifecycle.ViewModelProvider(store, object : androidx.lifecycle.ViewModelProvider.Factory {
                override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                    @Suppress("UNCHECKED_CAST") return ProviderViewModel(FakeProviderRepository(0)) as T
                }
            })
            val saved = ProviderGenerationState(0, 1, "process-A")
            val old = provider.get(providerModelKey(saved.generation), ProviderViewModel::class.java)
            // Collector missed logout/login while stopped; Activity recreation restores saved tracker and retained store.
            val rotated = advanceProviderGeneration(saved, 3, "process-A")
            val replacement = provider.get(providerModelKey(rotated.generation), ProviderViewModel::class.java)
            assertNotSame(old, replacement)
            assertSame(replacement, provider.get(providerModelKey(advanceProviderGeneration(rotated, 3, "process-A").generation), ProviderViewModel::class.java))
            // Real process death loses the store but must retain the saved handle/navigation namespace.
            val restarted = advanceProviderGeneration(rotated, 1, "process-B")
            assertEquals(rotated.generation, restarted.generation)
            assertEquals(1L, restarted.scope)
        } finally { store.clear(); Dispatchers.resetMain() }
    }

}

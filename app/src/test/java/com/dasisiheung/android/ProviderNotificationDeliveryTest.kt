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

}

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
}

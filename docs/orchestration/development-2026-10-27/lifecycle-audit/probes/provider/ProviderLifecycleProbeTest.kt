package com.dasisiheung.android.feature.provider

import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.*
import org.junit.Assert.*

@OptIn(ExperimentalCoroutinesApi::class)
class ProviderLifecycleProbeTest {
    private val dispatcher=StandardTestDispatcher()
    @Before fun before()=Dispatchers.setMain(dispatcher)
    @After fun after()=Dispatchers.resetMain()
    @Test fun clearingOwnerCancelsInflightLoad()=runTest(dispatcher) {
        val vm=ProviderViewModel(FakeProviderRepository(latencyMs=10000))
        val owner=ViewModelStore().apply { put("provider",vm) }; runCurrent()
        assertTrue(vm.state.value.loading)
        owner.clear(); runCurrent(); advanceTimeBy(30000); runCurrent()
        assertFalse(vm.viewModelScope.isActive); assertTrue(vm.state.value.spaces.isEmpty())
        assertTrue(vm.state.value.requests.isEmpty())
    }
}

package com.dasisiheung.android.feature.explore

import com.dasisiheung.android.core.data.LoadState
import com.dasisiheung.android.core.data.explore.FakeSpaceRepository
import com.dasisiheung.android.core.data.explore.FakeSpaces
import com.dasisiheung.android.core.data.explore.SpaceFilter
import com.dasisiheung.android.core.data.explore.SpacePage
import com.dasisiheung.android.core.data.explore.SpaceRepository
import com.dasisiheung.android.core.data.explore.SpaceSort
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ExploreListReloadTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `이전 요청이 취소에 협조하지 않고 늦게 끝나도 새 요청의 Pending 이 유지된다`() = runTest(dispatcher) {
        val gates = mutableListOf<CompletableDeferred<Unit>>()
        val repository = object : SpaceRepository by FakeSpaceRepository() {
            override suspend fun search(filter: SpaceFilter, sort: SpaceSort, page: Int, pageSize: Int): SpacePage {
                val gate = CompletableDeferred<Unit>().also { gates += it }
                withContext(NonCancellable) { gate.await() }
                return SpacePage(FakeSpaces.take(1), total = 1, hasMore = false)
            }
        }
        val viewModel = ExploreListViewModel(repository, SearchConditions())
        runCurrent()
        assertEquals(1, gates.size)
        assertEquals(LoadState.Pending, viewModel.state.value.first)

        viewModel.reload()
        runCurrent()
        assertEquals(2, gates.size)

        gates[0].complete(Unit) // 이전 요청만 늦게 끝난다
        runCurrent()
        assertEquals(LoadState.Pending, viewModel.state.value.first)

        gates[1].complete(Unit)
        runCurrent()
        assertEquals(LoadState.Loaded(Unit), viewModel.state.value.first)
    }

    @Test
    fun `reload 하면 곧바로 Pending 이 되고 응답 뒤 Loaded 가 된다`() = runTest(dispatcher) {
        val repository = object : SpaceRepository by FakeSpaceRepository() {
            override suspend fun search(filter: SpaceFilter, sort: SpaceSort, page: Int, pageSize: Int) =
                SpacePage(FakeSpaces.take(1), total = 1, hasMore = false)
        }
        val viewModel = ExploreListViewModel(repository, SearchConditions())
        runCurrent()
        assertEquals(LoadState.Loaded(Unit), viewModel.state.value.first)

        viewModel.reload()
        assertEquals(LoadState.Pending, viewModel.state.value.first)
        runCurrent()
        assertEquals(LoadState.Loaded(Unit), viewModel.state.value.first)
    }
}

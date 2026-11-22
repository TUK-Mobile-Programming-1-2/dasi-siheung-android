package com.dasisiheung.android.feature.explore

import com.dasisiheung.android.core.data.LoadState
import com.dasisiheung.android.core.data.explore.FakeSpaceRepository
import com.dasisiheung.android.core.data.explore.FakeSpaces
import com.dasisiheung.android.core.data.explore.Space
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
import kotlinx.coroutines.launch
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
    fun `reload 하면 관측 상태가 Pending 이전 목록, Pending 새 목록, Loaded 새 목록 순서다`() = runTest(dispatcher) {
        val oldItems = FakeSpaces.take(1)
        val newItems = FakeSpaces.drop(1).take(1)
        var calls = 0
        val repository = object : SpaceRepository by FakeSpaceRepository() {
            override suspend fun search(filter: SpaceFilter, sort: SpaceSort, page: Int, pageSize: Int) =
                SpacePage(if (calls++ == 0) oldItems else newItems, total = 1, hasMore = false)
        }
        val viewModel = ExploreListViewModel(repository, SearchConditions())
        runCurrent()
        assertEquals(LoadState.Loaded(Unit), viewModel.state.value.first)
        assertEquals(oldItems, viewModel.state.value.items)

        val seen = mutableListOf<Pair<LoadState<Unit>, List<Space>>>()
        backgroundScope.launch(dispatcher) {
            viewModel.state.collect { seen += it.first to it.items }
        }
        runCurrent()
        seen.clear()

        viewModel.reload()
        runCurrent()

        assertEquals(
            listOf(
                LoadState.Pending to oldItems,
                LoadState.Pending to newItems,
                LoadState.Loaded(Unit) to newItems,
            ),
            seen,
        )
    }
}

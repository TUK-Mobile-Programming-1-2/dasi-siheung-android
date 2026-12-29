package com.dasisiheung.android.feature.explore

import androidx.lifecycle.SavedStateHandle
import com.dasisiheung.android.core.data.explore.ActivityType
import com.dasisiheung.android.core.data.explore.Application
import com.dasisiheung.android.core.data.explore.ApplicationDraft
import com.dasisiheung.android.core.data.explore.ApplicationRepository
import com.dasisiheung.android.core.data.explore.FakeApplicationRepository
import com.dasisiheung.android.core.data.explore.FakeSpaceRepository
import com.dasisiheung.android.core.data.explore.FakeSpaces
import com.dasisiheung.android.core.data.explore.Space
import com.dasisiheung.android.core.data.explore.SpaceRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.time.LocalDate

/** 이용 신청 ViewModel: 연타 중복 제출 방지 및 고액·장기 조합 Long 오버플로 방지 검증. */
@OptIn(ExperimentalCoroutinesApi::class)
class ApplyViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private val spaceId = FakeSpaces.first().id
    private val baseSpace = FakeSpaces.first().copy(
        capacity = 20,
        activities = listOf(ActivityType.POPUP),
        pricePerUnit = 100_000,
        negotiable = true,
    )

    private fun spacesOf(space: Space): SpaceRepository = object : SpaceRepository by FakeSpaceRepository() {
        override suspend fun space(id: String): Space = space
        override suspend fun bookedDates(spaceId: String): Set<LocalDate> = emptySet()
    }

    private fun preparedApps(
        targetSpaceId: String = spaceId,
        start: LocalDate = LocalDate.of(2026, 12, 1),
        end: LocalDate = LocalDate.of(2026, 12, 3),
        price: String = "150000",
    ): FakeApplicationRepository = FakeApplicationRepository().apply {
        startDraft(targetSpaceId)
        updateDraft {
            it.copy(
                start = start,
                end = end,
                people = 5,
                noticeChecked = true,
                purpose = "팝업 판매",
                plan = "지역 공예품 팝업 전시",
                price = price,
            )
        }
    }

    private fun createVm(spaces: SpaceRepository, apps: ApplicationRepository) =
        ApplyViewModel(SavedStateHandle(mapOf(ExploreRoutes.ARG_ID to spaceId)), spaces, apps)

    @Test fun `전송 중 연타해도 신청은 한 번만 전송되고 완료 후 다시 보낼 수 있다`() = runTest(dispatcher) {
        val gate = CompletableDeferred<Application>()
        val base = preparedApps()
        var submitCalls = 0
        val apps = object : ApplicationRepository by base {
            override suspend fun submit(): Application {
                submitCalls++
                return if (submitCalls == 1) gate.await() else base.submit()
            }
        }
        val vm = createVm(spacesOf(baseSpace), apps)
        advanceUntilIdle()

        val completed = mutableListOf<String>()
        val first = vm.submit { completed += it }
        val secondSameFrame = vm.submit { completed += it }
        assertNotNull(first)
        assertNull(secondSameFrame)
        assertEquals(SubmitPhase.Sending, vm.phase.value)

        runCurrent()
        val thirdWhileInFlight = vm.submit { completed += it }
        assertNull(thirdWhileInFlight)
        assertEquals(1, submitCalls)

        val expected = base.submit()
        gate.complete(expected)
        advanceUntilIdle()

        assertEquals(listOf(expected.id), completed)
        assertEquals(SubmitPhase.Editing, vm.phase.value)
        assertEquals(1, submitCalls)

        // 전송이 끝난 뒤 다시 호출하면 정상적으로 새 요청이 진행된다.
        base.startDraft(spaceId)
        base.updateDraft {
            it.copy(
                start = LocalDate.of(2026, 12, 1),
                end = LocalDate.of(2026, 12, 2),
                noticeChecked = true,
                purpose = "팝업",
                plan = "재전송 테스트",
                price = "100000",
            )
        }
        val next = vm.submit { completed += it }
        assertNotNull(next)
        advanceUntilIdle()
        assertEquals(2, submitCalls)
        assertEquals(2, completed.size)
        assertEquals(SubmitPhase.Editing, vm.phase.value)
    }

    @Test fun `전송 실패와 취소 뒤에는 Sending 상태가 해제되어 재시도할 수 있다`() = runTest(dispatcher) {
        val gate = CompletableDeferred<Application>()
        val base = preparedApps()
        var attempt = 0
        val apps = object : ApplicationRepository by base {
            override suspend fun submit(): Application {
                attempt++
                return when (attempt) {
                    1 -> throw IOException("offline")
                    2 -> gate.await()
                    else -> base.submit()
                }
            }
        }
        val vm = createVm(spacesOf(baseSpace), apps)
        advanceUntilIdle()

        val done = mutableListOf<String>()
        vm.submit { done += it }
        advanceUntilIdle()
        assertEquals(SubmitPhase.Failed, vm.phase.value)
        assertTrue(done.isEmpty())

        val cancelledJob = requireNotNull(vm.submit { done += it })
        assertEquals(SubmitPhase.Sending, vm.phase.value)
        runCurrent()
        cancelledJob.cancel()
        advanceUntilIdle()
        assertEquals(SubmitPhase.Editing, vm.phase.value)
        assertTrue(done.isEmpty())

        vm.submit { done += it }
        advanceUntilIdle()
        assertEquals(SubmitPhase.Editing, vm.phase.value)
        assertEquals(1, done.size)
    }

    @Test fun `고액 일당과 30일 기간 조합에서 Int 오버플로 없이 검증한다`() = runTest(dispatcher) {
        // 1억 * 30일 = 3,000,000,000L (> Int.MAX_VALUE 2,147,483,647)
        val luxurySpace = baseSpace.copy(pricePerUnit = 100_000_000, negotiable = true)
        val apps = preparedApps(
            start = LocalDate.of(2026, 12, 1),
            end = LocalDate.of(2026, 12, 30),
            price = "500000000",
        )
        val vm = createVm(spacesOf(luxurySpace), apps)
        advanceUntilIdle()

        assertEquals(3_000_000_000L, maxTotalPrice(100_000_000, 30))
        assertEquals("3,000,000,000원", formatWon(3_000_000_000L))
        assertTrue(vm.validateForm())
        assertFalse(vm.showErrors.value)
    }

    @Test fun `등록가 합계를 넘은 희망 대관료는 Long 비교에서도 거부한다`() {
        val draft = ApplicationDraft(
            spaceId = spaceId,
            start = LocalDate.of(2026, 12, 1),
            end = LocalDate.of(2026, 12, 3),
            noticeChecked = true,
            purpose = "팝업",
            plan = "계획",
            price = "700000",
        )
        val errors = formErrors(draft, negotiable = true, maxTotalPrice = 600_000L)
        assertEquals("등록가(600,000원) 이하로 적어 주세요", errors["price"])

        val validLargeTotal = formErrors(
            draft.copy(price = "999999999"),
            negotiable = true,
            maxTotalPrice = 2_500_000_000L,
        )
        assertTrue(validLargeTotal.isEmpty())
    }
}

package com.dasisiheung.android.feature.common

import com.dasisiheung.android.core.data.LoadState
import androidx.lifecycle.SavedStateHandle
import com.dasisiheung.android.core.data.common.AccountRole
import com.dasisiheung.android.core.data.common.FixtureAuthenticatedSession
import com.dasisiheung.android.core.data.common.PendingSupportRepository
import com.dasisiheung.android.core.data.common.SupportRepository
import com.dasisiheung.android.core.data.remote.InquiryResponse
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
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class InquiryHistoryViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val session = FixtureAuthenticatedSession(AccountRole.PROVIDER)

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun failedListRetriesOnceAndKeepsUsableUniqueIdsInServerOrder() = runTest(dispatcher) {
        var reads = 0
        val support = object : SupportRepository by PendingSupportRepository() {
            override suspend fun myInquiries(): List<InquiryResponse> {
                if (++reads == 1) error("offline")
                return listOf(
                    InquiryResponse(id = 9, category = "PAYMENT", status = "WAITING"),
                    InquiryResponse(id = 0),
                    InquiryResponse(id = 9),
                    InquiryResponse(id = 4, category = "UNKNOWN", status = "UNKNOWN"),
                )
            }
        }
        val model = InquiryHistoryViewModel(support, session, SavedStateHandle())
        advanceUntilIdle()
        assertEquals(LoadState.Failed, model.state.value)

        model.retry()
        model.retry()
        advanceUntilIdle()

        val history = (model.state.value as LoadState.Loaded).data as InquiryHistoryPage.History
        assertEquals(2, reads)
        assertEquals(listOf(9L, 4L), history.entries.map(InquiryHistoryEntry::id))
        assertEquals("결제·환불", history.entries[0].category)
        assertEquals("답변 대기", history.entries[0].status)
        assertNull(history.entries[1].status)
    }

    @Test fun detailUsesItsOwnReadAndDisplaysAnswerMetadata() = runTest(dispatcher) {
        val reads = mutableListOf<Long>()
        val support = object : SupportRepository by PendingSupportRepository() {
            override suspend fun inquiry(id: Long): InquiryResponse {
                reads += id
                return InquiryResponse(
                    id = id, answer = "문의에 대한 답변", status = "ANSWERED",
                    createdAt = "2026-11-18T10:31:00", answeredAt = "2026-11-19T09:00:00", photoCount = 2,
                )
            }
        }
        val model = InquiryHistoryViewModel(support, session, SavedStateHandle(mapOf(CommonRoutes.ARG_ID to 12L)))
        advanceUntilIdle()

        val detail = (model.state.value as LoadState.Loaded).data as InquiryHistoryPage.Detail
        assertEquals(listOf(12L), reads)
        assertEquals("문의에 대한 답변", detail.entry?.answer)
        assertEquals("답변 완료", detail.entry?.status)
        assertEquals("2026.11.19", detail.entry?.answeredDate)
        assertEquals(2, detail.entry?.photoCount)
    }

    @Test fun oldAccountDataIsHiddenEvenWhenItsRequestFinishesAfterSignOut() = runTest(dispatcher) {
        val response = CompletableDeferred<InquiryResponse>()
        val support = object : SupportRepository by PendingSupportRepository() {
            override suspend fun inquiry(id: Long): InquiryResponse = response.await()
        }
        val model = InquiryHistoryViewModel(support, session, SavedStateHandle(mapOf(CommonRoutes.ARG_ID to 12L)))
        runCurrent()

        session.signOut()
        response.complete(InquiryResponse(id = 12, content = "previous account"))
        advanceUntilIdle()

        assertEquals(LoadState.Pending, model.state.value)
    }
}

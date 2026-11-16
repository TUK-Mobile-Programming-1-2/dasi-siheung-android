package com.dasisiheung.android.feature.common

import androidx.lifecycle.SavedStateHandle
import com.dasisiheung.android.core.data.common.*
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class InquirySubmissionTest {
    private val dispatcher = StandardTestDispatcher()
    @Before fun before() = Dispatchers.setMain(dispatcher)
    @After fun after() = Dispatchers.resetMain()

    @Test fun photoFailureAndRecreationRetryExistingInquiryWithoutCreatingAgain() = runTest(dispatcher) {
        var creates = 0
        var uploads = 0
        val received = mutableListOf<List<String>>()
        val support = object : SupportRepository by PendingSupportRepository() {
            override suspend fun createInquiry(type: String, content: String, photoUris: List<String>): InquiryReceipt {
                creates++; assertEquals("계정", type); assertEquals("내용", content)
                received += photoUris
                return InquiryReceipt(12, 1)
            }
            override suspend fun uploadInquiryPhotos(receipt: InquiryReceipt, photoUris: List<String>) {
                assertEquals(12L, receipt.id); received += photoUris
                uploads++
                if (uploads == 1) throw IllegalStateException("offline")
            }
        }
        val saved = SavedStateHandle()
        val first = InquiryViewModel(support, saved)
        var sent = 0; var failure: String? = null
        first.send("계정", " 내용 ", listOf("content://photo/1"), { sent++ }, { failure = it })
        advanceUntilIdle()
        assertEquals(0, sent); assertTrue(failure!!.contains("문의는 접수"))
        assertEquals(12L, first.pending.value!!.receipt.id)
        val restored = InquiryViewModel(support, saved)
        restored.send("계정", "내용", emptyList(), { sent++ }, { fail(it) })
        advanceUntilIdle()
        assertEquals(1, creates); assertEquals(2, uploads); assertEquals(1, sent)
        assertTrue(received.all { it == listOf("content://photo/1") })
        assertNull(restored.pending.value); assertNull(InquiryViewModel(support, saved).pending.value)
    }

    @Test fun doubleTapAndCancellationKeepReceiptAndNeverSignalFalseSuccess() = runTest(dispatcher) {
        var creates = 0
        val gate = CompletableDeferred<Unit>()
        val support = object : SupportRepository by PendingSupportRepository() {
            override suspend fun createInquiry(type: String, content: String, photoUris: List<String>): InquiryReceipt {
                creates++; return InquiryReceipt(12, 1)
            }
            override suspend fun uploadInquiryPhotos(receipt: InquiryReceipt, photoUris: List<String>) { gate.await() }
        }
        val model = InquiryViewModel(support, SavedStateHandle())
        var sent = 0; var failed = 0
        val first = model.send("계정", "내용", listOf("content://photo/1"), { sent++ }, { failed++ })
        model.send("계정", "내용", listOf("content://photo/1"), { sent++ }, { failed++ })
        runCurrent(); assertEquals(1, creates)
        first.cancelAndJoin()
        assertFalse(model.busy.value); assertNotNull(model.pending.value)
        assertEquals(0, sent); assertEquals(0, failed)
        gate.complete(Unit)
    }
    @Test fun explicitFinishOfAcceptedTextDoesNotRecreateOrPretendAnUploadSucceeded() = runTest(dispatcher) {
        var creates = 0
        var uploads = 0
        val support = object : SupportRepository by PendingSupportRepository() {
            override suspend fun createInquiry(type: String, content: String, photoUris: List<String>): InquiryReceipt {
                creates++; return InquiryReceipt(12, 1)
            }
            override suspend fun uploadInquiryPhotos(receipt: InquiryReceipt, photoUris: List<String>) {
                uploads++; throw IllegalStateException("photo failed")
            }
        }
        val model = InquiryViewModel(support, SavedStateHandle())
        model.send("계정", "내용", listOf("content://1"), { fail("incomplete upload") }, {})
        advanceUntilIdle()
        var done = 0
        model.finishAcceptedInquiry { done++ }
        assertEquals(1, creates); assertEquals(1, uploads); assertEquals(1, done)
        assertNull(model.pending.value)
    }

}

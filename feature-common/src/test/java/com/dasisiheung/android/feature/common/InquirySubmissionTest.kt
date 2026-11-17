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
                return InquiryReceipt(12, 1, 1)
            }
            override suspend fun uploadInquiryPhotos(receipt: InquiryReceipt, photoUris: List<String>) {
                assertEquals(12L, receipt.id); received += photoUris
                uploads++
                if (uploads == 1) throw IllegalStateException("offline")
            }
        }
        val saved = SavedStateHandle()
        val first = InquiryViewModel(support, saved, FixtureAuthenticatedSession(AccountRole.CREATOR))
        var sent = 0; var failure: String? = null
        first.send("계정", " 내용 ", listOf("content://photo/1"), { sent++ }, { failure = it })
        advanceUntilIdle()
        assertEquals(0, sent); assertTrue(failure!!.contains("문의는 접수"))
        assertEquals(12L, first.pending.value!!.receipt.id)
        val restored = InquiryViewModel(support, saved, FixtureAuthenticatedSession(AccountRole.CREATOR))
        restored.send("계정", "내용", emptyList(), { sent++ }, { fail(it) })
        advanceUntilIdle()
        assertEquals(1, creates); assertEquals(2, uploads); assertEquals(1, sent)
        assertTrue(received.all { it == listOf("content://photo/1") })
        assertNull(restored.pending.value); assertNull(InquiryViewModel(support, saved, FixtureAuthenticatedSession(AccountRole.CREATOR)).pending.value)
    }

    @Test fun doubleTapAndCancellationKeepReceiptAndNeverSignalFalseSuccess() = runTest(dispatcher) {
        var creates = 0
        val gate = CompletableDeferred<Unit>()
        val support = object : SupportRepository by PendingSupportRepository() {
            override suspend fun createInquiry(type: String, content: String, photoUris: List<String>): InquiryReceipt {
                creates++; return InquiryReceipt(12, 1, 1)
            }
            override suspend fun uploadInquiryPhotos(receipt: InquiryReceipt, photoUris: List<String>) { gate.await() }
        }
        val model = InquiryViewModel(support, SavedStateHandle(), FixtureAuthenticatedSession(AccountRole.CREATOR))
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
                creates++; return InquiryReceipt(12, 1, 1)
            }
            override suspend fun uploadInquiryPhotos(receipt: InquiryReceipt, photoUris: List<String>) {
                uploads++; throw IllegalStateException("photo failed")
            }
        }
        val model = InquiryViewModel(support, SavedStateHandle(), FixtureAuthenticatedSession(AccountRole.CREATOR))
        model.send("계정", "내용", listOf("content://1"), { fail("incomplete upload") }, {})
        advanceUntilIdle()
        var done = 0
        model.finishAcceptedInquiry { done++ }; runCurrent()
        assertEquals(1, creates); assertEquals(1, uploads); assertEquals(1, done)
        assertNull(model.pending.value)
    }

    @Test fun restoredDraftIsHiddenFromAnotherAccountAndCannotBeFinishedForIt() = runTest(dispatcher) {
        val saved = SavedStateHandle(mapOf("inquiry.id" to 12L, "inquiry.scope" to 8L, "inquiry.owner" to 7L,
            "inquiry.type" to "계정", "inquiry.content" to "비밀 내용", "inquiry.uris" to arrayListOf("content://photo/1")))
        val other = object : AuthenticatedSession {
            override val snapshot = kotlinx.coroutines.flow.MutableStateFlow(SessionSnapshot(AccountRole.CREATOR, 1, memberId = 8))
            override suspend fun signOut(expected: SessionSnapshot) = SignOutOutcome.Done
        }
        val model = InquiryViewModel(PendingSupportRepository(), saved, other)
        runCurrent()
        assertNull(model.pending.value)
        var done = false
        model.finishAcceptedInquiry { done = true }
        assertFalse(done)
        other.snapshot.value = SessionSnapshot(AccountRole.CREATOR, 2, memberId = 7)
        runCurrent()
        assertEquals(12L, model.pending.value!!.receipt.id)
    }

}

package com.dasisiheung.android

import com.dasisiheung.android.core.data.common.*
import com.dasisiheung.android.core.data.explore.FakeApplicationRepository
import com.dasisiheung.android.core.data.remote.InquiryResponse
import com.dasisiheung.android.feature.provider.FakeProviderRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class GeneralPushLoaderTest {
    private val session = object : AuthenticatedSession {
        override val snapshot = MutableStateFlow(SessionSnapshot(AccountRole.CREATOR, 1))
        override suspend fun signOut(expected: SessionSnapshot): SignOutOutcome {
            snapshot.value = SessionSnapshot(null, expected.scope + 1); return SignOutOutcome.Done
        }
    }
    private var lookup: suspend (Long) -> InquiryResponse? = { InquiryResponse(id = it, status = "ANSWERED") }
    private var reads = 0
    private val support = object : SupportRepository by PendingSupportRepository() {
        override suspend fun inquiry(id: Long): InquiryResponse? { reads++; return lookup(id) }
    }
    private val loader = GeneralPushLoader(session, support, FakeApplicationRepository(), ProviderRepositories { FakeProviderRepository(0) })

    @Test fun delayedInquiryAfterLogoutOrDeniedForOtherAccountIsDropped() = runBlocking {
        session.signOut(session.snapshot.value)
        assertNull(loader.load("INQUIRY_ANSWERED", null, "12")); assertEquals(0, reads)
        session.snapshot.value = SessionSnapshot(AccountRole.CREATOR, 3)
        lookup = { null }; assertNull(loader.load("INQUIRY_ANSWERED", null, "12"))
        lookup = { throw IllegalStateException("403") }; assertNull(loader.load("INQUIRY_ANSWERED", null, "12"))
    }

    @Test fun accountChangeWhileLookingUpEntityIsDropped() = runBlocking {
        lookup = { session.snapshot.value = SessionSnapshot(AccountRole.PROVIDER, 2); InquiryResponse(id = it, status = "ANSWERED") }
        assertNull(loader.load("INQUIRY_ANSWERED", null, "12"))
    }

    @Test fun onlyAuthorizedAnsweredInquiryProducesNeutralMessage() = runBlocking {
        val result = loader.load("INQUIRY_ANSWERED", null, "12")!!
        assertEquals("문의 답변", result.title); assertNull(result.applicationId)
        assertTrue(loader.current(result.identity))
        session.snapshot.value = SessionSnapshot(AccountRole.PROVIDER, 2)
        assertFalse(loader.current(result.identity))
        lookup = { InquiryResponse(id = it, status = "WAITING") }
        assertNull(loader.load("INQUIRY_ANSWERED", null, "12"))
        assertNull(loader.load("OTHER", null, null))
        assertNull(loader.load("INQUIRY_ANSWERED", null, "../12"))
    }

    @Test fun cancellationPropagates() = runBlocking {
        lookup = { throw CancellationException() }
        try { loader.load("INQUIRY_ANSWERED", null, "12"); fail("expected cancellation") } catch (_: CancellationException) { }
    }

    @Test fun applicationOfferPushAuthorizesCreatorAndProviderAndDropsUnauthorizedIds() = runBlocking {
        val fakeApps = FakeApplicationRepository()
        val sampleApp = fakeApps.myApplications().first()
        val apps = object : com.dasisiheung.android.core.data.explore.ApplicationRepository by fakeApps {
            override suspend fun application(id: String) = if (id == "42") sampleApp.copy(id = "42") else null
        }
        val fakeProvider = FakeProviderRepository(0)
        val sampleReq = fakeProvider.requests().first()
        val providerRepo = object : com.dasisiheung.android.feature.provider.ProviderRepository by fakeProvider {
            override suspend fun request(id: String) = if (id == "42") sampleReq.copy(id = "42") else throw NoSuchElementException()
        }
        val offerLoader = GeneralPushLoader(session, support, apps, ProviderRepositories { providerRepo })

        val creatorLoaded = offerLoader.load("APPLICATION_OFFER", "42", null)!!
        assertEquals("42", creatorLoaded.applicationId)
        assertNull(offerLoader.load("APPLICATION_OFFER", "99", null))
        assertNull(offerLoader.load("APPLICATION_OFFER", "../42", null))

        session.snapshot.value = SessionSnapshot(AccountRole.PROVIDER, 2)
        val providerLoaded = offerLoader.load("APPLICATION_OFFER", "42", null)!!
        assertEquals("42", providerLoaded.applicationId)
        assertNull(offerLoader.load("APPLICATION_OFFER", "99", null))

        val customPush = offerLoader.load("PRICE_OFFER_REJECTED", "42", null, "가격 제안 거절", "제안이 거절되었어요.")!!
        assertEquals("42", customPush.applicationId)
        assertEquals("가격 제안 거절", customPush.title)
        assertEquals("제안이 거절되었어요.", customPush.text)

        val fallbackPush = offerLoader.load("PRICE_OFFER_ACCEPTED", "42", null)!!
        assertEquals("가격 제안 수락", fallbackPush.title)

        session.snapshot.value = SessionSnapshot(AccountRole.CREATOR, 1)
        val receivedPush = offerLoader.load("PRICE_OFFER_RECEIVED", "42", null, "공간 제공자의 역제안", "역제안이 도착했습니다.")!!
        assertEquals("공간 제공자의 역제안", receivedPush.title)
        assertNull(offerLoader.load("PRICE_OFFER_RECEIVED", "99", null))
    }
}

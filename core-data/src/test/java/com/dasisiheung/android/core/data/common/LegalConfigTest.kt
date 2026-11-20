package com.dasisiheung.android.core.data.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LegalConfigTest {
    @Test
    fun emptyDefaultsReturnNull() {
        assertNull(parseHttpsUrl(null))
        assertNull(parseHttpsUrl(""))
        assertNull(parseHttpsUrl("   "))
        assertNull(parseSupportEmail(null))
        assertNull(parseSupportEmail(""))
        assertNull(parseSupportEmail("   "))
    }

    @Test
    fun validHttpsUrlsAreAcceptedAndInsecureOrMalformedAreRejected() {
        assertEquals(
            "https://dasisiheung.kr/privacy",
            parseHttpsUrl(" https://dasisiheung.kr/privacy "),
        )
        assertEquals(
            "https://dasisiheung.kr/account/delete?source=app",
            parseHttpsUrl("https://dasisiheung.kr/account/delete?source=app"),
        )
        assertNull(parseHttpsUrl("http://dasisiheung.kr/privacy"))
        assertNull(parseHttpsUrl("javascript:alert(1)"))
        assertNull(parseHttpsUrl("https://user:pass@dasisiheung.kr/privacy"))
        assertNull(parseHttpsUrl("https:///privacy"))
        assertNull(parseHttpsUrl("https://dasisiheung.kr/a b"))
    }

    @Test
    fun supportEmailAcceptsValidEmailAndRejectsMalformedValues() {
        assertEquals("support@dasisiheung.kr", parseSupportEmail(" support@dasisiheung.kr "))
        assertNull(parseSupportEmail("not-an-email"))
        assertNull(parseSupportEmail("support@"))
        assertNull(parseSupportEmail("a b@dasisiheung.kr"))
    }

    @Test
    fun docRouteMappingMatchesBuiltInEmptyDefaultsSafely() {
        // Without Gradle overrides, unconfigured URLs remain null rather than fabricated URLs.
        assertEquals(LegalConfig.termsOfServiceUrl, LegalConfig.urlForDocRoute("terms"))
        assertEquals(LegalConfig.privacyPolicyUrl, LegalConfig.urlForDocRoute("privacy"))
        assertEquals(LegalConfig.locationTermsUrl, LegalConfig.urlForDocRoute("location"))
        assertNull(LegalConfig.urlForDocRoute("unknown"))
    }
}

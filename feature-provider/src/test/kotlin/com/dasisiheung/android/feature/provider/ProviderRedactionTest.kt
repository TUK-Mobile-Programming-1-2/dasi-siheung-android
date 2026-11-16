package com.dasisiheung.android.feature.provider

import java.time.LocalDate
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse

class ProviderRedactionTest {
    private val secrets = listOf("홍길동", "비밀계획", "거절사유", "보완사유", "내공간", "주소1", "scan.pdf", "content://x")

    private val space = Space("s1", "내공간", "요약", SpaceStatus.Published, fixReason = "보완사유")
    private val request = SpaceRequest(
        "r1", "s1", "홍길동", "활동", LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 2), 1000,
        plan = "비밀계획", status = RequestStatus.Rejected, statusReason = "거절사유",
        offers = listOf(OfferEntry("o1", "PROVIDER", "홍길동", 900, "비밀계획")),
    )
    private val attachment = LocalAttachment("content://x", "scan.pdf", "application/pdf", 1, AttachmentKind.Proof)

    @Test fun idsAndStatusOnly() {
        assertEquals("Space(id=s1, status=Published)", space.toString())
        assertEquals("SpaceRequest(id=r1, spaceId=s1, status=Rejected)", request.toString())
    }

    @Test fun stateAndDraftNeverPrintText() {
        val state = ProviderUiState(
            spaces = listOf(space), requests = listOf(request), reviewPlan = "비밀계획", rejectReason = "거절사유",
            draft = SpaceDraft(name = "내공간", address = "주소1", proof = attachment, photos = listOf(attachment)),
        )
        val printed = listOf(state, state.draft, attachment, state.stack).joinToString { it.toString() }
        secrets.forEach { assertFalse(it, printed.contains(it)) }
    }
}

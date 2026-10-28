package com.dasisiheung.android.feature.provider

import java.io.ByteArrayInputStream
import java.io.InputStream
import kotlinx.coroutines.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderAttachmentsTest {
    private val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())
    private val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
    private val webp = "RIFF0000WEBP".toByteArray()
    private val pdf = "%PDF-1.7".toByteArray()

    private fun inspect(kind: AttachmentKind, bytes: ByteArray, mime: String? = null, size: Long? = null,
        name: String? = "document", uri: String = "content://fixture/document") = ByteArrayInputStream(bytes).use {
        inspectAttachmentStream(uri, kind, name, mime, size, it) {}
    }

    @Test fun photoAndProofHaveSeparateProposalTypes() {
        listOf(jpeg to "image/jpeg", png to "image/png", webp to "image/webp").forEach { (header, mime) ->
            assertEquals(mime, inspect(AttachmentKind.Photo, header, mime).mimeType)
        }
        listOf(jpeg, png, pdf).forEach { inspect(AttachmentKind.Proof, it) }
        assertThrows(LocalAttachmentException::class.java) { inspect(AttachmentKind.Photo, pdf) }
        assertThrows(LocalAttachmentException::class.java) { inspect(AttachmentKind.Proof, webp) }
    }

    @Test fun metadataCannotMakeOversizedContentPassAndUnknownSizeIsMeasured() {
        val kind = AttachmentKind.Photo
        val stream = GeneratedInput(kind.maxBytes + 100_000, jpeg)
        assertThrows(LocalAttachmentException::class.java) {
            stream.use { inspectAttachmentStream("content://fixture/large", kind, null, "image/jpeg", 1, it) {} }
        }
        assertEquals(kind.maxBytes + 1, stream.readCount)
        assertTrue(stream.closed)
        assertEquals(jpeg.size.toLong(), inspect(kind, jpeg, size = null).sizeBytes)
        assertEquals(jpeg.size.toLong(), inspect(kind, jpeg, size = -1).sizeBytes)
    }

    @Test fun eachExactByteLimitIsAcceptedButOneMoreByteIsRejected() {
        AttachmentKind.entries.forEach { kind ->
            val exact = GeneratedInput(kind.maxBytes, jpeg).use {
                inspectAttachmentStream("content://fixture/exact", kind, "file.jpg", "image/jpeg", null, it) {}
            }
            assertEquals(kind.maxBytes, exact.sizeBytes)
            val oversized = GeneratedInput(kind.maxBytes + 1, jpeg)
            assertThrows(LocalAttachmentException::class.java) {
                oversized.use { inspectAttachmentStream("content://fixture/over", kind, "file.jpg", "image/jpeg", null, it) {} }
            }
        }
    }

    @Test fun declaredOversizeStopsBeforeReadingAndSizeClaimsDoNotBecomeMeasuredSize() {
        val stream = GeneratedInput(4, jpeg)
        assertThrows(LocalAttachmentException::class.java) {
            stream.use { inspectAttachmentStream("content://fixture/claimed", AttachmentKind.Photo, null, null,
                AttachmentKind.Photo.maxBytes + 1, it) {} }
        }
        assertEquals(0L, stream.readCount)
        assertEquals(4L, inspect(AttachmentKind.Photo, jpeg, size = 10_000).sizeBytes)
    }

    @Test fun signaturesAndMimeClaimsAreBothCheckedWithoutTrustingAnExtension() {
        assertThrows(LocalAttachmentException::class.java) { inspect(AttachmentKind.Photo, jpeg, "image/png", name = "file.png") }
        assertThrows(LocalAttachmentException::class.java) { inspect(AttachmentKind.Photo, "not an image".toByteArray(), "image/jpeg") }
        assertThrows(LocalAttachmentException::class.java) { inspect(AttachmentKind.Proof, byteArrayOf()) }
        assertEquals("image/png", inspect(AttachmentKind.Photo, png, "application/octet-stream", name = "not-an-extension").mimeType)
    }

    @Test fun onlyContentUrisAreAcceptedAndUntrustedNamesArePlainDisplayText() {
        listOf("file:///sdcard/a.jpg", "https://example.invalid/a.jpg", "content:/missing-authority").forEach { uri ->
            assertThrows(LocalAttachmentException::class.java) { inspect(AttachmentKind.Photo, jpeg, uri = uri) }
        }
        val file = inspect(AttachmentKind.Photo, jpeg, name = "\n\u202Ephoto.jpg\u0000")
        assertEquals("photo.jpg", file.name)
        assertEquals("선택한 증빙", inspect(AttachmentKind.Proof, pdf, name = null).name)
    }

    @Test fun cancellationStopsTheBoundedReadAndCallerClosesTheStream() {
        val input = GeneratedInput(1_000_000, jpeg)
        var checks = 0
        assertThrows(CancellationException::class.java) {
            input.use {
                inspectAttachmentStream("content://fixture/cancel", AttachmentKind.Photo, null, null, null, it) {
                    if (++checks == 3) throw CancellationException("fixture cancellation")
                }
            }
        }
        assertTrue(input.readCount < 1_000_000)
        assertTrue(input.closed)
    }

    /** Generates bytes in constant memory; never allocates a file-sized fixture. */
    private class GeneratedInput(private val length: Long, private val header: ByteArray) : InputStream() {
        var readCount = 0L
        var closed = false
        override fun read(): Int = if (readCount >= length) -1 else {
            val value = if (readCount < header.size) header[readCount.toInt()].toInt() and 255 else 0
            readCount++
            value
        }
        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            if (readCount >= this.length) return -1
            val count = minOf(length.toLong(), this.length - readCount).toInt()
            buffer.fill(0, offset, offset + count)
            for (i in 0 until minOf(count.toLong(), (header.size - readCount).coerceAtLeast(0)).toInt()) {
                buffer[offset + i] = header[readCount.toInt() + i]
            }
            readCount += count
            return count
        }
        override fun close() { closed = true }
    }
}

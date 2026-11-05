package com.dasisiheung.android.feature.provider

import java.io.InputStream
import java.io.Serializable
import java.net.URI
import java.util.Locale

/** POST .../photos and .../proofs in the frozen /v3/api-docs (sha256 6cfbae5a…): photos 10MB, proofs 20MB, same MIME sets. */
enum class AttachmentKind(val maxBytes: Long, val mimeTypes: Set<String>) {
    Photo(10L * 1024 * 1024, setOf("image/jpeg", "image/png", "image/webp")),
    Proof(20L * 1024 * 1024, setOf("application/pdf", "image/jpeg", "image/png")),
}

/** Same operations: 공간당 사진 최대 10장, 증빙 최대 5개. */
internal const val MAX_PHOTOS = 10
internal const val MAX_PROOFS = 5

enum class AttachmentAccess { NeedsCheck, LocalSelected, Unavailable }

/** No bytes, bitmap, file path, upload URL or credentials are retained in saved state. */
data class LocalAttachment(
    val uri: String,
    val name: String,
    val mimeType: String,
    val sizeBytes: Long,
    val kind: AttachmentKind,
    val access: AttachmentAccess = AttachmentAccess.LocalSelected,
) : Serializable {
    // The uri and file name identify a personal document.
    override fun toString() = "LocalAttachment(kind=$kind, access=$access)"
}

class LocalAttachmentException(message: String) : Exception(message)

/** Main-safe seam. The host UI supplies the ContentResolver implementation; tests supply fixtures. */
fun interface ProviderAttachmentReader {
    suspend fun inspect(uri: String, kind: AttachmentKind): LocalAttachment

    /** The file's bytes for an upload; the caller closes it. Called off the main thread. */
    fun openForUpload(uri: String): InputStream = throw LocalAttachmentException("파일을 다시 선택해 주세요")
}

internal val UnavailableAttachmentReader = ProviderAttachmentReader { _, _ ->
    throw LocalAttachmentException("파일을 다시 선택해 주세요")
}

internal fun requireContentUri(uri: String) {
    val parsed = try { URI(uri) } catch (_: Exception) { null }
    if (parsed?.scheme != "content" || parsed.rawAuthority.isNullOrBlank()) {
        throw LocalAttachmentException("문서 선택기에서 파일을 다시 선택해 주세요")
    }
}

/** Reads at most limit + 1 bytes, regardless of provider size claims; never buffers the full file. */
internal fun inspectAttachmentStream(
    uri: String,
    kind: AttachmentKind,
    displayName: String?,
    declaredMime: String?,
    declaredSize: Long?,
    input: InputStream,
    checkActive: () -> Unit,
): LocalAttachment {
    requireContentUri(uri)
    if (declaredSize != null && declaredSize > kind.maxBytes) throw tooLarge(kind)
    val buffer = ByteArray(8192)
    val header = ByteArray(12)
    var headerSize = 0
    var total = 0L
    while (true) {
        checkActive()
        val read = input.read(buffer, 0, minOf(buffer.size.toLong(), kind.maxBytes + 1 - total).toInt())
        if (read < 0) break
        if (read == 0) throw LocalAttachmentException("파일을 읽지 못했어요. 다시 선택해 주세요")
        val copy = minOf(read, header.size - headerSize)
        buffer.copyInto(header, headerSize, 0, copy)
        headerSize += copy
        total += read
        if (total > kind.maxBytes) throw tooLarge(kind)
    }
    checkActive()
    val type = headerType(header, headerSize)
    if (total == 0L || type == null || type !in kind.mimeTypes) {
        throw LocalAttachmentException(if (kind == AttachmentKind.Photo) "사진은 JPEG·PNG·WEBP 파일을 선택해 주세요" else "증빙은 PDF·JPEG·PNG 파일을 선택해 주세요")
    }
    // Headers and MIME claims are untrusted. A signature is only a local filter, not a safety certificate.
    val claim = declaredMime?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT)
    if (!claim.isNullOrEmpty() && claim != "application/octet-stream" && claim != type) {
        throw LocalAttachmentException("파일 형식 정보가 내용과 달라요. 다른 파일을 선택해 주세요")
    }
    val name = displayName.orEmpty().filterNot { it.isISOControl() || it in '\u202A'..'\u202E' || it in '\u2066'..'\u2069' }
        .trim().take(200).ifBlank { if (kind == AttachmentKind.Photo) "선택한 사진" else "선택한 증빙" }
    return LocalAttachment(uri, name, type, total, kind)
}

private fun tooLarge(kind: AttachmentKind) = LocalAttachmentException(
    if (kind == AttachmentKind.Photo) "사진은 파일당 10MB 이하로 선택해 주세요" else "증빙은 파일당 20MB 이하로 선택해 주세요"
)

private fun headerType(bytes: ByteArray, size: Int): String? {
    fun starts(vararg signature: Int) = size >= signature.size && signature.indices.all { (bytes[it].toInt() and 255) == signature[it] }
    return when {
        starts(0xFF, 0xD8, 0xFF) -> "image/jpeg"
        starts(0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A) -> "image/png"
        size >= 12 && starts(0x52, 0x49, 0x46, 0x46) && bytes.copyOfRange(8, 12).contentEquals(byteArrayOf(0x57, 0x45, 0x42, 0x50)) -> "image/webp"
        starts(0x25, 0x50, 0x44, 0x46, 0x2D) -> "application/pdf"
        else -> null
    }
}

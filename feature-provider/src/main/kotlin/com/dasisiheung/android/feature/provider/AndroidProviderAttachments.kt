package com.dasisiheung.android.feature.provider

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.io.InterruptedIOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runInterruptible

/**
 * Uses the picker's temporary read grant. Never takes/revokes a persistent grant that another
 * feature might own. Selection/removal only holds/drops a URI reference; no file is copied/deleted.
 * Restored URIs must be revalidated, since the document can disappear or its grant can be revoked.
 */
class AndroidProviderAttachments(
    private val resolver: ContentResolver,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ProviderAttachmentReader {
    override suspend fun inspect(uri: String, kind: AttachmentKind): LocalAttachment {
        val context = currentCoroutineContext()
        try {
            return runInterruptible(ioDispatcher) {
                requireContentUri(uri)
                val contentUri = Uri.parse(uri)
                var name: String? = null
                var size: Long? = null
                resolver.query(contentUri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameColumn = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeColumn = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (nameColumn >= 0 && !cursor.isNull(nameColumn)) name = cursor.getString(nameColumn)
                        if (sizeColumn >= 0 && !cursor.isNull(sizeColumn)) size = cursor.getLong(sizeColumn).takeIf { it >= 0 }
                    }
                }
                context.ensureActive()
                val attachment = open(contentUri).use {
                    inspectAttachmentStream(uri, kind, name, resolver.getType(contentUri), size, it) { context.ensureActive() }
                }
                if (attachment.mimeType.startsWith("image/")) {
                    val bounds = imageBounds(contentUri, kind.maxBytes)
                    if (bounds.outWidth <= 0 || bounds.outHeight <= 0 || bounds.outMimeType != attachment.mimeType) {
                        throw LocalAttachmentException("사진 내용을 읽지 못했어요. 다른 파일을 선택해 주세요")
                    }
                }
                context.ensureActive()
                attachment
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: SecurityException) {
            throw LocalAttachmentException("파일 접근 권한이 없어요. 파일을 다시 선택해 주세요")
        } catch (_: IOException) {
            context.ensureActive() // An interrupted read (InterruptedIOException) is cancellation, not a file error.
            throw LocalAttachmentException("파일을 읽지 못했어요. 다시 선택해 주세요")
        } catch (_: IllegalArgumentException) {
            throw LocalAttachmentException("파일 정보를 읽지 못했어요. 다시 선택해 주세요")
        }
    }

    override fun openForUpload(uri: String): InputStream {
        requireContentUri(uri)
        return open(Uri.parse(uri))
    }

    /** Decode on IO with bounded input and sampled dimensions; no full-size image allocation. */
    suspend fun preview(attachment: LocalAttachment): Bitmap? {
        if (attachment.kind != AttachmentKind.Photo || attachment.access != AttachmentAccess.LocalSelected) return null
        val context = currentCoroutineContext()
        var decoded: Bitmap? = null
        try {
            return runInterruptible(ioDispatcher) {
                requireContentUri(attachment.uri)
                val uri = Uri.parse(attachment.uri)
                val bounds = imageBounds(uri, attachment.kind.maxBytes)
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0 || bounds.outMimeType != attachment.mimeType) return@runInterruptible null
                var sample = 1
                while (bounds.outWidth / sample > 512 || bounds.outHeight / sample > 512) sample *= 2
                context.ensureActive()
                open(uri).use { input ->
                    decoded = BitmapFactory.decodeStream(LimitedInput(input, attachment.kind.maxBytes), null,
                        BitmapFactory.Options().apply { inSampleSize = sample })
                }
                context.ensureActive()
                decoded
            }
        } catch (e: CancellationException) {
            decoded?.recycle() // Not delivered to Compose; published bitmaps are never recycled under a draw.
            throw e
        } catch (_: SecurityException) {
            return null
        } catch (_: IOException) {
            context.ensureActive()
            return null
        } catch (_: IllegalArgumentException) {
            return null
        } catch (_: LocalAttachmentException) {
            return null
        } catch (_: OutOfMemoryError) {
            // A malformed decoder input is not allowed to exhaust the screen's bitmap budget.
            decoded?.recycle()
            return null
        }
    }

    private fun open(uri: Uri): InputStream = resolver.openInputStream(uri)
        ?: throw LocalAttachmentException("파일을 열지 못했어요. 다시 선택해 주세요")

    private fun imageBounds(uri: Uri, limit: Long) = BitmapFactory.Options().apply {
        inJustDecodeBounds = true
        open(uri).use { BitmapFactory.decodeStream(LimitedInput(it, limit), null, this) }
    }
}

/** Also bounds subsequent decoder reads: a provider may change content after inspection. */
private class LimitedInput(input: InputStream, private val limit: Long) : FilterInputStream(input) {
    private var count = 0L
    override fun read(): Int {
        if (Thread.currentThread().isInterrupted) throw InterruptedIOException()
        val value = `in`.read()
        if (value >= 0 && ++count > limit) throw IOException("Preview input limit")
        return value
    }
    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (Thread.currentThread().isInterrupted) throw InterruptedIOException()
        val read = `in`.read(buffer, offset, minOf(length.toLong(), limit + 1 - count).toInt())
        if (read > 0) count += read
        if (count > limit) throw IOException("Preview input limit")
        return read
    }
    override fun skip(count: Long): Long {
        // FilterInputStream.skip otherwise bypasses the byte budget; buffered reads avoid a syscall per byte.
        val scratch = ByteArray(8192)
        var skipped = 0L
        while (skipped < count) {
            val read = read(scratch, 0, minOf(scratch.size.toLong(), count - skipped).toInt())
            if (read <= 0) break
            skipped += read
        }
        return skipped
    }
    override fun markSupported() = false
    override fun reset(): Unit = throw IOException("Preview stream cannot reset")
}

package com.dasisiheung.android.feature.provider

import com.dasisiheung.android.core.ui.Ds
import com.dasisiheung.android.core.ui.DsIcon
import androidx.compose.foundation.shape.CircleShape
import android.content.ActivityNotFoundException
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dasisiheung.android.core.ui.DsColors
import com.dasisiheung.android.core.ui.DsType
import java.util.Locale
import kotlinx.coroutines.CancellationException

internal data class AttachmentPickerActions(val proof: () -> Unit, val photos: () -> Unit)

@Composable
internal fun rememberProviderAttachments(): AndroidProviderAttachments {
    val resolver = LocalContext.current.applicationContext.contentResolver
    return remember(resolver) { AndroidProviderAttachments(resolver) }
}

/** Register at the route, not inside a wizard step: result delivery survives rotation/navigation. */
@Composable
internal fun rememberAttachmentPickers(
    onSelect: (AttachmentKind, List<String>) -> Unit,
    onUnavailable: () -> Unit,
): AttachmentPickerActions {
    val proof = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        onSelect(AttachmentKind.Proof, listOfNotNull(uri?.toString()))
    }
    // SAF's multi-image document chooser cannot cap a count; the ViewModel enforces MAX_PHOTOS.
    val photos = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        onSelect(AttachmentKind.Photo, uris.map { it.toString() })
    }
    fun launch(block: () -> Unit) {
        try { block() } catch (_: ActivityNotFoundException) { onUnavailable() }
        catch (_: IllegalStateException) { onUnavailable() }
    }
    return AttachmentPickerActions(
        proof = { launch { proof.launch(AttachmentKind.Proof.mimeTypes.toTypedArray()) } },
        photos = { launch { photos.launch(AttachmentKind.Photo.mimeTypes.toTypedArray()) } },
    )
}

/** REG-05 (Figma 802:13085): file rows + dashed add buttons. Selected files stay local until final confirmation. */
@Composable
internal fun LocalAttachmentSection(
    state: ProviderUiState,
    colors: DsColors,
    pickers: AttachmentPickerActions,
    reader: AndroidProviderAttachments,
    onRemove: (LocalAttachment) -> Unit,
    onCancel: () -> Unit,
    onRecheck: () -> Unit,
) {
    val disabled = state.submitting || state.attachmentBusy
    val photos = state.draft.photos
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        state.draft.proof?.let { proof ->
            AttachmentRow(proof, colors, !state.submitting, onRemove) {
                Box(Modifier.size(40.dp).clip(CircleShape).background(colors.surface), Alignment.Center) { DsIcon(R.drawable.provider_ic_file, tint = Ds.colors.text, size = 20.dp) }
            }
        }
        photos.forEach { photo ->
            key(photo.uri) {
                AttachmentRow(photo, colors, !state.submitting, onRemove) {
                    PhotoThumb(photo, colors, reader, state.previewTokens[photo.uri] ?: 0)
                }
            }
        }
        AddButton(if (state.draft.proof == null) "증빙 파일 추가" else "증빙 파일 변경", colors, !disabled, pickers.proof)
        AddButton("현장 사진 추가 (${photos.size}/$MAX_PHOTOS)", colors, !disabled && photos.size < MAX_PHOTOS, pickers.photos)
        Text("증빙 PDF·JPG·PNG 20MB · 사진 JPG·PNG·WEBP 10MB, 최대 ${MAX_PHOTOS}장. 선택한 파일은 아직 업로드하지 않아요.",
            style = DsType.caption, color = colors.textSub)
        if (state.attachmentBusy) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CircularProgressIndicator(Modifier.size(20.dp), color = colors.point)
                Text("파일을 확인하고 있어요", style = DsType.caption, color = colors.textSub,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
            TextButton(onCancel, Modifier.heightIn(min = 48.dp)) {
                Text("파일 확인 취소", color = colors.text)
            }
        }
        state.attachmentError?.let {
            Text(it, style = DsType.caption, color = colors.danger, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
        if (state.draft.proof != null || photos.isNotEmpty()) {
            TextButton(onRecheck, Modifier.heightIn(min = 48.dp), enabled = !disabled) {
                Text("선택한 파일 다시 확인", color = colors.pointText)
            }
        }
    }
}

/** Figma FileRow: 40dp leading slot, bold title, caption status, 삭제 action. */
@Composable
private fun AttachmentRow(
    file: LocalAttachment, colors: DsColors, enabled: Boolean, onRemove: (LocalAttachment) -> Unit,
    leading: @Composable () -> Unit,
) {
    val type = when (file.mimeType) {
        "application/pdf" -> "PDF"
        "image/jpeg" -> "JPEG"
        "image/png" -> "PNG"
        "image/webp" -> "WEBP"
        else -> "형식 확인 필요"
    }
    val status = when (file.access) {
        AttachmentAccess.LocalSelected -> "✓ 선택됨 · 업로드 전"
        AttachmentAccess.NeedsCheck -> "파일 확인 필요"
        AttachmentAccess.Unavailable -> "파일 접근 불가 · 다시 선택하거나 삭제해 주세요"
    }
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(colors.surfaceRaised)
        .border(1.dp, colors.line, RoundedCornerShape(14.dp)).padding(14.dp, 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        leading()
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(file.name, style = DsType.bodyBold, color = colors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("$type · ${attachmentSize(file.sizeBytes)} · $status", style = DsType.caption,
                color = if (file.access == AttachmentAccess.Unavailable) colors.danger else colors.textSub)
        }
        TextButton({ onRemove(file) }, Modifier.heightIn(min = 48.dp)
            .semantics { contentDescription = "${file.name} 삭제" }, enabled = enabled) {
            Text("삭제", style = DsType.captionMedium, color = colors.textSub)
        }
    }
}

/** Figma dashed upload button (v3 dashed card). */
@Composable
private fun AddButton(label: String, colors: DsColors, enabled: Boolean, onClick: () -> Unit) =
    // Border is drawn outside the clip layer and alpha only wraps the content: stacking clip + drawBehind + alpha
    // layers on one node dropped the dashed border on the emulator after state changes.
    Box(Modifier.fillMaxWidth().heightIn(min = 52.dp).dashedBorder(colors.lineStrong, 14.dp).clip(RoundedCornerShape(14.dp))
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick), Alignment.Center) {
        Row(Modifier.alpha(if (enabled) 1f else 0.4f), verticalAlignment = Alignment.CenterVertically) {
            DsIcon(R.drawable.provider_ic_upload, tint = Ds.colors.textSub, size = 20.dp)
            Spacer(Modifier.width(8.dp))
            Text(label, style = DsType.label, color = colors.textSub)
        }
    }

private data class Preview(val loading: Boolean = true, val bitmap: Bitmap? = null)

/** 40dp local thumbnail in the FileRow icon slot; falls back to the camera icon. */
@Composable
private fun PhotoThumb(file: LocalAttachment, colors: DsColors, reader: AndroidProviderAttachments, token: Int) {
    // Per-photo token: reselecting/rechecking this photo re-decodes it even with equal metadata; other photos are left alone.
    val preview by key(file, reader, token) {
        produceState(Preview()) {
            value = try { Preview(loading = false, bitmap = reader.preview(file)) }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { Preview(loading = false) }
        }
    }
    // Compose owns the displayed reference. Drop it on disposal; never recycle a bitmap during a draw.
    val bitmap = preview.bitmap
    Box(Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(colors.surface), Alignment.Center) {
        when {
            bitmap != null -> Image(bitmap.asImageBitmap(), "${file.name} 미리보기", Modifier.size(40.dp), contentScale = ContentScale.Crop)
            preview.loading && file.access == AttachmentAccess.LocalSelected -> CircularProgressIndicator(Modifier.size(18.dp), color = colors.point)
            else -> DsIcon(R.drawable.provider_ic_camera, tint = Ds.colors.text, size = 20.dp)
        }
    }
}

private fun attachmentSize(bytes: Long) = when {
    bytes >= 1024 * 1024 -> String.format(Locale.KOREA, "%.1f MB", bytes / (1024.0 * 1024))
    bytes >= 1024 -> String.format(Locale.KOREA, "%.1f KB", bytes / 1024.0)
    else -> "${bytes.coerceAtLeast(0)} B"
}

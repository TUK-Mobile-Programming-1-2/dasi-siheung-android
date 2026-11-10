package com.dasisiheung.android.feature.provider

import android.content.ActivityNotFoundException
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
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
internal fun rememberAttachmentPickers(vm: ProviderViewModel): AttachmentPickerActions {
    val proof = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        vm.selectAttachments(AttachmentKind.Proof, listOfNotNull(uri?.toString()))
    }
    // SAF's multi-image document chooser avoids an invented product file-count limit or broad storage access.
    val photos = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        vm.selectAttachments(AttachmentKind.Photo, uris.map { it.toString() })
    }
    fun launch(block: () -> Unit) {
        try { block() } catch (_: ActivityNotFoundException) { vm.attachmentPickerUnavailable() }
        catch (_: IllegalStateException) { vm.attachmentPickerUnavailable() }
    }
    return AttachmentPickerActions(
        proof = { launch { proof.launch(AttachmentKind.Proof.mimeTypes.toTypedArray()) } },
        photos = { launch { photos.launch(AttachmentKind.Photo.mimeTypes.toTypedArray()) } },
    )
}

@Composable
internal fun LocalAttachmentSection(
    state: ProviderUiState,
    colors: DsColors,
    vm: ProviderViewModel,
    pickers: AttachmentPickerActions,
    reader: AndroidProviderAttachments,
) {
    val disabled = state.submitting || state.attachmentBusy
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        state.draft.proof?.let { AttachmentMetadata(it, colors, !state.submitting, vm::removeAttachment) }
        if (state.draft.photos.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(state.draft.photos, key = { it.uri }) { photo ->
                    Column(Modifier.width(248.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        PhotoPreview(photo, colors, reader, state.attachmentVersion)
                        AttachmentMetadata(photo, colors, !state.submitting, vm::removeAttachment)
                    }
                }
            }
        }
        OutlinedButton(pickers.proof, Modifier.fillMaxWidth().heightIn(min = 52.dp), enabled = !disabled,
            shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, colors.lineStrong)) {
            Text(if (state.draft.proof == null) "증빙 파일 선택" else "증빙 파일 변경", style = DsType.label, color = colors.text)
        }
        OutlinedButton(pickers.photos, Modifier.fillMaxWidth().heightIn(min = 52.dp), enabled = !disabled,
            shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, colors.lineStrong)) {
            Text("현장 사진 선택", style = DsType.label, color = colors.text)
        }
        Text("로컬 선택 기준(제안): 사진 JPEG·PNG·WEBP 파일당 10MiB 이하, 증빙 PDF·JPEG·PNG 파일당 20MiB 이하",
            style = DsType.caption, color = colors.textSub)
        Text("로컬 선택은 업로드가 아니에요. 업로드·검수 API 연결 대기 중이에요.", style = DsType.caption, color = colors.textSub)
        if (state.attachmentBusy) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CircularProgressIndicator(Modifier.size(20.dp), color = colors.point)
                Text("파일을 확인하고 있어요", style = DsType.caption, color = colors.textSub,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
            TextButton(vm::cancelAttachmentSelection, Modifier.heightIn(min = 48.dp)) {
                Text("파일 확인 취소", color = colors.text)
            }
        }
        state.attachmentError?.let {
            Text(it, style = DsType.caption, color = colors.danger, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
        if (state.draft.proof != null || state.draft.photos.isNotEmpty()) {
            TextButton(vm::recheckAttachments, Modifier.heightIn(min = 48.dp), enabled = !disabled) {
                Text("선택한 파일 다시 확인", color = colors.pointText)
            }
        }
    }
}

@Composable
private fun AttachmentMetadata(file: LocalAttachment, colors: DsColors, enabled: Boolean, onRemove: (LocalAttachment) -> Unit) {
    val status = when (file.access) {
        AttachmentAccess.LocalSelected -> "로컬 선택됨 · 업로드 안 됨"
        AttachmentAccess.NeedsCheck -> "파일 접근 확인 필요 · 업로드 안 됨"
        AttachmentAccess.Unavailable -> "파일 접근 불가 · 다시 선택하거나 삭제해 주세요"
    }
    Column(Modifier.fillMaxWidth().background(colors.surfaceRaised, RoundedCornerShape(14.dp))
        .border(1.dp, colors.line, RoundedCornerShape(14.dp)).padding(12.dp)
        .semantics { stateDescription = status }, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(file.name, style = DsType.bodyMedium, color = colors.text)
        val type = when (file.mimeType) {
            "application/pdf" -> "PDF"
            "image/jpeg" -> "JPEG"
            "image/png" -> "PNG"
            "image/webp" -> "WEBP"
            else -> "형식 확인 필요"
        }
        Text("$type · ${attachmentSize(file.sizeBytes)}", style = DsType.caption, color = colors.textSub)
        Text(status, style = DsType.caption, color = if (file.access == AttachmentAccess.Unavailable) colors.danger else colors.textSub)
        TextButton({ onRemove(file) }, Modifier.heightIn(min = 48.dp)
            .semantics { contentDescription = "${file.name} 선택 해제" }, enabled = enabled) {
            Text("선택 해제", color = colors.textSub)
        }
    }
}

private data class Preview(val loading: Boolean = true, val bitmap: Bitmap? = null)

@Composable
private fun PhotoPreview(file: LocalAttachment, colors: DsColors, reader: AndroidProviderAttachments, version: Int) {
    if (file.access != AttachmentAccess.LocalSelected) {
        Text("사진을 다시 확인하면 미리보기를 표시해요", color = colors.textSub, style = DsType.caption)
        return
    }
    val preview by key(file, reader, version) {
        produceState(Preview()) {
            value = try { Preview(loading = false, bitmap = reader.preview(file)) }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { Preview(loading = false) }
        }
    }
    // Compose owns the displayed reference. Drop it on disposal; never recycle a bitmap during a draw.
    val bitmap = preview.bitmap
    when {
        bitmap != null -> Image(bitmap.asImageBitmap(), "${file.name} 로컬 사진 미리보기",
            Modifier.fillMaxWidth().height(144.dp), contentScale = ContentScale.Fit)
        preview.loading -> CircularProgressIndicator(Modifier.size(24.dp), color = colors.point)
        else -> Text("미리보기를 열지 못했어요. 파일을 다시 확인하거나 선택해 주세요", color = colors.textSub, style = DsType.caption)
    }
}

private fun attachmentSize(bytes: Long) = when {
    bytes >= 1024 * 1024 -> String.format(Locale.KOREA, "%.1f MiB", bytes / (1024.0 * 1024))
    bytes >= 1024 -> String.format(Locale.KOREA, "%.1f KiB", bytes / 1024.0)
    else -> "${bytes.coerceAtLeast(0)} B"
}

package com.dasisiheung.android.feature.provider

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.dasisiheung.android.core.ui.DsColors
import com.dasisiheung.android.core.ui.DsType
import com.dasisiheung.android.core.ui.DsImage

/**
 * What the server already holds for the edited space. Only public space photos are previewed.
 * Proofs show their name only: the signed link is a bearer secret and has no viewer here.
 */
@Composable
internal fun ServerFilesSection(
    detail: SpaceDetail,
    enabled: Boolean,
    c: DsColors,
    onDelete: (ServerFileKind, String) -> Unit,
    onMovePhoto: (String, Int) -> Unit,
) =
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("저장된 권한 증빙 ${detail.proofs.size}개", style = DsType.label, color = c.text)
        detail.proofs.forEach { proof ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(listOfNotNull(ProofType.entries.firstOrNull { it.serverCode == proof.typeCode }?.label, proof.name).joinToString(" · ").ifEmpty { "저장된 증빙" },
                    Modifier.weight(1f), style = DsType.caption, color = c.text)
                FileAction("삭제", enabled, c) { onDelete(ServerFileKind.Proof, proof.id) }
            }
        }
        Text("저장된 현장 사진 ${detail.photos.size}장", style = DsType.label, color = c.text)
        detail.photos.forEachIndexed { i, photo ->
            DsImage(photo.url, Modifier.fillMaxWidth().height(160.dp).padding(top = 8.dp),
                contentDescription = if (i == 0) "저장된 대표 사진" else "저장된 사진 ${i + 1}", corner = 12.dp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (i == 0) "사진 1 (대표)" else "사진 ${i + 1}", Modifier.weight(1f), style = DsType.caption, color = c.text)
                FileAction("위로", enabled && i > 0, c) { onMovePhoto(photo.id, -1) }
                FileAction("아래로", enabled && i < detail.photos.lastIndex, c) { onMovePhoto(photo.id, 1) }
                FileAction("삭제", enabled, c) { onDelete(ServerFileKind.Photo, photo.id) }
            }
        }
        Text("저장된 파일은 그대로 두고, 아래에서 고른 파일을 더 올려요. 공개 중인 공간의 증빙을 바꾸면 다시 검수를 받아요.", style = DsType.caption, color = c.textSub)
    }

@Composable
private fun FileAction(label: String, enabled: Boolean, c: DsColors, onClick: () -> Unit) =
    TextButton(onClick, Modifier.heightIn(min = 48.dp), enabled = enabled) { Text(label, style = DsType.captionMedium, color = c.text) }

@Composable
internal fun FileDeletionDialog(deletion: FileDeletion, onCancel: () -> Unit, onConfirm: () -> Unit) = AlertDialog(
    onDismissRequest = onCancel,
    title = { Text(if (deletion.kind == ServerFileKind.Photo) "이 사진을 삭제할까요?" else "이 증빙을 삭제할까요?") },
    text = { Text(if (deletion.kind == ServerFileKind.Photo) "삭제하면 되돌릴 수 없어요." else "삭제하면 되돌릴 수 없고, 공개 중인 공간은 다시 검수를 받아요.") },
    confirmButton = { TextButton(onConfirm) { Text("삭제") } },
    dismissButton = { TextButton(onCancel) { Text("취소") } },
)

/** The last send has no known outcome. Only the user, having looked at the list, may send it again. */
@Composable
internal fun UnknownOutcomeActions(enabled: Boolean, c: DsColors, onRetry: () -> Unit, onDiscard: () -> Unit) =
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("지난번 요청의 결과를 확인하지 못했어요. 내 공간 목록에서 반영됐는지 먼저 확인해 주세요. 다시 보내면 같은 공간이나 파일이 두 번 올라갈 수 있어요.",
            style = DsType.caption, color = c.danger)
        TextButton(onRetry, Modifier.heightIn(min = 48.dp), enabled = enabled) { Text("반영되지 않았어요, 다시 보낼게요", color = c.text) }
        TextButton(onDiscard, Modifier.heightIn(min = 48.dp), enabled = enabled) { Text("반영됐어요, 입력한 내용을 지울게요", color = c.text) }
    }

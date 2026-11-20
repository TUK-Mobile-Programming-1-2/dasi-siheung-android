package com.dasisiheung.android.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * 가격 제안 내역 한 줄. 창작자·제공자 신청 상세가 같은 모양으로 쓴다.
 * [fromMe]는 이 화면을 보는 사람이 보낸 제안인지(내 제안은 주황 면, 상대 제안은 회색 면).
 */
data class DsOfferRow(
    val fromMe: Boolean,
    /** "내 제안" · "제공자" 같은 보낸 사람 표시. */
    val who: String,
    /** "85,000원"처럼 이미 꾸민 금액. */
    val amount: String,
    val message: String = "",
    /** "11.16 14:30". 모르면 빈 문자열. */
    val at: String = "",
    /** 상대가 수락한 제안이면 "합의" 꼬리표를 붙인다. */
    val accepted: Boolean = false,
    /** 상대가 거절한 제안이면 "거절" 꼬리표와 사유를 붙인다. */
    val rejected: Boolean = false,
    val rejectionMessage: String = "",
)

/** 가격 제안 내역(오래된 순). 비어 있으면 아무것도 그리지 않는다. */
@Composable
fun DsOfferHistory(rows: List<DsOfferRow>, modifier: Modifier = Modifier) {
    if (rows.isEmpty()) return
    val c = Ds.colors
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rows.forEach { r ->
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                    .background(if (r.fromMe) c.pointTint else c.surface)
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .semantics(mergeDescendants = true) {},
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(r.who, style = DsType.captionStrong, color = c.text)
                    if (r.accepted) DsBadge("합의", color = c.pointText)
                    if (r.rejected) DsBadge("거절", color = c.danger)
                    Text(r.at, style = DsType.caption, color = c.textSub, modifier = Modifier.weight(1f), maxLines = 1)
                    Text(r.amount, style = DsType.bodyBold, color = c.text)
                }
                if (r.message.isNotBlank()) Text(r.message, style = DsType.caption, color = c.textSub)
                if (r.rejectionMessage.isNotBlank()) Text("거절 사유: ${r.rejectionMessage}", style = DsType.caption, color = c.danger)
            }
        }
    }
}

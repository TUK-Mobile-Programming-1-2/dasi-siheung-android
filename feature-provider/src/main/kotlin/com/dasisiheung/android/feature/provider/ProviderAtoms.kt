package com.dasisiheung.android.feature.provider

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.dasisiheung.android.core.ui.DsColors
import com.dasisiheung.android.core.ui.DsCompactButton
import com.dasisiheung.android.core.ui.DsErrorState
import com.dasisiheung.android.core.ui.DsType
import java.text.NumberFormat
import java.time.format.DateTimeFormatter
import java.util.Locale

// Shared provider formats and the root lists' load states. Buttons, bars, icons and badges come from core-ui (Ds*).
internal val won = NumberFormat.getInstance(Locale.KOREA)
internal val md = DateTimeFormatter.ofPattern("MM.dd")
internal val ymd = DateTimeFormatter.ofPattern("yyyy.MM.dd")
internal fun SpaceRequest.period() = "${md.format(start)} ~ ${md.format(end)}"

@Composable
internal fun StateBox(state: ProviderUiState, c: DsColors, onLoad: () -> Unit, onRetryRequests: () -> Unit, content: @Composable () -> Unit) = when {
    state.loading -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator(color = c.point) }
    // The message says why (a failed read or a refused account); retrying reads both lists again.
    state.error != null -> DsErrorState(title = state.error, modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp), onRetry = onLoad)
    else -> Column(Modifier.fillMaxSize()) {
        // A failed refresh after a decision leaves statuses/counts possibly outdated; retrying only reads the list again.
        if (state.requestsStale) Row(
            Modifier.padding(16.dp, 8.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.pointTint).padding(12.dp, 4.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("신청 목록이 최신이 아닐 수 있어요", Modifier.weight(1f), style = DsType.captionMedium, color = c.text)
            DsCompactButton("다시 불러오기", onRetryRequests)
        }
        Box(Modifier.weight(1f)) { content() }
    }
}

package com.dasisiheung.android.core.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** A failed load. Omit [message] when [title] already carries the full explanation. */
@Composable
fun DsErrorState(
    message: String? = null,
    modifier: Modifier = Modifier,
    title: String = "불러오지 못했어요",
    onRetry: (() -> Unit)? = null,
    retryLabel: String = "다시 시도",
    retryEnabled: Boolean = true,
    secondaryAction: (@Composable () -> Unit)? = null,
) {
    val c = Ds.colors
    val actions: (@Composable () -> Unit)? = if (onRetry == null && secondaryAction == null) null else {
        {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (onRetry != null) {
                    DsButton(retryLabel, onRetry, Modifier.widthIn(max = 200.dp), enabled = retryEnabled)
                }
                secondaryAction?.invoke()
            }
        }
    }
    DsStatusContent(R.drawable.ic_wifi_off, c.danger, c.surface, title, message, modifier, actions)
}

@Composable
internal fun DsStatusContent(
    @DrawableRes icon: Int,
    tint: Color,
    background: Color,
    title: String,
    message: String?,
    modifier: Modifier,
    action: (@Composable () -> Unit)?,
) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        // In a scrolling parent this content participates in that parent's scroll.
        val height = if (constraints.hasBoundedHeight) {
            Modifier.verticalScroll(rememberScrollState()).heightIn(min = maxHeight)
        } else {
            Modifier
        }
        Column(
            Modifier.fillMaxWidth().then(height).padding(horizontal = 8.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            DsHeroIcon(icon, tint = tint, background = background)
            Spacer(Modifier.height(16.dp))
            Text(title, style = DsType.title, color = Ds.colors.text, textAlign = TextAlign.Center)
            if (message != null) {
                Spacer(Modifier.height(8.dp))
                Text(message, style = DsType.body, color = Ds.colors.textSub, textAlign = TextAlign.Center)
            }
            if (action != null) {
                Spacer(Modifier.height(16.dp))
                action()
            }
        }
    }
}

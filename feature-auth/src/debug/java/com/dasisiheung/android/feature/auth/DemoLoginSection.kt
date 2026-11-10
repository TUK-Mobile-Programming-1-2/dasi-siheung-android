package com.dasisiheung.android.feature.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dasisiheung.android.core.data.DemoAccounts
import com.dasisiheung.android.core.data.UserRole
import com.dasisiheung.android.core.ui.Ds
import com.dasisiheung.android.core.ui.DsRadius
import com.dasisiheung.android.core.ui.DsType

/** Debug only: fills the login form with a seeded demo account. The release source set has an empty twin, so no demo data ships. */
@Composable
internal fun DemoAccountSelector(currentEmail: String, submitting: Boolean, onEmail: (String) -> Unit, onPassword: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        Text(
            "시연 계정 빠른 선택 (TEST_ACCOUNTS.md)",
            style = DsType.caption.copy(fontWeight = FontWeight.Medium),
            color = Ds.colors.textSub,
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
        ) {
            DemoAccounts.ALL.forEach { account ->
                val isSelected = account.email.equals(currentEmail.trim(), ignoreCase = true)
                val roleTag = if (account.role == UserRole.PROVIDER) "제공자" else "이용자"
                val shape = RoundedCornerShape(DsRadius.pill)
                Box(
                    modifier = Modifier
                        .clip(shape)
                        .background(if (isSelected) Ds.colors.pointTint else Ds.colors.surfaceRaised)
                        .border(if (isSelected) 1.5.dp else 1.dp, if (isSelected) Ds.colors.point else Ds.colors.line, shape)
                        .clickable(enabled = !submitting) {
                            onEmail(account.email)
                            onPassword(DemoAccounts.DEFAULT_PASSWORD)
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Text(
                        "${account.name} ($roleTag)",
                        style = DsType.caption.copy(fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal),
                        color = if (isSelected) Ds.colors.pointText else Ds.colors.text,
                    )
                }
            }
        }
    }
}

@Composable
internal fun DemoAccountSummary(email: String) {
    DemoAccounts.findByEmail(email)?.let { demo ->
        Text("선택된 시연 계정: ${demo.name} (${demo.description})", style = DsType.caption, color = Ds.colors.pointText)
    }
}

package com.dasisiheung.android.feature.auth

import androidx.compose.runtime.Composable

/** Release: nothing. The demo accounts and their password exist only in the debug source sets. */
@Composable
internal fun DemoAccountSelector(currentEmail: String, submitting: Boolean, onEmail: (String) -> Unit, onPassword: (String) -> Unit) = Unit

@Composable
internal fun DemoAccountSummary(email: String) = Unit

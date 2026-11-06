package com.dasisiheung.android.feature.auth

// Deferred: OTP is post-MVP (decision 2026-10-28)

import android.content.Context
import android.provider.Settings
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** Identifies the boot that owns an elapsedRealtime deadline; unknown boots cannot restore a challenge. */
class OtpBootSession(val id: Int?) {
    @Inject constructor(@ApplicationContext context: Context) : this(
        try {
            Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1).takeIf { it >= 0 }
        } catch (_: SecurityException) {
            null
        }
    )
}

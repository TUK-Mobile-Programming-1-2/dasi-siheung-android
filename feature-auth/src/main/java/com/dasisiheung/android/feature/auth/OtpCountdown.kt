package com.dasisiheung.android.feature.auth

// Deferred: OTP is post-MVP (decision 2026-10-28)

import android.os.SystemClock

/**
 * Demo OTP countdown derived from a monotonic deadline, so it does not drift while backgrounded
 * and can be restored from a saved deadline. The server stays authoritative for the real lifetime.
 */
object OtpCountdown {
    var now: () -> Long = SystemClock::elapsedRealtime // overridable in JVM tests

    fun deadline(seconds: Int = OTP_SECONDS): Long = now() + seconds * 1000L

    /** Whole seconds left, rounded up, never negative. */
    fun remainingSec(deadline: Long): Int = ((deadline - now() + 999) / 1000).coerceAtLeast(0).toInt()
}
